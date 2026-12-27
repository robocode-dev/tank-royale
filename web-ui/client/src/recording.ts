import {Battle, type BattleMemory, TURNS_KEPT} from './battle.js';
import {BattleLog} from './battle-log.js';
import {BotTexts} from './bot-texts.js';
import type {GameEndedEvent, ServerMessage, TickEvent} from './protocol.js';

/** Why a file cannot be played. */
export class UnreadableRecording extends Error {
  constructor(readonly reason: 'damaged' | 'tooLarge') {
    super(reason);
  }
}

export interface Round {
  number: number;
  /** The first and the last turn of the round, counted from the beginning of the recording. */
  first: number;
  last: number;
}

/** A turn where bots were destroyed. */
export interface Loss {
  index: number;
  names: string[];
  endsRound: boolean;
}

interface Entry {
  turn: number;
  round: number;
  /** The message as it is in the file. */
  bytes: Uint8Array;
}

const MAX_BYTES = 1_500_000_000;
const BLOCK_BYTES = 4_000_000;
const TURNS_BETWEEN_MEMORIES = 64;
const MILLIS_BEFORE_REST = 30;
const NEW_LINE = 10;
const HALF_BOT = 18;
/** Twice what the rules allow. The floor of a much larger arena would take forever to draw. */
const MAX_ARENA = 10_000;

const areNumbers = (thing: object, names: string[]) =>
  names.every(name => Number.isFinite((thing as Record<string, unknown>)[name]));
const isListOf = (list: unknown, names: string[]) =>
  Array.isArray(list) && list.every(item => typeof item === 'object' && item && areNumbers(item, names));

const isArena = (width: number, height: number) => [width, height].every(size => size >= 1 && size <= MAX_ARENA);

function isTick(message: ServerMessage): message is TickEvent {
  return message.type === 'TickEventForObserver' && areNumbers(message, ['roundNumber', 'turnNumber'])
    && Array.isArray(message.events)
    && isListOf(message.bulletStates, ['bulletId', 'ownerId', 'x', 'y', 'direction', 'power'])
    && isListOf(message.botStates, ['id', 'x', 'y', 'direction', 'gunDirection', 'radarDirection', 'radarSweep', 'energy',
      'speed', 'turnRate']);
}

/**
 * A battle recorded in a file, with one of the server's messages on each line. The turns stay in memory as text, and become
 * objects when they are shown. Millions of objects would slow the browser down when it looks for memory to free.
 */
export class Recording {
  readonly rounds: Round[] = [];
  readonly losses: Loss[] = [];
  /** What the bots have written. The moments are turns counted from the beginning of the recording. */
  readonly texts = new BotTexts();
  /** The events and properties of the bots, at the same moments. */
  readonly log = new BattleLog(index => this.tick(index));
  /** The results, unless the battle was stopped. */
  end?: GameEndedEvent;
  private readonly entries: Entry[] = [];
  /** What the battle was like after some of the turns, so that a turn is found without beginning from the first. */
  private readonly memories: {index: number; memory: BattleMemory}[] = [];

  /** The number of turns. */
  get length() {
    return this.entries.length;
  }

  turnNumber(index: number) {
    return this.entries[index]!.turn;
  }

  roundAt(index: number): Round {
    return this.rounds[this.entries[index]!.round]!;
  }

  tick(index: number): TickEvent {
    return JSON.parse(new TextDecoder().decode(this.entries[index]!.bytes)) as TickEvent;
  }

  /** The latest place to begin from to know everything about a turn, with what is drawn from the turns before it. */
  memoryBefore(index: number): {index: number; memory: BattleMemory} {
    const latest = Math.max(this.roundAt(index).first, index - TURNS_KEPT + 1);
    let [low, high] = [0, this.memories.length - 1];
    while (low < high) {
      const middle = Math.ceil((low + high) / 2);
      if (this.memories[middle]!.index <= latest) low = middle;
      else high = middle - 1;
    }
    return this.memories[low]!;
  }

  /** Throws `UnreadableRecording` if the file cannot be played. */
  static async read(file: Blob, maxBytes = MAX_BYTES): Promise<Recording> {
    const recording = new Recording();
    const reading = new Reading(recording, maxBytes);
    try {
      const start = new Uint8Array(await file.slice(0, 2).arrayBuffer());
      const isCompressed = start[0] === 0x1f && start[1] === 0x8b;
      const content = isCompressed
        ? file.stream().pipeThrough(new DecompressionStream('gzip') as ReadableWritablePair<Uint8Array, Uint8Array>)
        : file.stream() as ReadableStream<Uint8Array>;
      const reader = content.getReader();
      let restedAt = performance.now();
      for (;;) {
        const {done, value} = await reader.read();
        if (done) break;
        try {
          reading.add(value);
        } catch (error) {
          void reader.cancel().catch(() => undefined);
          throw error;
        }
        if (performance.now() - restedAt > MILLIS_BEFORE_REST) {
          await new Promise(resolve => setTimeout(resolve)); // lets the page draw
          restedAt = performance.now();
        }
      }
      reading.finish();
    } catch (error) {
      if (error instanceof UnreadableRecording) throw error;
      // A RangeError tells that there is no more memory.
      throw new UnreadableRecording(error instanceof RangeError ? 'tooLarge' : 'damaged');
    }
    return recording;
  }

  /** For `Reading` only. */
  add(message: ServerMessage, bytes: () => Uint8Array, battle: Battle) {
    switch (message.type) {
      case 'GameStartedEventForObserver':
        if (!areNumbers(message.gameSetup, ['arenaWidth', 'arenaHeight'])
          || !isArena(message.gameSetup.arenaWidth, message.gameSetup.arenaHeight)) throw new UnreadableRecording('damaged');
        battle.receive(message);
        break;
      case 'TickEventForObserver': {
        if (!isTick(message)) throw new UnreadableRecording('damaged');
        const index = this.entries.length;
        const isNewRound = !index || battle.isNewRound(message);
        this.texts.add(message, index, isNewRound);
        if (isNewRound) this.rounds.push({number: message.roundNumber, first: index, last: index});
        const round = this.rounds.at(-1)!;
        round.last = index;
        this.entries.push({turn: message.turnNumber, round: this.rounds.length - 1, bytes: bytes()});
        battle.receive(message);
        this.log.add(message, index, isNewRound, battle.names);
        if ((index - round.first) % TURNS_BETWEEN_MEMORIES === 0) this.memories.push({index, memory: battle.remember()});
        const names = message.events.flatMap(event =>
          event.type === 'BotDeathEvent' ? battle.names.get(event.victimId)?.name ?? `#${event.victimId}` : []);
        if (names.length) this.losses.push({index, names, endsRound: false});
        break;
      }
      case 'RoundEndedEventForObserver': {
        const loss = this.losses.at(-1);
        if (loss?.index === this.entries.length - 1) loss.endsRound = true;
        break;
      }
      case 'GameEndedEventForObserver':
        if (!isListOf(message.results, ['rank', 'totalScore'])) throw new UnreadableRecording('damaged');
        this.end = message;
        break;
    }
  }

  /** For `Reading` only. A recording that began during the battle does not say how large the arena is. */
  useArena(arenaWidth: number, arenaHeight: number) {
    if (!isArena(arenaWidth, arenaHeight)) throw new UnreadableRecording('damaged');
    for (const {memory} of this.memories) memory.setup = {...memory.setup, arenaWidth, arenaHeight};
  }
}

/** Takes the content of a file apart, piece by piece. */
class Reading {
  private readonly battle = new Battle();
  private unread: Uint8Array[] = [];
  private block = new Uint8Array(BLOCK_BYTES);
  private used = 0;
  private bytes = 0;
  private hasSetup = false;
  private east = 0;
  private north = 0;

  constructor(private readonly recording: Recording, private readonly maxBytes: number) {}

  add(piece: Uint8Array) {
    this.bytes += piece.length;
    if (this.bytes > this.maxBytes) throw new UnreadableRecording('tooLarge');
    let start = 0;
    for (let end = piece.indexOf(NEW_LINE); end >= 0; end = piece.indexOf(NEW_LINE, start)) {
      this.unread.push(piece.subarray(start, end));
      this.addLine();
      start = end + 1;
    }
    if (start < piece.length) this.unread.push(piece.slice(start));
  }

  finish() {
    this.addLine();
    if (!this.recording.length) throw new UnreadableRecording('damaged');
    if (!this.hasSetup) {
      // The usual size, or larger if the bots have been further out.
      const size = (usual: number, seen: number) => Math.max(usual, Math.ceil((seen + HALF_BOT) / 100) * 100);
      this.recording.useArena(size(800, this.east), size(600, this.north));
    }
  }

  private addLine() {
    const line = this.unread.length === 1 ? this.unread[0]! : joined(this.unread);
    this.unread = [];
    const text = new TextDecoder().decode(line);
    if (!text.trim()) return;
    const message = JSON.parse(text) as ServerMessage;
    this.recording.add(message, () => this.keep(line), this.battle);
    if (message.type === 'GameStartedEventForObserver') this.hasSetup = true;
    if (!this.hasSetup && message.type === 'TickEventForObserver') {
      for (const {x, y} of message.botStates) {
        this.east = Math.max(this.east, x);
        this.north = Math.max(this.north, y);
      }
    }
  }

  /** Copies a line to a large block, which takes less room than many small ones. */
  private keep(line: Uint8Array) {
    if (this.used + line.length > this.block.length) {
      this.block = new Uint8Array(Math.max(BLOCK_BYTES, line.length));
      this.used = 0;
    }
    this.block.set(line, this.used);
    this.used += line.length;
    return this.block.subarray(this.used - line.length, this.used);
  }
}

function joined(pieces: Uint8Array[]) {
  const all = new Uint8Array(pieces.reduce((sum, {length}) => sum + length, 0));
  let at = 0;
  for (const piece of pieces) {
    all.set(piece, at);
    at += piece.length;
  }
  return all;
}

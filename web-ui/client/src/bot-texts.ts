import type {TickEvent} from './protocol.js';

/** Something a bot's console shows. */
export interface Note {
  /** When it is shown. A later moment has a higher number. */
  moment: number;
  turn: number;
  round: number;
  /** What the bot has written, or a round that begins, the place the text begins in the middle of a round, or the bot's end. */
  kind: 'output' | 'error' | 'round' | 'begin' | 'destroyed';
  text: string;
}

/** What one bot has written, and when. */
export class BotText {
  readonly notes: Note[] = [];
  private characters = 0;
  private firstWritten = Infinity;

  constructor(readonly name: string, private readonly maxCharacters: number) {}

  add(note: Note) {
    if (note.text.length > this.maxCharacters) note.text = note.text.slice(-this.maxCharacters);
    this.notes.push(note);
    if (note.text) this.firstWritten = Math.min(this.firstWritten, note.moment);
    this.characters += note.text.length;
    if (this.characters <= this.maxCharacters * 1.25) return;
    // The oldest are removed many at a time, because each removal moves all the others.
    let count = 0;
    while (this.characters > this.maxCharacters) this.characters -= this.notes[count++]!.text.length;
    this.notes.splice(0, count);
  }

  hasWritten(moment: number) {
    return this.firstWritten <= moment;
  }

  /** The number of notes until and with a moment. */
  countUntil(moment: number) {
    let [low, high] = [0, this.notes.length];
    while (low < high) {
      const middle = (low + high) >> 1;
      if (this.notes[middle]!.moment <= moment) low = middle + 1;
      else high = middle;
    }
    return low;
  }
}

/** What all bots have written in a battle, as far as the page knows. */
export class BotTexts {
  private readonly bots = new Map<number, BotText>();

  /** @param maxCharacters is how much is kept of each bot's text. The oldest is removed first. */
  constructor(private readonly maxCharacters = Infinity) {}

  of(id: number) {
    return this.bots.get(id);
  }

  clear() {
    this.bots.clear();
  }

  add(tick: TickEvent, moment: number, isNewRound: boolean) {
    const {turnNumber: turn, roundNumber: round} = tick;
    for (const {id, name, stdOut, stdErr} of tick.botStates) {
      let bot = this.bots.get(id);
      // The numbers of the bots are used again in the next battle.
      const isNew = !bot || (name && bot.name !== name);
      if (isNew) {
        bot = new BotText(name ?? `#${id}`, this.maxCharacters);
        this.bots.set(id, bot);
      }
      const add = (kind: Note['kind'], text = '') => bot!.add({moment, turn, round, kind, text});
      if (isNew || isNewRound) add(turn > 1 ? 'begin' : 'round');
      if (isText(stdOut)) add('output', stdOut);
      if (isText(stdErr)) add('error', stdErr);
    }
    for (const event of tick.events) {
      if (event.type === 'BotDeathEvent') {
        this.bots.get(event.victimId)?.add({moment, turn, round, kind: 'destroyed', text: ''});
      }
    }
  }
}

/** A recording can come from somebody else, so it can hold anything. */
const isText = (value: unknown): value is string => typeof value === 'string' && value !== '';

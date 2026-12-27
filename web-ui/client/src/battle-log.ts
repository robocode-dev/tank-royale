import {type BotEvent, eventsFor, type Group, GROUPS, groupsIn} from './bot-events.js';
import {countUntil} from './moments.js';
import type {BotState, TickEvent} from './protocol.js';

/** The turns of one bot, with a number for each that tells which groups of events it had. */
interface BotTurns {
  moments: number[];
  groups: number[];
}

/** An event, or the beginning of a round. */
export interface LogEntry {
  moment: number;
  round: number;
  event?: BotEvent;
}

type BotNames = ReadonlyMap<number, {name: string; version: string}>;

/** What a bot was like at some moment. */
export interface BotAtMoment {
  tick: TickEvent;
  state: BotState;
  isDestroyed: boolean;
}

const TURNS_READ = 200;
const BEGINS_ROUND = 1 << GROUPS.length;
const countMoments = (moments: readonly number[], until: number) => countUntil(moments.length, index => moments[index]!, until);
const bitsOf = (groups: Iterable<Group>) => [...groups].reduce((bits, group) => bits | 1 << GROUPS.indexOf(group), 0);

/**
 * Finds the events and properties of the bots at any moment of a battle. It only remembers which groups of events there
 * were, and reads the turns it is asked about. All events as objects would slow the browser down in a long battle.
 */
export class BattleLog {
  private readonly bots = new Map<number, BotTurns>();
  private readonly names = new Map<number, {name: string; version: string}>();
  /** The turns that were read last. Several consoles often show the same ones. */
  private readonly turnsRead = new Map<number, TickEvent>();

  constructor(private readonly readTurn: (moment: number) => TickEvent | undefined) {}

  /** Adds a turn, with the names of the bots in the battle. */
  add(tick: TickEvent, moment: number, isNewRound: boolean, names: BotNames) {
    names.forEach((name, id) => this.names.set(id, name));
    for (const [id, groups] of groupsIn(tick)) {
      let turns = this.bots.get(id);
      if (!turns) this.bots.set(id, turns = {moments: [], groups: []});
      turns.moments.push(moment);
      turns.groups.push(bitsOf(groups) | (isNewRound ? BEGINS_ROUND : 0));
    }
  }

  /** The events of the given groups after one moment and until another, or only the last of them if there are too many. */
  events(id: number, after: number, until: number, groups: ReadonlySet<Group>, max: number): LogEntry[] {
    const turns = this.bots.get(id);
    if (!turns) return [];
    const wanted = bitsOf(groups) | BEGINS_ROUND;
    const found: LogEntry[] = [];
    for (let index = countMoments(turns.moments, until) - 1; index >= 0 && found.length < max; index--) {
      const moment = turns.moments[index]!;
      if (moment <= after) break;
      const kinds = turns.groups[index]!;
      if (!(kinds & wanted)) continue;
      const tick = this.read(moment);
      if (!tick) break; // it is no longer kept, and neither are those before it
      const round = tick.roundNumber;
      const events = eventsFor(id, tick, other => this.nameOf(other)).filter(({group}) => groups.has(group));
      found.push(...events.reverse().map(event => ({moment, round, event})));
      if (kinds & BEGINS_ROUND) found.push({moment, round});
    }
    return found.slice(0, max).reverse();
  }

  hasEvents(id: number, until: number, groups: ReadonlySet<Group>) {
    const turns = this.bots.get(id);
    const wanted = bitsOf(groups);
    for (let index = countMoments(turns?.moments ?? [], until) - 1; index >= 0; index--) {
      if (turns!.groups[index]! & wanted) return true;
    }
    return false;
  }

  /** The state of a bot at a moment, or the last one before it was destroyed. */
  state(id: number, moment: number): BotAtMoment | undefined {
    const moments = this.bots.get(id)?.moments ?? [];
    const last = countMoments(moments, moment) - 1;
    // A destroyed bot is not among the bots of the turn it was destroyed in.
    for (let index = last; index >= Math.max(0, last - 1); index--) {
      const tick = this.read(moments[index]!);
      const state = tick?.botStates.find(bot => bot.id === id);
      if (state) return {tick: tick!, state, isDestroyed: index < last};
    }
    return undefined;
  }

  /** Forgets the turns before a moment. */
  forgetBefore(moment: number) {
    for (const turns of this.bots.values()) {
      const count = countMoments(turns.moments, moment - 1);
      turns.moments.splice(0, count);
      turns.groups.splice(0, count);
    }
  }

  clear() {
    this.bots.clear();
    this.names.clear();
    this.turnsRead.clear();
  }

  private nameOf(id: number) {
    const bot = this.names.get(id);
    return bot && `${bot.name} ${bot.version}`.trim();
  }

  private read(moment: number) {
    const known = this.turnsRead.get(moment);
    if (known) return known;
    const tick = this.readTurn(moment);
    if (tick) this.turnsRead.set(moment, tick);
    if (this.turnsRead.size > TURNS_READ) this.turnsRead.delete(this.turnsRead.keys().next().value!);
    return tick;
  }
}

/** The turns of a live battle. The oldest are removed first when they fill more than allowed. */
export class LiveLog extends BattleLog {
  /** As text, which takes less room than objects and costs the browser nothing when it looks for memory to free. */
  private readonly turns: Map<number, string>;
  private characters = 0;
  /** The last values of the destroyed bots, which are shown for longer than their turns are kept. */
  private readonly ends = new Map<number, {moment: number; last: BotAtMoment}>();

  constructor(private readonly maxCharacters: number) {
    const turns = new Map<number, string>();
    super(moment => {
      const text = turns.get(moment);
      return text === undefined ? undefined : JSON.parse(text) as TickEvent;
    });
    this.turns = turns;
  }

  override add(tick: TickEvent, moment: number, isNewRound: boolean, names: BotNames) {
    super.add(tick, moment, isNewRound, names);
    for (const event of tick.events) {
      const last = event.type === 'BotDeathEvent' && this.state(event.victimId, moment - 1);
      if (last) this.ends.set(event.victimId, {moment, last: {...last, isDestroyed: true}});
    }
    // The debug graphics can be large, and are not shown.
    const text = JSON.stringify(tick, (key, value: unknown) => key === 'debugGraphics' ? undefined : value);
    this.turns.set(moment, text);
    this.characters += text.length;
    if (this.characters <= this.maxCharacters * 1.1) return;
    for (const [oldest, {length}] of this.turns) {
      if (this.characters <= this.maxCharacters) {
        this.forgetBefore(oldest);
        break;
      }
      this.turns.delete(oldest);
      this.characters -= length;
    }
  }

  override state(id: number, moment: number) {
    const end = this.ends.get(id);
    return super.state(id, moment) ?? (end && end.moment <= moment ? end.last : undefined);
  }

  override clear() {
    super.clear();
    this.ends.clear();
    this.turns.clear();
    this.characters = 0;
  }
}

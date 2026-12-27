import rules from '../../../lib/look/src/main/resources/bot-console.json';
import type {BattleEvent, BotState, TickEvent} from './protocol.js';

/** A field of an event. Its value is a text, fields of its own, or null when it is not set. */
export interface Field {
  name: string;
  value: string | null | Field[];
}

/** An event as one bot sees it. */
export interface BotEvent {
  turn: number;
  name: string;
  group: Group;
  /** The most important values. */
  summary: string;
  fields: Field[];
}

export type Group = 'scans' | 'bullets' | 'collisions' | 'deaths' | 'turns';

interface Rule {
  group: Group;
  concerns?: string[];
  name?: Record<string, string>;
  fields: string[];
  summary: string[];
}

export const GROUPS = rules.groups as Group[];
// A recording can hold any name, also those that every object has, such as "constructor".
const RULES = new Map(Object.entries(rules.events as Record<string, Rule>));
const OWN_BULLETS_IN = new Map(Object.entries(rules.bullets.ownBulletsIn));

const isObject = (value: unknown): value is Record<string, unknown> => typeof value === 'object' && value !== null;
const at = (value: unknown, path: string) =>
  path.split('.').reduce<unknown>((parent, name) => isObject(parent) ? parent[name] : undefined, value);
const textOf = (value: unknown) => value === undefined || value === null ? null : String(value);

const eventsOf = ({events, turnNumber}: TickEvent) =>
  events.filter(event => (event as {turnNumber?: number}).turnNumber === turnNumber);
const hasDied = (event: BattleEvent, id: number) => event.type === 'BotDeathEvent' && event.victimId === id;

/** The groups of events each bot has in a turn. A bot that was destroyed in an earlier turn has none. */
export function groupsIn(tick: TickEvent): Map<number, Set<Group>> {
  const groups = new Map<number, Set<Group>>();
  const events = eventsOf(tick);
  for (const {id, energy} of tick.botStates) if (energy >= 0) groups.set(id, new Set(['turns']));
  for (const event of events) if (event.type === 'BotDeathEvent') groups.set(event.victimId, new Set(['turns']));
  for (const event of events) {
    const rule = RULES.get(event.type);
    if (!rule) continue;
    const ids = rule.concerns?.map(path => at(event, path) as number) ?? groups.keys();
    for (const id of ids) groups.get(id)?.add(rule.group);
  }
  return groups;
}

/** The events a bot has in a turn, with the turn itself first. */
export function eventsFor(id: number, tick: TickEvent, nameOf: (id: number) => string | undefined): BotEvent[] {
  const events = eventsOf(tick);
  const isThere = tick.botStates.some(bot => bot.id === id && bot.energy >= 0) || events.some(event => hasDied(event, id));
  if (!isThere) return [];

  const bot = (value: unknown) => {
    const name = nameOf(value as number);
    return name === undefined ? String(value) : `${value} (${name})`;
  };
  const fieldsOf = (values: unknown, names: string[]): Field[] => names.flatMap((name): Field[] => {
    const value = at(values, name);
    if (rules.bots.includes(name)) return value === id || !textOf(value) ? [] : [{name, value: bot(value)}];
    if (rules.bullets.in.includes(name)) return [{name, value: fieldsOf(value, rules.bullets.fields)}];
    const entry = OWN_BULLETS_IN.get(name);
    if (!entry) return [{name, value: textOf(value)}];
    const own = Array.isArray(value) ? value.filter(bullet => at(bullet, 'ownerId') === id) : [];
    return own.length ? [{name, value: own.map(bullet => ({name: entry, value: fieldsOf(bullet, rules.bullets.fields)}))}] : [];
  });

  const all: {type: string}[] = [{...tick, type: 'TickEvent'}, ...events];
  return all.flatMap(event => {
    const rule = RULES.get(event.type);
    if (!rule || rule.concerns && !rule.concerns.some(path => at(event, path) === id)) return [];
    const ownName = Object.entries(rule.name ?? {}).find(([field]) => at(event, field) === id)?.[1];
    const fields = fieldsOf(event, rule.fields);
    return [{turn: tick.turnNumber, name: ownName ?? event.type, group: rule.group, summary: summaryOf(rule.summary, fields), fields}];
  });
}

/** The parts whose field is shown and set. A list gives the number of its entries. */
function summaryOf(parts: string[], shown: Field[]) {
  return parts.flatMap(part => {
    const path = /\{(.+)\}/.exec(part)![1]!;
    const value = path.split('.').reduce<Field['value'] | undefined>((fields, name) =>
      Array.isArray(fields) ? fields.find(field => field.name === name)?.value : undefined, shown);
    if (value === undefined || value === null) return [];
    return [part.replace(`{${path}}`, () => Array.isArray(value) ? String(value.length) : shorten(value))];
  }).join(' · ');
}

/** Cuts decimals to one. A whole number has none. */
const shorten = (text: string) => /^-?\d+\.\d+$/.test(text) ? Number(text).toFixed(1) : text;

export const PROPERTY_NAMES = rules.properties.map(([name]) => name!);

/** The values of the properties in the same order as their names, with null for those that are not set. */
export function propertyValues(tick: TickEvent, state: BotState): (string | null)[] {
  const values = {...state, roundNumber: tick.roundNumber, turnNumber: tick.turnNumber};
  return rules.properties.map(([, key]) => textOf(at(values, key!)));
}

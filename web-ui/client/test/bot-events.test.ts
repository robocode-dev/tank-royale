import {readFileSync} from 'node:fs';
import {describe, expect, it} from 'vitest';
import {eventsFor, type Field, groupsIn, PROPERTY_NAMES, propertyValues} from '../src/bot-events.js';
import type {BattleEvent, TickEvent} from '../src/protocol.js';
import {bot, tick} from './server.js';

type FieldList = [string, string | null | FieldList][];

interface Example {
  about: string;
  botId: number;
  tick: TickEvent;
  events: {name: string; summary: string; fields?: FieldList}[];
  properties?: Record<string, string | null>;
}

/** The Swing client is tested with the same examples. */
const examples = JSON.parse(
  readFileSync(new URL('../../../lib/look/src/test/resources/bot-events.json', import.meta.url), 'utf8')) as Example[];
const listOf = (fields: Field[]): FieldList => fields.map(({name, value}) => [name, Array.isArray(value) ? listOf(value) : value]);
const nameOf = (id: number) => `Bot${id} 1.0`;

describe('the events and properties of a bot', () => {
  it.each(examples.map(example => [example.about, example] as const))('WEB-020: Positive: as in the Swing client: %s', (_, example) => {
    const events = eventsFor(example.botId, example.tick, nameOf);
    expect(events.map(({name, summary}) => ({name, summary}))).toEqual(example.events.map(({name, summary}) => ({name, summary})));
    example.events.forEach(({fields}, index) => {
      if (fields) expect(listOf(events[index]!.fields)).toEqual(fields);
    });
    expect([...new Set(events.map(({group}) => group))].sort()).toEqual([...groupsIn(example.tick).get(example.botId) ?? []].sort());
  });

  it('WEB-022: Positive: the properties are those of the Swing client', () => {
    const {tick, botId, properties} = examples.find(example => example.properties)!;
    expect(PROPERTY_NAMES).toEqual(Object.keys(properties!));
    expect(propertyValues(tick, tick.botStates.find(({id}) => id === botId)!)).toEqual(Object.values(properties!));
  });

  it('WEB-020: Negative: events in a recording that are not as they should be do no harm', () => {
    const odd = [{type: 'constructor'}, {type: 'BulletFiredEvent'}, {type: 'BulletHitBotEvent', victimId: 1},
      {type: 'ScannedBotEvent', scannedByBotId: 1, scannedBotId: {}, energy: [1]}];
    const turn = tick(1, {botStates: [bot(1)], bulletStates: [], events: odd.map(event => ({...event, turnNumber: 1})) as unknown as BattleEvent[]});
    expect(eventsFor(1, turn, () => undefined).map(({name}) => name)).toEqual(['TickEvent', 'HitByBulletEvent', 'ScannedBotEvent']);
    expect([...groupsIn(turn).keys()]).toEqual([1]);
  });
});

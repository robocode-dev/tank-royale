import {describe, expect, it} from 'vitest';
import {BattleLog, LiveLog} from '../src/battle-log.js';
import type {Group} from '../src/bot-events.js';
import type {TickEvent} from '../src/protocol.js';
import {bot, killed, scan, tick, wall} from './server.js';

const ALL = new Set<Group>(['scans', 'bullets', 'collisions', 'deaths', 'turns']);
const SOME = new Set<Group>(['collisions', 'deaths']);
const names = new Map([[1, {name: 'Corners', version: '1.0'}], [2, {name: 'Walls', version: '2.0'}]]);

function logOf(ticks: TickEvent[]) {
  const read: number[] = [];
  const log = new BattleLog(moment => {
    read.push(moment);
    return ticks[moment];
  });
  ticks.forEach((turn, moment) => log.add(turn, moment, turn.turnNumber === 1, names));
  return {log, read};
}

const namesOf = (entries: ReturnType<BattleLog['events']>) => entries.map(({moment, round, event}) => `${moment} ${event?.name ?? `round ${round}`}`);

describe('the log of a battle', () => {
  const ticks = [
    tick(1, {events: [scan(1, 1, 2)]}), tick(2, {events: [wall(2, 1), wall(2, 2)]}), tick(3), tick(4, {botStates: [bot(2)], events: [killed(1, 4)]}),
    tick(5, {botStates: [bot(2)], events: [wall(5, 2)]}), tick(1, {roundNumber: 2, events: [wall(1, 1)]}),
  ];

  it('WEB-021: Positive: the events until any turn are found, with the rounds they belong to', () => {
    const {log} = logOf(ticks);
    expect(namesOf(log.events(1, -1, 5, ALL, 99))).toEqual(['0 round 1', '0 TickEvent', '0 ScannedBotEvent', '1 TickEvent', '1 BotHitWallEvent',
      '2 TickEvent', '3 TickEvent', '3 DeathEvent', '5 round 2', '5 TickEvent', '5 BotHitWallEvent']);
    expect(namesOf(log.events(1, -1, 3, SOME, 99))).toEqual(['0 round 1', '1 BotHitWallEvent', '3 DeathEvent']);
    expect(namesOf(log.events(1, 1, 5, SOME, 99))).toEqual(['3 DeathEvent', '5 round 2', '5 BotHitWallEvent']);
    expect(namesOf(log.events(1, -1, 5, ALL, 3))).toEqual(['5 round 2', '5 TickEvent', '5 BotHitWallEvent']);
    expect(log.events(3, -1, 5, ALL, 99)).toEqual([]);
    expect([0, 1].map(moment => log.hasEvents(1, moment, SOME))).toEqual([false, true]);
  });

  it('WEB-021: Positive: only the turns that are shown are read', () => {
    const {log, read} = logOf(Array.from({length: 5000}, (_, index) => tick(index + 1, {events: index === 1000 ? [wall(1001, 1)] : []})));
    expect(log.events(1, -1, 4999, SOME, 150).length).toBe(2);
    expect(read).toEqual([1000, 0]);
  });

  it('WEB-022: Positive: the state of a destroyed bot is the last one it had', () => {
    const {log} = logOf(ticks);
    const found = (id: number, moment: number) => {
      const {tick, isDestroyed} = log.state(id, moment)!;
      return [tick.roundNumber, tick.turnNumber, isDestroyed];
    };
    expect([1, 2, 3, 4, 5].map(moment => found(1, moment))).toEqual([[1, 2, false], [1, 3, false], [1, 3, true], [1, 3, true], [2, 1, false]]);
    expect(found(2, 4)).toEqual([1, 5, false]);
    expect(log.state(3, 5)).toBeUndefined();
  });

  it('WEB-021: Negative: a long live battle keeps a limited number of turns, the newest ones', () => {
    const length = JSON.stringify(tick(100)).length;
    const log = new LiveLog(length * 100);
    for (let turn = 1; turn <= 1000; turn++) log.add(tick(turn), turn, turn === 1, names);
    const kept = log.events(1, -1, 1000, ALL, 9999);
    expect(kept.length).toBeGreaterThanOrEqual(99);
    expect(kept.length).toBeLessThanOrEqual(111);
    expect(kept.at(-1)!.moment).toBe(1000);
    expect(log.state(1, 1000)!.tick.turnNumber).toBe(1000);
    log.clear();
    expect(log.events(1, -1, 1000, ALL, 9999)).toEqual([]);
  });

  it('WEB-022: Positive: the last values of a destroyed bot are kept for longer than its turns', () => {
    const log = new LiveLog(JSON.stringify(tick(100)).length * 20);
    log.add(tick(1, {botStates: [bot(1, {energy: 7}), bot(2)]}), 1, true, names);
    log.add(tick(2, {botStates: [bot(2)], events: [killed(1, 2)]}), 2, false, names);
    for (let turn = 3; turn <= 500; turn++) log.add(tick(turn, {botStates: [bot(2)]}), turn, false, names);
    const {state, isDestroyed, tick: last} = log.state(1, 500)!;
    expect([state.energy, isDestroyed, last.turnNumber]).toEqual([7, true, 1]);
  });
});

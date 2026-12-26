import {describe, expect, it} from 'vitest';
import {Battle, DEFAULT_COLORS, type Happening} from '../src/battle.js';
import type {TickEvent} from '../src/protocol.js';
import {momentAt} from '../src/scene/view.js';
import {placesIn} from '../src/standing.js';
import {bot, bullet, killed, tick} from './server.js';

const after = (...ticks: TickEvent[]) => {
  const battle = new Battle();
  ticks.forEach(message => battle.receive(message));
  return battle;
};

const happenings = (battle: Battle): Happening[] => battle.latest!.happenings;

describe('Unit: what happens in a turn', () => {
  it('Unit: a bot is destroyed where it last was, in its own colors', () => {
    const battle = after(
      tick(1, {botStates: [bot(1), bot(2, {x: 640, y: 480, bodyColor: '#FF0000'})]}),
      tick(2, {botStates: [bot(1)], events: [killed(2)]}));
    expect(happenings(battle)).toEqual([
      {kind: 'death', x: 640, y: 480, victimId: 2, colors: ['#FF0000', ...DEFAULT_COLORS.slice(1)]}]);
  });

  it('Unit: an event of a newer server is left out', () => {
    const unknown = {type: 'SomethingNewEvent'} as unknown as TickEvent['events'][number];
    expect(happenings(after(tick(1, {events: [unknown]})))).toEqual([]);
  });

  it('Unit: collisions are where the bot that was hit is', () => {
    const battle = after(tick(1, {events: [{type: 'BotHitWallEvent', victimId: 2}, {type: 'BotHitBotEvent', botId: 1, victimId: 2}]}));
    expect(happenings(battle)).toEqual([{kind: 'botAtWall', x: 200, y: 200}, {kind: 'ram', x: 200, y: 200}]);
  });
});

describe('Unit: turns', () => {
  it('Unit: only the latest turns are kept', () => {
    const battle = after(...Array.from({length: 300}, (_, i) => tick(i + 1)));
    expect(battle.turns).toHaveLength(90);
    expect(battle.turns[0]!.number).toBe(211);
  });

  it('Unit: a color with transparency is used without it, and a missing color is the standard one', () => {
    const [state] = after(tick(1, {botStates: [bot(1, {bodyColor: '#11223380', turretColor: '#abc8'})]})).latest!.bots;
    expect(state!.colors.slice(0, 3)).toEqual(['#112233', '#abc', DEFAULT_COLORS[2]]);
  });

  it('Unit: a new battle forgets the old one', () => {
    const battle = after(tick(1));
    const key = battle.roundKey;
    battle.receive({type: 'GameStartedEventForObserver', gameSetup: battle.setup, participants: [{id: 1, name: 'New', version: '1'}]});
    battle.receive(tick(1));
    expect(battle.names.get(1)!.name).toBe('New');
    expect(battle.roundKey).toBeGreaterThan(key);
  });
});

describe('Unit: the moment between two turns', () => {
  const battle = after(
    tick(1, {botStates: [bot(1, {x: 100, direction: 350})], bulletStates: [bullet(1), bullet(2)]}),
    tick(2, {botStates: [bot(1, {x: 108, direction: 10})], bulletStates: [bullet(1, {x: 317})]}));

  it('Unit: bots and bullets are on their way, and a bot turns the short way round', () => {
    const {bots, bullets} = momentAt(battle.turns, 1.5);
    expect(bots[0]!.x).toBe(104);
    expect((bots[0]!.direction + 360) % 360).toBeCloseTo(0);
    expect(bullets[0]!.x).toBe(308.5);
  });

  it('Unit: a bullet that is gone in the next turn flies on until then', () => {
    expect(momentAt(battle.turns, 1.5).bullets[1]!.x).toBe(308.5);
    expect(momentAt(battle.turns, 2).bullets).toHaveLength(1);
  });

  it('Unit: there is nothing before the first turn', () => {
    expect(momentAt([], 5)).toEqual({turns: [], part: 0, bots: [], bullets: []});
  });
});

describe('Unit: the standing', () => {
  it('Unit: the most energy comes first, and the first destroyed last', () => {
    const battle = after(
      tick(1, {botStates: [bot(1), bot(2), bot(3), bot(4)]}),
      tick(5, {botStates: [bot(1, {energy: 40}), bot(3), bot(4)], events: [killed(2)]}),
      tick(9, {botStates: [bot(1, {energy: 40}), bot(3, {energy: 60})], events: [killed(4)]}));
    expect(placesIn(battle).map(({id}) => id)).toEqual([3, 1, 4, 2]);
    expect(placesIn(battle).map(({isDestroyed}) => isDestroyed)).toEqual([false, false, true, true]);
  });

  it('Unit: a bot that was destroyed in an earlier round is back', () => {
    const battle = after(tick(1), tick(2, {botStates: [bot(1)], events: [killed(2)]}), tick(1, {roundNumber: 2}));
    expect(placesIn(battle).every(({isDestroyed}) => !isDestroyed)).toBe(true);
  });
});

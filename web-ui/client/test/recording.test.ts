import {Blob as NodeBlob} from 'node:buffer';
import {gzipSync} from 'node:zlib';
import {expect, it} from 'vitest';
import type {Battle} from '../src/battle.js';
import {Playback} from '../src/playback.js';
import {Recording} from '../src/recording.js';
import {bot, bullet, ended, killed, recorded, SETUP, started, tick} from './server.js';

const read = (content: Uint8Array, maxBytes?: number) => Recording.read(new NodeBlob([content]) as unknown as Blob, maxBytes);

const SECONDS = 1 / 60;
const TURNS = 300;

/** Two rounds where everything moves, a bullet flies all the way and a bot is destroyed early. */
const moving = [1, 2].flatMap(roundNumber => [
  {type: 'RoundStartedEvent', roundNumber},
  ...Array.from({length: TURNS}, (_, index) => {
    const turn = index + 1;
    const isLast = turn === TURNS;
    const bots = [1, 2, 3].filter(id => !(id === 3 && turn >= 40) && !(id === 2 && isLast))
      .map(id => bot(id, {x: 100 * id + turn, speed: id, turnRate: turn % 7, bodyColor: turn > 50 ? '#112233' : '#445566'}));
    return tick(turn, {
      roundNumber, botStates: bots, bulletStates: [bullet(roundNumber, {x: turn * 3})],
      events: turn === 40 ? [killed(3)] : isLast ? [killed(2)] : [],
    });
  }),
  {type: 'RoundEndedEventForObserver'},
]);

const stateOf = ({setup, round, phase, names, turns, destroyed, colors}: Battle) =>
  structuredClone({setup, round, phase, names, turns, destroyed, colors});

it.each([['compressed', gzipSync], ['uncompressed', (content: Buffer) => content]] as const)(
  'WEB-009: Positive: the names, the arena, the rounds and the results are read from a %s file', async (_, pack) => {
    const recording = await read(pack(recorded(started(), ...moving, ended)));
    expect(recording.length).toBe(2 * TURNS);
    expect(recording.rounds).toEqual([{number: 1, first: 0, last: TURNS - 1}, {number: 2, first: TURNS, last: 2 * TURNS - 1}]);
    expect(recording.end?.results[0]?.name).toBe('Walls');
    const {battle} = new Playback(recording);
    expect(battle.setup).toEqual(SETUP);
    expect([...battle.names.values()].map(({name}) => name)).toEqual(['Corners', 'Walls', 'Bot 3']);
  });

it('WEB-009: Positive: a recording that began during a battle gets an arena with room for the bots', async () => {
  const from = (x: number, y: number) => read(recorded(tick(500, {botStates: [bot(1, {x, y})]}), tick(501)));
  const small = new Playback(await from(300, 300));
  expect(small.battle.setup).toMatchObject({arenaWidth: 800, arenaHeight: 600});
  expect(small.turn).toBe(500);
  expect(small.battle.names.get(1)?.name).toBe('Bot 1');
  expect(new Playback(await from(1182, 990)).battle.setup).toMatchObject({arenaWidth: 1200, arenaHeight: 1100});
});

it('WEB-009: Positive: a recording without results stops at its last turn', async () => {
  const playback = new Playback(await read(recorded(started(), tick(1), tick(2), {type: 'GameAbortedEvent'})));
  playback.play();
  for (let picture = 0; picture < 20; picture++) playback.advance(SECONDS);
  expect([playback.turn, playback.isPlaying, playback.hasFinished, playback.battle.phase]).toEqual([2, false, true, 'running']);
});

it('WEB-010: Positive: a turn is the same whether it is played to or gone to', async () => {
  const recording = await read(recorded(started(), ...moving, ended));
  for (const index of [0, 5, 63, 64, 89, 90, 154, 200, TURNS - 1, TURNS, TURNS + 45, 2 * TURNS - 1]) {
    const played = new Playback(recording);
    for (let turn = 0; turn < index; turn++) played.step(1);
    const wanted = stateOf(played.battle);
    const jumped = new Playback(recording);
    jumped.goTo(2 * TURNS - 3);
    jumped.goTo(index);
    expect(stateOf(jumped.battle), `turn ${index} from later`).toEqual(wanted);
    const back = new Playback(recording);
    back.goTo(index + 1);
    back.step(-1);
    if (index < 2 * TURNS - 1) expect(stateOf(back.battle), `turn ${index} from the next`).toEqual(wanted);
  }
});

it('WEB-010: Positive: it plays at the chosen speed and pauses at a whole turn without later turns', async () => {
  const playback = new Playback(await read(recorded(started(), ...moving)));
  playback.turnsPerSecond = 60;
  playback.play();
  for (let picture = 0; picture < 61; picture++) playback.advance(SECONDS * 0.995);
  expect(playback.position).toBeCloseTo(60.695);
  playback.pause();
  expect([playback.position, playback.turn, playback.battle.latest?.number]).toEqual([61, 62, 62]);
  playback.advance(1);
  expect(playback.position).toBe(61);
});

it('WEB-010: Positive: the end of a round and the beginning of the next are shown at the highest speed too', async () => {
  const playback = new Playback(await read(recorded(started(), ...moving, ended)));
  playback.turnsPerSecond = 1000;
  playback.play();
  const shown: number[] = [];
  while (playback.isPlaying) {
    playback.advance(0.1);
    shown.push(playback.position);
  }
  expect(shown).toEqual(expect.arrayContaining([TURNS - 1, TURNS, 2 * TURNS - 1]));
  expect([playback.battle.phase, playback.battle.results[0]?.name]).toEqual(['ended', 'Walls']);
  playback.play();
  expect([playback.position, playback.battle.phase]).toEqual([0, 'running']);
});

it('WEB-010: Positive: the turns where bots were destroyed are known, and which of them ended a round', async () => {
  const {losses} = await read(recorded(started(), ...moving));
  expect(losses).toEqual([
    {index: 39, names: ['Bot 3'], endsRound: false}, {index: TURNS - 1, names: ['Walls'], endsRound: true},
    {index: TURNS + 39, names: ['Bot 3'], endsRound: false}, {index: 2 * TURNS - 1, names: ['Walls'], endsRound: true},
  ]);
});

it('WEB-010: Negative: no turn before the first or after the last is shown', async () => {
  const playback = new Playback(await read(recorded(started(), tick(1), tick(2))));
  playback.step(-1);
  expect(playback.turn).toBe(1);
  playback.goTo(99);
  playback.step(1);
  expect(playback.turn).toBe(2);
});

const whole = gzipSync(recorded(started(), ...moving, ended));
it.each([
  ['empty', new Uint8Array()],
  ['text', Buffer.from('Hello\nworld\n')],
  ['another kind of JSON', Buffer.from('{"type": "something"}\n[1]\n5\n')],
  ['null on a line', Buffer.from('null\n')],
  ['without turns', recorded(started(), ended)],
  ['compressed but cut off', whole.subarray(0, whole.length / 2)],
  ['with half a last line', recorded(started(), tick(1), tick(2)).subarray(0, -20)],
  ['a bot without a place', recorded(started(), {...tick(1), botStates: [{id: 1}]})],
  ['an arena without end', recorded({...started(), gameSetup: {...SETUP, arenaWidth: 1e15}}, tick(1))],
  ['an arena below nothing', recorded({...started(), gameSetup: {...SETUP, arenaHeight: -5}}, tick(1))],
  ['a bot far away and no arena', recorded({...tick(1), botStates: [bot(1, {x: 1e300})]})],
  ['a turn without events', recorded(started(), {...tick(1), events: undefined})],
] as const)('WEB-011: Negative: a file that is %s is damaged', async (_, content) => {
  await expect(read(content)).rejects.toMatchObject({reason: 'damaged'});
});

it('WEB-011: Negative: a file that is too large is refused before it is all in memory', async () => {
  await expect(read(whole, 100_000)).rejects.toMatchObject({reason: 'tooLarge'});
});

import {describe, expect, it} from 'vitest';
import {Playhead} from '../src/playhead.js';

/** Turns arrive at a pace, and pictures are drawn 60 times a second. Gives the moments shown. */
function play(playhead: Playhead, turnsPerSecond: number, seconds: number, from = 0, jitterMillis = 0) {
  const shown: number[] = [];
  let turn = Math.floor(from * turnsPerSecond);
  for (let picture = 0; picture < seconds * 60; picture++) {
    const now = from + picture / 60;
    while (turn / turnsPerSecond + (turn % 2) * jitterMillis / 1000 <= now) playhead.onTurn(++turn, now * 1000);
    playhead.advance(1 / 60);
    shown.push(playhead.position);
  }
  return {shown, newest: turn};
}

describe('Unit: the moment shown', () => {
  for (const pace of [5, 30, 60, 120]) {
    it(`Unit: it glides without steps, close behind the newest turn, at ${pace} turns a second`, () => {
      const {shown, newest} = play(new Playhead(), pace, 6, 0, pace === 30 ? 10 : 0);
      const steps = shown.slice(180).map((position, i) => position - shown[179 + i]!);
      expect(Math.min(...steps)).toBeGreaterThan(0);
      expect(Math.max(...steps)).toBeLessThan(pace / 60 * 2);
      expect(newest - shown.at(-1)!).toBeLessThan(Math.max(3, pace * 0.1));
    });
  }

  it('Unit: it never goes beyond the newest turn, and reaches it when the battle is paused', () => {
    const playhead = new Playhead();
    const {newest} = play(playhead, 30, 2);
    for (let i = 0; i < 60; i++) playhead.advance(1 / 60);
    expect(playhead.position).toBe(newest);
  });

  it('Unit: it jumps to the newest turn when it has fallen far behind', () => {
    const playhead = new Playhead();
    play(playhead, 30, 1);
    playhead.onTurn(500, 20000);
    playhead.advance(1 / 60);
    expect(playhead.position).toBeGreaterThan(498);
  });

  it('Unit: a new round begins at its first turn', () => {
    const playhead = new Playhead();
    play(playhead, 30, 1);
    playhead.restart();
    playhead.onTurn(1, 5000);
    expect(playhead.position).toBe(1);
  });
});

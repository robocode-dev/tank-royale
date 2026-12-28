import {expect, it} from 'vitest';
import {loudnessAt} from '../src/scene/hearing.js';

it('Unit: the battle is as loud when the player turns the view around as before', () => {
  expect(loudnessAt(1477, 'top')).toBe(0.8);
  expect(loudnessAt(1477, 'free')).toBe(0.8);
  expect(loudnessAt(100, 'free')).toBe(1);
});

it('Unit: beside a bot, what is near is louder than what is far away, which can still be heard', () => {
  expect([100, 380, 5000].map(distance => loudnessAt(distance, 'follow'))).toEqual([1, 0.5, 0.4]);
});

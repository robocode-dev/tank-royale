import type {Camera} from './view.js';

/** How loud a battle is that is seen as a whole, which the Swing client uses as well. */
const WHOLE_BATTLE = 0.8;
/** Beside a bot, what happens far away is quieter, but never so quiet that the sound seems to be turned down. */
const FAR_AWAY = 0.4;

/** From 0 to 1. Turning the view around must not turn the sound down, so distance only matters beside a bot or close by. */
export function loudnessAt(distance: number, camera: Camera): number {
  if (camera === 'top' || camera === 'side') return WHOLE_BATTLE;
  return Math.min(1, Math.max(camera === 'follow' ? FAR_AWAY : WHOLE_BATTLE, 190 / distance));
}

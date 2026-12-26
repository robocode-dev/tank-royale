export const RADIANS = Math.PI / 180;

export const between = (from: number, to: number, part: number) => from + (to - from) * part;

/** Between two directions in degrees, the short way round. */
export const turnBetween = (from: number, to: number, part: number) =>
  from + ((((to - from + 540) % 360) + 360) % 360 - 180) * part;

/** The same number between 0 and 1 for the same seed, so that debris looks the same in every picture. */
export function scatter(seed: number) {
  const value = Math.sin(seed * 127.1) * 43758.5453;
  return value - Math.floor(value);
}

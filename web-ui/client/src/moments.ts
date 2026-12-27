/** The number of things until and with a moment, in a list with the earliest first. */
export function countUntil(length: number, momentAt: (index: number) => number, moment: number) {
  let [low, high] = [0, length];
  while (low < high) {
    const middle = (low + high) >> 1;
    if (momentAt(middle) <= moment) low = middle + 1;
    else high = middle;
  }
  return low;
}

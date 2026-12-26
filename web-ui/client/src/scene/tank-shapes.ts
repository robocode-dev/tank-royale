import * as THREE from 'three';

/*
 * The shapes of a tank, in arena units with the front along the x axis. The proportions are those of the Tank Royale logo.
 */

/** Half the distance between the first and the last wheel. */
const HALF_WHEELBASE = 12.3;
const TRACK_RADIUS = 4.85;
export const WHEEL_RADIUS = 3.9;
export const TRACK_LENGTH = 4 * HALF_WHEELBASE + 2 * Math.PI * TRACK_RADIUS;
export const LUGS = 14;
export const WHEELS = [-12.3, -4.1, 4.1, 12.3];
/** The distance from the middle of the tank to the middle of each track. */
export const TRACK_OFFSET = 13.15;
export const TRACK_HEIGHT = TRACK_RADIUS + 0.48;
export const GUN_HEIGHT = 18.2;
export const RADAR_HEIGHT = 27.3;

/** Where a lug is on its track, given how far along the track it is: x, y and angle. */
export function placeOnTrack(distance: number): [number, number, number] {
  const straight = 2 * HALF_WHEELBASE;
  const curve = Math.PI * TRACK_RADIUS;
  let left = ((distance % TRACK_LENGTH) + TRACK_LENGTH) % TRACK_LENGTH;
  if (left < straight) return [-HALF_WHEELBASE + left, TRACK_RADIUS, 0];
  left -= straight;
  if (left < curve) {
    const angle = left / TRACK_RADIUS;
    return [HALF_WHEELBASE + Math.sin(angle) * TRACK_RADIUS, Math.cos(angle) * TRACK_RADIUS, -angle];
  }
  left -= curve;
  if (left < straight) return [HALF_WHEELBASE - left, -TRACK_RADIUS, Math.PI];
  left -= straight;
  const angle = left / TRACK_RADIUS;
  return [-HALF_WHEELBASE - Math.sin(angle) * TRACK_RADIUS, -Math.cos(angle) * TRACK_RADIUS, Math.PI - angle];
}

function polygon(points: [number, number][]) {
  return new THREE.Shape(points.map(([x, y]) => new THREE.Vector2(x, y)));
}

/** A shape seen from the side, made as wide as given and centred. */
function extrude(shape: THREE.Shape, width: number, bevel = 0) {
  const depth = width - 2 * bevel;
  return new THREE.ExtrudeGeometry(shape, {
    depth, bevelEnabled: bevel > 0, bevelSize: bevel, bevelThickness: bevel, bevelOffset: -bevel, bevelSegments: 2,
    curveSegments: 16,
  }).translate(0, 0, -depth / 2);
}

function rounded<T extends THREE.Path>(path: T, radius: number): T {
  path.moveTo(-HALF_WHEELBASE, radius);
  path.lineTo(HALF_WHEELBASE, radius);
  path.absarc(HALF_WHEELBASE, 0, radius, Math.PI / 2, -Math.PI / 2, true);
  path.lineTo(-HALF_WHEELBASE, -radius);
  path.absarc(-HALF_WHEELBASE, 0, radius, -Math.PI / 2, Math.PI / 2, true);
  return path;
}

function belt() {
  const shape = rounded(new THREE.Shape(), TRACK_RADIUS - 0.35);
  shape.holes.push(rounded(new THREE.Path(), WHEEL_RADIUS));
  return extrude(shape, 9.5);
}

/** A flattened, hollow bowl that opens forward. */
function dish() {
  const depth = 5;
  const steps = 14;
  const outline: THREE.Vector2[] = [];
  for (let i = 0; i <= steps; i++) outline.push(new THREE.Vector2(i / steps, -(1 - (i / steps) ** 2) * depth));
  for (let i = steps; i >= 0; i--) {
    outline.push(new THREE.Vector2(i / steps * 0.93, -(1 - (i / steps) ** 2) * (depth - 0.6)));
  }
  return new THREE.LatheGeometry(outline, 48).rotateZ(-Math.PI / 2).scale(1, 3.8, 8.9).translate(-0.72, 0, 0);
}

function rod(front: number, back: number, length: number, x: number) {
  return new THREE.CylinderGeometry(front, back, length, 24).rotateZ(Math.PI / 2).translate(x, GUN_HEIGHT, 0);
}

function wheel(radius: number, width: number, segments: number) {
  return new THREE.CylinderGeometry(radius, radius, width, segments).rotateX(Math.PI / 2);
}

export const createTankShapes = () => ({
  hull: extrude(polygon([[-12.5, 3], [12, 3], [15, 7.5], [15, 11.5], [-15, 11.5], [-15, 7.5]]), 16, 0.6),
  deck: extrude(polygon([[-15.85, 10.9], [15.85, 10.9], [15.85, 14.6], [-8.64, 14.6], [-15.85, 11.8]]), 24.5, 0.5),
  turret: extrude(polygon([[-9.36, 14.4], [6.5, 14.4], [6.5, 22.2], [-4.8, 22.2], [-9.36, 18.3]]), 15.84, 0.8),
  gun: [rod(2.5, 2.7, 5.8, 9.4), rod(1.45, 1.6, 11, 17.4), rod(2.1, 2.1, 2.6, 23.2)],
  mast: new THREE.CylinderGeometry(2.88, 2.88, 2.4, 24).translate(0, 23.2, 0),
  dish: dish().translate(0, RADAR_HEIGHT, 0),
  belt: belt(),
  lug: new THREE.BoxGeometry(4.1, 0.95, 9.7),
  wheel: wheel(WHEEL_RADIUS, 9.7, 24),
  hub: wheel(1.3, 9.84, 12),
  bolt: new THREE.BoxGeometry(5.8, 0.9, 9.78),
});

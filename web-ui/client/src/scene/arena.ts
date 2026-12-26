import * as THREE from 'three';
import {scatter} from './maths.js';

const WALL_WIDTH = 12;
const WALL_HEIGHT = 13;
/** Squares on the floor measure this many units, which makes distances readable. */
const SQUARE = 100;
const MAX_TEXTURE = 2048;

/** These large flat parts are matt, which is much cheaper to draw, and glow faintly to make up for the missing highlights. */
const matt = (color: string, map: THREE.Texture | null = null) =>
  new THREE.MeshLambertMaterial({color, map, emissive: new THREE.Color(0.012, 0.012, 0.0125)});

function floorPicture(width: number, height: number) {
  const canvas = document.createElement('canvas');
  const scale = MAX_TEXTURE / Math.max(width, height);
  canvas.width = Math.round(width * scale);
  canvas.height = Math.round(height * scale);
  const context = canvas.getContext('2d')!;
  context.fillStyle = '#3d3d41';
  context.fillRect(0, 0, canvas.width, canvas.height);
  const size = SQUARE * scale;
  for (let column = 0; column * SQUARE < width; column++) {
    for (let row = 0; row * SQUARE < height; row++) {
      context.fillStyle = (column + row) % 2 ? 'rgba(255,255,255,.022)' : 'rgba(0,0,0,.03)';
      // The squares are counted from the lower left corner, where the arena's coordinates begin.
      context.fillRect(column * size, canvas.height - (row + 1) * size, size, size);
    }
  }
  context.strokeStyle = 'rgba(255,255,255,.1)';
  context.lineWidth = 2;
  context.beginPath();
  for (let x = SQUARE; x < width; x += SQUARE) {
    context.moveTo(x * scale, 0);
    context.lineTo(x * scale, canvas.height);
  }
  for (let y = SQUARE; y < height; y += SQUARE) {
    context.moveTo(0, canvas.height - y * scale);
    context.lineTo(canvas.width, canvas.height - y * scale);
  }
  context.stroke();
  for (let i = 0; i < 9000; i++) {
    context.fillStyle = `rgba(0,0,0,${scatter(i) * 0.09})`;
    context.fillRect(scatter(i + 0.3) * canvas.width, scatter(i + 0.7) * canvas.height, 2 + scatter(i + 0.1) * 5, 2);
  }
  const texture = new THREE.CanvasTexture(canvas);
  texture.colorSpace = THREE.SRGBColorSpace;
  texture.anisotropy = 4;
  return texture;
}

/** The floor and the walls around it, with the middle of the arena in the middle of the scene. */
export function createArena(width: number, height: number) {
  const group = new THREE.Group();
  const add = (shape: THREE.BufferGeometry, material: THREE.Material, x: number, y: number, z: number) => {
    const mesh = new THREE.Mesh(shape, material);
    mesh.position.set(x, y, z);
    mesh.castShadow = mesh.receiveShadow = true;
    group.add(mesh);
    return mesh;
  };
  const flat = (w: number, d: number) => new THREE.PlaneGeometry(w, d).rotateX(-Math.PI / 2);

  add(flat(9000, 9000), matt('#1d1d1f'), 0, -14, 0).castShadow = false;
  add(new THREE.BoxGeometry(width + 40, 13, height + 40), matt('#2a2a2c'), 0, -7, 0);
  add(flat(width, height), matt('#ffffff', floorPicture(width, height)), 0, 0, 0).castShadow = false;

  const wall = matt('#55555a');
  const top = new THREE.MeshBasicMaterial({color: '#85888f'});
  const place = (x: number, z: number, w: number, d: number) => {
    add(new THREE.BoxGeometry(w, WALL_HEIGHT, d), wall, x, WALL_HEIGHT / 2, z);
    const cap = add(new THREE.BoxGeometry(w - 9, 0.8, d - 9), top, x, WALL_HEIGHT + 0.2, z);
    cap.castShadow = cap.receiveShadow = false;
  };
  for (const side of [-1, 1]) {
    place(0, side * (height + WALL_WIDTH) / 2, width + 2 * WALL_WIDTH, WALL_WIDTH);
    place(side * (width + WALL_WIDTH) / 2, 0, WALL_WIDTH, height);
  }
  return group;
}

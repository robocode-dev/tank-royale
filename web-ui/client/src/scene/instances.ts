import * as THREE from 'three';

const HIDDEN = new THREE.Matrix4().makeScale(0, 0, 0);

/** Many copies of one shape that are drawn together, each with its own place and color. */
export class Instances {
  readonly mesh: THREE.InstancedMesh;
  private used = 0;

  constructor(parent: THREE.Object3D, shape: THREE.BufferGeometry, material: THREE.Material, readonly capacity: number,
              hasShadow = true) {
    this.mesh = new THREE.InstancedMesh(shape, material, capacity);
    this.mesh.frustumCulled = false;
    this.mesh.castShadow = this.mesh.receiveShadow = hasShadow;
    this.mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    // The colors must be there before the first picture, or the material is made without them.
    this.mesh.setColorAt(0, new THREE.Color('#ffffff'));
    for (let i = 0; i < capacity; i++) this.mesh.setMatrixAt(i, HIDDEN);
    parent.add(this.mesh);
  }

  /** Starts over, for things whose number changes from picture to picture. */
  clear() {
    this.used = 0;
  }

  /** Adds one more and returns its number, or -1 when there is no room. */
  add(place: THREE.Matrix4, color: THREE.Color): number {
    if (this.used >= this.capacity) return -1;
    this.mesh.setMatrixAt(this.used, place);
    this.mesh.setColorAt(this.used, color);
    return this.used++;
  }

  /** Shows what has been added since `clear`. */
  finish() {
    this.mesh.count = this.used;
    this.changed();
    if (this.mesh.instanceColor) this.mesh.instanceColor.needsUpdate = true;
  }

  place(index: number, place: THREE.Matrix4 | null) {
    this.mesh.setMatrixAt(index, place ?? HIDDEN);
  }

  paint(index: number, color: THREE.Color) {
    this.mesh.setColorAt(index, color);
    this.mesh.instanceColor!.needsUpdate = true;
  }

  changed() {
    this.mesh.instanceMatrix.needsUpdate = true;
  }
}

const position = new THREE.Vector3();
const rotation = new THREE.Quaternion();
const angles = new THREE.Euler();
const scale = new THREE.Vector3();

/** Puts together a place from a position, angles and sizes. The result is overwritten by the next call with `target`. */
export function compose(target: THREE.Matrix4, x: number, y: number, z: number, pitch: number, heading: number,
                        roll: number, width: number, height = width, depth = width) {
  return target.compose(position.set(x, y, z), rotation.setFromEuler(angles.set(pitch, heading, roll, 'YXZ')),
    scale.set(width, height, depth));
}

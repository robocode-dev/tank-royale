import * as THREE from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import type {Battle, Bot, Bullet, Turn} from '../battle.js';
import {createArena} from './arena.js';
import {Effects} from './effects.js';
import {between, RADIANS, turnBetween} from './maths.js';
import {Tanks} from './tanks.js';

/** `free` is where the viewer has turned the camera to. */
export type Camera = 'top' | 'side' | 'follow' | 'free';

export interface Label {
  id: number;
  x: number;
  y: number;
}

export interface ViewListener {
  onCamera(camera: Camera): void;
  onPick(botId: number): void;
}

const BACKGROUND = '#1b1b1f';
const MIN_TANKS = 24;

/** The bots and bullets at the moment shown, somewhere between two turns. */
export function momentAt(turns: Turn[], position: number): {turns: Turn[]; part: number; bots: Bot[]; bullets: Bullet[]} {
  let last = turns.length - 1;
  while (last > 0 && turns[last]!.number > position) last--;
  const now = turns[last];
  if (!now) return {turns: [], part: 0, bots: [], bullets: []};
  const next = turns[last + 1];
  const until = turns.slice(0, last + 1);
  if (!next || position <= now.number) return {turns: until, part: 0, bots: now.bots, bullets: now.bullets};

  const part = (position - now.number) / (next.number - now.number);
  const nextBots = new Map(next.bots.map(bot => [bot.id, bot]));
  const nextBullets = new Map(next.bullets.map(bullet => [bullet.id, bullet]));
  return {
    turns: until,
    part,
    bots: now.bots.map(bot => {
      const to = nextBots.get(bot.id);
      return to ? {
        ...bot,
        x: between(bot.x, to.x, part),
        y: between(bot.y, to.y, part),
        direction: turnBetween(bot.direction, to.direction, part),
        gunDirection: turnBetween(bot.gunDirection, to.gunDirection, part),
        radarDirection: turnBetween(bot.radarDirection, to.radarDirection, part),
        rolled: [between(bot.rolled[0], to.rolled[0], part), between(bot.rolled[1], to.rolled[1], part)],
      } : bot;
    }),
    bullets: now.bullets.map(bullet => {
      const to = nextBullets.get(bullet.id);
      if (to) {
        return {...bullet, x: between(bullet.x, to.x, part), y: between(bullet.y, to.y, part),
          distance: between(bullet.distance, to.distance, part)};
      }
      // It hits something before the next turn, so it flies on until then.
      const flown = (20 - 3 * bullet.power) * part;
      return {...bullet, x: bullet.x + Math.cos(bullet.direction * RADIANS) * flown,
        y: bullet.y + Math.sin(bullet.direction * RADIANS) * flown, distance: bullet.distance + flown};
    }),
  };
}

/** Draws a battle as one 3D scene that is seen from several places. */
export class View {
  camera: Camera = 'top';
  selected?: number;
  showRadar = true;
  private readonly renderer: THREE.WebGLRenderer;
  private readonly scene = new THREE.Scene();
  private readonly eye = new THREE.PerspectiveCamera(36, 1, 4, 20000);
  private readonly controls: OrbitControls;
  private readonly sun = new THREE.DirectionalLight('#fffaf4', 3);
  private readonly ring: THREE.Mesh;
  private readonly projected = new THREE.Vector3();
  private readonly wantedEye = new THREE.Vector3();
  private readonly wantedTarget = new THREE.Vector3();
  private readonly prefersLessMotion = matchMedia('(prefers-reduced-motion: reduce)').matches;
  private battlefield?: {width: number; height: number; arena: THREE.Group; tanks: Tanks; effects: Effects};
  private bots: Bot[] = [];
  private width = 1;
  private height = 1;
  private jumps = true;
  private secondsUnderWay = 0;
  private pressedAt?: {x: number; y: number};

  /** Throws when the browser cannot show 3D. */
  constructor(private readonly canvas: HTMLCanvasElement, private readonly listener: ViewListener) {
    this.renderer = new THREE.WebGLRenderer({canvas, antialias: true, powerPreference: 'high-performance'});
    this.renderer.shadowMap.enabled = true;
    this.renderer.shadowMap.type = THREE.PCFShadowMap;
    this.renderer.toneMapping = THREE.NeutralToneMapping;
    this.scene.background = new THREE.Color(BACKGROUND);

    this.scene.add(new THREE.HemisphereLight('#f0f0f0', '#303030', 1.9), this.sun);
    this.sun.castShadow = true;
    this.sun.shadow.mapSize.set(4096, 4096);
    this.sun.shadow.bias = -0.0004;
    this.sun.shadow.normalBias = 0.8;

    this.ring = new THREE.Mesh(new THREE.RingGeometry(27, 30, 56).rotateX(-Math.PI / 2),
      new THREE.MeshBasicMaterial({color: '#00cc00', transparent: true, opacity: 0.95, depthWrite: false}));
    this.scene.add(this.ring);

    this.controls = new OrbitControls(this.eye, canvas);
    this.controls.maxPolarAngle = 1.5;
    this.controls.minDistance = 70;
    this.controls.enableDamping = false;
    this.controls.addEventListener('start', () => {
      if (this.camera !== 'free') {
        this.camera = 'free';
        listener.onCamera('free');
      }
    });
    canvas.addEventListener('pointerdown', event => {
      this.pressedAt = {x: event.clientX, y: event.clientY};
    });
    canvas.addEventListener('click', event => this.onClick(event));
  }

  setCamera(camera: Camera) {
    this.camera = camera;
    this.secondsUnderWay = 0;
    this.jumps = this.prefersLessMotion;
  }

  setShadows(on: boolean) {
    this.sun.castShadow = on;
  }

  resize() {
    const {clientWidth: width, clientHeight: height} = this.canvas.parentElement!;
    if (width < 2 || height < 2 || (width === this.width && height === this.height)) return;
    this.width = width;
    this.height = height;
    this.renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
    this.renderer.setSize(width, height, false);
    this.eye.aspect = width / height;
    this.eye.updateProjectionMatrix();
    this.jumps = true;
  }

  /** Draws the battle at a moment, given as a turn number with a fraction. */
  draw(battle: Battle, position: number, seconds: number) {
    const {turns, part, bots, bullets} = momentAt(battle.turns, position);
    const field = this.prepare(battle.setup.arenaWidth, battle.setup.arenaHeight, bots);
    this.bots = bots;
    field.tanks.show(bots, this.showRadar);
    field.effects.show(turns, part, bots, bullets, this.eye.position);

    const selected = bots.find(({id}) => id === this.selected);
    this.ring.visible = selected !== undefined;
    if (selected) this.ring.position.set(selected.x - field.width / 2, 0.9, field.height / 2 - selected.y);

    this.moveCamera(field.width, field.height, selected ?? bots[0], seconds);
    this.renderer.render(this.scene, this.eye);
  }

  /** Where the names of the bots belong on the screen. */
  labels(): Label[] {
    if (!this.battlefield) return [];
    const {width, height} = this.battlefield;
    const isTop = this.camera === 'top';
    return this.bots.flatMap(({id, x, y}) => {
      const at = this.projected.set(x - width / 2, isTop ? 18 : 36, height / 2 - y - (isTop ? 25 : 0)).project(this.eye);
      if (at.z >= 1 || Math.abs(at.x) > 1.1) return [];
      return {id, x: (at.x + 1) / 2 * this.width, y: (1 - at.y) / 2 * this.height};
    });
  }

  /** How a sound at a place in the arena is heard from the camera: from the left (-1) to the right (1), and how loud. */
  hear(x: number, y: number): {pan: number; volume: number} {
    const {width = 0, height = 0} = this.battlefield ?? {};
    const at = this.projected.set(x - width / 2, 17, height / 2 - y);
    const distance = at.distanceTo(this.eye.position);
    at.project(this.eye);
    const side = (at.z < 1 ? at.x : -at.x) * 0.8;
    return {
      pan: Math.max(-0.8, Math.min(0.8, side)),
      volume: this.camera === 'top' || this.camera === 'side' ? 0.8 : Math.max(0.12, Math.min(1, 190 / distance)),
    };
  }

  private prepare(width: number, height: number, bots: Bot[]) {
    const old = this.battlefield;
    const isSameArena = old?.width === width && old.height === height;
    if (old && isSameArena && old.tanks.hasRoomFor(bots)) return old;

    if (old) {
      for (const group of [old.arena, old.tanks.group, old.effects.group]) {
        this.scene.remove(group);
        dispose(group);
      }
    }
    const field = {
      width, height, arena: createArena(width, height),
      tanks: new Tanks(Math.max(MIN_TANKS, bots.length * 2), width / 2, height / 2),
      effects: new Effects(width / 2, height / 2),
    };
    this.scene.add(field.arena, field.tanks.group, field.effects.group);

    const size = Math.max(width, height);
    this.scene.fog = new THREE.Fog(BACKGROUND, size * 1.9, size * 4.2);
    this.controls.maxDistance = size * 2.6;
    const direction = new THREE.Vector3(-560, 950, 420).normalize();
    this.sun.position.copy(direction.multiplyScalar(size * 1.2));
    const reach = Math.hypot(width, height) / 2 + 60;
    Object.assign(this.sun.shadow.camera,
      {left: -reach, right: reach, top: reach, bottom: -reach, near: size * 0.1, far: size * 2.3});
    this.sun.shadow.camera.updateProjectionMatrix();
    if (!isSameArena) this.jumps = true;
    this.battlefield = field;
    return field;
  }

  private moveCamera(width: number, height: number, bot: Bot | undefined, seconds: number) {
    const place = this.placeOf(width, height, bot);
    if (place) {
      const [eye, target] = place;
      this.secondsUnderWay += seconds;
      // It speeds up on its way to a fixed place, or the last bit of turning would drag on.
      const speed = this.camera === 'follow' ? 5 : 4.5 + 12 * this.secondsUnderWay;
      const part = this.jumps ? 1 : 1 - Math.exp(-seconds * speed);
      this.eye.position.lerp(this.wantedEye.set(...eye), part);
      this.controls.target.lerp(this.wantedTarget.set(...target), part);
      this.jumps = false;
    }
    this.controls.update();
  }

  private placeOf(width: number, height: number, bot: Bot | undefined):
    [[number, number, number], [number, number, number]] | undefined {
    const slope = Math.tan(this.eye.fov * RADIANS / 2);
    const aspect = this.width / this.height;
    switch (this.camera) {
      case 'top': {
        // Room for the walls, and above for the names. The looking direction is a bit off straight down to keep north up.
        const distance = Math.max((height / 2 + 80) / slope, (width / 2 + 40) / (slope * aspect));
        return [[0, distance, -21.5], [0, 0, -22]];
      }
      case 'side': {
        const distance = Math.max((width / 2 + 110) / (slope * aspect) + height * 0.33, height * 1.18);
        return [[0, distance * 0.4, distance * 0.93], [0, -20, height * 0.07]];
      }
      case 'follow': {
        if (!bot) return undefined;
        const direction = bot.direction * RADIANS;
        const [ahead, side] = [Math.cos(direction), -Math.sin(direction)];
        const [x, z] = [bot.x - width / 2, height / 2 - bot.y];
        return [[x - ahead * 135, 82, z - side * 135], [x + ahead * 50, 12, z + side * 50]];
      }
      case 'free':
        return undefined;
    }
  }

  private onClick({clientX, clientY}: MouseEvent) {
    // The end of a drag that turned the camera is also a click.
    if (!this.pressedAt || Math.hypot(clientX - this.pressedAt.x, clientY - this.pressedAt.y) > 5) return;
    const {left, top} = this.canvas.getBoundingClientRect();
    const raycaster = new THREE.Raycaster();
    raycaster.setFromCamera(new THREE.Vector2(
      (clientX - left) / this.width * 2 - 1, 1 - (clientY - top) / this.height * 2), this.eye);
    const id = this.battlefield?.tanks.pick(raycaster);
    if (id !== undefined) this.listener.onPick(id);
  }
}

function dispose(group: THREE.Object3D) {
  group.traverse(object => {
    if (!(object instanceof THREE.Mesh)) return;
    if (object instanceof THREE.InstancedMesh) object.dispose();
    (object.geometry as THREE.BufferGeometry).dispose();
    for (const material of [object.material].flat() as THREE.Material[]) {
      if (material instanceof THREE.MeshLambertMaterial) material.map?.dispose();
      material.dispose();
    }
  });
}

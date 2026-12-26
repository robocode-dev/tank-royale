import * as THREE from 'three';
import type {Bot, Bullet, Happening, Turn} from '../battle.js';
import {compose, Instances} from './instances.js';
import {RADIANS, scatter} from './maths.js';
import {GUN_HEIGHT} from './tank-shapes.js';

const BULLET_HEIGHT = 17.8;
const MAX_BULLETS = 256;
const MAX_FLASHES = 220;
const MAX_CHIPS = 420;
const MAX_PUFFS = 420;
const MAX_TAIL = 95;
/** From the middle of a bot to the end of its gun. */
const MUZZLE = 25.5;

/** How many turns the effects last. */
const FLASH_TURNS = 4;
const SPARK_TURNS = 12;
const HIT_TURNS = 25;
const EXPLOSION_TURNS = 66;
const WRECK_TURNS = 62;

/** The colors an explosion goes through, as in the Swing client. */
const FADE = ['#c0c0c0', '#ffffff', '#ffff00', '#ffc800', '#7f3300', '#787878', '#646464', '#505050', '#464646',
  '#3c3c3c', '#323232', '#282828', '#1e1e1e', '#141414', '#0a0a0a', '#000000'].map(color => new THREE.Color(color));

const ADDITIVE = {transparent: true, depthWrite: false, blending: THREE.AdditiveBlending} as const;
const PALE = new THREE.Color('#b4b8ff');

/** Light that fades from its middle: a disc that faces the camera, or a pool on the floor. */
function softLight(strength: number, facesCamera: boolean) {
  return new THREE.ShaderMaterial({
    ...ADDITIVE,
    uniforms: {uStrength: {value: strength}},
    vertexShader: `
      varying vec2 vPlace;
      varying vec3 vColor;
      void main() {
        vColor = instanceColor;
        ${facesCamera ? `
        vPlace = position.xy;
        vec4 p = modelViewMatrix * instanceMatrix * vec4(0., 0., 0., 1.);
        p.xy += position.xy * length(instanceMatrix[0].xyz);` : `
        vPlace = position.xz;
        vec4 p = modelViewMatrix * instanceMatrix * vec4(position, 1.);`}
        gl_Position = projectionMatrix * p;
      }`,
    fragmentShader: `
      uniform float uStrength;
      varying vec2 vPlace;
      varying vec3 vColor;
      void main() {
        float out_ = length(vPlace);
        if (out_ > 1.) discard;
        float a = 1. - out_;
        gl_FragColor = vec4(vColor, uStrength * a * a);
        #include <colorspace_fragment>
      }`,
  });
}

const puffMaterial = () => new THREE.ShaderMaterial({
  transparent: true,
  depthWrite: false,
  vertexShader: `
    attribute float aOpacity;
    varying float vOpacity;
    varying vec3 vColor, vNormalView, vToEye;
    void main() {
      vOpacity = aOpacity;
      vColor = instanceColor;
      vec4 p = modelViewMatrix * instanceMatrix * vec4(position, 1.);
      vNormalView = normalize(normalMatrix * normal);
      vToEye = normalize(-p.xyz);
      gl_Position = projectionMatrix * p;
    }`,
  fragmentShader: `
    varying float vOpacity;
    varying vec3 vColor, vNormalView, vToEye;
    void main() {
      float facing = clamp(dot(normalize(vNormalView), normalize(vToEye)), 0., 1.);
      gl_FragColor = vec4(vColor * (.72 + .4 * facing), vOpacity * (.5 + .5 * smoothstep(0., .55, facing)));
      #include <colorspace_fragment>
    }`,
});

interface Puff {
  x: number;
  y: number;
  z: number;
  age: number; // 0 to 1
  radius: number;
  distance: number;
}

/** Draws bullets, shots, hits and explosions. Everything follows from the turns, so nothing is remembered between pictures. */
export class Effects {
  readonly group = new THREE.Group();
  private readonly bullets: Instances;
  private readonly tails: Instances;
  private readonly halos: Instances;
  private readonly pools: Instances;
  private readonly flashes: Instances;
  private readonly chips: Instances;
  private readonly puffs: Instances;
  private readonly puffOpacity = new THREE.InstancedBufferAttribute(new Float32Array(MAX_PUFFS), 1);
  private readonly lights = new Map<string, THREE.Color>();
  private readonly at = new THREE.Matrix4();
  private readonly color = new THREE.Color();
  private puffList: Puff[] = [];

  constructor(private readonly halfWidth: number, private readonly halfHeight: number) {
    const glowing = (opacity: number) => new THREE.MeshBasicMaterial({...ADDITIVE, opacity});
    const many = (shape: THREE.BufferGeometry, material: THREE.Material, count: number, hasShadow = false) =>
      new Instances(this.group, shape, material, count, hasShadow);

    this.bullets = many(new THREE.SphereGeometry(1, 14, 10), new THREE.MeshBasicMaterial(), MAX_BULLETS);
    this.tails = many(new THREE.CylinderGeometry(1, 0.05, 1, 10, 1, true).rotateZ(-Math.PI / 2).translate(-0.5, 0, 0),
      glowing(0.42), MAX_BULLETS);
    this.halos = many(new THREE.PlaneGeometry(2, 2), softLight(0.95, true), MAX_BULLETS);
    this.pools = many(new THREE.PlaneGeometry(2, 2).rotateX(-Math.PI / 2), softLight(0.34, false), MAX_BULLETS);
    this.flashes = many(new THREE.SphereGeometry(1, 18, 12), glowing(0.55), MAX_FLASHES);
    this.chips = many(new THREE.BoxGeometry(1, 1, 1),
      new THREE.MeshStandardMaterial({roughness: 0.6, metalness: 0.15}), MAX_CHIPS, true);

    this.puffOpacity.setUsage(THREE.DynamicDrawUsage);
    this.puffs = many(new THREE.SphereGeometry(1, 28, 18).setAttribute('aOpacity', this.puffOpacity), puffMaterial(),
      MAX_PUFFS);
  }

  /**
   * @param turns the latest turns up to the one shown
   * @param part how far the picture is from the last of the turns to the next, from 0 to 1
   */
  show(turns: Turn[], part: number, bots: Bot[], bullets: Bullet[], camera: THREE.Vector3) {
    const all = [this.bullets, this.tails, this.halos, this.pools, this.flashes, this.chips, this.puffs];
    all.forEach(instances => instances.clear());
    this.puffList = [];

    bullets.forEach(bullet => this.showBullet(bullet));
    const now = turns.at(-1);
    if (now) {
      const byId = new Map(bots.map(bot => [bot.id, bot]));
      for (const turn of turns) {
        const age = now.number - turn.number + part;
        if (age < EXPLOSION_TURNS) {
          turn.happenings.forEach(happening => this.showHappening(happening, turn, age, byId, camera));
        }
      }
    }
    this.finishPuffs();
    all.forEach(instances => instances.finish());
  }

  private showBullet(bullet: Bullet) {
    const x = bullet.x - this.halfWidth;
    const z = this.halfHeight - bullet.y;
    const direction = bullet.direction * RADIANS;
    const radius = 1.7 + bullet.power * 0.75;
    this.bullets.add(compose(this.at, x, BULLET_HEIGHT, z, 0, 0, 0, radius), this.color.set(bullet.color));

    const light = this.lightOf(bullet.color);
    this.halos.add(compose(this.at, x, BULLET_HEIGHT, z, 0, 0, 0, radius * 3.6), light);
    this.pools.add(compose(this.at, x, 0.8, z, 0, 0, 0, radius * 7), light);
    this.tails.add(compose(this.at, x - Math.cos(direction) * radius * 0.75, BULLET_HEIGHT,
      z + Math.sin(direction) * radius * 0.75, 0, direction, 0, Math.min(MAX_TAIL, bullet.distance) || 0.01,
      radius * 0.8, radius * 0.8), light);
  }

  /** A dark bullet keeps its dark core but gets pale light, so it can still be seen. */
  private lightOf(value: string) {
    let light = this.lights.get(value);
    if (!light) {
      light = new THREE.Color(value);
      const strongest = Math.max(light.r, light.g, light.b);
      light.multiplyScalar(1 / Math.max(strongest, 0.001));
      light.lerpColors(PALE, light, Math.min(1, strongest / 0.16));
      if (this.lights.size > 500) this.lights.clear(); // a bot can change its colors all the time
      this.lights.set(value, light);
    }
    return light;
  }

  private showHappening(happening: Happening, turn: Turn, age: number, bots: Map<number, Bot>, camera: THREE.Vector3) {
    let x = happening.x - this.halfWidth;
    let z = this.halfHeight - happening.y;
    const seed = turn.number + happening.x;
    switch (happening.kind) {
      case 'fire': {
        const bot = bots.get(happening.botId);
        if (bot && age < FLASH_TURNS) this.showShot(bot, happening.power, age);
        break;
      }
      case 'hit': {
        // The burst follows the bot that was hit.
        const before = turn.bots.find(({id}) => id === happening.victimId);
        const now = bots.get(happening.victimId);
        if (before && now) {
          x += now.x - before.x;
          z -= now.y - before.y;
        }
        if (age < SPARK_TURNS) this.showSparks(x, z, seed, age);
        this.puff(x, 17, z, 2, 20, HIT_TURNS, age, camera);
        break;
      }
      case 'clash':
      case 'bulletAtWall':
        this.puff(x, 17, z, 2, 20, HIT_TURNS, age, camera);
        break;
      case 'death': {
        const id = happening.victimId;
        const offset = (value: number) => 20 * (1 - Math.sqrt(value)) * (value * 997 % 1 > 0.5 ? 1 : -1);
        for (let i = 0; i < 15; i++) {
          const random = (n: number) => scatter(id * 13.7 + i * 4.1 + n);
          this.puff(x + (i ? offset(random(1)) : 0), 15 + (i ? Math.abs(offset(random(2))) : 0),
            z + (i ? offset(random(3)) : 0), 3, 30, 50, age - Math.floor(random(4) * 15), camera);
        }
        if (age < WRECK_TURNS) this.showWreck(x, z, id * 17, age, happening.colors);
        break;
      }
    }
  }

  private showShot(bot: Bot, power: number, age: number) {
    const direction = bot.gunDirection * RADIANS;
    const strength = 1 - age / FLASH_TURNS;
    for (let i = 0; i < 5; i++) {
      const out = MUZZLE + i * (1.5 + age);
      const size = (2.6 - i * 0.42) * (0.5 + strength) + power * 0.25;
      this.flashes.add(compose(this.at, bot.x - this.halfWidth + Math.cos(direction) * out, GUN_HEIGHT,
        this.halfHeight - bot.y - Math.sin(direction) * out, 0, 0, 0, size),
        this.color.set(i < 2 ? '#fff1c4' : '#ff9a3c').multiplyScalar(strength * 0.9));
    }
  }

  private showSparks(x: number, z: number, seed: number, age: number) {
    for (let i = 0; i < 7; i++) {
      const a = scatter(seed * 1.31 + i * 78.233);
      const b = scatter(seed * 2.17 + i * 39.425 + 5);
      const out = 1.5 * (0.4 + b) * age;
      const height = 17 + (2.2 + 3 * b) * age - 0.16 * age * age;
      if (height < 0.5) continue;
      compose(this.at, x + Math.cos(a * 6.283) * out, height, z + Math.sin(a * 6.283) * out, age * a, age * b, 0,
        (1 - age / SPARK_TURNS) * (1 + 2.4 * b));
      this.chips.add(this.at, this.color.set('#ffc27a'));
    }
  }

  /** A destroyed bot breaks into pieces in its own colors, which land on the floor and disappear after a while. */
  private showWreck(x: number, z: number, seed: number, age: number, colors: readonly string[]) {
    const mix = [0, 0, 0, 0, 1, 1, 1, 4, 4, 3, 2]; // mostly body, then turret, tracks, gun and radar
    const left = Math.min(1, (WRECK_TURNS - age) / 12);
    for (let i = 0; i < 34; i++) {
      const a = scatter(seed * 1.31 + i * 78.233);
      const b = scatter(seed * 2.17 + i * 39.425 + 5);
      const c = scatter(seed * 0.71 + i * 12.989 + 9);
      const rise = 1.6 + 2.9 * b;
      const landsAfter = (rise + Math.sqrt(rise * rise + 10.4)) / 0.32;
      const flown = Math.min(age, landsAfter);
      const hasLanded = age >= landsAfter;
      const out = (0.5 + 1.7 * c) * flown;
      const size = 2 + 3.6 * c * b + 1.2 * a;
      const height = size * (0.35 + 0.5 * b);
      compose(this.at, x + Math.cos(a * 6.283) * out,
        Math.max(height / 2, 17 + rise * flown - 0.16 * flown * flown), z + Math.sin(a * 6.283) * out,
        hasLanded ? 0 : flown * a * 0.6, c * 6 + flown * 0.2 * b, hasLanded ? 0 : flown * b * 0.6,
        size * (0.8 + a) * left, height * left, size * (0.6 + 0.6 * c) * left);
      this.chips.add(this.at, this.color.set(colors[mix[Math.floor(b * 7919 % 1 * mix.length)]!]!));
    }
  }

  private puff(x: number, y: number, z: number, from: number, to: number, turns: number, age: number,
               camera: THREE.Vector3) {
    if (age < 0 || age >= turns) return;
    const part = age / turns;
    this.puffList.push({x, y, z, age: part, radius: from + (to - from) * part,
      distance: (x - camera.x) ** 2 + (y - camera.y) ** 2 + (z - camera.z) ** 2});
  }

  private finishPuffs() {
    // Translucent things must be drawn from the back to the front.
    this.puffList.sort((a, b) => b.distance - a.distance);
    for (const {x, y, z, age, radius} of this.puffList) {
      const step = Math.floor(age * (FADE.length - 1));
      const index = this.puffs.add(compose(this.at, x, y, z, 0, 0, 0, radius),
        this.color.lerpColors(FADE[step]!, FADE[step + 1]!, age));
      if (index < 0) break;
      this.puffOpacity.array[index] = 1 - age;
    }
    this.puffOpacity.needsUpdate = true;
  }
}

import * as THREE from 'three';
import type {Bot, BotColors} from '../battle.js';
import {compose, Instances} from './instances.js';
import {RADIANS} from './maths.js';
import {type BeamMaterial, createBeamMaterial, createBeamShape} from './radar-beam.js';
import {
  createTankShapes, LUGS, placeOnTrack, RADAR_HEIGHT, TRACK_HEIGHT, TRACK_LENGTH, TRACK_OFFSET, WHEEL_RADIUS, WHEELS,
} from './tank-shapes.js';

interface Tank {
  index: number;
  root: THREE.Group;
  hull: THREE.Group;
  gun: THREE.Group;
  radar: THREE.Group;
  beam: THREE.Mesh<THREE.BufferGeometry, BeamMaterial>;
  materials: THREE.MeshStandardMaterial[]; // body, turret, radar and gun
  colors: BotColors | null;
}

const WHITE = new THREE.Color('#ffffff');
const metal = (metalness = 0.15, roughness = 0.55) => new THREE.MeshStandardMaterial({metalness, roughness});
const matt = () => new THREE.MeshLambertMaterial();

/** Draws the bots. Turning parts are objects of their own; the many small parts of the tracks are drawn together. */
export class Tanks {
  readonly group = new THREE.Group();
  private readonly tanks = new Map<number, Tank>();
  private readonly shapes = createTankShapes();
  private readonly beamShape = createBeamShape();
  private readonly parts: {belt: Instances; lug: Instances; wheel: Instances; hub: Instances; bolt: Instances};
  private readonly ground = new THREE.Matrix4();
  private readonly part = new THREE.Matrix4();
  private readonly whole = new THREE.Matrix4();
  private readonly color = new THREE.Color();

  constructor(private readonly capacity: number, private readonly halfWidth: number, private readonly halfHeight: number) {
    const {belt, lug, wheel, hub, bolt} = this.shapes;
    const tracks = capacity * 2;
    this.parts = {
      belt: new Instances(this.group, belt, matt(), tracks),
      lug: new Instances(this.group, lug, matt(), tracks * LUGS),
      wheel: new Instances(this.group, wheel, metal(0.45, 0.4), tracks * WHEELS.length),
      hub: new Instances(this.group, hub, metal(0.5, 0.35), tracks * WHEELS.length),
      bolt: new Instances(this.group, bolt, matt(), tracks * WHEELS.length),
    };
  }

  /** `false` when there are more bots than there is room for, and a larger one has to be made. */
  hasRoomFor(bots: Bot[]) {
    return this.tanks.size + bots.filter(({id}) => !this.tanks.has(id)).length <= this.capacity;
  }

  show(bots: Bot[], showRadar: boolean) {
    const shown = new Set<number>();
    for (const bot of bots) {
      const tank = this.tanks.get(bot.id) ?? this.create(bot.id);
      shown.add(bot.id);
      this.paint(tank, bot.colors);
      tank.root.visible = true;
      tank.root.position.set(bot.x - this.halfWidth, 0, this.halfHeight - bot.y);
      tank.hull.rotation.y = bot.direction * RADIANS;
      tank.gun.rotation.y = bot.gunDirection * RADIANS;
      tank.radar.rotation.y = bot.radarDirection * RADIANS;
      tank.beam.visible = showRadar && Math.abs(bot.radarSweep) > 0.05;
      tank.beam.rotation.y = (bot.radarDirection - bot.radarSweep / 2) * RADIANS;
      tank.beam.material.uniforms.uHalfSweep!.value =
        Math.sign(bot.radarSweep) * Math.max(0.006, Math.abs(bot.radarSweep) * RADIANS / 2);
      this.placeTracks(tank, bot);
    }
    for (const [id, tank] of this.tanks) {
      if (!shown.has(id) && tank.root.visible) this.hide(tank);
    }
    Object.values(this.parts).forEach(part => part.changed());
  }

  /** The bot at a place on the screen. */
  pick(raycaster: THREE.Raycaster): number | undefined {
    const visible = [...this.tanks].filter(([, tank]) => tank.root.visible);
    const hit = raycaster.intersectObjects(visible.flatMap(([, {hull, gun, radar}]) => [hull, gun, radar]), true)[0];
    return hit?.object.userData.botId as number | undefined;
  }

  private create(id: number): Tank {
    const materials = [metal(), metal(), metal(), metal(0.45)];
    const [body, turret, radarMaterial, gunMaterial] = materials as [
      THREE.MeshStandardMaterial, THREE.MeshStandardMaterial, THREE.MeshStandardMaterial, THREE.MeshStandardMaterial];
    radarMaterial.side = THREE.DoubleSide;

    const group = (...parts: [THREE.BufferGeometry, THREE.Material][]) => {
      const result = new THREE.Group();
      for (const [shape, material] of parts) {
        const mesh = new THREE.Mesh(shape, material);
        mesh.castShadow = mesh.receiveShadow = true;
        mesh.userData.botId = id;
        result.add(mesh);
      }
      return result;
    };
    const {shapes} = this;
    const hull = group([shapes.hull, body], [shapes.deck, body]);
    const gun = group([shapes.turret, turret],
      ...shapes.gun.map((shape): [THREE.BufferGeometry, THREE.Material] => [shape, gunMaterial]));
    const radar = group([shapes.mast, radarMaterial], [shapes.dish, radarMaterial]);

    const beam = new THREE.Mesh(this.beamShape, createBeamMaterial(this.halfWidth, this.halfHeight));
    beam.frustumCulled = false;
    beam.position.y = RADAR_HEIGHT;
    beam.renderOrder = 2;

    const root = new THREE.Group();
    root.add(hull, gun, radar, beam);
    this.group.add(root);
    const tank = {index: this.tanks.size, root, hull, gun, radar, beam, materials, colors: null};
    this.tanks.set(id, tank);
    return tank;
  }

  private paint(tank: Tank, colors: BotColors) {
    if (tank.colors?.every((color, i) => color === colors[i])) return;
    tank.colors = colors;
    tank.materials.forEach((material, i) => material.color.set(colors[i]!));

    // A dark beam would not be seen
    const beam = (tank.beam.material.uniforms.uColor!.value as THREE.Color).set(colors[5]);
    const strongest = Math.max(beam.r, beam.g, beam.b);
    if (strongest < 0.25) beam.addScalar(0.25 - strongest);

    // The belt, lugs, wheels and hubs are all shades of the color of the tracks.
    const paintAll = (part: Instances, perTrack: number, shade: (color: THREE.Color) => THREE.Color) => {
      const color = shade(this.color.set(colors[4]));
      for (let i = 0; i < 2 * perTrack; i++) part.paint(tank.index * 2 * perTrack + i, color);
    };
    const {belt, lug, wheel, hub, bolt} = this.parts;
    paintAll(belt, 1, color => color.multiplyScalar(0.3));
    paintAll(lug, LUGS, color => color);
    paintAll(wheel, WHEELS.length, color => color.lerp(WHITE, 0.16));
    paintAll(hub, WHEELS.length, color => color.lerp(WHITE, 0.5));
    paintAll(bolt, WHEELS.length, color => color.multiplyScalar(0.35));
  }

  private placeTracks(tank: Tank, bot: Bot) {
    this.ground.makeRotationY(bot.direction * RADIANS)
      .setPosition(bot.x - this.halfWidth, 0, this.halfHeight - bot.y);
    const place = (x: number, y: number, z: number, angle: number) =>
      this.whole.multiplyMatrices(this.ground, compose(this.part, x, y, z, 0, 0, angle, 1));

    for (let side = 0; side < 2; side++) {
      const track = tank.index * 2 + side;
      const z = side === 0 ? -TRACK_OFFSET : TRACK_OFFSET;
      const rolled = bot.rolled[side]!;
      this.parts.belt.place(track, place(0, TRACK_HEIGHT, z, 0));
      for (let i = 0; i < LUGS; i++) {
        const [x, y, angle] = placeOnTrack(rolled + i * TRACK_LENGTH / LUGS);
        this.parts.lug.place(track * LUGS + i, place(x, TRACK_HEIGHT + y, z, angle));
      }
      WHEELS.forEach((x, i) => {
        const wheel = track * WHEELS.length + i;
        const at = place(x, TRACK_HEIGHT, z, -rolled / WHEEL_RADIUS + i);
        this.parts.wheel.place(wheel, at);
        this.parts.hub.place(wheel, at);
        this.parts.bolt.place(wheel, at);
      });
    }
  }

  private hide(tank: Tank) {
    tank.root.visible = false;
    for (let side = 0; side < 2; side++) {
      const track = tank.index * 2 + side;
      this.parts.belt.place(track, null);
      for (let i = 0; i < LUGS; i++) this.parts.lug.place(track * LUGS + i, null);
      for (let i = 0; i < WHEELS.length; i++) {
        for (const part of [this.parts.wheel, this.parts.hub, this.parts.bolt]) {
          part.place(track * WHEELS.length + i, null);
        }
      }
    }
  }
}

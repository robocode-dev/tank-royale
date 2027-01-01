import type {Happening} from './battle.js';

type Kind = 'fire' | 'hit' | 'clash' | 'botAtWall' | 'ram' | 'death';

/** The same six sounds as in the Swing client, with how loud each is and the shortest time between two of them. A test compares the numbers with the Swing client's. */
const SOUNDS: Record<Kind, {file: string; level: number; gap: number}> = {
  fire: {file: 'gunshot', level: 0.42, gap: 0.03},
  hit: {file: 'bullet_hit', level: 0.7, gap: 0.045},
  clash: {file: 'bullets_collision', level: 0.6, gap: 0.05},
  botAtWall: {file: 'wall_collision', level: 0.5, gap: 0.09},
  ram: {file: 'bots_collision', level: 0.6, gap: 0.09},
  death: {file: 'death', level: 1, gap: 0.05},
};
const MAX_AT_ONCE = 28;

/**
 * Plays what happens in the battle. Sounds have a direction and a distance, and a more powerful bullet sounds deeper, so
 * that twenty bots do not sound like one bot repeated.
 */
export class Sound {
  isOn = true;
  volume = 0.7; // 0 to 1
  private context?: AudioContext;
  private output?: GainNode;
  private readonly files = new Map<Kind, AudioBuffer>();
  private readonly lastPlayed = new Map<Kind, number>();
  private playing = 0;

  /** Browsers allow sound only after the person has clicked or pressed a key. */
  constructor(private readonly onReady: () => void) {
    const wake = () => {
      if (this.isOn) this.start();
    };
    document.addEventListener('pointerdown', wake, {capture: true});
    document.addEventListener('keydown', wake, {capture: true});
  }

  /** Some browsers have no sound for pages at all. The battle is then shown without it. */
  get isSupported() {
    return typeof AudioContext !== 'undefined';
  }

  get isReady() {
    return this.context?.state === 'running';
  }

  start() {
    if (!this.isSupported) return;
    if (!this.context) {
      const context = new AudioContext();
      const output = context.createGain();
      // Many sounds at once must not become noise.
      const limiter = new DynamicsCompressorNode(context, {threshold: -14, ratio: 8, attack: 0.002, release: 0.18});
      output.connect(limiter).connect(context.destination);
      context.onstatechange = this.onReady;
      this.context = context;
      this.output = output;
      for (const kind of Object.keys(SOUNDS) as Kind[]) void this.load(context, kind);
    }
    if (this.context.state === 'suspended') void this.context.resume();
  }

  /** Stops what is being played, for when the battle is shown somewhere else. */
  silence() {
    void this.context?.suspend();
  }

  play(happening: Happening, hear: (x: number, y: number) => {pan: number; volume: number}) {
    if (!this.isOn || !this.context || !this.output || !this.isReady || happening.kind === 'bulletAtWall') return;
    const {kind} = happening;
    const file = this.files.get(kind);
    const {level, gap} = SOUNDS[kind];
    const now = this.context.currentTime;
    if (!file || now - (this.lastPlayed.get(kind) ?? -1) < gap) return;
    if (this.playing >= MAX_AT_ONCE && kind !== 'death') return;
    this.lastPlayed.set(kind, now);
    this.output.gain.value = this.volume ** 2;

    const power = 'power' in happening ? happening.power / 3 : undefined;
    const {pan, volume} = hear(happening.x, happening.y);
    const source = new AudioBufferSourceNode(this.context, {
      buffer: file,
      playbackRate: (power === undefined ? 1 : 1.35 - 0.5 * power) * (0.95 + Math.random() * 0.1),
    });
    const loudness = new GainNode(this.context, {gain: volume * level * (power === undefined ? 1 : 0.55 + 0.45 * power)});
    const direction = new StereoPannerNode(this.context, {pan});
    source.connect(loudness).connect(direction).connect(this.output);
    this.playing++;
    source.onended = () => {
      this.playing--;
      direction.disconnect();
    };
    source.start();
  }

  private async load(context: AudioContext, kind: Kind) {
    const response = await fetch(`sounds/${SOUNDS[kind].file}.wav`);
    if (response.ok) this.files.set(kind, await context.decodeAudioData(await response.arrayBuffer()));
  }
}

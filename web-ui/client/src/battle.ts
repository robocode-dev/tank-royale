import type {BattleEvent, BotState, BulletState, GameSetup, Result, ServerMessage, TickEvent} from './protocol.js';

/** The colors of a bot in the order body, turret, radar, gun, tracks and scan arc. */
export type BotColors = readonly [string, string, string, string, string, string];

/** The same colors as in the Swing client for a bot that sets none. */
export const DEFAULT_COLORS: BotColors = ['#001199', '#0066CC', '#AAAAFF', '#888888', '#888888', '#FFFFFF'];
const DEFAULT_BULLET_COLOR = '#FFFFFF';

export interface Bot {
  id: number;
  x: number;
  y: number;
  /** Directions in degrees, counterclockwise from east. */
  direction: number;
  gunDirection: number;
  radarDirection: number;
  /** How far the radar turned in this turn, between -180 and 180 degrees. */
  radarSweep: number;
  energy: number;
  colors: BotColors;
  /** How far the left and the right track have rolled since the page began to follow the round. */
  rolled: readonly [number, number];
}

export interface Bullet {
  id: number;
  ownerId: number;
  x: number;
  y: number;
  direction: number;
  power: number;
  color: string;
  /** How far the bullet has flown, as far as the page knows. */
  distance: number;
}

/** Something that happened in a turn, at a place in the arena. */
export type Happening =
  | {kind: 'fire'; x: number; y: number; botId: number; power: number}
  | {kind: 'hit'; x: number; y: number; victimId: number; power: number}
  | {kind: 'clash' | 'bulletAtWall' | 'botAtWall' | 'ram'; x: number; y: number}
  | {kind: 'death'; x: number; y: number; victimId: number; colors: BotColors};

export interface Turn {
  number: number;
  bots: Bot[];
  bullets: Bullet[];
  happenings: Happening[];
}

export interface BotName {
  id: number;
  name: string;
  version: string;
}

export type BattlePhase = 'none' | 'running' | 'ended' | 'aborted';

/** Effects are drawn from earlier turns. The longest is the wreck of a bot, which lies there for 62 turns. */
export const TURNS_KEPT = 90;
const HALF_TRACK_DISTANCE = 13.15;
const DEFAULT_SETUP: GameSetup = {arenaWidth: 800, arenaHeight: 600, numberOfRounds: 1};

const color = (value: string | null | undefined, standard: string) =>
  value && /^#[\da-f]{3,8}$/i.test(value) ? (value.length > 5 ? value.slice(0, 7) : value.slice(0, 4)) : standard;

/** The state after a turn, without the turns before it. */
export interface BattleMemory {
  setup: GameSetup;
  round: number;
  names: [number, BotName][];
  latest: Turn[];
  destroyed: [number, number][];
  colors: [number, BotColors][];
}

/** What the page knows about the battle on the server, kept up to date by the server's messages. */
export class Battle {
  phase: BattlePhase = 'none';
  setup: GameSetup = DEFAULT_SETUP;
  round = 0;
  isPaused = false;
  results: Result[] = [];
  readonly names = new Map<number, BotName>();
  /** The latest turns of the round, oldest first and without gaps in the list, though turns may have been missed. */
  readonly turns: Turn[] = [];
  /** The turn each bot was destroyed in this round. */
  readonly destroyed = new Map<number, number>();
  readonly colors = new Map<number, BotColors>();
  /** Changes with every new round, so that a view knows when to start over. */
  roundKey = 0;

  get latest(): Turn | undefined {
    return this.turns.at(-1);
  }

  receive(message: ServerMessage) {
    switch (message.type) {
      case 'ServerHandshake':
        // The setup of the latest battle, which is still running if turns follow.
        this.reset(message.gameSetup ?? DEFAULT_SETUP);
        break;
      case 'GameStartedEventForObserver':
        this.reset(message.gameSetup);
        message.participants.forEach(({id, name, version}) => this.names.set(id, {id, name, version}));
        this.phase = 'running';
        break;
      case 'TickEventForObserver':
        this.addTurn(message);
        break;
      case 'GameEndedEventForObserver':
        this.phase = 'ended';
        this.results = message.results;
        break;
      case 'GameAbortedEvent':
        this.phase = 'aborted';
        break;
      case 'GamePausedEventForObserver':
        this.isPaused = true;
        break;
      case 'GameResumedEventForObserver':
        this.isPaused = false;
        break;
    }
  }

  remember(): BattleMemory {
    return {
      setup: this.setup, round: this.round, names: [...this.names], latest: this.turns.slice(-1),
      destroyed: [...this.destroyed], colors: [...this.colors],
    };
  }

  restore({setup, round, names, latest, destroyed, colors}: BattleMemory) {
    this.reset(setup);
    this.round = round;
    this.phase = 'running';
    this.turns.push(...latest);
    names.forEach(([id, name]) => this.names.set(id, name));
    destroyed.forEach(([id, turn]) => this.destroyed.set(id, turn));
    colors.forEach(([id, value]) => this.colors.set(id, value));
  }

  private reset(setup: GameSetup) {
    this.phase = 'none';
    this.setup = setup;
    this.round = 0;
    this.isPaused = false;
    this.results = [];
    this.names.clear();
    this.colors.clear();
    this.startRound(0);
  }

  private startRound(round: number) {
    this.round = round;
    this.turns.length = 0;
    this.destroyed.clear();
    this.roundKey++;
  }

  isNewRound(tick: TickEvent) {
    return tick.roundNumber !== this.round || tick.turnNumber <= (this.latest?.number ?? 0);
  }

  private addTurn(tick: TickEvent) {
    if (this.isNewRound(tick)) this.startRound(tick.roundNumber);
    this.phase = 'running';

    const before = this.latest;
    const bots = tick.botStates.map(state => this.bot(state, before));
    bots.forEach(({id, colors}) => this.colors.set(id, colors));
    for (const event of tick.events) {
      if (event.type === 'BotDeathEvent') this.destroyed.set(event.victimId, tick.turnNumber);
    }
    this.turns.push({
      number: tick.turnNumber,
      bots,
      bullets: tick.bulletStates.map(state => this.bullet(state, before)),
      happenings: tick.events.flatMap(event => this.happening(event, bots, before) ?? []),
    });
    if (this.turns.length > TURNS_KEPT) this.turns.shift();
  }

  private bot(state: BotState, before: Turn | undefined): Bot {
    // The list of participants comes only when a battle starts, so a page opened later takes the names from here.
    if (!this.names.has(state.id)) {
      this.names.set(state.id, {id: state.id, name: state.name ?? `#${state.id}`, version: state.version ?? ''});
    }
    const rolled = before?.bots.find(({id}) => id === state.id)?.rolled ?? [0, 0];
    const turned = state.turnRate * Math.PI / 180 * HALF_TRACK_DISTANCE;
    return {
      id: state.id,
      x: state.x,
      y: state.y,
      direction: state.direction,
      gunDirection: state.gunDirection,
      radarDirection: state.radarDirection,
      radarSweep: state.radarSweep > 180 ? state.radarSweep - 360 : state.radarSweep,
      energy: state.energy,
      colors: [
        color(state.bodyColor, DEFAULT_COLORS[0]),
        color(state.turretColor, DEFAULT_COLORS[1]),
        color(state.radarColor, DEFAULT_COLORS[2]),
        color(state.gunColor, DEFAULT_COLORS[3]),
        color(state.tracksColor, DEFAULT_COLORS[4]),
        color(state.scanColor, DEFAULT_COLORS[5]),
      ],
      rolled: [rolled[0] + state.speed - turned, rolled[1] + state.speed + turned],
    };
  }

  private bullet(state: BulletState, before: Turn | undefined): Bullet {
    const earlier = before?.bullets.find(({id}) => id === state.bulletId);
    return {
      id: state.bulletId,
      ownerId: state.ownerId,
      x: state.x,
      y: state.y,
      direction: state.direction,
      power: state.power,
      color: color(state.color, DEFAULT_BULLET_COLOR),
      distance: earlier ? earlier.distance + Math.hypot(state.x - earlier.x, state.y - earlier.y) : 0,
    };
  }

  private happening(event: BattleEvent, bots: Bot[], before: Turn | undefined): Happening | undefined {
    // A destroyed bot is not among the bots of the turn it was destroyed in.
    const find = (id: number) => bots.find(bot => bot.id === id) ?? before?.bots.find(bot => bot.id === id);
    switch (event.type) {
      case 'BulletFiredEvent': {
        const {x, y, ownerId, power} = event.bullet;
        return {kind: 'fire', x, y, botId: ownerId, power};
      }
      case 'BulletHitBotEvent': {
        const {x, y, power} = event.bullet;
        return {kind: 'hit', x, y, victimId: event.victimId, power};
      }
      case 'BulletHitBulletEvent':
        return {kind: 'clash', x: event.bullet.x, y: event.bullet.y};
      case 'BulletHitWallEvent':
        return {kind: 'bulletAtWall', x: event.bullet.x, y: event.bullet.y};
      case 'BotHitWallEvent':
      case 'BotHitBotEvent': {
        const bot = find(event.victimId);
        return bot && {kind: event.type === 'BotHitWallEvent' ? 'botAtWall' : 'ram', x: bot.x, y: bot.y};
      }
      case 'BotDeathEvent': {
        const bot = find(event.victimId);
        return bot && {kind: 'death', x: bot.x, y: bot.y, victimId: event.victimId, colors: bot.colors};
      }
      default:
        return undefined; // an event of a newer server
    }
  }
}

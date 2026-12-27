/**
 * The part of the Tank Royale protocol a viewer reads. The schemas in `/schema/schemas` are the truth, and
 * `protocol.test.ts` checks that every name here is in them.
 */
export interface GameSetup {
  arenaWidth: number;
  arenaHeight: number;
  numberOfRounds: number;
}

export interface ServerHandshake {
  type: 'ServerHandshake';
  sessionId: string;
  gameSetup?: GameSetup | null;
}

export interface Participant {
  id: number;
  name: string;
  version: string;
}

export interface BotState {
  id: number;
  name?: string | null;
  version?: string | null;
  energy: number;
  x: number;
  y: number;
  direction: number;
  gunDirection: number;
  radarDirection: number;
  radarSweep: number;
  speed: number;
  turnRate: number;
  bodyColor?: string | null;
  turretColor?: string | null;
  radarColor?: string | null;
  gunColor?: string | null;
  tracksColor?: string | null;
  scanColor?: string | null;
  stdOut?: string | null;
  stdErr?: string | null;
}

export interface BulletState {
  bulletId: number;
  ownerId: number;
  power: number;
  x: number;
  y: number;
  direction: number;
  color?: string | null;
}

export type BattleEvent =
  | {type: 'BulletFiredEvent'; bullet: BulletState}
  | {type: 'BulletHitBotEvent'; bullet: BulletState; victimId: number}
  | {type: 'BulletHitBulletEvent'; bullet: BulletState; hitBullet: BulletState}
  | {type: 'BulletHitWallEvent'; bullet: BulletState}
  | {type: 'BotHitWallEvent'; victimId: number}
  | {type: 'BotHitBotEvent'; botId: number; victimId: number}
  | {type: 'BotDeathEvent'; victimId: number}
  | {type: 'ScannedBotEvent'; scannedByBotId: number; scannedBotId: number};

export interface TickEvent {
  type: 'TickEventForObserver';
  roundNumber: number;
  turnNumber: number;
  botStates: BotState[];
  bulletStates: BulletState[];
  events: BattleEvent[];
}

export interface GameStartedEvent {
  type: 'GameStartedEventForObserver';
  gameSetup: GameSetup;
  participants: Participant[];
}

export interface Result {
  id: number;
  name: string;
  version: string;
  rank: number;
  totalScore: number;
}

export interface GameEndedEvent {
  type: 'GameEndedEventForObserver';
  numberOfRounds: number;
  results: Result[];
}

export type ServerMessage =
  | ServerHandshake
  | GameStartedEvent
  | TickEvent
  | GameEndedEvent
  | {type: 'RoundEndedEventForObserver'}
  | {type: 'GameAbortedEvent'}
  | {type: 'GamePausedEventForObserver'}
  | {type: 'GameResumedEventForObserver'};

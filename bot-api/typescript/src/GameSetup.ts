/**
 * Game setup retrieved when game is started.
 */
export class GameSetup {
  readonly gameType: string;
  readonly arenaWidth: number;
  readonly arenaHeight: number;
  readonly numberOfRounds: number;
  readonly gunCoolingRate: number;
  readonly maxInactivityTurns: number;
  readonly turnTimeout: number;
  readonly readyTimeout: number;
  /**
   * Timeout in microseconds (µs) for sending intent after receiving the 'tick' message of the first turn of each
   * round. The first turn gives a bot time for its cold start and round setup, so it is never shorter than the turn
   * timeout. A server that does not send a first-turn timeout applies the turn timeout to the first turn as well, so
   * when it is not given, it is the turn timeout.
   */
  readonly firstTurnTimeout: number;

  constructor(
    gameType: string,
    arenaWidth: number,
    arenaHeight: number,
    numberOfRounds: number,
    gunCoolingRate: number,
    maxInactivityTurns: number,
    turnTimeout: number,
    readyTimeout: number,
    firstTurnTimeout: number = turnTimeout,
  ) {
    this.gameType = gameType;
    this.arenaWidth = arenaWidth;
    this.arenaHeight = arenaHeight;
    this.numberOfRounds = numberOfRounds;
    this.gunCoolingRate = gunCoolingRate;
    this.maxInactivityTurns = maxInactivityTurns;
    this.turnTimeout = turnTimeout;
    this.readyTimeout = readyTimeout;
    this.firstTurnTimeout = firstTurnTimeout;
  }
}

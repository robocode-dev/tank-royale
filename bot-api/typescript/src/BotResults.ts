/**
 * Represents the results of a bot at the end of a battle.
 */
export class BotResults {
  readonly rank: number;
  /**
   * The accumulated survival score. Every bot still alive scores 50 points every time a bot on
   * another team is defeated. A bot without a team counts as a team of its own.
   */
  readonly survival: number;
  /**
   * The last survivor score. When only one team is left, each of its bots still alive scores 10
   * points for every bot on the other teams.
   */
  readonly lastSurvivorBonus: number;
  /**
   * The bullet damage score. A bot scores 1 point for each point of damage it does to enemy bots.
   * Hitting a teammate gives no points.
   */
  readonly bulletDamage: number;
  /**
   * The bullet kill-bonus. When a bot kills an enemy bot with a bullet, it scores an additional 20%
   * of all the damage it and its teammates did to that bot.
   */
  readonly bulletKillBonus: number;
  /**
   * The ram damage score. A bot scores 2 points for each point of damage it does by ramming enemy
   * bots. Ramming is the act of deliberately driving into another bot. Ramming a teammate gives no
   * points.
   */
  readonly ramDamage: number;
  /**
   * The ram kill-bonus. When a bot kills an enemy bot by ramming it, it scores an additional 30% of
   * all the damage it and its teammates did to that bot.
   */
  readonly ramKillBonus: number;
  readonly totalScore: number;
  readonly firstPlaces: number;
  readonly secondPlaces: number;
  readonly thirdPlaces: number;

  constructor(
    rank: number,
    survival: number,
    lastSurvivorBonus: number,
    bulletDamage: number,
    bulletKillBonus: number,
    ramDamage: number,
    ramKillBonus: number,
    totalScore: number,
    firstPlaces: number,
    secondPlaces: number,
    thirdPlaces: number,
  ) {
    this.rank = rank;
    this.survival = survival;
    this.lastSurvivorBonus = lastSurvivorBonus;
    this.bulletDamage = bulletDamage;
    this.bulletKillBonus = bulletKillBonus;
    this.ramDamage = ramDamage;
    this.ramKillBonus = ramKillBonus;
    this.totalScore = totalScore;
    this.firstPlaces = firstPlaces;
    this.secondPlaces = secondPlaces;
    this.thirdPlaces = thirdPlaces;
  }
}

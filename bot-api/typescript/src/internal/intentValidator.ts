import { MathUtil } from "../util/MathUtil.js";
import { Color } from "../graphics/Color.js";
import { ColorUtil } from "../util/ColorUtil.js";
import { Constants } from "../Constants.js";
import { BotException } from "../BotException.js";

export class IntentValidator {
  /** Limits the firepower to the allowed range. 0 or below means that the bot asks for no shot. */
  static validateFirepower(firepower: number): number {
    if (isNaN(firepower)) throw new Error("'firepower' cannot be NaN");
    return firepower <= 0 ? 0 : MathUtil.clamp(firepower, Constants.MIN_FIREPOWER, Constants.MAX_FIREPOWER);
  }

  static validateTurnRate(turnRate: number, maxTurnRate: number): number {
    if (isNaN(turnRate)) throw new Error("'turnRate' cannot be NaN");
    return MathUtil.clamp(turnRate, -maxTurnRate, maxTurnRate);
  }

  /**
   * Limits the turn asked of the gun. The server limits what the gun's motor turns, after it has compensated for the
   * body. A request may therefore exceed the motor's rate by what the body can turn, unless the bot has set a lower max.
   */
  static validateGunTurnRate(gunTurnRate: number, maxGunTurnRate: number): number {
    if (isNaN(gunTurnRate)) throw new Error("'gunTurnRate' cannot be NaN");
    const limit = maxGunTurnRate < Constants.MAX_GUN_TURN_RATE
      ? maxGunTurnRate
      : Constants.MAX_GUN_TURN_RATE + Constants.MAX_TURN_RATE;
    return MathUtil.clamp(gunTurnRate, -limit, limit);
  }

  /** Limits the turn asked of the radar, like {@link validateGunTurnRate} but with room for the body and the gun. */
  static validateRadarTurnRate(radarTurnRate: number, maxRadarTurnRate: number): number {
    if (isNaN(radarTurnRate)) throw new Error("'radarTurnRate' cannot be NaN");
    const limit = maxRadarTurnRate < Constants.MAX_RADAR_TURN_RATE
      ? maxRadarTurnRate
      : Constants.MAX_RADAR_TURN_RATE + Constants.MAX_GUN_TURN_RATE + Constants.MAX_TURN_RATE;
    return MathUtil.clamp(radarTurnRate, -limit, limit);
  }

  /**
   * Returns how much of the turn asked of the gun was made in a turn, which excludes what the body carried the gun.
   *
   * @param bodyTurn is how far the body turned.
   * @param gunTurn is how far the direction of the gun turned.
   * @param gunForBody is whether the gun compensated for the body.
   */
  static getRequestedGunTurn(bodyTurn: number, gunTurn: number, gunForBody: boolean): number {
    return gunForBody ? gunTurn : gunTurn - bodyTurn;
  }

  /**
   * Returns how much of the turn asked of the radar was made in a turn, which excludes what the body and gun carried it.
   *
   * @param bodyTurn is how far the body turned.
   * @param gunTurn is how far the direction of the gun turned.
   * @param radarTurn is how far the direction of the radar turned.
   * @param gunForBody is whether the gun compensated for the body.
   * @param radarForBody is whether the radar compensated for the body.
   * @param radarForGun is whether the radar compensated for the gun.
   */
  static getRequestedRadarTurn(
    bodyTurn: number, gunTurn: number, radarTurn: number,
    gunForBody: boolean, radarForBody: boolean, radarForGun: boolean,
  ): number {
    if (radarForGun) return radarForBody ? radarTurn : radarTurn - bodyTurn;

    // The radar follows the gun. If the gun compensates for the body, the radar has nothing more to compensate for
    const carried = radarForBody && !gunForBody ? gunTurn - bodyTurn : gunTurn;
    return radarTurn - carried;
  }

  static validateTargetSpeed(targetSpeed: number, maxSpeed: number): number {
    if (isNaN(targetSpeed)) throw new Error("'targetSpeed' cannot be NaN");
    return MathUtil.clamp(targetSpeed, -maxSpeed, maxSpeed);
  }

  static validateMaxSpeed(maxSpeed: number): number {
    return MathUtil.clamp(maxSpeed, 0, Constants.MAX_SPEED);
  }

  static validateMaxTurnRate(maxTurnRate: number): number {
    return MathUtil.clamp(maxTurnRate, 0, Constants.MAX_TURN_RATE);
  }

  static validateMaxGunTurnRate(maxGunTurnRate: number): number {
    return MathUtil.clamp(maxGunTurnRate, 0, Constants.MAX_GUN_TURN_RATE);
  }

  static validateMaxRadarTurnRate(maxRadarTurnRate: number): number {
    return MathUtil.clamp(maxRadarTurnRate, 0, Constants.MAX_RADAR_TURN_RATE);
  }

  static getNewTargetSpeed(speed: number, distance: number, maxSpeed: number): number {
    if (distance < 0) return -this.getNewTargetSpeed(-speed, -distance, maxSpeed);
    const targetSpeed = !isFinite(distance) ? maxSpeed : Math.min(maxSpeed, this.getMaxSpeedForDistance(distance));

    const absDecel = Math.abs(Constants.DECELERATION);
    if (speed >= 0) {
      return MathUtil.clamp(targetSpeed, speed - absDecel, speed + Constants.ACCELERATION);
    } else {
      return MathUtil.clamp(targetSpeed, speed - Constants.ACCELERATION, speed + this.getMaxDeceleration(-speed));
    }
  }

  private static getMaxSpeedForDistance(distance: number): number {
    const absDecel = Math.abs(Constants.DECELERATION);
    const decelerationTime = Math.max(1, Math.ceil((Math.sqrt((4 * 2 / absDecel) * distance + 1) - 1) / 2));
    if (!isFinite(decelerationTime)) return Constants.MAX_SPEED;
    const decelerationDistance = (decelerationTime / 2) * (decelerationTime - 1) * absDecel;
    return (decelerationTime - 1) * absDecel + (distance - decelerationDistance) / decelerationTime;
  }

  private static getMaxDeceleration(speed: number): number {
    const absDecel = Math.abs(Constants.DECELERATION);
    const decelerationTime = speed / absDecel;
    const accelerationTime = 1 - decelerationTime;
    return Math.min(1, decelerationTime) * absDecel + Math.max(0, accelerationTime) * Constants.ACCELERATION;
  }

  static getDistanceTraveledUntilStop(speed: number, maxSpeed: number): number {
    speed = Math.abs(speed);
    let distance = 0;
    while (speed > 0) {
      distance += (speed = this.getNewTargetSpeed(speed, 0, maxSpeed));
    }
    return distance;
  }

  static colorToHex(color: Color | null): string | null {
    return color ? "#" + ColorUtil.toHex(color) : null;
  }

  static validateTeammateId(teammateId: number | undefined, teammateIds: ReadonlySet<number>): void {
    if (teammateId !== undefined && !teammateIds.has(teammateId)) {
      throw new Error("No teammate was found with the specified 'teammateId': " + teammateId);
    }
  }

  static validateTeamMessage(message: unknown, currentTeamMessageCount: number): void {
    if (currentTeamMessageCount >= Constants.MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN) {
      throw new BotException("The maximum number of team messages has already been reached: " + Constants.MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN);
    }
    if (message === null || message === undefined) {
      throw new Error("The 'message' of a team message cannot be null");
    }
  }

  static validateLogicalTeamMessageCount(logicalMessageCount: number): void {
    if (logicalMessageCount > Constants.MAX_LOGICAL_TEAM_MESSAGES_PER_TURN) {
      throw new BotException("The maximum number of logical team messages has already been reached: " + Constants.MAX_LOGICAL_TEAM_MESSAGES_PER_TURN);
    }
  }

  static validateTeamMessageSize(json: string): void {
    if (new TextEncoder().encode(json).length > Constants.TEAM_MESSAGE_MAX_SIZE) {
      throw new Error("The team message is larger than the limit of " + Constants.TEAM_MESSAGE_MAX_SIZE + " bytes (compact JSON format)");
    }
  }

  static validateTeamMessagesSize(json: string): void {
    if (new TextEncoder().encode(json).length > Constants.TEAM_MESSAGES_MAX_BYTES_PER_TURN) {
      throw new Error("The teamMessages array exceeds " + Constants.TEAM_MESSAGES_MAX_BYTES_PER_TURN + " UTF-8 bytes (compact JSON format)");
    }
  }
}

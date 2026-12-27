package dev.robocode.tankroyale.botapi.internal;

import dev.robocode.tankroyale.botapi.BotException;
import dev.robocode.tankroyale.botapi.graphics.Color;
import dev.robocode.tankroyale.botapi.util.ColorUtil;
import java.util.Set;
import java.nio.charset.StandardCharsets;
import static dev.robocode.tankroyale.botapi.Constants.*;
import static dev.robocode.tankroyale.botapi.util.MathUtil.clamp;
import static java.lang.Math.*;

public final class IntentValidator {

    private IntentValidator() {}

    /** Limits the firepower to the allowed range. 0 or below means that the bot asks for no shot. */
    public static double validateFirepower(double firepower) {
        if (Double.isNaN(firepower)) {
            throw new IllegalArgumentException("'firepower' cannot be NaN");
        }
        return firepower <= 0 ? 0 : clamp(firepower, MIN_FIREPOWER, MAX_FIREPOWER);
    }

    public static double validateTurnRate(double turnRate, double maxTurnRate) {
        if (Double.isNaN(turnRate)) {
            throw new IllegalArgumentException("'turnRate' cannot be NaN");
        }
        return clamp(turnRate, -maxTurnRate, maxTurnRate);
    }

    /**
     * Limits the turn asked of the gun. The server limits what the gun's motor turns, after it has compensated for the
     * body. A request may therefore exceed the motor's rate by what the body can turn, unless the bot has set a lower max.
     */
    public static double validateGunTurnRate(double gunTurnRate, double maxGunTurnRate) {
        if (Double.isNaN(gunTurnRate)) {
            throw new IllegalArgumentException("'gunTurnRate' cannot be NaN");
        }
        double limit = maxGunTurnRate < MAX_GUN_TURN_RATE ? maxGunTurnRate : MAX_GUN_TURN_RATE + MAX_TURN_RATE;
        return clamp(gunTurnRate, -limit, limit);
    }

    /** Limits the turn asked of the radar, like {@link #validateGunTurnRate} but with room for the body and the gun. */
    public static double validateRadarTurnRate(double radarTurnRate, double maxRadarTurnRate) {
        if (Double.isNaN(radarTurnRate)) {
            throw new IllegalArgumentException("'radarTurnRate' cannot be NaN");
        }
        double limit = maxRadarTurnRate < MAX_RADAR_TURN_RATE ?
                maxRadarTurnRate : MAX_RADAR_TURN_RATE + MAX_GUN_TURN_RATE + MAX_TURN_RATE;
        return clamp(radarTurnRate, -limit, limit);
    }

    /**
     * Returns how much of the turn asked of the gun was made in a turn, which excludes what the body carried the gun.
     *
     * @param bodyTurn   is how far the body turned.
     * @param gunTurn    is how far the direction of the gun turned.
     * @param gunForBody is whether the gun compensated for the body.
     */
    public static double getRequestedGunTurn(double bodyTurn, double gunTurn, boolean gunForBody) {
        return gunForBody ? gunTurn : gunTurn - bodyTurn;
    }

    /**
     * Returns how much of the turn asked of the radar was made in a turn, which excludes what the body and gun carried it.
     *
     * @param bodyTurn     is how far the body turned.
     * @param gunTurn      is how far the direction of the gun turned.
     * @param radarTurn    is how far the direction of the radar turned.
     * @param gunForBody   is whether the gun compensated for the body.
     * @param radarForBody is whether the radar compensated for the body.
     * @param radarForGun  is whether the radar compensated for the gun.
     */
    public static double getRequestedRadarTurn(double bodyTurn, double gunTurn, double radarTurn,
                                               boolean gunForBody, boolean radarForBody, boolean radarForGun) {
        if (radarForGun) {
            return radarForBody ? radarTurn : radarTurn - bodyTurn;
        }
        // The radar follows the gun. If the gun compensates for the body, the radar has nothing more to compensate for
        double carried = radarForBody && !gunForBody ? gunTurn - bodyTurn : gunTurn;
        return radarTurn - carried;
    }

    public static double validateTargetSpeed(double targetSpeed, double maxSpeed) {
        if (Double.isNaN(targetSpeed)) {
            throw new IllegalArgumentException("'targetSpeed' cannot be NaN");
        }
        return clamp(targetSpeed, -maxSpeed, maxSpeed);
    }

    public static double validateMaxSpeed(double maxSpeed) {
        return clamp(maxSpeed, 0, MAX_SPEED);
    }

    public static double validateMaxTurnRate(double maxTurnRate) {
        return clamp(maxTurnRate, 0, MAX_TURN_RATE);
    }

    public static double validateMaxGunTurnRate(double maxGunTurnRate) {
        return clamp(maxGunTurnRate, 0, MAX_GUN_TURN_RATE);
    }

    public static double validateMaxRadarTurnRate(double maxRadarTurnRate) {
        return clamp(maxRadarTurnRate, 0, MAX_RADAR_TURN_RATE);
    }

    public static double getNewTargetSpeed(double speed, double distance, double maxSpeed) {
        if (distance < 0) {
            return -getNewTargetSpeed(-speed, -distance, maxSpeed);
        }
        var targetSpeed = (distance == Double.POSITIVE_INFINITY) ?
                maxSpeed : min(maxSpeed, getMaxSpeed(distance));

        double absDeceleration = abs(DECELERATION);
        return (speed >= 0) ?
                clamp(targetSpeed, speed - absDeceleration, speed + ACCELERATION) :
                clamp(targetSpeed, speed - ACCELERATION, speed + getMaxDeceleration(-speed));
    }

    private static double getMaxSpeed(double distance) {
        double absDeceleration = abs(DECELERATION);
        double decelerationTime =
                max(1, Math.ceil((Math.sqrt((4 * 2 / absDeceleration) * distance + 1) - 1) / 2));
        if (decelerationTime == Double.POSITIVE_INFINITY) {
            return MAX_SPEED;
        }
        double decelerationDistance = (decelerationTime / 2) * (decelerationTime - 1) * absDeceleration;
        return ((decelerationTime - 1) * absDeceleration) + ((distance - decelerationDistance) / decelerationTime);
    }

    private static double getMaxDeceleration(double speed) {
        double absDeceleration = abs(DECELERATION);
        double decelerationTime = speed / absDeceleration;
        double accelerationTime = 1 - decelerationTime;

        return min(1, decelerationTime) * absDeceleration + max(0, accelerationTime) * ACCELERATION;
    }

    public static double getDistanceTraveledUntilStop(double speed, double maxSpeed) {
        speed = abs(speed);
        double distance = 0;
        while (speed > 0) {
            distance += (speed = getNewTargetSpeed(speed, 0, maxSpeed));
        }
        return distance;
    }

    public static void validateTeammateId(Integer teammateId, Set<Integer> teammateIds) {
        if (teammateId != null && !teammateIds.contains(teammateId)) {
            throw new IllegalArgumentException("No teammate was found with the specified 'teammateId': " + teammateId);
        }
    }

    public static void validateTeamMessage(Object message, int currentTeamMessageCount) {
        if (currentTeamMessageCount >= MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN) {
            throw new BotException(
                    "The maximum number of team messages has already been reached: " + MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN);
        }
        if (message == null) {
            throw new IllegalArgumentException("The 'message' of a team message cannot be null");
        }
    }

    public static void validateLogicalTeamMessageCount(int logicalMessageCount) {
        if (logicalMessageCount > MAX_LOGICAL_TEAM_MESSAGES_PER_TURN) {
            throw new BotException("The maximum number of logical team messages has already been reached: "
                    + MAX_LOGICAL_TEAM_MESSAGES_PER_TURN);
        }
    }

    public static void validateTeamMessageSize(String json) {
        if (json.getBytes(StandardCharsets.UTF_8).length > TEAM_MESSAGE_MAX_SIZE) {
            throw new IllegalArgumentException(
                    "The team message is larger than the limit of " + TEAM_MESSAGE_MAX_SIZE + " bytes (compact JSON format)");
        }
    }

    public static void validateTeamMessagesSize(String json) {
        if (json.getBytes(StandardCharsets.UTF_8).length > TEAM_MESSAGES_MAX_BYTES_PER_TURN) {
            throw new IllegalArgumentException("The teamMessages array exceeds " +
                    TEAM_MESSAGES_MAX_BYTES_PER_TURN + " UTF-8 bytes (compact JSON format)");
        }
    }

    public static String colorToHex(Color color) {
        return color == null ? null : "#" + ColorUtil.toHex(color);
    }
}

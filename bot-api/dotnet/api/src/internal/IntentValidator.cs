using System;
using System.Collections.Generic;
using Robocode.TankRoyale.BotApi;
using Robocode.TankRoyale.BotApi.Graphics;
using Robocode.TankRoyale.BotApi.Util;

namespace Robocode.TankRoyale.BotApi.Internal;

public static class IntentValidator
{
    /// <summary>
    /// Limits the firepower to the allowed range. 0 or below means that the bot asks for no shot.
    /// </summary>
    public static double ValidateFirepower(double firepower)
    {
        if (double.IsNaN(firepower)) throw new ArgumentException("'firepower' cannot be NaN");
        return firepower <= 0 ? 0 : Math.Clamp(firepower, Constants.MinFirepower, Constants.MaxFirepower);
    }

    public static double ValidateTurnRate(double turnRate, double maxTurnRate)
    {
        if (double.IsNaN(turnRate)) throw new ArgumentException("'TurnRate' cannot be NaN");
        return Math.Clamp(turnRate, -maxTurnRate, maxTurnRate);
    }

    /// <summary>
    /// Limits the turn asked of the gun. The server limits what the gun's motor turns, after it has compensated for the
    /// body. A request may therefore exceed the motor's rate by what the body can turn, unless the bot has set a lower max.
    /// </summary>
    public static double ValidateGunTurnRate(double gunTurnRate, double maxGunTurnRate)
    {
        if (double.IsNaN(gunTurnRate)) throw new ArgumentException("'GunTurnRate' cannot be NaN");
        var limit = maxGunTurnRate < Constants.MaxGunTurnRate
            ? maxGunTurnRate
            : Constants.MaxGunTurnRate + Constants.MaxTurnRate;
        return Math.Clamp(gunTurnRate, -limit, limit);
    }

    /// <summary>
    /// Limits the turn asked of the radar, like <see cref="ValidateGunTurnRate"/> but with room for the body and the gun.
    /// </summary>
    public static double ValidateRadarTurnRate(double radarTurnRate, double maxRadarTurnRate)
    {
        if (double.IsNaN(radarTurnRate)) throw new ArgumentException("'RadarTurnRate' cannot be NaN");
        var limit = maxRadarTurnRate < Constants.MaxRadarTurnRate
            ? maxRadarTurnRate
            : Constants.MaxRadarTurnRate + Constants.MaxGunTurnRate + Constants.MaxTurnRate;
        return Math.Clamp(radarTurnRate, -limit, limit);
    }

    /// <summary>
    /// Returns how much of the turn asked of the gun was made in a turn, which excludes what the body carried the gun.
    /// </summary>
    /// <param name="bodyTurn">How far the body turned.</param>
    /// <param name="gunTurn">How far the direction of the gun turned.</param>
    /// <param name="gunForBody">Whether the gun compensated for the body.</param>
    public static double GetRequestedGunTurn(double bodyTurn, double gunTurn, bool gunForBody) =>
        gunForBody ? gunTurn : gunTurn - bodyTurn;

    /// <summary>
    /// Returns how much of the turn asked of the radar was made in a turn, which excludes what the body and gun carried it.
    /// </summary>
    /// <param name="bodyTurn">How far the body turned.</param>
    /// <param name="gunTurn">How far the direction of the gun turned.</param>
    /// <param name="radarTurn">How far the direction of the radar turned.</param>
    /// <param name="gunForBody">Whether the gun compensated for the body.</param>
    /// <param name="radarForBody">Whether the radar compensated for the body.</param>
    /// <param name="radarForGun">Whether the radar compensated for the gun.</param>
    public static double GetRequestedRadarTurn(double bodyTurn, double gunTurn, double radarTurn,
        bool gunForBody, bool radarForBody, bool radarForGun)
    {
        if (radarForGun) return radarForBody ? radarTurn : radarTurn - bodyTurn;

        // The radar follows the gun. If the gun compensates for the body, the radar has nothing more to compensate for
        var carried = radarForBody && !gunForBody ? gunTurn - bodyTurn : gunTurn;
        return radarTurn - carried;
    }

    public static double ValidateTargetSpeed(double targetSpeed, double maxSpeed)
    {
        if (double.IsNaN(targetSpeed)) throw new ArgumentException("'TargetSpeed' cannot be NaN");
        return Math.Clamp(targetSpeed, -maxSpeed, maxSpeed);
    }

    public static double ValidateMaxSpeed(double maxSpeed)
    {
        if (double.IsNaN(maxSpeed)) throw new ArgumentException("'MaxSpeed' cannot be NaN");
        return Math.Clamp(maxSpeed, 0, Constants.MaxSpeed);
    }

    public static double ValidateMaxTurnRate(double maxTurnRate)
    {
        if (double.IsNaN(maxTurnRate)) throw new ArgumentException("'MaxTurnRate' cannot be NaN");
        return Math.Clamp(maxTurnRate, 0, Constants.MaxTurnRate);
    }

    public static double ValidateMaxGunTurnRate(double maxGunTurnRate)
    {
        if (double.IsNaN(maxGunTurnRate)) throw new ArgumentException("'MaxGunTurnRate' cannot be NaN");
        return Math.Clamp(maxGunTurnRate, 0, Constants.MaxGunTurnRate);
    }

    public static double ValidateMaxRadarTurnRate(double maxRadarTurnRate)
    {
        if (double.IsNaN(maxRadarTurnRate)) throw new ArgumentException("'MaxRadarTurnRate' cannot be NaN");
        return Math.Clamp(maxRadarTurnRate, 0, Constants.MaxRadarTurnRate);
    }

    public static double GetNewTargetSpeed(double speed, double distance, double maxSpeed)
    {
        if (distance < 0)
            return -GetNewTargetSpeed(-speed, -distance, maxSpeed);

        var targetSpeed = double.IsPositiveInfinity(distance) ? maxSpeed : Math.Min(GetMaxSpeed(distance), maxSpeed);

        double absDeceleration = Math.Abs(Constants.Deceleration);
        return speed >= 0
            ? Math.Clamp(targetSpeed, speed - absDeceleration, speed + Constants.Acceleration)
            : Math.Clamp(targetSpeed, speed - Constants.Acceleration, speed + GetMaxDeceleration(-speed));
    }

    private static double GetMaxSpeed(double distance)
    {
        double absDeceleration = Math.Abs(Constants.Deceleration);
        var decelerationTime =
            Math.Max(1, Math.Ceiling((Math.Sqrt((4 * 2 / absDeceleration) * distance + 1) - 1) / 2));
        if (double.IsPositiveInfinity(decelerationTime))
            return Constants.MaxSpeed;

        var decelerationDistance = (decelerationTime / 2) * (decelerationTime - 1) * absDeceleration;
        return ((decelerationTime - 1) * absDeceleration) + ((distance - decelerationDistance) / decelerationTime);
    }

    private static double GetMaxDeceleration(double speed)
    {
        double absDeceleration = Math.Abs(Constants.Deceleration);
        var decelerationTime = speed / absDeceleration;
        var accelerationTime = 1 - decelerationTime;

        return Math.Min(1, decelerationTime) * absDeceleration +
               Math.Max(0, accelerationTime) * Constants.Acceleration;
    }

    public static double GetDistanceTraveledUntilStop(double speed, double maxSpeed)
    {
        speed = Math.Abs(speed);
        double distance = 0;
        while (speed > 0)
            distance += (speed = GetNewTargetSpeed(speed, 0, maxSpeed));

        return distance;
    }

    public static void ValidateTeammateId(int? teammateId, ICollection<int> teammateIds)
    {
        if (teammateId != null && !teammateIds.Contains((int)teammateId))
        {
            throw new ArgumentException("No teammate was found with the specified 'teammateId': " + teammateId);
        }
    }

    public static void ValidateTeamMessage(object message, int currentTeamMessageCount)
    {
        if (currentTeamMessageCount >= IBaseBot.MaxNumberOfTeamMessagesPerTurn)
            throw new BotException(
                "The maximum number of team messages has already been reached: " +
                IBaseBot.MaxNumberOfTeamMessagesPerTurn);

        if (message == null)
            throw new ArgumentException("The 'message' of a team message cannot be null");
    }

    public static void ValidateLogicalTeamMessageCount(int logicalMessageCount)
    {
        if (logicalMessageCount > Constants.MaxLogicalTeamMessagesPerTurn)
            throw new BotException("The maximum number of logical team messages has already been reached: " +
                                   Constants.MaxLogicalTeamMessagesPerTurn);
    }

    public static void ValidateTeamMessageSize(string json)
    {
        var bytes = System.Text.Encoding.UTF8.GetBytes(json);
        if (bytes.Length > IBaseBot.TeamMessageMaxSize)
            throw new ArgumentException(
                $"The team message is larger than the limit of {IBaseBot.TeamMessageMaxSize} bytes (compact JSON format)");
    }

    public static void ValidateTeamMessagesSize(string json)
    {
        if (System.Text.Encoding.UTF8.GetByteCount(json) > IBaseBot.TeamMessagesMaxBytesPerTurn)
            throw new ArgumentException(
                $"The teamMessages array exceeds {IBaseBot.TeamMessagesMaxBytesPerTurn} UTF-8 bytes (compact JSON format)");
    }

    public static string ColorToHex(Color? color) => color == null ? null : "#" + ColorUtil.ToHex(color);
}

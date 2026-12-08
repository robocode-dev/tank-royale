using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Reflection;
using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Events;
using Robocode.TankRoyale.BotApi.Internal;

namespace Robocode.TankRoyale.BotApi.Tests;

[TestFixture]
[Category("Unit")]
public class TimeLeftTest
{
    private const int TurnTimeout = 30_007;
    private const int FirstTurnTimeout = 300_011;

    private static readonly GameSetup Setup = new("classic", 800, 600, 10, 0.1, 450, TurnTimeout, 1_000_003, FirstTurnTimeout);

    private class TimeLeftBot : BaseBot
    {
        public TimeLeftBot() : base(
            new BotInfo("TimeLeftTest", "1.0", new List<string> { "Test" }, null, null, null, null, null, null, null),
            new Uri("ws://localhost:7654"))
        {
        }
    }

    /// <summary>
    /// A bot in the given turn whose tick started the given time ago, set up the way the game-started and tick
    /// messages leave the internals.
    /// </summary>
    private static TimeLeftBot BotInTurn(int turnNumber, int roundNumber, long elapsedMicros)
    {
        var bot = new TimeLeftBot();
        var internals = bot.BaseBotInternals;
        SetField(internals, "_gameSetup", Setup);
        SetField(internals, "_tickEvent",
            new TickEvent(turnNumber, roundNumber, null, new List<BulletState>(), new List<BotEvent>()));
        SetField(internals, "_ticksStart",
            (long?)(Stopwatch.GetTimestamp() - elapsedMicros * Stopwatch.Frequency / 1_000_000L));
        return bot;
    }

    private static void SetField(object target, string name, object value)
    {
        var field = typeof(BaseBotInternals).GetField(name, BindingFlags.Instance | BindingFlags.NonPublic)
                    ?? throw new MissingFieldException(nameof(BaseBotInternals), name);
        field.SetValue(target, value);
    }

    [Test]
    [Category("PRO-019")]
    public void TestPRO019_UnitPositive_TimeLeftInTurn1IsCountedFromTheFirstTurnTimeout()
    {
        Assert.That(BaseBotInternals.TimeLeftMicros(Setup, 1, 100_000), Is.EqualTo(200_011));
    }

    [Test]
    [Category("PRO-019")]
    public void TestPRO019_UnitPositive_BotTimeLeftInTurn1OfEveryRoundIsCountedFromTheFirstTurnTimeout()
    {
        // 100 ms into turn 1 there is still most of the first-turn timeout left, far more than a whole turn timeout
        Assert.That(BotInTurn(1, 1, 100_000).TimeLeft,
            Is.GreaterThan(TurnTimeout).And.LessThanOrEqualTo(FirstTurnTimeout - 100_000));
        Assert.That(BotInTurn(1, 3, 100_000).TimeLeft,
            Is.GreaterThan(TurnTimeout).And.LessThanOrEqualTo(FirstTurnTimeout - 100_000));
    }

    [Test]
    [Category("PRO-019")]
    public void TestPRO019_UnitNegative_TimeLeftInLaterTurnsIsCountedFromTheTurnTimeout()
    {
        Assert.That(BaseBotInternals.TimeLeftMicros(Setup, 2, 10_000), Is.EqualTo(20_007));
        Assert.That(BaseBotInternals.TimeLeftMicros(Setup, 2, 100_000), Is.EqualTo(0));
    }

    [Test]
    [Category("PRO-019")]
    public void TestPRO019_UnitNegative_BotTimeLeftInLaterTurnsIsCountedFromTheTurnTimeout()
    {
        Assert.That(BotInTurn(2, 1, 10_000).TimeLeft, Is.InRange(0, TurnTimeout - 10_000));
        Assert.That(BotInTurn(5, 1, 100_000).TimeLeft, Is.EqualTo(0));
    }
}

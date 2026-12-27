using System;
using System.Threading.Tasks;
using NUnit.Framework;

namespace Robocode.TankRoyale.BotApi.Tests;

/// <summary>
/// What is left of a turn of the gun and radar when the parts below carry them (TURN-004). The Java and Python twins are
/// RemainingTurnTest.java and test_remaining_turn.py, and the TypeScript twin is RemainingTurn.test.ts.
/// </summary>
[TestFixture]
[Category("Unit")]
[Category("CMD")]
[Category("TR-API-CMD-004")]
public class RemainingTurnTest : AbstractBotTest
{
    /// <summary>Turns the gun 45 degrees and the radar 100, and tells what is left after one turn.</summary>
    private class TurningBot : Bot
    {
        private readonly bool _independent;
        public readonly TaskCompletionSource<(double Gun, double Radar)> Remaining = new();

        public TurningBot(Uri serverUrl, bool independent) : base(BotInfo, serverUrl) => _independent = independent;

        public override void Run()
        {
            AdjustGunForBodyTurn = _independent;
            AdjustRadarForBodyTurn = _independent;
            AdjustRadarForGunTurn = _independent;
            SetTurnGunLeft(45);
            SetTurnRadarLeft(100);
            var direction = Direction;
            while (IsRunning && Direction == direction) Go(); // the mocked server turns the bot one turn late
            Remaining.TrySetResult((GunTurnRemaining, RadarTurnRemaining));
        }
    }

    /// <summary>
    /// Changes the settings after its first turn, and is so late that the next turn is over before it sends them.
    /// </summary>
    private class LateBot : Bot
    {
        public readonly TaskCompletionSource Late = new();
        public readonly TaskCompletionSource<(double Gun, double Radar)> Remaining = new();

        private readonly bool _stops;

        public LateBot(Uri serverUrl, bool stops = false) : base(BotInfo, serverUrl) => _stops = stops;

        public override void Run()
        {
            SetTurnGunLeft(45);
            SetTurnRadarLeft(100);
            Go();
            AdjustGunForBodyTurn = true;
            AdjustRadarForBodyTurn = true;
            AdjustRadarForGunTurn = true;
            if (_stops) SetStop();
            Late.TrySetResult();
            while (IsRunning && (GunTurnRemaining == 45 || RadarTurnRemaining == 100)) System.Threading.Thread.Sleep(1);
            if (_stops)
            {
                SetResume();
                Go();
            }
            Remaining.TrySetResult((GunTurnRemaining, RadarTurnRemaining));
        }
    }

    [TestCase(null, null, 25, 55, Description = "A late bot counts with the settings it sent for the turn")]
    [TestCase(5, 7, 40, 93, Description = "What the server tells was made counts")]
    public void RemainingOfLateBot(double? gunMade, double? radarMade, double gun, double radar)
    {
        Server.SetTurnIncrement(10);
        Server.SetGunTurnIncrement(30);
        Server.SetRadarTurnIncrement(75);

        var bot = new LateBot(Server.ServerUrl);
        StartAsync(bot);
        Server.ContinueBotIntent();
        Assert.That(bot.Late.Task.Wait(5000), Is.True);
        if (gunMade != null) Server.SetTurnMade(gunMade.Value, radarMade!.Value);
        Server.SetBotStateAndAwaitTick();

        Assert.That(bot.Remaining.Task.Wait(5000), Is.True);
        Assert.That(bot.Remaining.Task.Result.Gun, Is.EqualTo(gun).Within(1e-6));
        Assert.That(bot.Remaining.Task.Result.Radar, Is.EqualTo(radar).Within(1e-6));
    }

    [Test]
    [Description("What was made while the bot was stopped counts when it resumes")]
    public void RemainingAfterStopAndResume()
    {
        var bot = new LateBot(Server.ServerUrl, stops: true);
        StartAsync(bot);
        Server.ContinueBotIntent();
        Assert.That(bot.Late.Task.Wait(5000), Is.True);
        // The turn that ends after the bot has stopped, and then the first turn after it has resumed
        Server.SetTurnMade(5, 7);
        Server.SetBotStateAndAwaitTick();
        Assert.That(AwaitCondition(() =>
        {
            Server.ContinueBotIntent();
            return bot.Remaining.Task.IsCompleted;
        }, 5000), Is.True);

        Assert.That(bot.Remaining.Task.Result.Gun, Is.EqualTo(35).Within(1e-6));
        Assert.That(bot.Remaining.Task.Result.Radar, Is.EqualTo(86).Within(1e-6));
    }

    [TestCase(false, 25, 55, Description = "What the body and gun carry does not count as turning")]
    [TestCase(true, 15, 25, Description = "The whole turn of independent parts counts")]
    public void RemainingAfterOneTurn(bool independent, double gun, double radar)
    {
        // The body turned 10 degrees, and all motors turned at full speed
        Server.SetTurnIncrement(10);
        Server.SetGunTurnIncrement(30);
        Server.SetRadarTurnIncrement(75);

        var bot = new TurningBot(Server.ServerUrl, independent);
        Server.ResetBotIntentEvent();
        StartAsync(bot);
        Server.ContinueBotIntent();
        AwaitBotIntent();

        Assert.That(Server.BotIntent.GunTurnRate, Is.EqualTo(30));
        Assert.That(Server.BotIntent.RadarTurnRate, Is.EqualTo(75));
        Assert.That(AwaitCondition(() =>
        {
            Server.ContinueBotIntent();
            return bot.Remaining.Task.IsCompleted;
        }, 5000), Is.True);
        Assert.That(bot.Remaining.Task.Result.Gun, Is.EqualTo(gun).Within(1e-6));
        Assert.That(bot.Remaining.Task.Result.Radar, Is.EqualTo(radar).Within(1e-6));
    }
}

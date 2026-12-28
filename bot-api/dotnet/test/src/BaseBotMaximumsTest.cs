using System;
using System.Threading;
using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Events;

namespace Robocode.TankRoyale.BotApi.Tests;

/// <summary>
/// The maximums count for what a <see cref="BaseBot"/> asked for in an earlier turn (MOVE-006), and a new round starts
/// without what it asked for in the round before (MOVE-008). The Java and Python twins are BaseBotMaximumsTest.java and
/// test_base_bot_maximums.py, and the TypeScript twin is BaseBotMaximums.test.ts.
/// </summary>
[TestFixture]
[Category("Unit")]
[Category("CMD")]
[Category("TR-API-CMD-005")]
public class BaseBotMaximumsTest : AbstractBotTest
{
    private class EarlyBot : BaseBot
    {
        public EarlyBot(Uri serverUrl) : base(BotInfo, serverUrl) => TurnRate = 10;

        public override void OnGameStarted(GameStartedEvent gameStartedEvent) => GunTurnRate = 20;

        public override void OnRoundStarted(RoundStartedEvent roundStartedEvent) => TargetSpeed = 8;
    }

    private BaseBot _bot;

    private void SetMaximums(double speed, double turnRate, double gunTurnRate, double radarTurnRate)
    {
        _bot.MaxSpeed = speed;
        _bot.MaxTurnRate = turnRate;
        _bot.MaxGunTurnRate = gunTurnRate;
        _bot.MaxRadarTurnRate = radarTurnRate;
    }

    private void AssertNextIntent(double? speed, double? turnRate, double? gunTurnRate, double? radarTurnRate)
    {
        var turnNumber = _bot.TurnNumber;
        Server.ResetBotIntentEvent();
        Server.ContinueBotIntent();
        try
        {
            _bot.Go();
        }
        catch (ThreadInterruptedException)
        {
            // A base bot has no thread of its own to wait in for the next turn
        }
        Assert.That(Server.AwaitBotIntent(CiWaitMs), Is.True);
        var intent = Server.BotIntent;
        Assert.That(new[] { intent.TargetSpeed, intent.TurnRate, intent.GunTurnRate, intent.RadarTurnRate },
            Is.EqualTo(new[] { speed, turnRate, gunTurnRate, radarTurnRate }));
        Assert.That(AwaitCondition(() => _bot.TurnNumber > turnNumber, CiWaitMs), Is.True);
    }

    private void StartNextRound()
    {
        var turnNumber = _bot.TurnNumber;
        Server.SendRaw("{\"type\":\"RoundStartedEvent\",\"roundNumber\":2}");
        Server.SetBotStateAndAwaitTick(energy: 100, gunHeat: 0);
        Assert.That(AwaitCondition(() => _bot.TurnNumber > turnNumber, CiWaitMs), Is.True);
    }

    private void StartNextGame()
    {
        var turnNumber = _bot.TurnNumber;
        Server.SendGameStarted(); // the first round starts when the bot is ready
        Assert.That(AwaitCondition(() => _bot.TurnNumber > turnNumber, CiWaitMs), Is.True);
    }

    [Test]
    public void ANewMaximumCountsForWhatTheBotAskedForInAnEarlierTurn()
    {
        _bot = StartAndAwaitTick();
        _bot.TargetSpeed = 8;
        _bot.TurnRate = 10;
        _bot.GunTurnRate = 20;
        _bot.RadarTurnRate = 45;
        AssertNextIntent(8, 10, 20, 45);
        SetMaximums(1, 2, 3, 4);
        AssertNextIntent(1, 2, 3, 4);
        _bot.SetStop();
        AssertNextIntent(0, 0, 0, 0);
        SetMaximums(5, 6, 7, 8);
        AssertNextIntent(0, 0, 0, 0);
        _bot.SetResume();
        AssertNextIntent(5, 6, 7, 8);
    }

    [Test]
    public void ANewMaximumDoesNotBringBackWhatTheBotAskedForInAnEarlierRound()
    {
        _bot = StartAndAwaitTick();
        _bot.TargetSpeed = 8;
        _bot.TurnRate = 10;
        _bot.GunTurnRate = 20;
        _bot.RadarTurnRate = 45;
        AssertNextIntent(8, 10, 20, 45);
        StartNextRound();
        SetMaximums(1, 2, 3, 4);
        AssertNextIntent(null, null, null, null);
    }

    [Test]
    public void ANewRoundStartsWithoutWhatTheBotAskedForInTheRoundBefore()
    {
        _bot = StartAndAwaitTick();
        AssertNextIntent(null, null, null, null);
        _bot.TargetSpeed = 8;
        _bot.TurnRate = 10;
        _bot.GunTurnRate = 20;
        _bot.RadarTurnRate = 45;
        AssertNextIntent(8, 10, 20, 45);
        StartNextRound();
        AssertNextIntent(null, null, null, null);
    }

    [Test]
    public void WhatTheBotAsksForBeforeTheFirstTurnCountsInTheFirstTurn()
    {
        _bot = new EarlyBot(Server.ServerUrl);
        StartAsync(_bot);
        AwaitGameStarted(_bot);
        AwaitTick(_bot);
        _bot.MaxTurnRate = 4;
        AssertNextIntent(8, 4, 20, null);
        StartNextRound();
        AssertNextIntent(8, null, null, null);
        StartNextGame();
        AssertNextIntent(8, null, 20, null);
    }

    [Test]
    public void ANewRoundStartsWithoutAShotTheBotAskedForInTheRoundBefore()
    {
        _bot = StartAndAwaitTick();
        StartNextRound(); // with a cold gun
        AssertNextIntent(null, null, null, null);
        Assert.That(_bot.SetFire(1), Is.True);
        StartNextRound();
        AssertNextIntent(null, null, null, null);
        Assert.That(Server.BotIntent.Firepower, Is.Null);
    }
}

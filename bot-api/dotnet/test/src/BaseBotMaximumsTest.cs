using System.Threading;
using NUnit.Framework;

namespace Robocode.TankRoyale.BotApi.Tests;

/// <summary>
/// The maximums count for what a <see cref="BaseBot"/> asked for in an earlier turn (MOVE-006). A base bot sends its rates
/// once, and the server goes on with them. The Java and Python twins are BaseBotMaximumsTest.java and
/// test_base_bot_maximums.py, and the TypeScript twin is BaseBotMaximums.test.ts.
/// </summary>
[TestFixture]
[Category("Unit")]
[Category("CMD")]
[Category("TR-API-CMD-005")]
public class BaseBotMaximumsTest : AbstractBotTest
{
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
        var turnNumber = _bot.TurnNumber;
        Server.SendRaw("{\"type\":\"RoundStartedEvent\",\"roundNumber\":2}");
        Server.SetBotStateAndAwaitTick(energy: 100);
        Assert.That(AwaitCondition(() => _bot.TurnNumber > turnNumber, CiWaitMs), Is.True);
        SetMaximums(1, 2, 3, 4);
        AssertNextIntent(null, null, null, null);
    }
}

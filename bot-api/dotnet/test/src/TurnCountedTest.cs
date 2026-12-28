using System;
using System.Reflection;
using System.Threading;
using System.Threading.Tasks;
using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Internal;

namespace Robocode.TankRoyale.BotApi.Tests;

/// <summary>
/// A bot goes on only when the Bot API has counted the turn, also when its thread wakes while that is going on (MOVE-009). The
/// Java and Python twins are TurnCountedTest.java and test_turn_counted.py. TypeScript has no twin, because the bot and its
/// ticks share one thread there.
/// </summary>
[TestFixture]
[Category("Unit")]
[Category("CMD")]
[Category("TR-API-CMD-006")]
public class TurnCountedTest : AbstractBotTest
{
    /// <summary>Turns the radar 100 degrees, and tells what is left after one turn.</summary>
    private class RadarBot : Bot
    {
        public readonly TaskCompletionSource<double> Remaining = new();

        public RadarBot(Uri serverUrl) : base(BotInfo, serverUrl)
        {
        }

        public override void Run()
        {
            SetTurnRadarLeft(100);
            Thread.Sleep(400); // time enough for the Bot API to count the turn if it has not done so yet
            Go();
            Remaining.TrySetResult(RadarTurnRemaining);
        }
    }

    /// <summary>
    /// Wakes the bot's thread when the Bot API has the tick of a turn, and lets it take its time before it counts the turn.
    /// </summary>
    private static void WakeBeforeCounting(Bot bot, int turnNumber)
    {
        var monitor = typeof(BaseBotInternals).GetField("_nextTurnMonitor", BindingFlags.Instance | BindingFlags.NonPublic)!
            .GetValue(bot.BaseBotInternals)!;
        bot.BaseBotInternals.InternalEventHandlers.OnNextTurn.Subscribe(tick =>
        {
            if (tick.TurnNumber != turnNumber) return;
            lock (monitor)
            {
                Monitor.PulseAll(monitor);
            }
            Thread.Sleep(200);
        }, 120); // before the turn is counted
    }

    [TestCase(1, TestName = "OrdersGivenAtTheStartOfRunAreNotLost")]
    [TestCase(2, TestName = "TheTurnIsCountedWhenGoReturns")]
    public void TheRadarTurnIsKept(int slowTurnNumber)
    {
        var bot = new RadarBot(Server.ServerUrl);
        WakeBeforeCounting(bot, slowTurnNumber);
        Server.SetTurnMade(0, 75);
        StartAsync(bot);
        Server.ContinueBotIntent();
        AwaitBotIntent();
        Assert.That(Server.BotIntent.RadarTurnRate, Is.EqualTo(75));
        Assert.That(bot.Remaining.Task.Wait(CiWaitMs), Is.True);
        Assert.That(bot.Remaining.Task.Result, Is.EqualTo(25));
    }
}

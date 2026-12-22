using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Events;

namespace Robocode.TankRoyale.BotApi.Tests.Internal;

/// <summary>
/// Interrupts the handlers of a bot that runs on its own thread, through its own blocking calls. The shared scenarios
/// cover the event queue alone. The Java and Python twins are InterruptibleHandlerTest.java and
/// test_interruptible_handler.py.
/// </summary>
[TestFixture]
[Category("Unit")]
[Category("EVT")]
public class InterruptibleHandlerTest : AbstractBotTest
{
    private const int Handlers = 5;

    [Test]
    [Category("TR-API-EVT-012")]
    public void InterruptibleHandlerEndsAtItsBlockingCall() =>
        Assert.That(TraceOf(bot =>
        {
            bot.Interruptible = true;
            bot.Go();
        }), Has.All.StartsWith("begin"));

    [Test]
    [Category("TR-API-EVT-012")]
    public void HandlerThatIsNotInterruptibleRunsToItsEnd() =>
        AssertThatEveryHandlerEnds(TraceOf(bot => bot.Go()));

    [Test]
    [Category("TR-API-EVT-013")]
    public void ScanHandlerEndsAtItsRescan() =>
        Assert.That(TraceOf(bot => bot.Rescan()), Has.All.StartsWith("begin"));

    [Test]
    [Category("TR-API-EVT-013")]
    public void ScanHandlerIsNotInterruptibleAfterItsRescan() =>
        // The first scan after the rescan would interrupt it, so the rescan is made in a turn without a scan
        AssertThatEveryHandlerEnds(TraceOf(bot =>
        {
            bot.SkipScans = 1;
            bot.Rescan();
            bot.Go();
        }));

    private static void AssertThatEveryHandlerEnds(IReadOnlyList<string> trace)
    {
        for (var i = 0; i + 1 < trace.Count; i += 2)
        {
            Assert.That(trace[i], Does.StartWith("begin"));
            Assert.That(trace[i + 1], Is.EqualTo(trace[i].Replace("begin", "end")));
        }
    }

    private IReadOnlyList<string> TraceOf(Action<ScannedEveryTurnBot> blockingCall)
    {
        var bot = new ScannedEveryTurnBot(Server.ServerUrl, blockingCall);
        StartAsync(bot);
        var deadline = DateTime.UtcNow.AddSeconds(20);
        while (bot.Trace.Count(entry => entry.StartsWith("begin")) < Handlers)
        {
            Assert.That(DateTime.UtcNow, Is.LessThan(deadline), $"Trace: {string.Join(", ", bot.Trace)}");
            Server.ContinueBotIntent();
            Thread.Sleep(5);
        }
        return bot.Trace.ToArray();
    }

    /// <summary>Is scanned in every turn from a given one, and records how far each scan handler gets.</summary>
    private class ScannedEveryTurnBot : Bot
    {
        // The mocked server sends a scan of turn 1 in every turn; it is too old from here on
        private const int FirstTurn = 5;

        private readonly Action<ScannedEveryTurnBot> _blockingCall;

        public ConcurrentQueue<string> Trace { get; } = new();
        public volatile int SkipScans;

        public ScannedEveryTurnBot(Uri serverUrl, Action<ScannedEveryTurnBot> blockingCall) : base(BotInfo, serverUrl) =>
            _blockingCall = blockingCall;

        public override void Run()
        {
            while (IsRunning)
                Go();
        }

        public override void OnTick(TickEvent e)
        {
            if (SkipScans > 0)
                SkipScans--;
            else if (e.TurnNumber >= FirstTurn)
                BaseBotInternals.AddEvent(new ScannedBotEvent(e.TurnNumber, 1, 2, 100, 0, 0, 0, 0));
        }

        public override void OnScannedBot(ScannedBotEvent e)
        {
            if (e.TurnNumber < FirstTurn) return;
            Trace.Enqueue($"begin {e.TurnNumber}");
            _blockingCall(this);
            Trace.Enqueue($"end {e.TurnNumber}");
        }
    }
}

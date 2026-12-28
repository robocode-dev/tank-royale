using System;
using System.Collections.Generic;
using System.Reflection;
using System.Threading;
using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Events;
using Robocode.TankRoyale.BotApi.Internal;

namespace Robocode.TankRoyale.BotApi.Tests.Internal;

/// <summary>
/// Round-ownership lifecycle tests, the .NET twin of the Java
/// BaseBotInternalsLifecycleTest and the Python test_round_lifecycle.py.
/// </summary>
[TestFixture]
[Category("Unit")]
[Category("BOT")]
public class BaseBotInternalsLifecycleTest
{
    private class TestBot : BaseBot
    {
        public int DispatchedTicks { get; private set; }

        public TestBot() : base(new BotInfo("LifecycleTest", "1.0", new List<string> { "Test" },
            null, null, null, new HashSet<string> { "classic" }, null, null, null))
        {
        }

        public override void OnTick(TickEvent e) => DispatchedTicks++;
    }

    /// <summary>
    /// Minimal IBot proxy: Run() throws, every other member is a harmless default. Mirrors the
    /// java.lang.reflect.Proxy stub the Java lifecycle test uses.
    /// </summary>
    public class ExplodingBotProxy : DispatchProxy
    {
        protected override object Invoke(MethodInfo targetMethod, object[] args)
        {
            if (targetMethod!.Name == nameof(IBot.Run))
                throw new InvalidOperationException("boom");

            // End the post-run() pre-warm loop on the first Go(), the way a stopped bot does.
            // Letting it spin allocates per call and can exhaust the test host.
            if (targetMethod.Name == nameof(IBot.Go))
                throw new ThreadInterruptedException();

            var returnType = targetMethod.ReturnType;
            if (returnType == typeof(void) || !returnType.IsValueType) return null;
            return Activator.CreateInstance(returnType);
        }
    }

    private static void SetTickEvent(BaseBotInternals internals, TickEvent tick)
    {
        var field = typeof(BaseBotInternals).GetField("_tickEvent", BindingFlags.NonPublic | BindingFlags.Instance);
        field!.SetValue(internals, tick);
    }

    private static void SetThread(BaseBotInternals internals, Thread thread)
    {
        var field = typeof(BaseBotInternals).GetField("_thread", BindingFlags.NonPublic | BindingFlags.Instance);
        field!.SetValue(internals, thread);
    }

    private static void SetRunning(BaseBotInternals internals, bool running)
    {
        var property = typeof(BaseBotInternals).GetProperty("IsRunning",
            BindingFlags.Public | BindingFlags.Instance);
        property!.SetValue(internals, running);
    }

    [Test]
    [Category("TCK")]
    [Category("TR-API-TCK-018")]
    public void StaleThreadCannotDispatchAfterNextRoundTakesOwnership()
    {
        var internals = new TestBot().BaseBotInternals;
        SetRunning(internals, true);

        // The round is owned by some other thread — this one is stale.
        SetThread(internals, new Thread(() => { }));

        Assert.Throws<ThreadInterruptedException>(() => internals.DispatchEvents(1));
    }

    [Test]
    [Category("TCK")]
    [Category("TR-API-TCK-019")]
    public void FinalTickEventsAreFlushedAfterTheBotThreadLosesOwnership()
    {
        var bot = new TestBot();
        var internals = bot.BaseBotInternals;

        var tick = new TickEvent(1, 1, null, new List<BulletState>(), new List<BotEvent>());
        SetTickEvent(internals, tick);
        internals.AddEventsFromTick(tick);

        // StopThread() invalidates bot-thread ownership, so the bot thread can no longer drain
        // the queue itself. The WebSocket thread must still be able to — this is what the
        // game-ended, game-aborted and disconnected paths rely on.
        internals.StopThread();
        internals.FlushFinalTurnEvents();

        Assert.That(bot.DispatchedTicks, Is.EqualTo(1));
    }

    /// <summary>Handles the last events of its round while its first scan handler is still running.</summary>
    private class RoundEndsInHandlerBot : TestBot
    {
        public List<string> Trace { get; } = new();

        public override void OnDeath(DeathEvent e) => Trace.Add($"death {e.TurnNumber}");

        public override void OnScannedBot(ScannedBotEvent e)
        {
            Trace.Add($"begin {e.TurnNumber}");
            if (e.TurnNumber == 1)
            {
                BaseBotInternals.SetInterruptible(true);
                SetTickEvent(BaseBotInternals, new TickEvent(2, 1, null, new List<BulletState>(), new List<BotEvent>()));
                BaseBotInternals.AddEvent(new ScannedBotEvent(2, 1, 2, 100, 0, 0, 0, 0));
                BaseBotInternals.AddEvent(new DeathEvent(2));
                BaseBotInternals.FlushFinalTurnEvents();
            }
            Trace.Add($"end {e.TurnNumber}");
        }
    }

    [Test]
    [Category("EVT")]
    [Category("TR-API-EVT-012")]
    public void WaitingHandlerNeitherHoldsBackTheLastEventsOfARoundNorIsInterruptedByThem()
    {
        var bot = new RoundEndsInHandlerBot();
        var internals = bot.BaseBotInternals;
        SetTickEvent(internals, new TickEvent(1, 1, null, new List<BulletState>(), new List<BotEvent>()));
        internals.AddEvent(new ScannedBotEvent(1, 1, 2, 100, 0, 0, 0, 0));

        internals.DispatchEvents(1);

        Assert.That(bot.Trace, Is.EqualTo(new[] { "begin 1", "death 2", "begin 2", "end 2", "end 1" }));
    }

    [Test]
    public void WaitForNextTurnUnwindsWhenNoThreadOwnsTheRound()
    {
        var internals = new TestBot().BaseBotInternals;
        SetTickEvent(internals, new TickEvent(1, 1, null, new List<BulletState>(), new List<BotEvent>()));

        // A BaseBot with no Run() loop owns no thread, so the blocking wait unwinds right after
        // the intent was sent by Execute(). Mirrored by the Java and Python lifecycle tests.
        var waitForNextTurn = typeof(BaseBotInternals).GetMethod("WaitForNextTurn",
            BindingFlags.NonPublic | BindingFlags.Instance);

        var ex = Assert.Throws<TargetInvocationException>(() => waitForNextTurn!.Invoke(internals, new object[] { 1 }));
        Assert.That(ex.InnerException, Is.InstanceOf<ThreadInterruptedException>());
    }

    [Test]
    [Category("TCK")]
    [Category("TR-API-TCK-020")]
    public void UnexpectedErrorFromRunStillDrainsFinalTurnEvents()
    {
        var bot = new TestBot();
        var internals = bot.BaseBotInternals;

        var tick = new TickEvent(1, 1, null, new List<BulletState>(), new List<BotEvent>());
        SetTickEvent(internals, tick);
        internals.AddEventsFromTick(tick);
        internals.InternalEventHandlers.OnNextTurn.Publish(tick); // the turn is counted, so Run() may start

        // Run() blowing up must not cost the bot its final-turn events.
        internals.StartThread(DispatchProxy.Create<IBot, ExplodingBotProxy>());

        var deadline = DateTime.UtcNow.AddSeconds(2);
        try
        {
            while (bot.DispatchedTicks == 0 && DateTime.UtcNow < deadline)
            {
                Thread.Sleep(5);
            }
        }
        finally
        {
            internals.StopThread();
        }

        Assert.That(bot.DispatchedTicks, Is.GreaterThanOrEqualTo(1));
    }

    [Test]
    public void StopThreadDoesNotThrowBeforeTheFirstTickOfARound()
    {
        var internals = new TestBot().BaseBotInternals;
        SetRunning(internals, true);

        // No tick has arrived yet. EnableEventHandling(false) must not throw here, otherwise
        // StopThread() aborts and leaves a stale thread owning the round.
        Assert.DoesNotThrow(() => internals.StopThread());
        Assert.That(internals.IsRunning, Is.False);
    }
}

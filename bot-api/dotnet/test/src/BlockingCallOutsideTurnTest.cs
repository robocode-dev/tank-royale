using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Events;

namespace Robocode.TankRoyale.BotApi.Tests;

/// <summary>
/// Makes blocking calls in the handlers that run when the bot has no turn to take. Such a call ends its handler, and
/// nothing else (EVH-004). The Java and Python twins are BlockingCallOutsideTurnTest.java and
/// test_blocking_call_outside_turn.py, and the TypeScript twin is in BotLifecycle.test.ts.
/// </summary>
[TestFixture]
[Category("Unit")]
[Category("TCK")]
[Category("TR-API-TCK-025")]
public class BlockingCallOutsideTurnTest : AbstractBotTest
{
    private ConcurrentQueue<string> _trace;
    private ManualResetEventSlim _stopped;

    [SetUp]
    public void SetUpTrace()
    {
        _trace = new ConcurrentQueue<string>();
        _stopped = new ManualResetEventSlim(false);
    }

    [Test]
    public void BlockingCallWhenARoundEndsKeepsTheLastEventsAndTheNextRound()
    {
        StartBot("round ended");

        Server.SendRaw(Tick(1, 100, WonRound));
        Server.SendRoundEndedForBot(1, 100);
        StartRound2();

        AssertTrace("round ended", "won round", "tick in run 2");
    }

    [Test]
    public void BlockingCallWhenAGameEndsKeepsTheLastEventsAndTheNextGame()
    {
        StartBot("game ended");

        Server.SendRaw(Tick(1, 100, WonRound));
        Server.SendRaw(GameEnded);
        Server.SendGameStarted(); // the server starts a round when the bot is ready

        AssertTrace("game ended", "won round", "game started", "tick in run 2");
    }

    [Test]
    public void BlockingCallWhenTheNextGameStartsKeepsThatGame()
    {
        StartBot("game started");
        Server.SendRaw(GameEnded);
        AwaitTrace("game ended");
        _trace.Clear();

        Server.SendGameStarted(); // the server starts a round when the bot is ready

        AssertTrace("game started", "tick in run 2");
    }

    [Test]
    public void BlockingCallWhenTheConnectionIsLostLetsTheBotStop()
    {
        StartBot("disconnected");

        Server.SendRaw(Tick(1, 100, WonRound));
        AwaitTrace("tick 100 received");
        Server.CloseConnection();

        Assert.That(_stopped.Wait(CiWaitMs), Is.True, "Start() returns");
        AssertTrace("disconnected", "won round");
    }

    /// <summary>Starts a bot that makes a blocking call in the given handler, and waits until it runs.</summary>
    private void StartBot(string blockingHandler)
    {
        var bot = new TracingBot(Server.ServerUrl, _trace, blockingHandler);
        var stopped = _stopped;
        new Thread(() =>
        {
            bot.Start();
            stopped.Set();
        }) { IsBackground = true }.Start();
        AwaitTrace("run 1");
    }

    private void StartRound2()
    {
        Server.SendRaw("{\"type\":\"RoundStartedEvent\",\"roundNumber\":2}");
        Server.SendRaw(Tick(2, 1, ""));
    }

    private void AwaitTrace(string entry)
    {
        SpinWait.SpinUntil(() => _trace.Contains(entry), CiWaitMs);
        Assert.That(_trace, Does.Contain(entry));
    }

    /// <summary>Asserts that the entries were traced in this order, and that no blocking call returned.</summary>
    private void AssertTrace(params string[] expected)
    {
        AwaitTrace(expected[^1]);
        using IEnumerator<string> entries = _trace.ToList().GetEnumerator();
        foreach (var entry in expected)
        {
            var found = false;
            while (!found && entries.MoveNext()) found = entries.Current == entry;
            Assert.That(found, Is.True, $"[{string.Join(", ", expected)}] in [{string.Join(", ", _trace)}]");
        }
        Assert.That(_trace, Does.Not.Contain("not reached"));
    }

    /// <summary>Leaves the events in the queue in its first run, and plays in the next.</summary>
    private class TracingBot : Bot
    {
        private readonly ConcurrentQueue<string> _trace;
        private readonly string _blockingHandler;
        private volatile int _runs;

        public TracingBot(Uri serverUrl, ConcurrentQueue<string> trace, string blockingHandler) : base(BotInfo, serverUrl)
        {
            _trace = trace;
            _blockingHandler = blockingHandler;
        }

        private void Handle(string handler)
        {
            _trace.Enqueue(handler);
            if (handler != _blockingHandler || !HasTurn()) return;
            Go(); // ends the handler, because the bot has no turn to take
            _trace.Enqueue("not reached");
        }

        /// <summary>Before the first turn, a blocking call sends the intent and returns.</summary>
        private bool HasTurn()
        {
            try
            {
                return TurnNumber >= 0;
            }
            catch (BotException)
            {
                return false;
            }
        }

        public override void Run()
        {
            _runs++;
            _trace.Enqueue($"run {_runs}");
            if (_runs == 1)
            {
                while (TurnNumber != 100) Thread.Sleep(1);
                _trace.Enqueue("tick 100 received");
                Thread.Sleep(10_000); // interrupted when the round is over
            }
            while (IsRunning) Go();
        }

        public override void OnTick(TickEvent e) => _trace.Enqueue($"tick in run {_runs}");

        public override void OnWonRound(WonRoundEvent e) => _trace.Enqueue("won round");

        public override void OnRoundEnded(RoundEndedEvent e) => Handle("round ended");

        public override void OnGameStarted(GameStartedEvent e) => Handle("game started");

        public override void OnGameEnded(GameEndedEvent e) => Handle("game ended");

        public override void OnDisconnected(DisconnectedEvent e) => Handle("disconnected");
    }

    private const string WonRound = "{\"type\":\"WonRoundEvent\",\"turnNumber\":100}";

    private const string GameEnded = "{\"type\":\"GameEndedEventForBot\",\"numberOfRounds\":1,\"results\":{\"rank\":1,"
        + "\"survival\":0,\"lastSurvivorBonus\":0,\"bulletDamage\":0,\"bulletKillBonus\":0,\"ramDamage\":0,"
        + "\"ramKillBonus\":0,\"totalScore\":0,\"firstPlaces\":0,\"secondPlaces\":0,\"thirdPlaces\":0}}";

    private static string Tick(int round, int turn, string events) =>
        $"{{\"type\":\"TickEventForBot\",\"roundNumber\":{round},\"turnNumber\":{turn},"
        + "\"botState\":{\"isDroid\":false,\"energy\":100,\"x\":100,\"y\":100,\"direction\":0,\"gunDirection\":0,"
        + "\"radarDirection\":0,\"radarSweep\":0,\"speed\":0,\"turnRate\":0,\"gunTurnRate\":0,\"radarTurnRate\":0,"
        + $"\"gunHeat\":0,\"enemyCount\":1,\"isDebuggingEnabled\":false}},\"bulletStates\":[],\"events\":[{events}]}}";
}

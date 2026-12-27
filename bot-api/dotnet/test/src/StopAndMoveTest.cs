using System;
using System.Collections.Concurrent;
using System.Linq;
using System.Threading.Tasks;
using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Events;
using Robocode.TankRoyale.BotApi.Tests.Test_utils;

namespace Robocode.TankRoyale.BotApi.Tests;

/// <summary>
/// What is left of a move, which maximum counts, and what a bot does while it is stopped and when it resumes
/// (MOVE-002, MOVE-003, MOVE-004, MOVE-006). The
/// Java and Python twins are StopAndMoveTest.java and test_stop_and_move.py, and the TypeScript twin is
/// StopAndMove.test.ts.
/// </summary>
[TestFixture]
[Category("Unit")]
[Category("CMD")]
[Category("TR-API-CMD-005")]
public class StopAndMoveTest : AbstractBotTest
{
    /// <summary>Does in its own thread what the test asks for.</summary>
    private class SteppedBot : Bot
    {
        private readonly BlockingCollection<Action> _steps = new();

        public SteppedBot(Uri serverUrl) : base(BotInfo, serverUrl)
        {
        }

        public override void Run()
        {
            while (IsRunning)
                if (_steps.TryTake(out var step, 10))
                    step();
        }

        public void Step(Action step)
        {
            var done = new TaskCompletionSource();
            _steps.Add(() =>
            {
                try
                {
                    step();
                    done.TrySetResult();
                }
                catch (Exception e)
                {
                    done.TrySetException(e);
                    throw;
                }
            });
            Assert.That(done.Task.Wait(CiWaitMs), Is.True);
        }
    }

    private SteppedBot _bot;
    private double _direction;

    [SetUp]
    public void StartBot()
    {
        _direction = MockedServer.BotDirection;
        _bot = new SteppedBot(Server.ServerUrl);
        Server.SetTurnMade(0, 0);
        StartAsync(_bot);
        _bot.Step(() => { });
    }

    /// <summary>The bot sends its orders, and the server makes a turn with them.</summary>
    private void Turn(double speed, double bodyTurn = 0, double gunTurn = 0, double radarTurn = 0)
    {
        _direction += bodyTurn;
        Server.SetTurnMade(gunTurn, radarTurn);
        Server.SetInitialBotState(speed: speed, direction: _direction);
        Server.ContinueBotIntent();
        _bot.Step(_bot.Go);
    }

    /// <summary>The server makes a turn with the orders that the bot sent last, because the bot is late.</summary>
    private void LateTurn(double speed, double gunTurn = 0)
    {
        var turnNumber = _bot.TurnNumber + 1;
        Server.SetTurnMade(gunTurn, 0);
        Server.SetBotStateAndAwaitTick(speed: speed);
        // The bot takes one message at a time, so it is done with the tick when it has the next message
        Server.SendRaw($"{{\"type\":\"SkippedTurnEvent\",\"turnNumber\":{turnNumber}}}");
        _bot.Step(() => Assert.That(AwaitCondition(() =>
            _bot.TurnNumber == turnNumber && _bot.Events.OfType<SkippedTurnEvent>().Any(), 5000), Is.True));
    }

    private void AssertRemaining(double distance, double turn, double gunTurn, double radarTurn) =>
        Assert.That(new[] { _bot.DistanceRemaining, _bot.TurnRemaining, _bot.GunTurnRemaining, _bot.RadarTurnRemaining },
            Is.EqualTo(new[] { distance, turn, gunTurn, radarTurn }));

    private void AssertSent(double speed, double turnRate, double gunTurnRate, double radarTurnRate)
    {
        var intent = Server.BotIntent;
        Assert.That(new[] { intent.TargetSpeed, intent.TurnRate, intent.GunTurnRate, intent.RadarTurnRate },
            Is.EqualTo(new double?[] { speed, turnRate, gunTurnRate, radarTurnRate }));
    }

    private void MoveAndTurn()
    {
        _bot.Step(() =>
        {
            _bot.SetForward(100);
            _bot.SetTurnLeft(45);
            _bot.SetTurnGunLeft(90);
            _bot.SetTurnRadarLeft(200);
        });
        Turn(1, 10, 20, 45);
        AssertRemaining(99, 35, 70, 155);
    }

    [Test]
    public void TheDistanceIsReducedByTheSpeedInEachTurn()
    {
        _bot.Step(() => _bot.SetForward(4));
        Turn(1);
        AssertRemaining(3, 0, 0, 0);
        Turn(2);
        AssertRemaining(1, 0, 0, 0);
        Turn(1);
        AssertRemaining(0, 0, 0, 0);
        Turn(0);
        AssertRemaining(0, 0, 0, 0);
    }

    [Test]
    public void NothingIsLeftWhenTheBotDrovePastItsGoalAndStandsStill()
    {
        _bot.Step(() => _bot.SetForward(100));
        Turn(8);
        _bot.Step(() => _bot.SetForward(1));
        Turn(6);
        Turn(4);
        Turn(2);
        AssertRemaining(-11, 0, 0, 0);
        Turn(0);
        AssertRemaining(0, 0, 0, 0);
        Turn(0);
        AssertSent(0, 0, 0, 0);
    }

    [Test]
    public void ATurnMadeBeforeTheServerKnewOfAMoveDoesNotCount()
    {
        _bot.Step(() => _bot.SetForward(100));
        Turn(1);
        _bot.Step(() => _bot.SetForward(50));
        LateTurn(2);
        Turn(3);
        AssertRemaining(47, 0, 0, 0);
    }

    [Test]
    public void TheLastMaximumSpeedCountsForAMove()
    {
        Turn(0);
        _bot.Step(() =>
        {
            _bot.MaxSpeed = 0;
            _bot.SetForward(100);
            _bot.MaxSpeed = 8;
        });
        Turn(1);
        AssertSent(1, 0, 0, 0);
        Turn(2);
        Turn(3);
        _bot.Step(() =>
        {
            _bot.SetForward(100);
            _bot.MaxSpeed = 2;
        });
        Turn(2);
        AssertSent(2, 0, 0, 0);
        _bot.Step(() =>
        {
            _bot.SetForward(double.PositiveInfinity);
            _bot.MaxSpeed = 5;
        });
        Turn(3);
        AssertSent(5, 0, 0, 0);
        _bot.Step(() => _bot.MaxSpeed = 2);
        Turn(2);
        AssertSent(2, 0, 0, 0);
    }

    [Test]
    public void TheLastMaximumsCountForATargetSpeedAndTurns()
    {
        _bot.Step(() =>
        {
            _bot.TargetSpeed = 8;
            _bot.SetTurnLeft(90);
            _bot.SetTurnGunLeft(90);
            _bot.SetTurnRadarLeft(90);
            _bot.MaxSpeed = 1;
            _bot.MaxTurnRate = 2;
            _bot.MaxGunTurnRate = 3;
            _bot.MaxRadarTurnRate = 4;
        });
        Turn(0);
        AssertSent(1, 2, 3, 4);
        _bot.Step(() =>
        {
            _bot.TargetSpeed = -8;
            _bot.TurnRate = -10;
            _bot.GunTurnRate = -20;
            _bot.RadarTurnRate = -45;
            _bot.MaxSpeed = 5;
            _bot.MaxTurnRate = 6;
            _bot.MaxGunTurnRate = 7;
            _bot.MaxRadarTurnRate = 8;
        });
        Turn(0);
        AssertSent(-5, -6, -7, -8);
    }

    [Test]
    public void ANewMaximumDoesNotStartAStoppedBot()
    {
        _bot.Step(() =>
        {
            _bot.TargetSpeed = 8;
            _bot.TurnRate = 10;
            _bot.SetStop();
            _bot.MaxSpeed = 5;
            _bot.MaxTurnRate = 6;
        });
        Turn(0);
        AssertSent(0, 0, 0, 0);
        _bot.Step(_bot.SetResume);
        Turn(1);
        AssertSent(5, 6, 0, 0);
    }

    [Test]
    public void AStoppedBotStaysStopped()
    {
        MoveAndTurn();
        _bot.Step(() => _bot.SetStop());
        AssertRemaining(0, 0, 0, 0);
        for (var i = 0; i < 3; i++)
        {
            Turn(0);
            AssertSent(0, 0, 0, 0);
            AssertRemaining(0, 0, 0, 0);
            Assert.That(_bot.IsStopped, Is.True);
        }
    }

    [Test]
    public void AStoppedBotBrakesAndStaysWhereItStands()
    {
        _bot.Step(() => _bot.SetForward(100));
        Turn(3);
        _bot.Step(() => _bot.SetStop());
        foreach (var speed in new[] { 1, 0, 0 })
        {
            Turn(speed);
            AssertSent(0, 0, 0, 0);
            AssertRemaining(0, 0, 0, 0);
        }
    }

    [Test]
    public void AnOrderGivenWhileAStoppedBotBrakesIsCarriedOut()
    {
        _bot.Step(() => _bot.SetForward(100));
        Turn(8);
        _bot.Step(() => _bot.SetStop());
        Turn(6);
        ReverseWhileBraking();
    }

    [Test]
    public void AnOrderGivenWhileTheBotBrakesPastItsGoalIsCarriedOut()
    {
        _bot.Step(() => _bot.SetForward(100));
        Turn(8);
        _bot.Step(() => _bot.SetForward(1));
        Turn(6);
        AssertRemaining(-5, 0, 0, 0);
        ReverseWhileBraking();
    }

    private void ReverseWhileBraking()
    {
        _bot.Step(() => _bot.SetForward(-100));
        Turn(4);
        Turn(2);
        Turn(0);
        AssertRemaining(-106, 0, 0, 0);
        Turn(-1);
        AssertSent(-1, 0, 0, 0);
        AssertRemaining(-105, 0, 0, 0);
    }

    [Test]
    public void AStoppedBotKeepsItsRatesFromBeingSent()
    {
        _bot.Step(() =>
        {
            _bot.TargetSpeed = 5;
            _bot.TurnRate = 4;
            _bot.GunTurnRate = 3;
            _bot.RadarTurnRate = 2;
        });
        Turn(1);
        _bot.Step(() => _bot.SetStop());
        Turn(0);
        Turn(0);
        AssertSent(0, 0, 0, 0);
        _bot.Step(_bot.SetResume);
        Turn(1);
        AssertSent(5, 4, 3, 2);
        AssertRemaining(double.PositiveInfinity, double.PositiveInfinity, double.PositiveInfinity,
            double.PositiveInfinity);
    }

    [Test]
    public void ABotThatResumesGetsBackWhatItHadLeft()
    {
        MoveAndTurn();
        _bot.Step(() => _bot.SetStop());
        Turn(0);
        Turn(0);
        _bot.Step(_bot.SetResume);
        AssertRemaining(99, 35, 70, 155);
        Assert.That(_bot.IsStopped, Is.False);
        Turn(1, 10, 20, 45);
        AssertSent(1, 10, 30, 75);
        AssertRemaining(98, 25, 50, 110);
    }

    [Test]
    public void AnOrderGivenWhileStoppedIsCarriedOutUntilTheBotResumes()
    {
        MoveAndTurn();
        _bot.Step(() => _bot.SetStop());
        Turn(0);
        _bot.Step(() => _bot.SetForward(-20));
        Turn(-1);
        AssertSent(-1, 0, 0, 0);
        AssertRemaining(-19, 0, 0, 0);
        _bot.Step(() => _bot.SetStop()); // already stopped
        AssertRemaining(-19, 0, 0, 0);
        _bot.Step(_bot.SetResume);
        AssertRemaining(99, 35, 70, 155);
    }

    [Test]
    public void AStopThatOverwritesSavesTheNewestOrders()
    {
        MoveAndTurn();
        _bot.Step(() => _bot.SetStop());
        Turn(0);
        _bot.Step(() => _bot.SetForward(-20));
        Turn(-1);
        _bot.Step(() => _bot.SetStop(true));
        AssertRemaining(0, 0, 0, 0);
        Turn(0);
        _bot.Step(_bot.SetResume);
        AssertRemaining(-19, 0, 0, 0);
    }

    [Test]
    public void ATurnMadeBeforeTheServerKnewOfTheStopCounts()
    {
        MoveAndTurn();
        _bot.Step(() => _bot.SetStop());
        LateTurn(2, 20);
        Turn(0);
        AssertRemaining(0, 0, 0, 0);
        _bot.Step(_bot.SetResume);
        AssertRemaining(97, 35, 50, 155);
    }

    [Test]
    public void AWallHitBeforeTheServerKnewOfTheStopEndsTheMoveForGood()
    {
        MoveAndTurn();
        _bot.Step(() => _bot.SetStop());
        AddHitWall();
        LateTurn(0);
        Turn(0);
        _bot.Step(_bot.SetResume);
        AssertRemaining(0, 35, 70, 155);
    }

    [TestCase(true, 0, Description = "Ramming another bot before the server knew of the stop ends the move for good")]
    [TestCase(false, 99, Description = "Being hit by another bot does not end the move")]
    public void HittingAnotherBotBeforeTheServerKnewOfTheStop(bool rammed, double distance)
    {
        MoveAndTurn();
        _bot.Step(() => _bot.SetStop());
        Server.AddEvent(new Schema.BotHitBotEvent
        {
            Type = "BotHitBotEvent", TurnNumber = _bot.TurnNumber + 1, VictimId = 2, BotId = MockedServer.MyId,
            Energy = 100, X = 100, Y = 100, Rammed = rammed
        });
        LateTurn(0);
        Turn(0);
        _bot.Step(_bot.SetResume);
        AssertRemaining(distance, 35, 70, 155);
    }

    [Test]
    public void AWallHitBeforeTheServerKnewOfAnOrderDoesNotEndIt()
    {
        _bot.Step(() => _bot.SetForward(100));
        Turn(8);
        _bot.Step(() => _bot.SetStop());
        Turn(6);
        _bot.Step(() => _bot.SetForward(-100));
        AddHitWall();
        LateTurn(0);
        Turn(-1);
        AssertSent(-1, 0, 0, 0);
        AssertRemaining(-99, 0, 0, 0);
    }

    [Test]
    public void AWallHitDoesNotEndATargetSpeed()
    {
        _bot.Step(() => _bot.TargetSpeed = 5);
        Turn(1);
        _bot.Step(() => _bot.SetStop());
        AddHitWall();
        LateTurn(0);
        _bot.Step(_bot.SetResume);
        Turn(1);
        AssertSent(5, 0, 0, 0);
    }

    private void AddHitWall() => Server.AddEvent(new Schema.BotHitWallEvent
    {
        Type = "BotHitWallEvent", TurnNumber = _bot.TurnNumber + 1, VictimId = MockedServer.MyId
    });

    [Test]
    public void ATurnMadeBeforeTheServerKnewThatTheBotResumedDoesNotCount()
    {
        MoveAndTurn();
        _bot.Step(() => _bot.SetStop());
        Turn(0);
        _bot.Step(_bot.SetResume);
        LateTurn(2, 20);
        Turn(1);
        AssertRemaining(98, 35, 70, 155);
    }
}

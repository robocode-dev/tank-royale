using System;
using Robocode.TankRoyale.BotApi.Events;
using static System.Double;

namespace Robocode.TankRoyale.BotApi.Internal;

sealed class BotInternals : IStopResumeListener
{
    private readonly IBot _bot;
    private readonly BaseBotInternals _baseBotInternals;

    private bool _overrideTurnRate;
    private bool _overrideGunTurnRate;
    private bool _overrideRadarTurnRate;
    private bool _overrideTargetSpeed;

    private double _continuousTurnRate;
    private double _continuousGunTurnRate;
    private double _continuousRadarTurnRate;
    private double _continuousTargetSpeed;

    private double _previousDirection;
    private double _previousGunDirection;
    private double _previousRadarDirection;
    private double _previousGunTurnMade;
    private double _previousRadarTurnMade;

    private bool _isOverDriving;

    private double _savedPreviousDirection;
    private double _savedPreviousGunDirection;
    private double _savedPreviousRadarDirection;
    private double _savedPreviousGunTurnMade;
    private double _savedPreviousRadarTurnMade;

    private double _savedDistanceRemaining;
    private double _savedTurnRemaining;
    private double _savedGunTurnRemaining;
    private double _savedRadarTurnRemaining;

    public BotInternals(IBot bot, BaseBotInternals baseBotInternals)
    {
        _bot = bot;
        _baseBotInternals = baseBotInternals;

        baseBotInternals.SetStopResumeHandler(this);

        var internalEventHandlers = baseBotInternals.InternalEventHandlers;

        // Priority 110 ensures ProcessTurn() runs BEFORE BaseBotInternals.OnNextTurn (priority 100)
        // which calls Monitor.PulseAll() to wake up the bot thread. This prevents a race condition
        // where the bot thread wakes up before TurnRemaining/DistanceRemaining are updated.
        internalEventHandlers.OnNextTurn.Subscribe(OnNextTurn, 110);

        // Stop the previous bot thread before BaseBotInternals.OnRoundStarted (priority 100)
        // clears the previous tick and event queue. Otherwise a custom-event condition still
        // running on the old thread can read state after the tick is cleared.
        internalEventHandlers.OnRoundStarted.Subscribe(OnRoundStartedStop, 110);
        // Start the replacement only after BaseBotInternals.OnRoundStarted has reset state. A
        // replacement started too early can observe the previous round's tick as its first tick.
        internalEventHandlers.OnRoundStarted.Subscribe(OnRoundStartedStart, 90);

        internalEventHandlers.OnGameAborted.Subscribe(OnGameAborted, 100);
        internalEventHandlers.OnRoundEnded.Subscribe(OnRoundEnded, 90);
        internalEventHandlers.OnGameEnded.Subscribe(OnGameEnded, 90);
        internalEventHandlers.OnDisconnected.Subscribe(OnDisconnected, 90);
        internalEventHandlers.OnDeath.Subscribe(OnDeath, 90);
        internalEventHandlers.OnHitWall.Subscribe(OnHitWall, 90);
        internalEventHandlers.OnHitBot.Subscribe(OnHitBot, 90);
    }

    private void OnNextTurn(TickEvent evt)
    {
        if (evt.TurnNumber == 1)
            OnFirstTurn();

        ProcessTurn();
    }

    private void OnRoundStartedStop(RoundStartedEvent evt)
    {
        _baseBotInternals.StopThread();
        _baseBotInternals.InvalidateThreadOwnership();
    }

    private void OnRoundStartedStart(RoundStartedEvent evt)
    {
        _baseBotInternals.StartThread(_bot);
    }

    private void OnFirstTurn()
    {
        ClearRemaining();
    }

    private void ClearRemaining()
    {
        DistanceRemaining = 0;
        TurnRemaining = 0;
        GunTurnRemaining = 0;
        RadarTurnRemaining = 0;

        _continuousTurnRate = 0;
        _continuousGunTurnRate = 0;
        _continuousRadarTurnRate = 0;
        _continuousTargetSpeed = 0;

        _previousDirection = _bot.Direction;
        _previousGunDirection = _bot.GunDirection;
        _previousRadarDirection = _bot.RadarDirection;
        _previousGunTurnMade = _baseBotInternals.GunTurnMade;
        _previousRadarTurnMade = _baseBotInternals.RadarTurnMade;
    }

    private void OnGameAborted(object dummy)
    {
        _baseBotInternals.StopThread();
    }

    private void OnRoundEnded(RoundEndedEvent evt)
    {
        _baseBotInternals.StopThread();
    }

    private void OnGameEnded(GameEndedEvent evt)
    {
        _baseBotInternals.StopThread();
    }

    private void OnDisconnected(DisconnectedEvent evt)
    {
        _baseBotInternals.StopThread();
    }

    private void ProcessTurn()
    {
        // No movement is possible, when the bot has become disabled
        if (_bot.IsDisabled)
        {
            ClearRemaining();
        }
        else
        {
            var bodyTurn = _bot.CalcDeltaAngle(_bot.Direction, _previousDirection);
            var gunTurn = _bot.CalcDeltaAngle(_bot.GunDirection, _previousGunDirection);
            var radarTurn = _bot.CalcDeltaAngle(_bot.RadarDirection, _previousRadarDirection);
            _previousDirection = _bot.Direction;
            _previousGunDirection = _bot.GunDirection;
            _previousRadarDirection = _bot.RadarDirection;

            // What the body and gun carry the parts above them is not a part of the turn that the bot has asked for
            UpdateTurnRemaining(bodyTurn);
            var requestedGunTurn = _baseBotInternals.GetRequestedGunTurn(bodyTurn, gunTurn, _previousGunTurnMade);
            var requestedRadarTurn =
                _baseBotInternals.GetRequestedRadarTurn(bodyTurn, gunTurn, radarTurn, _previousRadarTurnMade);
            _previousGunTurnMade = _baseBotInternals.GunTurnMade;
            _previousRadarTurnMade = _baseBotInternals.RadarTurnMade;
            UpdateGunTurnRemaining(requestedGunTurn);
            UpdateRadarTurnRemaining(requestedRadarTurn);
            UpdateMovement();
        }
    }

    private void OnHitWall(HitWallEvent evt)
    {
        DistanceRemaining = 0;
    }

    private void OnHitBot(HitBotEvent evt)
    {
        if (evt.IsRammed)
            DistanceRemaining = 0;
    }

    private void OnDeath(DeathEvent evt)
    {
        _baseBotInternals.StopThread();
    }

    public void SetTurnRate(double turnRate)
    {
        _overrideTurnRate = false;
        _continuousTurnRate = turnRate;
        TurnRemaining = ToInfiniteValue(turnRate);
        _baseBotInternals.TurnRate = turnRate;
    }

    public void SetGunTurnRate(double gunTurnRate)
    {
        _overrideGunTurnRate = false;
        _continuousGunTurnRate = gunTurnRate;
        GunTurnRemaining = ToInfiniteValue(gunTurnRate);
        _baseBotInternals.GunTurnRate = gunTurnRate;
    }

    public void SetRadarTurnRate(double radarTurnRate)
    {
        _overrideRadarTurnRate = false;
        _continuousRadarTurnRate = radarTurnRate;
        RadarTurnRemaining = ToInfiniteValue(radarTurnRate);
        _baseBotInternals.RadarTurnRate = radarTurnRate;
    }

    private static double ToInfiniteValue(double turnRate)
    {
        return turnRate switch
        {
            > 0 => PositiveInfinity,
            < 0 => NegativeInfinity,
            _ => 0
        };
    }

    internal double DistanceRemaining { get; private set; }

    internal double TurnRemaining { get; private set; }

    internal double GunTurnRemaining { get; private set; }

    internal double RadarTurnRemaining { get; private set; }

    internal void SetTargetSpeed(double targetSpeed)
    {
        _overrideTargetSpeed = false;
        _continuousTargetSpeed = targetSpeed;
        DistanceRemaining = targetSpeed switch
        {
            NaN => throw new ArgumentException("'targetSpeed' cannot be NaN"),
            > 0 => PositiveInfinity,
            < 0 => NegativeInfinity,
            _ => 0
        };

        _baseBotInternals.TargetSpeed = targetSpeed;
    }

    internal void SetForward(double distance)
    {
        _overrideTargetSpeed = true;
        if (IsNaN(distance))
            throw new ArgumentException("'distance' cannot be NaN");
        GetAndSetNewTargetSpeed(distance);
        DistanceRemaining = distance;
    }

    internal void Forward(double distance)
    {
        if (_bot.IsStopped)
            _bot.Go(); // skip turn by doing nothing in the turn
        else
        {
            SetForward(distance);
            WaitFor(() => DistanceRemaining == 0 && _bot.Speed == 0);
        }
    }

    internal void SetTurnLeft(double degrees)
    {
        _overrideTurnRate = true;
        TurnRemaining = degrees;
        _baseBotInternals.TurnRate = degrees;
    }

    internal void TurnLeft(double degrees)
    {
        if (_bot.IsStopped)
            _bot.Go(); // skip turn by doing nothing in the turn
        else
        {
            SetTurnLeft(degrees);
            WaitFor(() => TurnRemaining == 0);
        }
    }

    internal void SetTurnGunLeft(double degrees)
    {
        _overrideGunTurnRate = true;
        GunTurnRemaining = degrees;
        _baseBotInternals.GunTurnRate = degrees;
    }

    internal void TurnGunLeft(double degrees)
    {
        if (_bot.IsStopped)
            _bot.Go(); // skip turn by doing nothing in the turn
        else
        {
            SetTurnGunLeft(degrees);
            WaitFor(() => GunTurnRemaining == 0);
        }
    }

    internal void SetTurnRadarLeft(double degrees)
    {
        _overrideRadarTurnRate = true;
        RadarTurnRemaining = degrees;
        _baseBotInternals.RadarTurnRate = degrees;
    }

    internal void TurnRadarLeft(double degrees)
    {
        if (_bot.IsStopped)
            _bot.Go(); // skip turn by doing nothing in the turn
        else
        {
            SetTurnRadarLeft(degrees);
            WaitFor(() => RadarTurnRemaining == 0);
        }
    }

    internal void Fire(double firepower)
    {
        _bot.SetFire(firepower);
        _bot.Go();
    }

    internal void Rescan()
    {
        _bot.SetRescan();
        _baseBotInternals.RunInterruptibleBy(typeof(ScannedBotEvent), _bot.Go);
    }

    internal delegate bool ConditionDelegate();

    internal void WaitFor(ConditionDelegate condition)
    {
        do
        {
            _bot.Go();
        } while (_baseBotInternals.IsRunning && HasTurn && !condition());
    }

    // Before a round's first turn, only a handler outside the queue can wait. That handler holds back the turn it would
    // wait for, so it must not.
    private bool HasTurn => _baseBotInternals.CurrentTickOrNull != null;

    internal void Stop(bool overwrite)
    {
        _baseBotInternals.SetStop(overwrite);
        _bot.Go();
    }

    internal void Resume()
    {
        _baseBotInternals.SetResume();
        _bot.Go();
    }

    public void OnStop()
    {
        _savedPreviousDirection = _previousDirection;
        _savedPreviousGunDirection = _previousGunDirection;
        _savedPreviousRadarDirection = _previousRadarDirection;
        _savedPreviousGunTurnMade = _previousGunTurnMade;
        _savedPreviousRadarTurnMade = _previousRadarTurnMade;

        _savedDistanceRemaining = DistanceRemaining;
        _savedTurnRemaining = TurnRemaining;
        _savedGunTurnRemaining = GunTurnRemaining;
        _savedRadarTurnRemaining = RadarTurnRemaining;
    }

    public void OnResume()
    {
        _previousDirection = _savedPreviousDirection;
        _previousGunDirection = _savedPreviousGunDirection;
        _previousRadarDirection = _savedPreviousRadarDirection;
        _previousGunTurnMade = _savedPreviousGunTurnMade;
        _previousRadarTurnMade = _savedPreviousRadarTurnMade;

        DistanceRemaining = _savedDistanceRemaining;
        TurnRemaining = _savedTurnRemaining;
        GunTurnRemaining = _savedGunTurnRemaining;
        RadarTurnRemaining = _savedRadarTurnRemaining;
    }

    private void UpdateTurnRemaining(double delta)
    {
        if (!_overrideTurnRate)
        {
            _baseBotInternals.TurnRate = _continuousTurnRate;
            return;
        }

        if (Math.Abs(TurnRemaining) <= Math.Abs(delta))
            TurnRemaining = 0;
        else
        {
            TurnRemaining -= delta;
            if (IsNearZero(TurnRemaining))
                TurnRemaining = 0;
        }

        _baseBotInternals.TurnRate = TurnRemaining;
    }

    private void UpdateGunTurnRemaining(double delta)
    {
        if (!_overrideGunTurnRate)
        {
            _baseBotInternals.GunTurnRate = _continuousGunTurnRate;
            return;
        }

        if (Math.Abs(GunTurnRemaining) <= Math.Abs(delta))
            GunTurnRemaining = 0;
        else
        {
            GunTurnRemaining -= delta;
            if (IsNearZero(GunTurnRemaining))
                GunTurnRemaining = 0;
        }

        _baseBotInternals.GunTurnRate = GunTurnRemaining;
    }

    private void UpdateRadarTurnRemaining(double delta)
    {
        if (!_overrideRadarTurnRate)
        {
            _baseBotInternals.RadarTurnRate = _continuousRadarTurnRate;
            return;
        }

        if (Math.Abs(RadarTurnRemaining) <= Math.Abs(delta))
            RadarTurnRemaining = 0;
        else
        {
            RadarTurnRemaining -= delta;
            if (IsNearZero(RadarTurnRemaining))
                RadarTurnRemaining = 0;
        }

        _baseBotInternals.RadarTurnRate = RadarTurnRemaining;
    }

    private void UpdateMovement()
    {
        if (!_overrideTargetSpeed)
        {
            _baseBotInternals.TargetSpeed = _continuousTargetSpeed;
            if (Math.Abs(DistanceRemaining) < Math.Abs(_bot.Speed))
            {
                DistanceRemaining = 0;
            }
            else
            {
                DistanceRemaining -= _bot.Speed;
            }
        }
        else if (IsInfinity(DistanceRemaining))
        {
            _baseBotInternals.TargetSpeed =
                IsPositiveInfinity(DistanceRemaining) ? Constants.MaxSpeed : -Constants.MaxSpeed;
        }
        else
        {
            var distance = DistanceRemaining;

            // This is Nat Pavasant's method described here:
            // https://robowiki.net/wiki/User:Positive/Optimal_Velocity#Nat.27s_updateMovement
            var newSpeed = GetAndSetNewTargetSpeed(distance);

            // If we are over-driving our distance and we are now at velocity=0 then we stopped
            if (IsNearZero(newSpeed) && _isOverDriving)
            {
                DistanceRemaining = 0;
                distance = 0;
                _isOverDriving = false;
            }

            // the overdrive flag
            if (Math.Sign(distance * newSpeed) != -1)
                _isOverDriving = _baseBotInternals.GetDistanceTraveledUntilStop(newSpeed) > Math.Abs(distance);

            DistanceRemaining = distance - newSpeed;
        }
    }

    private double GetAndSetNewTargetSpeed(double distance)
    {
        var speed = _baseBotInternals.GetNewTargetSpeed(_bot.Speed, distance);
        _baseBotInternals.TargetSpeed = speed;
        return speed;
    }

    private static bool IsNearZero(double value) => Math.Abs(value) < .00001;
}

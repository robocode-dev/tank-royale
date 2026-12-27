using System;
using Robocode.TankRoyale.BotApi.Events;
using static System.Double;

namespace Robocode.TankRoyale.BotApi.Internal;

sealed class BotInternals : IStopResumeListener
{
    private readonly IBot _bot;
    private readonly BaseBotInternals _baseBotInternals;

    private double _previousDirection;
    private double _previousGunDirection;
    private double _previousRadarDirection;
    private double _previousGunTurnMade;
    private double _previousRadarTurnMade;

    private volatile Orders _orders = new();
    private volatile Orders _sentOrders = new(); // the server made the turn in the next tick with these
    private volatile Orders _savedOrders; // what a stopped bot resumes with

    public BotInternals(IBot bot, BaseBotInternals baseBotInternals)
    {
        _bot = bot;
        _baseBotInternals = baseBotInternals;
        _savedOrders = _orders;

        baseBotInternals.SetStopResumeHandler(this);
        baseBotInternals.SetSendIntentHandler(() => _sentOrders = _orders.Copy());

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
        _orders = new Orders();
        _sentOrders = new Orders(); // the bot has not sent any yet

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
            CountTurn();
            ApplyOrders();
        }
    }

    /// <summary>
    /// Counts what the server made in the turn that has ended. It made the orders in the last intent it got.
    /// </summary>
    private void CountTurn()
    {
        var bodyTurn = _bot.CalcDeltaAngle(_bot.Direction, _previousDirection);
        var gunTurn = _bot.CalcDeltaAngle(_bot.GunDirection, _previousGunDirection);
        var radarTurn = _bot.CalcDeltaAngle(_bot.RadarDirection, _previousRadarDirection);
        _previousDirection = _bot.Direction;
        _previousGunDirection = _bot.GunDirection;
        _previousRadarDirection = _bot.RadarDirection;

        // What the body and gun carry the parts above them is not a part of the turn that the bot has asked for
        var requestedGunTurn = _baseBotInternals.GetRequestedGunTurn(bodyTurn, gunTurn, _previousGunTurnMade);
        var requestedRadarTurn =
            _baseBotInternals.GetRequestedRadarTurn(bodyTurn, gunTurn, radarTurn, _previousRadarTurnMade);
        _previousGunTurnMade = _baseBotInternals.GunTurnMade;
        _previousRadarTurnMade = _baseBotInternals.RadarTurnMade;

        var made = _sentOrders;
        made.Turn.CountTurn(bodyTurn);
        made.GunTurn.CountTurn(requestedGunTurn);
        made.RadarTurn.CountTurn(requestedRadarTurn);
        CountMove(made.Move);
    }

    /// <summary>Sets what the next intent asks for from what is left of the orders.</summary>
    private void ApplyOrders()
    {
        Orders orders;
        do
        {
            orders = _orders;
            Apply(orders);
        } while (orders != _orders); // the bot stopped or resumed in the meantime
    }

    private void Apply(Orders orders)
    {
        _baseBotInternals.TurnRate = orders.Turn.Rate;
        _baseBotInternals.GunTurnRate = orders.GunTurn.Rate;
        _baseBotInternals.RadarTurnRate = orders.RadarTurn.Rate;
        ApplyMove(orders.Move);
    }

    private void ApplyMove(Order move)
    {
        if (move.IsContinuous)
            _baseBotInternals.TargetSpeed = move.Rate;
        else if (IsInfinity(move.Remaining))
            _baseBotInternals.TargetSpeed = move.Remaining > 0 ? Constants.MaxSpeed : -Constants.MaxSpeed;
        else
            SetNewTargetSpeed(move.Remaining);
    }

    private void OnHitWall(HitWallEvent evt)
    {
        EndMove();
    }

    private void OnHitBot(HitBotEvent evt)
    {
        if (evt.IsRammed)
            EndMove();
    }

    /// <summary>
    /// A bot that is late may already have a new order. The collision did not come from that one, so it goes on.
    /// </summary>
    private void EndMove() => _sentOrders.Move.Remaining = 0;

    private void OnDeath(DeathEvent evt)
    {
        _baseBotInternals.StopThread();
    }

    public void SetTurnRate(double turnRate)
    {
        _orders.Turn = Order.Continuous(turnRate);
        _baseBotInternals.TurnRate = turnRate;
    }

    public void SetGunTurnRate(double gunTurnRate)
    {
        _orders.GunTurn = Order.Continuous(gunTurnRate);
        _baseBotInternals.GunTurnRate = gunTurnRate;
    }

    public void SetRadarTurnRate(double radarTurnRate)
    {
        _orders.RadarTurn = Order.Continuous(radarTurnRate);
        _baseBotInternals.RadarTurnRate = radarTurnRate;
    }

    internal double DistanceRemaining => _orders.Move.Remaining;

    internal double TurnRemaining => _orders.Turn.Remaining;

    internal double GunTurnRemaining => _orders.GunTurn.Remaining;

    internal double RadarTurnRemaining => _orders.RadarTurn.Remaining;

    internal void SetTargetSpeed(double targetSpeed)
    {
        if (IsNaN(targetSpeed))
            throw new ArgumentException("'targetSpeed' cannot be NaN");
        _orders.Move = Order.Continuous(targetSpeed);
        _baseBotInternals.TargetSpeed = targetSpeed;
    }

    internal void SetForward(double distance)
    {
        if (IsNaN(distance))
            throw new ArgumentException("'distance' cannot be NaN");
        SetNewTargetSpeed(distance);
        _orders.Move = Order.Of(distance);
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
        _orders.Turn = Order.Of(degrees);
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
        _orders.GunTurn = Order.Of(degrees);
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
        _orders.RadarTurn = Order.Of(degrees);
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
        _savedOrders = _orders;
        _orders = new Orders();
    }

    public void OnResume()
    {
        _orders = _savedOrders;
        ApplyOrders();
    }

    /// <summary>The speed for a move over a distance depends on the maximum speed.</summary>
    public void OnMaxSpeedChanged() => ApplyMove(_orders.Move);

    private void CountMove(Order move)
    {
        if (move.IsContinuous || IsInfinity(move.Remaining))
            return;

        var distance = move.Remaining;
        var speed = _bot.Speed;

        // This is Nat Pavasant's method described here:
        // https://robowiki.net/wiki/User:Positive/Optimal_Velocity#Nat.27s_updateMovement

        // If we are over-driving our distance, and we are now at speed=0, then we stopped
        if (Order.IsNearZero(speed) && move.IsOverDriving)
        {
            distance = 0;
            move.IsOverDriving = false;
        }

        // the overdrive flag
        if (Math.Sign(distance * speed) != -1)
            move.IsOverDriving = _baseBotInternals.GetDistanceTraveledUntilStop(speed) > Math.Abs(distance);

        move.Remaining = distance - speed;
    }

    private void SetNewTargetSpeed(double distance) =>
        _baseBotInternals.TargetSpeed = _baseBotInternals.GetNewTargetSpeed(_bot.Speed, distance);

    /// <summary>
    /// What the bot has asked its body, gun and radar to do. It stands still until it asks for something.
    /// </summary>
    private sealed class Orders
    {
        internal volatile Order Move = Order.Continuous(0);
        internal volatile Order Turn = Order.Of(0);
        internal volatile Order GunTurn = Order.Of(0);
        internal volatile Order RadarTurn = Order.Of(0);

        /// <summary>Holds the same orders, so what is counted in the copy is counted here as well.</summary>
        internal Orders Copy() => new() { Move = Move, Turn = Turn, GunTurn = GunTurn, RadarTurn = RadarTurn };
    }

    /// <summary>
    /// A move or turn that the bot has asked for, either until an amount is made or at a rate until it asks for another.
    /// </summary>
    private sealed class Order
    {
        private readonly double? _continuousRate;

        private Order(double? continuousRate, double remaining)
        {
            _continuousRate = continuousRate;
            Remaining = remaining;
        }

        internal static Order Of(double amount) => new(null, amount);

        internal static Order Continuous(double rate) =>
            new(rate, rate > 0 ? PositiveInfinity : rate < 0 ? NegativeInfinity : 0);

        internal double Remaining { get; set; }

        /// <summary>Only used for a move.</summary>
        internal bool IsOverDriving { get; set; }

        internal bool IsContinuous => _continuousRate != null;

        /// <summary>The rate to ask for. The base internals limit it.</summary>
        internal double Rate => _continuousRate ?? Remaining;

        internal void CountTurn(double made)
        {
            if (Math.Abs(Remaining) <= Math.Abs(made))
                Remaining = 0;
            else
            {
                Remaining -= made;
                if (IsNearZero(Remaining))
                    Remaining = 0;
            }
        }

        internal static bool IsNearZero(double value) => Math.Abs(value) < .00001;
    }
}

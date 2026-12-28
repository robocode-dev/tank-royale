using System;
using System.Collections.Generic;
using System.Collections.Immutable;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading;
using S = Robocode.TankRoyale.Schema;
using E = Robocode.TankRoyale.BotApi.Events;
using Robocode.TankRoyale.BotApi.Mapper;
using Robocode.TankRoyale.BotApi.Util;
using Robocode.TankRoyale.BotApi.Graphics;
using Robocode.TankRoyale.BotApi.Internal.Json;
using static System.Double;

namespace Robocode.TankRoyale.BotApi.Internal;

sealed class BaseBotInternals
{
    [DllImport("winmm.dll", EntryPoint = "timeBeginPeriod")]
    private static extern uint TimeBeginPeriod(uint uPeriod);

    private const string DefaultServerUrl = "ws://localhost:7654";

    private const string NotConnectedToServerMsg =
        "Not connected to a game server. Make sure OnConnected() event handler has been called first";

    private const string GameNotRunningMsg =
        "Game is not running. Make sure OnGameStarted() event handler has been called first";

    internal const string TickNotAvailableMsg =
        "Game is not running or tick has not occurred yet. Make sure OnTick() event handler has been called first";

    private readonly string _serverSecret;
    private WebSocketClient _socket;
    private S.ServerHandshake _serverHandshake;
    private readonly EventWaitHandle _closedEvent = new ManualResetEvent(false);

    private readonly IBaseBot _baseBot;
    private readonly BotInfo _botInfo;

    private GameSetup _gameSetup;

    private InitialPosition _initialPosition;

    private E.TickEvent _tickEvent;
    private long? _ticksStart;

    private readonly EventQueue _eventQueue;

    private const int ThreadJoinTimeoutMillis = 1000;

    private readonly object _nextTurnMonitor = new();
    private volatile int _countedTurnNumber = -1; // the last turn in the round that the bot may go on with
    private readonly object _threadControlMonitor = new();

    private volatile Thread _thread;
    private long _nextThreadGeneration;
    private long _ownerGeneration;
    private volatile bool _rejectStaleDispatch;
    private readonly ThreadLocal<long?> _botThreadGeneration = new();

    private bool _isRunning;
    private bool _dispatchingFinalTurnEvents;
    private readonly object _isRunningLock = new();

    private IStopResumeListener _stopResumeListener;
    private Action _sendIntentHandler = () => { };

    private double _maxSpeed;
    private double _maxTurnRate;
    private double _maxGunTurnRate;
    private double _maxRadarTurnRate;

    private Rates _requested = new();
    private Rates _saved = new();

    // The settings in the last intent sent before the tick arrives, which the turn in that tick was made with
    private volatile bool _sentAdjustGunForBodyTurn;
    private volatile bool _sentAdjustRadarForBodyTurn;
    private volatile bool _sentAdjustRadarForGunTurn;

    // A server up to 1.7.0 does not tell how much of the turns asked of the gun and radar was made.
    private bool _isTurnMadeTold;

    private readonly HashSet<Events.Condition> _conditions = new();

    private int _eventHandlingDisabledTurn;

    private TextWriter _originalStdOut;
    private TextWriter _originalStdErr;
    private RecordingTextWriter _recordingStdOut;
    private RecordingTextWriter _recordingStdErr;

    private ICollection<int> _teammateIds;
    private IDictionary<int, string> _botNames;

    private int _lastExecuteTurnNumber;

    private readonly GraphicsState _graphicsState = new();

    internal BaseBotInternals(IBaseBot baseBot, BotInfo botInfo, Uri serverUrl, string serverSecret)
    {
        if (RuntimeInformation.IsOSPlatform(OSPlatform.Windows))
            TimeBeginPeriod(1); // Set 1 ms timer resolution — matches JVM and CPython behaviour on Windows

        _baseBot = baseBot;

        if (botInfo == null)
        {
            // use environment variables for configuration
            botInfo = EnvVars.GetBotInfo();
        }

        _botInfo = botInfo;

        BotEventHandlers = new BotEventHandlers(baseBot);
        InternalEventHandlers = new InternalEventHandlers();
        _eventQueue = new EventQueue(this, BotEventHandlers);

        _maxSpeed = Constants.MaxSpeed;
        _maxTurnRate = Constants.MaxTurnRate;
        _maxGunTurnRate = Constants.MaxGunTurnRate;
        _maxRadarTurnRate = Constants.MaxRadarTurnRate;

        _serverSecret = serverSecret ?? ServerSecretFromSetting;

        Init(serverUrl ?? ServerUrlFromSetting);
    }

    private void Init(Uri serverUrl)
    {
        RedirectStdOutAndStdErr();
        InitializeWebSocketClient(serverUrl);
        SubscribeToEvents();
    }

    private void RedirectStdOutAndStdErr()
    {
        _originalStdOut = Console.Out;
        _originalStdErr = Console.Error;
        _recordingStdOut = new RecordingTextWriter(_originalStdOut);
        _recordingStdErr = new RecordingTextWriter(_originalStdErr);

        Console.SetOut(_recordingStdOut);
        Console.SetError(_recordingStdErr);
    }

    private void RestoreStdOutAndStdErr()
    {
        if (_originalStdOut != null) Console.SetOut(_originalStdOut);
        if (_originalStdErr != null) Console.SetError(_originalStdErr);
    }

    private void InitializeWebSocketClient(Uri serverUrl)
    {
        _socket = new WebSocketClient(serverUrl);
        _socket.OnConnected += HandleConnected;
        _socket.OnDisconnected += HandleDisconnected;
        _socket.OnError += HandleConnectionError;
        _socket.OnTextMessage += HandleTextMessage;
    }

    private void SubscribeToEvents()
    {
        InternalEventHandlers.OnRoundStarted.Subscribe(OnRoundStarted, 100);
        InternalEventHandlers.OnNextTurn.Subscribe(OnNextTurn, 100);
        InternalEventHandlers.OnBulletFired.Subscribe(OnBulletFired, 100);
    }

    public bool IsRunning
    {
        get
        {
            lock (_isRunningLock)
            {
                return _isRunning;
            }
        }
        private set
        {
            lock (_isRunningLock)
            {
                _isRunning = value;
            }
        }
    }

    internal void StartThread(IBot bot)
    {
        EnableEventHandling(true); // reset on WebSocket thread — before new bot thread starts
        Thread newThread;
        lock (_threadControlMonitor)
        {
            var generation = ++_nextThreadGeneration;
            newThread = new Thread(() => CreateRunnable(bot, generation));
            _thread = newThread;
            _ownerGeneration = generation;
            _rejectStaleDispatch = false;
        }
        newThread.Start();
    }

    private void CreateRunnable(IBot bot, long generation)
    {
        _botThreadGeneration.Value = generation;
        var botThread = Thread.CurrentThread;
        lock (_threadControlMonitor)
        {
            if (botThread != _thread)
                return;
            IsRunning = true;
        }
        try
        {
            // Block until the first tick has arrived and its turn is counted so Run() can safely access bot state
            // (e.g. RadarDirection). By the time PulseAll() fires we are guaranteed
            // that BotInternals.OnFirstTurn() (priority 110) has already called
            // ClearRemaining(), capturing the initial directions from the tick state.
            WaitUntilFirstTickArrived();
            if (botThread != _thread)
                return;
            bot.Run();
        }
        catch (ThreadInterruptedException)
        {
        }
        catch (Exception e)
        {
            // Report unexpected errors from Run(), but stay silent once this thread has been
            // superseded - the failure is then just fallout from losing the round.
            if (botThread == _thread)
                Console.Error.WriteLine(e);
        }

        if (botThread != _thread)
            return;

        DispatchFinalTurnEvents();

        // Skip every turn after the run method has exited
        while (IsRunning && botThread == _thread)
        {
            try
            {
                bot.Go();
            }
            catch (ThreadInterruptedException)
            {
                break;
            }
        }

        if (botThread == _thread)
            DispatchFinalTurnEvents();
    }

    private void DispatchFinalTurnEvents()
    {
        if (Thread.CurrentThread != _thread)
            return;

        FlushFinalTurnEvents();
    }

    /// <summary>
    /// Drains any events still queued for the current tick. Called after StopThread() has stopped
    /// the bot loop, so the WebSocket thread can drain events that would otherwise be lost on
    /// game-ended, game-aborted and disconnected.
    /// </summary>
    internal void FlushFinalTurnEvents()
    {
        var tick = CurrentTickOrNull;
        if (tick == null)
            return;

        _dispatchingFinalTurnEvents = true;
        try
        {
            _eventQueue.RunOutsideHandler(() => DispatchEvents(tick.TurnNumber));
        }
        finally
        {
            _dispatchingFinalTurnEvents = false;
        }
    }

    internal void AddEventsFromTick(E.TickEvent tickEvent) => _eventQueue.AddEventsFromTick(tickEvent);

    internal void AddEvent(E.BotEvent botEvent) => _eventQueue.AddEvent(botEvent);

    internal void StopThread()
    {
        Thread oldThread;
        lock (_threadControlMonitor)
        {
            if (!IsRunning && _thread == null)
                return;

            oldThread = _thread;
            _thread = null; // invalidate ownership before waking the old thread
            _ownerGeneration = 0;
            IsRunning = false;
        }

        EnableEventHandling(false); // disable on WebSocket thread — prevents new ticks from queuing after bot stops

        oldThread?.Interrupt();

        lock (_nextTurnMonitor)
        {
            Monitor.PulseAll(_nextTurnMonitor);
        }

        if (oldThread != null && oldThread != Thread.CurrentThread)
        {
            // Best-effort cleanup only. Ownership was invalidated above, so correctness does
            // not depend on this bounded wait and an infinite legacy loop cannot block a round.
            oldThread.Join(ThreadJoinTimeoutMillis);
        }
    }

    /// <summary>Rejects stale bot dispatch while the next round clears its tick state.</summary>
    internal void InvalidateThreadOwnership()
    {
        _rejectStaleDispatch = true;
    }


    public void EnableEventHandling(bool enable)
    {
        if (enable)
        {
            _eventHandlingDisabledTurn = 0;
        }
        else
        {
            var tick = CurrentTickOrNull;
            _eventHandlingDisabledTurn = tick?.TurnNumber ?? 0;
        }
    }

    private bool IsEventHandlingDisabled()
    {
        // Important! Allow an additional turn so events like RoundStarted can be handled
        return _eventHandlingDisabledTurn != 0 && _eventHandlingDisabledTurn < (CurrentTickOrThrow.TurnNumber - 1);
    }

    public void SetStopResumeHandler(IStopResumeListener listener) => _stopResumeListener = listener;

    /// <summary>Sets what to do each time an intent is about to be sent.</summary>
    internal void SetSendIntentHandler(Action handler) => _sendIntentHandler = handler;

    private static S.BotIntent NewBotIntent() => new()
    {
        Type = EnumUtil.GetEnumMemberAttrValue(S.MessageType.BotIntent), // must be set
        TeamMessages = new List<S.TeamMessage>() // initialize list
    };

    private void ResetMovement()
    {
        // The server goes on with the rates it got, so what the bot asked for is still what a new maximum limits
        BotIntent.TurnRate = null;
        BotIntent.GunTurnRate = null;
        BotIntent.RadarTurnRate = null;
        BotIntent.TargetSpeed = null;
        BotIntent.Firepower = null;
    }

    internal BotEventHandlers BotEventHandlers { get; }

    internal InternalEventHandlers InternalEventHandlers { get; }

    internal IList<E.BotEvent> Events => _eventQueue.Events(CurrentTickOrThrow.TurnNumber);

    internal void ClearEvents() => _eventQueue.ClearEvents();

    internal void SetInterruptible(bool interruptible) => _eventQueue.SetCurrentEventInterruptible(interruptible);

    internal void RunInterruptibleBy(Type eventType, Action action) => _eventQueue.RunInterruptibleBy(eventType, action);

    private bool _movementResetPending = true; // until the first intent of a round is sent

    private void OnRoundStarted(E.RoundStartedEvent e)
    {
        _tickEvent = null;
        _countedTurnNumber = -1;
        _eventQueue.Clear();
        IsStopped = false;
        DropFormerOrders();
        _eventHandlingDisabledTurn = 0;
        _lastExecuteTurnNumber = -1;
    }

    /// <summary>Drops what the bot asked for in the round before, but not what it asked for since then, before its first turn.</summary>
    private void DropFormerOrders()
    {
        if (_movementResetPending) return;
        _requested = new Rates();
        ResetMovement();
        _movementResetPending = true;
    }

    private void OnNextTurn(E.TickEvent e)
    {
        lock (_nextTurnMonitor)
        {
            // Unblock methods waiting for the next turn. BotInternals has counted the turn, as it has a higher priority.
            _countedTurnNumber = e.TurnNumber;
            Monitor.PulseAll(_nextTurnMonitor);
        }
    }

    private void OnBulletFired(E.BulletFiredEvent e) =>
        BotIntent.Firepower = 0; // Reset firepower so the bot stops firing continuously

    internal void Start()
    {
        Connect();
        try
        {
            _closedEvent.WaitOne();
        }
        catch (ThreadInterruptedException)
        {
        }
    }

    private void Connect()
    {
        var serverUri = _socket.ServerUri;
        SanitizeUrl(serverUri);
        try
        {
            _socket.Connect();
        }
        catch (Exception e)
        {
            throw new BotException(
                $"Could not connect to web socket for URL: {serverUri} ({e.GetBaseException().Message})", e);
        }
    }

    private static void SanitizeUrl(Uri uri)
    {
        var scheme = uri.Scheme;
        if (!new List<string> { "ws", "wss" }.Any(s => s.Contains(scheme)))
        {
            throw new BotException($"Wrong scheme used with server URL: {uri}");
        }
    }

    /// <param name="capturedTurnNumber">
    /// The turn number captured by Go() at the time events were dispatched, or -1 if no tick was available.
    /// </param>
    internal void Execute(int capturedTurnNumber)
    {
        // If no tick has been received yet, send current intent once so the server can proceed.
        if (capturedTurnNumber < 0)
        {
            SendIntent();
            return;
        }

        if (capturedTurnNumber != _lastExecuteTurnNumber)
        {
            _lastExecuteTurnNumber = capturedTurnNumber;
            SendIntent();

            if (_movementResetPending)
            {
                ResetMovement();
                _movementResetPending = false;
            }
        }

        WaitForNextTurn(capturedTurnNumber);

        // Dispatch events for the new turn *after* waiting, so that Run() always reads state
        // that matches the events that just fired — matching Classic Robocode semantics.
        var newTick = CurrentTickOrNull;
        if (newTick != null)
        {
            DispatchEvents(newTick.TurnNumber);
        }
    }

    /// <summary>How much of the turns asked of the gun the server tells was made, in all turns so far.</summary>
    internal double GunTurnMade { get; private set; }

    /// <summary>How much of the turns asked of the radar the server tells was made, in all turns so far.</summary>
    internal double RadarTurnMade { get; private set; }

    /// <summary>Adds what the server tells was made in a turn. Both are null if it does not tell.</summary>
    private void AddTurnMade(double? gunTurnMade, double? radarTurnMade)
    {
        _isTurnMadeTold = gunTurnMade != null && radarTurnMade != null;
        if (!_isTurnMadeTold) return;
        GunTurnMade += gunTurnMade!.Value;
        RadarTurnMade += radarTurnMade!.Value;
    }

    /// <summary>
    /// How much of the turn asked of the gun was made since <see cref="GunTurnMade"/> had the given value. Worked out from
    /// how far the parts turned if the server does not tell.
    /// </summary>
    internal double GetRequestedGunTurn(double bodyTurn, double gunTurn, double previousGunTurnMade) =>
        _isTurnMadeTold ? GunTurnMade - previousGunTurnMade : IntentValidator.GetRequestedGunTurn(bodyTurn, gunTurn, _sentAdjustGunForBodyTurn);

    /// <summary>
    /// How much of the turn asked of the radar was made since <see cref="RadarTurnMade"/> had the given value. Worked out
    /// from how far the parts turned if the server does not tell.
    /// </summary>
    internal double GetRequestedRadarTurn(double bodyTurn, double gunTurn, double radarTurn, double previousRadarTurnMade) =>
        _isTurnMadeTold ? RadarTurnMade - previousRadarTurnMade : IntentValidator.GetRequestedRadarTurn(bodyTurn, gunTurn, radarTurn,
            _sentAdjustGunForBodyTurn, _sentAdjustRadarForBodyTurn, _sentAdjustRadarForGunTurn);

    private void SendIntent()
    {
        lock (_threadControlMonitor)
        {
            RenderGraphicsToBotIntent();
            TransferStdOutToBotIntent();
            _sendIntentHandler();
            _sentAdjustGunForBodyTurn = BotIntent.AdjustGunForBodyTurn == true;
            _sentAdjustRadarForBodyTurn = BotIntent.AdjustRadarForBodyTurn == true;
            _sentAdjustRadarForGunTurn = BotIntent.AdjustRadarForGunTurn == true;
            _socket.SendTextMessage(JsonConverter.ToJson(BotIntent));
            // Clear rescan after serialization — consumed by this intent
            if (BotIntent.Rescan == true)
                BotIntent.Rescan = false;
            BotIntent.TeamMessages.Clear();
        }
    }

    internal void TransferStdOutToBotIntent()
    {
        if (_recordingStdOut != null)
        {
            var output = _recordingStdOut.ReadNext();
            BotIntent.StdOut = output.Length > 0 ? output : null;
        }

        if (_recordingStdErr != null)
        {
            var error = _recordingStdErr.ReadNext();
            BotIntent.StdErr = error.Length > 0 ? error : null;
        }
    }

    private void RenderGraphicsToBotIntent()
    {
        var currentTick = CurrentTickOrNull;
        if (currentTick != null && currentTick.BotState.IsDebuggingEnabled)
        {
            BotIntent.DebugGraphics = _graphicsState.GetSvgOutput();
        }
        else
        {
            BotIntent.DebugGraphics = null; // clear stale SVG so it is not re-sent when debugging is off
        }
        _graphicsState.Clear();
    }

    private void WaitForNextTurn(int turnNumber)
    {
        // Most bot methods will call waitForNextTurn(), and hence this is a central place to stop a rogue thread that
        // cannot be killed any other way.
        StopRogueThread();

        lock (_nextTurnMonitor)
        {
            while (
                IsRunning &&
                _countedTurnNumber <= turnNumber && // a new tick is there before its turn is counted
                Thread.CurrentThread == _thread
            )
            {
                Monitor.Wait(_nextTurnMonitor);
            }
        }
    }

    private void StopRogueThread()
    {
        if (Thread.CurrentThread != _thread)
        {
            throw new ThreadInterruptedException();
        }
    }

    // Blocks the pre-warmed bot thread until the first tick of the round has arrived and its turn is counted.
    // The thread is started at round-started (before any tick), so it must wait here
    // before Run() can safely read bot state (radar direction, etc.) and give orders, which are cleared at the first tick.
    // PulseAll() is called by OnNextTurn() (priority 100) after BotInternals.OnFirstTurn()
    // (priority 110) has already captured the initial directions via ClearRemaining().
    private void WaitUntilFirstTickArrived()
    {
        lock (_nextTurnMonitor)
        {
            while (IsRunning && Thread.CurrentThread == _thread && _countedTurnNumber < 0)
            {
                Monitor.Wait(_nextTurnMonitor);
            }
        }
        // NOTE: Do NOT dispatch events here. Events are dispatched in Go() → DispatchEvents()
        // which is called from the first blocking bot method (Forward, TurnLeft, etc.) in Run().
        // Pre-dispatching causes event handlers that call Go() to send intents before Run() has
        // set up state (colors, movement), and corrupts _lastExecuteTurnNumber for turn 1.
    }

    internal void DispatchEvents(int turnNumber)
    {
        var callerGeneration = _botThreadGeneration.Value;
        if ((callerGeneration.HasValue &&
             ((_rejectStaleDispatch && _ownerGeneration == 0)
              || (_ownerGeneration != 0 && callerGeneration.Value != _ownerGeneration)))
            || (IsRunning && _thread != null && Thread.CurrentThread != _thread))
            throw new ThreadInterruptedException();

        try
        {
            var evaluateCustomEvents = !_dispatchingFinalTurnEvents
                && (!callerGeneration.HasValue || IsRunning);
            _eventQueue.DispatchEvents(turnNumber, evaluateCustomEvents);
        }
        catch (Exception e) when (e is not ThreadInterruptedException) // an interruption must end the waiting handler
        {
            Console.Error.WriteLine(e);
        }
    }

    internal string Variant => ServerHandshake.Variant;

    internal string Version => ServerHandshake.Version;

    private int _myId;
    internal int MyId
    {
        get
        {
            if (_myId == 0)
            {
                throw new BotException(GameNotRunningMsg);
            }
            return _myId;
        }
        private set => _myId = value;
    }

    internal GameSetup GameSetup => _gameSetup ?? throw new BotException(GameNotRunningMsg);

    internal S.BotIntent BotIntent { get; } = NewBotIntent();

    internal E.TickEvent CurrentTickOrThrow => _tickEvent ?? throw new BotException(TickNotAvailableMsg);

    internal E.TickEvent CurrentTickOrNull => _tickEvent;

    internal InitialPosition InitialPosition => _initialPosition;

    internal int TimeLeft
    {
        get
        {
            if (_tickEvent == null)
                return GameSetup.TurnTimeout;

            var elapsedMicros = (Stopwatch.GetTimestamp() - _ticksStart.Value) * 1_000_000L / Stopwatch.Frequency;
            return TimeLeftMicros(_gameSetup, _tickEvent.TurnNumber, elapsedMicros);
        }
    }

    /// <summary>
    /// The time left of a turn: turn 1 of a round has the first-turn timeout and every later turn the turn timeout.
    /// </summary>
    internal static int TimeLeftMicros(GameSetup gameSetup, int turnNumber, long elapsedMicros)
    {
        var timeout = turnNumber == 1 ? gameSetup.FirstTurnTimeout : gameSetup.TurnTimeout;
        return (int)Math.Max(0, timeout - elapsedMicros);
    }

    internal bool SetFire(double firepower)
    {
        firepower = IntentValidator.ValidateFirepower(firepower);

        if (_baseBot.Energy < firepower || CurrentTickOrThrow.BotState.GunHeat > 0)
            return false; // cannot fire yet
        BotIntent.Firepower = firepower;
        return firepower > 0; // 0 replaces an earlier firepower, but asks for no shot
    }

    internal double GunHeat => _tickEvent == null ? 0 : _tickEvent.BotState.GunHeat;

    internal double Speed => _tickEvent == null ? 0 : _tickEvent.BotState.Speed;

    internal double TurnRate
    {
        get
        {
            // if the turn rate was modified during the turn
            if (BotIntent.TurnRate != null)
            {
                return (double)BotIntent.TurnRate;
            }

            return _tickEvent == null ? 0 : _tickEvent.BotState.TurnRate;
        }
        set
        {
            BotIntent.TurnRate = IntentValidator.ValidateTurnRate(value, _maxTurnRate);
            _requested.TurnRate = value;
        }
    }

    internal double GunTurnRate
    {
        get
        {
            // if the turn rate was modified during the turn
            if (BotIntent.GunTurnRate != null)
            {
                return Math.Clamp((double)BotIntent.GunTurnRate, -Constants.MaxGunTurnRate, Constants.MaxGunTurnRate);
            }

            return _tickEvent == null ? 0 : _tickEvent.BotState.GunTurnRate;
        }
        set
        {
            BotIntent.GunTurnRate = IntentValidator.ValidateGunTurnRate(value, _maxGunTurnRate);
            _requested.GunTurnRate = value;
        }
    }

    internal double RadarTurnRate
    {
        get
        {
            // if the turn rate was modified during the turn
            if (BotIntent.RadarTurnRate != null)
            {
                return Math.Clamp((double)BotIntent.RadarTurnRate, -Constants.MaxRadarTurnRate, Constants.MaxRadarTurnRate);
            }

            return _tickEvent == null ? 0 : _tickEvent.BotState.RadarTurnRate;
        }
        set
        {
            BotIntent.RadarTurnRate = IntentValidator.ValidateRadarTurnRate(value, _maxRadarTurnRate);
            _requested.RadarTurnRate = value;
        }
    }

    internal double TargetSpeed
    {
        get => BotIntent.TargetSpeed ?? 0d;
        set
        {
            BotIntent.TargetSpeed = IntentValidator.ValidateTargetSpeed(value, _maxSpeed);
            _requested.TargetSpeed = value;
        }
    }

    /// <summary>Sets the intent to what the bot has asked for within the maximums it has now.</summary>
    private void ApplyRequested()
    {
        var rates = _requested;
        BotIntent.TargetSpeed = rates.TargetSpeed is { } targetSpeed
            ? IntentValidator.ValidateTargetSpeed(targetSpeed, _maxSpeed) : null;
        BotIntent.TurnRate = rates.TurnRate is { } turnRate
            ? IntentValidator.ValidateTurnRate(turnRate, _maxTurnRate) : null;
        BotIntent.GunTurnRate = rates.GunTurnRate is { } gunTurnRate
            ? IntentValidator.ValidateGunTurnRate(gunTurnRate, _maxGunTurnRate) : null;
        BotIntent.RadarTurnRate = rates.RadarTurnRate is { } radarTurnRate
            ? IntentValidator.ValidateRadarTurnRate(radarTurnRate, _maxRadarTurnRate) : null;
    }

    internal double MaxTurnRate
    {
        get => _maxTurnRate;
        set
        {
            _maxTurnRate = IntentValidator.ValidateMaxTurnRate(value);
            if (_requested.TurnRate is { } requested)
                TurnRate = requested;
        }
    }

    internal double MaxGunTurnRate
    {
        get => _maxGunTurnRate;
        set
        {
            _maxGunTurnRate = IntentValidator.ValidateMaxGunTurnRate(value);
            if (_requested.GunTurnRate is { } requested)
                GunTurnRate = requested;
        }
    }

    internal double MaxRadarTurnRate
    {
        get => _maxRadarTurnRate;
        set
        {
            _maxRadarTurnRate = IntentValidator.ValidateMaxRadarTurnRate(value);
            if (_requested.RadarTurnRate is { } requested)
                RadarTurnRate = requested;
        }
    }

    internal double MaxSpeed
    {
        get => _maxSpeed;
        set
        {
            _maxSpeed = IntentValidator.ValidateMaxSpeed(value);
            if (_requested.TargetSpeed is { } requested)
                TargetSpeed = requested;
            _stopResumeListener?.OnMaxSpeedChanged();
        }
    }

    internal double GetNewTargetSpeed(double speed, double distance)
    {
        return IntentValidator.GetNewTargetSpeed(speed, distance, _maxSpeed);
    }

    internal double GetDistanceTraveledUntilStop(double speed)
    {
        return IntentValidator.GetDistanceTraveledUntilStop(speed, _maxSpeed);
    }

    internal void ClearConditions()
    {
        lock (_conditions)
        {
            _conditions.Clear();
        }
    }

    internal bool AddCondition(Events.Condition condition)
    {
        lock (_conditions)
        {
            return _conditions.Add(condition);
        }
    }

    internal bool RemoveCondition(Events.Condition condition)
    {
        return _conditions.Remove(condition);
    }

    internal ImmutableHashSet<Events.Condition> Conditions => _conditions.ToImmutableHashSet();

    internal void SetStop(bool overwrite)
    {
        if (!IsStopped || overwrite)
        {
            IsStopped = true;

            _saved = _requested;

            // First, so that a tick that arrives in the meantime ends with the new orders
            _stopResumeListener?.OnStop();

            _requested = new Rates { TargetSpeed = 0, TurnRate = 0, GunTurnRate = 0, RadarTurnRate = 0 };
            ApplyRequested();
        }
    }

    internal void SetResume()
    {
        if (IsStopped)
        {
            _requested = _saved;
            ApplyRequested();

            _stopResumeListener?.OnResume();
            IsStopped = false; // must be last step
        }
    }

    internal bool IsStopped { get; private set; }

    internal ICollection<int> TeammateIds => _teammateIds ?? throw new BotException(GameNotRunningMsg);

    internal string GetBotName(int botId)
    {
        if (_botNames == null)
            throw new BotException(GameNotRunningMsg);
        return _botNames.TryGetValue(botId, out var name) ? name : null;
    }

    internal bool IsTeammate(int botId) => TeammateIds.Contains(botId);

    internal void BroadcastTeamMessage(object message) => SendTeamMessage(null, message);

    internal void SendTeamMessage(int? teammateId, object message)
    {
        IntentValidator.ValidateTeammateId(teammateId, TeammateIds);
        IntentValidator.ValidateTeamMessage(message, BotIntent.TeamMessages?.Count ?? 0);

        var isBatch = message is TeamMessageBatch;
        var json = isBatch ? TeamMessageBatchCodec.Encode((TeamMessageBatch)message) : JsonConverter.ToJson(message);
        IntentValidator.ValidateTeamMessageSize(json);

        var teamMessage = new S.TeamMessage
        {
            MessageType = isBatch ? TeamMessageBatchCodec.MessageType : message.GetType().ToString(),
            Message = json,
            ReceiverId = teammateId,
        };
        var candidateMessages = new System.Collections.Generic.List<S.TeamMessage>(BotIntent.TeamMessages) { teamMessage };
        var logicalCount = candidateMessages.Sum(item => item.MessageType == TeamMessageBatchCodec.MessageType
            ? TeamMessageBatchCodec.DecodeItems(item.Message).Count : 1);
        IntentValidator.ValidateLogicalTeamMessageCount(logicalCount);
        IntentValidator.ValidateTeamMessagesSize(JsonConverter.ToJson(candidateMessages));
        BotIntent.TeamMessages.Add(teamMessage);
    }

    internal Color? BodyColor
    {
        get => _tickEvent?.BotState.BodyColor;
        set => BotIntent.BodyColor = IntentValidator.ColorToHex(value);
    }

    internal Color? TurretColor
    {
        get => _tickEvent?.BotState.TurretColor;
        set => BotIntent.TurretColor = IntentValidator.ColorToHex(value);
    }

    internal Color? RadarColor
    {
        get => _tickEvent?.BotState.RadarColor;
        set => BotIntent.RadarColor = IntentValidator.ColorToHex(value);
    }

    internal Color? BulletColor
    {
        get => _tickEvent?.BotState.BulletColor;
        set => BotIntent.BulletColor = IntentValidator.ColorToHex(value);
    }

    internal Color? ScanColor
    {
        get => _tickEvent?.BotState.ScanColor;
        set => BotIntent.ScanColor = IntentValidator.ColorToHex(value);
    }

    internal Color? TracksColor
    {
        get => _tickEvent?.BotState.TracksColor;
        set => BotIntent.TracksColor = IntentValidator.ColorToHex(value);
    }

    internal Color? GunColor
    {
        get => _tickEvent?.BotState.GunColor;
        set => BotIntent.GunColor = IntentValidator.ColorToHex(value);
    }

    internal IGraphics Graphics => _graphicsState.Graphics;

    internal IEnumerable<BulletState> BulletStates => _tickEvent?.BulletStates ?? ImmutableHashSet<BulletState>.Empty;

    private S.ServerHandshake ServerHandshake
    {
        get
        {
            if (_serverHandshake == null)
            {
                throw new BotException(NotConnectedToServerMsg);
            }

            return _serverHandshake;
        }
    }

    private static Uri ServerUrlFromSetting
    {
        get
        {
            var uri = EnvVars.GetServerUrl() ?? DefaultServerUrl;
            if (!Uri.IsWellFormedUriString(uri, UriKind.Absolute))
                throw new BotException($"Incorrect syntax for server uri: {uri}. Default is: {DefaultServerUrl}");

            return new Uri(uri);
        }
    }

    private static string ServerSecretFromSetting => EnvVars.GetServerSecret();

    private void HandleConnected() =>
        BotEventHandlers.OnConnected.Publish(new E.ConnectedEvent(_socket.ServerUri));

    private void HandleDisconnected(bool remote, int? statusCode, string reason)
    {
        var disconnectedEvent = new E.DisconnectedEvent(_socket.ServerUri, remote, statusCode, reason);

        BotEventHandlers.OnDisconnected.Publish(disconnectedEvent);
        InternalEventHandlers.OnDisconnected.Publish(disconnectedEvent); // triggers StopThread()

        // The bot thread no longer owns the round after StopThread(), so drain its final-tick
        // events here — otherwise they are lost.
        FlushFinalTurnEvents();

        RestoreStdOutAndStdErr();
        _closedEvent.Set();
    }

    private void HandleConnectionError(Exception cause)
    {
        BotEventHandlers.OnConnectionError.Publish(new E.ConnectionErrorEvent(_socket.ServerUri,
            new Exception(cause.Message)));

        // Stop the bot as when it is disconnected, and take no more messages
        StopThread();
        FlushFinalTurnEvents();
        _socket.Abort();

        RestoreStdOutAndStdErr();
        _closedEvent.Set();
    }

    private void HandleTextMessage(string json)
    {
        var jsonMsg = JsonConverter.FromJson<Dictionary<string, object>>(json);
        try
        {
            var type = (string)jsonMsg?["type"];
            if (string.IsNullOrWhiteSpace(type)) return;

            S.MessageType msgType;
            try
            {
                msgType = (S.MessageType)Enum.Parse(typeof(S.MessageType), type);
            }
            catch (ArgumentException)
            {
                throw new BotException($"Unsupported WebSocket message type: {type}");
            }
            switch (msgType)
            {
                case S.MessageType.TickEventForBot:
                    HandleTick(json);
                    break;
                case S.MessageType.RoundStartedEvent:
                    HandleRoundStarted(json);
                    break;
                case S.MessageType.RoundEndedEventForBot:
                    HandleRoundEnded(json);
                    break;
                case S.MessageType.GameStartedEventForBot:
                    HandleGameStarted(json);
                    break;
                case S.MessageType.GameEndedEventForBot:
                    HandleGameEnded(json);
                    break;
                case S.MessageType.SkippedTurnEvent:
                    HandleSkippedTurn(json);
                    break;
                case S.MessageType.ServerHandshake:
                    HandleServerHandshake(json);
                    break;
                case S.MessageType.GameAbortedEvent:
                    HandleGameAborted();
                    break;
                default:
                    throw new BotException($"Unsupported WebSocket message type: {type}");
            }
        }
        catch (Exception e)
        {
            HandleConnectionError(e);
        }
    }

    private void HandleTick(string json)
    {
        if (IsEventHandlingDisabled()) return;

        _ticksStart = Stopwatch.GetTimestamp();

        var mappedTickEvent = EventMapper.Map(json, _baseBot, out var tickEventForBot);
        AddEventsFromTick(mappedTickEvent);

        _tickEvent = mappedTickEvent;
        AddTurnMade(tickEventForBot.GunTurnMade, tickEventForBot.RadarTurnMade);

        foreach (var botEvent in _tickEvent.Events)
        {
            InternalEventHandlers.FireEvent(botEvent);
        }

        // Trigger next turn (not tick-event!)
        InternalEventHandlers.OnNextTurn.Publish(_tickEvent);
    }

    private void HandleRoundStarted(string json)
    {
        var roundStartedEvent = JsonConverter.FromJson<S.RoundStartedEvent>(json);
        VerifyNotNull(roundStartedEvent, typeof(S.RoundStartedEvent));

        var mappedRoundStartedEvent = new E.RoundStartedEvent(roundStartedEvent.RoundNumber);

        InternalEventHandlers.OnRoundStarted.Publish(mappedRoundStartedEvent);
        BotEventHandlers.OnRoundStarted.Publish(mappedRoundStartedEvent);
    }

    private void HandleRoundEnded(string json)
    {
        var roundEndedEventForBot = JsonConverter.FromJson<S.RoundEndedEventForBot>(json);
        VerifyNotNull(roundEndedEventForBot, typeof(S.RoundEndedEventForBot));

        var botResults = ResultsMapper.Map(roundEndedEventForBot.Results);

        var mappedRoundEndedEvent = new E.RoundEndedEvent(roundEndedEventForBot.RoundNumber,
            roundEndedEventForBot.TurnNumber, botResults);

        BotEventHandlers.OnRoundEnded.Publish(mappedRoundEndedEvent);
        InternalEventHandlers.OnRoundEnded.Publish(mappedRoundEndedEvent); // triggers StopThread()

        // Dispatch any queued events (e.g. WonRoundEvent from the last tick). Bot thread is now
        // stopped so there is no concurrent dispatch race. Must run before ROUND_STARTED clears
        // the event queue.
        FlushFinalTurnEvents();

        // Transfer any remaining stdout/stderr from event handlers (e.g. OnWonRound) before the round ends
        TransferStdOutToBotIntent();
    }

    private void HandleGameStarted(string json)
    {
        var gameStartedEventForBot = JsonConverter.FromJson<S.GameStartedEventForBot>(json);
        VerifyNotNull(gameStartedEventForBot, typeof(S.GameStartedEventForBot));

        StopThread();
        _tickEvent = null;
        _countedTurnNumber = -1;
        _eventQueue.Clear();
        IsStopped = false;
        DropFormerOrders();
        _eventHandlingDisabledTurn = 0;
        _lastExecuteTurnNumber = -1;

        MyId = gameStartedEventForBot.MyId;
        _teammateIds = gameStartedEventForBot.TeammateIds;
        _botNames = (gameStartedEventForBot.BotNames ?? new List<S.BotName>())
            .ToDictionary(botName => botName.BotId, botName => botName.Name);
        _gameSetup = GameSetupMapper.Map(gameStartedEventForBot.GameSetup);

        _initialPosition = new InitialPosition(
            gameStartedEventForBot.StartX,
            gameStartedEventForBot.StartY,
            gameStartedEventForBot.StartDirection);

        BotEventHandlers.OnGameStarted.Publish(new E.GameStartedEvent(MyId, _initialPosition, _gameSetup));

        // Send ready signal
        var ready = new S.BotReady
        {
            Type = EnumUtil.GetEnumMemberAttrValue(S.MessageType.BotReady)
        };

        var msg = JsonConverter.ToJson(ready);
        _socket.SendTextMessage(msg);
    }

    private void HandleGameEnded(string json)
    {
        // Send the game ended event
        var gameEndedEventForBot = JsonConverter.FromJson<S.GameEndedEventForBot>(json);
        VerifyNotNull(gameEndedEventForBot, typeof(S.GameEndedEventForBot));

        var results = ResultsMapper.Map(gameEndedEventForBot.Results);
        var mappedGameEnded = new E.GameEndedEvent(gameEndedEventForBot.NumberOfRounds, results);

        BotEventHandlers.OnGameEnded.Publish(mappedGameEnded);
        InternalEventHandlers.OnGameEnded.Publish(mappedGameEnded); // triggers StopThread()

        FlushFinalTurnEvents();
    }

    private void HandleGameAborted()
    {
        BotEventHandlers.OnGameAborted.Publish(null);
        InternalEventHandlers.OnGameAborted.Publish(null); // triggers StopThread()

        FlushFinalTurnEvents();
    }

    private void HandleSkippedTurn(string json)
    {
        var skippedTurnEvent = JsonConverter.FromJson<Schema.SkippedTurnEvent>(json);

        _eventQueue.AddEvent(EventMapper.Map(skippedTurnEvent));
    }

    private void HandleServerHandshake(string json)
    {
        _serverHandshake = JsonConverter.FromJson<S.ServerHandshake>(json);

        VerifyServerVersionCompatibility(_serverHandshake?.Version);

        // Validate bot info before sending bot handshake
        ValidateBotInfo();

        // Reply by sending bot handshake
        var isDroid = _baseBot is Droid;
        var botHandshake = BotHandshakeFactory.Create(_serverHandshake?.SessionId, _botInfo, isDroid, _serverSecret);
        botHandshake.Type = EnumUtil.GetEnumMemberAttrValue(S.MessageType.BotHandshake);
        var text = JsonConverter.ToJson(botHandshake);

        _socket.SendTextMessage(text);
    }

    /// <summary>
    /// Verifies that the server uses a protocol version compatible with this Bot API.
    /// Per SemVer, versions are compatible when the major versions are equal; for the 0.x range
    /// anything may change between minor versions, so there the minor versions must be equal as
    /// well. Without this check, an incompatible server and Bot API silently misinterpret each
    /// other's messages, and the bot appears to join the battle but stands idle without ever
    /// scoring.
    /// </summary>
    private void VerifyServerVersionCompatibility(string serverVersion)
    {
        var apiVersion = typeof(BaseBotInternals).Assembly.GetName().Version;
        var server = ParseMajorMinorVersion(serverVersion);
        if (apiVersion == null || server == null)
        {
            return; // a version is unavailable; cannot verify
        }
        var incompatible = apiVersion.Major != server.Value.Major ||
                           (apiVersion.Major == 0 && apiVersion.Minor != server.Value.Minor);
        if (incompatible)
        {
            var message = $"Protocol version mismatch: Bot API version {apiVersion} is not compatible with " +
                          $"server version {serverVersion}. The major versions must be equal " +
                          "(and the minor versions as well for major version 0).";
            Console.Error.WriteLine(message);
            throw new BotException(message);
        }
    }

    private static (int Major, int Minor)? ParseMajorMinorVersion(string version)
    {
        if (version == null) return null;
        var match = System.Text.RegularExpressions.Regex.Match(version, @"^\s*(\d+)(?:\.(\d+))?");
        if (!match.Success) return null;
        var minor = match.Groups[2].Success ? int.Parse(match.Groups[2].Value) : 0;
        return (int.Parse(match.Groups[1].Value), minor);
    }

    private void ValidateBotInfo()
    {
        if (string.IsNullOrWhiteSpace(_botInfo.Name))
        {
            ThrowMissingPropertyException("name");
        }
        if (string.IsNullOrWhiteSpace(_botInfo.Version))
        {
            ThrowMissingPropertyException("version");
        }
        if (_botInfo.Authors.IsNullOrEmptyOrContainsOnlyBlanks())
        {
            ThrowMissingPropertyException("authors");
        }
    }

    private void ThrowMissingPropertyException(string propertyName)
    {
        throw new BotException(
            $"Required bot property '{propertyName}' is missing. " +
            "This property is required in order for the bot to be recognized when booting it up and " +
            "when it needs to join the game. You must set this property in your bot code " +
            "or provide a .json configuration file.");
    }

    private static void VerifyNotNull(Object iEvent, Type eventType)
    {
        if (iEvent == null)
            throw new BotException(nameof(eventType) + " is missing in JSON message from server");
    }

    /// <summary>
    /// What the bot has asked for before its maximums limit it. A null means that it has not asked for anything.
    /// </summary>
    private sealed class Rates
    {
        internal double? TargetSpeed;
        internal double? TurnRate;
        internal double? GunTurnRate;
        internal double? RadarTurnRate;
    }
}

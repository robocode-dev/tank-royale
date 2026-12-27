using System;
using System.Collections.Generic;
using System.Net;
using System.Net.Sockets;
using System.Threading;
using Fleck;
using Robocode.TankRoyale.BotApi.Internal.Json;
using Robocode.TankRoyale.BotApi.Util;
using Robocode.TankRoyale.Schema;

namespace Robocode.TankRoyale.BotApi.Tests.Test_utils;

public class MockedServer
{
    // Instance-based port to avoid conflicts between tests
    private readonly int _port;

    /// <summary>
    /// Instance-specific server URL. Use this when possible.
    /// </summary>
    public Uri ServerUrl { get; }

    public ICollection<int> GameStartedTeammateIds { get; set; } = new List<int>();
    public ICollection<BotName> GameStartedBotNames { get; set; } = new List<BotName>();

    private static int _lastPort = FindAvailablePort();

    /// <summary>
    /// Static port for backward compatibility.
    /// Returns the port of the most recently created MockedServer instance.
    /// </summary>
    public static int Port => _lastPort;

    public static string SessionId = "123abc";
    public static string Name = nameof(MockedServer);
    public static string Version = "1.0.0";
    public static string Variant = "Tank Royale";
    public static ISet<string> GameTypes = new HashSet<string> { "melee", "classic", "1v1" };
    public static int MyId = 1;
    public static string GameType = "classic";
    public static int ArenaWidth = 800;
    public static int ArenaHeight = 600;
    public static int NumberOfRounds = 10;
    public static double GunCoolingRate = 0.1;
    public static int MaxInactivityTurns = 450;
    public static int TurnTimeout = 30_000;
    public static int ReadyTimeout = 1_000_000;

    // How long the BotIntent handler waits for a test to call ContinueBotIntent() before
    // giving up and dropping the intent. Matches the CI-headroom timeouts already used for
    // AwaitBotReady (see MockedServerTest/MockedServerThreadSafetyTest/BotRunFirstTurnTest)
    // since a loaded CI runner can leave a test thread starved for several seconds between
    // triggering an intent and calling ContinueBotIntent().
    public static int BotIntentContinueTimeoutMs = 15_000;

    public static int BotEnemyCount = 7;
    public static double BotEnergy = 99.7;
    public static double BotX = 44.5;
    public static double BotY = 721.34;
    public static double BotDirection = 120.1;
    public static double BotGunDirection = 103.45;
    public static double BotRadarDirection = 253.3;
    public static double BotRadarSweep = 13.5;
    public static double BotSpeed = 8.0;
    public static double BotTurnRate = 5.1;
    public static double BotGunTurnRate = 18.9;
    public static double BotRadarTurnRate = 34.1;
    public static double BotGunHeat = 7.6;

    private readonly object _stateLock = new object();

    private int _turnNumber = 1;
    private double _energy = BotEnergy;
    private double _gunHeat = BotGunHeat;
    private double _speed = BotSpeed;
    private double _direction = BotDirection;
    private double _gunDirection = BotGunDirection;
    private double _radarDirection = BotRadarDirection;

    private double _speedIncrement;
    private double _turnIncrement;
    private double _gunTurnIncrement;
    private double _radarTurnIncrement;
    private double? _gunTurnMade;
    private double? _radarTurnMade;

    private double? _speedMinLimit;
    private double? _speedMaxLimit;
    private double? _directionMinLimit;
    private double? _directionMaxLimit;
    private double? _gunDirectionMinLimit;
    private double? _gunDirectionMaxLimit;
    private double? _radarDirectionMinLimit;
    private double? _radarDirectionMaxLimit;

    private WebSocketServer _server;
    private readonly ISet<IWebSocketConnection> _clients = new HashSet<IWebSocketConnection>();
    private IWebSocketConnection _conn;

    private readonly EventWaitHandle _openedEvent = new ManualResetEvent(false);
    private readonly EventWaitHandle _botHandshakeEvent = new ManualResetEvent(false);
    private readonly EventWaitHandle _botReadyEvent = new ManualResetEvent(false);
    private readonly EventWaitHandle _gameStartedEvent = new ManualResetEvent(false);
    private readonly EventWaitHandle _tickEvent = new ManualResetEvent(false);

    // Use AutoResetEvent for one-shot signaling (matches Java's CountDownLatch behavior)
    private readonly AutoResetEvent _botIntentEvent = new AutoResetEvent(false);
    private readonly AutoResetEvent _botIntentContinueEvent = new AutoResetEvent(false);

    // Use volatile for cross-thread visibility (matches Java's volatile botIntent field)
    private volatile BotIntent _botIntent;

    public BotIntent BotIntent => _botIntent;

    public MockedServer()
    {
        _port = FindAvailablePort();
        _lastPort = _port;
        ServerUrl = new Uri($"ws://127.0.0.1:{_port}");
    }

    public void Start()
    {
        _server = new WebSocketServer(ServerUrl.AbsoluteUri, false);
        _server.Start(conn =>
        {
            conn.OnOpen = () => OnOpen(conn);
            conn.OnClose = () => OnClose(conn);
            conn.OnMessage = message => OnMessage(conn, message);
            conn.OnError = OnError;
        });
        // Small delay to ensure server is fully listening
        Thread.Sleep(500);
    }

    public void Stop()
    {
        // Release any thread blocked in the intent continue wait so the server
        // handler can exit cleanly instead of hanging during teardown.
        _botIntentContinueEvent.Set();
        _server.Dispose();
    }

    public void SetEnergy(double energy)
    {
        lock (_stateLock)
        {
            _energy = energy;
        }
    }

    public void SetGunHeat(double gunHeat)
    {
        lock (_stateLock)
        {
            _gunHeat = gunHeat;
        }
    }

    public void SetSpeedIncrement(double increment) {
        _speedIncrement = increment;
    }

    public void SetTurnIncrement(double increment) {
        _turnIncrement = increment;
    }

    public void SetGunTurnIncrement(double increment) {
        _gunTurnIncrement = increment;
    }

    public void SetRadarTurnIncrement(double increment) {
        _radarTurnIncrement = increment;
    }

    /// <summary>
    /// Sets how much of the requested gun and radar turn the next ticks tell was made. As from an old server, the ticks do
    /// not tell it until this is called.
    /// </summary>
    public void SetTurnMade(double gunTurnMade, double radarTurnMade)
    {
        _gunTurnMade = gunTurnMade;
        _radarTurnMade = radarTurnMade;
    }

    public void SetSpeedMinLimit(double minLimit) {
        _speedMinLimit = minLimit;
    }

    public void SetSpeedMaxLimit(double maxLimit) {
        _speedMaxLimit = maxLimit;
    }

    public void SetDirectionMinLimit(double minLimit) {
        _directionMinLimit = minLimit;
    }

    public void SetDirectionMaxLimit(double maxLimit) {
        _directionMaxLimit = maxLimit;
    }

    public void SetGunDirectionMinLimit(double minLimit) {
        _gunDirectionMinLimit = minLimit;
    }

    public void SetGunDirectionMaxLimit(double maxLimit) {
        _gunDirectionMaxLimit = maxLimit;
    }

    public void SetRadarDirectionMinLimit(double minLimit) {
        _radarDirectionMinLimit = minLimit;
    }

    public void SetRadarDirectionMaxLimit(double maxLimit) {
        _radarDirectionMaxLimit = maxLimit;
    }

    /// <summary>
    /// Update the internal bot state with non-null parameters WITHOUT sending a tick.
    /// This is useful for setting initial state before the bot starts running.
    /// Unlike SetBotStateAndAwaitTick, this does not require connections to be established.
    /// </summary>
    public void SetInitialBotState(double? energy = null, double? gunHeat = null, double? speed = null,
        double? direction = null, double? gunDirection = null, double? radarDirection = null)
    {
        lock (_stateLock)
        {
            if (energy.HasValue) _energy = energy.Value;
            if (gunHeat.HasValue) _gunHeat = gunHeat.Value;
            if (speed.HasValue) _speed = speed.Value;
            if (direction.HasValue) _direction = direction.Value;
            if (gunDirection.HasValue) _gunDirection = gunDirection.Value;
            if (radarDirection.HasValue) _radarDirection = radarDirection.Value;
        }
    }

    /// <summary>
    /// Reset the intent-capture gate by clearing both event signals.
    /// Must be called before each intent-capture cycle to ensure the test
    /// captures a fresh intent rather than a stale one from a previous cycle.
    /// </summary>
    /// <seealso cref="ContinueBotIntent"/>
    /// <seealso cref="AwaitBotIntent"/>
    public void ResetBotIntentEvent()
    {
        _botIntentEvent.Reset();
        _botIntentContinueEvent.Reset();
    }

    public bool AwaitBotReady(int timeoutMs = 1000, CancellationToken cancellationToken = default)
    {
        var start = DateTime.Now;
        if (!AwaitBotHandshake(timeoutMs, cancellationToken))
        {
            Console.Error.WriteLine("AwaitBotReady: AwaitBotHandshake timed out");
            return false;
        }

        var remaining = timeoutMs - (int)(DateTime.Now - start).TotalMilliseconds;
        if (!AwaitGameStarted(Math.Max(0, remaining), cancellationToken))
        {
            Console.Error.WriteLine("AwaitBotReady: AwaitGameStarted timed out");
            return false;
        }

        remaining = timeoutMs - (int)(DateTime.Now - start).TotalMilliseconds;
        _tickEvent.Reset();

        lock (_stateLock)
        {
            lock (_clients)
            {
                foreach (var conn in _clients)
                {
                    SendTickEventForBot(conn, _turnNumber++);
                }
            }
        }

        if (!AwaitTick(Math.Max(0, remaining), cancellationToken))
        {
            Console.Error.WriteLine("AwaitBotReady: AwaitTick timed out");
            return false;
        }

        return true;
    }

    public bool SetBotStateAndAwaitTick(double? energy = null, double? gunHeat = null, double? speed = null,
        double? direction = null, double? gunDirection = null, double? radarDirection = null,
        CancellationToken cancellationToken = default)
    {
        cancellationToken.ThrowIfCancellationRequested();
        lock (_stateLock)
        {
            if (energy.HasValue) _energy = energy.Value;
            if (gunHeat.HasValue) _gunHeat = gunHeat.Value;
            if (speed.HasValue) _speed = speed.Value;
            if (direction.HasValue) _direction = direction.Value;
            if (gunDirection.HasValue) _gunDirection = gunDirection.Value;
            if (radarDirection.HasValue) _radarDirection = radarDirection.Value;

            _tickEvent.Reset();

            lock (_clients)
            {
                foreach (var conn in _clients)
                {
                    SendTickEventForBot(conn, _turnNumber++);
                }
            }
        }

        return AwaitTick(10_000, cancellationToken);
    }

    private static bool WaitForSignal(WaitHandle signal, int timeoutMs, CancellationToken cancellationToken)
    {
        if (!cancellationToken.CanBeCanceled)
            return signal.WaitOne(timeoutMs);

        cancellationToken.ThrowIfCancellationRequested();
        var result = WaitHandle.WaitAny([cancellationToken.WaitHandle, signal], timeoutMs);
        cancellationToken.ThrowIfCancellationRequested();
        return result == 1;
    }

    public bool AwaitConnection(int milliSeconds)
    {
        try
        {
            return _openedEvent.WaitOne(milliSeconds);
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine("AwaitConnection: Exception occurred: " + ex);
        }

        return false;
    }

    public bool AwaitBotHandshake(int milliSeconds, CancellationToken cancellationToken = default)
    {
        try
        {
            return WaitForSignal(_botHandshakeEvent, milliSeconds, cancellationToken);
        }
        catch (Exception ex) when (ex is not OperationCanceledException)
        {
            Console.Error.WriteLine("AwaitBotHandshake: Exception occurred: " + ex);
        }

        return false;
    }

    public bool AwaitGameStarted(int milliSeconds, CancellationToken cancellationToken = default)
    {
        try
        {
            return WaitForSignal(_gameStartedEvent, milliSeconds, cancellationToken);
        }
        catch (Exception ex) when (ex is not OperationCanceledException)
        {
            Console.Error.WriteLine("AwaitGameStarted: Exception occurred: " + ex);
        }

        return false;
    }

    public bool AwaitBotReadyMessage(int milliSeconds)
    {
        try
        {
            return _botReadyEvent.WaitOne(milliSeconds);
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine("AwaitBotReadyMessage: Exception occurred: " + ex);
        }

        return false;
    }

    public bool AwaitTick(int milliSeconds, CancellationToken cancellationToken = default)
    {
        try
        {
            return WaitForSignal(_tickEvent, milliSeconds, cancellationToken);
        }
        catch (Exception ex) when (ex is not OperationCanceledException)
        {
            Console.Error.WriteLine("AwaitTickEvent: Exception occurred: " + ex);
        }

        return false;
    }

    /// <summary>
    /// Wait for the bot to send its intent and for the handler to finish processing it.
    /// After this returns true, the captured intent is available via <see cref="BotIntent"/>.
    /// Prerequisite: <see cref="ContinueBotIntent"/> must have been called first.
    /// </summary>
    /// <param name="milliSeconds">Timeout in milliseconds</param>
    /// <returns>True if intent was captured, false if timeout</returns>
    public bool AwaitBotIntent(int milliSeconds, CancellationToken cancellationToken = default)
    {
        try
        {
            // Wait for handler to process intent and signal back
            return WaitForSignal(_botIntentEvent, milliSeconds, cancellationToken);
        }
        catch (Exception ex) when (ex is not OperationCanceledException)
        {
            Console.Error.WriteLine("AwaitBotIntentEvent: Exception occurred: " + ex);
        }

        return false;
    }

    /// <summary>
    /// Release the intent-capture gate, allowing the MockedServer handler to proceed.
    /// The handler blocks on <c>_botIntentContinueEvent</c> BEFORE parsing the intent JSON.
    /// If this method is never called, the handler blocks forever, the bot task blocks
    /// in WaitForNextTurn(), and the test hangs.
    /// </summary>
    /// <seealso cref="ResetBotIntentEvent"/>
    /// <seealso cref="AwaitBotIntent"/>
    public void ContinueBotIntent()
    {
        // Signal handler to proceed (matches Java's botIntentContinueLatch.countDown())
        _botIntentContinueEvent.Set();
    }

    public BotHandshake Handshake { get; private set; }
    public string HandshakeJson { get; private set; }


    private void OnOpen(IWebSocketConnection conn)
    {
        lock (_clients)
        {
            _clients.Add(conn);
        }
        _conn = conn;

        _openedEvent.Set();
        SendServerHandshake(conn);
    }

    private void OnClose(IWebSocketConnection conn)
    {
        lock (_clients)
        {
            _clients.Remove(conn);
        }
        if (_conn == conn) _conn = null;
    }

    private void OnMessage(IWebSocketConnection conn, string messageJson)
    {
        var message = JsonConverter.FromJson<Message>(messageJson);
        if (message == null) return;

        var msgType = (MessageType)Enum.Parse(typeof(MessageType), message.Type);
        switch (msgType)
        {
            case MessageType.BotHandshake:
                HandshakeJson = messageJson;
                Handshake = JsonConverter.FromJson<BotHandshake>(messageJson);
                _botHandshakeEvent.Set();

                SendGameStartedForBot(conn);
                _gameStartedEvent.Set();
                break;

            case MessageType.BotReady:
                _botReadyEvent.Set();
                SendRoundStarted(conn);
                lock (_stateLock)
                {
                    SendTickEventForBot(conn, _turnNumber++);
                }
                _tickEvent.Set();
                break;

            case MessageType.BotIntent:
                // Wait for test to signal it's ready (matches Java's awaitBotIntentContinueOrFail)
                // Use a timeout to avoid hanging the entire test run if a test fails to signal
                if (!_botIntentContinueEvent.WaitOne(BotIntentContinueTimeoutMs))
                {
                    Console.Error.WriteLine("[Error] MockedServer: Timeout waiting for bot intent continue signal");
                    return;
                }
                // AutoResetEvent auto-resets after WaitOne, so next intent will wait again

                lock (_stateLock)
                {
                    if (_speedMinLimit != null && _speed < _speedMinLimit) return;
                    if (_speedMaxLimit != null && _speed > _speedMaxLimit) return;

                    if (_directionMinLimit != null && _direction < _directionMinLimit) return;
                    if (_directionMaxLimit != null && _direction > _directionMaxLimit) return;

                    if (_gunDirectionMinLimit != null && _gunDirection < _gunDirectionMinLimit) return;
                    if (_gunDirectionMaxLimit != null && _gunDirection > _gunDirectionMaxLimit) return;

                    if (_radarDirectionMinLimit != null && _radarDirection < _radarDirectionMinLimit) return;
                    if (_radarDirectionMaxLimit != null && _radarDirection > _radarDirectionMaxLimit) return;

                    // Parse intent and assign to volatile field (ensures visibility like Java)
                    _botIntent = JsonConverter.FromJson<BotIntent>(messageJson);

                    // Signal AFTER intent is fully parsed (matches Java happens-before)
                    _botIntentEvent.Set();

                    SendTickEventForBot(conn, _turnNumber++);

                    // Update states after sending tick
                    _speed += _speedIncrement;
                    _direction += _turnIncrement;
                    _gunDirection += _gunTurnIncrement;
                    _radarDirection += _radarTurnIncrement;

                    // Apply bot intent changes
                    if (_botIntent != null)
                    {
                        if (_botIntent.Firepower > 0)
                        {
                            _gunHeat += 1.0 + _botIntent.Firepower.Value / 5.0;
                            _energy -= _botIntent.Firepower.Value;
                        }
                    }
                }
                break;
        }
    }

    private static void OnError(Exception ex)
    {
        // Fleck invokes this on its own I/O thread. Rethrowing here would surface as an
        // unhandled exception on a background thread, which crashes the whole test host
        // process instead of failing the individual test.
        Console.Error.WriteLine("[Error] MockedServer connection error: " + ex);
    }

    private static int FindAvailablePort()
    {
        var listener = new TcpListener(IPAddress.Loopback, 0);
        listener.Start();
        var port = ((IPEndPoint)listener.LocalEndpoint).Port;
        listener.Stop();
        return port;
    }

    private static void SendServerHandshake(IWebSocketConnection conn)
    {
        var serverHandshake = new ServerHandshake
        {
            Type = EnumUtil.GetEnumMemberAttrValue(MessageType.ServerHandshake),
            SessionId = SessionId,
            Name = Name,
            Version = Version,
            Variant = Variant,
            BehaviorVersion = 1,
            GameTypes = GameTypes,
            GameSetup = null
        };
        Send(conn, serverHandshake);
    }

    public void SendGameStarted()
    {
        if (_conn == null) throw new InvalidOperationException("No connection");
        SendGameStartedForBot(_conn);
    }

    public void SendRoundStarted()
    {
        if (_conn == null) throw new InvalidOperationException("No connection");
        SendRoundStarted(_conn);
    }

    /// <summary>
    /// Sends a RoundEndedEventForBot message, e.g. to trigger BaseBot's RoundEnded-triggered
    /// dispatch of any events (such as WonRoundEvent) carried by the final tick of the round.
    /// </summary>
    public void SendRoundEndedForBot(int roundNumber, int turnNumber)
    {
        if (_conn == null) throw new InvalidOperationException("No connection");

        var roundEnded = new RoundEndedEventForBot
        {
            Type = EnumUtil.GetEnumMemberAttrValue(MessageType.RoundEndedEventForBot),
            RoundNumber = roundNumber,
            TurnNumber = turnNumber,
            Results = new Schema.ResultsForBot
            {
                Rank = 1,
                Survival = 0,
                LastSurvivorBonus = 0,
                BulletDamage = 0,
                BulletKillBonus = 0,
                RamDamage = 0,
                RamKillBonus = 0,
                TotalScore = 0,
                FirstPlaces = 0,
                SecondPlaces = 0,
                ThirdPlaces = 0
            }
        };
        Send(_conn, roundEnded);
    }

    private void SendGameStartedForBot(IWebSocketConnection conn)
    {
        var gameStarted = new GameStartedEventForBot
        {
            Type = EnumUtil.GetEnumMemberAttrValue(MessageType.GameStartedEventForBot),
            MyId = MyId,
            TeammateIds = new List<int>(GameStartedTeammateIds),
            BotNames = new List<BotName>(GameStartedBotNames)
        };
        var gameSetup = new Schema.GameSetup
        {
            GameType = GameType,
            ArenaWidth = ArenaWidth,
            ArenaHeight = ArenaHeight,
            NumberOfRounds = NumberOfRounds,
            GunCoolingRate = GunCoolingRate,
            MaxInactivityTurns = MaxInactivityTurns,
            TurnTimeout = TurnTimeout,
            ReadyTimeout = ReadyTimeout
        };
        gameStarted.GameSetup = gameSetup;
        Send(conn, gameStarted);
    }

    private static void SendRoundStarted(IWebSocketConnection conn)
    {
        var roundStarted = new RoundStartedEvent
        {
            Type = EnumUtil.GetEnumMemberAttrValue(MessageType.RoundStartedEvent),
            RoundNumber = 1
        };
        Send(conn, roundStarted);
    }

    private readonly HashSet<Event> _additionalEvents = new HashSet<Event>();

    public void AddEvent(Event e)
    {
        lock (_stateLock)
        {
            _additionalEvents.Add(e);
        }
    }

    private void SendTickEventForBot(IWebSocketConnection conn, int turnNumber)
    {
        var tickEvent = new TickEventForBot()
        {
            Type = EnumUtil.GetEnumMemberAttrValue(MessageType.TickEventForBot),
            RoundNumber = 1,
            TurnNumber = turnNumber,
            GunTurnMade = _gunTurnMade,
            RadarTurnMade = _radarTurnMade,
        };

        var turnRate = BotTurnRate;
        var gunTurnRate = BotGunTurnRate;
        var radarTurnRate = BotRadarTurnRate;

        if (_botIntent != null)
        {
            turnRate = _botIntent.TurnRate ?? BotTurnRate;
            gunTurnRate = _botIntent.GunTurnRate ?? BotGunTurnRate;
            radarTurnRate = _botIntent.RadarTurnRate ?? BotRadarTurnRate;
        }

        var state = new Schema.BotState
        {
            Energy = _energy,
            X = BotX,
            Y = BotY,
            Direction = _direction,
            GunDirection = _gunDirection,
            RadarDirection = _radarDirection,
            RadarSweep = BotRadarSweep,
            Speed = _speed,
            TurnRate = turnRate,
            GunTurnRate = gunTurnRate,
            RadarTurnRate = radarTurnRate,
            GunHeat = _gunHeat,
            EnemyCount = BotEnemyCount
        };
        tickEvent.BotState = state;

        var bulletState1 = CreateBulletState(1);
        var bulletState2 = CreateBulletState(2);
        tickEvent.BulletStates = new HashSet<Schema.BulletState>
        {
            bulletState1, bulletState2
        };

        var events = new HashSet<Event>();

        var scannedEvent = new ScannedBotEvent()
        {
            Type = EnumUtil.GetEnumMemberAttrValue(MessageType.ScannedBotEvent),
            Direction = 45,
            X = 134.56,
            Y = 256.7,
            Energy = 56.9,
            Speed = 9.6,
            TurnNumber = 1,
            ScannedBotId = 2,
            ScannedByBotId = 1
        };
        events.Add(scannedEvent);

        if (_botIntent != null && _botIntent.Firepower != null)
        {
            var bulletEvt = new Schema.BulletFiredEvent
            {
                Type = EnumUtil.GetEnumMemberAttrValue(MessageType.BulletFiredEvent),
                Bullet = CreateBulletState(99)
            };
            events.Add(bulletEvt);
        }

        lock (_stateLock)
        {
            foreach (var e in _additionalEvents)
            {
                events.Add(e);
            }
            _additionalEvents.Clear();
        }

        tickEvent.Events = events;

        Send(conn, tickEvent);
        _tickEvent.Set();
    }

    private static void Send(IWebSocketConnection conn, Object obj)
    {
        conn.Send(JsonConverter.ToJson(obj));
    }

    public void SendRaw(string json)
    {
        _conn?.Send(json);
    }

    /// <summary>Closes the connection to the bot.</summary>
    public void CloseConnection() => _conn?.Close();

    /// <summary>Cuts off the connection to the bot, without a closing handshake.</summary>
    public void CutOffConnection() => ((WebSocketConnection)_conn).Socket.Dispose();

    private static Schema.BulletState CreateBulletState(int id)
    {
        var bulletState = new Schema.BulletState()
        {
            BulletId = id,
            X = 0,
            Y = 0,
            OwnerId = 0,
            Direction = 0,
            Power = 0
        };
        return bulletState;
    }
}

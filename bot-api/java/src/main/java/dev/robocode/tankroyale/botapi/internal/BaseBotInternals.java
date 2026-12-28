package dev.robocode.tankroyale.botapi.internal;

import dev.robocode.tankroyale.botapi.*;
import dev.robocode.tankroyale.botapi.events.*;
import dev.robocode.tankroyale.botapi.graphics.Color;
import dev.robocode.tankroyale.botapi.graphics.IGraphics;
import dev.robocode.tankroyale.botapi.internal.json.JsonConverter;
import dev.robocode.tankroyale.schema.BotIntent;
import dev.robocode.tankroyale.schema.Message;
import dev.robocode.tankroyale.schema.ServerHandshake;
import dev.robocode.tankroyale.schema.TeamMessage;

import java.net.ConnectException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.channels.UnresolvedAddressException;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static dev.robocode.tankroyale.botapi.Constants.*;
import static dev.robocode.tankroyale.botapi.util.MathUtil.clamp;
import static java.lang.Math.*;
import static java.net.http.WebSocket.Builder;

public final class BaseBotInternals {

    private static final String DEFAULT_SERVER_URL = "ws://localhost:7654";

    private static final String SERVER_URL_PROPERTY_KEY = "server.url";
    private static final String SERVER_SECRET_PROPERTY_KEY = "server.secret";

    private static final String NOT_CONNECTED_TO_SERVER_MSG =
            "Not connected to a game server. Make sure onConnected() event handler has been called first";

    private static final String GAME_NOT_RUNNING_MSG =
            "Game is not running. Make sure onGameStarted() event handler has been called first";

    private static final String TICK_NOT_AVAILABLE_MSG =
            "Game is not running or tick has not occurred yet. Make sure onTick() event handler has been called first";

    private final URI serverUrl;
    private final String serverSecret;
    private volatile WebSocket socket; // set by the thread that receives messages, and used by the bot thread
    private ServerHandshake serverHandshake;
    private final CountDownLatch closedLatch = new CountDownLatch(1);

    private final IBaseBot baseBot;
    private final BotInfo botInfo;
    private final BotIntent botIntent = newBotIntent();

    private Integer myId;
    private Set<Integer> teammateIds;
    private Map<Integer, String> botNames;
    private dev.robocode.tankroyale.botapi.GameSetup gameSetup;

    private InitialPosition initialPosition;

    private volatile TickEvent tickEvent;
    private long tickStartNanoTime;

    private final EventQueue eventQueue;

    private final BotEventHandlers botEventHandlers;
    private final InternalEventHandlers internalEventHandlers = new InternalEventHandlers();
    private final Set<Condition> conditions = new CopyOnWriteArraySet<>();

    private final Object nextTurnMonitor = new Object();
    private volatile int countedTurnNumber = -1; // the last turn in the round that the bot may go on with

    private static final long THREAD_JOIN_TIMEOUT_MILLIS = 1000;

    private volatile Thread thread;
    private final Object threadControlMonitor = new Object();
    private final AtomicLong nextThreadGeneration = new AtomicLong();
    private volatile long ownerGeneration;
    private volatile boolean rejectStaleDispatch;
    private final ThreadLocal<Long> botThreadGeneration = new ThreadLocal<>();

    private final AtomicBoolean isRunning = new AtomicBoolean(false);
    private boolean isStopped;

    private IStopResumeListener stopResumeListener;
    private Runnable sendIntentHandler = () -> { };

    private double maxSpeed = MAX_SPEED;
    private double maxTurnRate = MAX_TURN_RATE;
    private double maxGunTurnRate = MAX_GUN_TURN_RATE;
    private double maxRadarTurnRate = MAX_RADAR_TURN_RATE;

    private Rates requested = new Rates();
    private Rates saved = new Rates();

    // The settings in the last intent sent before the tick arrives, which the turn in that tick was made with
    private volatile boolean sentAdjustGunForBodyTurn;
    private volatile boolean sentAdjustRadarForBodyTurn;
    private volatile boolean sentAdjustRadarForGunTurn;

    // How much of the turns asked of the gun and radar the server tells was made, in all turns so far. A server up to
    // 1.7.0 does not tell.
    private volatile boolean isTurnMadeTold;
    private volatile double gunTurnMade;
    private volatile double radarTurnMade;

    private int eventHandlingDisabledTurn;

    private RecordingPrintStream recordedStdOut;
    private RecordingPrintStream recordedStdErr;

    private int lastExecuteTurnNumber;

    private final GraphicsState graphicsState = new GraphicsState();

    public BaseBotInternals(IBaseBot baseBot, BotInfo botInfo, URI serverUrl, String serverSecret) {
        this.baseBot = baseBot;

        if (botInfo == null) {
            // use environment variables for configuration
            botInfo = EnvVars.getBotInfo();
        }

        this.botInfo = botInfo;

        this.botEventHandlers = new BotEventHandlers(baseBot);
        this.eventQueue = new EventQueue(this, botEventHandlers);

        this.serverUrl = serverUrl == null ? getServerUrlFromSetting() : serverUrl;
        this.serverSecret = serverSecret == null ? getServerSecretFromSetting() : serverSecret;

        init();
    }

    private void init() {
        redirectStdOutAndStdErr();
        subscribeToEvents();
    }

    @SuppressWarnings("java:S106") // Standard outputs should not be used directly to log anything
    private void redirectStdOutAndStdErr() {
        recordedStdOut = new RecordingPrintStream(System.out);
        recordedStdErr = new RecordingPrintStream(System.err);

        System.setOut(recordedStdOut);
        System.setErr(recordedStdErr);
    }

    private void subscribeToEvents() {
        internalEventHandlers.onRoundStarted.subscribe(this::onRoundStarted, 100);
        internalEventHandlers.onNextTurn.subscribe(this::onNextTurn, 100);
        internalEventHandlers.onBulletFired.subscribe(this::onBulletFired, 100);
    }

    public void setRunning(boolean isRunning) {
        this.isRunning.set(isRunning);
    }

    public boolean isRunning() {
        return isRunning.get();
    }

    void startThread(IBot bot) {
        enableEventHandling(true); // reset on WebSocket thread — before new bot thread starts
        Thread newThread;
        synchronized (threadControlMonitor) {
            var generation = nextThreadGeneration.incrementAndGet();
            newThread = new Thread(createRunnable(bot, generation));
            thread = newThread;
            ownerGeneration = generation;
            rejectStaleDispatch = false;
        }
        newThread.start();
    }

    private Runnable createRunnable(IBot bot, long generation) {
        return () -> {
            botThreadGeneration.set(generation);
            var botThread = Thread.currentThread();
            synchronized (threadControlMonitor) {
                if (botThread != thread) {
                    return;
                }
                setRunning(true);
            }
            try {
                waitUntilFirstTickArrived();
                if (botThread != thread) {
                    return;
                }
                bot.run();
            } catch (ThreadInterruptedException e) {
            } catch (Throwable t) {
                if (botThread == thread) {
                    t.printStackTrace();
                }
            }

            if (botThread != thread) {
                return;
            }
            dispatchFinalTurnEvents(botThread);

            // Skip every turn after the run method has exited
            while (isRunning() && botThread == thread) {
                try {
                    bot.go();
                } catch (ThreadInterruptedException ignored) {
                    break;
                }
            }

            if (botThread == thread) {
                dispatchFinalTurnEvents(botThread);
            }
        };
    }

    private void dispatchFinalTurnEvents(Thread botThread) {
        if (botThread != thread) {
            return;
        }
        flushFinalTurnEvents();
    }

    /**
     * Drains any events still queued for the current tick. Called after stopThread() has stopped
     * the bot loop, so the WebSocket thread can drain events that would otherwise be lost on
     * game-ended, game-aborted and disconnected.
     */
    void flushFinalTurnEvents() {
        var tick = getCurrentTickOrNull();
        if (tick != null) {
            dispatchingFinalTurnEvents = true;
            try {
                eventQueue.runOutsideHandler(() -> dispatchEvents(tick.getTurnNumber()));
            } finally {
                dispatchingFinalTurnEvents = false;
            }
        }
    }

    void stopThread() {
        Thread oldThread;
        synchronized (threadControlMonitor) {
            if (!isRunning() && thread == null) {
                return;
            }

            oldThread = thread;
            thread = null; // invalidate ownership before waking the old thread
            ownerGeneration = 0;
            setRunning(false);
        }

        enableEventHandling(false); // disable on WebSocket thread — prevents new ticks from queuing after bot stops

        if (oldThread != null) {
            oldThread.interrupt();
        }
        synchronized (nextTurnMonitor) {
            nextTurnMonitor.notifyAll();
        }

        if (oldThread != null && oldThread != Thread.currentThread()) {
            // Best-effort cleanup only. Ownership was invalidated above, so correctness does not
            // depend on this bounded wait and an infinite legacy loop cannot block a round.
            try {
                oldThread.join(THREAD_JOIN_TIMEOUT_MILLIS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Rejects stale bot dispatch while the next round clears its tick state. */
    void invalidateThreadOwnership() {
        rejectStaleDispatch = true;
    }

    public void enableEventHandling(boolean enable) {
        if (enable) {
            eventHandlingDisabledTurn = 0;
        } else {
            var tick = getCurrentTickOrNull();
            eventHandlingDisabledTurn = (tick != null) ? tick.getTurnNumber() : 0;
        }
    }

    public boolean isEventHandlingDisabled() {
        // Important! Allow an additional turn so events like RoundStarted can be handled
        return eventHandlingDisabledTurn != 0 && eventHandlingDisabledTurn < (getCurrentTickOrThrow().getTurnNumber() - 1);
    }

    int getEventHandlingDisabledTurn() {
        return eventHandlingDisabledTurn;
    }

    void setStopResumeHandler(IStopResumeListener listener) {
        stopResumeListener = listener;
    }

    /** Sets what to do each time an intent is about to be sent. */
    void setSendIntentHandler(Runnable handler) {
        sendIntentHandler = handler;
    }

    private static BotIntent newBotIntent() {
        var botIntent = new BotIntent();
        botIntent.setType(Message.Type.BOT_INTENT); // must be set!
        return botIntent;
    }

    private void resetMovement() {
        // The server goes on with the rates it got, so what the bot asked for is still what a new maximum limits
        botIntent.setTurnRate(null);
        botIntent.setGunTurnRate(null);
        botIntent.setRadarTurnRate(null);
        botIntent.setTargetSpeed(null);
        botIntent.setFirepower(null);
    }

    InternalEventHandlers getInstantEventHandlers() {
        return internalEventHandlers;
    }

    BotEventHandlers getBotEventHandlers() {
        return botEventHandlers;
    }

    public List<BotEvent> getEvents() {
        final var turnNumber = getCurrentTickOrThrow().getTurnNumber();
        return eventQueue.getEvents(turnNumber);
    }

    public void clearEvents() {
        eventQueue.clearEvents();
    }

    public void setInterruptible(boolean interruptible) {
        eventQueue.setCurrentEventInterruptible(interruptible);
    }

    void runInterruptibleBy(Class<? extends BotEvent> eventClass, Runnable action) {
        eventQueue.runInterruptibleBy(eventClass, action);
    }

    Set<Condition> getConditions() {
        return conditions;
    }

    private boolean movementResetPending = true; // until the first intent of a round is sent
    private boolean dispatchingFinalTurnEvents;

    /** Leaves the state of the previous game behind, because the new game has had no turn yet. */
    void prepareNewGame() {
        stopThread();
        resetTurnState();
    }

    private void onRoundStarted(RoundStartedEvent e) {
        resetTurnState();
    }

    private void resetTurnState() {
        tickEvent = null;
        countedTurnNumber = -1;
        eventQueue.clear();
        isStopped = false;
        dropFormerOrders();
        eventHandlingDisabledTurn = 0;
        lastExecuteTurnNumber = -1;
    }

    /** Drops what the bot asked for in the round before, but not what it asked for since then, before its first turn. */
    private void dropFormerOrders() {
        if (movementResetPending) return;
        requested = new Rates();
        resetMovement();
        movementResetPending = true;
    }

    private void onNextTurn(TickEvent e) {
        synchronized (nextTurnMonitor) {
            // Unblock methods waiting for the next turn. BotInternals has counted the turn, as it has a higher priority.
            countedTurnNumber = e.getTurnNumber();
            nextTurnMonitor.notifyAll();
        }
    }

    private void onBulletFired(BulletFiredEvent e) {
        botIntent.setFirepower(0d); // Reset firepower so the bot stops firing continuously
    }

    public void start() {
        connect();
        try {
            closedLatch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Stores the connection when it opens. The first turn can come before {@link #connect()} is done. */
    void setSocket(WebSocket socket) {
        this.socket = socket;
    }

    private void connect() {
        sanitizeUrl(serverUrl);
        try {
            HttpClient httpClient = HttpClient.newBuilder().build();
            Builder webSocketBuilder = httpClient.newWebSocketBuilder();
            var webSocketHandler = new WebSocketHandler(
                    this,
                    serverUrl,
                    serverSecret,
                    baseBot,
                    botInfo,
                    botEventHandlers,
                    internalEventHandlers,
                    closedLatch
            );
            webSocketBuilder.buildAsync(serverUrl, webSocketHandler).join();
        } catch (Exception ex) {
            throw new BotException("Could not create web socket for URL: " + serverUrl + " (" + reasonOf(ex) + ")", ex);
        }
    }

    /**
     * Gives the innermost reason that has a text, as that is the one that tells what went wrong.
     */
    private static String reasonOf(Throwable error) {
        String reason = null;
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException && cause.getMessage() == null) {
                // Java gives no text for these
                return cause.getCause() instanceof UnresolvedAddressException
                        ? "the host name is unknown" : "the server does not answer";
            }
            if (cause.getMessage() != null) {
                reason = cause.getMessage();
            }
        }
        return reason != null ? reason : error.toString();
    }

    private static void sanitizeUrl(URI uri) {
        var scheme = uri.getScheme();
        if (!List.of("ws", "wss").contains(scheme)) {
            throw new BotException("Wrong scheme used with server URL: " + uri);
        }
    }

    /**
     * Sends the bot intent and waits for the next turn. Events for the new turn are dispatched
     * after waiting, so when {@code run()} reads bot state it is always in sync with the events
     * that just fired (matching Classic Robocode semantics).
     *
     * @param capturedTurnNumber the turn number at the time {@code go()} was called,
     *                           or -1 if no tick was available yet
     */
    public void execute(int capturedTurnNumber) {
        // If no tick has been received yet, send current intent once so the server can proceed.
        if (capturedTurnNumber < 0) {
            sendIntent();
            return;
        }
        if (capturedTurnNumber != lastExecuteTurnNumber) {
            lastExecuteTurnNumber = capturedTurnNumber;
            sendIntent(capturedTurnNumber);

            if (movementResetPending) {
                resetMovement();
                movementResetPending = false;
            }
        }
        waitForNextTurn(capturedTurnNumber);

        // Dispatch events for the new turn *after* waiting, so that run() always reads state
        // that matches the events that just fired — matching Classic Robocode semantics.
        var newTick = getCurrentTickOrNull();
        if (newTick != null) {
            dispatchEvents(newTick.getTurnNumber());
        }
    }

    /**
     * How much of the turn asked of the gun was made since {@link #getGunTurnMade()} had the given value. Worked out from
     * how far the parts turned if the server does not tell.
     */
    double getRequestedGunTurn(double bodyTurn, double gunTurn, double previousGunTurnMade) {
        if (isTurnMadeTold) return gunTurnMade - previousGunTurnMade;
        return IntentValidator.getRequestedGunTurn(bodyTurn, gunTurn, sentAdjustGunForBodyTurn);
    }

    /**
     * How much of the turn asked of the radar was made since {@link #getRadarTurnMade()} had the given value. Worked out
     * from how far the parts turned if the server does not tell.
     */
    double getRequestedRadarTurn(double bodyTurn, double gunTurn, double radarTurn, double previousRadarTurnMade) {
        if (isTurnMadeTold) return radarTurnMade - previousRadarTurnMade;
        return IntentValidator.getRequestedRadarTurn(bodyTurn, gunTurn, radarTurn,
                sentAdjustGunForBodyTurn, sentAdjustRadarForBodyTurn, sentAdjustRadarForGunTurn);
    }

    private void sendIntent() {
        sendIntent(-1);
    }

    private void sendIntent(int turnNumber) {
        synchronized (this) {
            renderGraphicsToBotIntent();
            transferStdOutToBotIntent();
            sendIntentHandler.run();
            sentAdjustGunForBodyTurn = Boolean.TRUE.equals(botIntent.getAdjustGunForBodyTurn());
            sentAdjustRadarForBodyTurn = Boolean.TRUE.equals(botIntent.getAdjustRadarForBodyTurn());
            sentAdjustRadarForGunTurn = Boolean.TRUE.equals(botIntent.getAdjustRadarForGunTurn());
            socket.sendText(JsonConverter.toJson(botIntent), true);
            // Clear rescan flag after serializing — consumed by this intent
            if (Boolean.TRUE.equals(botIntent.getRescan())) {
                botIntent.setRescan(false);
            }
            botIntent.getTeamMessages().clear();
        }
    }

    void transferStdOutToBotIntent() {
        if (recordedStdOut != null) {
            String output = recordedStdOut.readNext();
            botIntent.setStdOut(output);
        }
        if (recordedStdErr != null) {
            String error = recordedStdErr.readNext();
            botIntent.setStdErr(error);
        }
    }

    private void renderGraphicsToBotIntent() {
        var currentTick = getCurrentTickOrNull();
        if (currentTick != null && currentTick.getBotState().isDebuggingEnabled()) {
            botIntent.setDebugGraphics(graphicsState.getSvgOutput());
        } else {
            botIntent.setDebugGraphics(null); // clear stale SVG so it is not re-sent when debugging is off
        }
        graphicsState.clear();
    }

    private void waitForNextTurn(int turnNumber) {
        // Most bot methods will call waitForNextTurn(), and hence this is a central place to stop a rogue thread that
        // cannot be killed any other way.
        stopRogueThread();

        synchronized (nextTurnMonitor) {
            while (isRunning() &&
                    countedTurnNumber <= turnNumber && // a new tick is there before its turn is counted
                    Thread.currentThread() == thread &&
                    !Thread.currentThread().isInterrupted()
            ) {
                try {
                    nextTurnMonitor.wait(); // Wait for the next turn
                } catch (InterruptedException ex) {
                    throw new ThreadInterruptedException();
                }
            }
        }
    }

    // Blocks the pre-warmed bot thread until the first tick of the round has arrived and its turn is counted.
    // The thread is started at round-started (before any tick), so it must wait here
    // before run() can safely read bot state (radar direction, etc.) and give orders, which are cleared at the first tick.
    // notifyAll() is called by onNextTurn() (priority 100) after BotInternals.onFirstTurn()
    // (priority 110) has already captured the initial directions via clearRemaining().
    private void waitUntilFirstTickArrived() {
        synchronized (nextTurnMonitor) {
            while (isRunning() && Thread.currentThread() == thread && countedTurnNumber < 0) {
                try {
                    nextTurnMonitor.wait();
                } catch (InterruptedException ex) {
                    throw new ThreadInterruptedException();
                }
            }
        }
        // NOTE: Do NOT dispatch events here. Events are dispatched in go() → dispatchEvents()
        // which is called from the first blocking bot method (forward, turnLeft, etc.) in run().
        // Pre-dispatching causes event handlers that call go() to send intents before run() has
        // set up state (colors, movement), and corrupts lastExecuteTurnNumber for turn 1.
    }

    private void stopRogueThread() {
        if (Thread.currentThread() != thread) {
            throw new ThreadInterruptedException();
        }
    }

    public void dispatchEvents(int turnNumber) {
        var callerGeneration = botThreadGeneration.get();
        if ((callerGeneration != null &&
                ((rejectStaleDispatch && ownerGeneration == 0)
                        || (ownerGeneration != 0 && callerGeneration != ownerGeneration)))
                || (isRunning() && thread != null && Thread.currentThread() != thread)) {
            throw new ThreadInterruptedException();
        }
        try {
            var evaluateCustomEvents = !dispatchingFinalTurnEvents
                    && (callerGeneration == null || isRunning());
            eventQueue.dispatchEvents(turnNumber, evaluateCustomEvents);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public String getVariant() {
        return getServerHandshake().getVariant();
    }

    public String getVersion() {
        return getServerHandshake().getVersion();
    }

    public int getMyId() {
        if (myId == null) {
            throw new BotException(GAME_NOT_RUNNING_MSG);
        }
        return myId;
    }

    void setMyId(Integer myId) {
        this.myId = myId;
    }

    public GameSetup getGameSetup() {
        if (gameSetup == null) {
            throw new BotException(GAME_NOT_RUNNING_MSG);
        }
        return gameSetup;
    }

    void setGameSetup(GameSetup gameSetup) {
        this.gameSetup = gameSetup;
    }

    public InitialPosition getInitialPosition() {
        return initialPosition;
    }

    void setInitialPosition(InitialPosition initialPosition) {
        this.initialPosition = initialPosition;
    }

    public BotIntent getBotIntent() {
        return botIntent;
    }

    public TickEvent getCurrentTickOrThrow() {
        if (tickEvent == null) {
            throw new BotException(TICK_NOT_AVAILABLE_MSG);
        }
        return tickEvent;
    }

    public TickEvent getCurrentTickOrNull() {
        return tickEvent;
    }

    void setTickEvent(TickEvent tickEvent) {
        this.tickEvent = tickEvent;
    }

    /** Adds what the server tells was made in a turn. Both are null if it does not tell. */
    @SuppressWarnings("NonAtomicOperationOnVolatileField") // only the thread that takes the ticks writes them
    void addTurnMade(Double gunTurnMade, Double radarTurnMade) {
        isTurnMadeTold = gunTurnMade != null && radarTurnMade != null;
        if (isTurnMadeTold) {
            this.gunTurnMade += gunTurnMade;
            this.radarTurnMade += radarTurnMade;
        }
    }

    double getGunTurnMade() {
        return gunTurnMade;
    }

    double getRadarTurnMade() {
        return radarTurnMade;
    }

    private long getTicksStart() {
        if (tickEvent == null) {
            throw new BotException(TICK_NOT_AVAILABLE_MSG);
        }
        return tickStartNanoTime;
    }

    void setTickStartNanoTime(long tickStartNanoTime) {
        this.tickStartNanoTime = tickStartNanoTime;
    }

    void addEventsFromTick(TickEvent event) {
        eventQueue.addEventsFromTick(event);
    }

    void addEvent(BotEvent event) {
        eventQueue.addEvent(event);
    }

    public int getTimeLeft() {
        if (tickEvent == null) {
            return getGameSetup().getTurnTimeout();
        }
        long passesMicroSeconds = (System.nanoTime() - tickStartNanoTime) / 1000;
        return timeLeftMicros(getGameSetup(), tickEvent.getTurnNumber(), passesMicroSeconds);
    }

    /**
     * The time left of a turn: turn 1 of a round has the first-turn timeout and every later turn the turn timeout.
     */
    static int timeLeftMicros(GameSetup gameSetup, int turnNumber, long elapsedMicros) {
        int timeout = turnNumber == 1 ? gameSetup.getFirstTurnTimeout() : gameSetup.getTurnTimeout();
        return (int) Math.max(0, timeout - elapsedMicros);
    }

    public boolean setFire(double firepower) {
        firepower = IntentValidator.validateFirepower(firepower);
        if (baseBot.getEnergy() < firepower || baseBot.getGunHeat() > 0) {
            return false; // cannot fire yet
        }
        botIntent.setFirepower(firepower);
        return firepower > 0; // 0 replaces an earlier firepower, but asks for no shot
    }

    public double getGunHeat() {
        return tickEvent == null ? 0 : tickEvent.getBotState().getGunHeat();
    }

    public double getSpeed() {
        return tickEvent == null ? 0 : tickEvent.getBotState().getSpeed();
    }

    public void setTurnRate(double turnRate) {
        botIntent.setTurnRate(IntentValidator.validateTurnRate(turnRate, maxTurnRate));
        requested.turnRate = turnRate;
    }

    public void setGunTurnRate(double gunTurnRate) {
        botIntent.setGunTurnRate(IntentValidator.validateGunTurnRate(gunTurnRate, maxGunTurnRate));
        requested.gunTurnRate = gunTurnRate;
    }

    public void setRadarTurnRate(double radarTurnRate) {
        botIntent.setRadarTurnRate(IntentValidator.validateRadarTurnRate(radarTurnRate, maxRadarTurnRate));
        requested.radarTurnRate = radarTurnRate;
    }

    public void setTargetSpeed(double targetSpeed) {
        botIntent.setTargetSpeed(IntentValidator.validateTargetSpeed(targetSpeed, maxSpeed));
        requested.targetSpeed = targetSpeed;
    }

    /** Sets the intent to what the bot has asked for within the maximums it has now. */
    private void applyRequested() {
        var rates = requested;
        botIntent.setTargetSpeed(rates.targetSpeed == null ? null
                : IntentValidator.validateTargetSpeed(rates.targetSpeed, maxSpeed));
        botIntent.setTurnRate(rates.turnRate == null ? null
                : IntentValidator.validateTurnRate(rates.turnRate, maxTurnRate));
        botIntent.setGunTurnRate(rates.gunTurnRate == null ? null
                : IntentValidator.validateGunTurnRate(rates.gunTurnRate, maxGunTurnRate));
        botIntent.setRadarTurnRate(rates.radarTurnRate == null ? null
                : IntentValidator.validateRadarTurnRate(rates.radarTurnRate, maxRadarTurnRate));
    }

    public double getTurnRate() {
        if (botIntent.getTurnRate() != null) { // if the turn rate was modified during the turn
            return botIntent.getTurnRate();
        }
        return tickEvent == null ? 0 : tickEvent.getBotState().getTurnRate();
    }

    public double getGunTurnRate() {
        if (botIntent.getGunTurnRate() != null) { // if the turn rate was modified during the turn
            return clamp(botIntent.getGunTurnRate(), -MAX_GUN_TURN_RATE, MAX_GUN_TURN_RATE);
        }
        return tickEvent == null ? 0 : tickEvent.getBotState().getGunTurnRate();
    }

    public double getRadarTurnRate() {
        if (botIntent.getRadarTurnRate() != null) { // if the turn rate was modified during the turn
            return clamp(botIntent.getRadarTurnRate(), -MAX_RADAR_TURN_RATE, MAX_RADAR_TURN_RATE);
        }
        return tickEvent == null ? 0 : tickEvent.getBotState().getRadarTurnRate();
    }

    public double getMaxSpeed() {
        return maxSpeed;
    }

    public void setMaxSpeed(double maxSpeed) {
        this.maxSpeed = IntentValidator.validateMaxSpeed(maxSpeed);
        if (requested.targetSpeed != null) {
            setTargetSpeed(requested.targetSpeed);
        }
        if (stopResumeListener != null) {
            stopResumeListener.onMaxSpeedChanged();
        }
    }

    public double getMaxTurnRate() {
        return maxTurnRate;
    }

    public void setMaxTurnRate(double maxTurnRate) {
        this.maxTurnRate = IntentValidator.validateMaxTurnRate(maxTurnRate);
        if (requested.turnRate != null) {
            setTurnRate(requested.turnRate);
        }
    }

    public double getMaxGunTurnRate() {
        return maxGunTurnRate;
    }

    public void setMaxGunTurnRate(double maxGunTurnRate) {
        this.maxGunTurnRate = IntentValidator.validateMaxGunTurnRate(maxGunTurnRate);
        if (requested.gunTurnRate != null) {
            setGunTurnRate(requested.gunTurnRate);
        }
    }

    public double getMaxRadarTurnRate() {
        return maxRadarTurnRate;
    }

    public void setMaxRadarTurnRate(double maxRadarTurnRate) {
        this.maxRadarTurnRate = IntentValidator.validateMaxRadarTurnRate(maxRadarTurnRate);
        if (requested.radarTurnRate != null) {
            setRadarTurnRate(requested.radarTurnRate);
        }
    }

    double getNewTargetSpeed(double speed, double distance) {
        return IntentValidator.getNewTargetSpeed(speed, distance, maxSpeed);
    }

    double getDistanceTraveledUntilStop(double speed) {
        return IntentValidator.getDistanceTraveledUntilStop(speed, maxSpeed);
    }

    public boolean addCondition(Condition condition) {
        return conditions.add(condition);
    }

    public boolean removeCondition(Condition condition) {
        return conditions.remove(condition);
    }

    public void setStop(boolean overwrite) {
        if (!isStopped || overwrite) {
            isStopped = true;

            saved = requested;

            // First, so that a tick that arrives in the meantime ends with the new orders
            if (stopResumeListener != null) {
                stopResumeListener.onStop();
            }

            requested = Rates.standStill();
            applyRequested();
        }
    }

    public void setResume() {
        if (isStopped) {
            requested = saved;
            applyRequested();

            if (stopResumeListener != null) {
                stopResumeListener.onResume();
            }
            isStopped = false; // must be last step
        }
    }

    public boolean isStopped() {
        return isStopped;
    }

    public Set<Integer> getTeammateIds() {
        if (teammateIds == null) {
            throw new BotException(GAME_NOT_RUNNING_MSG);
        }
        return teammateIds;
    }

    void setTeammateIds(Set<Integer> teammateIds) {
        this.teammateIds = teammateIds;
    }

    public String getBotName(int botId) {
        if (botNames == null) {
            throw new BotException(GAME_NOT_RUNNING_MSG);
        }
        return botNames.get(botId);
    }

    void setBotNames(Map<Integer, String> botNames) {
        this.botNames = Map.copyOf(botNames);
    }

    public boolean isTeammate(int botId) {
        return getTeammateIds().stream().anyMatch(teammateId -> botId == teammateId);
    }

    public void broadcastTeamMessage(Object message) {
        sendTeamMessage(null, message);
    }

    public void sendTeamMessage(Integer teammateId, Object message) {
        IntentValidator.validateTeammateId(teammateId, getTeammateIds());
        IntentValidator.validateTeamMessage(message, botIntent.getTeamMessages().size());

        var json = message instanceof TeamMessageBatch
                ? TeamMessageBatchCodec.encode((TeamMessageBatch) message)
                : JsonConverter.toJson(message);
        IntentValidator.validateTeamMessageSize(json);

        var teamMessage = new TeamMessage();
        teamMessage.setMessageType(message instanceof TeamMessageBatch
                ? TeamMessageBatchCodec.MESSAGE_TYPE : message.getClass().getName());
        teamMessage.setReceiverId(teammateId);
        teamMessage.setMessage(json);

        var candidateMessages = new java.util.ArrayList<>(botIntent.getTeamMessages());
        candidateMessages.add(teamMessage);
        IntentValidator.validateLogicalTeamMessageCount(logicalTeamMessageCount(candidateMessages));
        IntentValidator.validateTeamMessagesSize(JsonConverter.toJson(candidateMessages));
        botIntent.getTeamMessages().add(teamMessage);
    }

    private static int logicalTeamMessageCount(Collection<TeamMessage> messages) {
        int count = 0;
        for (var message : messages) {
            count += TeamMessageBatchCodec.MESSAGE_TYPE.equals(message.getMessageType())
                    ? TeamMessageBatchCodec.decodeItems(message.getMessage()).size() : 1;
        }
        return count;
    }

    public Color getBodyColor() {
        return tickEvent == null ? null : tickEvent.getBotState().getBodyColor();
    }

    public Color getTurretColor() {
        return tickEvent == null ? null : tickEvent.getBotState().getTurretColor();
    }

    public Color getRadarColor() {
        return tickEvent == null ? null : tickEvent.getBotState().getRadarColor();
    }

    public Color getBulletColor() {
        return tickEvent == null ? null : tickEvent.getBotState().getBulletColor();
    }

    public Color getScanColor() {
        return tickEvent == null ? null : tickEvent.getBotState().getScanColor();
    }

    public Color getTracksColor() {
        return tickEvent == null ? null : tickEvent.getBotState().getTracksColor();
    }

    public Color getGunColor() {
        return tickEvent == null ? null : tickEvent.getBotState().getGunColor();
    }

    public void setBodyColor(Color color) {
        botIntent.setBodyColor(IntentValidator.colorToHex(color));
    }

    public void setTurretColor(Color color) {
        botIntent.setTurretColor(IntentValidator.colorToHex(color));
    }

    public void setRadarColor(Color color) {
        botIntent.setRadarColor(IntentValidator.colorToHex(color));
    }

    public void setBulletColor(Color color) {
        botIntent.setBulletColor(IntentValidator.colorToHex(color));
    }

    public void setScanColor(Color color) {
        botIntent.setScanColor(IntentValidator.colorToHex(color));
    }

    public void setTracksColor(Color color) {
        botIntent.setTracksColor(IntentValidator.colorToHex(color));
    }

    public void setGunColor(Color color) {
        botIntent.setGunColor(IntentValidator.colorToHex(color));
    }

    public IGraphics getGraphics() {
        return graphicsState.getGraphics();
    }

    public Collection<BulletState> getBulletStates() {
        return tickEvent == null ? Collections.emptySet() : tickEvent.getBulletStates();
    }

    private ServerHandshake getServerHandshake() {
        if (serverHandshake == null) {
            throw new BotException(NOT_CONNECTED_TO_SERVER_MSG);
        }
        return serverHandshake;
    }

    void setServerHandshake(ServerHandshake serverHandshake) {
        this.serverHandshake = serverHandshake;
    }

    private URI getServerUrlFromSetting() {
        String url = System.getProperty(SERVER_URL_PROPERTY_KEY);
        if (url == null) {
            url = EnvVars.getServerUrl();
        }
        if (url == null) {
            url = DEFAULT_SERVER_URL;
        }
        try {
            return new URI(url);
        } catch (URISyntaxException ex) {
            throw new BotException("Incorrect syntax for server URL: " + url + ". Default is: " + DEFAULT_SERVER_URL);
        }
    }

    private String getServerSecretFromSetting() {
        String secret = System.getProperty(SERVER_SECRET_PROPERTY_KEY);
        if (secret == null) {
            secret = EnvVars.getServerSecret();
        }
        return secret;
    }

    /** What the bot has asked for before its maximums limit it. A null means that it has not asked for anything. */
    private static final class Rates {
        Double targetSpeed;
        Double turnRate;
        Double gunTurnRate;
        Double radarTurnRate;

        static Rates standStill() {
            var rates = new Rates();
            rates.targetSpeed = 0d;
            rates.turnRate = 0d;
            rates.gunTurnRate = 0d;
            rates.radarTurnRate = 0d;
            return rates;
        }
    }
}

package test_utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.robocode.tankroyale.botapi.internal.json.JsonConverter;
import dev.robocode.tankroyale.schema.*;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static dev.robocode.tankroyale.schema.Message.Type.*;

public final class MockedServer {

    private static final ThreadLocal<MockedServer> currentServer = new ThreadLocal<>();

    public static final String SESSION_ID = "123abc";
    public static final String NAME = MockedServer.class.getSimpleName();
    public static final String VERSION = "1.0.0";
    public static final String VARIANT = "Tank Royale";
    public static final Set<String> GAME_TYPES = Set.of("melee", "classic", "1v1");
    public static final int MY_ID = 1;
    public static final String GAME_TYPE = "classic";
    public static final int ARENA_WIDTH = 800;
    public static final int ARENA_HEIGHT = 600;
    public static final int NUMBER_OF_ROUNDS = 10;
    public static final double GUN_COOLING_RATE = 0.1;
    public static final int MAX_INACTIVITY_TURNS = 450;
    public static final int TURN_TIMEOUT = 30_000;
    public static final int READY_TIMEOUT = 1_000_000;

    public static final int BOT_ENEMY_COUNT = 7;
    public static final double BOT_ENERGY = 99.7;
    public static final double BOT_X = 44.5;
    public static final double BOT_Y = 721.34;
    public static final double BOT_DIRECTION = 120.1;
    public static final double BOT_GUN_DIRECTION = 103.45;
    public static final double BOT_RADAR_DIRECTION = 253.3;
    public static final double BOT_RADAR_SWEEP = 13.5;
    public static final double BOT_SPEED = 8.0;
    public static final double BOT_TURN_RATE = 5.1;
    public static final double BOT_GUN_TURN_RATE = 18.9;
    public static final double BOT_RADAR_TURN_RATE = 34.1;
    public static final double BOT_GUN_HEAT = 7.6;

    private int turnNumber = 1;
    private double energy = BOT_ENERGY;
    private double speed = BOT_SPEED;
    private double gunHeat = BOT_GUN_HEAT;
    private double direction = BOT_DIRECTION;
    private double gunDirection = BOT_GUN_DIRECTION;
    private double radarDirection = BOT_RADAR_DIRECTION;

    private double speedIncrement;
    private double turnIncrement;
    private double gunTurnIncrement;
    private double radarTurnIncrement;
    private volatile Double gunTurnMade;
    private volatile Double radarTurnMade;

    private Double speedMinLimit;
    private Double speedMaxLimit;
    private Double directionMinLimit;
    private Double directionMaxLimit;
    private Double gunDirectionMinLimit;
    private Double gunDirectionMaxLimit;
    private Double radarDirectionMinLimit;
    private Double radarDirectionMaxLimit;

    private final int port;
    private final WebSocketServerImpl server;

    private final CountDownLatch startedLatch = new CountDownLatch(1);
    private final CountDownLatch openedLatch = new CountDownLatch(1);
    private final CountDownLatch botHandshakeLatch = new CountDownLatch(1);
    private final CountDownLatch gameStartedLatch = new CountDownLatch(1);
    private final CountDownLatch botReadyLatch = new CountDownLatch(1);
    private volatile CountDownLatch tickEventLatch = new CountDownLatch(1);
    private final Semaphore botIntentReady = new Semaphore(0);

    private final Semaphore botIntentContinue = new Semaphore(0);
    private volatile boolean holdTickEnabled = false;
    private CountDownLatch tickHoldLatch = new CountDownLatch(1);

    private volatile BotHandshake botHandshake;
    private volatile String botHandshakeJson;
    private volatile BotIntent botIntent;
    private volatile List<Integer> gameStartedTeammateIds = List.of();
    private volatile List<BotName> gameStartedBotNames = List.of();


    public MockedServer() {
        port = findAvailablePort();
        server = new WebSocketServerImpl(port);
        currentServer.set(this);
    }

    public static URI getServerUrl() {
        var server = currentServer.get();
        if (server == null) {
            throw new IllegalStateException("MockedServer has not been created for this test thread");
        }
        return server.getServerUri();
    }

    public URI getServerUri() {
        try {
            return new URI("ws://localhost:" + port);
        } catch (URISyntaxException ex) {
            throw new RuntimeException(ex);
        }
    }

    public int getPort() {
        return port;
    }

    public void start() {
        server.start();
        try {
            if (!startedLatch.await(5, TimeUnit.SECONDS)) {
                throw new RuntimeException("MockedServer failed to start within 5 seconds");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void stop() {
        try {
            // Release any thread blocked in awaitBotIntentContinueOrFail so the server
            // worker can exit cleanly instead of waiting for a WebSocket pong timeout.
            botIntentContinue.release();
            server.stop();
            Thread.sleep(100);
        } catch (InterruptedException e) {
            // Restore interrupt status and log a short message instead of printing a stack trace
            Thread.currentThread().interrupt();
            System.err.println("MockedServer.stop() was interrupted");
        }
    }

    public void setGameStartedNames(List<Integer> teammateIds, List<BotName> botNames) {
        gameStartedTeammateIds = List.copyOf(teammateIds);
        gameStartedBotNames = List.copyOf(botNames);
    }

    /** Starts a new game for all connected bots. Its first round starts when a bot is ready. */
    public void sendGameStarted() {
        for (WebSocket conn : server.getConnections()) {
            server.sendGameStartedForBot(conn);
        }
    }

    /** Sends a raw text message to all connected bots. */
    public void sendRaw(String text) {
        for (WebSocket conn : server.getConnections()) {
            conn.send(text);
        }
    }

    public void closeConnections() {
        for (WebSocket conn : server.getConnections()) {
            conn.close();
        }
    }

    /** Cuts off the connections to all connected bots, without a closing handshake. */
    public void cutOffConnections() {
        server.getConnections().forEach(conn -> conn.closeConnection(1006, "cut off"));
    }

    public void sendRawText(String text) {
        for (WebSocket conn : server.getConnections()) {
            conn.send(text);
        }
    }

    /**
     * Call before starting the bot to make the server hold tick 1 after sending ROUND_STARTED.
     * The tick is not sent until {@link #releaseTick()} is called.
     * Use this to inspect bot state (e.g. isRunning()) between ROUND_STARTED and tick 1.
     */
    public void holdTick() {
        holdTickEnabled = true;
    }

    /** Releases the held tick, allowing the server to send tick 1 to the bot. */
    public void releaseTick() {
        tickHoldLatch.countDown();
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setEnergy(double energy) {
        this.energy = energy;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setSpeed(double speed) {
        this.speed = speed;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setGunHeat(double gunHeat) {
        this.gunHeat = gunHeat;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setSpeedIncrement(double increment) {
        this.speedIncrement = increment;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setTurnIncrement(double increment) {
        this.turnIncrement = increment;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setGunTurnIncrement(double increment) {
        this.gunTurnIncrement = increment;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setRadarTurnIncrement(double increment) {
        this.radarTurnIncrement = increment;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setSpeedMinLimit(double minLimit) {
        this.speedMinLimit = minLimit;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setSpeedMaxLimit(double maxLimit) {
        this.speedMaxLimit = maxLimit;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setDirectionMinLimit(double minLimit) {
        this.directionMinLimit = minLimit;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setDirectionMaxLimit(double maxLimit) {
        this.directionMaxLimit = maxLimit;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setGunDirectionMinLimit(double minLimit) {
        this.gunDirectionMinLimit = minLimit;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setGunDirectionMaxLimit(double maxLimit) {
        this.gunDirectionMaxLimit = maxLimit;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setRadarDirectionMinLimit(double minLimit) {
        this.radarDirectionMinLimit = minLimit;
    }

    /**
     * @deprecated This method is deprecated and marked for removal in a future refactor.
     */
    @Deprecated
    public void setRadarDirectionMaxLimit(double maxLimit) {
        this.radarDirectionMaxLimit = maxLimit;
    }

    /**
     * Reset the intent-capture gate by draining all stale semaphore permits.
     *
     * <p>Must be called before each intent-capture cycle to ensure the test
     * captures a fresh intent rather than a stale one from a previous cycle.
     * Drains both the "continue" gate (which controls when the handler parses
     * the intent) and the "ready" signal (which tells the test the intent is available).
     *
     * @see #continueBotIntent()
     * @see #awaitBotIntent(int)
     */
    public void resetBotIntentLatch() {
        botIntentReady.drainPermits();
        botIntentContinue.drainPermits();
    }

    public boolean awaitConnection(int milliSeconds) {
        try {
            return openedLatch.await(milliSeconds, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            System.err.println("awaitConnection() was interrupted");
        }
        return false;
    }

    public boolean awaitBotHandshake(int milliSeconds) {
        try {
            return botHandshakeLatch.await(milliSeconds, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            System.err.println("awaitBotHandshake() was interrupted");
        }
        return false;
    }

    public boolean awaitGameStarted(int milliSeconds) {
        try {
            return gameStartedLatch.await(milliSeconds, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            System.err.println("awaitGameStarted() was interrupted");
        }
        return false;
    }

    public boolean awaitTick(int milliSeconds) {
        try {
            return tickEventLatch.await(milliSeconds, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            System.err.println("awaitTickEvent() was interrupted");
        }
        return false;
    }

    public boolean awaitBotReadyMessage(int milliSeconds) {
        try {
            return botReadyLatch.await(milliSeconds, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            System.err.println("awaitBotReadyMessage() was interrupted");
        }
        return false;
    }

    /**
     * Wait for the bot to send its intent and for the handler to finish processing it.
     *
     * <p>This blocks until the handler has parsed the intent JSON and released
     * the "ready" signal, or until the timeout expires. After this method returns
     * {@code true}, the captured intent is available via {@link #getBotIntent()}.
     *
     * <p><strong>Prerequisite:</strong> {@link #continueBotIntent()} must have been
     * called first, or the handler will never reach the point where it releases
     * the ready signal.
     *
     * @param milliSeconds timeout in milliseconds
     * @return {@code true} if the intent was captured, {@code false} if timeout
     * @see #continueBotIntent()
     * @see #resetBotIntentLatch()
     */
    public boolean awaitBotIntent(int milliSeconds) {
        try {
            return botIntentReady.tryAcquire(milliSeconds, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            System.err.println("awaitBotIntent() was interrupted");
        }
        return false;
    }

    /**
     * Release the intent-capture gate, allowing the MockedServer handler to proceed.
     *
     * <p>The handler's {@code handleBotIntent()} method blocks on the
     * {@code botIntentContinue} semaphore BEFORE parsing the intent JSON.
     * Calling this method releases that gate, allowing the handler to:
     * <ol>
     *   <li>Parse the bot intent JSON</li>
     *   <li>Store the intent (readable via {@link #getBotIntent()})</li>
     *   <li>Release the "ready" signal (unblocking {@link #awaitBotIntent(int)})</li>
     *   <li>Send the next tick event to the bot</li>
     * </ol>
     *
     * <p><strong>If this method is never called, the handler blocks forever,
     * the bot thread blocks in {@code waitForNextTurn()}, and the test hangs.</strong>
     *
     * @see #resetBotIntentLatch()
     * @see #awaitBotIntent(int)
     */
    public void continueBotIntent() {
        botIntentContinue.release();
    }

    public BotHandshake getBotHandshake() {
        return botHandshake;
    }

    public String getBotHandshakeJson() {
        return botHandshakeJson;
    }

    public BotIntent getBotIntent() {
        return botIntent;
    }

    /**
     * Waits for the bot to be connected, handshaked, have received game-started and a tick event.
     * This is a convenience wrapper that chains awaitBotHandshake -> awaitGameStarted -> awaitTick.
     */
    public boolean awaitBotReady(int milliSeconds) {
        long start = System.currentTimeMillis();
        if (!awaitBotHandshake(milliSeconds)) {
            System.err.println("awaitBotReady: awaitBotHandshake timed out");
            return false;
        }
        long elapsed = (int) (System.currentTimeMillis() - start);
        int remaining = (int) Math.max(0, milliSeconds - elapsed);
        if (!awaitGameStarted(remaining)) {
            System.err.println("awaitBotReady: awaitGameStarted timed out");
            return false;
        }
        elapsed = (int) (System.currentTimeMillis() - start);
        remaining = (int) Math.max(0, milliSeconds - elapsed);

        // To avoid races with BOT_READY from the bot, proactively send a tick to all connected bots
        // using the current server state and wait for that tick to be observed.
        tickEventLatch = new CountDownLatch(1);
        var conns = server.getConnections();
        for (WebSocket conn : conns) {
            sendTickEventForBotToConn(conn, turnNumber++);
        }
        // signal that a tick was sent
        tickEventLatch.countDown();

        if (!awaitTick(remaining)) {
            System.err.println("awaitBotReady: awaitTick timed out");
            return false;
        }
        return true;
    }

    private volatile Event nextTickEvent;

    /** Sends the event with the next tick only. */
    public void setNextTickEvent(Event event) {
        nextTickEvent = event;
    }

    /**
     * Sets how much of the requested gun and radar turn the next ticks tell was made. As from an old server, the ticks do
     * not tell it until this is called.
     */
    public void setTurnMade(double gunTurnMade, double radarTurnMade) {
        this.gunTurnMade = gunTurnMade;
        this.radarTurnMade = radarTurnMade;
    }

    /**
     * Update the internal bot state with non-null parameters WITHOUT sending a tick.
     * This is useful for setting initial state before the bot starts running.
     * Unlike setBotStateAndAwaitTick, this does not require connections to be established.
     *
     * @param energy bot energy (nullable)
     * @param gunHeat gun heat value (nullable)
     * @param speed bot speed (nullable)
     * @param direction bot direction (nullable)
     * @param gunDirection gun direction (nullable)
     * @param radarDirection radar direction (nullable)
     */
    public synchronized void setInitialBotState(Double energy, Double gunHeat, Double speed,
                                                Double direction, Double gunDirection, Double radarDirection) {
        if (energy != null) this.energy = energy;
        if (gunHeat != null) this.gunHeat = gunHeat;
        if (speed != null) this.speed = speed;
        if (direction != null) this.direction = direction;
        if (gunDirection != null) this.gunDirection = gunDirection;
        if (radarDirection != null) this.radarDirection = radarDirection;
    }

    /**
     * Update the internal bot state with non-null parameters, send a tick to connected bots and
     * await that tick to be observed by test helpers. Returns true if tick was observed within the
     * default timeout (1000 ms).
     */
    public synchronized boolean setBotStateAndAwaitTick(Double energy, Double gunHeat, Double speed,
                                                        Double direction, Double gunDirection, Double radarDirection) {
        if (energy != null) this.energy = energy;
        if (gunHeat != null) this.gunHeat = gunHeat;
        if (speed != null) this.speed = speed;
        if (direction != null) this.direction = direction;
        if (gunDirection != null) this.gunDirection = gunDirection;
        if (radarDirection != null) this.radarDirection = radarDirection;

        // reset latch so awaitTick will wait for the manual tick
        tickEventLatch = new CountDownLatch(1);

        // send tick to all connections
        for (WebSocket conn : server.getConnections()) {
            sendTickEventForBotToConn(conn, turnNumber++);
        }

        // signal that a tick was sent
        tickEventLatch.countDown();
        return awaitTick(1000);
    }

    // Primitive overload for convenience (accepts primitives and delegates to boxed variant)
    public boolean awaitBotReady(Integer milliSeconds) {
        if (milliSeconds == null) return awaitBotReady(0);
        return awaitBotReady((int) milliSeconds);
    }

    public void setInitialBotState(double energy, double gunHeat, Double speed,
                                   Double direction, Double gunDirection, Double radarDirection) {
        Double gunHeatBoxed = Double.isNaN(gunHeat) ? null : gunHeat;
        setInitialBotState(Double.valueOf(energy), gunHeatBoxed, speed, direction, gunDirection, radarDirection);
    }

    public void setInitialBotState(double energy, double gunHeat, double speed,
                                   double direction, double gunDirection, double radarDirection) {
        setInitialBotState(Double.valueOf(energy), Double.valueOf(gunHeat), Double.valueOf(speed),
                          Double.valueOf(direction), Double.valueOf(gunDirection), Double.valueOf(radarDirection));
    }

    public boolean setBotStateAndAwaitTick(double energy, double gunHeat, Double speed,
                                           Double direction, Double gunDirection, Double radarDirection) {
        Double gunHeatBoxed = Double.isNaN(gunHeat) ? null : gunHeat; // autobox primitive to Double when needed
        return setBotStateAndAwaitTick(Double.valueOf(energy), gunHeatBoxed, speed, direction, gunDirection, radarDirection);
    }

    public boolean setBotStateAndAwaitTick(double energy, double gunHeat, double speed,
                                           double direction, double gunDirection, double radarDirection) {
        return setBotStateAndAwaitTick(Double.valueOf(energy), Double.valueOf(gunHeat), Double.valueOf(speed), Double.valueOf(direction), Double.valueOf(gunDirection), Double.valueOf(radarDirection));
    }

    public Double getEnergy() {
        return energy;
    }

    public Double getGunHeat() {
        return gunHeat;
    }

    private static int findAvailablePort() {
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (java.io.IOException e) {
            return 7913; // fallback to default port
        }
    }

    /**
     * Construct and send a tick event for a connection using the current internal state.
     * This is used by both the WebSocket server message handling and manual triggers.
     */
    private void sendTickEventForBotToConn(WebSocket conn, int turnNumber) {
        var tickEvent = buildTickEventForBot(turnNumber);

        // Serialize using a fresh Gson without Event runtime type adapter to avoid interference
        Gson gson = new GsonBuilder().serializeSpecialFloatingPointValues().create();
        String json = gson.toJson(tickEvent);
        conn.send(json);
    }

    // Build a TickEventForBot from the current internal state. Separated for clarity and easier testing.
    private TickEventForBot buildTickEventForBot(int turnNumber) {
        var tickEvent = new TickEventForBot();
        tickEvent.setType(TICK_EVENT_FOR_BOT);
        tickEvent.setRoundNumber(1);
        tickEvent.setTurnNumber(turnNumber);
        tickEvent.setGunTurnMade(gunTurnMade);
        tickEvent.setRadarTurnMade(radarTurnMade);

        var state = new BotState();
        state.setEnergy(energy);
        state.setX(BOT_X);
        state.setY(BOT_Y);
        state.setDirection(direction);
        state.setGunDirection(gunDirection);
        state.setRadarDirection(radarDirection);
        state.setRadarSweep(BOT_RADAR_SWEEP);
        state.setSpeed(speed);
        state.setTurnRate(BOT_TURN_RATE);
        state.setGunTurnRate(BOT_GUN_TURN_RATE);
        state.setRadarTurnRate(BOT_RADAR_TURN_RATE);
        state.setGunHeat(gunHeat);
        state.setEnemyCount(BOT_ENEMY_COUNT);
        tickEvent.setBotState(state);

        // Apply any pending bot intent adjustments and optionally add events
        applyBotIntentToStateAndEvents(tickEvent, state);

        var bulletState1 = createBulletState(1);
        var bulletState2 = createBulletState(2);
        tickEvent.setBulletStates(List.of(bulletState1, bulletState2));

        // No other events than those a test asks for, to avoid runtime type adapter conflicts in tests
        var event = nextTickEvent;
        nextTickEvent = null;
        tickEvent.setEvents(event == null ? List.of() : List.of(event));

        return tickEvent;
    }

    // Apply effects from the last received BotIntent to the given BotState and the tick events.
    private void applyBotIntentToStateAndEvents(TickEventForBot tickEvent, BotState state) {
        if (botIntent == null) {
            return;
        }

        if (botIntent.getTurnRate() != null) {
            state.setTurnRate(botIntent.getTurnRate());
        }
        if (botIntent.getGunTurnRate() != null) {
            state.setGunTurnRate(botIntent.getGunTurnRate());
        }
        if (botIntent.getRadarTurnRate() != null) {
            state.setRadarTurnRate(botIntent.getRadarTurnRate());
        }

        if (botIntent.getFirepower() != null) {
            var bulletEvent = new BulletFiredEvent();
            bulletEvent.setType(BULLET_FIRED_EVENT);
            bulletEvent.setBullet(createBulletState(99));
            // Preserve original behavior: add to events list (tests later overwrite events to empty list)
            tickEvent.getEvents().add(bulletEvent);
        }
    }


    private BulletState createBulletState(int id) {
        var bulletState = new BulletState();
        bulletState.setBulletId(id);
        bulletState.setX(0.0);
        bulletState.setY(0.0);
        bulletState.setOwnerId(0);
        bulletState.setDirection(0.0);
        bulletState.setPower(0.0);
        return bulletState;
    }

    private class WebSocketServerImpl extends WebSocketServer {

        public WebSocketServerImpl(int port) {
            super(new InetSocketAddress(port));
            setReuseAddr(true);
        }

        @Override
        public void onStart() {
            startedLatch.countDown();
        }

        @Override
        public void onOpen(WebSocket conn, ClientHandshake handshake) {
            sendServerHandshake(conn);
            openedLatch.countDown();
        }

        @Override
        public void onClose(WebSocket conn, int code, String reason, boolean remote) {
            System.out.println("[DBG-SERVER] onClose code=" + code + " reason=" + reason + " remote=" + remote);
            if (!remote) {
                new RuntimeException("[DBG-SERVER] local close initiated here").printStackTrace(System.out);
            }
        }

        @Override
        public void onMessage(WebSocket conn, String text) {
            var message = JsonConverter.fromJson(text, Message.class);
            switch (message.getType()) {
                case BOT_HANDSHAKE:
                    handleBotHandshake(conn, text);
                    break;

                case BOT_READY:
                    handleBotReady(conn);
                    break;

                case BOT_INTENT:
                    handleBotIntent(conn, text);
                    break;

                default:
                    // Unknown/unsupported message types are ignored by the mocked server
                    break;
            }
        }

        @Override
        public void onError(WebSocket conn, Exception ex) {
            System.out.println("[DBG-SERVER] onError: " + ex);
            ex.printStackTrace(System.out);
            // Do NOT throw here — throwing from onError crashes the WebSocket server thread,
            // which causes server.stop() to hang indefinitely and triggers @Timeout failures.
        }

        private void sendServerHandshake(WebSocket conn) {
            var serverHandshake = new ServerHandshake();
            serverHandshake.setType(SERVER_HANDSHAKE);
            serverHandshake.setSessionId(SESSION_ID);
            serverHandshake.setName(NAME);
            serverHandshake.setVersion(VERSION);
            serverHandshake.setVariant(VARIANT);
            serverHandshake.setBehaviorVersion(1);
            serverHandshake.setGameTypes(GAME_TYPES);
            serverHandshake.setGameSetup(null);
            send(conn, serverHandshake);
        }

    private void sendGameStartedForBot(WebSocket conn) {
            var gameStarted = new GameStartedEventForBot();
            gameStarted.setType(GAME_STARTED_EVENT_FOR_BOT);
            gameStarted.setMyId(MY_ID);
            gameStarted.setTeammateIds(gameStartedTeammateIds);
            gameStarted.setBotNames(gameStartedBotNames);

            var gameSetup = new GameSetup();
            gameSetup.setGameType(GAME_TYPE);
            gameSetup.setArenaWidth(ARENA_WIDTH);
            gameSetup.setArenaHeight(ARENA_HEIGHT);
            gameSetup.setNumberOfRounds(NUMBER_OF_ROUNDS);
            gameSetup.setGunCoolingRate(GUN_COOLING_RATE);
            gameSetup.setMaxInactivityTurns(MAX_INACTIVITY_TURNS);
            gameSetup.setTurnTimeout(TURN_TIMEOUT);
            gameSetup.setReadyTimeout(READY_TIMEOUT);
            gameStarted.setGameSetup(gameSetup);

            // Ensure a fresh tick latch for the initial BOT_READY tick
            tickEventLatch = new CountDownLatch(1);

            // Delegate to outer helper explicitly to avoid shadowing
            send(conn, gameStarted);
        }

        private void sendRoundStarted(WebSocket conn) {
            var roundStarted = new RoundStartedEvent();
            roundStarted.setType(ROUND_STARTED_EVENT);
            roundStarted.setRoundNumber(1);
            send(conn, roundStarted);
        }

        // Handler implementations extracted for clarity and testability
        private void handleBotHandshake(WebSocket conn, String text) {
            System.out.println("BOT_HANDSHAKE");

            botHandshakeJson = text;
            botHandshake = JsonConverter.fromJson(text, BotHandshake.class);
            botHandshakeLatch.countDown();

            sendGameStartedForBot(conn);
            gameStartedLatch.countDown();
        }

        private void handleBotReady(WebSocket conn) {
            System.out.println("BOT_READY");

            botReadyLatch.countDown();
            sendRoundStarted(conn);

            if (holdTickEnabled) {
                try {
                    tickHoldLatch.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }

            sendTickEventForBotToConn(conn, turnNumber++);
            tickEventLatch.countDown();
        }

        private void handleBotIntent(WebSocket conn, String text) {
            System.out.println("BOT_INTENT");

            if (isIntentRejectedByLimits()) {
                return;
            }

            awaitBotIntentContinueOrFail();

            // Parse the intent and assign to volatile field (ensures visibility)
            botIntent = JsonConverter.fromJson(text, BotIntent.class);

            // Release permit AFTER intent is fully parsed and assigned
            // The volatile write to botIntent happens-before this release,
            // ensuring test threads see the parsed intent when permit is acquired
            botIntentReady.release();

            sendTickEventForBotToConn(conn, turnNumber++);
            tickEventLatch.countDown();

            // Update internal state increments after processing the intent
            speed += speedIncrement;
            direction += turnIncrement;
            gunDirection += gunTurnIncrement;
            radarDirection += radarTurnIncrement;
        }

        private boolean isIntentRejectedByLimits() {
            return (speedMinLimit != null && speed < speedMinLimit) ||
                    (speedMaxLimit != null && speed > speedMaxLimit) ||
                    (directionMinLimit != null && direction < directionMinLimit) ||
                    (directionMaxLimit != null && direction > directionMaxLimit) ||
                    (gunDirectionMinLimit != null && gunDirection < gunDirectionMinLimit) ||
                    (gunDirectionMaxLimit != null && gunDirection > gunDirectionMaxLimit) ||
                    (radarDirectionMinLimit != null && radarDirection < radarDirectionMinLimit) ||
                    (radarDirectionMaxLimit != null && radarDirection > radarDirectionMaxLimit);
        }

        private void awaitBotIntentContinueOrFail() {
            try {
                botIntentContinue.acquire();
            } catch (InterruptedException e) {
                // Restore interrupt status and surface as runtime exception to preserve previous behaviour
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
        }

        /**
         * Serialize an event object to JSON and send it to the given WebSocket connection.
         */
        private void send(WebSocket conn, Object event) {
            Gson gson = new GsonBuilder().serializeSpecialFloatingPointValues().create();
            String json = gson.toJson(event);
            conn.send(json);
        }
    }
}

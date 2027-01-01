package dev.robocode.tankroyale.runner

import dev.robocode.tankroyale.client.model.BotAddress
import dev.robocode.tankroyale.client.model.GameSetup
import dev.robocode.tankroyale.common.recording.GameRecorder
import dev.robocode.tankroyale.intent.IntentDiagnosticsProxy
import dev.robocode.tankroyale.intent.IntentStore
import dev.robocode.tankroyale.runner.internal.BotMatcher
import dev.robocode.tankroyale.runner.internal.BooterManager
import dev.robocode.tankroyale.runner.internal.ServerConnection
import dev.robocode.tankroyale.runner.internal.ServerManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Consumer
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Entry point for running Tank Royale battles programmatically.
 *
 * Create an instance using the [create] factory function, then call [runBattle] to execute a
 * battle. The runner is [AutoCloseable] and should be used with Kotlin `use {}` or Java
 * try-with-resources to release the embedded server and bot processes.
 *
 * **Kotlin:**
 * ```kotlin
 * BattleRunner.create { embeddedServer() }.use { runner ->
 *     val results = runner.runBattle(
 *         setup = BattleSetup.classic { numberOfRounds = 5 },
 *         bots  = listOf(BotEntry.of("/path/to/MyBot"), BotEntry.of("/path/to/EnemyBot"))
 *     )
 *     println("Winner: ${results.results.first().name}")
 * }
 * ```
 *
 * **Java:**
 * ```java
 * try (var runner = BattleRunner.create(b -> b.embeddedServer())) {
 *     var results = runner.runBattle(
 *         BattleSetup.classic(s -> s.setNumberOfRounds(5)),
 *         List.of(BotEntry.of("/path/to/MyBot"), BotEntry.of("/path/to/EnemyBot"))
 *     );
 *     System.out.println("Winner: " + results.getResults().get(0).getName());
 * }
 * ```
 */
class BattleRunner private constructor(
    val config: Config,
    private val turnTimingDiagnosticsEnabled: Boolean = false,
    private val turnTimingDiagnosticsTps: Int = 30,
    private val bootProgressListener: Consumer<BootProgress>? = null,
    private val initialPositionsEnabled: Boolean = false,
) : AutoCloseable {

    private val logger = Logger.getLogger(BattleRunner::class.java.name)

    internal val serverManager = ServerManager(
        config.serverMode,
        config.captureServerOutput,
        turnTimingDiagnosticsEnabled,
        turnTimingDiagnosticsTps,
        initialPositionsEnabled,
    )
    internal var connection: ServerConnection? = null
    internal var booterManager: BooterManager? = null
    internal var intentProxy: IntentDiagnosticsProxy? = null
    private var gameRecorder: GameRecorder? = null

    private val battleInProgress = AtomicBoolean(false)
    private val startCancelled = AtomicBoolean(false)

    /** The address of the server the battles run on. For an embedded server it is known once the first battle has been asked for. */
    val serverUrl: String
        get() = serverManager.serverUrl

    /** The secret a controller or an observer needs to connect to the server of this runner. */
    val controllerSecret: String
        get() = serverManager.controllerSecret

    /** True while the booter that started the bots of the current battle runs. */
    val isLauncherRunning: Boolean
        get() = booterManager?.isRunning == true

    /**
     * Gives up a start that waits for its bots to connect: [startBattleAsync] then throws a [BattleException] with
     * [BattleException.cancelled] set, and the bots it started are stopped. Does nothing when no start is waiting.
     */
    fun cancelStart() {
        startCancelled.set(true)
    }

    /**
     * Stops the bot processes of the current battle directly. The booter stops them when a battle is closed; this is
     * for when the booter itself has ended and left them running.
     */
    fun stopLaunchedBots() {
        booterManager?.stopKnownBots()
    }
    private val closed = AtomicBoolean(false)
    private val shutdownHook = Thread(::close, "BattleRunner-ShutdownHook")

    init {
        Runtime.getRuntime().addShutdownHook(shutdownHook)
    }

    /**
     * Returns the intent diagnostics store for querying captured bot intents.
     * Only available when intent diagnostics are enabled via [Builder.enableIntentDiagnostics].
     *
     * @return the intent store, or `null` if diagnostics are disabled
     */
    val intentDiagnostics: IntentStore?
        get() = intentProxy?.store

    // -------------------------------------------------------------------------------------
    // 8.1 — Synchronous battle
    // -------------------------------------------------------------------------------------

    /**
     * Starts a battle, blocks until all rounds complete, and returns structured results.
     *
     * @param setup battle configuration (game type, arena size, number of rounds, etc.)
     * @param bots bots that participate in this battle
     * @return per-bot scores and rankings
     * @throws BattleException if the battle fails to start or cannot complete
     */
    fun runBattle(setup: BattleSetup, bots: List<BotEntry>): BattleResults {
        val handle = startBattleAsync(setup, bots)
        return handle.use { handle ->
            handle.awaitResults()
        }
    }

    // -------------------------------------------------------------------------------------
    // 8.2 — Async battle
    // -------------------------------------------------------------------------------------

    /**
     * Calls the runner's boot progress listener, if it has one, with every progress [event] of a battle's start. A
     * listener that throws never stops the battle, which it only watches.
     */
    internal fun attachBootListener(event: dev.robocode.tankroyale.common.event.Event<BootProgress>) {
        val listener = bootProgressListener ?: return
        event.on(this) { progress ->
            try {
                listener.accept(progress)
            } catch (e: Exception) {
                logger.log(Level.WARNING, "A boot progress listener failed", e)
            }
        }
    }

    /**
     * Starts a battle asynchronously and returns a [BattleHandle] for event observation
     * and battle control.
     *
     * The caller is responsible for monitoring [BattleHandle.onGameEnded] or calling
     * [BattleHandle.awaitResults] to detect completion. The handle must be [closed][BattleHandle.close]
     * when done to release bot processes and allow subsequent battles.
     *
     * @param setup battle configuration (game type, arena size, number of rounds, etc.)
     * @param bots bots that participate in this battle
     * @return a handle for observing events and controlling the battle
     * @throws BattleException if the battle fails to start
     */
    fun startBattleAsync(setup: BattleSetup, bots: List<BotEntry>): BattleHandle {
        logger.info("Starting battle: rounds=${setup.numberOfRounds}, bots=${bots.size}")

        check(!initialPositionsEnabled || config.serverMode is ServerMode.Embedded) {
            "Initial positions require an embedded server. Start an external server with --enable-initial-position instead."
        }
        check(battleInProgress.compareAndSet(false, true)) {
            "A battle is already in progress"
        }
        check(!closed.get()) { "BattleRunner has been closed" }
        startCancelled.set(false)
        check(!turnTimingDiagnosticsEnabled || config.serverMode is ServerMode.Embedded) {
            "Turn timing diagnostics require an embedded server"
        }

        var handle: BattleHandle? = null

        try {
            // Validate inputs (8.5)
            bots.forEach { BooterManager.validateBotDir(it.path) }
            val identitiesByEntry = bots.map { BooterManager.readBotIdentities(it.path) }
            validateParticipantCount(setup, identitiesByEntry)
            val expectedIdentities = identitiesByEntry.flatten()

            // 1. Ensure server is running
            logger.fine("Ensuring server is started...")
            serverManager.ensureStarted()

            // Start intent diagnostics proxy if enabled
            if (config.intentDiagnosticsEnabled && intentProxy == null) {
                logger.info("Starting intent diagnostics proxy...")
                val proxy = IntentDiagnosticsProxy(serverManager.serverUrl)
                proxy.start()
                intentProxy = proxy
            }

            // Ensure Observer + Controller WebSocket connections (8.3: reuse across battles)
            logger.fine("Connecting to server at ${serverManager.serverUrl}...")
            ensureConnected()
            val conn = connection!!
            config.requiredBehaviorVersion?.let(conn::requireBehaviorVersion)

            // Capture pre-existing bots (for external server mode)
            val preExistingBots = conn.latestBotList.get().map { it.botAddress }.toSet()

            // Create handle BEFORE starting game to capture GameEndedEvent
            handle = BattleHandle(conn) {
                logger.info("Battle finished, cleaning up...")
                booterManager?.close()
                booterManager = null
                battleInProgress.set(false)
            }

            attachBootListener(handle.onBootProgress)

            // 2. Boot bots
            val botUrl = if (config.intentDiagnosticsEnabled) intentProxy!!.proxyUrl else serverManager.serverUrl
            logger.info("Booting bots...")
            booterManager = BooterManager(
                botUrl,
                serverManager.botSecret,
                config.captureServerOutput,
                turnTimingDiagnosticsEnabled,
            )
            booterManager!!.boot(bots.map { it.path })

            // Wait for bots to connect (detected via BotListUpdate)
            logger.fine("Waiting for bots to connect...")
            // A bot without a bot file has no identity, so it is counted beside those that have one.
            val expectedConnections = expectedIdentities.size + identitiesByEntry.count { it.isEmpty() }
            val ourBotAddresses = waitForBots(conn, preExistingBots, expectedIdentities, expectedConnections, handle.onBootProgress)

            // 3. Start game
            logger.info("Starting game...")
            conn.startBattle(toClientGameSetup(setup), ourBotAddresses)

            // 4. Wait for game started or aborted (8.5)
            logger.fine("Waiting for game to start...")
            waitForGameStarted(conn)

            // The server keeps the speed it was started with, or that an earlier battle was given, so each battle is
            // given its own. The timing diagnostics choose the speed themselves. A server somebody else runs keeps its
            // speed unless the setup asks for one.
            val ownsServer = config.serverMode is ServerMode.Embedded
            if (!turnTimingDiagnosticsEnabled && (ownsServer || setup.defaultTurnsPerSecond != -1)) {
                conn.changeTps(setup.defaultTurnsPerSecond)
            }

            logger.info("Battle started successfully")
            return handle

        } catch (e: Exception) {
            logger.log(Level.SEVERE, "Failed to start battle", e)
            handle?.close() ?: run {
                booterManager?.close()
                booterManager = null
                battleInProgress.set(false)
            }
            if (e is BattleException) throw e
            throw BattleException("Failed to start battle: ${e.message}", e)
        }
    }

    // -------------------------------------------------------------------------------------
    // 8.4 — Graceful shutdown
    // -------------------------------------------------------------------------------------

    /** Terminates all managed resources (bot processes, intent proxy, WebSocket connections, embedded server). */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return

        // Stop battle if in progress
        connection?.let { if (it.isConnected) it.stopBattle() }

        booterManager?.close()
        booterManager = null
        gameRecorder?.close()
        gameRecorder = null
        intentProxy?.close()
        intentProxy = null
        connection?.close()
        connection = null
        serverManager.close()

        try {
            Runtime.getRuntime().removeShutdownHook(shutdownHook)
        } catch (_: IllegalStateException) {
            // JVM already shutting down — shutdown hook is executing
        }
    }

    // -------------------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------------------

    /** Creates or reuses a ServerConnection. (8.3: reuse across battles) */
    private fun ensureConnected() {
        connection?.let { if (it.isConnected) return }
        connection?.close()
        val conn = ServerConnection(serverManager.serverUrl, serverManager.controllerSecret)
        conn.connect()

        // Subscribe to raw observer messages for recording (9.3)
        if (config.recordingPath != null) {
            conn.onRawObserverMessage.on(this) { message -> handleRecordingMessage(message) }
        }

        connection = conn
    }

    // -------------------------------------------------------------------------------------
    // Recording (9.3)
    // -------------------------------------------------------------------------------------

    /** Handles raw observer messages for battle recording. */
    private fun handleRecordingMessage(message: String) {
        val type = extractMessageType(message) ?: return

        if (type in GameRecorder.START_RECORDING_TYPES) {
            gameRecorder?.close()
            gameRecorder = GameRecorder(config.recordingPath?.toString())
        }

        if (type in GameRecorder.RECORDABLE_EVENT_TYPES) {
            gameRecorder?.record(message)
        }

        if (type in GameRecorder.END_RECORDING_TYPES) {
            gameRecorder?.close()
            gameRecorder = null
        }
    }

    private fun extractMessageType(message: String): String? {
        return try {
            Json.parseToJsonElement(message).jsonObject["type"]?.jsonPrimitive?.content
        } catch (_: Exception) {
            null
        }
    }

    /** Waits for the expected bot identities to appear in BotListUpdate. */
    internal fun waitForBots(
        conn: ServerConnection,
        preExistingBots: Set<BotAddress>,
        expectedIdentities: List<BotIdentity>,
        expectedBotCount: Int = expectedIdentities.size,
        bootProgressEvent: dev.robocode.tankroyale.common.event.Event<BootProgress>? = null,
        /** The folders of the bot processes that ended by themselves, which end the wait for a bot that had not connected. */
        exitedDirs: () -> List<String> = { booterManager?.exitedDirs.orEmpty() },
        onSubscribed: () -> Unit = {},
    ): List<BotAddress> {
        val timeoutMs = config.botConnectTimeoutMs
        val startMs = System.currentTimeMillis()
        val matcher = BotMatcher(expectedIdentities, preExistingBots, expectedBotCount)
        val botsReadyLatch = CountDownLatch(1)
        var latestResult = matcher.update(conn.latestBotList.get().toSet())
        val botOwner = Any()

        fun fireProgress(result: BotMatcher.MatchResult) {
            bootProgressEvent?.invoke(
                BootProgress(
                    expected = matcher.expectedMultiset,
                    connected = result.connected,
                    pending = result.pending,
                    elapsedMs = System.currentTimeMillis() - startMs,
                    timeoutMs = timeoutMs,
                )
            )
        }

        conn.onBotListUpdate.on(botOwner) { update ->
            latestResult = matcher.update(update.bots.toSet())
            fireProgress(latestResult)
            if (latestResult.isComplete) {
                botsReadyLatch.countDown()
            }
        }
        onSubscribed()

        try {
            // Check if bots already appeared before we subscribed
            if (latestResult.isComplete) {
                fireProgress(latestResult)
                return latestResult.matched.toList()
            }
            // Poll every 500ms to fire periodic progress events
            val pollMs = 500L
            var remaining = timeoutMs
            val exitedIdentities = HashMap<String, List<BotIdentity>>()
            while (remaining > 0) {
                val waited = pollMs.coerceAtMost(remaining)
                if (botsReadyLatch.await(waited, TimeUnit.MILLISECONDS)) {
                    return latestResult.matched.toList()
                }
                remaining -= waited
                fireProgress(latestResult)
                if (startCancelled.get()) throw BattleException("The start of the battle was cancelled", cancelled = true)
                // A bot whose process ended before it connected never will: the battle ends now instead of at the limit.
                val ended = exitedDirs()
                    .flatMap { dir -> exitedIdentities.getOrPut(dir) { runCatching { BooterManager.readBotIdentities(java.nio.file.Path.of(dir)) }.getOrDefault(emptyList()) } }
                    .filter { (latestResult.pending[it] ?: 0) > 0 }
                    .distinct()
                if (ended.isNotEmpty()) {
                    throw BattleException(
                        "Bot ended before it connected: [${ended.joinToString(", ")}]",
                        notConnected = ended,
                        errorOutput = booterManager?.errorLines.orEmpty(),
                    )
                }
            }
            val totalExpected = matcher.expectedMultiset.values.sum()
            val totalConnected = latestResult.connected.values.sum()
            val pendingDesc = latestResult.pending.entries
                .joinToString(", ") { (id, count) ->
                    if (count > 1) "$id (×$count)" else "$id"
                }
            throw BattleException(
                "Bot connect timeout (${timeoutMs}ms): connected $totalConnected of $totalExpected. Pending: [$pendingDesc]",
                notConnected = latestResult.pending.keys.toList(),
                errorOutput = booterManager?.errorLines.orEmpty(),
            )
        } finally {
            conn.onBotListUpdate.off(botOwner)
        }
    }

    /** Waits for GameStartedEvent or detects GameAbortedEvent. */
    private fun waitForGameStarted(conn: ServerConnection) {
        val gameStartedLatch = CountDownLatch(1)
        val gameAbortedDuringStart = AtomicBoolean(false)
        val startOwner = Any()

        conn.onGameStarted.on(startOwner) { _ -> gameStartedLatch.countDown() }
        conn.onGameAborted.on(startOwner) { _ ->
            gameAbortedDuringStart.set(true)
            gameStartedLatch.countDown()
        }

        try {
            if (!gameStartedLatch.await(GAME_START_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                throw BattleException("Game did not start within ${GAME_START_TIMEOUT_MS}ms")
            }
            if (gameAbortedDuringStart.get()) {
                throw BattleException("Battle was aborted — not enough bots ready to start")
            }
        } finally {
            conn.onGameStarted.off(startOwner)
            conn.onGameAborted.off(startOwner)
        }
    }

    // -----------------------------------------------------------------------------------------
    // Configuration
    // -----------------------------------------------------------------------------------------

    /** Immutable configuration produced by [Builder]. */
    data class Config(
        val serverMode: ServerMode,
        val intentDiagnosticsEnabled: Boolean,
        val recordingPath: Path?,
        val captureServerOutput: Boolean,
        /**
         * Maximum time in milliseconds to wait for all bots to connect before a battle starts.
         * Defaults to 30 000 ms (30 seconds).
         */
        val botConnectTimeoutMs: Long = 30_000L,
        /**
         * Behavior compatibility version the connected server must advertise, or `null` when the
         * runner accepts any server. Defaults to `null` (unpinned).
         */
        val requiredBehaviorVersion: Int? = null,
    )

    /** Describes how the server is acquired for this runner instance. */
    sealed class ServerMode {
        /**
         * The runner starts and manages its own embedded server.
         * @property port TCP port to bind (0 = let the OS assign a free port)
         */
        data class Embedded(val port: Int = 0) : ServerMode()

        /**
         * The runner connects to a pre-started external server.
         * @property url WebSocket URL of the server (e.g. `ws://localhost:7654`)
         */
        data class External(val url: String) : ServerMode()
    }

    // -----------------------------------------------------------------------------------------
    // Builder / DSL
    // -----------------------------------------------------------------------------------------

    /**
     * DSL builder for configuring a [BattleRunner].
     *
     * Defaults to embedded-server mode on a dynamically assigned port.
     * Builder methods return `this` for fluent chaining from Java.
     */
    class Builder {
        private var serverMode: ServerMode = ServerMode.Embedded()
        private var intentDiagnosticsEnabled: Boolean = false
        private var turnTimingDiagnosticsEnabled: Boolean = false
        private var turnTimingDiagnosticsTps: Int = 30
        private var initialPositionsEnabled: Boolean = false
        private var recordingPath: Path? = null
        private var captureServerOutput: Boolean = true
        private var botConnectTimeoutMs: Long = 30_000L
        private var requiredBehaviorVersion: Int? = null
        private var bootProgressListener: Consumer<BootProgress>? = null

        /**
         * Use an embedded server, binding it to [port] (default 0 = dynamic port assignment).
         * This is the default mode when no server configuration is supplied.
         *
         * @param port TCP port to bind (0 = let the OS assign a free port)
         */
        @JvmOverloads
        fun embeddedServer(port: Int = 0): Builder = apply {
            serverMode = ServerMode.Embedded(port)
        }

        /**
         * Connect to a pre-started server at the given WebSocket [url]
         * (e.g. `ws://localhost:7654`).
         *
         * @param url WebSocket URL of the server (e.g. `ws://localhost:7654`)
         */
        fun externalServer(url: String): Builder = apply {
            serverMode = ServerMode.External(url)
        }

        /**
         * Enable intent diagnostics via a transparent WebSocket proxy (Decision 8).
         * When enabled, bot intents are captured per-bot per-turn in memory.
         * Disabled by default to avoid the extra network hop.
         */
        fun enableIntentDiagnostics(): Builder = apply {
            intentDiagnosticsEnabled = true
        }

        /**
         * Enables timing traces for server tick dispatch, intent arrival, and skipped-turn
         * detection and delivery. Sets the embedded server to [tps] and passes a timing flag to
         * launched bots. Requires an embedded server and is disabled by default.
         */
        fun enableTurnTimingDiagnostics(tps: Int = 30): Builder = apply {
            require(tps > 0) { "Diagnostic TPS must be positive" }
            turnTimingDiagnosticsEnabled = true
            turnTimingDiagnosticsTps = tps
        }

        /**
         * Lets bots start where they ask to, instead of at random positions, so that a test or a debugging session
         * can place them. A bot asks with the `initialPosition` field of its JSON file, such as `"200,150,90"` for x, y
         * and direction, or in its code. The position is used in every round. A value that is left out is random, and
         * so is the start of a bot that does not ask, which can be close to a bot that does.
         *
         * Requires an embedded server and is disabled by default. Start an external server with its option
         * `--enable-initial-position` instead.
         */
        fun enableInitialPositions(): Builder = apply {
            initialPositionsEnabled = true
        }

        /**
         * Enable battle recording, writing a `.battle.gz` file to [outputPath].
         * Disabled by default.
         *
         * @param outputPath directory where `.battle.gz` recording files are written
         */
        fun enableRecording(outputPath: Path): Builder = apply {
            recordingPath = outputPath
        }

        /**
         * Enable routing of embedded server and booter stdout through JUL at INFO level
         * with `[SERVER]`/`[BOOTER]` prefixes. This is the default behaviour.
         */
        fun enableServerOutput(): Builder = apply { captureServerOutput = true }

        /**
         * Suppress routing of embedded server and booter stdout through JUL.
         * By default, stdout from both processes is logged at INFO level with `[SERVER]`/`[BOOTER]` prefixes.
         * Call this when you configure your own logging and do not want that noise.
         */
        fun suppressServerOutput(): Builder = apply { captureServerOutput = false }

        /**
         * Sets the maximum time to wait for all bots to connect before a battle starts.
         * Defaults to 30 seconds when not specified.
         *
         * @param timeout maximum wait duration; must be positive
         */
        fun botConnectTimeout(timeout: Duration): Builder = apply {
            botConnectTimeoutMs = timeout.toMillis()
        }

        /**
         * Sets a listener that is called while each battle starts, with how many of the expected bots have connected,
         * how many are missing, how long the runner has waited and its connect limit: on every change of the connected
         * bots and about every half second while it waits. The last call shows every expected bot connected. This is the
         * same progress as [BattleHandle.onBootProgress], which a caller of [runBattle] cannot reach because the handle
         * exists only after the bots have connected. A listener that throws does not stop the battle.
         *
         * @param listener called on the thread that starts the battle or on the server connection's thread
         */
        fun onBootProgress(listener: Consumer<BootProgress>): Builder = apply {
            bootProgressListener = listener
        }

        /**
         * Requires the connected server to advertise [expected] as its behavior compatibility version.
         *
         * The check runs after both Runner role handshakes complete and before the Runner starts any requested bot process.
         * Existing callers remain unpinned unless they configure this precondition.
         *
         * @param expected positive server-owned behavior compatibility version
         * @throws IllegalArgumentException if [expected] is not positive
         */
        fun requireBehaviorVersion(expected: Int): Builder = apply {
            require(expected > 0) { "Expected behavior version must be positive" }
            requiredBehaviorVersion = expected
        }

        internal fun build(): BattleRunner = BattleRunner(
            config = Config(
                serverMode = serverMode,
                intentDiagnosticsEnabled = intentDiagnosticsEnabled,
                recordingPath = recordingPath,
                captureServerOutput = captureServerOutput,
                botConnectTimeoutMs = botConnectTimeoutMs,
                requiredBehaviorVersion = requiredBehaviorVersion,
            ),
            turnTimingDiagnosticsEnabled = turnTimingDiagnosticsEnabled,
            turnTimingDiagnosticsTps = turnTimingDiagnosticsTps,
            bootProgressListener = bootProgressListener,
            initialPositionsEnabled = initialPositionsEnabled,
        )
    }

    companion object {
        /**
         * Validates participant limits after team entries have expanded to their member identities.
         * A config-less entry still counts as one participant because its identity is unavailable.
         */
        internal fun validateParticipantCount(setup: BattleSetup, identitiesByEntry: List<List<BotIdentity>>) {
            val participantCount = identitiesByEntry.sumOf { identities -> identities.size.coerceAtLeast(1) }
            require(participantCount >= setup.minNumberOfParticipants) {
                "Need at least ${setup.minNumberOfParticipants} bots, but only $participantCount provided"
            }
            setup.maxNumberOfParticipants?.let { max ->
                require(participantCount <= max) {
                    "At most $max bots allowed, but $participantCount provided"
                }
            }
        }

        private const val GAME_START_TIMEOUT_MS = 10_000L

        /** Converts a public [BattleSetup] to the client model [GameSetup] for the server protocol. */
        internal fun toClientGameSetup(setup: BattleSetup): GameSetup = GameSetup(
            gameType = setup.gameType.displayName,
            arenaWidth = setup.arenaWidth,
            isArenaWidthLocked = false,
            arenaHeight = setup.arenaHeight,
            isArenaHeightLocked = false,
            minNumberOfParticipants = setup.minNumberOfParticipants,
            isMinNumberOfParticipantsLocked = false,
            maxNumberOfParticipants = setup.maxNumberOfParticipants,
            isMaxNumberOfParticipantsLocked = false,
            numberOfRounds = setup.numberOfRounds,
            isNumberOfRoundsLocked = false,
            gunCoolingRate = setup.gunCoolingRate,
            isGunCoolingRateLocked = false,
            maxInactivityTurns = setup.maxInactivityTurns,
            isMaxInactivityTurnsLocked = false,
            turnTimeout = setup.turnTimeoutMicros,
            isTurnTimeoutLocked = false,
            readyTimeout = setup.readyTimeoutMicros,
            isReadyTimeoutLocked = false,
            defaultTurnsPerSecond = setup.defaultTurnsPerSecond,
            // A setup made with copy() or the constructor can raise the turn timeout above the first-turn timeout
            // without passing the builder's check; the server refuses such a setup, so send the turn timeout instead.
            firstTurnTimeout = maxOf(setup.firstTurnTimeoutMicros, setup.turnTimeoutMicros),
            isFirstTurnTimeoutLocked = false,
        )

        /**
         * Creates a new [BattleRunner] with the supplied Kotlin DSL configuration.
         *
         * @param block DSL block for configuring the runner
         */
        @JvmSynthetic
        fun create(block: Builder.() -> Unit): BattleRunner =
            Builder().apply(block).build()

        /**
         * Creates a new [BattleRunner] with default configuration
         * (embedded server on a dynamically assigned port).
         */
        @JvmStatic
        fun create(): BattleRunner = Builder().build()

        /**
         * Creates a new [BattleRunner] with the supplied Java consumer configuration.
         * Defaults to embedded-server mode on a dynamically assigned port.
         *
         * **Java:**
         * ```java
         * var runner = BattleRunner.create(b -> b.embeddedServer().enableIntentDiagnostics());
         * ```
         *
         * @param configurer consumer that configures the builder
         */
        @JvmStatic
        fun create(configurer: Consumer<Builder>): BattleRunner =
            Builder().also { configurer.accept(it) }.build()
    }
}

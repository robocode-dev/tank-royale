package dev.robocode.tankroyale.server.core

import com.google.gson.Gson
import dev.robocode.tankroyale.schema.*
import dev.robocode.tankroyale.schema.GameSetup
import dev.robocode.tankroyale.server.connection.ConnectionHandler
import dev.robocode.tankroyale.server.connection.GameServerConnectionListener
import dev.robocode.tankroyale.server.connection.TeamMessagePolicy
import dev.robocode.tankroyale.server.mapper.*
import dev.robocode.tankroyale.server.model.*
import dev.robocode.tankroyale.server.model.InitialPosition
import org.java_websocket.WebSocket
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentHashMap

private const val TURN_CALLBACK_HANDOFF_MARGIN_NANOS = 1_200_000L

/**
 * Game server responsible for managing the full lifecycle of a Tank Royale game session.
 *
 * ## Threading contract
 * - The WebSocket I/O thread calls all `handle*` methods via [GameServerConnectionListener].
 * - [onNextTurn] runs on the turn-timeout timer thread and is the only place the game model is
 *   advanced; it acquires [tickLock] before touching [botIntents], [botsThatSentIntent], or
 *   [modelUpdater].
 * - [handleBotIntent] is called concurrently from WebSocket threads and also acquires [tickLock]
 *   to merge intent updates safely.
 * - All other `handle*` methods are called from the WebSocket thread and do not hold [tickLock].
 * - [modelUpdater] is marked `@Volatile` so its nullability is visible across threads without
 *   requiring [tickLock].
 */
class GameServer(
    private val config: ServerConfig,
    private val connectionHandler: ConnectionHandler,
    private val participantRegistry: ParticipantRegistry,
    private val lifecycleManager: GameLifecycleManager,
    private val broadcaster: MessageBroadcaster,
    private val resultsBuilder: ResultsBuilder,
    private val gson: Gson = Gson()
) {

    companion object {
        /** Default WebSocket connection-lost detection timeout (seconds), matching java-websocket's own default. */
        private const val DEFAULT_CONNECTION_LOST_TIMEOUT_SECS = 60
    }

    /** Current game setup */
    private lateinit var gameSetup: dev.robocode.tankroyale.server.model.GameSetup

    /** Map over bot intents: bot connection -> bot intent */
    private val botIntents = ConcurrentHashMap<WebSocket, dev.robocode.tankroyale.server.model.BotIntent>()

    /** Model updater that keeps track of the game state/model */
    @Volatile
    internal var modelUpdater: ModelUpdater? = null

    /** Current TPS setting (Turns Per Second) */
    @Volatile
    private var tps = config.tps

    /** Timestamp when the current turn started (for calculating bot processing duration) */
    @Volatile
    private var turnStartTimeNanos = 0L

    /** Logger */
    private val log = LoggerFactory.getLogger(this::class.java)

    /** Tick lock for onNextTurn() */
    private val tickLock = Any()

    /** Participant connection order from the controller's start-game request. */
    private var participantOrder: List<WebSocket> = emptyList()

    /** Server-assigned names for the current battle, keyed by the existing bot ids. */
    private var botNamesById: Map<Int, String> = emptyMap()

    /** Map over bots that sent their intent this turn */
    private val botsThatSentIntent = ConcurrentHashMap.newKeySet<WebSocket>()

    /** Turn number of the last processed tick — used to construct SkippedTurnEvent during breakpoint disable */
    @Volatile
    private var lastTickTurnNumber: Int = 0

    /** Round number of the last processed tick, paired with [lastTickTurnNumber] for diagnostics. */
    @Volatile
    private var lastTickRoundNumber: Int = 0

    /** Fixed-rate deadline for dispatching the next tick. */
    @Volatile
    private var nextTickDeadlineNanos: Long? = null

    /** Starts this server */
    fun start() {
        TurnTimingDiagnostics.clear()
        log.info("Starting server on port ${config.port} with supporting game type(s): ${config.gameTypes.joinToString()}")
        connectionHandler.start()
    }

    /** Stops this server */
    fun stop() {
        log.info("Stopping server")
        lifecycleManager.stopTimers()
        connectionHandler.stop()
        TurnTimingDiagnostics.dumpSkippedTurnWindows()
        TurnTimingDiagnostics.dumpSampledTiming()
    }

    /** Prepares the game and wait for participants to become 'ready' */
    private fun prepareGame() {
        log.debug("Preparing game")

        lifecycleManager.serverState = ServerState.WAIT_FOR_READY_PARTICIPANTS

        participantRegistry.clear()
        botIntents.clear()
        botsThatSentIntent.clear()

        modelUpdater = null

        lifecycleManager.stopTimers()

        participantRegistry.prepareParticipantIds()
        botNamesById = BotNameMapper.assignNames(
            participantOrder.mapNotNull { conn ->
                val botId = participantRegistry.participantIds[conn] ?: return@mapNotNull null
                val handshake = connectionHandler.getBotHandshakes()[conn] ?: return@mapNotNull null
                BotNameMapper.Identity(
                    botId.value,
                    handshake.teamMemberName?.takeIf { it.isNotBlank() } ?: handshake.name,
                    handshake.version
                )
            }
        )
        prepareModelUpdater()
        sendGameStartedToParticipants()
        startReadyTimer()
    }

    /** Starts the game if all participants are ready */
    private fun startGameIfParticipantsReady() {
        var timerToShutdown: ResettableTimer? = null
        synchronized(lifecycleManager.startGameLock) {
            val currentParticipantSize = participantRegistry.participants.size
            val currentReadyParticipantSize = participantRegistry.readyParticipants.size

            if (currentReadyParticipantSize == currentParticipantSize && currentParticipantSize > 0) {
                if (lifecycleManager.serverState != ServerState.WAIT_FOR_READY_PARTICIPANTS) return
                timerToShutdown = lifecycleManager.readyTimeoutTimer
                lifecycleManager.readyTimeoutTimer = null

                startGame()
            }
        }
        timerToShutdown?.shutdown()
    }

    /**
     * Teammate IDs each bot received in its game-started event. Team-message receivers are checked against this
     * roster, since it is what the bot APIs validate against, even after a teammate disconnects.
     */
    @Volatile
    private var gameStartTeammateIds: Map<BotId, Set<BotId>> = emptyMap()

    /** Send game-started event to all participant bots to get them started */
    private fun sendGameStartedToParticipants() {
        val gameSetup = GameSetupMapper.map(gameSetup)
        val botHandshakes = connectionHandler.getBotHandshakes()

        gameStartTeammateIds = participantRegistry.participantIds.entries.associate { (conn, botId) ->
            botId to getTeammateIds(botId, botHandshakes[conn]?.teamId)
        }
        participantRegistry.participantIds.forEach { (conn, botId) ->
            val teamId = botHandshakes[conn]?.teamId
            val gameStartedForBot = createGameStartedEventForBot(botId, teamId, gameSetup)
            broadcaster.send(conn, gameStartedForBot)
        }
    }

    private fun getTeammateIds(botId: BotId, teamId: Int?): Set<BotId> =
        teamId?.let { getParticipantTeamIds().filterValues { it == teamId }.keys.toSet().minus(botId) }
            ?: emptySet()

    private fun getParticipantTeamIds(): Map<BotId, Int?> = participantRegistry.participantIds
        .mapNotNull { (conn, botId) -> connectionHandler.getBotHandshakes()[conn]?.teamId?.let { botId to it } }
        .associateBy({ it.first }, { it.second })

    /** Creates a GameStartedEventForBot with current game setup */
    private fun createGameStartedEventForBot(botId: BotId, teamId: Int?, gameSetup: GameSetup) =
        GameStartedEventForBot().also { event ->
            event.type = Message.Type.GAME_STARTED_EVENT_FOR_BOT
            event.myId = botId.value
            val teammateIds = getTeammateIds(botId, teamId).map { it.value }
            event.teammateIds = teammateIds
            event.botNames = BotNameMapper.namesForBotAndTeammates(botId.value, teammateIds, botNamesById)
            event.gameSetup = gameSetup

            val initialPositions = requireNotNull(modelUpdater) { "modelUpdater is null" }.getBotInitialPositions()
            initialPositions[botId]?.let { pos ->
                event.startX = pos.x
                event.startY = pos.y
            }
            requireNotNull(modelUpdater) { "modelUpdater is null" }.getBot(botId)?.let { bot ->
                event.startDirection = bot.direction
            }
        }

    /** Starts the 'ready' timer */
    private fun startReadyTimer() {
        lifecycleManager.startReadyTimer(gameSetup.readyTimeout.inWholeNanoseconds) { onReadyTimeout() }
    }

    /** Starts a new game */
    private fun startGame() {
        log.info("Starting game")
        nextTickDeadlineNanos = null
        // No tick of this game has been sent yet; a previous game's last turn must not choose this deadline.
        lastTickTurnNumber = 0
        lastTickRoundNumber = 0
        participantRegistry.clearReadyParticipants()
        participantRegistry.populateParticipantMap()
        participantRegistry.restorePersistedPolicies()

        autoEnableBreakpointModeForDebugBots()

        lifecycleManager.serverState = ServerState.GAME_RUNNING

        sendGameStartedToObservers()
        prepareModelUpdater()
        transferDebugGraphicsFlagToModel()

        lifecycleManager.createTurnTimeoutTimer { onNextTurn() }
        resetTurnTimeout()
    }

    /**
     * Auto-enables breakpoint mode for bots with a debugger attached (ADR-035).
     * This allows developers to debug bots immediately when they hit a breakpoint,
     * without needing to manually enable breakpoint mode in the controller.
     */
    private fun autoEnableBreakpointModeForDebugBots() {
        if (!config.breakpointModeSupported) return
        participantRegistry.participantMap.forEach { (botId, participant) ->
            if (participant.debuggerAttached == true) {
                participantRegistry.setBreakpointEnabled(botId, true)
            }
        }
    }

    /** Send GameStarted to all participant observers to get them started */
    private fun sendGameStartedToObservers() {
        broadcaster.broadcastToObserverAndControllers(GameStartedEventForObserver().also {
            it.type = Message.Type.GAME_STARTED_EVENT_FOR_OBSERVER
            it.gameSetup = GameSetupMapper.map(gameSetup)
            it.participants = participantRegistry.participantMap.values.toList()
        })
    }

    private fun prepareModelUpdater() {
        val botHandshakes = connectionHandler.getBotHandshakes()
        val participantIds = mutableSetOf<ParticipantId>()
        val initialPositions = mutableMapOf<BotId, InitialPosition>()
        val droidFlags = mutableMapOf<BotId, Boolean>()
        val teamLeaderClaims = mutableSetOf<BotId>()

        participantRegistry.participants.forEach { conn ->
            val botId = participantRegistry.participantIds[conn]!!
            val handshake = botHandshakes[conn]!!
            val teamId = handshake.teamId?.let { TeamId(it) }

            participantIds += ParticipantId(botId, teamId)
            InitialPositionMapper.map(handshake.initialPosition)?.let { initialPositions[botId] = it }
            droidFlags[botId] = handshake.isDroid
            if (handshake.isTeamLeader == true) teamLeaderClaims += botId
        }

        modelUpdater = ModelUpdater(
            gameSetup,
            participantIds,
            initialPositions,
            droidFlags,
            config.initialPositionEnabled,
            findTeamLeaders(participantIds, teamLeaderClaims)
        )
    }

    /**
     * Schedules the deadline for the turn whose tick was sent last. Turn 1 of every round gets the first-turn
     * timeout (ADR-060); before the first tick of a game, [lastTickTurnNumber] is 0 and the turn timeout applies.
     */
    private fun resetTurnTimeout() {
        val maxDelayNanos = gameSetup.turnTimeoutFor(lastTickTurnNumber).inWholeNanoseconds
        lifecycleManager.turnTimeoutTimer?.schedule(
            minDelayNanos = 0L,
            maxDelayNanos = maxDelayNanos
        )
        turnStartTimeNanos = System.nanoTime()
        TurnTimingDiagnostics.recordServer(
            "turn-timeout-scheduled",
            lastTickRoundNumber,
            lastTickTurnNumber,
            turnStartTimeNanos,
            "maxDelayNanos=$maxDelayNanos tps=$tps",
        )
    }

    private fun applyVisualDelay(nextTickDeadlineNanos: Long, expectedNextUpdateNanos: Long) {
        val currentTps = tps
        if (currentTps <= 0) return

        val callbackDeadlineNanos = nextTickDeadlineNanos - expectedNextUpdateNanos
        val sleepNanos = callbackDeadlineNanos - System.nanoTime()
        val delayStartedAtNanos = System.nanoTime()
        TurnTimingDiagnostics.recordServer(
            "visual-delay-start",
            lastTickRoundNumber,
            lastTickTurnNumber,
            delayStartedAtNanos,
            "requestedSleepNanos=${sleepNanos.coerceAtLeast(0)} nextTickDeadlineNanos=$nextTickDeadlineNanos " +
                "expectedNextUpdateNanos=$expectedNextUpdateNanos",
        )
        if (sleepNanos > 0) {
            Thread.sleep(sleepNanos / 1_000_000, (sleepNanos % 1_000_000).toInt())
        }
        val delayCompletedAtNanos = System.nanoTime()
        TurnTimingDiagnostics.recordServer(
            "visual-delay-complete",
            lastTickRoundNumber,
            lastTickTurnNumber,
            delayCompletedAtNanos,
            "actualDelayNanos=${delayCompletedAtNanos - delayStartedAtNanos} " +
                "callbackDeadlineNanos=$callbackDeadlineNanos",
        )
    }

    private fun advanceNextTickDeadline(updateCompletedAtNanos: Long): Long? {
        val currentTps = tps
        if (currentTps <= 0) {
            nextTickDeadlineNanos = null
            return null
        }

        val nextTickDurationNanos = 1_000_000_000L / currentTps
        // The schedule is cumulative, so small delays are caught up and the average rate matches the TPS. A turn that
        // runs more than a tick behind, such as turn 1 waiting for its first-turn timeout (ADR-060), restarts the
        // schedule from now; otherwise the following turns would run without any visual delay to catch up.
        val previousDeadline = nextTickDeadlineNanos
        val base = if (previousDeadline == null || previousDeadline < updateCompletedAtNanos - nextTickDurationNanos) {
            updateCompletedAtNanos
        } else {
            previousDeadline
        }
        val nextTickDeadline = base + nextTickDurationNanos
        nextTickDeadlineNanos = nextTickDeadline
        return nextTickDeadline
    }

    // Must be called while holding tickLock.
    private fun updateGameState(): GameStateSnapshot {
        val botIntentsSnapshot = botIntents.mapNotNull { (key, value) ->
            participantRegistry.participantIds[key]?.let { botId ->
                botId to dev.robocode.tankroyale.server.model.BotIntent().apply {
                    update(value)
                }
            }
        }.toMap()

        return modelUpdater?.update(botIntentsSnapshot)
            ?: throw IllegalStateException("Model updater is null when trying to update game state")
    }

    private fun onReadyTimeout() {
        log.debug("Ready timeout")
        var timerToShutdown: ResettableTimer? = null
        synchronized(lifecycleManager.startGameLock) {
            if (lifecycleManager.serverState !== ServerState.WAIT_FOR_READY_PARTICIPANTS) return

            timerToShutdown = lifecycleManager.readyTimeoutTimer
            lifecycleManager.readyTimeoutTimer = null

            if (participantRegistry.readyParticipants.size >= gameSetup.minNumberOfParticipants) {
                log.warn("Starting game with ${participantRegistry.readyParticipants.size}/${participantRegistry.participants.size} participants ready because of timeout")
                participantRegistry.removeNonReadyParticipants()
                startGame()
            } else {
                log.warn("Aborting the game as only ${participantRegistry.readyParticipants.size}/${participantRegistry.participants.size} participants are ready")
                lifecycleManager.serverState = ServerState.WAIT_FOR_PARTICIPANTS_TO_JOIN
                broadcastGameAborted()
            }
        }
        timerToShutdown?.shutdown()
    }

    private fun onNextTurn(rescheduleTurnTimeout: Boolean = true) {
        if (lifecycleManager.serverState !== ServerState.GAME_RUNNING) return

        val advanceStartedAtNanos = System.nanoTime()
        val botProcessingDurationNanos = advanceStartedAtNanos - turnStartTimeNanos
        TurnTimingDiagnostics.recordServer(
            "turn-advance-start",
            lastTickRoundNumber,
            lastTickTurnNumber,
            advanceStartedAtNanos,
            "elapsedSinceTimerStartNanos=$botProcessingDurationNanos",
        )

        // Check for alive bots that have breakpoint mode enabled and have NOT sent an intent yet.
        // This must be done inside tickLock to get a consistent snapshot of botsThatSentIntent.
        // If any such bots exist, pause and wait for them BEFORE processing the turn.
        val breakpointBotIds = synchronized(tickLock) {
            participantRegistry.participants.mapNotNull { conn ->
                val botId = participantRegistry.participantIds[conn] ?: return@mapNotNull null
                if (modelUpdater?.isAlive(botId) == true &&
                    !botsThatSentIntent.contains(conn) &&
                    participantRegistry.breakpointEnabledMap[botId] == true) botId else null
            }
        }

        if (breakpointBotIds.isNotEmpty()) {
            nextTickDeadlineNanos = null
            lifecycleManager.breakpointPausedForBots.addAll(breakpointBotIds)
            lifecycleManager.pauseGame()
            broadcastGamePausedToObservers(GamePausedEventForObserver.PauseCause.BREAKPOINT)
            // Disable connection-lost detection: the bot's JVM is fully suspended by the debugger
            // and cannot respond to WebSocket pings. Re-enabled when the breakpoint is cleared.
            connectionHandler.setConnectionLostTimeout(0)
            return
        }

        var updateCompletedAtNanos = 0L
        var nextTickDeadline: Long? = null
        synchronized(tickLock) {
            val snapshot = updateGameState()
            onNextTick(snapshot.lastRound)

            if (snapshot.isGameEnded) {
                onGameEnded()
            }
            botsThatSentIntent.clear()

            updateCompletedAtNanos = System.nanoTime()
            if (
                rescheduleTurnTimeout &&
                lifecycleManager.serverState === ServerState.GAME_RUNNING &&
                !lifecycleManager.debugMode
            ) {
                resetTurnTimeout()
                if (lifecycleManager.serverState === ServerState.GAME_RUNNING) {
                    nextTickDeadline = advanceNextTickDeadline(updateCompletedAtNanos)
                } else {
                    lifecycleManager.turnTimeoutTimer?.pause()
                    nextTickDeadlineNanos = null
                }
            } else {
                nextTickDeadlineNanos = null
            }
        }

        TurnTimingDiagnostics.recordServer(
            "tick-update-complete",
            lastTickRoundNumber,
            lastTickTurnNumber,
            updateCompletedAtNanos,
            "updateDurationNanos=${updateCompletedAtNanos - advanceStartedAtNanos}",
        )

        if (lifecycleManager.serverState !== ServerState.GAME_RUNNING) {
            nextTickDeadlineNanos = null
        } else if (nextTickDeadline != null) {
            val currentUpdateDurationNanos = updateCompletedAtNanos - advanceStartedAtNanos
            applyVisualDelay(
                nextTickDeadline,
                currentUpdateDurationNanos + TURN_CALLBACK_HANDOFF_MARGIN_NANOS,
            )
        }

        // In debug mode, pause after each turn instead of auto-advancing (ADR-033).
        if (lifecycleManager.debugMode && lifecycleManager.serverState === ServerState.GAME_RUNNING) {
            nextTickDeadlineNanos = null
            lifecycleManager.pauseGame()
            broadcastGamePausedToObservers(GamePausedEventForObserver.PauseCause.DEBUG_STEP)
            return
        }
    }

    private fun onGameEnded() {
        log.info("Game ended")

        broadcastGameEndedToParticipants()
        broadcastGameEndedToObservers()

        synchronized(lifecycleManager.startGameLock) {
            lifecycleManager.serverState = ServerState.GAME_STOPPED
            cleanupAfterGameStopped()
        }
    }

    private fun onNextTick(lastRound: MutableRound?) {
        lastRound?.apply {
            lastTurn?.apply {
                lastTickTurnNumber = turnNumber
                lastTickRoundNumber = roundNumber
                if (turnNumber == 1) {
                    log.debug("Round started: $roundNumber")
                    botIntents.clear()
                    transferDebugGraphicsFlagToModel()
                    broadcastRoundStartedToAll(roundNumber)
                } else {
                    checkForSkippedTurns(roundNumber, turnNumber)
                    botIntents.clear()
                }
                val aliveBotTeamIds = aliveBotToTeamIdMap()
                sendTickToParticipants(roundNumber, this, aliveBotTeamIds)
                broadcastGameTickToObservers(roundNumber, this, aliveBotTeamIds)

                if (roundEnded) {
                    log.debug("Round ended: $roundNumber")
                    broadcastRoundEndedToParticipants(roundNumber, turnNumber)
                    broadcastRoundEndedToObservers(roundNumber, turnNumber)
                }
            }
        }
    }

    private fun broadcastGameEndedToParticipants() {
        participantRegistry.participants.forEach { conn ->
            participantRegistry.participantIds[conn]?.let { botId ->
                GameEndedEventForBot().also { event ->
                    event.type = Message.Type.GAME_ENDED_EVENT_FOR_BOT
                    event.numberOfRounds = modelUpdater!!.numberOfRounds
                    event.results = getResultsForBot(botId)

                    broadcaster.send(conn, event)
                }
            }
        }
    }

    private fun broadcastGameEndedToObservers() {
        broadcaster.broadcastToObserverAndControllers(GameEndedEventForObserver().also {
            it.type = Message.Type.GAME_ENDED_EVENT_FOR_OBSERVER
            it.numberOfRounds = modelUpdater!!.numberOfRounds
            it.results = getResultsForObservers()
        })
    }

    private fun broadcastRoundStartedToAll(roundNumber: Int) {
        broadcaster.broadcastToAll(RoundStartedEvent().also {
            it.type = Message.Type.ROUND_STARTED_EVENT
            it.roundNumber = roundNumber
        }, participantRegistry.participants)
    }

    private fun broadcastRoundEndedToParticipants(roundNumber: Int, turnNumber: Int) {
        participantRegistry.participants.forEach { conn ->
            participantRegistry.participantIds[conn]?.let { botId ->
                RoundEndedEventForBot().also { event ->
                    event.type = Message.Type.ROUND_ENDED_EVENT_FOR_BOT
                    event.roundNumber = roundNumber
                    event.turnNumber = turnNumber
                    event.results = getResultsForBot(botId)

                    broadcaster.send(conn, event)
                }
            }
        }
    }

    private fun broadcastRoundEndedToObservers(roundNumber: Int, turnNumber: Int) {
        broadcaster.broadcastToObserverAndControllers(RoundEndedEventForObserver().also {
            it.type = Message.Type.ROUND_ENDED_EVENT_FOR_OBSERVER
            it.roundNumber = roundNumber
            it.turnNumber = turnNumber
            it.results = getResultsForObservers()
        })
    }

    private fun sendTickToParticipants(roundNumber: Int, turn: ITurn, aliveBotTeamIds: Map<BotId, Int>) {
        val updater = modelUpdater ?: return

        for (conn in participantRegistry.participants) {
            val participantId = participantRegistry.participantIds[conn] ?: continue
            if (updater.isAlive(participantId) == false && turn.getEvents(participantId).isEmpty()) continue

            val teamId = aliveBotTeamIds[participantId]
            val enemyCount = aliveBotTeamIds.filterValues { it != teamId }.count()

            val event = TurnToTickEventForBotMapper.map(roundNumber, turn, participantId, enemyCount) ?: continue
            TurnTimingDiagnostics.record("tick-dispatch", participantId, roundNumber, turn.turnNumber)
            broadcaster.send(conn, event)
        }
    }

    private fun aliveBotToTeamIdMap(updater: ModelUpdater? = modelUpdater): Map<BotId, Int> {
        val currentUpdater = updater ?: return emptyMap()
        return participantRegistry.participantMap.filterKeys { botId -> currentUpdater.isAlive(botId) == true }.mapValues { (botId, participant) ->
            participant.teamId ?: -botId.value
        }
    }

    private fun broadcastGameTickToObservers(roundNumber: Int, turn: ITurn, aliveBotTeamIds: Map<BotId, Int>) {
        val enemyCountMap = HashMap<BotId, Int /* enemyCount */>()

        participantRegistry.participantMap.keys.forEach { botId ->
            val teamId = aliveBotTeamIds[botId]
            enemyCountMap[botId] = aliveBotTeamIds.filterValues { it != teamId }.count()
        }

        broadcaster.broadcastToObserverAndControllers(
            TurnToTickEventForObserverMapper
                .map(roundNumber, turn, participantRegistry.participantMap, enemyCountMap, participantRegistry.debugGraphicsEnableMap)
        )
    }

    private fun checkForSkippedTurns(roundNumber: Int, currentTurnNumber: Int) {
        val botsSkippingTurn = getParticipantsThatSkippedTurn()

        if (botsSkippingTurn.isNotEmpty()) {
            val skippedTurnNumber = currentTurnNumber - 1
            val skippedTurn = SkippedTurnEvent().also {
                it.type = Message.Type.SKIPPED_TURN_EVENT
                it.turnNumber = skippedTurnNumber
            }
            val json = gson.toJson(skippedTurn)

            botsSkippingTurn.forEach { bot ->
                val botId = participantRegistry.participantIds[bot] ?: return@forEach
                TurnTimingDiagnostics.record("skipped-turn-detected", botId, roundNumber, skippedTurnNumber)
                connectionHandler.send(bot, json)
                TurnTimingDiagnostics.record("skipped-turn-event-sent", botId, roundNumber, skippedTurnNumber)
            }
        }
    }

    private fun getParticipantsThatSkippedTurn(): Collection<WebSocket> =
        participantRegistry.participants.filter { conn ->
            val botId = participantRegistry.participantIds[conn] ?: return@filter false
            modelUpdater?.isAlive(botId) == true && botIntents[conn] == null
        }

    internal fun sendBotListUpdate(conn: WebSocket) {
        broadcaster.sendBotListUpdate(conn)
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a bot connects and completes its handshake.
     * Precondition: the bot has already been registered in [connectionHandler].
     */
    internal fun handleBotJoined() {
        broadcaster.updateBotListUpdateMessage()
        broadcaster.broadcastBotListUpdate()
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a bot disconnects.
     * Aborts the game if the last participant leaves while a game is running or paused.
     * @param conn the WebSocket connection of the bot that left.
     */
    internal fun handleBotLeft(conn: WebSocket) {
        val sessionId = connectionHandler.getBotHandshakes()[conn]?.sessionId

        val shouldAbortGame = synchronized(participantRegistry.participantsLock) {
            val wasRemoved = participantRegistry.removeParticipant(conn)
            wasRemoved && participantRegistry.participants.isEmpty() && lifecycleManager.isGameRunningOrPaused()
        }

        sessionId?.let { participantRegistry.clearPersistedPoliciesForSession(it) }

        if (shouldAbortGame) {
            handleAbortGame()
        } else {
            broadcaster.updateBotListUpdateMessage()
            broadcaster.broadcastBotListUpdate()

            if (lifecycleManager.serverState === ServerState.WAIT_FOR_READY_PARTICIPANTS) {
                startGameIfParticipantsReady()
            }
        }
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a bot signals it is ready to start.
     * Ignored if the server is not in [ServerState.WAIT_FOR_READY_PARTICIPANTS].
     * @param conn the WebSocket connection of the bot that is ready.
     */
    internal fun handleBotReady(conn: WebSocket) {
        if (lifecycleManager.serverState !== ServerState.WAIT_FOR_READY_PARTICIPANTS) return

        participantRegistry.addReadyParticipant(conn)
        startGameIfParticipantsReady()
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a bot sends a turn intent.
     * Acquires [tickLock] to safely merge the intent and track which bots have responded this turn.
     * Ignored if the game is not running or paused.
     * @param conn the WebSocket connection of the bot.
     * @param intent the bot intent received from the bot.
     */
    internal fun handleBotIntent(conn: WebSocket, intent: dev.robocode.tankroyale.schema.BotIntent) {
        val intentReceivedAtNanos = TurnTimingDiagnostics.timestampIfEnabled()
        if (lifecycleManager.serverState !== ServerState.GAME_RUNNING && lifecycleManager.serverState !== ServerState.GAME_PAUSED) return

        val senderId = participantRegistry.participantIds[conn]
        if (senderId != null && intentReceivedAtNanos != null) {
            TurnTimingDiagnostics.record(
                "intent-arrival",
                senderId,
                lastTickRoundNumber,
                lastTickTurnNumber,
                intentReceivedAtNanos,
            )
            intent.stdOut?.takeIf { "BOT_TIMING_BATCH" in it }?.let { trace ->
                TurnTimingDiagnostics.record(
                    "bot-timing-batch",
                    senderId,
                    lastTickRoundNumber,
                    lastTickTurnNumber,
                    detail = trace.replace('\n', '|').take(12_000),
                )
            }
        }
        val teamId = connectionHandler.getBotHandshakes()[conn]?.teamId
        val connectedTeammateIds = senderId?.let { getTeammateIds(it, teamId) } ?: emptySet()
        val gameStartTeammates = senderId?.let { gameStartTeammateIds[it] } ?: emptySet()
        TeamMessagePolicy.recipientViolation(
            intent.teamMessages, gameStartTeammates, connectedTeammateIds, ::supportsTeamMessageBatch
        )?.let { reason ->
            conn.close(1008 /* RFC 6455 policy violation */, reason)
            return
        }

        var shouldProcessBreakpointTurn = false
        synchronized(tickLock) {
            val existingIntent = botIntents[conn]
            if (existingIntent == null) {
                botIntents[conn] = BotIntentMapper.map(intent)
            } else {
                val dropped = existingIntent.mergeLater(
                    BotIntentMapper.mapForMerge(intent), TeamMessagePolicy::withinTurnLimits
                )
                if (dropped > 0) {
                    log.warn("Dropped $dropped team message(s) from a bot's later intent: with its late intent's messages they exceed one turn's team-message limits")
                }
            }
            botsThatSentIntent += conn

            val botId = participantRegistry.participantIds[conn]
            if (botId != null && lifecycleManager.breakpointPausedForBots.remove(botId)) {
                if (lifecycleManager.breakpointPausedForBots.isEmpty()) {
                    shouldProcessBreakpointTurn = true
                }
            } else {
                checkAllBotsResponded()
            }
        }

        // All breakpoint bots responded: resume game and schedule an immediate turn.
        // Called outside tickLock to avoid holding the lock during state transitions.
        if (shouldProcessBreakpointTurn) {
            // Re-enable connection-lost detection now that the bot's JVM is running again.
            connectionHandler.setConnectionLostTimeout(DEFAULT_CONNECTION_LOST_TIMEOUT_SECS)
            lifecycleManager.resumeGame()
            broadcastGameResumedToObservers()
            resetTurnTimeout()
            lifecycleManager.turnTimeoutTimer?.notifyReady()
        }
    }

    private fun supportsTeamMessageBatch(botId: BotId): Boolean {
        val socket = participantRegistry.participantIds.entries.firstOrNull { it.value == botId }?.key ?: return false
        return (connectionHandler.getBotHandshakes()[socket]?.teamMessageBatchVersion ?: 0) >= 1
    }

    private fun checkAllBotsResponded() {
        val aliveParticipants = participantRegistry.participants.filter { conn ->
            participantRegistry.participantIds[conn]?.let { botId -> modelUpdater?.isAlive(botId) == true } ?: false
        }
        if (botsThatSentIntent.containsAll(aliveParticipants)) {
            val readyAtNanos = System.nanoTime()
            TurnTimingDiagnostics.recordServer(
                "all-bots-responded",
                lastTickRoundNumber,
                lastTickTurnNumber,
                readyAtNanos,
                "elapsedSinceTimerStartNanos=${readyAtNanos - turnStartTimeNanos}",
            )
            lifecycleManager.turnTimeoutTimer?.notifyReady()
        }
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a controller requests a game start.
     * Maps the requested bot addresses to active WebSocket connections and initiates game preparation.
     * @param gameSetup the game setup configuration sent by the controller.
     * @param botAddresses the set of bot addresses that should participate.
     */
    internal fun handleStartGame(gameSetup: GameSetup, botAddresses: List<BotAddress>, debugMode: Boolean = false) {
        this.gameSetup = GameSetupMapper.map(gameSetup)
        lifecycleManager.debugMode = debugMode

        participantOrder = connectionHandler.mapToBotSockets(botAddresses)
        participantRegistry.setParticipants(participantOrder)
        if (participantRegistry.participants.isNotEmpty()) {
            prepareGame()
        }
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a controller requests a game abort.
     * Acquires [GameLifecycleManager.startGameLock], transitions state to [ServerState.GAME_STOPPED],
     * broadcasts the abort event, and cleans up all game state.
     */
    internal fun handleAbortGame() {
        log.info("Aborting game")
        synchronized(lifecycleManager.startGameLock) {
            lifecycleManager.serverState = ServerState.GAME_STOPPED
            broadcastGameAborted()
            cleanupAfterGameStopped()
        }
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a controller requests a game pause.
     * Broadcasts the paused event to observers if the state transitions to [ServerState.GAME_PAUSED].
     */
    internal fun handlePauseGame() {
        nextTickDeadlineNanos = null
        lifecycleManager.pauseGame()
        if (lifecycleManager.serverState === ServerState.GAME_PAUSED) {
            broadcastGamePausedToObservers(GamePausedEventForObserver.PauseCause.PAUSE)
        }
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a controller requests a game resume.
     * Broadcasts the resumed event to observers if the state transitions to [ServerState.GAME_RUNNING].
     */
    internal fun handleResumeGame() {
        if (lifecycleManager.serverState !== ServerState.GAME_PAUSED) return
        log.info("Resuming game")
        nextTickDeadlineNanos = null
        lifecycleManager.debugMode = false
        lifecycleManager.serverState = ServerState.GAME_RUNNING
        broadcastGameResumedToObservers()
        resetTurnTimeout()
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a controller requests a single turn advance.
     * Only has effect when the game is paused: executes exactly one turn without touching the turn-timeout timer,
     * so the timer cannot fire concurrently and cause a double-turn.
     *
     * In debug mode, [onNextTurn] handles the pause-after-turn and broadcast internally.
     * In normal mode, we pause explicitly after the turn.
     */
    internal fun handleNextTurn() {
        if (lifecycleManager.serverState === ServerState.GAME_PAUSED) {
            lifecycleManager.serverState = ServerState.GAME_RUNNING
            onNextTurn(rescheduleTurnTimeout = false)
            // In debug mode, onNextTurn() already paused and broadcast debug_step.
            // In normal mode, re-pause explicitly (no broadcast — client stays in paused state).
            if (lifecycleManager.serverState === ServerState.GAME_RUNNING) {
                lifecycleManager.pauseGame()
            }
        }
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a controller changes the TPS setting.
     * Broadcasts the new TPS to observers and controllers. A value of 0 pauses the game;
     * resuming from pause (previously TPS=0) resumes the timer; changing between two nonzero TPS values
     * does NOT reset the turn timeout — the timer reschedules itself naturally at the end of each turn,
     * so calling resetTurnTimeout() here would queue an extra immediate turn and cause a double-turn bug.
     * @param newTps the requested turns-per-second value.
     */
    internal fun handleChangeTps(newTps: Int) {
        if (tps == newTps) return
        val wasPaused = tps == 0
        tps = newTps
        nextTickDeadlineNanos = null

        broadcaster.broadcastToObserverAndControllers(TpsChangedEvent().also {
            it.type = Message.Type.TPS_CHANGED_EVENT
            it.tps = newTps
        })

        if (tps == 0) {
            handlePauseGame()
        } else if (wasPaused) {
            // Resuming from TPS=0: the timer may have been reset (schedule() called) after pauseGame(),
            // which clears the paused state, so resume() would be a no-op. Use resetTurnTimeout() to
            // unconditionally schedule the next turn, then update state to GAME_RUNNING.
            lifecycleManager.serverState = ServerState.GAME_RUNNING
            broadcastGameResumedToObservers()
            resetTurnTimeout()
        }
        // If changing between two nonzero TPS values while already running, do nothing:
        // onNextTurn() picks up the new TPS at the next tick deadline. Calling resetTurnTimeout() here
        // would schedule an extra immediate
        // turn on the timer thread, racing with any in-progress turn and causing a double-turn.
    }

    /**
     * Called by [GameServerConnectionListener] on the WebSocket thread when a controller updates a bot's policy.
     * Updates the debug-graphics enable flag in both the participant registry and the live model.
     * @param botPolicyUpdate the policy update containing the bot id and the new debugging flag.
     */
    internal fun handleBotPolicyUpdate(botPolicyUpdate: BotPolicyUpdate) {
        val botId = BotId(botPolicyUpdate.botId)

        // Treat null as "no change" for each field (ADR-034: both fields are optional).
        botPolicyUpdate.debuggingEnabled?.let { enabled ->
            participantRegistry.setDebugGraphicsEnabled(botId, enabled)
            modelUpdater?.setDebugEnabled(botId, enabled)
        }

        botPolicyUpdate.breakpointEnabled?.let { enabled ->
            participantRegistry.setBreakpointEnabled(botId, enabled)

            // If breakpoint mode is being disabled while the server is paused waiting for this bot:
            // issue a SkippedTurnEvent, remove the bot from the waiting set, and if the set is now
            // empty, resume and process the turn.
            if (!enabled && lifecycleManager.breakpointPausedForBots.remove(botId)) {
                val skippedTurn = SkippedTurnEvent().also {
                    it.type = Message.Type.SKIPPED_TURN_EVENT
                    it.turnNumber = lastTickTurnNumber + 1
                }
                val json = gson.toJson(skippedTurn)
                val conn = participantRegistry.participantIds.entries.firstOrNull { it.value == botId }?.key
                if (conn != null) {
                    connectionHandler.send(conn, json)
                }

                if (lifecycleManager.breakpointPausedForBots.isEmpty()) {
                    // Re-enable connection-lost detection now that the bot's JVM is running again.
                    connectionHandler.setConnectionLostTimeout(DEFAULT_CONNECTION_LOST_TIMEOUT_SECS)
                    lifecycleManager.resumeGame()
                    broadcastGameResumedToObservers()
                    resetTurnTimeout()
                    lifecycleManager.turnTimeoutTimer?.notifyReady()
                }
            }
        }
    }

    private fun cleanupAfterGameStopped() {
        lifecycleManager.stopTimers()
        participantRegistry.clear()
        botIntents.clear()
        botsThatSentIntent.clear()
        modelUpdater = null
        // Restore connection-lost detection in case the game ended while paused at a breakpoint.
        connectionHandler.setConnectionLostTimeout(DEFAULT_CONNECTION_LOST_TIMEOUT_SECS)
        lifecycleManager.breakpointPausedForBots.clear()
    }

    private fun transferDebugGraphicsFlagToModel() {
        participantRegistry.debugGraphicsEnableMap.forEach { (botId, isEnabled) ->
            modelUpdater?.setDebugEnabled(botId, isEnabled)
        }
    }

    /**
     * Called by [GameServerConnectionListener] when a controller enables debug mode (ADR-033).
     * In debug mode, the server pauses after each turn instead of auto-advancing.
     */
    internal fun handleEnableDebugMode() {
        log.info("Enabling debug mode")
        lifecycleManager.debugMode = true
    }

    /**
     * Called by [GameServerConnectionListener] when a controller disables debug mode.
     * The server returns to normal auto-advancing behavior.
     */
    internal fun handleDisableDebugMode() {
        log.info("Disabling debug mode")
        lifecycleManager.debugMode = false
    }

    private fun broadcastGameAborted() {
        broadcaster.broadcastToObserverAndControllers(GameAbortedEvent().also {
            it.type = Message.Type.GAME_ABORTED_EVENT
        })
    }

    private fun broadcastGamePausedToObservers(pauseCause: GamePausedEventForObserver.PauseCause) {
        broadcaster.broadcastToObserverAndControllers(GamePausedEventForObserver().also {
            it.type = Message.Type.GAME_PAUSED_EVENT_FOR_OBSERVER
            it.pauseCause = pauseCause
        })
    }

    private fun broadcastGameResumedToObservers() {
        broadcaster.broadcastToObserverAndControllers(GameResumedEventForObserver().also {
            it.type = Message.Type.GAME_RESUMED_EVENT_FOR_OBSERVER
        })
    }

    private fun getResultsForBot(botId: BotId): ResultsForBot = resultsBuilder.buildResultsForBot(botId)

    internal fun getResultsForObservers(): List<ResultsForObserver> = resultsBuilder.buildResultsForObservers()
}

package core

import dev.robocode.tankroyale.schema.BotAddress
import dev.robocode.tankroyale.schema.BotHandshake
import dev.robocode.tankroyale.schema.GameSetup
import dev.robocode.tankroyale.schema.TickEventForBot
import dev.robocode.tankroyale.schema.TickEventForObserver
import dev.robocode.tankroyale.server.connection.ConnectionHandler
import dev.robocode.tankroyale.server.core.GameLifecycleManager
import dev.robocode.tankroyale.server.core.GameServer
import dev.robocode.tankroyale.server.core.MessageBroadcaster
import dev.robocode.tankroyale.server.core.ModelUpdater
import dev.robocode.tankroyale.server.core.ParticipantRegistry
import dev.robocode.tankroyale.server.core.ServerConfig
import dev.robocode.tankroyale.server.event.BotDeathEvent
import dev.robocode.tankroyale.server.model.BotId
import dev.robocode.tankroyale.server.model.MutableBot
import dev.robocode.tankroyale.server.model.MutableRound
import dev.robocode.tankroyale.server.model.MutableTurn
import dev.robocode.tankroyale.server.model.Point
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.java_websocket.WebSocket

class EnemyCountTest : FunSpec({
    tags(Tag("PRO-020"))
    tags(Tag("Integration"))

    /** Three bots on team 7, two on team 9, and one without a team. */
    val teams = mapOf("a1" to 7, "a2" to 7, "a3" to 7, "b1" to 9, "b2" to 9, "solo" to null)

    test("testPRO020_IntegrationPositive_countsLivingBotsOutsideTheTeam").config(tags = setOf(Tag("Positive"))) {
        val counts = mapOf("a1" to 3, "a2" to 3, "a3" to 3, "b1" to 4, "b2" to 4, "solo" to 5)

        sendTurn(teams, destroyed = emptySet()) shouldBe EnemyCounts(bots = counts, observer = counts)
    }

    test("testPRO020_IntegrationNegative_doesNotCountLivingTeammatesOfADestroyedBot").config(tags = setOf(Tag("Negative"))) {
        val counts = mapOf("a1" to 3, "a2" to 3, "a3" to 3, "b1" to 3, "b2" to 3, "solo" to 4)

        sendTurn(teams, destroyed = setOf("a1")) shouldBe EnemyCounts(bots = counts, observer = counts)
    }

    test("testPRO020_IntegrationNegative_doesNotCountThemInALaterTurnEither").config(tags = setOf(Tag("Negative"))) {
        val counts = mapOf("a1" to 3, "a2" to 3, "a3" to 3, "b1" to 3, "b2" to 3, "solo" to 4)

        // The destroyed bot has no events in this turn, so it is not sent the turn itself
        sendTurn(teams, destroyed = setOf("a1"), justNow = false) shouldBe EnemyCounts(bots = counts - "a1", observer = counts)
    }

    test("testPRO020_IntegrationNegative_doesNotCountADestroyedTeamOrBotWithoutATeam").config(tags = setOf(Tag("Negative"))) {
        val counts = mapOf("a1" to 0, "a2" to 0, "a3" to 0, "b1" to 3, "b2" to 3, "solo" to 3)

        sendTurn(teams, destroyed = setOf("b1", "b2", "solo")) shouldBe EnemyCounts(bots = counts, observer = counts)
    }
})

private data class EnemyCounts(val bots: Map<String, Int>, val observer: Map<String, Int>)

/**
 * Starts a battle and returns the numbers of enemies the server sends for a turn when the given bots are destroyed,
 * either in that turn or, if not [justNow], in an earlier one.
 */
private fun sendTurn(teams: Map<String, Int?>, destroyed: Set<String>, justNow: Boolean = true): EnemyCounts {
    val sockets = teams.keys.associateWith { mockk<WebSocket>(relaxed = true) }
    val connectionHandler = mockk<ConnectionHandler>(relaxed = true)
    every { connectionHandler.mapToBotSockets(any()) } returns sockets.values.toList()
    every { connectionHandler.getBotHandshakes() } returns sockets.entries.associate { (name, socket) ->
        socket to BotHandshake().also {
            it.sessionId = name
            it.name = name
            it.version = "1.0"
            it.authors = listOf("Test")
            it.teamId = teams[name]
        }
    }
    val broadcaster = mockk<MessageBroadcaster>(relaxed = true)
    val participants = ParticipantRegistry(connectionHandler)
    val lifecycle = GameLifecycleManager()
    val server = GameServer(
        config = ServerConfig(
            port = 7654,
            gameTypes = setOf("classic"),
            controllerSecrets = emptySet(),
            botSecrets = emptySet(),
            initialPositionEnabled = false,
            tps = 30
        ),
        connectionHandler = connectionHandler,
        participantRegistry = participants,
        lifecycleManager = lifecycle,
        broadcaster = broadcaster,
        resultsBuilder = mockk(relaxed = true)
    )
    server.handleStartGame(gameSetup(), List(teams.size) { BotAddress() })
    participants.populateParticipantMap() // as when all bots are ready
    lifecycle.stopTimers()

    val ids: Map<String, BotId> = sockets.mapValues { (_, socket) -> participants.participantIds.getValue(socket) }
    val names = ids.entries.associate { (name, id) -> id.value to name }
    val deadIds = destroyed.map { ids.getValue(it) }.toSet()

    val toBots = mutableMapOf<String, Int>()
    val toObserver = mutableMapOf<String, Int>()
    every { broadcaster.send(any(), any()) } answers {
        val socket = firstArg<WebSocket>()
        (secondArg<Any>() as? TickEventForBot)?.let { tick ->
            toBots[sockets.entries.first { it.value === socket }.key] = tick.botState.enemyCount
        }
    }
    every { broadcaster.broadcastToObserverAndControllers(any()) } answers {
        (firstArg<Any>() as? TickEventForObserver)?.botStates?.forEach { toObserver[names.getValue(it.id)] = it.enemyCount }
    }

    server.modelUpdater = mockk<ModelUpdater>(relaxed = true).also { updater ->
        ids.values.forEach { id -> every { updater.isAlive(id) } returns (id !in deadIds) }
    }
    val turn = MutableTurn(turnNumber = 2)
    ids.values.forEach { id ->
        turn.bots += MutableBot(
            id = id, position = Point(100.0 * id.value, 100.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0,
            energy = if (id in deadIds) -1.0 else 100.0
        )
    }
    // A destroyed bot is only sent a turn that has events for it
    if (justNow) deadIds.forEach { turn.addPublicBotEvent(BotDeathEvent(turn.turnNumber, it)) }
    server.onNextTick(MutableRound(roundNumber = 1, turns = mutableListOf(turn)))

    return EnemyCounts(toBots, toObserver)
}

private fun gameSetup() = GameSetup().apply {
    gameType = "classic"
    arenaWidth = 800
    arenaHeight = 600
    minNumberOfParticipants = 2
    maxNumberOfParticipants = 10
    numberOfRounds = 1
    gunCoolingRate = 0.1
    maxInactivityTurns = 450
    turnTimeout = 30_000
    readyTimeout = 1_000_000
    defaultTurnsPerSecond = 30
    isArenaWidthLocked = false
    isArenaHeightLocked = false
    isMinNumberOfParticipantsLocked = false
    isMaxNumberOfParticipantsLocked = false
    isNumberOfRoundsLocked = false
    isGunCoolingRateLocked = false
    isMaxInactivityTurnsLocked = false
    isTurnTimeoutLocked = false
    isReadyTimeoutLocked = false
}

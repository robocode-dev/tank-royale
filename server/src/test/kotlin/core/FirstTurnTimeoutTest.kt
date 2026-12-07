package core

import dev.robocode.tankroyale.common.rules.DEFAULT_FIRST_TURN_TIMEOUT_MICROS
import dev.robocode.tankroyale.schema.BotAddress
import dev.robocode.tankroyale.schema.BotHandshake
import dev.robocode.tankroyale.schema.GameSetup
import dev.robocode.tankroyale.schema.Message
import dev.robocode.tankroyale.schema.TickEventForBot
import dev.robocode.tankroyale.server.connection.ConnectionHandler
import dev.robocode.tankroyale.server.connection.firstTurnTimeoutError
import dev.robocode.tankroyale.server.core.GameLifecycleManager
import dev.robocode.tankroyale.server.core.GameServer
import dev.robocode.tankroyale.server.core.MessageBroadcaster
import dev.robocode.tankroyale.server.core.ParticipantRegistry
import dev.robocode.tankroyale.server.core.ServerConfig
import dev.robocode.tankroyale.server.core.ServerState
import dev.robocode.tankroyale.server.mapper.GameSetupMapper
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.every
import io.mockk.mockk
import org.java_websocket.WebSocket
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds

class FirstTurnTimeoutTest : FunSpec({

    fun schemaSetup(turnTimeoutMicros: Int, firstTurnTimeoutMicros: Int?) = GameSetup().apply {
        gameType = "classic"
        arenaWidth = 800
        arenaHeight = 600
        minNumberOfParticipants = 2
        maxNumberOfParticipants = 10
        numberOfRounds = 3
        gunCoolingRate = 0.1
        maxInactivityTurns = 450
        turnTimeout = turnTimeoutMicros
        firstTurnTimeout = firstTurnTimeoutMicros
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

    /**
     * Runs a game with two bots that never send an intent, so every turn lasts its full deadline, and returns the
     * milliseconds between the ticks of turns 1 and 2, 2 and 3, and 3 and 4 of the first round.
     */
    fun tickGapsMillis(turnTimeoutMicros: Int, firstTurnTimeoutMicros: Int): List<Double> {
        val connectionHandler = mockk<ConnectionHandler>(relaxed = true)
        val participantRegistry = ParticipantRegistry(connectionHandler)
        val lifecycleManager = GameLifecycleManager()
        val broadcaster = mockk<MessageBroadcaster>(relaxed = true)
        val tickSentAt = ConcurrentHashMap<Int, Long>()
        every { broadcaster.send(any(), any<Message>()) } answers {
            val msg = secondArg<Message>()
            if (msg is TickEventForBot && msg.roundNumber == 1) tickSentAt.putIfAbsent(msg.turnNumber, System.nanoTime())
        }
        val gameServer = GameServer(
            config = ServerConfig(
                port = 7654, gameTypes = setOf("classic"), controllerSecrets = emptySet(), botSecrets = emptySet(),
                initialPositionEnabled = false, tps = -1
            ),
            connectionHandler = connectionHandler,
            participantRegistry = participantRegistry,
            lifecycleManager = lifecycleManager,
            broadcaster = broadcaster,
            resultsBuilder = mockk(relaxed = true)
        )
        val bot1 = mockk<WebSocket>(relaxed = true)
        val bot2 = mockk<WebSocket>(relaxed = true)
        every { connectionHandler.mapToBotSockets(any()) } returns listOf(bot1, bot2)
        every { connectionHandler.getBotHandshakes() } returns mapOf(
            bot1 to BotHandshake().also { it.name = "Bot1"; it.version = "1.0"; it.gameTypes = listOf("classic") },
            bot2 to BotHandshake().also { it.name = "Bot2"; it.version = "1.0"; it.gameTypes = listOf("classic") },
        )
        try {
            gameServer.handleStartGame(
                schemaSetup(turnTimeoutMicros, firstTurnTimeoutMicros),
                listOf(mockk<BotAddress>(), mockk<BotAddress>())
            )
            gameServer.handleBotReady(bot1)
            gameServer.handleBotReady(bot2)
            lifecycleManager.serverState shouldBe ServerState.GAME_RUNNING

            val giveUpAt = System.nanoTime() + 5_000_000_000L
            while (tickSentAt[4] == null && System.nanoTime() < giveUpAt) Thread.sleep(5)
        } finally {
            gameServer.handleAbortGame()
        }
        tickSentAt[4] shouldNotBe null
        return (1..3).map { (tickSentAt.getValue(it + 1) - tickSentAt.getValue(it)) / 1_000_000.0 }
    }

    test("PRO-017: Positive: the server waits for the first-turn timeout in turn 1 and the turn timeout after it")
        .config(tags = setOf(Tag("PRO-017"))) {
            val (turn1, turn2, turn3) = tickGapsMillis(turnTimeoutMicros = 10_000, firstTurnTimeoutMicros = 400_000)
            (turn1 >= 380.0) shouldBe true
            (turn2 < 200.0) shouldBe true
            (turn3 < 200.0) shouldBe true
        }

    test("PRO-017: Negative: a first-turn timeout equal to the turn timeout gives turn 1 no extra time")
        .config(tags = setOf(Tag("PRO-017"))) {
            val (turn1, _, _) = tickGapsMillis(turnTimeoutMicros = 10_000, firstTurnTimeoutMicros = 10_000)
            (turn1 < 200.0) shouldBe true
        }

    test("PRO-017: Positive: turn 1 of every round gets the first-turn timeout and later turns the turn timeout")
        .config(tags = setOf(Tag("PRO-017"))) {
            val setup = GameSetupMapper.map(schemaSetup(turnTimeoutMicros = 30_000, firstTurnTimeoutMicros = 250_000))
            setup.turnTimeoutFor(1) shouldBe 250.milliseconds
            setup.turnTimeoutFor(2) shouldBe 30.milliseconds
            setup.turnTimeoutFor(1000) shouldBe 30.milliseconds
        }

    test("PRO-018: Positive: an omitted first-turn timeout becomes the default, or the turn timeout when longer")
        .config(tags = setOf(Tag("PRO-018"))) {
            val usual = GameSetupMapper.map(schemaSetup(turnTimeoutMicros = 30_000, firstTurnTimeoutMicros = null))
            usual.effectiveFirstTurnTimeout shouldBe DEFAULT_FIRST_TURN_TIMEOUT_MICROS.microseconds
            GameSetupMapper.map(usual).firstTurnTimeout shouldBe DEFAULT_FIRST_TURN_TIMEOUT_MICROS

            val slow = GameSetupMapper.map(schemaSetup(turnTimeoutMicros = 500_000, firstTurnTimeoutMicros = null))
            slow.effectiveFirstTurnTimeout shouldBe 500.milliseconds
        }

    test("PRO-018: Positive: a first-turn timeout equal to or above the turn timeout is accepted")
        .config(tags = setOf(Tag("PRO-018"))) {
            firstTurnTimeoutError(schemaSetup(turnTimeoutMicros = 30_000, firstTurnTimeoutMicros = 30_000)) shouldBe null
            firstTurnTimeoutError(schemaSetup(turnTimeoutMicros = 30_000, firstTurnTimeoutMicros = 300_000)) shouldBe null
            firstTurnTimeoutError(schemaSetup(turnTimeoutMicros = 30_000, firstTurnTimeoutMicros = null)) shouldBe null
        }

    test("PRO-018: Negative: a first-turn timeout below the turn timeout is rejected")
        .config(tags = setOf(Tag("PRO-018"))) {
            firstTurnTimeoutError(schemaSetup(turnTimeoutMicros = 30_000, firstTurnTimeoutMicros = 29_999)) shouldBe
                "firstTurnTimeout must be >= turnTimeout"
        }
})

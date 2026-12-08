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
import io.kotest.assertions.withClue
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

    tags(Tag("Unit"))

    fun schemaSetup(
        turnTimeoutMicros: Int, firstTurnTimeoutMicros: Int?, rounds: Int = 3, participants: Int = 2,
    ) = GameSetup().apply {
        gameType = "classic"
        arenaWidth = 800
        arenaHeight = 600
        minNumberOfParticipants = participants
        maxNumberOfParticipants = 10
        numberOfRounds = rounds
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
     * Runs a game with bots that never send an intent, so every turn lasts its full deadline, and returns the
     * nanosecond time each (round, turn) tick was sent, until [until] has been sent or five seconds have passed.
     * With a single bot every round ends in its turn 1, so each tick is the turn 1 of a new round.
     */
    fun tickTimes(
        turnTimeoutMicros: Int,
        firstTurnTimeoutMicros: Int,
        botCount: Int,
        rounds: Int,
        until: Pair<Int, Int>,
        tps: Int = -1,
    ): Map<Pair<Int, Int>, Long> {
        val connectionHandler = mockk<ConnectionHandler>(relaxed = true)
        val participantRegistry = ParticipantRegistry(connectionHandler)
        val lifecycleManager = GameLifecycleManager()
        val broadcaster = mockk<MessageBroadcaster>(relaxed = true)
        val tickSentAt = ConcurrentHashMap<Pair<Int, Int>, Long>()
        every { broadcaster.send(any(), any<Message>()) } answers {
            val msg = secondArg<Message>()
            if (msg is TickEventForBot) tickSentAt.putIfAbsent(msg.roundNumber to msg.turnNumber, System.nanoTime())
        }
        val gameServer = GameServer(
            config = ServerConfig(
                port = 7654, gameTypes = setOf("classic"), controllerSecrets = emptySet(), botSecrets = emptySet(),
                initialPositionEnabled = false, tps = tps
            ),
            connectionHandler = connectionHandler,
            participantRegistry = participantRegistry,
            lifecycleManager = lifecycleManager,
            broadcaster = broadcaster,
            resultsBuilder = mockk(relaxed = true)
        )
        val bots = (1..botCount).map { mockk<WebSocket>(relaxed = true) }
        every { connectionHandler.mapToBotSockets(any()) } returns bots
        every { connectionHandler.getBotHandshakes() } returns bots.mapIndexed { i, bot ->
            bot to BotHandshake().also { it.name = "Bot${i + 1}"; it.version = "1.0"; it.gameTypes = listOf("classic") }
        }.toMap()
        try {
            gameServer.handleStartGame(
                schemaSetup(turnTimeoutMicros, firstTurnTimeoutMicros, rounds, participants = botCount),
                bots.map { mockk<BotAddress>() }
            )
            bots.forEach { gameServer.handleBotReady(it) }
            lifecycleManager.serverState shouldBe ServerState.GAME_RUNNING

            val giveUpAt = System.nanoTime() + 5_000_000_000L
            while (tickSentAt[until] == null && System.nanoTime() < giveUpAt) Thread.sleep(5)
        } finally {
            gameServer.handleAbortGame()
        }
        tickSentAt[until] shouldNotBe null
        return tickSentAt
    }

    /** Milliseconds between the ticks of turns 1 and 2, 2 and 3, and 3 and 4 of round 1 in a two-bot game. */
    fun tickGapsMillis(turnTimeoutMicros: Int, firstTurnTimeoutMicros: Int): List<Double> {
        val times = tickTimes(turnTimeoutMicros, firstTurnTimeoutMicros, botCount = 2, rounds = 3, until = 1 to 4)
        return (1..3).map { (times.getValue(1 to it + 1) - times.getValue(1 to it)) / 1_000_000.0 }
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

    test("PRO-017: Positive: the server waits for the first-turn timeout in turn 1 of a later round too")
        .config(tags = setOf(Tag("PRO-017"))) {
            // A single bot ends every round in its turn 1, so the gap after each tick is that round's turn-1 deadline
            val times = tickTimes(
                turnTimeoutMicros = 10_000, firstTurnTimeoutMicros = 300_000, botCount = 1, rounds = 4, until = 4 to 1
            )
            val round2Gap = (times.getValue(3 to 1) - times.getValue(2 to 1)) / 1_000_000.0
            val round3Gap = (times.getValue(4 to 1) - times.getValue(3 to 1)) / 1_000_000.0
            (round2Gap >= 280.0) shouldBe true
            (round3Gap >= 280.0) shouldBe true
        }

    test("PRO-017: Positive: at a finite TPS the turns after a long turn 1 keep their visual delay")
        .config(tags = setOf(Tag("PRO-017"))) {
            // At 20 TPS a tick lasts 50 ms. Turn 1 waits 300 ms for its first-turn timeout; the turns after it must
            // still be paced near 50 ms apart instead of running at once to catch up with the schedule.
            val times = tickTimes(
                turnTimeoutMicros = 10_000, firstTurnTimeoutMicros = 300_000, botCount = 2, rounds = 1,
                until = 1 to 6, tps = 20,
            )
            val gaps = (2..5).map { (times.getValue(1 to it + 1) - times.getValue(1 to it)) / 1_000_000.0 }
            withClue("gaps in ms between the ticks of turns 2 to 6: $gaps") {
                gaps.all { it >= 35.0 } shouldBe true
            }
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

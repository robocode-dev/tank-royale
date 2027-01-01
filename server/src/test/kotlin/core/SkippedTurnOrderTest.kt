package core

import com.google.gson.Gson
import com.google.gson.JsonObject
import dev.robocode.tankroyale.schema.BotAddress
import dev.robocode.tankroyale.schema.BotHandshake
import dev.robocode.tankroyale.schema.BotIntent
import dev.robocode.tankroyale.schema.BotPolicyUpdate
import dev.robocode.tankroyale.schema.GameSetup
import dev.robocode.tankroyale.server.connection.ClientWebSocketsHandler
import dev.robocode.tankroyale.server.connection.ConnectionHandler
import dev.robocode.tankroyale.server.connection.IConnectionListener
import dev.robocode.tankroyale.server.core.GameLifecycleManager
import dev.robocode.tankroyale.server.core.GameServer
import dev.robocode.tankroyale.server.core.MessageBroadcaster
import dev.robocode.tankroyale.server.core.ModelUpdater
import dev.robocode.tankroyale.server.core.ParticipantRegistry
import dev.robocode.tankroyale.server.core.ServerConfig
import dev.robocode.tankroyale.server.core.ServerSetup
import dev.robocode.tankroyale.server.core.ServerState
import dev.robocode.tankroyale.server.model.MutableBot
import dev.robocode.tankroyale.server.model.MutableRound
import dev.robocode.tankroyale.server.model.MutableTurn
import dev.robocode.tankroyale.server.model.Point
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.java_websocket.WebSocket
import org.java_websocket.exceptions.WebsocketNotConnectedException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A bot is told of a skipped turn before it gets the turn that follows (PRO-021). */
class SkippedTurnOrderTest : FunSpec({
    tags(Tag("PRO-021"))
    tags(Tag("Integration"))

    test("testPRO021_IntegrationPositive_theNoticeOfASkippedTurnComesBeforeTheNextTurn").config(tags = setOf(Tag("Positive"))) {
        val server = BusyServer()
        server.use {
            it.sendTurn(2)
            it.sendTurn(3)
        }
        server.sentTo("slow") shouldBe listOf("SkippedTurnEvent 1", "TickEventForBot 2", "SkippedTurnEvent 2", "TickEventForBot 3")
    }

    test("testPRO021_IntegrationNegative_aBotThatIsInTimeGetsNoNotice").config(tags = setOf(Tag("Negative"))) {
        val server = BusyServer()
        server.use { it.sendTurn(2) }
        server.sentTo("fast") shouldBe listOf("TickEventForBot 2")
    }

    test("testPRO021_IntegrationNegative_aBotTheServerNoLongerWaitsForGetsOneNotice").config(tags = setOf(Tag("Negative"))) {
        val server = BusyServer()
        server.use {
            it.sendTurn(2)
            it.stopWaitingAtBreakpoint("slow")
            it.sendTurn(3)
        }
        server.sentTo("slow") shouldBe listOf("SkippedTurnEvent 1", "TickEventForBot 2", "SkippedTurnEvent 2", "TickEventForBot 3")
    }

    test("testPRO021_IntegrationNegative_aClosedConnectionDoesNotStopTheTurnForTheOthers").config(tags = setOf(Tag("Negative"))) {
        val server = BusyServer()
        server.use {
            it.closeConnection("slow")
            it.sendTurn(2)
        }
        server.sentTo("fast") shouldBe listOf("TickEventForBot 2")
        verify(exactly = 1) { server.listener.onBotLeft(server.socket("slow"), any()) }
    }
})

/** A server in a battle with two bots, where every thread of the pool is busy until the server is closed. */
private class BusyServer : AutoCloseable {
    val listener = mockk<IConnectionListener>(relaxed = true)
    private val sockets = listOf("slow", "fast").associateWith { mockk<WebSocket>(relaxed = true) }
    private val sent = sockets.keys.associateWith { CopyOnWriteArrayList<String>() }
    private val handler = ClientWebSocketsHandler(ServerSetup(), listener, emptySet(), emptySet(), false, false) { _, _ -> }
    private val release = CountDownLatch(1)
    private val lifecycle = GameLifecycleManager()
    private val participants: ParticipantRegistry
    private val server: GameServer

    init {
        sockets.values.forEach(::join)
        val connectionHandler = mockk<ConnectionHandler>(relaxed = true)
        every { connectionHandler.mapToBotSockets(any()) } returns sockets.values.toList()
        every { connectionHandler.getBotHandshakes() } returns sockets.entries.associate { (name, socket) ->
            socket to BotHandshake().also {
                it.sessionId = name
                it.name = name
                it.version = "1.0"
                it.authors = listOf("Test")
            }
        }
        every { connectionHandler.send(any(), any()) } answers { handler.send(firstArg(), secondArg()) }
        participants = ParticipantRegistry(connectionHandler)
        server = GameServer(
            config = ServerConfig(
                port = 7654, gameTypes = setOf("classic"), controllerSecrets = emptySet(), botSecrets = emptySet(),
                initialPositionEnabled = false, tps = 30
            ),
            connectionHandler = connectionHandler,
            participantRegistry = participants,
            lifecycleManager = lifecycle,
            broadcaster = MessageBroadcaster(connectionHandler, Gson()),
            resultsBuilder = mockk(relaxed = true)
        )
        server.handleStartGame(gameSetup(), List(sockets.size) { BotAddress() })
        participants.populateParticipantMap() // as when all bots are ready
        lifecycle.stopTimers()
        lifecycle.serverState = ServerState.GAME_RUNNING
        server.modelUpdater = mockk<ModelUpdater>(relaxed = true).also { every { it.isAlive(any()) } returns true }

        sockets.forEach { (name, socket) ->
            every { socket.send(any<String>()) } answers {
                val message = Gson().fromJson(firstArg<String>(), JsonObject::class.java)
                sent.getValue(name) += "${message["type"].asString} ${message["turnNumber"].asInt}"
            }
        }
        occupyThePool()
    }

    fun socket(name: String) = sockets.getValue(name)

    fun sentTo(name: String) = sent.getValue(name).toList()

    fun closeConnection(name: String) {
        every { socket(name).send(any<String>()) } throws WebsocketNotConnectedException()
    }

    /** The fast bot sends its orders, the slow one does not, and the server goes on to the given turn. */
    fun sendTurn(turnNumber: Int) {
        server.handleBotIntent(socket("fast"), BotIntent())
        val turn = MutableTurn(turnNumber)
        participants.participantIds.values.forEach { id ->
            turn.bots += MutableBot(
                id = id, position = Point(100.0 * id.value, 100.0), direction = 0.0, gunDirection = 0.0,
                radarDirection = 0.0, energy = 100.0
            )
        }
        server.onNextTick(MutableRound(roundNumber = 1, turns = mutableListOf(turn)))
    }

    /** The server waits for the bot at a breakpoint when a controller turns breakpoint mode off for it. */
    fun stopWaitingAtBreakpoint(name: String) {
        val botId = participants.participantIds.getValue(socket(name))
        lifecycle.breakpointPausedForBots += botId
        lifecycle.pauseGame()
        server.handleBotPolicyUpdate(BotPolicyUpdate().also {
            it.botId = botId.value
            it.breakpointEnabled = false
        })
        check(lifecycle.serverState == ServerState.GAME_RUNNING) { "The game goes on" }
    }

    /** Lets the pool go on, and waits for what is left in it. */
    override fun close() {
        release.countDown()
        handler.close()
    }

    private fun join(socket: WebSocket) {
        var handshake: String? = null
        every { socket.send(any<String>()) } answers { handshake = firstArg() }
        handler.onOpen(socket, mockk(relaxed = true))
        verify(timeout = 5_000) { socket.send(any<String>()) }
        handler.onMessage(socket, JsonObject().apply {
            addProperty("type", "BotHandshake")
            addProperty("sessionId", Gson().fromJson(requireNotNull(handshake), JsonObject::class.java)["sessionId"].asString)
            addProperty("name", "Bot")
            addProperty("version", "1.0")
            add("authors", Gson().toJsonTree(listOf("Test")))
        }.toString())
        verify(timeout = 5_000) { listener.onBotJoined(socket, any()) }
    }

    private fun occupyThePool() {
        val threads = Runtime.getRuntime().availableProcessors()
        val busy = CountDownLatch(threads)
        every { listener.onException(any(), any()) } answers {
            busy.countDown()
            release.await(30, TimeUnit.SECONDS)
        }
        repeat(threads) { handler.onError(null, IllegalStateException("keeps a thread busy")) }
        check(busy.await(10, TimeUnit.SECONDS)) { "The pool still has a free thread" }
    }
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

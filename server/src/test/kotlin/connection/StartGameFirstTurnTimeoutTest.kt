package connection

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import dev.robocode.tankroyale.schema.GameSetup
import dev.robocode.tankroyale.server.connection.ClientWebSocketsHandler
import dev.robocode.tankroyale.server.connection.IConnectionListener
import dev.robocode.tankroyale.server.core.ServerSetup
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.mockk.clearMocks
import io.mockk.mockk
import io.mockk.verify
import org.java_websocket.WebSocket

/**
 * Sends start-game requests through the WebSocket handler, so the check that refuses a first turn shorter than the
 * other turns is exercised where the server enforces it, not only through its helper function.
 */
class StartGameFirstTurnTimeoutTest : FunSpec({
    tags(Tag("Unit"))

    val listener = mockk<IConnectionListener>(relaxed = true)
    val handler = ClientWebSocketsHandler(
        setup = ServerSetup(setOf("classic")),
        listener = listener,
        controllerSecrets = emptySet(),
        botSecrets = emptySet(),
        debugModeSupported = false,
        breakpointModeSupported = false,
        broadcastFunction = { _, _ -> },
    )

    beforeTest { clearMocks(listener) }
    afterSpec { handler.close() }

    fun startGame(turnTimeoutMicros: Int, firstTurnTimeoutMicros: Int): String {
        val gameSetup = GameSetup().apply {
            gameType = "classic"
            arenaWidth = 800
            arenaHeight = 600
            minNumberOfParticipants = 2
            maxNumberOfParticipants = 10
            numberOfRounds = 1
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
        return JsonObject().apply {
            addProperty("type", "StartGame")
            add("gameSetup", Gson().toJsonTree(gameSetup))
            add("botAddresses", JsonArray().apply {
                add(JsonObject().apply { addProperty("host", "localhost"); addProperty("port", 50001) })
                add(JsonObject().apply { addProperty("host", "localhost"); addProperty("port", 50002) })
            })
        }.toString()
    }

    test("testPRO018_UnitNegative_startGameWithAFirstTurnShorterThanTheOtherTurnsIsRefused")
        .config(tags = setOf(Tag("PRO-018"))) {
        val socket = mockk<WebSocket>(relaxed = true)

        handler.onMessage(socket, startGame(turnTimeoutMicros = 30_000, firstTurnTimeoutMicros = 29_999))

        verify(timeout = 1_000) {
            listener.onException(socket, match { it is IllegalArgumentException && it.message!!.contains("firstTurnTimeout") })
        }
        verify(exactly = 0) { listener.onStartGame(any(), any(), any()) }
    }

    test("testPRO018_UnitPositive_startGameWithAFirstTurnEqualToTheOtherTurnsIsAccepted")
        .config(tags = setOf(Tag("PRO-018"))) {
        val socket = mockk<WebSocket>(relaxed = true)

        handler.onMessage(socket, startGame(turnTimeoutMicros = 30_000, firstTurnTimeoutMicros = 30_000))

        verify(timeout = 1_000) {
            listener.onStartGame(match { it.firstTurnTimeout == 30_000 }, any(), false)
        }
    }
})

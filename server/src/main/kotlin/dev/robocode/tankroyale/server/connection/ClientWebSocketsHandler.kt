package dev.robocode.tankroyale.server.connection

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonSyntaxException
import dev.robocode.tankroyale.common.rules.CURRENT_BEHAVIOR_VERSION
import dev.robocode.tankroyale.common.util.Version
import dev.robocode.tankroyale.schema.*
import dev.robocode.tankroyale.server.core.ServerSetup
import dev.robocode.tankroyale.server.core.StatusCode
import dev.robocode.tankroyale.server.rules.MAX_INBOUND_TEXT_BYTES
import org.java_websocket.WebSocket
import org.java_websocket.exceptions.WebsocketNotConnectedException
import org.java_websocket.handshake.ClientHandshake
import org.slf4j.LoggerFactory
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ClientWebSocketsHandler(
    private val setup: ServerSetup,
    private val listener: IConnectionListener,
    private val controllerSecrets: Set<String>,
    private val botSecrets: Set<String>,
    private val debugModeSupported: Boolean,
    private val breakpointModeSupported: Boolean,
    private val broadcastFunction: (clientSockets: Collection<WebSocket>, message: String) -> Unit
) : IClientWebSocketObserver, Closeable {

    companion object {
        private const val MISSING_SESSION_ID = "Missing session id"
        private const val INVALID_SECRET = "Invalid secret"
    }

    private val log = LoggerFactory.getLogger(this::class.java)

    private val allSockets = ConcurrentHashMap.newKeySet<WebSocket>()

    private val botSockets = ConcurrentHashMap.newKeySet<WebSocket>()
    private val observerSockets = ConcurrentHashMap.newKeySet<WebSocket>()
    private val controllerSockets = ConcurrentHashMap.newKeySet<WebSocket>()

    private val sessionIds = ConcurrentHashMap<WebSocket, String /* sessionId */>()

    private val botHandshakes = ConcurrentHashMap<WebSocket, BotHandshake>()
    private val observerHandshakes = ConcurrentHashMap<WebSocket, ObserverHandshake>()
    private val controllerHandshakes = ConcurrentHashMap<WebSocket, ControllerHandshake>()

    private val executorService = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())

    // A late bot sends two intents right after each other, and the newer one must not overtake the older
    private val incoming = OrderedTasks<WebSocket>(executorService)

    private val gson = Gson()

    private var currentGameSetup: GameSetup? = null

    override fun close() {
        shutdownAndAwaitTermination(executorService)
    }

    override fun onOpen(clientSocket: WebSocket, handshake: ClientHandshake) {
        addSocketAndSendServerHandshake(clientSocket)
    }

    override fun onClose(clientSocket: WebSocket, code: Int, reason: String, remote: Boolean) {
        removeSocket(clientSocket)
    }

    override fun onMessage(clientSocket: WebSocket, message: String) {
        if (message.toByteArray(StandardCharsets.UTF_8).size > MAX_INBOUND_TEXT_BYTES) {
            clientSocket.close(1009 /* RFC 6455 message too big */, "Text message exceeds $MAX_INBOUND_TEXT_BYTES UTF-8 bytes")
            return
        }
        processMessage(clientSocket, message)
    }

    override fun onError(clientSocket: WebSocket?, exception: Exception) {
        handleException(clientSocket, exception)
    }

    private fun addSocketAndSendServerHandshake(clientSocket: WebSocket) {
        allSockets += clientSocket

        ServerHandshake().apply {
            type = Message.Type.SERVER_HANDSHAKE
            name = "Robocode Tank Royale server"
            sessionId = generateAndStoreSessionId(clientSocket)
            variant = "Tank Royale"
            version = Version.version
            behaviorVersion = CURRENT_BEHAVIOR_VERSION
            gameTypes = setup.gameTypes
            gameSetup = currentGameSetup
            features = Features().apply {
                 debugMode = debugModeSupported
                 breakpointMode = breakpointModeSupported
             }
        }.also {
            send(clientSocket, Gson().toJson(it))
        }
    }

    private fun removeSocket(clientSocket: WebSocket) {
        closeSocket(clientSocket)
    }

    private fun processMessage(clientSocket: WebSocket, message: String) {
        incoming.submit(clientSocket) {
            try {
                gson.fromJson(message, JsonObject::class.java)["type"]?.let { jsonType ->
                    try {
                        val type = Message.Type.fromValue(jsonType.asString)

                        log.debug("Handling message: {}", type)
                        when (type) {
                            Message.Type.BOT_INTENT -> handleIntent(clientSocket, message)
                            Message.Type.BOT_HANDSHAKE -> handleBotHandshake(clientSocket, message)
                            Message.Type.OBSERVER_HANDSHAKE -> handleObserverHandshake(clientSocket, message)
                            Message.Type.CONTROLLER_HANDSHAKE -> handleControllerHandshake(clientSocket, message)
                            Message.Type.BOT_READY -> handleBotReady(clientSocket)
                            Message.Type.START_GAME -> handleStartGame(clientSocket, message)
                            Message.Type.STOP_GAME -> handleStopGame()
                            Message.Type.PAUSE_GAME -> handlePauseGame()
                            Message.Type.RESUME_GAME -> handleResumeGame()
                            Message.Type.NEXT_TURN -> handleNextTurn()
                            Message.Type.CHANGE_TPS -> handleChangeTps(message)
                            Message.Type.BOT_POLICY_UPDATE -> handleBotPolicyUpdated(message)
                            Message.Type.ENABLE_DEBUG_MODE -> handleEnableDebugMode()
                            Message.Type.DISABLE_DEBUG_MODE -> handleDisableDebugMode()
                            else -> handleException(
                                clientSocket,
                                IllegalStateException("Unhandled message type: $type")
                            )
                        }
                    } catch (ex: IllegalArgumentException) {
                        log.error("Failed to parse message type '{}'. Raw message: {}. {} message types are defined.",
                            jsonType.asString,
                            message.take(200),
                            Message.Type.entries.size)
                        log.debug("Available message types: {}",
                            Message.Type.entries.joinToString(", ") { it.value() })
                        handleException(
                            clientSocket,
                            IllegalStateException(
                                "Unhandled message type: ${jsonType.asString}. This may indicate a schema generation issue or bot sending unexpected message format.",
                                ex
                            )
                        )
                    }
                }
            } catch (exception: JsonSyntaxException) {
                log.error("Invalid message: $message", exception)
                handleException(clientSocket, exception)
            } catch (exception: RuntimeException) {
                log.error("Unexpected error processing message: $message", exception)
                clientSocket.close(1011 /* RFC 6455 unexpected condition */, exception.message)
            }
        }
    }

    fun getBotSockets(): Set<WebSocket> = botSockets.toSet()

    fun getObserverAndControllerSockets(): Set<WebSocket> = observerSockets.union(controllerSockets)

    fun getBotHandshakes(): Map<WebSocket, BotHandshake> = botHandshakes

    private fun shutdownAndAwaitTermination(pool: ExecutorService) {
        pool.apply {
            shutdown() // Disable new tasks from being submitted
            try {
                if (!awaitTermination(5, TimeUnit.SECONDS)) {
                    shutdownNow()
                    if (!awaitTermination(5, TimeUnit.SECONDS)) {
                        log.warn("Pool did not terminate")
                    }
                }
            } catch (_: InterruptedException) {
                shutdownNow()
                Thread.currentThread().interrupt()
            }
        }
    }

    override fun send(clientSocket: WebSocket, message: String) {
        log.debug("Send to: client: {}, message: {}", clientSocket.remoteSocketAddress, message)

        try {
            clientSocket.send(message)
        } catch (_: WebsocketNotConnectedException) {
            // The listener can end the game, which the sender may be in the middle of
            executorService.submit { closeSocket(clientSocket) }
        }
    }

    override fun broadcast(clientSockets: Collection<WebSocket>, message: String) {
        log.debug("Broadcast to clients: message: {}", message)

        broadcastFunction(clientSockets, message)
    }

    private fun closeSocket(clientSocket: WebSocket) {
        allSockets -= clientSocket
        when {
            botSockets.remove(clientSocket) -> handleBotLeft(clientSocket)
            observerSockets.remove(clientSocket) -> handleObserverLeft(clientSocket)
            controllerSockets.remove(clientSocket) -> handleControllerLeft(clientSocket)
        }
        sessionIds.remove(clientSocket)
    }

    private fun handleBotLeft(clientSocket: WebSocket) {
        botHandshakes[clientSocket]?.let {
            listener.onBotLeft(clientSocket, it)
        }
        botHandshakes -= clientSocket
    }

    private fun handleObserverLeft(clientSocket: WebSocket) {
        observerHandshakes[clientSocket]?.let {
            listener.onObserverLeft(clientSocket, it)
        }
        observerHandshakes -= clientSocket
    }

    private fun handleControllerLeft(clientSocket: WebSocket) {
        controllerHandshakes[clientSocket]?.let {
            listener.onControllerLeft(clientSocket, it)
        }
        controllerHandshakes -= clientSocket
    }

    private fun generateAndStoreSessionId(clientSocket: WebSocket): String {
        val sessionId = generateSessionId()
        check(!sessionIds.values.contains(sessionId)) {
            "Generated session id has been generated before. It must be unique"
        }
        sessionIds[clientSocket] = sessionId
        return sessionId
    }

    private fun generateSessionId(): String {
        val uuid = UUID.randomUUID()
        val byteBuffer = ByteBuffer.wrap(ByteArray(16))
        byteBuffer.putLong(uuid.mostSignificantBits)
        byteBuffer.putLong(uuid.leastSignificantBits)
        return Base64.getEncoder().withoutPadding().encodeToString(byteBuffer.array())
    }

    private fun handleIntent(clientSocket: WebSocket, message: String) {
        botHandshakes[clientSocket]?.let { botHandshake ->
            try {
                TeamMessagePolicy.validate(gson.fromJson(message, JsonObject::class.java))
            } catch (exception: IllegalArgumentException) {
                clientSocket.close(1008 /* RFC 6455 policy violation */, exception.message)
                return
            }
            val intent = gson.fromJson(message, BotIntent::class.java)
            listener.onBotIntent(clientSocket, botHandshake, intent)
        }
    }

    private fun handleBotHandshake(clientSocket: WebSocket, message: String) {
        gson.fromJson(message, BotHandshake::class.java).apply {
            if (sessionId.isNullOrBlank() || !sessionIds.values.contains(sessionId)) {
                log.info("Ignoring bot missing session id: $name, version: $version")
                clientSocket.close(StatusCode.POLICY_VIOLATION.value, MISSING_SESSION_ID)

            } else if (botSecrets.isNotEmpty() && !botSecrets.contains(secret)) {
                log.info("Ignoring bot using invalid secret: $name, version: $version")
                clientSocket.close(StatusCode.POLICY_VIOLATION.value, INVALID_SECRET)

            } else {
                botSockets += clientSocket
                botHandshakes[clientSocket] = this
                listener.onBotJoined(clientSocket, this)
            }
        }
    }

    private fun handleObserverHandshake(clientSocket: WebSocket, message: String) {
        gson.fromJson(message, ObserverHandshake::class.java).apply {
            if (sessionId.isNullOrBlank() || !sessionIds.values.contains(sessionId)) {
                log.info("Ignoring observer missing session id: $name, version: $version")
                clientSocket.close(StatusCode.POLICY_VIOLATION.value, MISSING_SESSION_ID)

            } else if (controllerSecrets.isNotEmpty() && !controllerSecrets.contains(secret)) {
                log.info("Ignoring observer using invalid secret: name: $name, version: $version")
                clientSocket.close(StatusCode.POLICY_VIOLATION.value, INVALID_SECRET)

            } else {
                observerSockets += clientSocket
                observerHandshakes[clientSocket] = this
                listener.onObserverJoined(clientSocket, this)
            }
        }
    }

    private fun handleControllerHandshake(clientSocket: WebSocket, message: String) {
        gson.fromJson(message, ControllerHandshake::class.java).apply {
            if (sessionId.isNullOrBlank() || !sessionIds.values.contains(sessionId)) {
                log.info("Ignoring controller missing session id: $name, version: $version")
                clientSocket.close(StatusCode.POLICY_VIOLATION.value, MISSING_SESSION_ID)

            } else if (controllerSecrets.isNotEmpty() && !controllerSecrets.contains(secret)) {
                log.info("Ignoring controller using invalid secret: name: $name, version: $version")
                clientSocket.close(StatusCode.POLICY_VIOLATION.value, INVALID_SECRET)

            } else {
                controllerSockets += clientSocket
                controllerHandshakes[clientSocket] = this
                listener.onControllerJoined(clientSocket, this)
            }
        }
    }

    private fun handleBotReady(clientSocket: WebSocket) {
        log.debug("Processing BotReady from {}", clientSocket.remoteSocketAddress)
        botHandshakes[clientSocket]?.let { botHandshake ->
            listener.onBotReady(clientSocket, botHandshake)
        }
    }

    private fun handleStartGame(clientSocket: WebSocket, message: String) {
        gson.fromJson(message, StartGame::class.java).apply {
            val validationError = validateStartGame(gameSetup, botAddresses)
            if (validationError != null) {
                log.warn("Rejecting start-game request: {}", validationError)
                handleException(clientSocket, IllegalArgumentException(validationError))
                return@apply
            }
            currentGameSetup = gameSetup
            listener.onStartGame(gameSetup, botAddresses, debugMode == true)
        }
    }

    private fun validateStartGame(gameSetup: GameSetup?, botAddresses: List<BotAddress>?): String? {
        if (gameSetup == null) return "gameSetup is required"
        if (botAddresses.isNullOrEmpty()) return "botAddresses must not be empty"
        if ((gameSetup.numberOfRounds ?: 0) < 1) return "numberOfRounds must be >= 1"
        if ((gameSetup.arenaWidth ?: 0) <= 0) return "arenaWidth must be > 0"
        if ((gameSetup.arenaHeight ?: 0) <= 0) return "arenaHeight must be > 0"
        if ((gameSetup.minNumberOfParticipants ?: 0) < 1) return "minNumberOfParticipants must be >= 1"
        if ((gameSetup.turnTimeout ?: 0) <= 0) return "turnTimeout must be > 0"
        if ((gameSetup.readyTimeout ?: 0) <= 0) return "readyTimeout must be > 0"
        firstTurnTimeoutError(gameSetup)?.let { return it }
        if (gameSetup.gameType !in setup.gameTypes) return "unsupported gameType: ${gameSetup.gameType}"
        return null
    }

    private fun handleStopGame() {
        executorService.submit(listener::onAbortGame)
    }

    private fun handlePauseGame() {
        executorService.submit(listener::onPauseGame)
    }

    private fun handleResumeGame() {
        executorService.submit(listener::onResumeGame)
    }

    private fun handleNextTurn() {
        executorService.submit(listener::onNextTurn)
    }

    private fun handleChangeTps(message: String) {
        executorService.submit {
            gson.fromJson(message, ChangeTps::class.java).apply {
                listener.onChangeTps(tps)
            }
        }
    }

    private fun handleBotPolicyUpdated(message: String) {
        executorService.submit {
            gson.fromJson(message, BotPolicyUpdate::class.java).apply {
                listener.onBotPolicyUpdated(this)
            }
        }
    }

    private fun handleEnableDebugMode() {
        executorService.submit(listener::onEnableDebugMode)
    }

    private fun handleDisableDebugMode() {
        executorService.submit(listener::onDisableDebugMode)
    }

    private fun handleException(clientSocket: WebSocket?, exception: Exception) {
        log.error("Web socket error", exception)
        executorService.submit {
            listener.onException(clientSocket, exception)
        }
    }
}

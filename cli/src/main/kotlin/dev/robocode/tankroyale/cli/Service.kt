package dev.robocode.tankroyale.cli

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.concurrent.Executors

/**
 * The local service: it takes the requests of the commands and hands them to the [operations]. It starts programs, so it
 * listens on this computer only and answers only a request that names it as its host, comes from no web page and carries
 * the [key].
 */
internal class Service(private val operations: BattleOperations, private val key: String, port: Int = 0) : AutoCloseable {

    private val http = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0)

    val port: Int get() = http.address.port

    /** When the last request that was let in arrived, in nanoseconds of the system's clock. */
    @Volatile
    var lastRequestNanos: Long = System.nanoTime()
        private set

    init {
        http.executor = Executors.newCachedThreadPool { Thread(it, "service-request").apply { isDaemon = true } }
        http.createContext("/") { exchange ->
            try {
                handle(exchange)
            } catch (e: Exception) {
                runCatching { send(exchange, 500, Answer("failed", message = "The service failed: ${e.message}")) }
            } finally {
                exchange.close()
            }
        }
    }

    fun start() = http.start()

    override fun close() = http.stop(0)

    private fun handle(exchange: HttpExchange) {
        // Read also when the request is refused, or the caller sees a broken connection instead of the refusal.
        val body = exchange.requestBody.readNBytes(MAX_BODY_BYTES)
        refusal(exchange)?.let { return send(exchange, 403, Answer("refused", message = it)) }
        lastRequestNanos = System.nanoTime()
        val path = exchange.requestURI.path
        val isPost = exchange.requestMethod == "POST"
        val answer = when {
            path == "/ping" -> Answer("pong")
            path == "/status" -> operations.status()
            path == "/result" -> operations.result()
            path == "/stop" && isPost -> operations.stop()
            path == "/start" && isPost -> start(body)
            else -> return send(exchange, 404, Answer("refused", message = "There is no such request."))
        }
        send(exchange, 200, answer)
        lastRequestNanos = System.nanoTime()
    }

    /** Why the request is not let in, or null when it is. */
    private fun refusal(exchange: HttpExchange): String? {
        val headers = exchange.requestHeaders
        // A foreign name that was made to point at this computer is not this service.
        if (headers.getFirst("Host") !in setOf("127.0.0.1:$port", "localhost:$port")) return "The request does not name this service as its host."
        // A browser names the page a request comes from. The commands send none.
        if (headers.getFirst("Origin") != null) return "The request comes from a web page."
        val given = headers.getFirst(KEY_HEADER).orEmpty().toByteArray()
        if (!MessageDigest.isEqual(given, key.toByteArray())) return "The request does not have the key of this service."
        return null
    }

    private fun start(body: ByteArray): Answer = try {
        val request = runCatching { Json.parseToJsonElement(String(body, Charsets.UTF_8)).jsonObject }
            .getOrElse { throw BadInput("The request is not JSON.") }
        val folders = runCatching { request.getValue("folders").jsonArray.map { Path.of(it.jsonPrimitive.content) } }
            .getOrElse { throw BadInput("The request names no bot folders.") }
        if (folders.isEmpty()) throw BadInput("Name at least one bot folder.")
        val gameType = (request["gameType"] as? JsonPrimitive)?.content ?: "classic"
        val setup = SetupRequest.setup(gameType, request["setup"] as? JsonObject ?: JsonObject(emptyMap()))
        val seconds = (request["connectTimeoutSeconds"] as? JsonPrimitive)?.intOrNull ?: DEFAULT_CONNECT_SECONDS
        if (seconds !in 1..MAX_CONNECT_SECONDS) throw BadInput("The time to wait for the bots must be from 1 to $MAX_CONNECT_SECONDS seconds.")
        operations.start(folders, setup, Duration.ofSeconds(seconds.toLong()))
    } catch (bad: BadInput) {
        Answer("bad-input", message = bad.message)
    }

    private fun send(exchange: HttpExchange, status: Int, answer: Answer) {
        val bytes = buildJsonObject {
            put("outcome", answer.outcome)
            answer.message?.let { put("message", it) }
            put("battle", answer.battle ?: kotlinx.serialization.json.JsonNull)
        }.toString().toByteArray()
        exchange.responseHeaders.set("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    companion object {
        const val KEY_HEADER = "X-Tank-Royale-Key"
        const val DEFAULT_CONNECT_SECONDS = 30
        const val MAX_CONNECT_SECONDS = 600
        private const val MAX_BODY_BYTES = 1_000_000

        fun newKey(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })

        /**
         * Runs the service in [home] until it has had no battle and no request for [idle]. Returns at once when another
         * service already runs there.
         */
        fun run(home: Home, idle: Duration) {
            FileChannel.open(home.lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
                channel.tryLock() ?: return
                val battles = Battles(home)
                Service(battles, newKey()).use { service ->
                    service.start()
                    val address = ServiceAddress(service.port, service.key, ProcessHandle.current().pid())
                    home.writeService(address)
                    try {
                        while (battles.isBusy || System.nanoTime() - service.lastRequestNanos < idle.toNanos()) Thread.sleep(IDLE_CHECK_MILLIS)
                    } finally {
                        home.forgetService(address)
                    }
                }
            }
        }

        private const val IDLE_CHECK_MILLIS = 500L
    }
}

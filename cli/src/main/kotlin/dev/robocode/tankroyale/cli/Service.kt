package dev.robocode.tankroyale.cli

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import dev.robocode.tankroyale.common.util.Version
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

    /**
     * The address that shows the running battle in a browser, or null when none runs. The key is the battle's own and is
     * after the `#`, which a browser never sends to a server. It is another than the key of the commands, because an
     * address is easily copied.
     */
    val watchUrl: String? get() = operations.watched()?.let { "http://127.0.0.1:$port/?version=${Version.version}#${it.key}" }

    private fun handle(exchange: HttpExchange) {
        // Read also when the request is refused, or the caller sees a broken connection instead of the refusal.
        val body = exchange.requestBody.readNBytes(MAX_BODY_BYTES)
        if (exchange.requestURI.path !in COMMAND_PATHS) return page(exchange)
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

    // ---- the page that shows the battle -------------------------------------------------------------------------------

    /**
     * Hands out the web client and tells it which server the battle is on, the way the Swing client does. The files are
     * public. The server and its secret are given only to a page that has the key from the address it was opened with.
     */
    private fun page(exchange: HttpExchange) {
        val headers = exchange.responseHeaders
        headers["X-Content-Type-Options"] = "nosniff"
        headers["Referrer-Policy"] = "no-referrer"
        headers["Cache-Control"] = "no-store"
        headers["Content-Security-Policy"] = "default-src 'self'; connect-src 'self' ws: wss:; " +
            "style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"

        // Another name for this computer means that a foreign web page has pointed its own name here.
        if (exchange.requestHeaders.getFirst("Host") != "127.0.0.1:$port") return exchange.sendResponseHeaders(403, -1)
        val path = exchange.requestURI.path
        if (path != "/session" && path != "/show") {
            return if (exchange.requestMethod == "GET") sendFile(exchange, path) else exchange.sendResponseHeaders(405, -1)
        }
        // The key is that of the battle that runs now. The address of an earlier battle opens nothing.
        val watched = operations.watched()
        val given = exchange.requestHeaders.getFirst("Authorization").orEmpty().toByteArray()
        if (watched == null || !MessageDigest.isEqual(given, "Bearer ${watched.key}".toByteArray())) return exchange.sendResponseHeaders(403, -1)
        lastRequestNanos = System.nanoTime()
        when {
            // Only this page shows the battle, so it never has to wait for another place to let go of it.
            path == "/show" && exchange.requestMethod == "POST" -> exchange.sendResponseHeaders(204, -1)
            path == "/session" && exchange.requestMethod == "GET" -> follow(exchange, watched)
            else -> exchange.sendResponseHeaders(405, -1)
        }
    }

    /** Tells the page which server to follow, and holds the request open until the page is closed or another battle has begun. */
    private fun follow(exchange: HttpExchange, watched: Watched) {
        val hello = buildJsonObject {
            put("type", "hello")
            put("page", 1)
            put("server", buildJsonObject {
                put("url", watched.serverUrl)
                put("secret", watched.serverSecret)
            })
        }
        try {
            exchange.responseHeaders["Content-Type"] = "application/x-ndjson"
            exchange.sendResponseHeaders(200, 0)
            var line = hello.toString()
            // The page of one battle is told nothing of the next, which has a key of its own.
            while (operations.watched().let { it == null || it.key == watched.key }) {
                // Without news it sends an empty line, which fails when the page is gone.
                exchange.responseBody.write("$line\n".toByteArray())
                exchange.responseBody.flush()
                line = ""
                Thread.sleep(PAGE_HEARTBEAT_MILLIS)
                // A page that is left open after the battle does not keep the service.
                if (operations.isBusy) lastRequestNanos = System.nanoTime()
            }
        } catch (_: java.io.IOException) {
            // The page has been closed.
        }
    }

    private fun sendFile(exchange: HttpExchange, requested: String) {
        val path = if (requested == "/") "/index.html" else requested
        val type = CONTENT_TYPES[path.substringAfterLast('.')]
        val content = if (type == null || !SAFE_PATH.matches(path)) null
        else javaClass.getResourceAsStream("/web-client$path")?.use { it.readBytes() }
        if (content == null) return exchange.sendResponseHeaders(404, -1)
        exchange.responseHeaders["Content-Type"] = type
        exchange.sendResponseHeaders(200, content.size.toLong())
        exchange.responseBody.write(content)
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
            put("battle", answer.battle?.let(::withWatch) ?: kotlinx.serialization.json.JsonNull)
        }.toString().toByteArray()
        exchange.responseHeaders.set("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    /** A battle that runs is given the address that shows it in a browser. */
    private fun withWatch(battle: JsonObject): JsonObject =
        watchUrl?.takeIf { (battle["state"] as? JsonPrimitive)?.content == BattleState.RUNNING.text }
            ?.let { url -> JsonObject(battle + ("watch" to buildJsonObject { put("url", url) })) } ?: battle

    companion object {
        const val KEY_HEADER = "X-Tank-Royale-Key"
        const val DEFAULT_CONNECT_SECONDS = 30
        const val MAX_CONNECT_SECONDS = 600
        private const val MAX_BODY_BYTES = 1_000_000
        private const val PAGE_HEARTBEAT_MILLIS = 1000L
        private val COMMAND_PATHS = setOf("/ping", "/status", "/result", "/stop", "/start")
        private val SAFE_PATH = Regex("(/\\w[\\w.-]*)+")
        private val CONTENT_TYPES = mapOf(
            "html" to "text/html; charset=utf-8", "js" to "text/javascript; charset=utf-8", "css" to "text/css; charset=utf-8",
            "woff2" to "font/woff2", "wav" to "audio/wav", "txt" to "text/plain; charset=utf-8",
        )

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

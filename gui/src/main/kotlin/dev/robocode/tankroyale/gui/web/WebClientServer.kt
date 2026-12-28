package dev.robocode.tankroyale.gui.web

import dev.robocode.tankroyale.common.util.Version
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import dev.robocode.tankroyale.gui.player.ReplayPosition
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** The Tank Royale server a page follows the battles on. An empty secret means that the server asks for none. */
data class ServerAddress(val url: String, val secret: String)

/**
 * Serves the web client to browsers on this computer, and keeps track of which page shows the battle.
 *
 * Every page holds a request open for as long as it is there, which is how a closed page is noticed. At most one page
 * shows the battle. The others rest and hold nothing open, because a browser allows few open requests to one server.
 *
 * Any web page the player visits can send requests to a server on the same computer. The address and secret of the
 * Tank Royale server, and the recording that is played, are therefore given only to a page that knows the random key in the address it was opened with.
 *
 * @param address the server the Swing client uses now.
 * @param handOver leaves the recording to a page that is ready to play it, and tells which turn to go on from.
 * @param onShowingChanged is told, on any thread, that [isPageShowing] has changed.
 */
class WebClientServer(
    private var address: ServerAddress,
    private val handOver: () -> ReplayPosition? = { null },
    private val onShowingChanged: () -> Unit,
) : AutoCloseable {

    private class Page(val id: Int) {
        val messages = LinkedBlockingQueue<JsonObject>()
    }

    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

    private val threads = Executors.newCachedThreadPool { Thread(it, "web-client").apply { isDaemon = true } }
    private val http = HttpServer.create(InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 0), 0)
    private val host = "127.0.0.1:${http.address.port}"

    private val lock = Any()
    private val pages = mutableMapOf<Int, Page>()
    private var nextPageId = 1
    private var showing: Page? = null

    /** The number tells recordings apart, also when the same file is played again. */
    private class Recording(val number: Int, val file: File)

    private var recording: Recording? = null
    private var recordings = 0

    /** Where the page that shows the recording has told that it is, until the Swing client has [taken][takeReached] it. */
    @Volatile
    var reached: ReplayPosition? = null
        private set

    init {
        http.executor = threads
        http.createContext("/") { exchange ->
            try {
                handle(exchange)
            } finally {
                exchange.close()
            }
        }
        http.start()
    }

    /**
     * The address to open in a browser. The page starts with the language and the sound given here, and passes the version
     * on to those who give feedback. The key is after the `#`, which a browser never sends to a server.
     */
    fun pageUrl(language: String, isSoundOn: Boolean, volume: Int) =
        "http://$host/?lang=$language&sound=${if (isSoundOn) "on" else "off"}&volume=$volume&version=${Version.version}#$key"

    /** A page shows the battle. */
    val isPageShowing: Boolean get() = synchronized(lock) { showing != null }

    /** Takes the battle back from the page that shows it. */
    fun stopShowing() = change { showing = null }

    /** Tells the pages when the Swing client has begun to use another server. */
    fun useServer(newAddress: ServerAddress) {
        synchronized(lock) {
            if (newAddress == address) return
            address = newAddress
            pages.values.forEach { it.messages += message("server") { putServer(newAddress) } }
        }
    }

    /** Tells the pages which recording the Swing client plays, or that it plays none. */
    fun useRecording(file: File?) {
        synchronized(lock) {
            if (file == null && recording == null) return
            recording = file?.let { Recording(++recordings, it) }
            reached = null
            pages.values.forEach { it.messages += message("recording") { putRecording(recording) } }
        }
    }

    /** Where the page had come to in the recording. It is told once. */
    fun takeReached(): ReplayPosition? = reached.also { reached = null }

    override fun close() {
        http.stop(0)
        threads.shutdownNow()
    }

    private fun handle(exchange: HttpExchange) {
        val headers = exchange.responseHeaders
        headers["X-Content-Type-Options"] = "nosniff"
        headers["Referrer-Policy"] = "no-referrer"
        headers["Cache-Control"] = "no-store"
        headers["Content-Security-Policy"] = "default-src 'self'; connect-src 'self' ws: wss:; " +
                "style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"

        // Another name for this computer means that a foreign web page has pointed its own name here.
        if (exchange.requestHeaders.getFirst("Host") != host) return exchange.answer(403)
        when (exchange.requestURI.path) {
            "/session" -> ifAllowed(exchange, "GET") { follow(exchange) }
            "/show" -> ifAllowed(exchange, "POST") { show(exchange) }
            "/recording" -> ifAllowed(exchange, "GET") { sendRecording(exchange) }
            "/reached" -> ifAllowed(exchange, "POST") { noteReached(exchange) }
            else -> if (exchange.requestMethod == "GET") sendFile(exchange) else exchange.answer(405)
        }
    }

    private fun ifAllowed(exchange: HttpExchange, method: String, action: () -> Unit) {
        val given = exchange.requestHeaders.getFirst("Authorization").orEmpty().toByteArray()
        when {
            !MessageDigest.isEqual(given, "Bearer $key".toByteArray()) -> exchange.answer(403)
            exchange.requestMethod != method -> exchange.answer(405)
            else -> action()
        }
    }

    private fun show(exchange: HttpExchange) {
        val query = exchange.query()
        val number = query["recording"]?.toIntOrNull()
        // A page that has a live battle or an earlier recording is told of the new one, and asks again when it has it.
        val isKnown = change {
            pages[query["page"]?.toIntOrNull()]?.takeIf { recording?.number == number }?.also { showing = it } != null
        }
        val position = if (isKnown && number != null) handOver() else null
        if (position == null) return exchange.answer(if (isKnown) 204 else 404)
        val answer = """{"turn":${position.turn},"paused":${position.isPaused}}""".toByteArray()
        exchange.responseHeaders["Content-Type"] = "application/json"
        exchange.sendResponseHeaders(200, answer.size.toLong())
        exchange.responseBody.write(answer)
    }

    private fun sendRecording(exchange: HttpExchange) {
        val number = exchange.query()["number"]?.toIntOrNull()
        val file = synchronized(lock) { recording?.takeIf { it.number == number }?.file }
        val content = try {
            file?.inputStream()
        } catch (_: IOException) {
            null // it has been removed since
        } ?: return exchange.answer(404)
        content.use {
            exchange.responseHeaders["Content-Type"] = "application/octet-stream"
            exchange.sendResponseHeaders(200, 0)
            it.copyTo(exchange.responseBody)
        }
    }

    private fun noteReached(exchange: HttpExchange) {
        val query = exchange.query()
        val turn = query["turn"]?.toIntOrNull()
        val isNoted = synchronized(lock) {
            (turn != null && showing != null && showing?.id == query["page"]?.toIntOrNull()
                    && recording != null && recording?.number == query["recording"]?.toIntOrNull()).also {
                if (it) reached = ReplayPosition(turn!!, query["paused"] == "true")
            }
        }
        exchange.answer(if (isNoted) 204 else 404)
    }

    private fun HttpExchange.query() = requestURI.query.orEmpty().split('&')
        .associate { it.substringBefore('=') to it.substringAfter('=', "") }

    /** Sends messages to a page, one on each line, until it is closed or has to rest. */
    private fun follow(exchange: HttpExchange) {
        val page = synchronized(lock) {
            pages.values.filter { it != showing }.forEach(::rest)
            Page(nextPageId++).also {
                it.messages += message("hello") {
                    put("page", it.id)
                    putServer(address)
                    putRecording(recording)
                }
                pages[it.id] = it
            }
        }
        try {
            exchange.responseHeaders["Content-Type"] = "application/x-ndjson"
            exchange.sendResponseHeaders(200, 0)
            do {
                // Without news it sends an empty line, which fails when the page is gone.
                val message = page.messages.poll(HEARTBEAT_MILLIS, TimeUnit.MILLISECONDS)
                exchange.responseBody.write("${message ?: ""}\n".toByteArray())
                exchange.responseBody.flush()
            } while (message != REST)
        } catch (_: IOException) {
            // The page has been closed.
        } finally {
            change {
                pages -= page.id
                if (showing == page) showing = null
            }
        }
    }

    /** Changes the pages. The page that no longer shows the battle rests, and the listener hears if it matters. */
    private fun <T> change(action: () -> T): T {
        val (result, before, after) = synchronized(lock) {
            val before = showing
            val result = action()
            if (before != null && before != showing) rest(before)
            Triple(result, before != null, showing != null)
        }
        if (before != after) onShowingChanged()
        return result
    }

    private fun rest(page: Page) {
        pages -= page.id
        page.messages += REST
    }

    private fun sendFile(exchange: HttpExchange) {
        val path = exchange.requestURI.path.let { if (it == "/") "/index.html" else it }
        val type = CONTENT_TYPES[path.substringAfterLast('.')]
        val content = if (type == null || !SAFE_PATH.matches(path)) null
        else javaClass.getResourceAsStream("/web-client$path")?.use { it.readBytes() }
        if (content == null) return exchange.answer(404)

        exchange.responseHeaders["Content-Type"] = type
        exchange.sendResponseHeaders(200, content.size.toLong())
        exchange.responseBody.write(content)
    }

    private fun HttpExchange.answer(status: Int) = sendResponseHeaders(status, -1)

    private companion object {
        const val HEARTBEAT_MILLIS = 1000L
        val REST = buildJsonObject { put("type", "rest") }
        val SAFE_PATH = Regex("(/\\w[\\w.-]*)+")
        val CONTENT_TYPES = mapOf(
            "html" to "text/html; charset=utf-8", "js" to "text/javascript; charset=utf-8", "css" to "text/css; charset=utf-8",
            "woff2" to "font/woff2", "wav" to "audio/wav", "txt" to "text/plain; charset=utf-8",
        )

        fun message(type: String, content: JsonObjectBuilder.() -> Unit) = buildJsonObject {
            put("type", type)
            content()
        }

        fun JsonObjectBuilder.putServer(address: ServerAddress) = putJsonObject("server") {
            put("url", address.url)
            if (address.secret.isNotEmpty()) put("secret", address.secret)
        }

        fun JsonObjectBuilder.putRecording(recording: Recording?) {
            if (recording != null) putJsonObject("recording") {
                put("number", recording.number)
                put("name", recording.file.name)
            }
        }
    }
}

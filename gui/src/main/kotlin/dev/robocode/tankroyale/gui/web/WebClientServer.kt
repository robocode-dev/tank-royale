package dev.robocode.tankroyale.gui.web

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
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
 * Tank Royale server are therefore given only to a page that knows the random key in the address it was opened with.
 *
 * @param serverAddress gives the server the Swing client uses now.
 * @param onShowingChanged is told, on any thread, when a page begins and stops showing the battle.
 */
class WebClientServer(
    private val serverAddress: () -> ServerAddress,
    private val onShowingChanged: (isPageShowing: Boolean) -> Unit,
) : AutoCloseable {

    private class Page(val id: Int) {
        val messages = LinkedBlockingQueue<JsonObject>()
        var address: ServerAddress? = null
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

    /** The address to open in a browser. The key is after the `#`, which a browser never sends to a server. */
    fun pageUrl(language: String) = "http://$host/?lang=$language#$key"

    /** Takes the battle back from the page that shows it. */
    fun stopShowing() = change { showing = null }

    /** Tells the pages when the Swing client has begun to use another server. */
    fun updateServerAddress() {
        val address = serverAddress()
        synchronized(lock) {
            pages.values.filter { it.address != address }.forEach {
                it.address = address
                it.messages += message("server", address)
            }
        }
    }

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
        val id = exchange.requestURI.query.orEmpty().removePrefix("page=").toIntOrNull()
        val isKnown = change { pages[id]?.also { showing = it } != null }
        exchange.answer(if (isKnown) 204 else 404)
    }

    /** Sends messages to a page, one on each line, until it is closed or has to rest. */
    private fun follow(exchange: HttpExchange) {
        val address = serverAddress()
        val page = synchronized(lock) {
            pages.values.filter { it != showing }.forEach(::rest)
            Page(nextPageId++).also {
                it.address = address
                it.messages += message("hello", address, it.id)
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
        if (before != after) onShowingChanged(after)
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
            "woff2" to "font/woff2", "mp3" to "audio/mpeg", "txt" to "text/plain; charset=utf-8",
        )

        fun message(type: String, address: ServerAddress, page: Int? = null) = buildJsonObject {
            put("type", type)
            page?.let { put("page", it) }
            putJsonObject("server") {
                put("url", address.url)
                if (address.secret.isNotEmpty()) put("secret", address.secret)
            }
        }
    }
}

package dev.robocode.tankroyale.gui.web

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Does what the web client does in a browser, from the address it is opened with. */
class TestPage(address: String) : AutoCloseable {
    private val origin = address.substringBefore("/?")
    private val key = address.substringAfter("#")
    private val session = request("session")
    private val messages = LinkedBlockingQueue<JsonObject>()

    /** The page's number and the server's address, as the page was told them. */
    val hello: JsonObject

    init {
        thread(isDaemon = true) {
            runCatching {
                session.inputStream.bufferedReader().forEachLine {
                    if (it.isNotBlank()) messages += Json.parseToJsonElement(it).jsonObject
                }
            }
        }
        hello = checkNotNull(next()) { "The page heard nothing" }
    }

    val server get() = hello.getValue("server").jsonObject.mapValues { it.value.jsonPrimitive.content }

    /** The next message, or null if there is none for a while. */
    fun next(millis: Long = 3000): JsonObject? = messages.poll(millis, TimeUnit.MILLISECONDS)

    fun nextType() = next()?.get("type")?.jsonPrimitive?.content

    fun show(): Int = request("show?page=${hello["page"]}", "POST").responseCode

    /** The number of the recording in a message, or null if the Swing client plays none. */
    fun numberIn(message: JsonObject?) = message?.get("recording")?.jsonObject?.get("number")?.jsonPrimitive?.int

    /** The answer when the page is ready to play a recording, such as `{"turn":12,"paused":false}`. */
    fun take(recording: Int?): String? = request("show?page=${hello["page"]}&recording=$recording", "POST")
        .run { if (responseCode == 200) inputStream.bufferedReader().readText() else null }

    fun contentOf(recording: Int?): String? = request("recording?number=$recording")
        .run { if (responseCode == 200) inputStream.bufferedReader().readText() else null }

    fun tellReached(recording: Int?, turn: Int, isPaused: Boolean): Int =
        request("reached?page=${hello["page"]}&recording=$recording&turn=$turn&paused=$isPaused", "POST").responseCode

    override fun close() = session.disconnect()

    private fun request(path: String, method: String = "GET") = open("$origin/$path", method, key)

    companion object {
        fun open(address: String, method: String = "GET", key: String? = null) =
            (URI(address).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 3000
                key?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
    }
}

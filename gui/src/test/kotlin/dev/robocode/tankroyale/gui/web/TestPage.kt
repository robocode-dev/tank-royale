package dev.robocode.tankroyale.gui.web

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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

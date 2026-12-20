package dev.robocode.tankroyale.gui.test

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import dev.robocode.tankroyale.botproject.TreeHash
import dev.robocode.tankroyale.rumble.Catalog
import dev.robocode.tankroyale.rumble.CatalogBot
import dev.robocode.tankroyale.rumble.RumbleEnvironment
import dev.robocode.tankroyale.rumble.RumbleEnvironments
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json

/**
 * A local stand-in for the parts of GitHub the Rumble screens read: the bot repository's head commit, its catalog, its
 * files and its archive. It listens on the loopback address only and is reached through the `rumble.github` setting.
 * The catalog is built from the library's own types and holds one test bot whose files are [botFiles]. The first
 * [catalogFailures] catalog reads answer with a server error, so a screen can show its failure and recover.
 */
internal class FixtureGitHub(
    private val environment: RumbleEnvironment = RumbleEnvironments.TEST,
    catalogFailures: Int = 0,
) : AutoCloseable {
    val commit = "c0ffee".padEnd(40, '0')
    val botName = "FixtureBot"
    val botVersion = "1.0.0"
    val botPath = "bots/java/$botName"

    /** The test bot exactly as the catalog describes it: a real bot directory with its configuration, script and source. */
    val botFiles: Map<String, ByteArray> = mapOf(
        "$botName.json" to """
            {
              "name": "$botName",
              "version": "$botVersion",
              "authors": ["Window Test"],
              "description": "A bot that only the window tests download.",
              "license": "MIT",
              "platform": "JVM",
              "programmingLang": "Java"
            }
        """.trimIndent().toByteArray(),
        "$botName.sh" to "#!/bin/sh\njava -cp ../lib/* $botName.java\n".toByteArray(),
        "$botName.cmd" to "java -cp ../lib/* $botName.java\r\n".toByteArray(),
        "$botName.java" to "public class $botName {\n    public static void main(String[] args) {}\n}\n".toByteArray(),
    )

    private val bot = CatalogBot(
        botName, botVersion, "JVM", botPath, TreeHash.of(botFiles), "window-test", listOf("Window Test"), "2026-12-01", CatalogBot.ACTIVE,
    )
    private val catalog = Json.encodeToString(Catalog.serializer(), Catalog(1, "2026-12-20T00:00:00Z", commit, listOf(bot)))
    private val failuresLeft = AtomicInteger(catalogFailures)
    private val owner = RumbleEnvironments.owner
    private val repository = environment.botsRepository

    /** Every request path the server was asked for, in order. */
    val requests: MutableList<String> = CopyOnWriteArrayList()

    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/") { exchange ->
            try {
                answer(exchange)
            } finally {
                exchange.close()
            }
        }
        start()
    }

    /** The value of the `rumble.github` setting that sends the Rumble's GitHub reads here. */
    val address = "http://127.0.0.1:${server.address.port}"

    private fun answer(exchange: HttpExchange) {
        val path = exchange.requestURI.rawPath
        requests += path
        val raw = "/raw/$owner/$repository/$commit/"
        when {
            exchange.requestMethod != "GET" -> send(exchange, 405, "")
            path == "/api/repos/$owner/$repository/commits/HEAD" -> send(exchange, 200, """{"sha":"$commit"}""")
            path == "${raw}bots/index.json" ->
                if (failuresLeft.getAndDecrement() > 0) send(exchange, 503, "The fixture catalog is down on purpose.")
                else send(exchange, 200, catalog)
            path.startsWith("$raw$botPath/") -> botFiles[path.removePrefix("$raw$botPath/")]
                ?.let { send(exchange, 200, it) } ?: send(exchange, 404, "")
            path == "/codeload/$owner/$repository/zip/$commit" -> send(exchange, 200, archive())
            else -> send(exchange, 404, "")
        }
    }

    /** The repository archive as GitHub lays it out: everything below one folder named after the repository and commit. */
    private fun archive(): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            botFiles.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry("$repository-$commit/$botPath/$name"))
                zip.write(content)
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun send(exchange: HttpExchange, status: Int, body: String) = send(exchange, status, body.toByteArray())

    private fun send(exchange: HttpExchange, status: Int, body: ByteArray) {
        exchange.sendResponseHeaders(status, if (body.isEmpty()) -1 else body.size.toLong())
        if (body.isNotEmpty()) exchange.responseBody.use { it.write(body) }
    }

    override fun close() = server.stop(0)
}

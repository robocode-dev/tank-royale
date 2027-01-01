package dev.robocode.tankroyale.cli

import dev.robocode.tankroyale.runner.BattleSetup
import kotlinx.serialization.json.JsonObject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.nio.file.Path
import java.time.Duration

/** The service with operations that only count, so the tests are about who is let in. */
@Timeout(20)
class CliServiceTest {

    private class Counting : BattleOperations {
        var starts = 0
        var stops = 0
        override val isBusy = false
        override fun start(folders: List<Path>, setup: BattleSetup, connectTimeout: Duration) = Answer("started").also { starts++ }
        override fun status() = Answer("status")
        override fun stop() = Answer("stopped").also { stops++ }
        override fun result() = Answer("no-battle")
        var server: Watched? = null
        override fun watched() = server
    }

    private val operations = Counting()
    private val service = Service(operations, "the-key").also { it.start() }

    @AfterEach
    fun close() = service.close()

    /** Sends a request the way any program can, with exactly the headers given, and returns the status. */
    private fun request(path: String, method: String = "GET", key: String? = "the-key", host: String? = null, origin: String? = null, body: String? = null): Int {
        Socket("127.0.0.1", service.port).use { socket ->
            val content = body.orEmpty().toByteArray()
            val head = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: ${host ?: "127.0.0.1:${service.port}"}\r\n")
                key?.let { append("${Service.KEY_HEADER}: $it\r\n") }
                origin?.let { append("Origin: $it\r\n") }
                append("Content-Length: ${content.size}\r\nConnection: close\r\n\r\n")
            }
            socket.getOutputStream().apply { write(head.toByteArray()); write(content); flush() }
            return socket.getInputStream().bufferedReader().readLine().split(" ")[1].toInt()
        }
    }

    private val start = """{"folders":["${System.getProperty("java.io.tmpdir").replace("\\", "/")}"]}"""

    @Tag("BCL-009")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL009_IntegrationPositive_aRequestFromThisComputerThatNamesTheServiceAndHasItsKeyIsAnswered() {
        assertThat(request("/status")).isEqualTo(200)
        assertThat(request("/status", host = "localhost:${service.port}")).isEqualTo(200)
        assertThat(request("/start", "POST", body = start)).isEqualTo(200)
        assertThat(operations.starts).isEqualTo(1)
    }

    @Tag("BCL-009")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL009_IntegrationNegative_aRequestWithoutTheKeyForAnotherHostOrFromAWebPageIsRefusedAndStartsAndStopsNothing() {
        assertThat(request("/start", "POST", key = null, body = start)).isEqualTo(403)
        assertThat(request("/start", "POST", key = "another-key", body = start)).isEqualTo(403)
        assertThat(request("/start", "POST", host = "evil.example:${service.port}", body = start)).isEqualTo(403)
        assertThat(request("/start", "POST", origin = "http://evil.example", body = start)).isEqualTo(403)
        // A page the service could have handed out itself is a web page too: the commands never send an origin.
        assertThat(request("/stop", "POST", origin = "http://127.0.0.1:${service.port}")).isEqualTo(403)
        assertThat(request("/status", key = null)).isEqualTo(403)
        assertThat(operations.starts).isZero()
        assertThat(operations.stops).isZero()
    }

    @Tag("BCL-009")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL009_IntegrationNegative_theServiceCannotBeReachedThroughAnAddressOtherComputersUse() {
        val addresses = NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.filter { it is java.net.Inet4Address }
        org.junit.jupiter.api.Assumptions.assumeTrue(addresses.isNotEmpty(), "This computer has no network address")
        addresses.forEach { address ->
            val reached = runCatching { Socket().use { it.connect(InetSocketAddress(address, service.port), 1500) } }.isSuccess
            assertThat(reached).describedAs("reached through $address").isFalse()
        }
    }

    /** Asks as the page does, and returns the status and the first line of the answer. */
    private fun page(path: String, method: String = "GET", key: String? = "the-page-key", host: String? = null): Pair<Int, String> {
        Socket("127.0.0.1", service.port).use { socket ->
            socket.soTimeout = 5000
            val head = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: ${host ?: "127.0.0.1:${service.port}"}\r\n")
                key?.let { append("Authorization: Bearer $it\r\n") }
                append("Content-Length: 0\r\n\r\n")
            }
            socket.getOutputStream().apply { write(head.toByteArray()); flush() }
            val reader = socket.getInputStream().bufferedReader()
            val status = reader.readLine().split(" ")[1].toInt()
            if (status != 200 || !path.startsWith("/session")) return status to ""
            while (reader.readLine().isNotEmpty()) Unit // the headers
            // The answer comes in chunks: the length of each, then its content.
            return status to generateSequence { reader.readLine() }.first { it.startsWith("{") }
        }
    }

    @Tag("BCL-003")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL003_IntegrationPositive_theAddressOfTheStatusOpensTheWebClientAndThePageIsToldTheServerOfTheRunningBattleAndItsSecret() {
        operations.server = Watched("ws://localhost:7001", "the-secret", "the-page-key")
        assertThat(service.watchUrl).startsWith("http://127.0.0.1:${service.port}/").endsWith("#the-page-key")

        assertThat(page("/", key = null).first).isEqualTo(200)
        assertThat(page("/app.js", key = null).first).isEqualTo(200)

        val (status, hello) = page("/session")
        assertThat(status).isEqualTo(200)
        val message = kotlinx.serialization.json.Json.parseToJsonElement(hello) as JsonObject
        assertThat(message.getValue("type").toString()).isEqualTo("\"hello\"")
        assertThat(message.getValue("server").toString()).isEqualTo("""{"url":"ws://localhost:7001","secret":"the-secret"}""")
        assertThat(page("/show?page=1", "POST").first).isEqualTo(204)
    }

    @Tag("BCL-003")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL003_IntegrationNegative_theServerAndItsSecretAreNotGivenWithoutTheKeyOfThePageToAnotherHostOrWithTheKeyOfTheCommands() {
        operations.server = Watched("ws://localhost:7001", "the-secret", "the-page-key")
        assertThat(page("/session", key = null).first).isEqualTo(403)
        assertThat(page("/session", key = "the-key").first).isEqualTo(403)
        assertThat(page("/session", host = "evil.example:${service.port}").first).isEqualTo(403)
        assertThat(page("/", key = null, host = "evil.example:${service.port}").first).isEqualTo(403)
        assertThat(page("/show?page=1", "POST", key = null).first).isEqualTo(403)
        // A file outside the web client is not handed out.
        assertThat(page("/../tankroyale-cli.properties", key = null).first).isEqualTo(404)

        // The next battle has a key of its own, so the address of this one opens nothing more.
        operations.server = Watched("ws://localhost:7002", "another-secret", "another-page-key")
        assertThat(page("/session").first).describedAs("the key of an earlier battle").isEqualTo(403)
        assertThat(page("/session", key = "another-page-key").first).isEqualTo(200)

        operations.server = null
        assertThat(page("/session", key = "another-page-key").first).describedAs("no battle runs").isEqualTo(403)
        assertThat(service.watchUrl).isNull()
    }

    @Tag("Unit")
    @Test
    fun `a start with a game type that does not exist, or without folders, is bad input and starts nothing`() {
        fun outcome(body: String): String {
            val connection = URI.create("http://127.0.0.1:${service.port}/start").toURL().openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty(Service.KEY_HEADER, "the-key")
            connection.doOutput = true
            connection.outputStream.use { it.write(body.toByteArray()) }
            val json = kotlinx.serialization.json.Json.parseToJsonElement(connection.inputStream.bufferedReader().readText()) as JsonObject
            return json.getValue("outcome").toString().trim('"')
        }
        assertThat(outcome("""{"folders":["x"],"gameType":"chess"}""")).isEqualTo("bad-input")
        assertThat(outcome("""{"folders":[]}""")).isEqualTo("bad-input")
        assertThat(outcome("not json")).isEqualTo("bad-input")
        assertThat(outcome("""{"folders":["x"],"setup":{"numberOfRounds":"many"}}""")).isEqualTo("bad-input")
        assertThat(operations.starts).isZero()
    }
}

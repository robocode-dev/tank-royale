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
    fun `a request from this computer that names the service and has its key is answered`() {
        assertThat(request("/status")).isEqualTo(200)
        assertThat(request("/status", host = "localhost:${service.port}")).isEqualTo(200)
        assertThat(request("/start", "POST", body = start)).isEqualTo(200)
        assertThat(operations.starts).isEqualTo(1)
    }

    @Tag("BCL-009")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun `a request without the key, for another host or from a web page is refused and starts and stops nothing`() {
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
    fun `the service cannot be reached through an address other computers use`() {
        val addresses = NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.filter { it is java.net.Inet4Address }
        org.junit.jupiter.api.Assumptions.assumeTrue(addresses.isNotEmpty(), "This computer has no network address")
        addresses.forEach { address ->
            val reached = runCatching { Socket().use { it.connect(InetSocketAddress(address, service.port), 1500) } }.isSuccess
            assertThat(reached).describedAs("reached through $address").isFalse()
        }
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

package dev.robocode.tankroyale.cli

import dev.robocode.tankroyale.common.util.JavaExec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration

/** The service could not be started or reached. */
internal class ServiceUnavailable(message: String) : Exception(message)

/** Finds the service of a [home], starts it when a command needs one, and sends it requests. */
internal class ServiceClient(private val home: Home, private val environment: (String) -> String?) {

    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()

    /** The service that runs now, or null. */
    fun running(): ServiceAddress? = home.service()?.takeIf { address ->
        // Another program can have taken the port of a service that is gone, and it answers too.
        runCatching { call(address, "GET", "/ping", null, Duration.ofSeconds(3))["outcome"]?.toString() == "\"pong\"" }.getOrDefault(false)
    }

    /** The service that runs now, started first when there is none. It goes on after this command has ended. */
    fun ensure(): ServiceAddress {
        running()?.let { return it }
        val process = ProcessBuilder(serviceCommand())
            .redirectInput(ProcessBuilder.Redirect.from(File(if (isWindows) "NUL" else "/dev/null")))
            .redirectOutput(ProcessBuilder.Redirect.appendTo(home.logFile.toFile()))
            .redirectError(ProcessBuilder.Redirect.appendTo(home.logFile.toFile()))
            .start()
        val limit = System.nanoTime() + START_LIMIT.toNanos()
        while (System.nanoTime() < limit) {
            running()?.let { return it }
            // The helper that starts the service in a session of its own ends at once, so only a failure counts.
            if (!process.isAlive && process.exitValue() != 0) break
            Thread.sleep(100)
        }
        throw ServiceUnavailable("The service that runs battles did not start. See ${home.logFile} for what it wrote.")
    }

    /**
     * The command that starts the service so that it outlives this command: closing the terminal or killing the process
     * group of the caller must not end a battle. On Windows it is started without a console, so a closed window does not
     * reach it. Elsewhere it is started in a session of its own where the system has `setsid`, and otherwise told to ignore a closed terminal.
     */
    private fun serviceCommand(): List<String> {
        val java = JavaExec.java()
        val apart = if (isWindows) emptyList() else listOfNotNull(onPath("setsid") ?: onPath("nohup"))
        val idle = environment(IDLE_SECONDS_VARIABLE)?.toLongOrNull()?.takeIf { it > 0 } ?: DEFAULT_IDLE_SECONDS
        return apart + listOf(
            java, "-cp", System.getProperty("java.class.path"), "dev.robocode.tankroyale.cli.MainKt",
            "service", "--home", home.folder.toString(), "--idle-seconds", idle.toString(),
        )
    }

    private fun onPath(program: String): String? =
        environment("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotBlank() }
            .map { Path.of(it, program) }.firstOrNull { Files.isExecutable(it) }?.toString()

    /** Sends one request and returns the answer of the service. */
    fun call(address: ServiceAddress, method: String, path: String, body: JsonObject?, timeout: Duration): JsonObject {
        val request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:${address.port}$path"))
            .header(Service.KEY_HEADER, address.key)
            .timeout(timeout)
            .method(method, if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body.toString()))
            .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        return Json.parseToJsonElement(response.body()).jsonObject
    }

    companion object {
        /** How long a service with no battle and no request stays, in seconds. Tests make it short. */
        const val IDLE_SECONDS_VARIABLE = "TANK_ROYALE_CLI_IDLE_SECONDS"
        const val DEFAULT_IDLE_SECONDS = 600L
        private val START_LIMIT: Duration = Duration.ofSeconds(20)
        private val isWindows = System.getProperty("os.name").startsWith("Windows")
    }
}

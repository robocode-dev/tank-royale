package dev.robocode.tankroyale.gui.test

import java.nio.file.Files
import java.nio.file.Path
import java.io.File
import java.time.Duration
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.stream.Collectors
import kotlin.concurrent.thread
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue

internal class GuiCliSession(
    temporaryProfileRoot: Path,
    diagnostics: Path,
    botDirectory: Path? = null,
    localServerPort: Int? = null,
    /** System properties for the application, such as where the Rumble reaches GitHub. */
    private val jvmProperties: Map<String, String> = emptyMap(),
    /** Environment variables for the application, such as the Rumble environment. */
    private val environment: Map<String, String> = emptyMap(),
) : AutoCloseable {
    private val responses = LinkedBlockingQueue<String>()
    private val transcript = diagnostics.resolve("session.jsonl")
    private val stderr = diagnostics.resolve("session.stderr.log")

    /** The application's user data folder inside the temporary profile, where its settings and Rumble state are kept. */
    val userData: Path = userDataOf(temporaryProfileRoot)
    private val process = createProcess(temporaryProfileRoot, botDirectory, localServerPort)

    /** The application's process ID. */
    val pid: Long get() = process.pid()
    private val input = process.outputStream.bufferedWriter()
    private val reader = thread(name = "gui-cli-test-output", isDaemon = true) {
        try {
            Files.newBufferedWriter(transcript).use { log ->
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach {
                        log.appendLine(it)
                        log.flush()
                        responses.add(it)
                    }
                }
            }
        } finally {
            responses.add("")
        }
    }

    /** Waits for the application to start, which can take long the first time on a cold machine. */
    fun awaitReady() = assertEquals("true", receive(Duration.ofSeconds(60))["ready"]?.jsonPrimitive?.content)

    private fun receive(timeout: Duration = Duration.ofSeconds(10)): JsonObject {
        val line = responses.poll(timeout.toMillis(), TimeUnit.MILLISECONDS)
        check(!line.isNullOrEmpty()) { "No GUI CLI response. See $transcript and $stderr." }
        val response = Json.parseToJsonElement(line).jsonObject
        check("error" !in response) { "GUI CLI error: ${response.getValue("error").jsonPrimitive.content}" }
        return response
    }

    fun command(text: String): JsonObject {
        input.appendLine(text)
        input.flush()
        return receive()
    }

    fun windows() = command("inspect").getValue("windows").jsonArray.map { it.jsonObject }

    fun awaitWindowState(description: String, timeout: Duration = Duration.ofSeconds(5), condition: (List<JsonObject>) -> Boolean): List<JsonObject> {
        val started = System.nanoTime()
        var current = windows()
        while (!condition(current)) {
            check(System.nanoTime() - started < timeout.toNanos()) {
                "Timed out waiting for $description. Last windows: $current"
            }
            Thread.sleep(25)
            current = windows()
        }
        return current
    }

    override fun close() {
        val descendants = process.descendants().use { it.collect(Collectors.toList()) }
        try {
            val stopResponse = command("stop")
            assertEquals("true", stopResponse["stopped"]?.jsonPrimitive?.content)
            input.close()
            val exitedGracefully = process.waitFor(10, TimeUnit.SECONDS)
            if (!exitedGracefully) {
                process.destroyForcibly().waitFor(5, TimeUnit.SECONDS)
                error("GUI CLI did not stop after the stop command; forced cleanup ran. See $stderr.")
            }
            assertEquals(0, process.exitValue(), "GUI CLI exits successfully. See $stderr.")
            check(!process.isAlive) { "GUI CLI process did not stop. See $stderr." }
        } finally {
            descendants.filter { it.isAlive }.forEach { it.destroyForcibly() }
            if (process.isAlive) process.destroyForcibly().waitFor(5, TimeUnit.SECONDS)
            reader.join(1000)
        }
        assertTrue(descendants.none { it.isAlive }, "The application process has exited")
    }

    private fun createProcess(temporaryProfileRoot: Path, botDirectory: Path?, localServerPort: Int?): Process {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val usePreparedProfile = botDirectory != null
        val command = buildList {
            add(java)
            add("-Djava.io.tmpdir=$temporaryProfileRoot")
            if (usePreparedProfile) add("-Duser.home=$temporaryProfileRoot")
            jvmProperties.forEach { (key, value) -> add("-D$key=$value") }
            addAll(listOf("-cp", System.getProperty("guiCliClasspath")))
            add(if (usePreparedProfile) "dev.robocode.tankroyale.gui.cli.GuiSession" else "dev.robocode.tankroyale.gui.cli.MainKt")
        }
        val builder = ProcessBuilder(command).redirectError(stderr.toFile())
        builder.environment().putAll(environment)
        if (botDirectory != null) {
            val appData = temporaryProfileRoot.resolve("app-data")
            val configHome = temporaryProfileRoot.resolve("config")
            Files.createDirectories(userData)
            if (localServerPort != null) {
                Files.writeString(userData.resolve("server.properties"), "local-port=$localServerPort\n")
            }
            builder.environment()["LOCALAPPDATA"] = appData.toString()
            builder.environment()["APPDATA"] = appData.toString()
            builder.environment()["XDG_CONFIG_HOME"] = configHome.toString()
            Files.writeString(
                userData.resolve("gui.properties"),
                "bot-directories=${botDirectory.toAbsolutePath().toString().replace(File.separatorChar, '/')},true\ntps=120\n",
            )
            Files.writeString(
                userData.resolve("game-setups.properties"),
                "custom.arenaWidth=400\ncustom.arenaHeight=300\ncustom.numberOfRounds=1\ncustom.maxInactivityTurns=1\n",
            )
        }
        return builder.start()
    }

    private companion object {
        fun userDataOf(temporaryProfileRoot: Path): Path {
            val isWindows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
            val isMac = System.getProperty("os.name").startsWith("Mac", ignoreCase = true)
            return when {
                isWindows -> temporaryProfileRoot.resolve("app-data").resolve("Robocode Tank Royale")
                isMac -> temporaryProfileRoot.resolve("Library/Application Support/Robocode Tank Royale")
                else -> temporaryProfileRoot.resolve("config").resolve("robocode-tank-royale")
            }
        }
    }
}

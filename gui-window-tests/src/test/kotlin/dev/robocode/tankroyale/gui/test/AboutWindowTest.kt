package dev.robocode.tankroyale.gui.test

import java.awt.GraphicsEnvironment
import java.nio.file.Files
import java.nio.file.Path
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@Tag("Sanity")
class AboutWindowTest {
    @Test
    fun opensAndDismissesAboutDialog(@TempDir temporaryProfileRoot: Path) {
        check(!GraphicsEnvironment.isHeadless()) { "The About window test requires a graphical display." }
        val diagnostics = Files.createDirectories(Path.of(System.getProperty("windowTestDiagnostics")))
        val screenshot = diagnostics.resolve("about-failure.png")
        Files.deleteIfExists(screenshot)

        GuiCliSession(temporaryProfileRoot, diagnostics).use { gui ->
            try {
                assertEquals("true", gui.receive()["ready"]?.jsonPrimitive?.content)
                assertTrue(gui.windows().any { it.hasControl("menu.help") }, "The main window shows Help")
                gui.command("activate menu.help")
                gui.awaitWindowState("About menu item to appear") { it.any { window -> window.hasControl("item.about") } }
                gui.command("activate item.about")
                val opened = gui.awaitWindowState("About dialog to appear") { it.any { window -> window.isAbout() } }
                val about = opened.single { it.isAbout() }
                val expectedButton = if (java.lang.Boolean.getBoolean("failAboutAssertion")) "about.missing" else "about.ok"
                assertTrue(about.hasControl(expectedButton), "The About dialog shows the named OK button ($expectedButton)")
                gui.command("activate about.ok")
                val dismissed = gui.awaitWindowState("About dialog to close") { it.none { window -> window.isAbout() } }
                assertTrue(dismissed.any { it.hasControl("menu.help") }, "The main window remains visible")
            } catch (failure: Throwable) {
                runCatching { gui.command("screenshot $screenshot") }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }
        Files.list(temporaryProfileRoot).use { assertFalse(it.findAny().isPresent, "The CLI removes its temporary profile") }
    }

    private fun JsonObject.isAbout() = this["name"]?.jsonPrimitive?.content == "about_dialog"

    private fun JsonObject.hasControl(name: String) = getValue("controls").jsonArray.any {
        it.jsonObject["name"]?.jsonPrimitive?.content == name
    }
}

private class GuiCliSession(temporaryProfileRoot: Path, diagnostics: Path) : AutoCloseable {
    private val responses = LinkedBlockingQueue<String>()
    private val transcript = diagnostics.resolve("session.jsonl")
    private val stderr = diagnostics.resolve("session.stderr.log")
    private val process = ProcessBuilder(
        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
        "-Djava.io.tmpdir=$temporaryProfileRoot",
        "-cp", System.getProperty("guiCliClasspath"),
        "dev.robocode.tankroyale.gui.cli.MainKt",
    ).redirectError(stderr.toFile()).start()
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

    fun receive(): JsonObject {
        val line = responses.poll(10, TimeUnit.SECONDS)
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

    fun awaitWindowState(description: String, condition: (List<JsonObject>) -> Boolean): List<JsonObject> {
        val started = System.nanoTime()
        var current = windows()
        while (!condition(current)) {
            check(System.nanoTime() - started < Duration.ofSeconds(5).toNanos()) {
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
            input.close() // EOF asks the CLI to stop and remove the temporary profile.
            check(process.waitFor(10, TimeUnit.SECONDS)) { "GUI CLI did not stop after EOF." }
            assertEquals(0, process.exitValue(), "GUI CLI exits successfully. See $stderr.")
        } finally {
            descendants.filter { it.isAlive }.forEach { it.destroyForcibly() }
            if (process.isAlive) process.destroyForcibly().waitFor(5, TimeUnit.SECONDS)
            reader.join(1000)
        }
        assertTrue(descendants.none { it.isAlive }, "The application process has exited")
    }
}

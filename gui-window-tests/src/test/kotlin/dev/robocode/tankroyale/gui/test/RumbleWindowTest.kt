package dev.robocode.tankroyale.gui.test

import dev.robocode.tankroyale.rumble.BotDownloads
import dev.robocode.tankroyale.rumble.GitHubAddresses
import dev.robocode.tankroyale.rumble.RumbleEnvironments
import dev.robocode.tankroyale.rumble.RumbleMenuSwitch
import dev.robocode.tankroyale.rumble.RumbleProgram
import dev.robocode.tankroyale.rumble.SessionFolder
import dev.robocode.tankroyale.rumble.SessionLook
import java.awt.GraphicsEnvironment
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.stream.Collectors
import kotlin.io.path.isDirectory
import kotlin.io.path.name
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * The Rumble journeys a participant uses, driven through the desktop window against a local stand-in for GitHub and a
 * test session program. Public GitHub is made unreachable for the application, and no account or credential is used.
 */
@Tag("Sanity")
class RumbleWindowTest {
    private val environment = RumbleEnvironments.TEST

    @Test
    fun downloadsATestBotAfterRecoveringFromACatalogFailure(@TempDir temporaryProfileRoot: Path) {
        FixtureGitHub(environment, catalogFailures = 1).use { github ->
            withRumbleGui(temporaryProfileRoot, "rumble-download", github) { gui, _ ->
                openRumbleItem(gui, "item.rumble_download")

                gui.awaitWindowState("catalog failure with a way to try again", Duration.ofSeconds(30)) { windows ->
                    windows.downloadDialog()?.hasControl("rumble.download.button.try_again") == true
                }
                assertTrue(gui.windows().downloadDialog()!!.hasControl("rumble.download.button.close"), "A failed catalog can also be closed")

                gui.command("activate rumble.download.button.try_again")
                val listed = gui.awaitWindowState("the test bot listed for download", Duration.ofSeconds(30)) { windows ->
                    windows.downloadDialog()?.let { it.hasControl("rumble.download.button.download") && it.isEnabled("rumble.download.button.download") } == true
                }.downloadDialog()!!
                val rows = listed.tableRows()
                assertEquals(1, rows.size, "The catalog's one active bot is listed: $rows")
                assertTrue(rows.single().contains(github.botName) && rows.single().contains(github.botVersion), "The row shows the bot and version: $rows")

                gui.command("activate rumble.download.button.download")
                val ended = gui.awaitWindowState("download finished", Duration.ofSeconds(30)) { windows ->
                    windows.downloadDialog()?.hasControl("rumble.download.button.back") == true
                }.downloadDialog()!!

                // The finished screen names the folder it placed the bots in; the profile itself is not searched while the program writes to it.
                val downloadFolders = ended.texts().filter { it.isNotBlank() && !it.contains('\n') }
                    .mapNotNull { text -> runCatching { Path.of(text) }.getOrNull()?.takeIf { it.isAbsolute && it.isDirectory() } }
                assertEquals(1, downloadFolders.size, "The finished screen names one download folder: ${ended.texts()}")
                val downloadFolder = downloadFolders.single()
                assertTrue(downloadFolder.startsWith(temporaryProfileRoot), "The bot is placed inside the temporary profile: $downloadFolder")
                val folder = downloadFolder.resolve(github.botName)
                assertTrue(Files.isRegularFile(folder.resolve(BotDownloads.MARKER)), "The test bot is placed with its download marker in $folder")
                val placedFiles: List<Path> = Files.walk(folder).use { paths -> paths.filter { Files.isRegularFile(it) && it.name != BotDownloads.MARKER }.collect(Collectors.toList()) }
                val files: Map<String, ByteArray> = placedFiles.associate { folder.relativize(it).toString().replace(File.separatorChar, '/') to Files.readAllBytes(it) }
                assertEquals(github.botFiles.keys, files.keys, "Exactly the catalog's files are placed")
                github.botFiles.forEach { (name, content) -> assertArrayEquals(content, files[name], "$name has the catalog's content") }

                val catalogReads = github.requests.count { it.endsWith("/bots/index.json") }
                assertEquals(2, catalogReads, "The failed catalog read and the retry both reached the local server: ${github.requests}")
                assertTrue(github.requests.any { it.startsWith("/codeload/") }, "The archive came from the local server: ${github.requests}")

                gui.command("activate rumble.download.button.close")
                gui.awaitWindowState("Download bots closed") { windows -> windows.downloadDialog() == null }
            }
        }
    }

    @Test
    fun startsAndStopsAContributionSession(@TempDir temporaryProfileRoot: Path) {
        val sessionJar = FixtureSessionProgram.writeJar(temporaryProfileRoot.resolve("program").resolve("rumble-fixture.jar"))
        FixtureGitHub(environment).use { github ->
            withRumbleGui(temporaryProfileRoot, "rumble-contribute", github, mapOf(RumbleProgram.PROPERTY to sessionJar.toString())) { gui, userData ->
                val sessionFolder = SessionFolder.of(environment, userData)
                assertEquals(SessionLook.None, sessionFolder.look(), "No session has run in the temporary profile")
                openRumbleItem(gui, "item.rumble_contribute")

                gui.awaitWindowState("Contribute battles ready to start", Duration.ofSeconds(30)) { windows ->
                    windows.contributeDialog()?.let { it.hasControl("rumble.contribute.button.start") && it.isEnabled("rumble.contribute.button.start") } == true
                }
                gui.command("activate rumble.contribute.button.start")
                gui.awaitWindowState("running session with a Stop button", Duration.ofSeconds(60)) { windows ->
                    windows.contributeDialog()?.let { it.hasControl("rumble.contribute.button.stop") && it.isEnabled("rumble.contribute.button.stop") } == true
                }

                val running = sessionFolder.look()
                check(running is SessionLook.Running && running.status != null) { "The session folder shows a running session: $running" }
                val status = running.status!!
                assertEquals("running", status.state)
                assertEquals(environment.name, status.environment)
                assertEquals(gui.pid, status.owner?.pid, "The desktop program owns the session it started")
                val sessionProcess = ProcessHandle.of(status.pid).orElse(null)
                assertTrue(sessionProcess?.isAlive == true, "The session program runs")

                gui.command("activate rumble.contribute.button.stop")
                gui.awaitWindowState("session shown as done", Duration.ofSeconds(30)) { windows ->
                    windows.contributeDialog()?.hasControl("rumble.contribute.button.new_session") == true
                }
                val ended = sessionFolder.look()
                check(ended is SessionLook.Ended) { "The session folder shows an ended session: $ended" }
                assertEquals("stopped", ended.status.ended?.outcome)
                assertEquals(status.pid, ended.status.pid, "The same session ended")
                awaitCondition("the session program to exit", Duration.ofSeconds(10)) { sessionProcess?.isAlive != true }
                assertTrue(github.requests.any { it.endsWith("/bots/index.json") }, "The screen read the catalog from the local server: ${github.requests}")

                gui.command("activate rumble.contribute.button.close")
                gui.awaitWindowState("Contribute battles hidden") { windows -> windows.contributeDialog() == null }
            }
        }
    }

    /**
     * Starts the desktop program in [temporaryProfileRoot] with the Rumble's GitHub reads sent to [github] and every HTTPS
     * and HTTP request to anywhere else sent to a closed local port, so nothing reaches the public endpoints.
     */
    private fun withRumbleGui(
        temporaryProfileRoot: Path,
        name: String,
        github: FixtureGitHub,
        extraProperties: Map<String, String> = emptyMap(),
        journey: (GuiCliSession, Path) -> Unit,
    ) {
        check(!GraphicsEnvironment.isHeadless()) { "The Rumble window tests require a graphical display." }
        val diagnostics = Files.createDirectories(Path.of(System.getProperty("windowTestDiagnostics"), name))
        val screenshot = diagnostics.resolve("$name-failure.png")
        Files.deleteIfExists(screenshot)
        val botDirectory = Files.createDirectories(temporaryProfileRoot.resolve("bots"))
        // Port 1 is reserved and never listened on, so a request sent there fails at once.
        val closedPort = 1
        val properties = mapOf(
            GitHubAddresses.PROPERTY to github.address,
            "https.proxyHost" to "127.0.0.1", "https.proxyPort" to "$closedPort",
            "http.proxyHost" to "127.0.0.1", "http.proxyPort" to "$closedPort",
        ) + extraProperties
        // The platform check finds Java on the path, as it does on a participant's computer.
        val javaBin = Path.of(System.getProperty("java.home"), "bin").toString()
        val pathName = System.getenv().keys.firstOrNull { it.equals("PATH", ignoreCase = true) } ?: "PATH"
        val environmentVariables = mapOf(
            RumbleMenuSwitch.ENVIRONMENT_VARIABLE to environment.name,
            pathName to javaBin + File.pathSeparator + System.getenv(pathName).orEmpty(),
        )
        try {
            GuiCliSession(temporaryProfileRoot, diagnostics, botDirectory, jvmProperties = properties, environment = environmentVariables).use { gui ->
                try {
                    assertEquals("true", gui.receive()["ready"]?.jsonPrimitive?.content)
                    journey(gui, gui.userData)
                } catch (failure: Throwable) {
                    runCatching { gui.command("screenshot $screenshot") }.exceptionOrNull()?.let(failure::addSuppressed)
                    throw failure
                }
            }
        } catch (failure: Throwable) {
            failure.addSuppressed(AssertionError("Rumble window diagnostics are in $diagnostics. Local GitHub requests: ${github.requests}"))
            throw failure
        }
    }

    private fun openRumbleItem(gui: GuiCliSession, item: String) {
        gui.command("activate menu.rumble")
        gui.awaitWindowState("$item in the Rumble menu") { windows -> windows.any { it.hasControl(item) } }
        gui.command("activate $item")
    }

    private fun awaitCondition(description: String, timeout: Duration, condition: () -> Boolean) {
        val started = System.nanoTime()
        while (!condition()) {
            check(System.nanoTime() - started < timeout.toNanos()) { "Timed out waiting for $description." }
            Thread.sleep(50)
        }
    }

    private fun List<JsonObject>.downloadDialog() = firstOrNull { it["name"]?.jsonPrimitive?.content == "rumble_download_dialog" }

    private fun List<JsonObject>.contributeDialog() = firstOrNull { it["name"]?.jsonPrimitive?.content == "rumble_contribute_dialog" }

    private fun JsonObject.controls() = getValue("controls").jsonArray.map { it.jsonObject }

    private fun JsonObject.hasControl(name: String) = controls().any { it["name"]?.jsonPrimitive?.content == name }

    private fun JsonObject.isEnabled(name: String) = controls().single { it["name"]?.jsonPrimitive?.content == name }["enabled"] == JsonPrimitive(true)

    private fun JsonObject.texts() = getValue("textComponents").jsonArray.map { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }

    private fun JsonObject.tableRows() = getValue("tables").jsonArray.map { it.jsonObject }
        .flatMap { table -> table.getValue("rows").jsonArray.map { row -> row.jsonArray.joinToString(" | ") { it.jsonPrimitive.content } } }
}

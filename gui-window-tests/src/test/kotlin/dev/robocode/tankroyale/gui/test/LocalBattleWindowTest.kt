package dev.robocode.tankroyale.gui.test

import java.awt.GraphicsEnvironment
import java.net.BindException
import java.net.ServerSocket
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.Duration
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@Tag("Sanity")
class LocalBattleWindowTest {
    @Test
    fun runsShortBattleAndEnforcesTwinDuelRoster(@TempDir temporaryProfileRoot: Path) {
        check(!GraphicsEnvironment.isHeadless()) { "The local battle window test requires a graphical display." }
        val diagnostics = Files.createDirectories(Path.of(System.getProperty("windowTestDiagnostics"), "local-battle"))
        val screenshot = diagnostics.resolve("battle-failure.png")
        Files.deleteIfExists(screenshot)
        val botDirectory = copySampleBots(temporaryProfileRoot.resolve("bots"))
        val port = availableServerPort()
        var extraBot: Process? = null

        try {
            GuiCliSession(temporaryProfileRoot, diagnostics, botDirectory, localServerPort = port).use { gui ->
              try {
                assertEquals("true", gui.receive()["ready"]?.jsonPrimitive?.content)
                gui.command("activate menu.server")
                gui.awaitWindowState("Start Local Server menu item") { windows ->
                    windows.any { it.hasControl("item.start_local_server") }
                }
                gui.command("activate item.start_local_server")
                gui.awaitWindowState("local server log") { windows ->
                    windows.any { it["name"]?.jsonPrimitive?.content == "server_log_frame" }
                }
                gui.command("activate menu.battle")
                gui.awaitWindowState("Start Battle menu item") { it.any { window -> window.hasControl("item.start_battle") } }
                gui.command("activate item.start_battle")
                gui.awaitWindowState("New Battle dialog", Duration.ofSeconds(20)) {
                    it.any { window -> window["name"]?.jsonPrimitive?.content == "new_battle_dialog" }
                }
                gui.awaitWindowState("GUI connected to the local server on port $port", Duration.ofSeconds(30)) { windows ->
                    val log = windows.firstOrNull { it["name"]?.jsonPrimitive?.content == "server_log_frame" }
                        ?.text("server.log").orEmpty()
                    check("Address already in use" !in log) { "Local server could not bind port $port.\n$log" }
                    "Controller joined:" in log
                }
                gui.awaitWindowState("four bundled bots in the bot list", Duration.ofSeconds(45)) { windows ->
                    windows.single { it.isBattleDialog() }.listItems("bots.directory").size == 4
                }

                gui.command("select game.type 4")
                gui.awaitWindowState("Custom preset") { windows ->
                    windows.single { it.isBattleDialog() }.selectedIndex("game.type") == 4
                }
                val emptyRoster = gui.windows().single { it.isBattleDialog() }
                assertEquals("false", emptyRoster.control("battle.start")["enabled"]?.jsonPrimitive?.content)

                gui.command("select bots.directory 0 1 2 3")
                gui.command("activate bots.boot")
                gui.awaitWindowState("four bundled bots connected after Boot", Duration.ofSeconds(60)) { windows ->
                    windows.single { it.isBattleDialog() }.listItems("bots.joined").size == 4
                }
                val joinedBots = gui.windows().single { it.isBattleDialog() }.listItems("bots.joined")
                val names = listOf("Walls", "Spin Bot", "Corners", "Crazy")
                val botIndices = names.map { name ->
                    joinedBots.indexOfFirst { it.contains(name, ignoreCase = true) }.also {
                        assertEquals(true, it >= 0, "The joined list contains $name")
                    }
                }
                gui.command("select bots.joined ${botIndices.joinToString(" ")}")
                gui.command("activate bots.add")
                gui.awaitWindowState("four selected bots") { windows ->
                    val dialog = windows.single { it.isBattleDialog() }
                    dialog.listItems("bots.selected").size == 4 &&
                        dialog.control("battle.start")["enabled"] == kotlinx.serialization.json.JsonPrimitive(true)
                }

                gui.command("select bots.selected 0 1 2 3")
                gui.command("activate bots.remove")
                gui.awaitWindowState("Custom Start Battle disabled after removing all bots") { windows ->
                    val dialog = windows.single { it.isBattleDialog() }
                    dialog.listItems("bots.selected").isEmpty() &&
                        dialog.control("battle.start")["enabled"] == kotlinx.serialization.json.JsonPrimitive(false)
                }
                gui.command("select bots.joined ${botIndices.joinToString(" ")}")
                gui.command("activate bots.add")
                gui.awaitWindowState("Custom Start Battle enabled after restoring the roster") { windows ->
                    val dialog = windows.single { it.isBattleDialog() }
                    dialog.listItems("bots.selected").size == 4 &&
                        dialog.control("battle.start")["enabled"] == kotlinx.serialization.json.JsonPrimitive(true)
                }
                gui.command("activate battle.start")
                val results = gui.awaitWindowState("completed battle results", Duration.ofSeconds(90)) { windows ->
                    windows.any { it["name"]?.jsonPrimitive?.content == "results_window" }
                }.single { it["name"]?.jsonPrimitive?.content == "results_window" }
                val rows = results.getValue("tables").jsonArray.map { it.jsonObject }
                    .single { it["name"]?.jsonPrimitive?.content == "results.table" }
                    .getValue("rows").jsonArray.map { row -> row.jsonArray.map { it.jsonPrimitive.content } }
                assertEquals(4, rows.size, "Results show all four participants")
                assertEquals(setOf("Walls", "Spin Bot", "Corners", "Crazy"), rows.map { it[1].substringBefore(" 1.0") }.toSet())
                val scores = rows.map { it[3].toDouble() }
                val expectedRanks = scores.map { score -> 1 + scores.count { it > score } }
                assertEquals(expectedRanks, rows.map { it[0].toInt() }, "Equal total scores share a rank")

                gui.command("activate menu.battle")
                gui.awaitWindowState("Start Battle menu item") { windows ->
                    windows.any { it.hasControl("item.start_battle") }
                }
                gui.command("activate item.start_battle")
                gui.awaitWindowState("New Battle reopened", Duration.ofSeconds(20)) { windows ->
                    windows.any { it.isBattleDialog() }
                }
                gui.command("select game.type 2")
                gui.awaitWindowState("TwinDuel preset", Duration.ofSeconds(30)) { windows ->
                    windows.single { it.isBattleDialog() }.selectedIndex("game.type") == 2
                }
                val twinDuel = gui.windows().single { it.isBattleDialog() }
                val oldSelection = twinDuel.listItems("bots.selected").indices.toList()
                if (oldSelection.isNotEmpty()) {
                    gui.command("select bots.selected ${oldSelection.joinToString(" ")}")
                    gui.command("activate bots.remove")
                }
                extraBot = launchExtraBot(botDirectory, diagnostics, port)
                gui.awaitWindowState("five bots eligible for TwinDuel", Duration.ofSeconds(45)) { windows ->
                    windows.single { it.isBattleDialog() }.listItems("bots.joined").size == 5
                }
                gui.command("select bots.joined 0 1 2")
                gui.command("activate bots.add")
                gui.awaitWindowState("three TwinDuel participants rejected") { windows ->
                    val dialog = windows.single { it.isBattleDialog() }
                    dialog.listItems("bots.selected").size == 3 &&
                        dialog.control("battle.start")["enabled"] == kotlinx.serialization.json.JsonPrimitive(false)
                }
                gui.command("select bots.joined 3")
                gui.command("activate bots.add")
                gui.awaitWindowState("four TwinDuel participants accepted") { windows ->
                    val dialog = windows.single { it.isBattleDialog() }
                    dialog.listItems("bots.selected").size == 4 &&
                        dialog.control("battle.start")["enabled"] == kotlinx.serialization.json.JsonPrimitive(true)
                }
                gui.command("select bots.joined 4")
                gui.command("activate bots.add")
                gui.awaitWindowState("five TwinDuel participants rejected") { windows ->
                    val dialog = windows.single { it.isBattleDialog() }
                    dialog.listItems("bots.selected").size == 5 &&
                        dialog.control("battle.start")["enabled"] == kotlinx.serialization.json.JsonPrimitive(false)
                }

                gui.command("activate battle.cancel")
                gui.awaitWindowState("New Battle dialog closed") { windows -> windows.none { it.isBattleDialog() } }
              } catch (failure: Throwable) {
                runCatching { gui.command("screenshot $screenshot") }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
              }
            }
        } catch (failure: Throwable) {
            failure.addSuppressed(AssertionError("GUI window diagnostics are in $diagnostics."))
            throw failure
        } finally {
            extraBot?.let { process ->
                if (process.isAlive) process.destroy()
                if (!process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) && process.isAlive) {
                    process.destroyForcibly().waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
                }
            }
        }
    }

    private fun copySampleBots(destination: Path): Path {
        val archive = Path.of(System.getProperty("sampleBotsArchive"))
        val botNames = listOf("Walls", "SpinBot", "Corners", "Crazy")
        Files.createDirectories(destination)
        botNames.plus("lib").forEach { name ->
            val source = archive.resolve(name)
            check(Files.isDirectory(source)) { "The sample bot build did not produce $source." }
            Files.walk(source).use { paths ->
                paths.forEach { path ->
                    val target = destination.resolve(name).resolve(source.relativize(path).toString())
                    if (Files.isDirectory(path)) Files.createDirectories(target)
                    else Files.copy(path, target, REPLACE_EXISTING)
                }
            }
        }
        return destination
    }

    private fun availableServerPort(): Int {
        // The GUI stores its local port as a signed short.
        repeat(30) {
            val port = (10_000..Short.MAX_VALUE.toInt()).random()
            try {
                return ServerSocket(port).use { it.localPort }
            } catch (_: BindException) {
                // Try another port when a process already owns this one.
            }
        }
        error("Could not find a free port for the local battle server.")
    }

    private fun launchExtraBot(botDirectory: Path, diagnostics: Path, port: Int): Process {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        return ProcessBuilder(java, "-cp", "../lib/*", "Walls.java")
            .directory(botDirectory.resolve("Walls").toFile())
            .redirectOutput(diagnostics.resolve("extra-bot.stdout.log").toFile())
            .redirectError(diagnostics.resolve("extra-bot.stderr.log").toFile())
            .apply {
                environment()["SERVER_URL"] = "ws://localhost:$port"
                environment()["BOT_BOOTED"] = "true"
                environment()["BOT_NAME"] = "Extra Wall"
                environment()["BOT_VERSION"] = "1.0"
                environment()["BOT_AUTHORS"] = "Mathew Nelson, Flemming N. Larsen"
            }
            .start()
    }

    private fun JsonObject.isBattleDialog() = this["name"]?.jsonPrimitive?.content == "new_battle_dialog"

    private fun JsonObject.hasControl(name: String) = runCatching { control(name) }.isSuccess

    private fun JsonObject.control(name: String) = getValue("controls").jsonArray.map { it.jsonObject }
        .single { it["name"]?.jsonPrimitive?.content == name }

    private fun JsonObject.listItems(name: String) = getValue("lists").jsonArray.map { it.jsonObject }
        .single { it["name"]?.jsonPrimitive?.content == name }
        .getValue("items").jsonArray.map { it.jsonPrimitive.content }

    private fun JsonObject.text(name: String) = getValue("textComponents").jsonArray.map { it.jsonObject }
        .single { it["name"]?.jsonPrimitive?.content == name }["text"]?.jsonPrimitive?.content.orEmpty()

    private fun JsonObject.selectedIndex(name: String) = getValue("comboBoxes").jsonArray.map { it.jsonObject }
        .single { it["name"]?.jsonPrimitive?.content == name }["selectedIndex"]?.jsonPrimitive?.content?.toInt()
}

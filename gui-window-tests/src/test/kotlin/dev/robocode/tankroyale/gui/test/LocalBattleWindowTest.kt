package dev.robocode.tankroyale.gui.test

import java.awt.GraphicsEnvironment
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
        val botProcesses = mutableListOf<Process>()
        val sampleBots = listOf(
            "Walls" to "Walls",
            "SpinBot" to "Spin Bot",
            "Corners" to "Corners",
            "Crazy" to "Crazy",
            "Walls" to "Extra Wall",
        )

        try {
            GuiCliSession(temporaryProfileRoot, diagnostics, botDirectory).use { gui ->
              try {
                assertEquals("true", gui.receive()["ready"]?.jsonPrimitive?.content)
                gui.command("activate menu.battle")
                gui.awaitWindowState("Start Battle menu item") { it.any { window -> window.hasControl("item.start_battle") } }
                gui.command("activate item.start_battle")
                gui.awaitWindowState("New Battle dialog", Duration.ofSeconds(20)) {
                    it.any { window -> window["name"]?.jsonPrimitive?.content == "new_battle_dialog" }
                }
                gui.command("activate menu.server")
                gui.command("activate item.show_server_log")
                gui.awaitWindowState("local server log") { windows ->
                    windows.any { it["name"]?.jsonPrimitive?.content == "server_log_frame" }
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

                botProcesses += launchSampleBots(botDirectory, diagnostics, sampleBots)
                gui.awaitWindowState("five sample bot processes connected", Duration.ofSeconds(60)) { windows ->
                    windows.single { it.isBattleDialog() }.listItems("bots.joined").size == sampleBots.size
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

                gui.command("activate battle.start")
                val results = gui.awaitWindowState("completed battle results", Duration.ofSeconds(90)) { windows ->
                    windows.any { it["name"]?.jsonPrimitive?.content == "results_window" }
                }.single { it["name"]?.jsonPrimitive?.content == "results_window" }
                val rows = results.getValue("tables").jsonArray.map { it.jsonObject }
                    .single { it["name"]?.jsonPrimitive?.content == "results.table" }
                    .getValue("rows").jsonArray.map { row -> row.jsonArray.map { it.jsonPrimitive.content } }
                assertEquals(4, rows.size, "Results show all four participants")
                assertEquals(setOf("Walls", "Spin Bot", "Corners", "Crazy"), rows.map { it[1].substringBefore(" 1.0") }.toSet())
                assertEquals(setOf("1", "2", "3", "4"), rows.map { it[0] }.toSet())

                gui.command("activate menu.battle")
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
                gui.awaitWindowState("five bots eligible for TwinDuel", Duration.ofSeconds(45)) { windows ->
                    windows.single { it.isBattleDialog() }.listItems("bots.joined").size == sampleBots.size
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
            botProcesses.forEach { process ->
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

    private fun launchSampleBots(botDirectory: Path, diagnostics: Path, bots: List<Pair<String, String>>): List<Process> {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        return bots.mapIndexed { index, (directoryName, botName) ->
            val bot = botDirectory.resolve(directoryName)
            val logName = "bot-${index + 1}"
            ProcessBuilder(java, "-cp", "../lib/*", "$directoryName.java")
                .directory(bot.toFile())
                .redirectOutput(diagnostics.resolve("$logName.stdout.log").toFile())
                .redirectError(diagnostics.resolve("$logName.stderr.log").toFile())
                .apply {
                    environment()["SERVER_URL"] = "ws://localhost:7654"
                    environment()["BOT_BOOTED"] = "true"
                    environment()["BOT_NAME"] = botName
                    environment()["BOT_VERSION"] = "1.0"
                    environment()["BOT_AUTHORS"] = "Mathew Nelson, Flemming N. Larsen"
                }
                .start()
        }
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

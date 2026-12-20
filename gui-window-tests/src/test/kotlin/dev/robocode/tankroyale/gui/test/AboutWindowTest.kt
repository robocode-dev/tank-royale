package dev.robocode.tankroyale.gui.test

import java.awt.GraphicsEnvironment
import java.nio.file.Files
import java.nio.file.Path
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

package dev.robocode.tankroyale.gui.ui

import dev.robocode.tankroyale.look.StatusColors
import io.kotest.core.Tag
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldNotBe
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/** The windows take the colours that say how something stands from the shared look, and warnings are drawn in its red. */
class StatusColorsTest : StringSpec({
    tags(Tag("Unit"))

    val ui = listOf(Path.of("src", "main", "kotlin"), Path.of("gui", "src", "main", "kotlin")).first { Files.isDirectory(it) }
        .resolve("dev/robocode/tankroyale/gui/ui").toFile()

    fun source(path: String) = File(ui, path).readText()

    "the warnings about other people's code and about publishing are drawn in the shared red" {
        mapOf(
            "rumble/RumbleContributeDialog.kt" to "rumble.contribute.warning",
            "rumble/RumbleDownloadDialog.kt" to "rumble.download.warning",
            "rumble/RumbleSubmitDialog.kt" to "rumble.submit.public_notice",
        ).forEach { (file, key) ->
            source(file).lines().filter { "\"$key\"" in it }.filter { "StatusColors.bad()" !in it }.shouldBeEmpty()
        }
    }

    "no Rumble screen and not the server settings keep their own status colours" {
        val files = File(ui, "rumble").listFiles().orEmpty().filter { it.name.endsWith(".kt") && it.name != "RumbleCard.kt" } +
            File(ui, "config/ServerConfigDialog.kt")
        files.filter { Regex("""Color\(0x[0-9A-Fa-f]{2}(?:[0-9A-Fa-f]{4}\)|, *0x)""").containsMatchIn(it.readText()) }.map { it.name }.shouldBeEmpty()
        // Good and bad differ, on whichever theme is current.
        StatusColors.good() shouldNotBe StatusColors.bad()
        StatusColors.waiting() shouldNotBe StatusColors.stopping()
    }
})

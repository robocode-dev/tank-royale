package dev.robocode.tankroyale.gui.settings

import dev.robocode.tankroyale.common.util.UserDataDirectory
import dev.robocode.tankroyale.gui.ui.components.PortInputField
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.awt.EventQueue
import java.io.File

/** The build gives the tests a user data folder of their own, so the player's settings are not touched. */
class LocalPortTest : FunSpec({
    tags(Tag("Unit"))

    afterTest { EventQueue.invokeAndWait { ServerSettings.localPort = ServerSettings.DEFAULT_PORT } }

    test("a port above 32767 is typed, saved and used as it is") {
        EventQueue.invokeAndWait {
            PortInputField(ServerSettings.localPort).apply {
                addPortUpdatedHandler { ServerSettings.localPort = it }
                text = "50000"
            }
        }
        ServerSettings.localPort shouldBe 50000
        ServerSettings.serverUrl() shouldBe "ws://localhost:50000"
    }

    test("a port an earlier version saved as a negative number is the one the player typed") {
        val file = File(UserDataDirectory.get().apply { mkdirs() }, "server.properties")
        val saved = if (file.exists()) file.readText() else ""
        file.writeText("local-port=-15536\n")
        try {
            ServerSettings.localPort shouldBe 50000
        } finally {
            file.writeText(saved)
        }
    }
})

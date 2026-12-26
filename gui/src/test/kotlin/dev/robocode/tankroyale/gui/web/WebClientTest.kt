package dev.robocode.tankroyale.gui.web

import dev.robocode.tankroyale.common.util.UserDataDirectory
import dev.robocode.tankroyale.gui.audio.SoundActions
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.player.BattlePlayer
import dev.robocode.tankroyale.gui.player.ReplayBattlePlayer
import dev.robocode.tankroyale.gui.settings.ServerSettings
import dev.robocode.tankroyale.gui.ui.arena.ArenaPanel
import dev.robocode.tankroyale.gui.ui.arena.BattleInBrowserPanel
import dev.robocode.tankroyale.gui.ui.arena.BattlePanel
import dev.robocode.tankroyale.gui.ui.menu.MenuEventHandlers
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers
import dev.robocode.tankroyale.gui.ui.replay.ReplayDropHandler
import dev.robocode.tankroyale.gui.ui.replay.drop
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.awt.EventQueue
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File
import java.nio.file.Files
import javax.swing.JButton
import javax.swing.JMenuItem
import kotlin.time.Duration.Companion.seconds

/** The build gives the tests a user data folder of their own, so the player's settings are not touched. */
class WebClientTest : FunSpec({

    beforeSpec {
        File(UserDataDirectory.get().apply { mkdirs() }, "server.properties")
            .writeText("local-port=7999\nserver-secrets-enabled=true\ncontroller-secrets=from-the-settings\n")
        MenuEventHandlers
        BattlePanel
    }

    suspend fun battleIsShownIn(browser: Boolean) = eventually(5.seconds) {
        BattleInBrowserPanel.isVisible shouldBe browser
        ArenaPanel.isVisible shouldBe !browser
        SoundActions.isHeard shouldBe !browser
    }

    test("WEB-001: Positive: the command in the menu opens a page that gets the server from the settings")
        .config(tags = setOf(Tag("WEB-001"))) {
            val opened = mutableListOf<String>()
            val browse = WebClient.browse
            WebClient.browse = opened::add
            try {
                MenuEventTriggers.onOpenInBrowser(JMenuItem())
            } finally {
                WebClient.browse = browse
            }
            TestPage(opened.single()).use {
                it.server shouldBe mapOf("url" to "ws://localhost:7999", "secret" to "from-the-settings")
            }
        }

    test("WEB-001: Positive: a server chosen in the settings reaches the page, and nothing in the settings is lost")
        .config(tags = setOf(Tag("WEB-001"))) {
            TestPage(WebClient.pageUrl()).use { page ->
                try {
                    EventQueue.invokeAndWait {
                        repeat(100) { ServerSettings.addRemoteServer("ws://server-$it:7654", "controller-$it", "bot-$it") }
                        ServerSettings.useRemoteServerUrl = "ws://server-7:7654"
                        ServerSettings.useRemoteServer = true
                    }
                    page.next().toString() shouldBe
                        """{"type":"server","server":{"url":"ws://server-7:7654","secret":"controller-7"}}"""
                    val saved = mutableListOf<Pair<String, String>>()
                    EventQueue.invokeAndWait {
                        repeat(100) {
                            val server = ServerSettings.getRemoteServerData("ws://server-$it:7654")
                            saved += server.controllerSecret to server.botSecret
                        }
                    }
                    saved shouldBe List(100) { "controller-$it" to "bot-$it" }
                } finally {
                    EventQueue.invokeAndWait { ServerSettings.useRemoteServer = false }
                }
            }
        }

    test("WEB-005: Positive: the battle view and its sounds are off until the page is closed")
        .config(tags = setOf(Tag("WEB-005"))) {
            battleIsShownIn(browser = false)
            TestPage(WebClient.pageUrl()).use {
                battleIsShownIn(browser = false) // the page is not ready yet
                it.show()
                battleIsShownIn(browser = true)
            }
            battleIsShownIn(browser = false)
        }

    test("WEB-007: Positive: the button shows the battle in the Swing client and lets the page rest")
        .config(tags = setOf(Tag("WEB-007"))) {
            TestPage(WebClient.pageUrl()).use {
                it.show()
                battleIsShownIn(browser = true)
                BattleInBrowserPanel.components.filterIsInstance<JButton>().single().doClick()
                it.nextType() shouldBe "rest"
                battleIsShownIn(browser = false)
            }
        }

    test("WEB-005: Negative: a recorded battle is shown in the Swing client even when a page is open")
        .config(tags = setOf(Tag("WEB-005"))) {
            val recording = Files.createTempFile("recording", ".battle").toFile()
            recording.writeText("""{"type":"RoundStartedEvent","roundNumber":1}""")
            TestPage(WebClient.pageUrl()).use {
                it.show()
                battleIsShownIn(browser = true)
                Client.setPlayer(ReplayBattlePlayer(recording))
                battleIsShownIn(browser = false)
            }
            Client.stopGame()
            recording.delete()
        }

    // Leaves the recording as what the Swing client shows, as the test before it does, so they are last.
    test("WEB-014: Positive: a dropped recording is played in the Swing client in place of the one before")
        .config(tags = setOf(Tag("WEB-014"))) {
            val recording = Files.createTempFile("dropped", ".battle").toFile()
            recording.writeText("""{"type":"RoundStartedEvent","roundNumber":1}""")
            val earlier = ReplayBattlePlayer(recording)
            Client.setPlayer(earlier)
            val dropped = object : Transferable {
                override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor)
                override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor
                override fun getTransferData(flavor: DataFlavor) = listOf(recording)
            }
            val players = mutableListOf<BattlePlayer>()
            ClientEvents.onPlayerChanged.on(players) { players += it }
            drop(dropped, ReplayDropHandler()).first shouldBe true
            ClientEvents.onPlayerChanged.off(players)
            (players.single() is ReplayBattlePlayer && players.single() != earlier) shouldBe true
            Client.stopGame()
            recording.delete()
        }
})

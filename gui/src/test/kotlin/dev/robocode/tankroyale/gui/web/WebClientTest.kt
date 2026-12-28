package dev.robocode.tankroyale.gui.web

import dev.robocode.tankroyale.common.util.UserDataDirectory
import dev.robocode.tankroyale.common.util.Version
import dev.robocode.tankroyale.gui.audio.SoundActions
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.player.BattlePlayer
import dev.robocode.tankroyale.gui.player.ReplayBattlePlayer
import dev.robocode.tankroyale.gui.player.ReplayPosition
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import dev.robocode.tankroyale.gui.settings.ServerSettings
import dev.robocode.tankroyale.gui.ui.arena.ArenaPanel
import dev.robocode.tankroyale.gui.ui.arena.BattleInBrowserPanel
import dev.robocode.tankroyale.gui.ui.arena.BattlePanel
import dev.robocode.tankroyale.gui.ui.control.ControlPanel
import dev.robocode.tankroyale.gui.ui.menu.Menu
import dev.robocode.tankroyale.gui.ui.menu.MenuEventHandlers
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers
import dev.robocode.tankroyale.gui.ui.replay.ReplayDropHandler
import dev.robocode.tankroyale.gui.ui.replay.drop
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import kotlinx.coroutines.delay
import java.awt.EventQueue
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File
import java.nio.file.Files
import javax.swing.JButton
import javax.swing.JMenu
import javax.swing.JMenuItem
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The build gives the tests a user data folder of their own, so the player's settings are not touched. */
class WebClientTest : FunSpec({

    beforeSpec {
        File(UserDataDirectory.get().apply { mkdirs() }, "server.properties")
            .writeText("local-port=7999\nserver-secrets-enabled=true\ncontroller-secrets=from-the-settings\n")
        MenuEventHandlers
        BattlePanel
        ControlPanel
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

    test("WEB-027: Positive: the menus mark the page as experimental and open the form for feedback about it")
        .config(tags = setOf(Tag("WEB-027"))) {
            fun items(menu: JMenu): List<JMenuItem> =
                menu.menuComponents.filterIsInstance<JMenuItem>().flatMap { if (it is JMenu) items(it) else listOf(it) }

            val opened = mutableListOf<String>()
            val browse = WebClient.browse
            WebClient.browse = opened::add
            try {
                EventQueue.invokeAndWait {
                    val items = (0 until Menu.menuCount).flatMap { items(Menu.getMenu(it)) }
                    items.single { it.name == "item.open_in_browser" }.text shouldContain
                            Regex("experimental|eksperimentel", RegexOption.IGNORE_CASE)
                    items.single { it.name == "item.web_view_feedback" }.doClick()
                }
            } finally {
                WebClient.browse = browse
            }
            opened.single() shouldBe "https://github.com/robocode-dev/tank-royale/issues/new" +
                    "?template=web_client_feedback.yml&version=${Version.version}"
        }

    test("WEB-027: Positive: the command that opens the page is marked in every language, and the form is in the repository")
        .config(tags = setOf(Tag("WEB-027"))) {
            listOf("", "_da", "_es", "_ca").forEach { language ->
                val texts = File("src/main/resources/Menu$language.properties").readLines()
                texts.single { it.startsWith("item.open_in_browser") } shouldContain
                        Regex("experimental|eksperimentel", RegexOption.IGNORE_CASE)
            }
            // The addresses the page and the GUI open have the name of this file and of its field for the version.
            File("../.github/ISSUE_TEMPLATE/web_client_feedback.yml").readText() shouldContain "id: version"
        }

    test("WEB-026: Positive: the address of the page has the version for those who give feedback")
        .config(tags = setOf(Tag("WEB-026"))) {
            WebClient.pageUrl().substringBefore("#") shouldEndWith "&version=${Version.version}"
        }

    test("SND-004: Positive: the page is opened with the sound and the volume the Swing client is set to")
        .config(tags = setOf(Tag("SND-004"))) {
            val before = ConfigSettings.enableSounds to ConfigSettings.soundVolume
            try {
                WebClient.pageUrl() shouldContain "&sound=on&volume=50&" // as in a new installation
                ConfigSettings.enableSounds = false
                ConfigSettings.soundVolume = 35
                WebClient.pageUrl() shouldContain "&sound=off&volume=35&"
            } finally {
                ConfigSettings.enableSounds = before.first
                ConfigSettings.soundVolume = before.second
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

    test("WEB-023: Positive: the page gets the complete address and the secret of a server with an encrypted connection")
        .config(tags = setOf(Tag("WEB-023"))) {
            TestPage(WebClient.pageUrl()).use { page ->
                try {
                    EventQueue.invokeAndWait {
                        ServerSettings.addRemoteServer("wss://example.org/tankroyale", "its-secret", "")
                        ServerSettings.useRemoteServerUrl = "wss://example.org/tankroyale"
                        ServerSettings.useRemoteServer = true
                    }
                    page.next().toString() shouldBe
                        """{"type":"server","server":{"url":"wss://example.org:443/tankroyale","secret":"its-secret"}}"""
                } finally {
                    EventQueue.invokeAndWait {
                        ServerSettings.useRemoteServer = false
                        ServerSettings.removeRemoteServer("wss://example.org/tankroyale")
                    }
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

    /** The turns of a recording, with one bot, and results at the end. */
    fun recordingOf(turns: Int, hasResults: Boolean = true) = Files.createTempFile("recording", ".battle").toFile().apply {
        deleteOnExit()
        writeText((1..turns).joinToString("\n", postfix = "\n") {
            """{"type":"TickEventForObserver","roundNumber":1,"turnNumber":$it,"bulletStates":[],"events":[],"botStates":[""" +
                    """{"id":1,"sessionId":"a","name":"Bot","version":"1","isDroid":false,"energy":100,"x":$it,"y":50,"direction":0,"gunDirection":0,""" +
                    """"radarDirection":0,"radarSweep":0,"speed":0,"turnRate":0,"gunTurnRate":0,"radarTurnRate":0,"gunHeat":0,""" +
                    """"enemyCount":0,"isDebuggingEnabled":false}]}"""
        } + if (hasResults) """{"type":"GameEndedEventForObserver","numberOfRounds":1,"results":[]}""" else "")
    }

    fun <T> onEventThread(action: () -> T): T {
        var result: Result<T>? = null
        EventQueue.invokeAndWait { result = runCatching(action) }
        return result!!.getOrThrow()
    }

    fun play(turns: Int) = onEventThread { ReplayBattlePlayer(recordingOf(turns)).also(Client::setPlayer) }

    suspend fun areControlsShown(shown: Boolean) = eventually(5.seconds) {
        ControlPanel.components.map { it.isVisible } shouldBe listOf(shown, !shown)
    }

    // The tests from here leave a recording as what the Swing client shows, so they are last.
    test("WEB-015: Positive: a recording is played on the page and goes on in the Swing client from the page's turn")
        .config(tags = setOf(Tag("WEB-015"))) {
            val player = play(300)
            TestPage(WebClient.pageUrl()).use {
                val number = it.numberIn(it.hello)
                battleIsShownIn(browser = false) // the page is not ready yet
                it.contentOf(number) shouldBe player.replayFile.readText()
                it.take(number) shouldBe """{"turn":${player.position.turn},"paused":false}"""
                battleIsShownIn(browser = true)
                areControlsShown(false)
                val left = player.position
                onEventThread { Client.pauseGame(); Client.doNextTurn(); player.seekToTurn(9) }
                delay(300.milliseconds)
                player.position shouldBe left
                it.tellReached(number, 200, true) shouldBe 204
            }
            battleIsShownIn(browser = false)
            areControlsShown(true)
            eventually(5.seconds) { player.position shouldBe ReplayPosition(200, true) }
            Client.currentTick?.turnNumber shouldBe 201
            Client.stopGame()
        }

    test("WEB-015: Positive: a recording that plays when it is taken back plays on")
        .config(tags = setOf(Tag("WEB-015"))) {
            val player = play(300)
            onEventThread { Client.pauseGame() }
            TestPage(WebClient.pageUrl()).use {
                val number = it.numberIn(it.hello)
                it.take(number) shouldContain "true"
                it.tellReached(number, 100, false)
                WebClient.showInSwing()
                eventually(5.seconds) { player.position.isPaused shouldBe false }
                eventually(5.seconds) { player.position.turn shouldBeGreaterThan 103 }
            }
            Client.stopGame()
        }

    test("WEB-015: Positive: the results of a recording taken back at its last turn wait until the player goes on")
        .config(tags = setOf(Tag("WEB-015"))) {
            val results = mutableListOf<Any>()
            val owner = Any()
            ClientEvents.onGameEnded.on(owner) { results += it }
            val player = play(50)
            TestPage(WebClient.pageUrl()).use {
                val number = it.numberIn(it.hello)
                it.take(number)
                it.tellReached(number, 49, true)
            }
            eventually(5.seconds) { player.position shouldBe ReplayPosition(49, true) }
            Client.currentTick?.turnNumber shouldBe 50
            results.shouldBeEmpty()
            onEventThread { Client.resumeGame() }
            eventually(5.seconds) { results.size shouldBe 1 }
            ClientEvents.onGameEnded.off(owner)
            TestPage(WebClient.pageUrl()).use { it.numberIn(it.hello) shouldBe null } // it has ended
        }

    test("WEB-015: Negative: a recording without results is not offered when it has come to its end")
        .config(tags = setOf(Tag("WEB-015"))) {
            val player = onEventThread { ReplayBattlePlayer(recordingOf(5, hasResults = false)).also(Client::setPlayer) }
            eventually(5.seconds) { player.isRunning() shouldBe false }
            eventually(5.seconds) { TestPage(WebClient.pageUrl()).use { it.numberIn(it.hello) shouldBe null } }
            player.position shouldBe ReplayPosition(4, true)
            onEventThread { Client.stopGame() }
        }

    test("WEB-015: Positive: a recording opened while a page shows the battles is left to that page")
        .config(tags = setOf(Tag("WEB-015"))) {
            onEventThread { Client.stopGame() }
            // The player has moved in it before it is stopped, though it does not hold the setup of the battle.
            play(300).also { onEventThread { it.seekToTurn(5); Client.stopGame() } }
            TestPage(WebClient.pageUrl()).use {
                it.show() shouldBe 204
                val player = play(300)
                val number = generateSequence { it.next() }.firstNotNullOf(it::numberIn)
                eventually(5.seconds) { player.isAway shouldBe true }
                battleIsShownIn(browser = true)
                it.take(number) shouldBe """{"turn":0,"paused":false}"""
            }
            eventually(5.seconds) { Client.replayPlayer!!.isAway shouldBe false }
            Client.stopGame()
        }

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
            val owner = Any()
            ClientEvents.onPlayerChanged.on(owner) { players += it }
            drop(dropped, ReplayDropHandler()).first shouldBe true
            ClientEvents.onPlayerChanged.off(owner)
            (players.single() is ReplayBattlePlayer && players.single() != earlier) shouldBe true
            Client.stopGame()
            recording.delete()
        }
})

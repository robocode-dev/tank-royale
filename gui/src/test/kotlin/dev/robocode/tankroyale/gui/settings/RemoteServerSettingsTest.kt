package dev.robocode.tankroyale.gui.settings

import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.awt.EventQueue

/** The build gives the tests a user data folder of their own, so the player's settings are not touched. */
class RemoteServerSettingsTest : FunSpec({

    fun onEventThread(action: () -> Unit) {
        var result = Result.success(Unit)
        EventQueue.invokeAndWait { result = runCatching(action) }
        result.getOrThrow()
    }

    afterTest {
        onEventThread {
            ServerSettings.useRemoteServer = false
            ServerSettings.remoteServerUrls.toList().forEach(ServerSettings::removeRemoteServer)
        }
    }

    fun secretsOf(url: String): Pair<String, String> {
        ServerSettings.useRemoteServerUrl = url
        return ServerSettings.controllerSecret() to ServerSettings.botSecret()
    }

    test("WEB-023: Positive: the secrets of a server are found however its address is written")
        .config(tags = setOf(Tag("WEB-023"))) {
            onEventThread {
                ServerSettings.addRemoteServer("ws://old", "old-c", "old-b")
                ServerSettings.addRemoteServer("ws://old:7655", "other-c", "other-b")
                ServerSettings.addRemoteServer("wss://example.org", "new-c", "new-b")
                ServerSettings.addRemoteServer("wss://example.org/second", "second-c", "second-b")
                ServerSettings.useRemoteServer = true

                secretsOf("ws://old") shouldBe ("old-c" to "old-b")
                secretsOf("ws://old:7654") shouldBe ("old-c" to "old-b")
                secretsOf("ws://old:7655") shouldBe ("other-c" to "other-b")
                secretsOf("wss://example.org") shouldBe ("new-c" to "new-b")
                secretsOf("wss://example.org:443") shouldBe ("new-c" to "new-b")
                ServerSettings.selectedRemoteServer() shouldBe "wss://example.org"
                secretsOf("wss://example.org/second") shouldBe ("second-c" to "second-b")
                secretsOf("ws://example.org") shouldBe ("" to "")
                ServerSettings.selectedRemoteServer() shouldBe null
            }
        }

    test("WEB-023: Positive: a server whose address is changed keeps its place and gets the new secrets")
        .config(tags = setOf(Tag("WEB-023"))) {
            onEventThread {
                ServerSettings.addRemoteServer("ws://first", "1", "1")
                ServerSettings.addRemoteServer("ws://second", "2", "2")
                ServerSettings.updateRemoteServer("ws://first", " wss://first ", "3", "4")
                ServerSettings.remoteServerUrls shouldBe listOf("wss://first", "ws://second")
                val changed = ServerSettings.getRemoteServerData("wss://first")
                (changed.controllerSecret to changed.botSecret) shouldBe ("3" to "4")
                ServerSettings.getRemoteServerData("ws://second").controllerSecret shouldBe "2"
            }
        }
})

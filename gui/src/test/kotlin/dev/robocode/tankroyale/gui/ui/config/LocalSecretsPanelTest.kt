package dev.robocode.tankroyale.gui.ui.config

import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.server.ServerProcess
import dev.robocode.tankroyale.gui.settings.ServerSettings
import dev.robocode.tankroyale.gui.ui.server.Server
import dev.robocode.tankroyale.gui.ui.server.ServerActions
import dev.robocode.tankroyale.gui.ui.server.ServerEventTriggers
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.Container
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.JButton
import javax.swing.JPasswordField
import kotlin.time.Duration.Companion.seconds

/** The build gives the tests a user data folder of their own, so the player's settings are not touched. */
class LocalSecretsPanelTest : FunSpec({

    fun <T> onEventThread(action: () -> T): T {
        var result: Result<T>? = null
        EventQueue.invokeAndWait { result = runCatching(action) }
        return result!!.getOrThrow()
    }

    val port = ServerSocket(0).use { it.localPort }
    val copied = mutableListOf<String>()
    val hasDisplay = !GraphicsEnvironment.isHeadless() // the server's log has a window

    fun Container.button(name: String) = components.filterIsInstance<JButton>().single { it.name == name }
    fun Container.field(name: String) = components.filterIsInstance<JPasswordField>().single { it.name == name }
    fun JPasswordField.isHidden() = echoCharIsSet()
    fun panel(answer: Boolean = true) = LocalSecretsPanel(copied::add) { _, _ -> answer }

    /** Whether the running server lets a program in as an observer, or a bot. */
    fun isLetIn(type: String, secret: String): Boolean {
        val answer = CompletableFuture<Boolean>()
        val socket = HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI("ws://localhost:$port"), object : WebSocket.Listener {
            private val text = StringBuilder()
            override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): java.util.concurrent.CompletionStage<*>? {
                text.append(data)
                if (last) {
                    val message = Json.parseToJsonElement(text.toString()).jsonObject
                    text.clear()
                    if (message["type"]?.jsonPrimitive?.content == "ServerHandshake") {
                        val session = message.getValue("sessionId").jsonPrimitive.content
                        webSocket.sendText(
                            """{"type":"$type","sessionId":"$session","name":"Test","version":"1","authors":["Test"],"secret":"$secret"}""", true
                        )
                        // The server closes the connection of one it does not let in.
                        CompletableFuture.delayedExecutor(1500, TimeUnit.MILLISECONDS).execute { answer.complete(true) }
                    }
                }
                webSocket.request(1)
                return null
            }

            override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): java.util.concurrent.CompletionStage<*>? {
                answer.complete(false)
                return null
            }
        }).get(5, TimeUnit.SECONDS)
        return answer.get(5, TimeUnit.SECONDS).also { socket.abort() }
    }

    beforeSpec {
        // Otherwise the real question about restarting the server would open a window and wait for an answer.
        ServerEventTriggers.onRebootLocalServer.off(ServerActions)
    }

    beforeTest {
        copied.clear()
        onEventThread {
            ServerSettings.localPort = port
            ServerSettings.useRemoteServer = false
            ServerSettings.serverSecretsEnabled = true
        }
    }

    afterSpec {
        onEventThread {
            Server.stopLocal()
            ServerSettings.serverSecretsEnabled = false
            ServerSettings.localPort = ServerSettings.DEFAULT_PORT
        }
    }

    test("GSS-001: Positive: the secrets are hidden until the player asks, and copied without being shown")
        .config(tags = setOf(Tag("GSS-001"))) {
            onEventThread {
                val panel = panel()
                for ((name, secret) in listOf("bot_secret" to ServerSettings.botSecret(), "controller_secret" to ServerSettings.controllerSecret())) {
                    val field = panel.field("server.$name")
                    secret shouldNotBe ""
                    String(field.password) shouldBe secret
                    field.isHidden() shouldBe true
                    panel.button("server.$name.copy").doClick()
                    copied.last() shouldBe secret
                    field.isHidden() shouldBe true
                    panel.button("server.$name.show").doClick()
                    field.isHidden() shouldBe false
                    panel.button("server.$name.show").doClick()
                    field.isHidden() shouldBe true
                }
                ServerSettings.botSecret() shouldNotBe ServerSettings.controllerSecret()
            }
        }

    test("GSS-001: Negative: nothing is shown or copied when the secrets are off or a remote server is used")
        .config(tags = setOf(Tag("GSS-001"))) {
            onEventThread {
                val panel = panel()
                val changes = listOf<(Boolean) -> Unit>(
                    { ServerSettings.serverSecretsEnabled = !it }, { ServerSettings.useRemoteServer = it }
                )
                for (change in changes) {
                    change(true)
                    panel.update()
                    panel.components.filterIsInstance<JPasswordField>().forEach { it.password.size shouldBe 0 }
                    panel.components.filterIsInstance<JButton>().forEach {
                        it.isEnabled shouldBe false
                        it.doClick()
                    }
                    copied.size shouldBe 0
                    change(false)
                }
            }
        }

    test("GSS-002: Positive: a running server starts again with new secrets, and refuses the old ones")
        .config(tags = setOf(Tag("GSS-002")), enabled = hasDisplay) {
            onEventThread { Server.startLocal() }
            val old = ServerSettings.controllerSecret() to ServerSettings.botSecret()
            eventually(10.seconds) { isLetIn("ObserverHandshake", old.first) shouldBe true }
            isLetIn("BotHandshake", old.second) shouldBe true

            var questions = 0
            val owner = Any()
            ServerEventTriggers.onRebootLocalServer.on(owner) { questions++ }
            onEventThread {
                val panel = panel()
                panel.button("server.bot_secret.show").doClick()
                panel.button("server.secrets.renew").doClick()
                String(panel.field("server.bot_secret").password) shouldBe ServerSettings.botSecret()
                panel.field("server.bot_secret").isHidden() shouldBe true
            }
            ServerEventTriggers.onRebootLocalServer.off(owner)
            questions shouldBe 0 // the player has already answered

            ServerSettings.controllerSecret() shouldNotBe old.first
            ServerSettings.botSecret() shouldNotBe old.second
            eventually(10.seconds) { isLetIn("ObserverHandshake", ServerSettings.controllerSecret()) shouldBe true }
            isLetIn("BotHandshake", ServerSettings.botSecret()) shouldBe true
            isLetIn("ObserverHandshake", old.first) shouldBe false
            isLetIn("BotHandshake", old.second) shouldBe false
            // The server sends its list of bots only to those it lets in.
            val lists = AtomicInteger()
            ClientEvents.onBotListUpdate.on(lists) { lists.incrementAndGet() }
            Server.connectOrStart() shouldBe true
            eventually(5.seconds) { lists.get() shouldBe 1 }
            ClientEvents.onBotListUpdate.off(lists)
            Client.isLivePlayerConnected() shouldBe true
        }

    test("GSS-003: Negative: nothing changes when the player does not confirm")
        .config(tags = setOf(Tag("GSS-003")), enabled = hasDisplay) {
            onEventThread { if (!ServerProcess.isRunning()) Server.startLocal() }
            val present = ServerSettings.controllerSecret() to ServerSettings.botSecret()
            eventually(10.seconds) { isLetIn("ObserverHandshake", present.first) shouldBe true }
            onEventThread { panel(answer = false).button("server.secrets.renew").doClick() }
            ServerProcess.hasOtherSettings() shouldBe false
            (ServerSettings.controllerSecret() to ServerSettings.botSecret()) shouldBe present
            isLetIn("ObserverHandshake", present.first) shouldBe true
        }

    test("GSS-001: Positive: the player is asked only once about the server when the secrets are turned on")
        .config(tags = setOf(Tag("GSS-001"))) {
            var questions = 0
            val owner = Any()
            onEventThread {
                Server.stopLocal()
                ServerSettings.serverSecretsEnabled = false
                ServerSettings.controllerSecrets = emptySet()
                ServerSettings.botSecrets = emptySet()
                ServerEventTriggers.onRebootLocalServer.on(owner) { questions++ }
                ServerSettings.serverSecretsEnabled = true
                panel()
                ServerEventTriggers.onRebootLocalServer.off(owner)
            }
            questions shouldBe 1
        }

    test("GSS-002: Positive: Cancel undoes the other changes but keeps the renewed secrets")
        .config(tags = setOf(Tag("GSS-002"))) {
            onEventThread {
                Server.stopLocal()
                ServerSettings.backup() // as the dialog does when it is opened
                ServerSettings.addRemoteServer("ws://added", "c", "b")
                ServerSettings.localPort = port - 1
                val old = ServerSettings.controllerSecret()
                panel().button("server.secrets.renew").doClick()
                val new = ServerSettings.controllerSecret() to ServerSettings.botSecret()
                ServerSettings.serverSecretsEnabled = false
                ServerSettings.restore()

                ServerSettings.localPort shouldBe port
                ServerSettings.remoteServerUrls.contains("ws://added") shouldBe false
                ServerSettings.serverSecretsEnabled shouldBe true
                (ServerSettings.controllerSecret() to ServerSettings.botSecret()) shouldBe new
                new.first shouldNotBe old
            }
        }

    test("Only a change that concerns the running server asks for a restart, until it is undone")
        .config(tags = setOf(Tag("Unit")), enabled = hasDisplay) {
            onEventThread { if (!ServerProcess.isRunning()) Server.startLocal() }
            onEventThread {
                ServerSettings.backup()
                ServerProcess.hasOtherSettings() shouldBe false
                ServerSettings.addRemoteServer("ws://added", "c", "b")
                ServerProcess.hasOtherSettings() shouldBe false
                ServerSettings.localPort = port - 1
                ServerProcess.hasOtherSettings() shouldBe true
                ServerSettings.initialPositionsEnabled = true
                ServerSettings.restore()
                ServerSettings.localPort shouldBe port
                ServerSettings.initialPositionsEnabled shouldBe true // not set in the dialog that restores
                ServerSettings.initialPositionsEnabled = false
                ServerProcess.hasOtherSettings() shouldBe false
            }
        }
})

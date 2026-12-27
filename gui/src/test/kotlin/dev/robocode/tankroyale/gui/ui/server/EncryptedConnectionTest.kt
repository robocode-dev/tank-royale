package dev.robocode.tankroyale.gui.ui.server

import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.settings.ServerSettings
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import java.awt.EventQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The build gives the tests a user data folder of their own, so the player's settings are not touched. */
class EncryptedConnectionTest : FunSpec({

    val certificate = TestCertificate()

    fun use(url: String, controllerSecret: String = "", botSecret: String = "") = EventQueue.invokeAndWait {
        ServerSettings.addRemoteServer(url, controllerSecret, botSecret)
        ServerSettings.useRemoteServerUrl = url
        ServerSettings.useRemoteServer = true
    }

    afterTest {
        EventQueue.invokeAndWait {
            Client.close()
            ServerSettings.useRemoteServer = false
            ServerSettings.remoteServerUrls.toList().forEach(ServerSettings::removeRemoteServer)
        }
    }

    test("WEB-023: Positive: the battle on a server behind an encrypting proxy is shown, with the secret of the server")
        .config(tags = setOf(Tag("WEB-023"))) {
            TestServer().use { server ->
                EncryptingProxy(certificate, server.port).use { proxy ->
                    val url = "wss://localhost:${proxy.port}/tankroyale"
                    use(url, "the-secret")
                    certificate.trusted { Server.connectOrStart() } shouldBe true
                    Client.isLivePlayerConnected() shouldBe true
                    eventually(5.seconds) { server.paths.toSet() shouldBe setOf("/tankroyale") }
                    eventually(5.seconds) { server.messages.single().contains("\"secret\":\"the-secret\"") shouldBe true }

                    server.broadcast(
                        """{"type":"TickEventForObserver","roundNumber":1,"turnNumber":7,"botStates":[],"bulletStates":[],"events":[]}"""
                    )
                    eventually(5.seconds) { Client.currentTick?.turnNumber shouldBe 7 }
                }
            }
        }

    test("WEB-023: Positive: a server is used as usual after its quiet connection was closed on the way")
        .config(tags = setOf(Tag("WEB-023"))) {
            TestServer().use { server ->
                EncryptingProxy(certificate, server.port).use { proxy ->
                    use("wss://localhost:${proxy.port}")
                    val lists = AtomicInteger()
                    ClientEvents.onBotListUpdate.on(lists) { lists.incrementAndGet() }
                    certificate.trusted { Server.connectOrStart() } shouldBe true
                    eventually(5.seconds) { server.messages.size shouldBe 1 }
                    server.cutConnections()
                    eventually(5.seconds) { Client.isLivePlayerConnected() shouldBe false }
                    certificate.trusted { Server.connectOrStart() } shouldBe true
                    eventually(5.seconds) { server.messages.size shouldBe 2 }
                    server.broadcast("""{"type":"BotListUpdate","bots":[]}""")
                    eventually(5.seconds) { lists.get() shouldBe 1 }
                    delay(200.milliseconds)
                    lists.get() shouldBe 1 // and not once more for the connection that is gone
                    ClientEvents.onBotListUpdate.off(lists)
                }
            }
        }

    test("WEB-024: Negative: a server with a certificate that is not trusted is not used, and the reason is known")
        .config(tags = setOf(Tag("WEB-024"))) {
            TestServer().use { server ->
                EncryptingProxy(certificate, server.port).use { proxy ->
                    RemoteServer.status("wss://localhost:${proxy.port}") shouldBe RemoteServer.Status.CERTIFICATE_NOT_TRUSTED
                    certificate.trusted { RemoteServer.status("wss://localhost:${proxy.port}") } shouldBe RemoteServer.Status.RUNNING
                    eventually(5.seconds) { server.paths.size shouldBe 1 } // only the one that trusts it
                }
            }
        }

    test("WEB-024: Negative: a trusted certificate for another address is not accepted")
        .config(tags = setOf(Tag("WEB-024"))) {
            val foreign = TestCertificate("example.org")
            TestServer().use { server ->
                EncryptingProxy(foreign, server.port).use { proxy ->
                    foreign.trusted { RemoteServer.status("wss://localhost:${proxy.port}") } shouldBe
                            RemoteServer.Status.CERTIFICATE_NOT_TRUSTED
                    server.paths.size shouldBe 0
                }
            }
        }

    test("WEB-024: Negative: a server that does not answer or does not encrypt is not blamed on its certificate")
        .config(tags = setOf(Tag("WEB-024"))) {
            val port = TestServer().use { server ->
                RemoteServer.status("wss://localhost:${server.port}") shouldBe RemoteServer.Status.NOT_FOUND
                server.port
            }
            RemoteServer.status("wss://localhost:$port") shouldBe RemoteServer.Status.NOT_FOUND
            RemoteServer.status("ws://localhost:$port") shouldBe RemoteServer.Status.NOT_FOUND
        }
})

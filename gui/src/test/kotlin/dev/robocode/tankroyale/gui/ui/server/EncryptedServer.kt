package dev.robocode.tankroyale.gui.ui.server

import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.file.Files
import java.security.KeyStore
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread

/** A certificate for this computer, made for the test and signed by nobody else, so nothing trusts it until told to. */
class TestCertificate(name: String = "localhost") {
    private val password = "for-the-test".toCharArray()
    private val keyStore: KeyStore

    init {
        val directory = Files.createTempDirectory("certificate").toFile()
        try {
            val file = File(directory, "key.p12")
            val keytool = ProcessBuilder(
                File(System.getProperty("java.home"), "bin/keytool").path, "-genkeypair", "-alias", "server",
                "-keyalg", "EC", "-dname", "CN=$name", "-ext", "san=dns:$name", "-storetype", "PKCS12",
                "-keystore", file.path, "-storepass", String(password)
            ).redirectErrorStream(true).start()
            val output = keytool.inputStream.bufferedReader().readText()
            check(keytool.waitFor() == 0) { output }
            keyStore = KeyStore.getInstance(file, password)
        } finally {
            directory.deleteRecursively()
        }
    }

    /** What the proxy uses, and what a program that trusts the certificate uses. */
    val context: SSLContext = SSLContext.getInstance("TLS").apply {
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keyStore, password) }
        val trusted = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setCertificateEntry("server", keyStore.getCertificate("server"))
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trusted) }
        init(keys.keyManagers, trust.trustManagers, null)
    }

    /** Lets the program trust the certificate while the action runs. */
    fun <T> trusted(action: () -> T): T {
        val usual = SSLContext.getDefault()
        SSLContext.setDefault(context)
        try {
            return action()
        } finally {
            SSLContext.setDefault(usual)
        }
    }
}

/** A proxy that provides the encryption for a server on this computer, which knows nothing about it. */
class EncryptingProxy(certificate: TestCertificate, private val serverPort: Int) : AutoCloseable {
    private val listener = certificate.context.serverSocketFactory.createServerSocket(0)
    private val sockets = CopyOnWriteArrayList<Socket>()

    val port: Int get() = listener.localPort

    init {
        thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val client = listener.accept().also(sockets::add)
                    val server = Socket("localhost", serverPort).also(sockets::add)
                    pass(client, server)
                    pass(server, client)
                }
            }
        }
    }

    private fun pass(from: Socket, to: Socket) = thread(isDaemon = true) {
        runCatching { from.inputStream.transferTo(to.outputStream) }
        cut(from, to)
    }

    private fun cut(vararg some: Socket) = some.forEach { runCatching { it.close() } }

    override fun close() {
        listener.close()
        cut(*sockets.toTypedArray())
    }
}

/** Greets like the real server and keeps what it hears. */
class TestServer : WebSocketServer(InetSocketAddress("localhost", 0)), AutoCloseable {
    val paths = CopyOnWriteArrayList<String>()
    val messages = CopyOnWriteArrayList<String>()
    private val isStarted = CountDownLatch(1)

    init {
        isDaemon = true
        start()
        check(isStarted.await(5, TimeUnit.SECONDS)) { "The server did not start" }
    }

    override fun onStart() = isStarted.countDown()

    override fun onOpen(connection: WebSocket, handshake: ClientHandshake) {
        paths += handshake.resourceDescriptor
        connection.send("""{"type":"ServerHandshake","sessionId":"session","name":"Test","version":"1","variant":"Tank Royale","gameTypes":["melee"]}""")
    }

    override fun onMessage(connection: WebSocket, message: String) {
        messages += message
    }

    override fun onClose(connection: WebSocket, code: Int, reason: String, isRemote: Boolean) {}
    override fun onError(connection: WebSocket?, exception: Exception) {}

    /** Ends the connections as a proxy does when they have been quiet for a while. */
    fun cutConnections() = connections.toList().forEach { it.close() }

    override fun close() = stop(1000)
}

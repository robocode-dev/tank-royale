package dev.robocode.tankroyale.gui.ui.server

import dev.robocode.tankroyale.gui.settings.ServerSettings
import dev.robocode.tankroyale.gui.util.WsUrl
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.net.http.WebSocket.Listener
import java.security.cert.CertificateException
import java.time.Duration

object RemoteServer {

    enum class Status {
        RUNNING,
        NOT_FOUND,

        /** The server answers, but its certificate is not trusted, has expired or belongs to another address. */
        CERTIFICATE_NOT_TRUSTED
    }

    private val CONNECTION_TIMEOUT = Duration.ofMillis(500)

    /** An encrypted connection takes several round trips to a server that can be far away. */
    private val ENCRYPTED_CONNECTION_TIMEOUT = Duration.ofSeconds(3)

    fun isRunning(): Boolean = status() == Status.RUNNING

    fun status(serverUrl: String = ServerSettings.serverUrl()): Status =
        try {
            val url = WsUrl(serverUrl)
            HttpClient.newBuilder().build().newWebSocketBuilder()
                .connectTimeout(if (url.isEncrypted) ENCRYPTED_CONNECTION_TIMEOUT else CONNECTION_TIMEOUT)
                .buildAsync(url.uri, object : Listener {
                    override fun onOpen(webSocket: WebSocket) {
                        webSocket.abort() // close connection
                    }
                }).join()
            Status.RUNNING
        } catch (ex: Exception) {
            if (generateSequence<Throwable>(ex) { it.cause }.any { it is CertificateException }) {
                Status.CERTIFICATE_NOT_TRUSTED
            } else {
                Status.NOT_FOUND
            }
        }
}

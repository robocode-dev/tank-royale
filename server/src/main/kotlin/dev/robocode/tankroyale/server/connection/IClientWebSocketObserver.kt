package dev.robocode.tankroyale.server.connection

import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake

interface IClientWebSocketObserver {
    fun onOpen(clientSocket: WebSocket, handshake: ClientHandshake)

    fun onClose(clientSocket: WebSocket, code: Int, reason: String, remote: Boolean)

    fun onMessage(clientSocket: WebSocket, message: String)

    fun onError(clientSocket: WebSocket?, exception: Exception)

    /** Puts the message in the queue of the connection at once, so a client gets messages in the order they are sent. */
    fun send(clientSocket: WebSocket, message: String)

    fun broadcast(clientSockets: Collection<WebSocket>, message: String)
}
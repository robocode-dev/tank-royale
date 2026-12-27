package dev.robocode.tankroyale.gui.util

import dev.robocode.tankroyale.gui.settings.ServerSettings
import java.net.URI

/**
 * The complete address of a server from one that can lack the scheme and the port, like `localhost`, `ws://localhost`,
 * `localhost:80` or `wss://example.org/tankroyale`.
 * If the scheme is missing, [ServerSettings.DEFAULT_SCHEME] is used.
 * If the port is missing, [ServerSettings.DEFAULT_PORT] is used for `ws`, and [DEFAULT_ENCRYPTED_PORT] for `wss`.
 */
class WsUrl(partialUrl: String) {

    val uri: URI

    init {
        val (scheme, server, path) = ADDRESS.matchEntire(partialUrl.trim())!!.destructured
        val completeScheme = scheme.lowercase().ifEmpty { ServerSettings.DEFAULT_SCHEME }
        val port = when {
            PORT.containsMatchIn(server) -> ""
            completeScheme == ENCRYPTED_SCHEME -> ":$DEFAULT_ENCRYPTED_PORT"
            else -> ":${ServerSettings.DEFAULT_PORT}"
        }
        uri = URI("$completeScheme://$server$port${if (path == "/") "" else path}")
    }

    /** The scheme, host name and port, and the path if there is one. */
    val origin: String get() = uri.toString()

    val isEncrypted: Boolean get() = uri.scheme == ENCRYPTED_SCHEME

    override fun equals(other: Any?): Boolean = (other is WsUrl && uri == other.uri)

    override fun hashCode(): Int = uri.hashCode()

    companion object {
        /** The usual port of a proxy that provides the encryption. */
        const val DEFAULT_ENCRYPTED_PORT = 443

        private const val ENCRYPTED_SCHEME = "wss"
        private val ADDRESS = Regex("(?:(wss?)://)?([^/?#]*)(.*)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val PORT = Regex(":\\d+$")
        private val SCHEME = Regex("^wss?://", RegexOption.IGNORE_CASE)

        /** An address must have a scheme to be valid, so that the player sees whether the connection is encrypted. */
        fun isValidWsUrl(url: String): Boolean {
            val trimmedUrl = url.trim()
            if (!SCHEME.containsMatchIn(trimmedUrl) || trimmedUrl.endsWith(".")) {
                return false
            }
            return try {
                // https://docs.oracle.com/javase/8/docs/api/java/net/URI.html#parseServerAuthority--
                val uri = URI(trimmedUrl).parseServerAuthority()
                uri.port <= 0xFFFF && uri.fragment == null // a WebSocket address cannot have a fragment
            } catch (_: Exception) {
                false
            }
        }
    }
}

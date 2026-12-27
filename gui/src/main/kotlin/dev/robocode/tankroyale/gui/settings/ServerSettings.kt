package dev.robocode.tankroyale.gui.settings

import dev.robocode.tankroyale.gui.ui.server.ServerEventTriggers
import dev.robocode.tankroyale.gui.util.RegisterWsProtocol
import dev.robocode.tankroyale.gui.util.WsUrl
import java.util.*
import javax.crypto.KeyGenerator

object ServerSettings : PropertiesStore("Robocode Server Settings", "server.properties") {

    const val DEFAULT_SCHEME = "ws"
    const val DEFAULT_PORT = 7654

    private const val LOCALHOST_URL = "$DEFAULT_SCHEME://localhost"

    private const val CONTROLLER_SECRETS = "controller-secrets"
    private const val BOT_SECRETS = "bots-secrets"
    private const val LOCAL_PORT = "local-port"
    private const val USE_REMOTE_SERVER = "use-remote-server"
    private const val USE_REMOTE_SERVER_URL = "use-remote-server-url"
    private const val REMOTE_SERVER_URLS = "remote-server-urls"
    private const val REMOTE_SERVER_CONTROLLER_SECRETS = "remote-server-controller-secrets"
    private const val REMOTE_SERVER_BOT_SECRETS = "remote-server-bot-secrets"
    private const val INITIAL_POSITION_ENABLED = "initial-position-enabled"
    private const val SERVER_SECRETS_ENABLED = "server-secrets-enabled"

    init {
        @Suppress("UnusedExpression")
        RegisterWsProtocol // work-around for ws:// with URI class

        onSaved.on(this) { if (!isRenewing) ServerEventTriggers.onRebootLocalServer(true /* setting changed */) }
    }

    /** The player has already been asked about starting the server again. */
    private var isRenewing = false

    fun serverUrl(): String = if (useRemoteServer) useRemoteServerUrl else localhostUrl()

    private fun localhostUrl(): String = "$LOCALHOST_URL:$localPort"

    var localPort: Int
        // Earlier versions saved a port above 32767 as a negative number. These bits are the port that was meant.
        get() = load(LOCAL_PORT, "$DEFAULT_PORT").toInt() and 0xFFFF
        set(value) {
            save(LOCAL_PORT, value.toString())
        }

    var useRemoteServer: Boolean
        get() = load(USE_REMOTE_SERVER, "false").toBoolean()
        set(value) {
            if (load(USE_REMOTE_SERVER) == null && !value) return

            save(USE_REMOTE_SERVER, value.toString())
        }

    /** The complete address of the remote server to use. It can be saved without a port. */
    var useRemoteServerUrl: String
        get() = WsUrl(savedRemoteServerUrl()).origin
        set(value) {
            save(USE_REMOTE_SERVER_URL, value)
        }

    var remoteServerUrls: ArrayList<String>
        get() = loadIndexedProperties(REMOTE_SERVER_URLS)
        set(value) {
            saveIndexedProperties(REMOTE_SERVER_URLS, value)
        }

    fun controllerSecret(): String {
        load()
        return controllerSecrets.firstOrNull() ?: ""
    }

    fun botSecret(): String {
        load()
        return botSecrets.firstOrNull() ?: ""
    }

    var controllerSecrets: Set<String>
        get() = if (useRemoteServer) {
            setOf(remoteServerControllerSecret())
        } else {
            if (!serverSecretsEnabled) emptySet() else getPropertyAsSet(CONTROLLER_SECRETS).ifEmpty {
                controllerSecrets = setOf(generateSecret())
                controllerSecrets
            }
        }
        set(value) {
            setPropertyBySet(CONTROLLER_SECRETS, value)
            save()
        }

    var botSecrets: Set<String>
        get() =
            if (useRemoteServer) {
                setOf(remoteServerBotSecret())
            } else { // local server
                if (!serverSecretsEnabled) emptySet() else getPropertyAsSet(BOT_SECRETS).ifEmpty {
                    botSecrets = setOf(generateSecret())
                    botSecrets
                }
            }
        set(value) {
            setPropertyBySet(BOT_SECRETS, value)
            save()
        }

    private fun savedRemoteServerUrl(): String = load(USE_REMOTE_SERVER_URL, localhostUrl())

    /** The remote server to use as it is written in the list of remote servers, or null if it is not there. */
    fun selectedRemoteServer(): String? = remoteServerUrls.getOrNull(remoteServerIndex())

    /** Finds the server to use as it is written, or else one with the same complete address. */
    private fun remoteServerIndex(): Int {
        val url = savedRemoteServerUrl().trim()
        val index = remoteServerUrls.indexOf(url)
        return if (index >= 0) index else remoteServerUrls.indexOfFirst { runCatching { WsUrl(it) == WsUrl(url) }.getOrDefault(false) }
    }

    private fun remoteServerControllerSecret(): String {
        val index = remoteServerIndex()
        return if (index >= 0) remoteServerControllerSecrets[index] else ""
    }

    private fun remoteServerBotSecret(): String {
        val index = remoteServerIndex()
        return if (index >= 0) remoteServerBotSecrets[index] else ""
    }

    var initialPositionsEnabled: Boolean
        get() = load(INITIAL_POSITION_ENABLED, "false").toBoolean()
        set(value) {
            save(INITIAL_POSITION_ENABLED, value.toString())
            keepOnRestore(INITIAL_POSITION_ENABLED) // set in another dialog than the one that restores
        }

    var serverSecretsEnabled: Boolean
        get() = load(SERVER_SECRETS_ENABLED, "false").toBoolean()
        set(value) {
            // Read first, as each reading replaces what has been set and not saved yet.
            val missingSecrets = if (value) listOf(CONTROLLER_SECRETS, BOT_SECRETS).filter { getPropertyAsSet(it).isEmpty() } else emptyList()
            load()
            // Saved together with the setting, so that the player is asked only once about starting the server again.
            missingSecrets.forEach { set(it, generateSecret()) }
            set(SERVER_SECRETS_ENABLED, value.toString())
            save()
        }

    /** Makes new secrets for the local server instead of all the present ones. */
    fun renewSecrets() {
        load()
        set(CONTROLLER_SECRETS, generateSecret())
        set(BOT_SECRETS, generateSecret())
        isRenewing = true
        try {
            save()
        } finally {
            isRenewing = false
        }
        // The player has confirmed the new secrets, and a running server uses them.
        listOf(CONTROLLER_SECRETS, BOT_SECRETS).forEach(::keepOnRestore)
    }

    fun addRemoteServer(serverUrl: String, controllerSecret: String, botSecret: String) {
        val updatedRemoteServerUrls = ArrayList(remoteServerUrls)
        val updatedRemoteServerControllerSecrets = ArrayList(remoteServerControllerSecrets)
        val updatedRemoteServerBotSecrets = ArrayList(remoteServerBotSecrets)

        updatedRemoteServerUrls += serverUrl.trim()
        updatedRemoteServerControllerSecrets += controllerSecret.trim()
        updatedRemoteServerBotSecrets += botSecret.trim()

        saveIndexedProperties(REMOTE_SERVER_URLS, updatedRemoteServerUrls)
        saveIndexedProperties(REMOTE_SERVER_CONTROLLER_SECRETS, updatedRemoteServerControllerSecrets)
        saveIndexedProperties(REMOTE_SERVER_BOT_SECRETS, updatedRemoteServerBotSecrets)
    }

    fun removeRemoteServer(serverUrl: String) {
        val index = remoteServerUrls.indexOf(serverUrl.trim())
        if (index < 0) throw IllegalStateException("Remote server url not found: $serverUrl")

        val updatedRemoteServerUrls = ArrayList(remoteServerUrls)
        val updatedRemoteServerControllerSecrets = ArrayList(remoteServerControllerSecrets)
        val updatedRemoteServerBotSecrets = ArrayList(remoteServerBotSecrets)

        try {
            updatedRemoteServerUrls.removeAt(index)
            updatedRemoteServerControllerSecrets.removeAt(index)
            updatedRemoteServerBotSecrets.removeAt(index)
        } catch (_: IndexOutOfBoundsException) {
        }

        saveIndexedProperties(REMOTE_SERVER_URLS, updatedRemoteServerUrls)
        saveIndexedProperties(REMOTE_SERVER_CONTROLLER_SECRETS, updatedRemoteServerControllerSecrets)
        saveIndexedProperties(REMOTE_SERVER_BOT_SECRETS, updatedRemoteServerBotSecrets)
    }

    /** The server keeps its place in the list, so that it is still the selected one. */
    fun updateRemoteServer(oldServerUrl: String, newServerUrl: String, controllerSecret: String, botSecret: String) {
        val index = remoteServerUrls.indexOf(oldServerUrl.trim())
        if (index < 0) throw IllegalStateException("Remote server url not found: $oldServerUrl")

        remoteServerUrls = ArrayList(remoteServerUrls).also { it[index] = newServerUrl.trim() }
        remoteServerControllerSecrets = ArrayList(remoteServerControllerSecrets).also { it[index] = controllerSecret.trim() }
        remoteServerBotSecrets = ArrayList(remoteServerBotSecrets).also { it[index] = botSecret.trim() }
    }

    fun getRemoteServerData(serverUrl: String): RemoteServerData {
        val index = remoteServerUrls.indexOf(serverUrl.trim())
        if (index < 0) throw IllegalStateException("Remote server url '$serverUrl' not found")

        val controllerSecret = remoteServerControllerSecrets[index]
        val botSecret = remoteServerBotSecrets[index]
        return RemoteServerData(serverUrl, controllerSecret, botSecret)
    }

    private fun generateSecret(): String {
        val secretKey = KeyGenerator.getInstance("AES").generateKey()
        val encodedKey = Base64.getEncoder().encodeToString(secretKey.encoded)
        // Remove trailing '=='
        return encodedKey.substring(0, encodedKey.length - 2)
    }

    private var remoteServerControllerSecrets: ArrayList<String>
        get() = loadIndexedProperties(REMOTE_SERVER_CONTROLLER_SECRETS)
        set(value) {
            saveIndexedProperties(REMOTE_SERVER_CONTROLLER_SECRETS, value)
        }

    private var remoteServerBotSecrets: ArrayList<String>
        get() = loadIndexedProperties(REMOTE_SERVER_BOT_SECRETS)
        set(value) {
            saveIndexedProperties(REMOTE_SERVER_BOT_SECRETS, value)
        }

    class RemoteServerData(
        val serverUrl: String,
        val controllerSecret: String,
        val botSecret: String
    )
}

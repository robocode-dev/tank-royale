package dev.robocode.tankroyale.gui.web

import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import dev.robocode.tankroyale.gui.settings.ServerSettings
import dev.robocode.tankroyale.gui.util.Browser
import java.awt.EventQueue

/**
 * The web client as the Swing client sees it. While a page in the browser shows the battle, the Swing client neither
 * draws it nor plays its sounds. A recorded battle is always shown here, because the web client cannot show it yet.
 */
object WebClient {

    /** Tells, on any thread, that [isShowingBattle] may have changed. */
    val onShowingChanged = Event<Unit>()

    /** The battle is shown in the browser and not in the Swing client. */
    val isShowingBattle: Boolean get() = server.isInitialized() && server.value.isPageShowing && !Client.isReplaying()

    private val server = lazy {
        WebClientServer(serverAddress()) { onShowingChanged(Unit) }
    }

    init {
        ClientEvents.onPlayerChanged.on(this) { onShowingChanged(Unit) }
        ServerSettings.onSaved.on(this) {
            // Even reading the settings changes the store they are kept in. It therefore waits until the change is complete,
            // and happens on the thread that changes them.
            if (server.isInitialized()) EventQueue.invokeLater { server.value.useServer(serverAddress()) }
        }
    }

    /** Opens a page in the player's browser. */
    internal var browse: (String) -> Unit = Browser::browse

    fun open() = browse(pageUrl())

    fun pageUrl() = server.value.pageUrl(ConfigSettings.language)

    private fun serverAddress() = ServerAddress(ServerSettings.serverUrl(), ServerSettings.controllerSecret())

    fun showInSwing() = server.value.stopShowing()
}

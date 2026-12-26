package dev.robocode.tankroyale.gui.web

import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import dev.robocode.tankroyale.gui.settings.ServerSettings
import dev.robocode.tankroyale.gui.util.Browser
import kotlin.concurrent.thread

/**
 * The web client as the Swing client sees it. While a page in the browser shows the battle, the Swing client neither
 * draws it nor plays its sounds. A recorded battle is always shown here, because the web client cannot show it yet.
 */
object WebClient {

    /** Tells, on any thread, that [isShowingBattle] may have changed. */
    val onShowingChanged = Event<Unit>()

    /** The battle is shown in the browser and not in the Swing client. */
    val isShowingBattle: Boolean get() = isPageShowing && !Client.isReplaying()

    @Volatile
    private var isPageShowing = false

    private val server = lazy {
        WebClientServer({ ServerAddress(ServerSettings.serverUrl(), ServerSettings.controllerSecret()) }) {
            isPageShowing = it
            onShowingChanged(Unit)
        }
    }

    init {
        ClientEvents.onPlayerChanged.on(this) { onShowingChanged(Unit) }
        ServerSettings.onSaved.on(this) {
            // Reading the settings can save them, so it has to wait until they have been saved.
            if (server.isInitialized()) thread(isDaemon = true) { server.value.updateServerAddress() }
        }
    }

    /** Opens a page in the player's browser. */
    internal var browse: (String) -> Unit = Browser::browse

    fun open() = browse(pageUrl())

    fun pageUrl() = server.value.pageUrl(ConfigSettings.language)

    fun showInSwing() = server.value.stopShowing()
}

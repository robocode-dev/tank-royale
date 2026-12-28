package dev.robocode.tankroyale.gui.web

import dev.robocode.tankroyale.common.util.Version
import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.player.ReplayBattlePlayer
import dev.robocode.tankroyale.gui.player.ReplayPosition
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import dev.robocode.tankroyale.gui.settings.ServerSettings
import dev.robocode.tankroyale.gui.util.Browser
import java.awt.EventQueue

/**
 * The web client as the Swing client sees it. While a page in the browser shows the battle, the Swing client neither
 * draws it nor plays its sounds. A live battle is still controlled here. A recording is played by the page itself, and the
 * Swing client goes on from the turn the page has reached when it gets the recording back.
 */
object WebClient {

    private const val FEEDBACK_FORM =
        "https://github.com/robocode-dev/tank-royale/issues/new?template=web_client_feedback.yml"

    /** Tells, on any thread, that [isShowingBattle] or [isShowingRecording] may have changed. */
    val onShowingChanged = Event<Unit>()

    /** The recording that is being played, which a page can take over. */
    @Volatile
    private var recording: ReplayBattlePlayer? = null

    /** The battle is shown in the browser and not in the Swing client. */
    val isShowingBattle: Boolean
        get() = server.isInitialized() && server.value.isPageShowing && (recording != null || !Client.isReplaying())

    /** What the browser shows is a recording, so the page controls it. */
    val isShowingRecording: Boolean get() = isShowingBattle && recording != null

    private val server = lazy {
        WebClientServer(serverAddress(), ::handOver) { showingChanged() }.also { it.useRecording(recording?.replayFile) }
    }

    init {
        ClientEvents.apply {
            onGameStarted.on(WebClient) { offer(Client.replayPlayer) }
            onGameEnded.on(WebClient) { offer(null) }
            onGameAborted.on(WebClient) { offer(null) }
            onPlayerChanged.on(WebClient) { player ->
                if (player !is ReplayBattlePlayer) offer(null)
                showingChanged()
            }
        }
        ServerSettings.onSaved.on(this) {
            // Even reading the settings changes the store they are kept in. It therefore waits until the change is complete,
            // and happens on the thread that changes them.
            if (server.isInitialized()) EventQueue.invokeLater { server.value.useServer(serverAddress()) }
        }
    }

    /** Opens a page in the player's browser. */
    internal var browse: (String) -> Unit = Browser::browse

    fun open() = browse(pageUrl())

    /** Opens the form for what players think of the page. The page has a link to the same form, in `feedback.ts`. */
    fun giveFeedback() = browse("$FEEDBACK_FORM&version=${Version.version}")

    fun pageUrl() =
        server.value.pageUrl(ConfigSettings.language, ConfigSettings.enableSounds, ConfigSettings.soundVolume)

    private fun serverAddress() = ServerAddress(ServerSettings.serverUrl(), ServerSettings.controllerSecret())

    fun showInSwing() = server.value.stopShowing()

    private fun offer(player: ReplayBattlePlayer?) {
        if (player == recording) return
        recording = player
        player?.onFinished?.on(WebClient) { if (recording == player) offer(null) }
        if (server.isInitialized()) server.value.useRecording(player?.replayFile)
        showingChanged()
    }

    private fun showingChanged() {
        onShowingChanged(Unit)
        EventQueue.invokeLater {
            val player = recording
            if (player != null && isShowingBattle) player.leave()
            else if (player != null && player.isAway) player.comeBack(server.value.takeReached())
        }
    }

    /** A page has the recording ready and goes on from the turn it is given here. */
    private fun handOver(): ReplayPosition? {
        var position: ReplayPosition? = null
        EventQueue.invokeAndWait {
            recording?.let {
                it.leave()
                position = server.value.reached ?: it.position // another page may have played it until now
            }
        }
        return position
    }
}

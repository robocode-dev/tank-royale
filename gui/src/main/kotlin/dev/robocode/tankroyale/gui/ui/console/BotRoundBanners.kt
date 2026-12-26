package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.client.model.TickEvent
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.ui.Strings

/**
 * The banners that tell which round or turn the lines below them belong to.
 * @param owner owns the subscriptions to the client events.
 * @param show shows a banner.
 */
class BotRoundBanners(private val owner: Any, private val show: (String) -> Unit) {

    private var numberOfRounds: Int = 0

    init {
        updateRoundInfo(1)

        ClientEvents.apply {
            onGameStarted.on(owner) { numberOfRounds = it.gameSetup.numberOfRounds }
            onRoundStarted.on(owner) { updateRoundInfo(it.roundNumber) }
            onSeekToTurn.on(owner) { informAboutSeek(it) }
        }
    }

    fun close() {
        ClientEvents.apply {
            listOf(onGameStarted, onRoundStarted, onSeekToTurn).forEach { it.off(owner) }
        }
    }

    private fun informAboutSeek(tickEvent: TickEvent) {
        banner(Strings.get("bot_console.seek_to_turn").format(tickEvent.roundNumber, tickEvent.turnNumber))
    }

    private fun updateRoundInfo(roundNumber: Int) {
        var roundInfo = "${Strings.get("round")}: $roundNumber"
        if (numberOfRounds > 0) {
            roundInfo += "/$numberOfRounds"
        }
        banner(roundInfo)
    }

    private fun banner(text: String) {
        show("$LINE\n$text\n$LINE")
    }

    private companion object {
        const val LINE = "--------------------"
    }
}

package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.client.model.Participant
import dev.robocode.tankroyale.gui.ansi.AnsiTextBuilder
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.console.BotConsoleEvent
import dev.robocode.tankroyale.gui.console.BotConsoleField
import dev.robocode.tankroyale.gui.console.BotConsoleRules

/** Shows the events of a bot. [BotConsoleRules] decides which events and fields; this panel only writes them as text. */
class BotEventsPanel(bot: Participant) : BaseBotConsolePanel(bot) {

    private val numberOfIndentionSpaces = 2

    init {
        ClientEvents.onTickEvent.on(this) { tickEvent ->
            BotConsoleRules.eventsFor(bot.id, tickEvent, ::botName).forEach { append(format(it), it.turnNumber) }
        }
    }

    private fun format(event: BotConsoleEvent): String =
        AnsiTextBuilder().newline().space(numberOfIndentionSpaces).cyan().text(event.name).text(':')
            .field(BotConsoleField("turnNumber", event.turnNumber.toString()), indention = 1)
            .fields(event.fields, indention = 1)
            .newline().build()

    private fun AnsiTextBuilder.fields(fields: List<BotConsoleField>, indention: Int): AnsiTextBuilder {
        fields.forEach { field(it, indention) }
        return this
    }

    private fun AnsiTextBuilder.field(field: BotConsoleField, indention: Int): AnsiTextBuilder {
        newline().space((indention + 1) * numberOfIndentionSpaces).green().text(field.name).text(": ").defaultColor()
        return field.fields?.let { fields(it, indention + 1) } ?: bold().text(field.text).reset()
    }

    private fun botName(botId: Int): String =
        try {
            Client.getParticipant(botId).run { "$name $version" }
        } catch (_: IllegalStateException) {
            // Participant not found (might be during replay initialization or eliminated bot)
            "unknown"
        }
}

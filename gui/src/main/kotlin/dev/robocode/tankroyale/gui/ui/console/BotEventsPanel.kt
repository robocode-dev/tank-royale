package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.client.model.Participant
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.console.BotConsoleField
import dev.robocode.tankroyale.gui.console.BotConsoleRules

/** Shows the events of a bot. [BotConsoleRules] decides which events, fields and values; [BotEventList] shows them. */
class BotEventsPanel private constructor(bot: Participant, internal val list: BotEventList) :
    BaseConsolePanel<BotEventEntry>(list) {

    constructor(bot: Participant) : this(bot, BotEventList())

    private val banners = BotRoundBanners(this) { enqueue(BotEventEntry.Banner(it)) }

    init {
        ClientEvents.onTickEvent.on(this) { tickEvent ->
            BotConsoleRules.eventsFor(bot.id, tickEvent, ::botName).forEach { enqueue(BotEventEntry.Event(it)) }
        }
    }

    override fun show(items: List<BotEventEntry>) = list.add(items)

    override fun close() {
        banners.close()
        ClientEvents.onTickEvent.off(this)
        super.close()
    }

    /** Every event with all its fields, whether it is opened or not. */
    override fun textToCopy(): String = buildString {
        list.entries().forEach { entry ->
            when (entry) {
                is BotEventEntry.Banner -> appendLine(entry.text)
                is BotEventEntry.Event -> {
                    appendLine("${entry.event.turnNumber} ").appendLine("  ${entry.event.name}:")
                    appendFields(entry.event.allFields, indention = 4)
                }
            }
        }
    }

    private fun StringBuilder.appendFields(fields: List<BotConsoleField>, indention: Int) {
        fields.forEach { field ->
            append(" ".repeat(indention)).append(field.name).append(": ")
            if (field.fields == null) append(field.text)
            appendLine()
            appendFields(field.fields.orEmpty(), indention + 2)
        }
    }

    private fun botName(botId: Int): String =
        try {
            Client.getParticipant(botId).run { "$name $version" }
        } catch (_: IllegalStateException) {
            // Participant not found (might be during replay initialization or eliminated bot)
            "unknown"
        }
}

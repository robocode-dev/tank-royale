package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.client.model.Participant
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.console.BotConsoleField
import dev.robocode.tankroyale.gui.console.BotConsoleRules
import java.util.concurrent.ConcurrentLinkedQueue
import javax.swing.SwingUtilities
import javax.swing.Timer

/** Shows the events of a bot. [BotConsoleRules] decides which events, fields and values; [BotEventList] shows them. */
class BotEventsPanel private constructor(bot: Participant, internal val list: BotEventList) : BaseConsolePanel(list) {

    constructor(bot: Participant) : this(bot, BotEventList())

    // The events come from another thread, and many at a time in a fast battle.
    private val queue = ConcurrentLinkedQueue<BotEventEntry>()
    private val flushTimer = Timer(100) { flush() }.apply { start() }

    init {
        scrollPane.viewport.addChangeListener { list.onScrolled() }

        BotRoundBanners(this) { queue += BotEventEntry.Banner(it) }

        ClientEvents.onTickEvent.on(this) { tickEvent ->
            queue += BotConsoleRules.eventsFor(bot.id, tickEvent, ::botName).map { BotEventEntry.Event(it) }
        }
    }

    /** Shows the events that have arrived. Must be called on the EDT. */
    internal fun flush() {
        require(SwingUtilities.isEventDispatchThread()) { "flush() must be called on the EDT" }
        val entries = generateSequence { queue.poll() }.toList()
        if (entries.isNotEmpty()) list.add(entries)
    }

    override fun clear() {
        queue.clear()
        list.clear()
    }

    /** Stops listening to the battle. The panel is not used afterwards. */
    fun close() {
        ClientEvents.apply {
            listOf(onTickEvent, onGameStarted, onRoundStarted, onSeekToTurn).forEach { it.off(this@BotEventsPanel) }
        }
        flushTimer.stop()
        clear()
    }

    /** Every event with all its fields, whether it is opened or not. */
    public override fun textToCopy(): String = buildString {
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

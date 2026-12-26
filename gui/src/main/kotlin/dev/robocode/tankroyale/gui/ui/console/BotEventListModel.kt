package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.ansi.AnsiColor
import dev.robocode.tankroyale.gui.ansi.StyledText
import dev.robocode.tankroyale.gui.ansi.TextStyle
import dev.robocode.tankroyale.gui.console.BotConsoleEvent
import dev.robocode.tankroyale.gui.console.BotConsoleField

/** What the list of events holds: a banner, or an event that is one line until it is opened. */
sealed interface BotEventEntry {

    data class Banner(val text: String) : BotEventEntry

    class Event(val event: BotConsoleEvent) : BotEventEntry {
        var isOpen = false
            internal set
    }
}

/** One line on screen. */
sealed class BotEventRow : ConsoleRow {
    abstract override val entry: BotEventEntry

    override fun toString() = parts.joinToString("") { it.text }

    class BannerLine(override val entry: BotEventEntry.Banner, text: String) : BotEventRow() {
        override val parts = listOf(StyledText(text, BANNER))
    }

    /** The line that is always shown for an event. */
    class Headline(override val entry: BotEventEntry.Event) : BotEventRow() {
        override val parts
            get() = entry.event.run {
                listOf(
                    StyledText("${if (entry.isOpen) '▾' else '▸'} ${turnNumber.toString().padEnd(TURN_WIDTH)} ", LEAD),
                    StyledText("${name.padEnd(NAME_WIDTH)} ", EVENT_NAME),
                    StyledText(summary),
                )
            }

        private companion object {
            const val TURN_WIDTH = 4
            const val NAME_WIDTH = 20
        }
    }

    /** A field of an opened event. */
    class FieldLine(override val entry: BotEventEntry.Event, field: BotConsoleField, depth: Int) : BotEventRow() {
        override val parts = listOf(
            StyledText("${" ".repeat(INDENTION + depth * INDENTION_PER_LEVEL)}${field.name}: ", FIELD_NAME),
            StyledText(if (field.fields == null) field.text.toString() else "", FIELD_VALUE),
        )

        private companion object {
            const val INDENTION = 7 // below the name of the event
            const val INDENTION_PER_LEVEL = 2
        }
    }

    private companion object {
        val FIELD_NAME = TextStyle(AnsiColor.Indexed(2)) // green
        val FIELD_VALUE = TextStyle(isBold = true)
        val LEAD = TextStyle(AnsiColor.Indexed(6)) // cyan
        val EVENT_NAME = TextStyle(AnsiColor.Indexed(6), isBold = true)
        val BANNER = TextStyle(AnsiColor.Indexed(10)) // bright green
    }
}

/** The lines of the events and banners. */
class BotEventListModel(override val maxSize: Int = 10_000) : LineListModel<BotEventEntry, BotEventRow>() {

    override fun sizeOf(entry: BotEventEntry) = 1

    override fun rowsOf(entry: BotEventEntry): List<BotEventRow> = when (entry) {
        is BotEventEntry.Banner -> entry.text.lines().map { BotEventRow.BannerLine(entry, it) }
        is BotEventEntry.Event ->
            listOf(BotEventRow.Headline(entry)) + if (entry.isOpen) fieldRowsOf(entry) else emptyList()
    }

    fun setOpen(entry: BotEventEntry.Event, open: Boolean) {
        val headline = (0 until size).firstOrNull { getElementAt(it).entry === entry } ?: return
        if (entry.isOpen == open) return

        val fieldRows = fieldRowsOf(entry)
        entry.isOpen = open
        if (open) insertRows(headline + 1, fieldRows) else removeRows(headline + 1, fieldRows.size)
        fireContentsChanged(this, headline, headline)
    }

    private fun fieldRowsOf(entry: BotEventEntry.Event): List<BotEventRow> {
        fun rows(fields: List<BotConsoleField>, depth: Int): List<BotEventRow> = fields.flatMap {
            listOf(BotEventRow.FieldLine(entry, it, depth)) + rows(it.fields.orEmpty(), depth + 1)
        }
        return rows(entry.event.allFields, depth = 0)
    }
}

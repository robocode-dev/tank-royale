package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.console.BotConsoleEvent
import dev.robocode.tankroyale.gui.console.BotConsoleField
import javax.swing.AbstractListModel

/** What the list of events holds: a banner, or an event that is one line until it is opened. */
sealed interface BotEventEntry {

    data class Banner(val text: String) : BotEventEntry

    class Event(val event: BotConsoleEvent) : BotEventEntry {
        var isOpen = false
            internal set
    }
}

/** One line on screen. */
sealed interface BotEventRow {
    val entry: BotEventEntry

    class BannerLine(override val entry: BotEventEntry.Banner, val text: String) : BotEventRow {
        override fun toString() = text
    }

    /** The line that is always shown for an event. */
    class Headline(override val entry: BotEventEntry.Event) : BotEventRow {
        val lead: String
            get() = "${if (entry.isOpen) '▾' else '▸'} ${entry.event.turnNumber.toString().padEnd(TURN_WIDTH)} "
        val name = entry.event.name.padEnd(NAME_WIDTH)
        val summary get() = entry.event.summary

        override fun toString() = "$lead$name $summary".trimEnd()

        private companion object {
            const val TURN_WIDTH = 4
            const val NAME_WIDTH = 20
        }
    }

    /** A field of an opened event. */
    class FieldLine(override val entry: BotEventEntry.Event, field: BotConsoleField, depth: Int) : BotEventRow {
        val name = "${" ".repeat(INDENTION + depth * INDENTION_PER_LEVEL)}${field.name}: "
        val value = if (field.fields == null) field.text.toString() else ""

        override fun toString() = "$name$value"

        private companion object {
            const val INDENTION = 7 // below the name of the event
            const val INDENTION_PER_LEVEL = 2
        }
    }
}

/**
 * The lines of the events and banners, oldest first. Only the newest [maxEntries] entries are kept, so that a long
 * battle does not use more and more memory.
 */
class BotEventListModel(private val maxEntries: Int = 10_000) : AbstractListModel<BotEventRow>() {

    private val entries = ArrayDeque<BotEventEntry>()
    private val rows = ArrayList<BotEventRow>()

    override fun getSize() = rows.size
    override fun getElementAt(index: Int) = rows[index]

    fun entries(): List<BotEventEntry> = entries.toList()

    /** Adds the entries and returns the number of lines that were removed from the top to make room. */
    fun add(newEntries: List<BotEventEntry>): Int {
        val kept = newEntries.takeLast(maxEntries)
        if (kept.isEmpty()) return 0

        val first = rows.size
        entries += kept
        kept.forEach { rows += rowsOf(it) }
        fireIntervalAdded(this, first, rows.lastIndex)

        return removeOldest()
    }

    private fun removeOldest(): Int {
        var rowCount = 0
        while (entries.size > maxEntries) {
            rowCount += rowsOf(entries.removeFirst()).size
        }
        if (rowCount > 0) removeRows(0, rowCount)
        return rowCount
    }

    fun clear() {
        entries.clear()
        if (rows.isNotEmpty()) removeRows(0, rows.size)
    }

    fun setOpen(entry: BotEventEntry.Event, open: Boolean) {
        val headline = rows.indexOfFirst { it.entry === entry }
        if (headline < 0 || entry.isOpen == open) return

        val first = headline + 1
        if (open) {
            entry.isOpen = true
            val fieldRows = fieldRowsOf(entry)
            rows.addAll(first, fieldRows)
            fireIntervalAdded(this, first, first + fieldRows.lastIndex)
        } else {
            val count = fieldRowsOf(entry).size
            entry.isOpen = false
            removeRows(first, count)
        }
        fireContentsChanged(this, headline, headline)
    }

    private fun removeRows(first: Int, count: Int) {
        rows.subList(first, first + count).clear()
        fireIntervalRemoved(this, first, first + count - 1)
    }

    private fun rowsOf(entry: BotEventEntry): List<BotEventRow> = when (entry) {
        is BotEventEntry.Banner -> entry.text.lines().map { BotEventRow.BannerLine(entry, it) }
        is BotEventEntry.Event ->
            listOf(BotEventRow.Headline(entry)) + if (entry.isOpen) fieldRowsOf(entry) else emptyList()
    }

    private fun fieldRowsOf(entry: BotEventEntry.Event): List<BotEventRow> {
        fun rows(fields: List<BotConsoleField>, depth: Int): List<BotEventRow> = fields.flatMap {
            listOf(BotEventRow.FieldLine(entry, it, depth)) + rows(it.fields.orEmpty(), depth + 1)
        }
        return rows(entry.event.allFields, depth = 0)
    }
}

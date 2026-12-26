package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.ansi.StyledText
import javax.swing.AbstractListModel

/** One line on screen. */
interface ConsoleRow {
    /** What the line belongs to. An entry can take several lines. */
    val entry: Any

    val parts: List<StyledText>
}

/**
 * The lines of a console, oldest first. The oldest entries are removed when the entries together are larger than
 * [maxSize], so that a long battle does not use more and more memory.
 */
abstract class LineListModel<E : Any, R : ConsoleRow> : AbstractListModel<R>() {

    protected abstract val maxSize: Int

    private val entries = ArrayDeque<E>()
    private val rows = ArrayList<R>()
    private var totalSize = 0

    override fun getSize() = rows.size
    override fun getElementAt(index: Int) = rows[index]

    fun entries(): List<E> = entries.toList()

    protected val lastEntry get() = entries.lastOrNull()

    protected abstract fun rowsOf(entry: E): List<R>
    protected abstract fun sizeOf(entry: E): Int

    /** Adds the entries and returns the number of lines that were removed from the top to make room. */
    open fun add(newEntries: List<E>): Int {
        var newSize = 0
        val kept = newEntries.takeLastWhile { newSize += sizeOf(it); newSize <= maxSize }
        if (kept.isEmpty()) return 0

        val first = rows.size
        kept.forEach {
            entries += it
            totalSize += sizeOf(it)
            rows += rowsOf(it)
        }
        fireIntervalAdded(this, first, rows.lastIndex)

        var removed = 0
        while (totalSize > maxSize) {
            val oldest = entries.removeFirst()
            totalSize -= sizeOf(oldest)
            while (removed < rows.size && rows[removed].entry === oldest) removed++
        }
        removeRows(0, removed)
        return removed
    }

    fun clear() {
        entries.clear()
        totalSize = 0
        removeRows(0, rows.size)
    }

    protected fun removeLast() {
        val last = entries.removeLast()
        totalSize -= sizeOf(last)
        val first = rows.indexOfLast { it.entry !== last } + 1
        removeRows(first, rows.size - first)
    }

    /** Makes the lines of every entry again. */
    protected fun rebuildRows() {
        removeRows(0, rows.size)
        entries.forEach { rows += rowsOf(it) }
        if (rows.isNotEmpty()) fireIntervalAdded(this, 0, rows.lastIndex)
    }

    protected fun insertRows(first: Int, newRows: List<R>) {
        if (newRows.isEmpty()) return
        rows.addAll(first, newRows)
        fireIntervalAdded(this, first, first + newRows.lastIndex)
    }

    protected fun removeRows(first: Int, count: Int) {
        if (count == 0) return
        rows.subList(first, first + count).clear()
        fireIntervalRemoved(this, first, first + count - 1)
    }
}

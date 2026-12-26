package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.ansi.AnsiLine
import dev.robocode.tankroyale.gui.util.Clipboard
import java.awt.Cursor
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.DefaultListSelectionModel
import javax.swing.KeyStroke
import javax.swing.SwingUtilities

/** The part of a line of text that fits in the width of the console. */
class LogRow(override val entry: AnsiLine, val start: Int, val end: Int) : ConsoleRow {
    override val parts get() = entry.partsBetween(start, end)
    override fun toString() = entry.text.substring(start, end)
}

/** The lines of a log, of which the newest [maxCharacters] characters are kept. */
class LogListModel(var maxCharacters: Int) : LineListModel<AnsiLine, LogRow>() {

    override val maxSize get() = maxCharacters

    /** Gives the positions where a line continues on the next row. */
    var wrap: (AnsiLine) -> List<Int> = { emptyList() }

    override fun sizeOf(entry: AnsiLine) = entry.size

    override fun rowsOf(entry: AnsiLine): List<LogRow> =
        (listOf(0) + wrap(entry) + entry.text.length).zipWithNext { start, end -> LogRow(entry, start, end) }

    override fun add(newEntries: List<AnsiLine>): Int {
        val first = newEntries.firstOrNull() ?: return 0
        if (lastEntry?.number == first.number) removeLast() // it has got more text

        return super.add(newEntries)
    }

    fun rewrap() = rebuildRows()

    /** The text of the log between two positions, or all of it. */
    fun text(from: LogPosition? = null, to: LogPosition? = null): String = buildString {
        entries().forEach { line ->
            if (from != null && line.number < from.line || to != null && line.number > to.line) return@forEach
            val start = if (line.number == from?.line) from.offset.coerceAtMost(line.text.length) else 0
            val end = if (line.number == to?.line) to.offset.coerceIn(start, line.text.length) else line.text.length
            append(line.text, start, end)
            if (line.isComplete && line.number != to?.line) append('\n')
        }
    }
}

/** A position in a log, which stays right when lines are added, removed or wrapped again. */
data class LogPosition(val line: Long, val offset: Int) : Comparable<LogPosition> {
    override fun compareTo(other: LogPosition) = compareValuesBy(this, other, { it.line }, { it.offset })
}

/**
 * Shows a log. Lines that are too long continue on the next row, and text can be marked with the mouse and copied. The
 * newest line is no longer followed when the player marks text.
 */
class LogList(private val log: LogListModel) : LineList<AnsiLine, LogRow>(log) {

    private var anchor: LogPosition? = null
    private var caret: LogPosition? = null

    init {
        cursor = Cursor.getPredefinedCursor(Cursor.TEXT_CURSOR)
        log.wrap = ::wrap
        // Text is marked here, not whole lines.
        selectionModel = object : DefaultListSelectionModel() {
            override fun setSelectionInterval(index0: Int, index1: Int) {}
            override fun addSelectionInterval(index0: Int, index1: Int) {}
        }
        val mouse = Mouse()
        addMouseListener(mouse)
        addMouseMotionListener(mouse)

        val menuKey = if (System.getProperty("os.name").startsWith("Mac")) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_C, menuKey)) { copyMarked() }
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_INSERT, InputEvent.CTRL_DOWN_MASK)) { copyMarked() }
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_COPY, 0)) { copyMarked() }
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_A, menuKey)) { markAll() }
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0)) { scrollBy(-fixedCellHeight) }
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0)) { scrollBy(fixedCellHeight) }
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP, 0)) { scrollBy(-pageHeight) }
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_DOWN, 0)) { scrollBy(pageHeight) }
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_HOME, 0)) { scrollBy(-height) }
    }

    fun text(): String = log.text()

    /** The text the player has marked, or `null`. */
    fun markedText(): String? = marked()?.let { (from, to) -> log.text(from, to) }

    override fun clear() {
        mark(null, null)
        super.clear()
    }

    override fun followNewest() {
        mark(null, null)
        super.followNewest()
    }

    // Lines are wrapped to the width, so the list is never wider than the view.
    override fun getScrollableTracksViewportWidth() = true

    override fun onViewResized(oldWidth: Int) {
        val view = viewport?.viewRect ?: return
        if (view.width != oldWidth) {
            val top = rowAt(view.y)?.let { LogPosition(it.entry.number, it.start) }
            log.rewrap()
            resizeToContents()
            if (!isFollowing && top != null) {
                val row = (0 until log.size).lastOrNull { log.getElementAt(it).run { entry.number == top.line && start <= top.offset } }
                scrollTo((row ?: 0) * fixedCellHeight)
            }
        }
        super.onViewResized(oldWidth)
    }

    private val pageHeight get() = ((viewport?.height ?: 0) - fixedCellHeight).coerceAtLeast(fixedCellHeight)

    // Not an update of the list itself: it is the player who scrolls.
    private fun scrollBy(distance: Int) = scrollTo((viewport?.viewPosition?.y ?: 0) + distance)

    private fun wrap(line: AnsiLine): List<Int> {
        val width = (viewport?.extentSize?.width ?: 0) - MARGIN
        if (width < MIN_WRAP_WIDTH || line.text.length < 2) return emptyList()
        if (line.parts.fold(MARGIN) { x, part -> endOf(part.text, part.style, x) } <= width) return emptyList()

        val breaks = ArrayList<Int>()
        var x = MARGIN
        var rowStart = 0
        var offset = 0
        var afterSpace = -1 // where the row can be broken between two words
        line.parts.forEach { part ->
            var index = 0
            while (index < part.text.length) {
                val character = part.text.substring(index, part.text.offsetByCodePoints(index, 1))
                var end = endOf(character, part.style, x)
                if (end > width && offset > rowStart && character != " ") {
                    rowStart = if (afterSpace > rowStart) afterSpace else offset
                    breaks += rowStart
                    // The text moved down with the word starts the new row
                    x = line.partsBetween(rowStart, offset).fold(MARGIN) { start, moved -> endOf(moved.text, moved.style, start) }
                    end = endOf(character, part.style, x)
                }
                x = end
                index += character.length
                offset += character.length
                if (character == " " || character == "\t") afterSpace = offset
            }
        }
        return breaks
    }

    private fun rowAt(y: Int): LogRow? =
        if (log.size == 0) null else log.getElementAt((y / fixedCellHeight).coerceIn(0, log.size - 1))

    private fun positionAt(point: Point): LogPosition? {
        val row = rowAt(point.y) ?: return null
        if (point.y >= log.size * fixedCellHeight) return LogPosition(row.entry.number, row.entry.text.length)

        var x = MARGIN
        var offset = row.start
        row.parts.forEach { part ->
            var index = 0
            while (index < part.text.length) {
                val character = part.text.substring(index, part.text.offsetByCodePoints(index, 1))
                val end = endOf(character, part.style, x)
                if (point.x < (x + end) / 2) return LogPosition(row.entry.number, offset)
                x = end
                index += character.length
                offset += character.length
            }
        }
        return LogPosition(row.entry.number, row.end)
    }

    private fun marked(): Pair<LogPosition, LogPosition>? {
        val from = anchor ?: return null
        val to = caret ?: return null
        return if (from == to) null else minOf(from, to) to maxOf(from, to)
    }

    override fun markedIn(row: LogRow): IntRange {
        val (from, to) = marked() ?: return IntRange.EMPTY
        val number = row.entry.number
        if (number < from.line || number > to.line) return IntRange.EMPTY
        val start = if (number == from.line) from.offset else 0
        val end = if (number == to.line) to.offset else row.entry.text.length
        return (start - row.start).coerceAtLeast(0) until (end - row.start)
    }

    private fun mark(from: LogPosition?, to: LogPosition?) {
        anchor = from
        caret = to
        if (marked() != null) isFollowing = false
        repaint()
    }

    private fun markAll() {
        val last = entries().lastOrNull() ?: return
        mark(LogPosition(entries().first().number, 0), LogPosition(last.number, last.text.length))
    }

    private fun markWord(position: LogPosition) {
        val text = entries().firstOrNull { it.number == position.line }?.text ?: return
        val start = text.lastIndexOfAny(charArrayOf(' ', '\t'), position.offset - 1) + 1
        val end = text.indexOfAny(charArrayOf(' ', '\t'), position.offset).let { if (it < 0) text.length else it }
        mark(LogPosition(position.line, start), LogPosition(position.line, end))
    }

    private fun markLine(position: LogPosition) {
        val text = entries().firstOrNull { it.number == position.line }?.text ?: return
        mark(LogPosition(position.line, 0), LogPosition(position.line, text.length))
    }

    private fun copyMarked() {
        markedText()?.let { Clipboard.set(it) } ?: Toolkit.getDefaultToolkit().beep()
    }

    private inner class Mouse : MouseAdapter() {
        override fun mousePressed(e: MouseEvent) {
            if (!SwingUtilities.isLeftMouseButton(e)) return
            val position = positionAt(e.point) ?: return
            when {
                e.clickCount == 2 -> markWord(position)
                e.clickCount >= 3 -> markLine(position)
                e.isShiftDown && anchor != null -> mark(anchor, position)
                else -> mark(position, position)
            }
        }

        override fun mouseDragged(e: MouseEvent) {
            if (!SwingUtilities.isLeftMouseButton(e) || anchor == null) return
            mark(anchor, positionAt(e.point))
            scrollRectToVisible(Rectangle(0, e.y, 1, 1))
        }
    }

    private companion object {
        const val MIN_WRAP_WIDTH = 50
    }
}

package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.ansi.ConsoleTheme
import dev.robocode.tankroyale.gui.ansi.TextStyle
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.Font
import java.awt.FontMetrics
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import javax.swing.AbstractAction
import javax.swing.JComponent
import javax.swing.JList
import javax.swing.JViewport
import javax.swing.KeyStroke
import javax.swing.ListCellRenderer
import javax.swing.text.Position

/**
 * The lines of a console. Only the lines in view are drawn, so the time it takes does not depend on how many there are.
 *
 * The newest line is kept in view until the player starts reading, by scrolling up or as a subclass decides, and again
 * when the player scrolls back to the bottom or presses End. All methods must be called on the EDT.
 */
abstract class LineList<E : Any, R : ConsoleRow>(protected val lines: LineListModel<E, R>) : JList<R>(lines) {

    /** `true` while the newest line is kept in view. */
    var isFollowing = true
        protected set

    // Set while this class changes the list itself, so that it is not mistaken for something the player did.
    protected var isUpdating = false
        private set

    private var lastView = Rectangle()

    protected val viewport get() = parent as? JViewport

    private val fonts = Array(4) { style -> Font(Font.MONOSPACED, style, FONT_SIZE) } // plain, bold, italic, both
    private val metrics: List<FontMetrics> = fonts.map { getFontMetrics(it) }

    init {
        font = fonts[Font.PLAIN]
        cellRenderer = RowRenderer()
        // Fixed sizes let the list find its lines without measuring all of them.
        fixedCellHeight = metrics[Font.PLAIN].height
        fixedCellWidth = 1
        background = ConsoleTheme.background

        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_END, 0)) { followNewest() }
    }

    override fun updateUI() {
        super.updateUI()
        background = ConsoleTheme.background
    }

    fun entries(): List<E> = lines.entries()

    fun add(entries: List<E>) = update {
        val oldY = viewport?.viewPosition?.y ?: 0
        // The oldest lines disappear above what the player reads, which then has to move with them.
        val removed = lines.add(entries)
        onAdded(entries)
        resizeToContents()
        if (isFollowing) scrollTo(height) else scrollTo(oldY - removed * fixedCellHeight)
    }

    protected open fun onAdded(entries: List<E>) {}

    open fun clear() = update {
        lines.clear()
        clearSelection()
        resizeToContents()
        isFollowing = true
    }

    /** Typing letters does not jump to a line that starts with them. */
    override fun getNextMatch(prefix: String?, startIndex: Int, bias: Position.Bias?) = -1

    /** Tells that the view has been scrolled or has got another size. */
    fun onViewChanged() {
        val view = viewport?.viewRect ?: return
        val oldView = lastView
        lastView = view
        if (isUpdating || view == oldView) return

        if (view.size != oldView.size) {
            update { onViewResized(oldView.width) }
        } else if (view.y != oldView.y) {
            // Swing moves the view up when the window grows or the list gets shorter. Only the player moves it down.
            isFollowing = isAtBottom() && (isFollowing || view.y > oldView.y)
        }
    }

    protected open fun onViewResized(oldWidth: Int) {
        if (isFollowing) {
            resizeToContents()
            scrollTo(height)
        }
    }

    /** The list scrolls itself to show the line the player has chosen. That is not going back to the bottom. */
    override fun scrollRectToVisible(rect: Rectangle) = update { super.scrollRectToVisible(rect) }

    protected open fun followNewest() = update {
        clearSelection()
        // Forget the last choice, so that the arrow keys start from the newest line again.
        selectionModel.anchorSelectionIndex = -1
        selectionModel.leadSelectionIndex = -1
        isFollowing = true
        scrollTo(height)
    }

    protected inline fun update(block: () -> Unit) {
        val wasUpdating = startUpdate()
        try {
            block()
        } finally {
            endUpdate(wasUpdating)
        }
    }

    @PublishedApi
    internal fun startUpdate(): Boolean = isUpdating.also { isUpdating = true }

    @PublishedApi
    internal fun endUpdate(wasUpdating: Boolean) {
        isUpdating = wasUpdating
    }

    protected fun bindKey(key: KeyStroke, action: () -> Unit) {
        getInputMap(WHEN_FOCUSED).put(key, "console.$key")
        actionMap.put("console.$key", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = action()
        })
    }

    private fun isAtBottom(): Boolean {
        val view = viewport?.viewRect ?: return true
        return view.y + view.height >= preferredSize.height - fixedCellHeight / 2
    }

    // The scroll position is set right after a change, so the size cannot wait for the next layout.
    protected fun resizeToContents() {
        val extent = viewport?.extentSize ?: Dimension()
        val preferred = preferredSize
        setSize(maxOf(preferred.width, extent.width), maxOf(preferred.height, extent.height))
    }

    protected fun scrollTo(y: Int) {
        val viewport = viewport ?: return
        val bottom = (height - viewport.extentSize.height).coerceAtLeast(0)
        viewport.viewPosition = Point(viewport.viewPosition.x, y.coerceIn(0, bottom))
    }

    /** Makes the list as wide as the line needs, for a list that is scrolled sideways. */
    protected fun widenFor(row: R) {
        val width = row.parts.fold(MARGIN) { x, part -> endOf(part.text, part.style, x) } + MARGIN
        if (width > fixedCellWidth) fixedCellWidth = width
    }

    private fun fontIndex(style: TextStyle) =
        (if (style.isBold) Font.BOLD else 0) or (if (style.isItalic) Font.ITALIC else 0)

    /** The position where a text ends that starts at [x]. A tab goes to the next multiple of 8 columns. */
    protected fun endOf(text: String, style: TextStyle, x: Int): Int {
        val metrics = metrics[fontIndex(style)]
        if ('\t' !in text) return x + metrics.stringWidth(text)

        val tabWidth = 8 * this.metrics[Font.PLAIN].charWidth(' ')
        return text.split('\t').foldIndexed(x) { index, position, piece ->
            val start = if (index == 0) position else MARGIN + ((position - MARGIN) / tabWidth + 1) * tabWidth
            start + metrics.stringWidth(piece)
        }
    }

    /** The part of a line that is marked, as positions in its text; empty when nothing is. */
    protected open fun markedIn(row: R): IntRange = IntRange.EMPTY

    private inner class RowRenderer : JComponent(), ListCellRenderer<R> {
        private var row: R? = null
        private var selected = false

        override fun getListCellRendererComponent(
            list: JList<out R>, value: R, index: Int, isSelected: Boolean, cellHasFocus: Boolean
        ): Component {
            row = value
            selected = isSelected
            return this
        }

        override fun paintComponent(g: Graphics) {
            val row = row ?: return
            val graphics = g as Graphics2D
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            val palette = ConsoleTheme.ansiColors
            val highlight = blend(this@LineList.background, palette.default)
            if (selected) {
                graphics.color = highlight
                graphics.fillRect(0, 0, width, height)
            }
            val marked = markedIn(row)
            var offset = 0
            var x = MARGIN
            row.parts.forEach { (text, style) ->
                val end = endOf(text, style, x)
                style.background?.let {
                    graphics.color = it.resolve(palette)
                    graphics.fillRect(x, 0, end - x, height)
                }
                val from = (marked.first - offset).coerceIn(0, text.length)
                val to = (marked.last + 1 - offset).coerceIn(0, text.length)
                if (from < to) {
                    graphics.color = highlight
                    val start = endOf(text.substring(0, from), style, x)
                    graphics.fillRect(start, 0, endOf(text.substring(0, to), style, x) - start, height)
                }
                graphics.color = style.foreground.resolve(palette)
                graphics.font = fonts[fontIndex(style)]
                drawText(graphics, text, style, x)
                if (style.isUnderlined) graphics.fillRect(x, baseline + 1, end - x, 1)
                offset += text.length
                x = end
            }
        }

        private val baseline get() = metrics[Font.PLAIN].ascent

        private fun drawText(graphics: Graphics2D, text: String, style: TextStyle, x: Int) {
            var start = 0
            while (start <= text.length) {
                val end = text.indexOf('\t', start).let { if (it < 0) text.length else it }
                if (start < end) {
                    graphics.drawString(text.substring(start, end), endOf(text.substring(0, start), style, x), baseline)
                }
                start = end + 1
            }
        }

        private fun blend(background: Color, foreground: Color): Color {
            fun mix(a: Int, b: Int) = a + (b - a) / 5
            return Color(
                mix(background.red, foreground.red),
                mix(background.green, foreground.green),
                mix(background.blue, foreground.blue)
            )
        }
    }

    protected companion object {
        const val FONT_SIZE = 12
        const val MARGIN = 3
    }
}

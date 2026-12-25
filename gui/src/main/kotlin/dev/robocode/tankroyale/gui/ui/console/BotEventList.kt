package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.ansi.ConsoleTheme
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.AbstractAction
import javax.swing.JComponent
import javax.swing.JList
import javax.swing.JViewport
import javax.swing.KeyStroke
import javax.swing.ListCellRenderer
import javax.swing.SwingUtilities

/**
 * The list of a bot's events, one line for each until it is opened with the mouse or the arrow keys.
 *
 * It follows the newest event until the player chooses or opens an event or scrolls up, and again when the player
 * scrolls back to the bottom or presses End. All methods must be called on the EDT.
 */
class BotEventList(private val events: BotEventListModel = BotEventListModel()) : JList<BotEventRow>(events) {

    /** `true` while the newest event is kept in view. */
    var isFollowing = true
        private set

    // Set while this class changes the list itself, so that it is not mistaken for something the player did.
    private var isUpdating = false

    private var lastScrollY = 0

    private val viewport get() = parent as? JViewport

    init {
        name = "bot.events"
        font = Font(Font.MONOSPACED, Font.PLAIN, FONT_SIZE)
        cellRenderer = RowRenderer()
        // Fixed sizes let the list find its lines without measuring all of them.
        fixedCellHeight = getFontMetrics(font).height
        fixedCellWidth = 1
        background = ConsoleTheme.background

        addMouseListener(object : MouseAdapter() {
            private var pressed: BotEventEntry.Event? = null

            // The lines can move before the button is released, so it is the pressed line that counts.
            override fun mousePressed(e: MouseEvent) {
                pressed = if (SwingUtilities.isLeftMouseButton(e) && !e.isShiftDown && !e.isControlDown && !e.isMetaDown)
                    headlineAt(e.point) else null
            }

            override fun mouseClicked(e: MouseEvent) {
                pressed?.let { setOpen(it, !it.isOpen) }
            }
        })
        bindKey(KeyEvent.VK_RIGHT) { setChosenOpen(true) }
        bindKey(KeyEvent.VK_LEFT) { setChosenOpen(false) }
        bindKey(KeyEvent.VK_END) { followNewest() }

        addListSelectionListener {
            if (!isUpdating && !isSelectionEmpty) isFollowing = false
        }
    }

    override fun updateUI() {
        super.updateUI()
        background = ConsoleTheme.background
    }

    fun entries(): List<BotEventEntry> = events.entries()

    /** Tells that the view has been scrolled. */
    fun onScrolled() {
        val scrollY = viewport?.viewPosition?.y ?: return
        if (!isUpdating && scrollY != lastScrollY) {
            // Swing moves the view up when the window grows or the list gets shorter. Only the player moves it down.
            isFollowing = isAtBottom() && (isFollowing || scrollY > lastScrollY)
        }
        lastScrollY = scrollY
    }

    /** The list scrolls itself to show the line the player has chosen. That is not going back to the bottom. */
    override fun scrollRectToVisible(rect: Rectangle) = update { super.scrollRectToVisible(rect) }

    private fun followNewest() = update {
        clearSelection()
        // Forget the last choice, so that the arrow keys start from the newest event again.
        selectionModel.anchorSelectionIndex = -1
        selectionModel.leadSelectionIndex = -1
        isFollowing = true
        scrollTo(height)
    }

    fun add(entries: List<BotEventEntry>) = update {
        val oldY = viewport?.viewPosition?.y ?: 0
        // The oldest lines disappear above what the player reads, which then has to move with them.
        val removed = events.add(entries)

        entries.forEach { entry ->
            if (entry is BotEventEntry.Event) widenFor(BotEventRow.Headline(entry))
        }
        resizeToContents()
        if (isFollowing) scrollTo(height) else scrollTo(oldY - removed * fixedCellHeight)
    }

    fun clear() = update {
        events.clear()
        fixedCellWidth = 1
        clearSelection()
        resizeToContents()
        isFollowing = true
    }

    /** Opens or closes an event, and keeps it in view. */
    fun setOpen(entry: BotEventEntry.Event, open: Boolean) = update {
        val wasOpen = entry.isOpen
        events.setOpen(entry, open)
        val rows = (0 until events.size).filter { events.getElementAt(it).entry === entry }
        if (rows.isEmpty()) return@update

        rows.forEach { widenFor(events.getElementAt(it)) }
        selectedIndex = rows.first()
        resizeToContents()
        // Closing can leave the view below the last line. It must be inside the list before Swing works out how far to
        // scroll to show the event, or it scrolls too far.
        viewport?.let { scrollTo(it.viewPosition.y) }
        if (open && !wasOpen) scrollRectToVisible(getCellBounds(rows.first(), rows.last()).apply { width = 1 })
        scrollRectToVisible(getCellBounds(rows.first(), rows.first()).apply { width = 1 })
        isFollowing = false
    }

    private inline fun update(block: () -> Unit) {
        val wasUpdating = isUpdating
        isUpdating = true
        try {
            block()
        } finally {
            isUpdating = wasUpdating
        }
    }

    private fun headlineAt(point: Point): BotEventEntry.Event? {
        val index = locationToIndex(point)
        if (index < 0 || !getCellBounds(index, index).contains(point)) return null
        return (events.getElementAt(index) as? BotEventRow.Headline)?.entry
    }

    private fun setChosenOpen(open: Boolean) {
        val index = leadSelectionIndex.takeIf { it in 0 until events.size && isSelectedIndex(it) } ?: return
        (events.getElementAt(index).entry as? BotEventEntry.Event)?.let { setOpen(it, open) }
    }

    private fun bindKey(keyCode: Int, action: () -> Unit) {
        getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(keyCode, 0), "events.$keyCode")
        actionMap.put("events.$keyCode", object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = action()
        })
    }

    private fun isAtBottom(): Boolean {
        val view = viewport?.viewRect ?: return true
        return view.y + view.height >= preferredSize.height - fixedCellHeight / 2
    }

    private fun widenFor(row: BotEventRow) {
        val width = getFontMetrics(font.deriveFont(Font.BOLD)).stringWidth(row.toString()) + 2 * MARGIN
        if (width > fixedCellWidth) fixedCellWidth = width
    }

    // The scroll position is set right after a change, so the size cannot wait for the next layout.
    private fun resizeToContents() {
        val extent = viewport?.extentSize ?: Dimension()
        val preferred = preferredSize
        setSize(maxOf(preferred.width, extent.width), maxOf(preferred.height, extent.height))
    }

    private fun scrollTo(y: Int) {
        val viewport = viewport ?: return
        val bottom = (height - viewport.extentSize.height).coerceAtLeast(0)
        viewport.viewPosition = Point(viewport.viewPosition.x, y.coerceIn(0, bottom))
    }

    private inner class RowRenderer : JComponent(), ListCellRenderer<BotEventRow> {
        private var row: BotEventRow? = null
        private var selected = false

        override fun getListCellRendererComponent(
            list: JList<out BotEventRow>, value: BotEventRow, index: Int, isSelected: Boolean, cellHasFocus: Boolean
        ): Component {
            row = value
            selected = isSelected
            return this
        }

        override fun paintComponent(g: Graphics) {
            val row = row ?: return
            val graphics = g as Graphics2D
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            val colors = ConsoleTheme.ansiColors
            if (selected) {
                graphics.color = blend(this@BotEventList.background, colors.default)
                graphics.fill(Rectangle(0, 0, width, height))
            }
            var x = MARGIN
            fun draw(text: String, color: Color, style: Int = Font.PLAIN) {
                graphics.font = this@BotEventList.font.deriveFont(style)
                graphics.color = color
                graphics.drawString(text, x, graphics.fontMetrics.ascent)
                x += graphics.fontMetrics.stringWidth(text)
            }
            when (row) {
                is BotEventRow.BannerLine -> draw(row.text, colors.brightGreen)
                is BotEventRow.Headline -> {
                    draw(row.lead, colors.cyan)
                    draw("${row.name} ", colors.cyan, Font.BOLD)
                    draw(row.summary, colors.default)
                }

                is BotEventRow.FieldLine -> {
                    draw(row.name, colors.green)
                    draw(row.value, colors.default, Font.BOLD)
                }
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

    private companion object {
        const val FONT_SIZE = 12
        const val MARGIN = 3
    }
}

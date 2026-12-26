package dev.robocode.tankroyale.gui.ui.console

import java.awt.Point
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.KeyStroke
import javax.swing.SwingUtilities

/**
 * The list of a bot's events, one line for each until it is opened with the mouse or the arrow keys. The newest event is
 * no longer followed when the player chooses or opens an event.
 */
class BotEventList(private val events: BotEventListModel = BotEventListModel()) :
    LineList<BotEventEntry, BotEventRow>(events) {

    init {
        name = "bot.events"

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
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0)) { setChosenOpen(true) }
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0)) { setChosenOpen(false) }

        addListSelectionListener {
            if (!isUpdating && !isSelectionEmpty) isFollowing = false
        }
    }

    override fun onAdded(entries: List<BotEventEntry>) {
        entries.forEach { if (it is BotEventEntry.Event) widenFor(BotEventRow.Headline(it)) }
    }

    override fun clear() {
        fixedCellWidth = 1
        super.clear()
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

    private fun headlineAt(point: Point): BotEventEntry.Event? {
        val index = locationToIndex(point)
        if (index < 0 || !getCellBounds(index, index).contains(point)) return null
        return (events.getElementAt(index) as? BotEventRow.Headline)?.entry
    }

    private fun setChosenOpen(open: Boolean) {
        val index = leadSelectionIndex.takeIf { it in 0 until events.size && isSelectedIndex(it) } ?: return
        (events.getElementAt(index).entry as? BotEventEntry.Event)?.let { setOpen(it, open) }
    }
}

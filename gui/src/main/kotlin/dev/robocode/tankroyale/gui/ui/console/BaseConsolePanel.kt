package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addButton
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addOkButton
import dev.robocode.tankroyale.gui.util.Clipboard
import java.awt.BorderLayout
import java.util.concurrent.ConcurrentLinkedQueue
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.SwingUtilities
import javax.swing.Timer

/**
 * A console with its buttons. What is added can come from any thread, and much at a time in a fast battle, so it is
 * collected and shown ten times a second.
 */
abstract class BaseConsolePanel<T : Any>(private val list: LineList<*, *>) : JPanel() {

    private val queue = ConcurrentLinkedQueue<T>()
    private val flushTimer = Timer(100) { flush() }.apply {
        initialDelay = 0
        start()
    }

    init {
        val onOk = Event<JButton>().apply {
            on(this@BaseConsolePanel) { SwingUtilities.getWindowAncestor(this@BaseConsolePanel).dispose() }
        }
        val onClear = Event<JButton>().apply { on(this@BaseConsolePanel) { clear() } }
        val onCopyToClipboard = Event<JButton>().apply { on(this@BaseConsolePanel) { Clipboard.set(textToCopy()) } }

        layout = BorderLayout()
        add(JScrollPane(list).apply {
            border = null
            viewport.addChangeListener { list.onViewChanged() }
        })
        add(JPanel().apply {
            addOkButton(onOk)
            addButton("clear", onClear)
            addButton("copy_to_clipboard", onCopyToClipboard)
        }, BorderLayout.SOUTH)
    }

    protected fun enqueue(item: T) {
        queue += item
    }

    /** Shows what has been added. Must be called on the EDT. */
    internal fun flush() {
        require(SwingUtilities.isEventDispatchThread()) { "flush() must be called on the EDT" }
        val items = generateSequence { queue.poll() }.toList()
        if (items.isNotEmpty()) show(items)
    }

    protected abstract fun show(items: List<T>)

    open fun clear() {
        queue.clear()
        list.clear()
    }

    /** Stops the console and forgets its contents. It is not used afterwards. */
    open fun close() {
        flushTimer.stop()
        clear()
    }

    /** Everything in the console as plain text. */
    internal abstract fun textToCopy(): String
}

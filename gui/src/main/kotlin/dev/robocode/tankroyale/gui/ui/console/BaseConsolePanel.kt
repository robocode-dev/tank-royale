package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addButton
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addOkButton
import dev.robocode.tankroyale.gui.util.Clipboard
import java.awt.BorderLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.SwingUtilities

/** A view that scrolls, with the buttons of a console below it. */
abstract class BaseConsolePanel(view: JComponent) : JPanel() {

    protected val scrollPane = JScrollPane(view).apply {
        border = null
    }

    private val onOk = Event<JButton>().apply {
        this.on(this@BaseConsolePanel) {
            val parentFrame = SwingUtilities.getAncestorOfClass(JFrame::class.java, view) as JFrame
            parentFrame.dispose()
        }
    }
    private val onClear = Event<JButton>().apply {
        this.on(this@BaseConsolePanel) { clear() }
    }
    private val onCopyToClipboard = Event<JButton>().apply {
        this.on(this@BaseConsolePanel) { Clipboard.set(textToCopy()) }
    }

    protected val okButton = JPanel().addOkButton(onOk)
    private val clearButton = JPanel().addButton("clear", onClear)
    private val copyToClipboardButton = JPanel().addButton("copy_to_clipboard", onCopyToClipboard)

    protected open val buttonPanel
        get() = JPanel().apply {
            add(okButton)
            add(clearButton)
            add(copyToClipboardButton)
        }

    init {
        layout = BorderLayout()
        apply {
            add(scrollPane)
            add(buttonPanel, BorderLayout.SOUTH)
        }
    }

    abstract fun clear()

    /** Everything in the console as plain text. */
    protected abstract fun textToCopy(): String

    fun scrollToBottom() {
        scrollPane.verticalScrollBar.apply { value = maximum }
    }
}

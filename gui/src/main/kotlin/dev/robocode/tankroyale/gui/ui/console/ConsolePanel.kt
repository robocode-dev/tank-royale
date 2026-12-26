package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.ansi.AnsiEditorPane
import dev.robocode.tankroyale.gui.ansi.AnsiTextBuilder
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import java.util.concurrent.ConcurrentLinkedQueue
import javax.swing.SwingUtilities
import javax.swing.Timer

/** A console that shows ANSI text. */
open class ConsolePanel private constructor(internal val ansiEditorPane: AnsiEditorPane) :
    BaseConsolePanel(ansiEditorPane) {

    constructor() : this(AnsiEditorPane())

    private val logQueue = ConcurrentLinkedQueue<String>()

    // Flush queue regularly. Set initialDelay to 0 so the first flush can occur immediately
    // (helps tests that rely on a short wait after appending).
    private val flushTimer = Timer(100) { flushLogQueue() }.apply {
        initialDelay = 0
        start()
    }

    override fun clear() {
        logQueue.clear()
        ansiEditorPane.text = ""
    }

    fun append(text: String, turnNumber: Int? = null) {
        val ansi = AnsiTextBuilder()

        turnNumber?.let {
            ansi.cyan().text(turnNumber).defaultColor().text(' ')
        }

        ansi.text(text)

        logQueue.add(ansi.build())
    }

    private fun flushLogQueue() {
        if (logQueue.isEmpty()) return

        val sb = StringBuilder()
        while (!logQueue.isEmpty()) {
            sb.append(logQueue.poll())
        }
        val fullText = sb.toString()

        ansiEditorPane.apply {
            ansiKit.insertAnsi(ansiDocument, fullText)

            val maxChars = ConfigSettings.consoleMaxCharacters
            if (ansiDocument.length > maxChars) {
                val overflow = ansiDocument.length - maxChars
                ansiDocument.remove(0, overflow)
            }

            // Scroll to bottom
            caretPosition = ansiDocument.length
        }
    }

    fun appendBanner(banner: String) {
        append(AnsiTextBuilder().brightGreen().text(banner).defaultColor().newline().build())
    }

    fun appendInfo(info: String, turnNumber: Int? = null) {
        append(AnsiTextBuilder().brightGreen().text(info).defaultColor().newline().build(), turnNumber)
    }

    fun appendError(error: String, turnNumber: Int? = null) {
        append(AnsiTextBuilder().brightRed().text(error).defaultColor().newline().build(), turnNumber)
    }

    /** Forces an immediate flush of the log queue. Must be called on the EDT. */
    internal fun flushNow() {
        require(SwingUtilities.isEventDispatchThread()) { "flushNow() must be called on the EDT" }
        flushLogQueue()
    }

    override fun textToCopy(): String {
        // trick to get the text only without HTML tags
        ansiEditorPane.select(0, ansiEditorPane.text.length)

        // Replace no-break spaces with ordinary spaces
        return ansiEditorPane.selectedText.replace("\u00a0", " ")
    }
}

package dev.robocode.tankroyale.gui.util

import dev.robocode.tankroyale.gui.ui.MainFrame
import dev.robocode.tankroyale.gui.ui.Messages
import dev.robocode.tankroyale.gui.ui.Strings
import dev.robocode.tankroyale.gui.ui.UiTitles
import java.awt.Desktop
import java.awt.EventQueue
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.swing.JOptionPane
import javax.swing.JTextField
import kotlin.concurrent.thread

object Browser {

    /** The command of most Linux desktops. Java cannot open a browser on all of them itself. */
    private const val LINUX_COMMAND = "xdg-open"

    /** A command that still runs after this has not failed. It may be the browser itself. */
    private const val SECONDS_TO_FAIL = 5L

    fun browse(url: String) = browse(url, desktopBrowser(), LINUX_COMMAND) { EventQueue.invokeLater { showAddress(it) } }

    /** Tries Java, then the command, and at last [giveUp], which can be called on another thread. */
    internal fun browse(url: String, desktop: ((URI) -> Unit)?, command: String, giveUp: (String) -> Unit) {
        try {
            if (desktop != null) return desktop(URI.create(url))
        } catch (_: IOException) {
            // There is no browser that Java can find or start.
        }
        thread(name = "open-browser", isDaemon = true) {
            if (!hasOpened(command, url)) giveUp(url)
        }
    }

    private fun desktopBrowser(): ((URI) -> Unit)? =
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) Desktop.getDesktop()::browse
        else null

    private fun hasOpened(command: String, url: String) = try {
        val process = ProcessBuilder(command, url)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        !process.waitFor(SECONDS_TO_FAIL, TimeUnit.SECONDS) || process.exitValue() == 0
    } catch (_: IOException) {
        false // there is no such command
    }

    private fun showAddress(url: String) {
        val address = JTextField(url, 40).apply {
            isEditable = false
            caretPosition = 0
        }
        val copy = Strings.get("copy_to_clipboard")
        val choice = JOptionPane.showOptionDialog(
            MainFrame, arrayOf(Messages.get("browser_not_opened"), address), UiTitles.get("message"),
            JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, arrayOf(copy, Strings.get("ok")), copy
        )
        if (choice == 0) Clipboard.set(url)
    }
}

package dev.robocode.tankroyale.gui.cli

import com.github.ajalt.clikt.core.CoreCliktCommand
import com.github.ajalt.clikt.core.PrintHelpMessage
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.arguments.argument
import java.awt.Component
import java.awt.Container
import java.awt.Dialog
import java.awt.EventQueue
import java.awt.Frame
import java.awt.Robot
import java.awt.Window
import java.awt.event.InputEvent
import java.awt.image.BufferedImage
import java.io.PrintStream
import java.nio.file.Path
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.swing.AbstractButton
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.MenuElement
import javax.swing.MenuSelectionManager
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

internal class SwingCommands(private val output: PrintStream) {
    private val robot = Robot()
    private var stopped = false

    fun run(): Int {
        output.println("""{"ready":true}""")
        var failed = false
        while (!stopped) {
            val line = readlnOrNull()?.trim() ?: break
            if (line.isEmpty()) continue
            val commands = object : CoreCliktCommand(name = "gui-cli") {
                override fun run() = Unit
            }.subcommands(Inspect(), Click(), Activate(), Screenshot(), Stop())
            try {
                commands.parse(line.split(Regex("\\s+"), limit = 2))
            } catch (help: PrintHelpMessage) {
                if (help.error) failed = true
                val command = help.context?.command ?: commands
                output.println(buildJsonObject {
                    put(if (help.error) "error" else "help", command.getFormattedHelp(help))
                })
            } catch (error: UsageError) {
                failed = true
                val command = error.context?.command ?: commands
                output.println(buildJsonObject { put("error", command.getFormattedHelp(error)) })
            } catch (error: Exception) {
                failed = true
                output.println(buildJsonObject { put("error", error.cause?.message ?: error.message ?: "Command failed") })
            }
        }
        return if (failed) 1 else 0
    }

    private inner class Inspect : CoreCliktCommand(name = "inspect") {
        override fun run() {
            val snapshot = onEventThread {
                buildJsonObject {
                    putJsonArray("windows") {
                        for (window in visibleWindows()) {
                            add(buildJsonObject {
                                put("name", window.name)
                                put("title", when (window) {
                                    is Frame -> window.title
                                    is Dialog -> window.title
                                    else -> null
                                })
                                putJsonArray("controls") {
                                    for (control in visibleComponents(window).filterIsInstance<AbstractButton>()) {
                                        add(buildJsonObject {
                                            put("name", control.name)
                                            put("text", control.text)
                                            put("enabled", control.isEnabled)
                                        })
                                    }
                                }
                            })
                        }
                    }
                }
            }
            output.println(snapshot)
        }
    }

    private inner class Click : CoreCliktCommand(name = "click") {
        private val name by argument()

        override fun run() {
            awaitActiveWindow()
            val point = onEventThread {
                check(visibleWindows().any { it.isActive }) { "No active Tank Royale window. Bring it to the foreground before clicking." }
                val control = visibleButton(name)
                control.locationOnScreen.apply { translate(control.width / 2, control.height / 2) }
            }
            robot.mouseMove(point.x, point.y)
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
            robot.waitForIdle()
            output.println(buildJsonObject { put("clicked", name) })
        }
    }

    private inner class Activate : CoreCliktCommand(name = "activate") {
        private val name by argument()

        override fun run() {
            onEventThread {
                val control = visibleButton(name)
                val selection = MenuSelectionManager.defaultManager()
                if (control is JMenu) {
                    val menuBar = control.parent as? JMenuBar ?: error("Only top-level menus can be opened by activate.")
                    selection.selectedPath = arrayOf<MenuElement>(menuBar, control, control.popupMenu)
                } else {
                    if (control is JMenuItem) selection.clearSelectedPath()
                    // A control may open a modal window, so keep the command stream available.
                    EventQueue.invokeLater { control.doClick(0) }
                }
            }
            output.println(buildJsonObject { put("activated", name) })
        }
    }

    private inner class Screenshot : CoreCliktCommand(name = "screenshot") {
        private val path by argument()

        override fun run() {
            val file = Path.of(path)
            require(file.isAbsolute) { "Use an absolute screenshot path." }
            val image = onEventThread {
                val windows = visibleWindows()
                val window = windows.firstOrNull { it.isActive } ?: windows.lastOrNull()
                    ?: error("No visible application window.")
                val rendered = BufferedImage(window.width, window.height, BufferedImage.TYPE_INT_ARGB)
                val graphics = rendered.createGraphics()
                try {
                    window.printAll(graphics)
                } finally {
                    graphics.dispose()
                }
                rendered
            }
            check(ImageIO.write(image, "png", file.toFile()))
            output.println(buildJsonObject { put("screenshot", path) })
        }
    }

    private inner class Stop : CoreCliktCommand(name = "stop") {
        override fun run() {
            stopped = true
            output.println("""{"stopped":true}""")
        }
    }

    private fun visibleWindows() = Window.getWindows().filter { it.isShowing }

    private fun visibleButton(name: String): AbstractButton {
        val matches = visibleWindows().flatMap { visibleComponents(it).toList() }
            .filterIsInstance<AbstractButton>().filter { it.name == name }
        require(matches.size == 1) { "Expected one visible control named '$name', found ${matches.size}." }
        return matches.single().also { require(it.isEnabled) { "Control '$name' is disabled." } }
    }

    private fun awaitActiveWindow() {
        val started = System.nanoTime()
        val timeout = TimeUnit.SECONDS.toNanos(2)
        while (!onEventThread { visibleWindows().any { it.isActive } }) {
            check(System.nanoTime() - started < timeout) {
                "No active Tank Royale window. Bring it to the foreground before clicking."
            }
            Thread.sleep(25)
        }
    }

    private fun visibleComponents(component: Component): Sequence<Component> = sequence {
        if (!component.isShowing) return@sequence
        yield(component)
        if (component is Container) {
            for (child in component.components) yieldAll(visibleComponents(child))
        }
    }

    private fun <T> onEventThread(action: () -> T): T {
        val task = FutureTask(action)
        EventQueue.invokeAndWait(task)
        return task.get()
    }
}

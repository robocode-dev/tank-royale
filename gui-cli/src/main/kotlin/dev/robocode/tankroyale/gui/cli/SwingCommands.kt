package dev.robocode.tankroyale.gui.cli

import com.github.ajalt.clikt.core.CoreCliktCommand
import com.github.ajalt.clikt.core.PrintHelpMessage
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.multiple
import com.github.ajalt.clikt.parameters.types.int
import dev.robocode.tankroyale.gui.ui.MainFrame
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
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.swing.AbstractButton
import javax.swing.JComboBox
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.JPasswordField
import javax.swing.ListCellRenderer
import javax.swing.JTable
import javax.swing.text.JTextComponent
import javax.swing.MenuElement
import javax.swing.MenuSelectionManager
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.JsonPrimitive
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
            }.subcommands(Inspect(), Click(), Activate(), Select(), Screenshot(), Stop())
            try {
                val arguments = if (line.startsWith("select ")) {
                    line.split(Regex("\\s+"))
                } else {
                    line.split(Regex("\\s+"), limit = 2)
                }
                commands.parse(arguments)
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
                                    is Frame -> inspectedText(window.title, window.name)
                                    is Dialog -> inspectedText(window.title, window.name)
                                    else -> null
                                })
                                putJsonArray("controls") {
                                    for (control in visibleComponents(window).filterIsInstance<AbstractButton>()) {
                                        add(buildJsonObject {
                                            put("name", control.name)
                                            put("text", inspectedText(control.text, control.name))
                                            put("enabled", control.isEnabled)
                                        })
                                    }
                                }
                            putJsonArray("lists") {
                                for (list in visibleComponents(window).filterIsInstance<JList<*>>()) {
                                    add(buildJsonObject {
                                        put("name", list.name)
                                        put("selectedIndices", list.selectedIndices.joinToString(","))
                                        putJsonArray("items") {
                                            for (index in 0 until list.model.size) {
                                                    add(JsonPrimitive(inspectedText(listItemText(list, index), list.name)))
                                            }
                                        }
                                    })
                                }
                            }
                            putJsonArray("comboBoxes") {
                                for (combo in visibleComponents(window).filterIsInstance<JComboBox<*>>()) {
                                    add(buildJsonObject {
                                        put("name", combo.name)
                                        put("selectedIndex", combo.selectedIndex)
                                        putJsonArray("items") {
                                            for (index in 0 until combo.itemCount) {
                                                add(JsonPrimitive(inspectedText(combo.getItemAt(index)?.toString() ?: "", combo.name)))
                                            }
                                        }
                                    })
                                }
                            }
                            putJsonArray("tables") {
                                for (table in visibleComponents(window).filterIsInstance<JTable>()) {
                                    add(buildJsonObject {
                                        put("name", table.name)
                                        putJsonArray("columns") {
                                            for (column in 0 until table.columnCount) {
                                                add(JsonPrimitive(inspectedText(table.getColumnName(column), table.name)))
                                            }
                                        }
                                        putJsonArray("rows") {
                                            for (row in 0 until table.rowCount) {
                                                add(buildJsonArray {
                                                    for (column in 0 until table.columnCount) {
                                                        add(JsonPrimitive(inspectedText(
                                                            table.getValueAt(row, column)?.toString() ?: "",
                                                            table.name,
                                                            table.getColumnName(column),
                                                        )))
                                                    }
                                                })
                                            }
                                        }
                                    })
                                }
                            }
                            putJsonArray("textComponents") {
                                for (text in visibleComponents(window).filterIsInstance<JTextComponent>()) {
                                    add(buildJsonObject {
                                        put("name", text.name)
                                        put("text", inspectedText(text))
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

    private inner class Select : CoreCliktCommand(name = "select") {
        private val name by argument()
        private val indices by argument().int().multiple()

        override fun run() {
            require(indices.isNotEmpty()) { "Provide at least one list index." }
            val component = onEventThread {
                visibleWindows().flatMap { visibleComponents(it).toList() }.singleOrNull { it.name == name }
                    ?: error("Expected one visible component named '$name'.")
            }
            when (component) {
                is JList<*> -> onEventThread {
                    require(indices.all { it in 0 until component.model.size }) { "List index is out of range." }
                    component.clearSelection()
                    indices.forEach { component.addSelectionInterval(it, it) }
                }
                is JComboBox<*> -> onEventThread {
                    require(indices.size == 1) { "A combo box accepts one selected index." }
                    require(indices.single() in 0 until component.itemCount) { "Combo box index is out of range." }
                    component.selectedIndex = indices.single()
                }
                else -> error("Component '$name' is not a selectable list or combo box.")
            }
            output.println(buildJsonObject { put("selected", name); put("indices", indices.joinToString(",")) })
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
            MainFrame.shutdown()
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

    @Suppress("UNCHECKED_CAST")
    private fun listItemText(list: JList<*>, index: Int): String {
        val renderer = list.cellRenderer as ListCellRenderer<Any?>
        val typedList = list as JList<Any?>
        val value = list.model.getElementAt(index)
        val component = renderer.getListCellRendererComponent(typedList, value, index, list.isSelectedIndex(index), false)
        return (component as? JLabel)?.text ?: value.toString()
    }

    private fun <T> onEventThread(action: () -> T): T {
        val task = FutureTask(action)
        EventQueue.invokeAndWait(task)
        return task.get()
    }
}

private val sensitiveTextComponentName = Regex(
    "password|secret|token|credential|device[-_.]?code|auth[-_.]?code|verification[-_.]?code|api[-_.]?key|access[-_.]?key",
    RegexOption.IGNORE_CASE,
)
private val urlUserInfo = Regex("(?i)(\\b[a-z][a-z0-9+.-]*://)[^/@\\s]+@")
private val urlParameter = Regex("([?&#])([^=&#\\s]+)=([^&#\\s]*)")
private val sensitiveUrlParameterName = Regex(
    "password|secret|token|credential|device[-_.]?code|auth[-_.]?code|verification[-_.]?code|api[-_.]?key|access[-_.]?key|code",
    RegexOption.IGNORE_CASE,
)

internal fun inspectedText(value: String, vararg componentNames: String?): String {
    if (sensitiveTextComponentName.containsMatchIn(componentNames.filterNotNull().joinToString(" "))) return "[redacted]"
    val withoutUrlCredentials = urlUserInfo.replace(value) { "${it.groupValues[1]}[redacted]@" }
    return urlParameter.replace(withoutUrlCredentials) { match ->
        val encodedName = match.groupValues[2]
        val decodedName = runCatching { URLDecoder.decode(encodedName, StandardCharsets.UTF_8) }.getOrDefault(encodedName)
        if (sensitiveUrlParameterName.containsMatchIn(decodedName)) {
            "${match.groupValues[1]}$encodedName=[redacted]"
        } else {
            match.value
        }
    }
}

internal fun inspectedText(component: JTextComponent): String =
    if (component is JPasswordField) "[redacted]" else inspectedText(component.text, component.name)

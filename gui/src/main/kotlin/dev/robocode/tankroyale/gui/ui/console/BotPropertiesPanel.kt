package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.client.model.BotPolicyUpdate
import dev.robocode.tankroyale.client.model.GameStartedEvent
import dev.robocode.tankroyale.client.model.Participant
import dev.robocode.tankroyale.client.model.TickEvent
import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.console.BotConsoleRules
import dev.robocode.tankroyale.gui.ui.Hints
import dev.robocode.tankroyale.gui.ui.Strings
import dev.robocode.tankroyale.gui.ui.components.ToggleSwitch
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addLabel
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addOkButton
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import java.awt.Font
import java.util.concurrent.ConcurrentHashMap
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.SwingUtilities
import javax.swing.plaf.FontUIResource
import javax.swing.table.DefaultTableCellRenderer
import javax.swing.table.DefaultTableModel

class BotPropertiesPanel(var bot: Participant) : JPanel() {
    private val onOk = Event<JButton>().apply {
        on(this@BotPropertiesPanel) { SwingUtilities.getWindowAncestor(this@BotPropertiesPanel).dispose() }
    }
    private val debugGraphicsToggleSwitch = createDebugGraphicsToggleSwitch()
    private val breakpointToggleSwitch = createBreakpointToggleSwitch()
    private val debuggerAttachedLabel = createDebuggerAttachedLabel()

    private fun createBotButtonPanel() =
        JPanel().apply {
            val spacer = JLabel().apply {
                preferredSize = Dimension(20, 1)
            }
            addOkButton(onOk)
            add(spacer)
            addLabel("toggle_graphical_debugging")
            add(debugGraphicsToggleSwitch)
            addLabel("breakpoint_mode")
            add(breakpointToggleSwitch)
            add(debuggerAttachedLabel)
        }

    private fun createDebugGraphicsToggleSwitch() = ToggleSwitch(debugPrefs[bot.sessionId] ?: false).apply {
        addSwitchHandler { isSelected ->
            debugPrefs[bot.sessionId] = isSelected
            ClientEvents.onBotPolicyChanged(BotPolicyUpdate(bot.id, debuggingEnabled = isSelected))
        }
    }

    private fun createBreakpointToggleSwitch() = ToggleSwitch(breakpointPrefs[bot.sessionId] ?: false).apply {
        isEnabled = Client.serverFeatures?.breakpointMode == true
        addSwitchHandler { isSelected ->
            breakpointPrefs[bot.sessionId] = isSelected
            ClientEvents.onBotPolicyChanged(BotPolicyUpdate(bot.id, breakpointEnabled = isSelected))
        }
    }

    private fun createDebuggerAttachedLabel() = JLabel().apply {
        text = "🐛"
        toolTipText = Hints.get("bot_properties.debugger_attached")
        isVisible = bot.debuggerAttached == true
        // Auto-enable breakpoint mode when debugger is attached and server supports it
        if (bot.debuggerAttached == true && Client.serverFeatures?.breakpointMode == true) {
            ClientEvents.onBotPolicyChanged(BotPolicyUpdate(bot.id, breakpointEnabled = true))
        }
    }

    private val columns = arrayOf(
        Strings.get("bot_console.properties.property"),
        Strings.get("bot_console.properties.value"),
        "",
        Strings.get("bot_console.properties.property"),
        Strings.get("bot_console.properties.value")
    )

    // The properties are shown in two columns, the first half in the left one
    private val rowsInFirstColumn = BotConsoleRules.propertyNames.size / 2

    private fun cellOf(property: Int): Pair<Int /* row */, Int /* column */> =
        if (property < rowsInFirstColumn) property to 0 else property - rowsInFirstColumn to 3

    private val model = DefaultTableModel(columns, BotConsoleRules.propertyNames.size - rowsInFirstColumn)

    init {
        setupTable()
        subscribeToEvents()
        // Re-apply stored preferences for a running game (handles console being closed and reopened)
        restorePreferences()

        Client.currentTick?.let {
            updateBotState(it)
        }
    }

    private fun setupTable() {
        val table = JTable(model).apply {
            setDefaultEditor(Any::class.java, null) // make it read-only
            clearSelection()
            cellSelectionEnabled = false

            columnModel.columns.iterator().forEach { column ->
                column.cellRenderer = CustomCellRenderer()
            }
        }

        layout = BorderLayout()
        add(table.tableHeader, BorderLayout.PAGE_START)
        add(table, BorderLayout.CENTER)
        add(createBotButtonPanel(), BorderLayout.SOUTH)

        table.columnModel.getColumn(0).apply {
            minWidth = 120
            maxWidth = 120
        }
        table.columnModel.getColumn(2).apply {
            minWidth = 15
            maxWidth = 15
        }
        table.columnModel.getColumn(3).apply {
            minWidth = 120
            maxWidth = 120
        }

        BotConsoleRules.propertyNames.forEachIndexed { property, name ->
            val (row, column) = cellOf(property)
            model.setValueAt(name, row, column)
        }
    }

    private fun subscribeToEvents() {
        ClientEvents.onTickEvent.on(this) { tickEvent ->
            updateBotState(tickEvent)
        }
        ClientEvents.onGameStarted.on(this) { event ->
            onNewGameStarted(event)
        }
        ClientEvents.onGameEnded.on(this) {
            unsubscribeEvents()
        }
        ClientEvents.onGameAborted.on(this) {
            unsubscribeEvents()
        }
    }

    private fun onNewGameStarted(event: GameStartedEvent) {
        // Update bot reference: same connection (stable sessionId) but ID may have been reassigned
        event.participants.firstOrNull { it.sessionId == bot.sessionId }?.let { bot = it }
        // Re-subscribe for the new game (replaces existing subscriptions)
        subscribeToEvents()
        // Re-apply stored preferences — server resets all policies on game restart
        restorePreferences()
    }

    /** Sends the stored policy preferences to the server for this bot. */
    private fun restorePreferences() {
        if (debugPrefs[bot.sessionId] == true) {
            ClientEvents.onBotPolicyChanged(BotPolicyUpdate(bot.id, debuggingEnabled = true))
        }
        if (breakpointPrefs[bot.sessionId] == true) {
            ClientEvents.onBotPolicyChanged(BotPolicyUpdate(bot.id, breakpointEnabled = true))
        }
    }

    companion object {
        // Persistent per-bot policy preferences, keyed by sessionId (stable WebSocket UUID).
        // Survive frame recreation and console close/reopen.
        private val debugPrefs = ConcurrentHashMap<String, Boolean>()
        private val breakpointPrefs = ConcurrentHashMap<String, Boolean>()
    }

    private fun unsubscribeEvents() {
        ClientEvents.onTickEvent.off(this)
    }

    private fun updateBotState(tickEvent: TickEvent) {
        val botState = tickEvent.botStates.firstOrNull { it.sessionId == bot.sessionId } ?: return

        debugGraphicsToggleSwitch.setIsOnSilent(botState.isDebuggingEnabled)

        BotConsoleRules.propertyValues(tickEvent, botState).forEachIndexed { property, value ->
            val (row, column) = cellOf(property)
            model.setValueAt(value, row, column + 1)
        }
    }

    private class CustomCellRenderer : DefaultTableCellRenderer() {
        private val monospacedFont: Font = FontUIResource(Font.MONOSPACED, Font.BOLD, 12)

        override fun getTableCellRendererComponent(
            table: JTable?,
            value: Any?,
            isSelected: Boolean,
            hasFocus: Boolean,
            row: Int,
            column: Int
        ): Component {
            val component = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)
            when (column) {
                1, 4 -> component.font = monospacedFont
            }
            return component
        }
    }
}

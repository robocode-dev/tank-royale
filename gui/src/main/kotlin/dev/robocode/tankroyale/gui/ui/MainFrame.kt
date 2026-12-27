package dev.robocode.tankroyale.gui.ui

import dev.robocode.tankroyale.gui.audio.SoundActions
import dev.robocode.tankroyale.gui.booter.BootProcess
import dev.robocode.tankroyale.gui.client.Client
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.recorder.AutoRecorder
import dev.robocode.tankroyale.gui.ui.menu.Menu
import dev.robocode.tankroyale.gui.server.ServerProcess
import dev.robocode.tankroyale.gui.recorder.RecorderProcess
import dev.robocode.tankroyale.gui.ui.arena.BattlePanel
import dev.robocode.tankroyale.gui.ui.arena.LogoPanel
import dev.robocode.tankroyale.gui.ui.components.RcFrame
import dev.robocode.tankroyale.gui.ui.control.ControlEventHandlers
import dev.robocode.tankroyale.gui.ui.control.ControlPanel
import dev.robocode.tankroyale.gui.ui.extensions.WindowExt.onClosing
import dev.robocode.tankroyale.gui.ui.replay.ReplayDropHandler
import dev.robocode.tankroyale.gui.ui.rumble.RumbleContribute
import dev.robocode.tankroyale.gui.ui.server.ServerEvents
import java.awt.BorderLayout
import javax.swing.JPanel
import javax.swing.SwingUtilities

object MainFrame : RcFrame("main_frame") {

    init {
        defaultCloseOperation = EXIT_ON_CLOSE

        setSize(1050, 800)

        contentPane.add(MainPanel)

        jMenuBar = Menu
        transferHandler = ReplayDropHandler()

        @Suppress("UNUSED_EXPRESSION")
        BattlePanel // make sure the battle panel is initialized before being used the first time

        ClientEvents.apply {
            onGameStarted.on(MainFrame) { MainPanel.showArena() }
            onGameEnded.on(MainFrame) { MainPanel.showLogo() }
            onGameAborted.on(MainFrame) { MainPanel.showLogo() }
            onPlayerChanged.on(MainFrame) { MainPanel.showArena() }
        }
        ServerEvents.onStopped.on(MainFrame) { MainPanel.showLogo() }

        onClosing {
            // Asked before anything closes, so a contribution session this program started is let run on or stop as the person chose.
            RumbleContribute.beforeExit()
            shutdown()
        }
        Runtime.getRuntime().addShutdownHook(Thread { shutdown() })
    }

    fun shutdown() {
        Client.close()
        BootProcess.stop()
        RecorderProcess.stop()
        ServerProcess.stop()
    }

    private object MainPanel : JPanel() {
        init {
            @Suppress("UnusedExpression")
            ControlEventHandlers
            @Suppress("UnusedExpression")
            SoundActions
            @Suppress("UnusedExpression")
            AutoRecorder

            layout = BorderLayout()
            add(LogoPanel, BorderLayout.CENTER)
            add(ControlPanel, BorderLayout.SOUTH)

            ControlPanel.isVisible = false
        }

        fun showLogo() {
            remove(BattlePanel)
            add(LogoPanel, BorderLayout.CENTER)

            refresh()
        }

        fun showArena() {
            remove(LogoPanel)
            add(BattlePanel, BorderLayout.CENTER)
            ControlPanel.isVisible = true
            SwingUtilities.updateComponentTreeUI(BattlePanel) // re-sync theme (BattlePanel may have been detached during a theme switch)
            refresh()
        }

        private fun refresh() {
            validate()
            repaint()
        }
    }
}

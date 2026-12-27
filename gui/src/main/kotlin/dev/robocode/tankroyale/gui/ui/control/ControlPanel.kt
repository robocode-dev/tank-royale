package dev.robocode.tankroyale.gui.ui.control

import dev.robocode.tankroyale.client.model.TpsChangedEvent
import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.client.ClientEvents.onGameStarted
import dev.robocode.tankroyale.gui.player.LiveBattlePlayer
import dev.robocode.tankroyale.gui.settings.ConfigSettings.DEFAULT_TPS
import dev.robocode.tankroyale.gui.ui.Hints
import dev.robocode.tankroyale.gui.ui.Strings
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addButton
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addLabel
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.setDefaultButton
import dev.robocode.tankroyale.gui.ui.tps.TpsEvents
import dev.robocode.tankroyale.gui.ui.tps.TpsField
import dev.robocode.tankroyale.gui.ui.tps.TpsSlider
import dev.robocode.tankroyale.gui.util.RegisterWsProtocol
import dev.robocode.tankroyale.gui.web.WebClient
import net.miginfocom.swing.MigLayout
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.EventQueue
import java.awt.FlowLayout
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.JToggleButton

object ControlPanel : JPanel(CardLayout()) {

    private val controlsPanel = JPanel(FlowLayout())

    private val pauseResumeButton = controlsPanel.addButton("pause", ControlEvents.onPauseResume).apply {
        toolTipText = Hints.get("control.pause")
    }

    private val nextButton = controlsPanel.addButton("next_turn", ControlEvents.onNextTurn).apply {
        toolTipText = Hints.get("control.next_turn")
        isEnabled = false
    }

    private val debugToggleButton = JToggleButton(Strings.get("debug_mode")).apply {
        toolTipText = Hints.get("control.debug_mode")
        isVisible = false
        isEnabled = false
        addActionListener {
            ControlEvents.onDebugModeToggle(isSelected)
        }
    }.also { controlsPanel.add(it) }

    private val stopButton = controlsPanel.addButton("stop", ControlEvents.onStop).apply {
        toolTipText = Hints.get("control.stop")
    }

    private val onDefaultTps = Event<JButton>()

    init {
        add(JPanel(BorderLayout()).apply {
            add(ProgressSlider, BorderLayout.NORTH)
            add(controlsPanel, BorderLayout.CENTER)
        }, "controls")

        // Stands in the place of the controls while the page in the browser plays the recording.
        add(JPanel(MigLayout("alignx center, aligny center")).apply {
            addLabel("recording_in_browser")
        }, "browser")
        WebClient.onShowingChanged.on(this) {
            EventQueue.invokeLater {
                (layout as CardLayout).show(this, if (WebClient.isShowingRecording) "browser" else "controls")
            }
        }

        // Add buttons and controls to the controls panel
        controlsPanel.addButton("restart", ControlEvents.onRestart).apply {
            toolTipText = Hints.get("control.restart")
        }

        RegisterWsProtocol

        controlsPanel.add(TpsSlider)
        val tpsLabel = controlsPanel.addLabel("tps_label")
        controlsPanel.add(TpsField)
        controlsPanel.addButton("default_tps", onDefaultTps).apply {
            toolTipText = Hints.get("control.default_tps").format(DEFAULT_TPS)
        }

        val tpsHint = Hints.get("control.tps")

        TpsSlider.toolTipText = tpsHint
        tpsLabel.toolTipText = tpsHint
        TpsField.toolTipText = tpsHint

        ClientEvents.apply {
            onGamePaused.on(ControlPanel) {
                setResumedText()

                nextButton.isEnabled = true
                setDefaultButton(nextButton)
            }
            onGameResumed.on(ControlPanel) {
                setPausedText()
                nextButton.isEnabled = false
            }
            onGameStarted.on(ControlPanel) {
                setPausedText()
            }
            onGameAborted.on(ControlPanel) {
                setPausedText()
                nextButton.isEnabled = false
                resetDebugToggle()
            }
            onPlayerChanged.on(ControlPanel) { player ->
                EventQueue.invokeLater {
                    debugToggleButton.isVisible = player is LiveBattlePlayer
                    controlsPanel.revalidate()
                    controlsPanel.repaint()
                }
            }
        }

        ControlEvents.apply {
            onStop.on(ControlPanel) {
                enablePauseResumeAndStopButtons(false)
                resetDebugToggle()
            }
            onRestart.on(ControlPanel) {
                enablePauseResumeAndStopButtons()
            }
            onGameStarted.on(ControlPanel) {
                enablePauseResumeAndStopButtons()
            }
        }

        onDefaultTps.on(ControlPanel) {
            TpsEvents.onTpsChanged(TpsChangedEvent(DEFAULT_TPS))
        }

        EventQueue.invokeLater {
            setDefaultButton(pauseResumeButton)
        }
    }

    private fun enablePauseResumeAndStopButtons(enable: Boolean = true) {
        pauseResumeButton.isEnabled = enable
        stopButton.isEnabled = enable
        debugToggleButton.isEnabled = enable
    }

    private fun setPausedText() {
        pauseResumeButton.apply {
            text = Strings.get("pause")
            toolTipText = Hints.get("control.pause")
        }
    }

    private fun setResumedText() {
        pauseResumeButton.apply {
            text = Strings.get("resume")
            toolTipText = Hints.get("control.resume")
        }
    }

    private fun resetDebugToggle() {
        debugToggleButton.isSelected = false
        debugToggleButton.isEnabled = false
    }
}

package dev.robocode.tankroyale.gui.ui.menu

import dev.robocode.tankroyale.common.event.Event
import javax.swing.JMenuItem

object MenuEventTriggers {
    val onStartBattle = MenuEvent()
    val onReplayFromFile = MenuEvent()
    val onOpenInBrowser = MenuEvent()
    val onSetupRules = MenuEvent()
    val onRumbleReport = MenuEvent()
    val onRumbleSuggest = MenuEvent()
    val onClassicSuggest = MenuEvent()
    val onClassicImport = MenuEvent()
    val onClassicUpdate = MenuEvent()
    val onClassicReport = MenuEvent()
    val onClassicGuide = MenuEvent()
    val onShowServerLog = MenuEvent()
    val onStartServer = MenuEvent()
    val onStopServer = MenuEvent()
    val onRebootServer = MenuEvent()
    val onServerConfig = MenuEvent()
    val onBotDirConfig = MenuEvent()
    val onDebugConfig = MenuEvent()
    val onSoundConfig = MenuEvent()
    val onGuiConfig = MenuEvent()
    val onRumbleGetStarted = MenuEvent()
    val onRumbleAccount = MenuEvent()
    val onRumbleSubmit = MenuEvent()
    val onRumbleMyBots = MenuEvent()
    val onRumbleDownload = MenuEvent()
    val onRumbleContribute = MenuEvent()
    val onRumbleResults = MenuEvent()
    val onRumbleRankings = MenuEvent()
    val onRumbleHelp = MenuEvent()
    val onHelp = MenuEvent()
    val onReportProblem = MenuEvent()
    val onSuggestFeature = MenuEvent()
    val onWebViewFeedback = MenuEvent()
    val onAbout = MenuEvent()
}

class MenuEvent : Event<JMenuItem>()

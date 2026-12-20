package dev.robocode.tankroyale.gui.ui.server

import dev.robocode.tankroyale.gui.ui.console.ConsoleFrame

object ServerLogFrame : ConsoleFrame("local_server_log_frame") {

    init {
        name = "server_log_frame"
        consolePanel.ansiEditorPane.name = "server.log"
        setSize(700, 550)
    }
}

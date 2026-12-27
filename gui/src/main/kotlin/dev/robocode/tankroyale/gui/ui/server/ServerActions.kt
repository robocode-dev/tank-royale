package dev.robocode.tankroyale.gui.ui.server

import dev.robocode.tankroyale.gui.booter.BootProcess
import dev.robocode.tankroyale.gui.server.ServerProcess
import dev.robocode.tankroyale.gui.settings.ServerSettings
import dev.robocode.tankroyale.gui.ui.Messages
import dev.robocode.tankroyale.gui.util.EDT.enqueue
import dev.robocode.tankroyale.gui.util.MessageDialog
import dev.robocode.tankroyale.gui.util.isRemoteEndpoint

object ServerActions {
    /** Asks the player. A test answers by itself. */
    internal var confirm: (String) -> Boolean = { MessageDialog.showConfirm(it) }

    init {
        ServerEventTriggers.apply {
            onStartLocalServer.on(this) {
                Server.startLocal()
            }
            onStopLocalServer.on(this) {
                Server.stopLocal()
                BootProcess.stop()
            }
            onRebootLocalServer.on(this) {
                handleRebootLocal(it)
            }
        }

        ServerEvents.onStarted.on(this) {
            ServerLogFrame.clear()
        }
    }

    private fun handleRebootLocal(dueToSetting: Boolean) {
        if (!ServerProcess.isRunning() || isRemoteEndpoint(ServerSettings.serverUrl())) return
        // Not every setting concerns the server, and Cancel in the Server Options can bring back what it was started with.
        if (dueToSetting && !ServerProcess.hasOtherSettings()) return

        val resourceKey =
            if (dueToSetting)
                "reboot_server_confirmation_settings"
            else
                "reboot_server_confirmation"

        if (confirm(Messages.get(resourceKey))) {
            enqueue {
                BootProcess.stop()
                Server.rebootLocal()
            }
        }
    }
}

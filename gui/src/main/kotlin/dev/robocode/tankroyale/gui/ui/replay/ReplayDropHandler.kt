package dev.robocode.tankroyale.gui.ui.replay

import dev.robocode.tankroyale.gui.ui.Messages
import dev.robocode.tankroyale.gui.util.MessageDialog
import java.awt.EventQueue
import java.awt.datatransfer.DataFlavor
import java.io.File
import javax.swing.TransferHandler

/** Plays a recording that is dropped on a window, as if it had been chosen with Replay from File. */
class ReplayDropHandler(
    private val play: (File) -> Unit = { ReplayFileChooser.startReplay(it) },
    private val refuse: (String) -> Unit = { MessageDialog.showError(it) },
) : TransferHandler() {

    override fun canImport(support: TransferSupport): Boolean {
        val canCopy = support.sourceDropActions and COPY != 0
        if (!support.isDrop || !canCopy || !support.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return false
        support.dropAction = COPY // the file stays where it is, also when the other program would have moved it
        return true
    }

    override fun importData(support: TransferSupport): Boolean {
        if (!canImport(support)) return false
        val files = (support.transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>()
        val recording = files.firstOrNull(ReplayFileChooser::isRecording)
        // Later, because the program the file comes from waits until this method returns.
        EventQueue.invokeLater {
            if (recording != null) play(recording)
            else refuse(Messages.get("not_a_recording").format(files.firstOrNull()?.name ?: ""))
        }
        return recording != null
    }
}

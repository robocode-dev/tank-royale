package dev.robocode.tankroyale.gui.ui.replay

import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.awt.EventQueue
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTargetContext
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.Point
import java.io.File
import javax.swing.JPanel

/** Drops something on a component in the way Swing does it. Returns what the program it comes from is told. */
fun drop(content: Transferable, handler: ReplayDropHandler, actions: Int = DnDConstants.ACTION_COPY_OR_MOVE): Pair<Boolean, Int> {
    var result = false to DnDConstants.ACTION_NONE
    EventQueue.invokeAndWait {
        val target = JPanel().apply { transferHandler = handler }.dropTarget
        val context: DropTargetContext = target.dropTargetContext
        val drag = object : DropTargetDragEvent(context, Point(1, 1), DnDConstants.ACTION_MOVE, actions) {
            override fun getTransferable() = content
            override fun getCurrentDataFlavors() = content.transferDataFlavors
            override fun isDataFlavorSupported(flavor: DataFlavor) = content.isDataFlavorSupported(flavor)
            override fun acceptDrag(dragOperation: Int) {}
            override fun rejectDrag() {}
        }
        target.dragEnter(drag)
        target.drop(object : DropTargetDropEvent(context, Point(1, 1), DnDConstants.ACTION_MOVE, actions) {
            override fun getTransferable() = content
            override fun getCurrentDataFlavors() = content.transferDataFlavors
            override fun isDataFlavorSupported(flavor: DataFlavor) = content.isDataFlavorSupported(flavor)
            override fun acceptDrop(dropAction: Int) {
                result = result.first to dropAction
            }
            override fun rejectDrop() {}
            override fun dropComplete(success: Boolean) {
                result = success to result.second
            }
        })
    }
    EventQueue.invokeAndWait {} // what the drop has put off
    return result
}

class ReplayDropHandlerTest : FunSpec({

    val played = mutableListOf<File>()
    val refused = mutableListOf<String>()

    fun files(vararg names: String) = object : Transferable {
        override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor
        override fun getTransferData(flavor: DataFlavor) = names.map(::File)
    }

    val handler = ReplayDropHandler(played::add, refused::add)

    beforeTest {
        played.clear()
        refused.clear()
    }

    test("WEB-014: Positive: a dropped recording is played, and its file is copied and not moved")
        .config(tags = setOf(Tag("WEB-014"))) {
            drop(files("one.BATTLE.GZ"), handler) shouldBe (true to DnDConstants.ACTION_COPY)
            drop(files("notes.txt", "two.battle"), handler) shouldBe (true to DnDConstants.ACTION_COPY)
            played.map { it.name } shouldBe listOf("one.BATTLE.GZ", "two.battle")
            refused.shouldBeEmpty()
        }

    test("WEB-014: Negative: another file is not played, and the player is told why")
        .config(tags = setOf(Tag("WEB-014"))) {
            drop(files("notes.txt"), handler).first shouldBe false
            played.shouldBeEmpty()
            refused.single() shouldContain "notes.txt"
        }

    test("WEB-014: Negative: text, and files that may only be moved, are not taken")
        .config(tags = setOf(Tag("WEB-014"))) {
            drop(StringSelection("one.battle"), handler) shouldBe (false to DnDConstants.ACTION_NONE)
            drop(files("one.battle"), handler, DnDConstants.ACTION_MOVE) shouldBe (false to DnDConstants.ACTION_NONE)
            played.shouldBeEmpty()
            refused.shouldBeEmpty()
        }
})

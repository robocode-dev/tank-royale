package dev.robocode.tankroyale.gui.ui.newbattle

import dev.robocode.tankroyale.client.model.BotInfo
import io.kotest.core.Tag
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JViewport
import javax.swing.SwingConstants
import javax.swing.SwingUtilities

class BotDirectoryListCellRendererTest : StringSpec({
    tags(Tag("Unit"))

    fun alignmentInView(viewWidth: Int): Int {
        var alignment = -1
        SwingUtilities.invokeAndWait {
            val list = JList(arrayOf(bot("C:/bots/Fire"), bot("C:/a/much/longer/path/to/the/folder/of/the/bot/Crazy")))
            list.cellRenderer = BotDirectoryListCellRenderer()
            JViewport().apply { view = list; setSize(viewWidth, 100); doLayout() }
            alignment = (list.cellRenderer.getListCellRendererComponent(list, list.model.getElementAt(0), 0, false, false) as JLabel)
                .horizontalAlignment
        }
        return alignment
    }

    "paths start at the left when they all fit in the view" {
        alignmentInView(2000) shouldBe SwingConstants.LEFT
    }

    "paths end at the right when one of them is too long for the view" {
        alignmentInView(60) shouldBe SwingConstants.RIGHT
    }
})

private fun bot(directory: String) = BotInfo("Bot", "1.0", listOf("me"), null, null, emptyList(), emptySet(), null, null, host = directory)

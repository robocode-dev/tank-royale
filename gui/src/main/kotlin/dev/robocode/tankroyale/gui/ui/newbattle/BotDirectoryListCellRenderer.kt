package dev.robocode.tankroyale.gui.ui.newbattle

import dev.robocode.tankroyale.client.model.BotInfo
import javax.swing.JList

class BotDirectoryListCellRenderer : AbstractListCellRenderer() {

    override fun onRender(list: JList<out Any>?, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean) {
        (value as BotInfo).apply {
            text = host
        }
        // The list is scrolled to its right end so the bots' folder names show; the paths are right-aligned so that a
        // shorter path, such as one in another bot root, ends there too instead of lying outside the view.
        horizontalAlignment = RIGHT
    }
}
package dev.robocode.tankroyale.gui.ui.newbattle

import dev.robocode.tankroyale.client.model.BotInfo
import javax.swing.JList

class BotDirectoryListCellRenderer : AbstractListCellRenderer() {

    override fun onRender(list: JList<out Any>?, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean) {
        (value as BotInfo).apply {
            text = host
        }
        // When a path is too long for the view, the list is scrolled to its right end so the bots' folder names show. The
        // paths are then right-aligned, so that a shorter path ends there too instead of lying outside the view.
        val isWiderThanView = list != null && list.visibleRect.width < list.width
        horizontalAlignment = if (isWiderThanView) RIGHT else LEFT
    }
}
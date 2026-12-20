package dev.robocode.tankroyale.gui.ui.extensions

import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.ui.MenuTitles
import javax.swing.JMenu
import javax.swing.JMenuItem

object JMenuExt {

    fun JMenu.addNewMenuItem(menuResourceName: String, event: Event<JMenuItem>): JMenuItem {
        // The resource name is also the item's name, so tools and tests can find it whatever the language.
        val menuItem = JMenuItem(MenuTitles.get(menuResourceName)).apply { name = menuResourceName }
        add(menuItem)
        menuItem.addActionListener { event(menuItem) }
        return menuItem
    }
}

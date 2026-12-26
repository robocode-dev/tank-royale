package dev.robocode.tankroyale.gui.ui.arena

import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addButton
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.addLabel
import dev.robocode.tankroyale.gui.web.WebClient
import net.miginfocom.swing.MigLayout
import javax.swing.JButton
import javax.swing.JPanel

/** Stands in the place of the battle while the browser shows it. */
object BattleInBrowserPanel : JPanel(MigLayout("insets 20, alignx center, aligny center, wrap 1, gapy 12")) {

    private val onShowHere = Event<JButton>()

    init {
        name = "battle_in_browser"
        addLabel("battle_in_browser", "alignx center")
        addButton("show_battle_here", onShowHere, "alignx center").name = "show_battle_here"
        onShowHere.on(this) { WebClient.showInSwing() }
    }
}

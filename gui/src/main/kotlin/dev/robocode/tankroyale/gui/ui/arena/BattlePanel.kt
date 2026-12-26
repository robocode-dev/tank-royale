package dev.robocode.tankroyale.gui.ui.arena

import dev.robocode.tankroyale.gui.web.WebClient
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.EventQueue
import javax.swing.JPanel

object BattlePanel : JPanel() {

    private val cards = CardLayout()
    private val center = JPanel(cards)

    init {
        // A hidden arena is not painted, so it costs nothing while the browser shows the battle.
        center.add(ArenaPanel, "arena")
        center.add(BattleInBrowserPanel, "browser")

        layout = BorderLayout()
        add(center, BorderLayout.CENTER)
        add(SidePanel, BorderLayout.EAST)

        WebClient.onShowingChanged.on(this) {
            EventQueue.invokeLater { cards.show(center, if (WebClient.isShowingBattle) "browser" else "arena") }
        }
    }
}

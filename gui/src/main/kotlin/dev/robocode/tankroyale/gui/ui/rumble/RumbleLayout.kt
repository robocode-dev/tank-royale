package dev.robocode.tankroyale.gui.ui.rumble

import net.miginfocom.swing.MigLayout
import java.awt.Window
import javax.swing.BorderFactory
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.SwingUtilities

/**
 * A group of choices with a titled frame, as the server and GUI settings draw theirs, so the groups of a Rumble screen
 * stand apart. Its rows fill the width, like the screen's own rows.
 */
internal fun groupPanel(title: String): JPanel =
    JPanel(MigLayout("insets 2 8 8 8, wrap 1, fillx", "[grow, fill]")).apply { border = BorderFactory.createTitledBorder(title) }

/**
 * Makes [window] as tall as the content of [scroll] needs at [width], so a screen with little to say is not mostly empty
 * and a screen with much grows until it reaches most of the screen's height, where its content scrolls. Called after
 * the content changed; it measures once the layout has run.
 */
internal fun fitHeight(window: Window, scroll: JScrollPane, width: Int, minHeight: Int = 160) {
    SwingUtilities.invokeLater {
        val view = scroll.viewport.view as? JComponent ?: return@invokeLater
        val viewWidth = scroll.viewport.width.takeIf { it > 0 } ?: (width - window.insets.left - window.insets.right)
        // Wrapped texts know their height only once they know their width, so the content is laid out at its width first.
        repeat(2) {
            view.setSize(viewWidth, view.preferredSize.height)
            view.doLayout()
            view.validate()
        }
        // The frame, the title bar and the rows beside the content, such as the buttons below it.
        val others = ((window as? javax.swing.RootPaneContainer)?.contentPane?.components.orEmpty())
            .filter { it !== scroll && it.isVisible }.sumOf { it.preferredSize.height }
        val around = if (scroll.height > 0 && window.isShowing) window.height - scroll.height
        else window.insets.top + window.insets.bottom + others
        val screen = window.graphicsConfiguration?.bounds?.height ?: 1000
        val height = (view.preferredSize.height + around + 2).coerceIn(minHeight, (screen * 0.85).toInt())
        if (height != window.height || width != window.width) {
            window.setSize(width, height)
            window.validate()
        }
    }
}

/** Makes [window] as tall as [panel], the whole of its content, needs at [width]; for a screen that never scrolls. */
internal fun fitPanelHeight(window: Window, panel: JComponent, width: Int, minHeight: Int = 120) {
    SwingUtilities.invokeLater {
        val panelWidth = width - window.insets.left - window.insets.right
        repeat(2) {
            panel.setSize(panelWidth, panel.preferredSize.height)
            panel.doLayout()
            panel.validate()
        }
        // The title bar is drawn inside the window by the look, so the room around the content is measured once shown.
        val contentHeight = (window as? javax.swing.RootPaneContainer)?.contentPane?.height ?: 0
        val titleBar = if (window.isShowing && contentHeight > 0) window.height - contentHeight else 40
        val height = (panel.preferredSize.height + titleBar + 2).coerceAtLeast(minHeight)
        if (height != window.height || width != window.width) {
            window.setSize(width, height)
            window.validate()
        }
    }
}

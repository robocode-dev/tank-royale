package dev.robocode.tankroyale.gui.ui.rumble

import net.miginfocom.swing.MigLayout
import java.awt.Component
import java.awt.Container
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import javax.swing.BorderFactory
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.RootPaneContainer
import javax.swing.SwingUtilities

/**
 * A group of choices with a titled frame, as the server and GUI settings draw theirs, so the groups of a Rumble screen
 * stand apart. Its rows fill the width, like the screen's own rows.
 */
internal fun groupPanel(title: String): JPanel =
    JPanel(MigLayout("insets 2 8 8 8, wrap 1, fillx", "[grow, fill]")).apply { border = BorderFactory.createTitledBorder(title) }

/**
 * Runs [fit] each time [window] is shown. A window that is closed and opened again tells it is opened only the first time,
 * and it may have been drawn again meanwhile, such as for a new theme, while it was hidden and had no title bar.
 */
internal fun fitWhenShown(window: Window, fit: () -> Unit) =
    window.addComponentListener(object : ComponentAdapter() {
        override fun componentShown(e: ComponentEvent) = fit()
    })

/**
 * Makes [window] as tall as the content of [scroll] needs at [width], so a screen with little to say is not mostly empty
 * and a screen with much grows until it reaches most of the screen's height, where its content scrolls. Called after
 * the content changed; it measures once the changes are in place, whether or not the window is shown yet.
 */
internal fun fitHeight(window: Window, scroll: JScrollPane, width: Int, minHeight: Int = 160) {
    SwingUtilities.invokeLater {
        val view = scroll.viewport.view as? JComponent ?: return@invokeLater
        // Measured at the full width, as it is shown when it fits without a scroll bar.
        val viewWidth = (scroll.width - scroll.insets.left - scroll.insets.right).takeIf { scroll.width > 0 }
            ?: (width - window.insets.left - window.insets.right)
        val wanted = measuredHeight(view, viewWidth)
        // The title bar and frame, the rows beside the content, such as the buttons below it, and the scroll pane's edge.
        val pane = (window as? RootPaneContainer)?.contentPane
        val frame = frameHeight(window)
        val others = pane?.components.orEmpty().filter { it !== scroll && it.isVisible }.sumOf { it.preferredSize.height }
        val screen = window.graphicsConfiguration?.bounds?.height ?: 1000
        val height = (wanted + frame + others + scroll.insets.top + scroll.insets.bottom + 2).coerceIn(minHeight, (screen * 0.85).toInt())
        if (height != window.height || width != window.width) {
            window.setSize(width, height)
            window.validate()
        }
    }
}

/** Makes [window] as tall as [panel], the whole of its content, needs at [width]; for a screen that never scrolls. */
internal fun fitPanelHeight(window: Window, panel: JComponent, width: Int, minHeight: Int = 120) {
    SwingUtilities.invokeLater {
        val wanted = measuredHeight(panel, width - window.insets.left - window.insets.right)
        val height = (wanted + frameHeight(window) + 2).coerceAtLeast(minHeight)
        if (height != window.height || width != window.width) {
            window.setSize(width, height)
            window.validate()
        }
    }
}

/**
 * The height [view] needs at [width]. Wrapped texts know their height only once they know their width, and every panel
 * keeps the sizes it measured until it is told they changed, so the whole view is marked changed and laid out at its
 * width until its height stays the same.
 */
private fun measuredHeight(view: JComponent, width: Int): Int {
    var height = -1
    for (round in 1..6) {
        invalidateAll(view)
        val wanted = view.preferredSize.height
        if (wanted == height) break
        height = wanted
        view.setSize(width, wanted)
        view.validate()
    }
    return height
}

private fun invalidateAll(component: Component) {
    component.invalidate()
    if (component is Container) component.components.forEach { invalidateAll(it) }
}

/**
 * The height of [window] around its content pane: the frame and the title bar, which the look draws inside the window.
 * It is read from the root pane's own sizes, so it is right before the window is shown too.
 */
private fun frameHeight(window: Window): Int {
    val root = (window as? RootPaneContainer)?.rootPane ?: return window.insets.top + window.insets.bottom
    // A scroll pane keeps its changes from the panes around it, so they are told to measure again too.
    root.invalidate()
    root.contentPane.invalidate()
    return window.insets.top + window.insets.bottom + root.preferredSize.height - root.contentPane.preferredSize.height
}

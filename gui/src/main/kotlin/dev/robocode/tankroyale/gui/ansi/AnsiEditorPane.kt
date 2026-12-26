package dev.robocode.tankroyale.gui.ansi

import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import javax.swing.JEditorPane
import javax.swing.text.StyledDocument

/**
 * The AnsiEditorPane is a specialized [JEditorPane] which will automatically set up an [AnsiEditorKit] and
 * [StyledDocument] for the pane.
 * The background color and ANSI color scheme adapt to the active FlatLaf theme (dark/light).
 * Anti-aliased text painting is enabled for readability.
 */
class AnsiEditorPane : JEditorPane() {

    val ansiKit = AnsiEditorKit(fontSize = 12)
    val ansiDocument = ansiKit.createDefaultDocument() as StyledDocument

    private var initialized = false

    init {
        isOpaque = true
        editorKit = ansiKit
        document = ansiDocument
        initialized = true
        applyThemeColors()  // apply initial theme without calling super.updateUI()
    }

    override fun updateUI() {
        super.updateUI()
        if (!initialized) return
        applyThemeColors()
    }

    private fun applyThemeColors() {
        background = ConsoleTheme.background
        ansiKit.ansiColors = ConsoleTheme.ansiColors
    }

    /** {@inheritDoc} */
    public override fun paintComponent(g: Graphics) {
        // Enable anti-aliased text painting
        val graphics2d = g as Graphics2D
        graphics2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        super.paintComponent(g)
    }
}

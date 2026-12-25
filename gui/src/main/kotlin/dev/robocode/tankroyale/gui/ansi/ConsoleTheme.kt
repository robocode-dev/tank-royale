package dev.robocode.tankroyale.gui.ansi

import java.awt.Color
import javax.swing.UIManager

/** The colors of a console in the active look and feel (dark/light). */
object ConsoleTheme {

    private val DARK_BG = Color(0x28, 0x28, 0x28)
    private val LIGHT_BG = Color(0xf0, 0xf4, 0xff)  // fallback if UIManager key unavailable

    val background: Color
        get() = if (isDarkLaf()) DARK_BG else (UIManager.getColor("Panel.background") ?: LIGHT_BG)

    val ansiColors: IAnsiColors
        get() = if (isDarkLaf()) DefaultAnsiColors else LightAnsiColors

    /** Detects dark LAF by luminance of Panel.background — works with any LAF, no FlatLaf API dependency. */
    private fun isDarkLaf(): Boolean {
        val bg = UIManager.getColor("Panel.background") ?: return true
        val luminance = (0.299 * bg.red + 0.587 * bg.green + 0.114 * bg.blue) / 255.0
        return luminance < 0.5
    }
}

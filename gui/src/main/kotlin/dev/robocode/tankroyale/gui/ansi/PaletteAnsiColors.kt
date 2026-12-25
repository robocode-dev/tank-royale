package dev.robocode.tankroyale.gui.ansi

import dev.robocode.tankroyale.gui.console.BotConsoleRules
import java.awt.Color

/** ANSI colors from a palette in the file shared with the web client. */
class PaletteAnsiColors(palette: BotConsoleRules.AnsiPalette) : IAnsiColors {
    private val colors = palette.colors.map { Color.decode(it) }

    override val black = colors[0]
    override val red = colors[1]
    override val green = colors[2]
    override val yellow = colors[3]
    override val blue = colors[4]
    override val magenta = colors[5]
    override val cyan = colors[6]
    override val white = colors[7]

    override val brightBlack = colors[8]
    override val brightRed = colors[9]
    override val brightGreen = colors[10]
    override val brightYellow = colors[11]
    override val brightBlue = colors[12]
    override val brightMagenta = colors[13]
    override val brightCyan = colors[14]
    override val brightWhite = colors[15]

    override val default: Color = Color.decode(palette.default)
}

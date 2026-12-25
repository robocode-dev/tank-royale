package dev.robocode.tankroyale.gui.ansi

import dev.robocode.tankroyale.gui.console.BotConsoleRules

/**
 * Default ANSI colors, for a dark console.
 */
object DefaultAnsiColors : IAnsiColors by PaletteAnsiColors(BotConsoleRules.darkAnsiPalette)

package dev.robocode.tankroyale.gui.ansi

import dev.robocode.tankroyale.gui.console.BotConsoleRules

/**
 * ANSI colors tuned for a light-background console.
 *
 * All colors — including "bright" variants — are darkened enough to provide
 * sufficient contrast against a white/off-white background (WCAG AA ≥ 4.5:1).
 */
object LightAnsiColors : IAnsiColors by PaletteAnsiColors(BotConsoleRules.lightAnsiPalette)

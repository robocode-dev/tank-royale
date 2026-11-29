package dev.robocode.tankroyale.look

import com.formdev.flatlaf.FlatLaf
import java.awt.Color

/**
 * The colours Tank Royale's windows use to say how something stands, the same in every window: green for good news,
 * red for a failure or a warning, yellow for waiting and orange for stopping. Each can be read on both the light and
 * the dark theme, so it is looked up when a line is drawn, after a change of theme too. Red marks both a failure and a
 * warning; a failure also says the word, so a warning never looks like something that went wrong.
 */
object StatusColors {
    /** Green: something succeeded, is ready or is in use. */
    fun good(): Color = if (FlatLaf.isLafDark()) Color(0x6FCF73) else Color(0x1B7F2A)

    /** Red: something failed, or the person must take care, such as before other people's code runs. */
    fun bad(): Color = if (FlatLaf.isLafDark()) Color(0xFF7B72) else Color(0xB3261E)

    /** Green when [good], red otherwise. */
    fun of(good: Boolean): Color = if (good) good() else bad()

    /** Yellow: something waits or is paused. */
    fun waiting(): Color = if (FlatLaf.isLafDark()) Color(0xE6C35C) else Color(0x8A6D00)

    /** Orange: something is stopping. */
    fun stopping(): Color = if (FlatLaf.isLafDark()) Color(0xF0A060) else Color(0xA14A00)
}

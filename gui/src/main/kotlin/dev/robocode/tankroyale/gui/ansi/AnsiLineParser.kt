package dev.robocode.tankroyale.gui.ansi

import dev.robocode.tankroyale.gui.ansi.esc_code.CommandCode
import java.awt.Color

/** A color of ANSI text, which depends on the palette of the active theme unless the text gives the color itself. */
sealed interface AnsiColor {

    fun resolve(palette: IAnsiColors): Color

    data object Default : AnsiColor {
        override fun resolve(palette: IAnsiColors) = palette.default
    }

    /** One of the 16 colors of the palette in their standard order. */
    data class Indexed(val index: Int) : AnsiColor {
        override fun resolve(palette: IAnsiColors) = AnsiColorIndex(palette).colors[index]
    }

    data class Rgb(val color: Color) : AnsiColor {
        override fun resolve(palette: IAnsiColors) = color
    }
}

/** @param background is `null` when the background of the console shows. */
data class TextStyle(
    val foreground: AnsiColor = AnsiColor.Default,
    val background: AnsiColor? = null,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderlined: Boolean = false,
)

data class StyledText(val text: String, val style: TextStyle = TextStyle())

/**
 * One line of ANSI text without the escape codes and the line break.
 * @param number is higher for a later line. A line keeps its number when more text is added to it.
 * @param isComplete is `false` while the line has no line break yet.
 */
class AnsiLine(val number: Long, val parts: List<StyledText>, val isComplete: Boolean) {

    val text = parts.joinToString("") { it.text }

    /** The number of characters, including the line break. */
    val size get() = text.length + if (isComplete) 1 else 0

    /** The parts between two positions in the text. */
    fun partsBetween(start: Int, end: Int): List<StyledText> {
        var offset = 0
        return parts.mapNotNull { part ->
            val from = (start - offset).coerceIn(0, part.text.length)
            val to = (end - offset).coerceIn(from, part.text.length)
            offset += part.text.length
            if (from < to) part.copy(text = part.text.substring(from, to)) else null
        }
    }

    fun withoutFirst(count: Int) = AnsiLine(number, partsBetween(count, text.length), isComplete)
}

/**
 * Splits ANSI text into styled lines. The text can come in pieces: a style and an unfinished line go on in the next piece,
 * as in a terminal. Codes that are not supported are ignored.
 * @param maxLineSize gives the largest size of a line, which loses its first characters when it is longer.
 */
class AnsiLineParser(private val maxLineSize: () -> Int = { Int.MAX_VALUE }) {

    private var style = TextStyle()
    private var number = 0L
    private val unfinished = ArrayList<StyledText>()

    /** Returns the lines that got text. The first one replaces the last line returned before when it has its number. */
    fun parse(ansiText: String): List<AnsiLine> {
        val lines = ArrayList<AnsiLine>()
        var position = 0
        ESCAPE_CODE.findAll(ansiText).forEach { code ->
            addText(ansiText.substring(position, code.range.first), lines)
            style = style.apply(code.groupValues[1].split(';').map { it.toIntOrNull() ?: 0 })
            position = code.range.last + 1
        }
        addText(ansiText.substring(position), lines)
        if (unfinished.isNotEmpty()) {
            val line = lineOf(isComplete = false)
            lines += line
            // A bot can write forever without a line break
            unfinished.clear()
            unfinished += line.parts
        }
        return lines
    }

    fun clear() {
        style = TextStyle()
        unfinished.clear()
        number++
    }

    private fun addText(text: String, lines: MutableList<AnsiLine>) {
        var start = 0
        while (true) {
            val end = text.indexOf('\n', start)
            if (end < 0) break
            addPart(text.substring(start, end))
            lines += lineOf(isComplete = true)
            number++
            unfinished.clear()
            start = end + 1
        }
        addPart(text.substring(start))
    }

    private fun lineOf(isComplete: Boolean): AnsiLine {
        val line = AnsiLine(number, unfinished.toList(), isComplete)
        val excess = line.size - maxLineSize()
        return if (excess > 0) line.withoutFirst(excess) else line
    }

    private fun addPart(text: String) {
        val shown = text.replace("\r", "") // of the line breaks on Windows
        if (shown.isEmpty()) return

        val last = unfinished.lastOrNull()
        if (last?.style == style) unfinished[unfinished.lastIndex] = last.copy(text = last.text + shown)
        else unfinished += StyledText(shown, style)
    }

    private fun TextStyle.apply(codes: List<Int>): TextStyle {
        val remaining = ArrayDeque(codes)
        var style = this
        while (remaining.isNotEmpty()) {
            style = style.apply(remaining.removeFirst(), remaining)
        }
        return style
    }

    private fun TextStyle.apply(code: Int, parameters: ArrayDeque<Int>): TextStyle = when (code) {
        CommandCode.RESET.commandCode -> TextStyle()
        CommandCode.BOLD.commandCode -> copy(isBold = true)
        CommandCode.FAINT.commandCode, CommandCode.NOT_BOLD.commandCode, CommandCode.NORMAL.commandCode -> copy(isBold = false)
        CommandCode.ITALIC.commandCode -> copy(isItalic = true)
        CommandCode.NOT_ITALIC.commandCode -> copy(isItalic = false)
        CommandCode.UNDERLINE.commandCode -> copy(isUnderlined = true)
        CommandCode.NOT_UNDERLINED.commandCode -> copy(isUnderlined = false)
        CommandCode.DEFAULT.commandCode -> copy(foreground = AnsiColor.Default)
        CommandCode.DEFAULT_BACKGROUND.commandCode -> copy(background = null)
        CommandCode.SET_FOREGROUND_COLOR.commandCode -> copy(foreground = extendedColor(parameters) ?: foreground)
        CommandCode.SET_BACKGROUND_COLOR.commandCode -> copy(background = extendedColor(parameters) ?: background)
        in 30..37 -> copy(foreground = AnsiColor.Indexed(code - 30))
        in 90..97 -> copy(foreground = AnsiColor.Indexed(code - 90 + 8))
        in 40..47 -> copy(background = AnsiColor.Indexed(code - 40))
        in 100..107 -> copy(background = AnsiColor.Indexed(code - 100 + 8))
        else -> this
    }

    /** Reads an 8-bit (5;n) or 24-bit (2;r;g;b) color. */
    private fun extendedColor(parameters: ArrayDeque<Int>): AnsiColor? {
        fun next() = (parameters.removeFirstOrNull() ?: 0).coerceIn(0, 255)
        return when (parameters.removeFirstOrNull()) {
            5 -> color8Bit(next())
            2 -> AnsiColor.Rgb(Color(next(), next(), next()))
            else -> null
        }
    }

    private fun color8Bit(code: Int): AnsiColor = when {
        code < 16 -> AnsiColor.Indexed(code)
        code < 232 -> (code - 16).let { AnsiColor.Rgb(Color(it / 36 * 0x33, it / 6 % 6 * 0x33, it % 6 * 0x33)) }
        else -> ((code - 232) * 10 + 13).let { AnsiColor.Rgb(Color(it, it, it)) }
    }

    private companion object {
        val ESCAPE_CODE = Regex("\u001b\\[([\\d;]*)m")
    }
}

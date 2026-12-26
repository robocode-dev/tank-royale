package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.ansi.AnsiLineParser
import dev.robocode.tankroyale.gui.ansi.AnsiTextBuilder
import dev.robocode.tankroyale.gui.settings.ConfigSettings

/** A console that shows ANSI text. */
open class ConsolePanel private constructor(internal val list: LogList, private val model: LogListModel) :
    BaseConsolePanel<String>(list) {

    constructor() : this(LogListModel(ConfigSettings.consoleMaxCharacters))

    private constructor(model: LogListModel) : this(LogList(model), model)

    private val parser = AnsiLineParser { model.maxCharacters }

    init {
        // Reading a setting reads a file, so it is not done each time text is shown.
        ConfigSettings.onSaved.on(this) { model.maxCharacters = ConfigSettings.consoleMaxCharacters }
    }

    override fun show(items: List<String>) = list.add(parser.parse(items.joinToString("")))

    override fun clear() {
        super.clear()
        parser.clear()
    }

    override fun close() {
        ConfigSettings.onSaved.off(this)
        super.close()
    }

    override fun textToCopy() = list.text()

    /** Adds text. A style the text does not reset goes on in the next text, unless that has a turn number. */
    fun append(text: String, turnNumber: Int? = null) {
        val ansi = AnsiTextBuilder()

        turnNumber?.let {
            ansi.reset().cyan().text(turnNumber).defaultColor().text(' ')
        }

        ansi.text(text)

        enqueue(ansi.build())
    }

    fun appendBanner(banner: String) {
        append(AnsiTextBuilder().reset().brightGreen().text(banner).defaultColor().newline().build())
    }

    fun appendInfo(info: String, turnNumber: Int? = null) {
        append(AnsiTextBuilder().brightGreen().text(info).defaultColor().newline().build(), turnNumber)
    }

    fun appendError(error: String, turnNumber: Int? = null) {
        append(AnsiTextBuilder().brightRed().text(error).defaultColor().newline().build(), turnNumber)
    }
}

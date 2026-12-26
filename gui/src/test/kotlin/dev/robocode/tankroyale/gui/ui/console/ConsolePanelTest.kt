package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.ansi.AnsiColor
import dev.robocode.tankroyale.gui.ansi.AnsiTextBuilder
import dev.robocode.tankroyale.gui.ansi.StyledText
import dev.robocode.tankroyale.gui.ansi.TextStyle
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import io.kotest.core.Tag
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import javax.swing.SwingUtilities

class ConsolePanelTest : StringSpec({
    tags(Tag("Unit"))
    "should preserve double backslashes in text" {
        val consolePanel = ConsolePanel()
        val textWithBackslashes = "\\\\_\\\\_\\\\/ _ \\\\| __)/ _ \\\\/ __// _ \\\\| _ \\\\__|"

        var documentText = ""
        SwingUtilities.invokeAndWait {
            consolePanel.append(textWithBackslashes)
            consolePanel.flush()
            documentText = consolePanel.textToCopy()
        }

        documentText shouldContain "\\\\_\\\\_\\\\"
        documentText shouldContain "\\\\/ _ \\\\"
    }

    "should not unescape escape sequences in runtime text" {
        val consolePanel = ConsolePanel()
        val textWithLiteralEscapes = "Path: C:\\\\temp\\\\file.txt"

        var documentText = ""
        SwingUtilities.invokeAndWait {
            consolePanel.append(textWithLiteralEscapes)
            consolePanel.flush()
            documentText = consolePanel.textToCopy()
        }

        documentText shouldContain "C:\\\\temp\\\\file.txt"
    }

    "should handle ANSI colored text with backslashes" {
        val consolePanel = ConsolePanel()
        val ansiText = AnsiTextBuilder()
            .brightGreen()
            .text("Banner with \\\\ backslashes \\\\")
            .defaultColor()
            .build()

        var documentText = ""
        SwingUtilities.invokeAndWait {
            consolePanel.append(ansiText)
            consolePanel.flush()
            documentText = consolePanel.textToCopy()
        }

        documentText shouldContain "\\\\"
        documentText shouldContain "backslashes"
    }

    "should preserve server banner ASCII art format" {
        val consolePanel = ConsolePanel()
        val bannerLine = " ____ ___  ___  ___  ___  ___  ___  _____"
        val bannerLine2 = "\\\\_\\\\_\\\\/ _ \\\\| __)/ _ \\\\/ __// _ \\\\| _ \\\\__|"

        var documentText = ""
        SwingUtilities.invokeAndWait {
            consolePanel.append(bannerLine + "\n")
            consolePanel.append(bannerLine2)
            consolePanel.flush()
            documentText = consolePanel.textToCopy()
        }

        documentText shouldContain "\\\\_\\\\_\\\\"
        documentText shouldNotContain "\\_\\_\\/ _ \\"
    }

    "should enforce max character limit" {
        val consolePanel = ConsolePanel()
        val originalLimit = ConfigSettings.consoleMaxCharacters
        ConfigSettings.consoleMaxCharacters = 100

        var documentLength = 0
        try {
            SwingUtilities.invokeAndWait {
                consolePanel.append("a".repeat(150))
                consolePanel.flush()
                documentLength = consolePanel.textToCopy().length
            }
        } finally {
            ConfigSettings.consoleMaxCharacters = originalLimit
        }

        documentLength shouldBe 100
    }

    "should batch multiple appends" {
        val consolePanel = ConsolePanel()

        // All appends and the pre-flush read happen atomically on the EDT,
        // so the timer cannot fire in between and spoil the "still empty" assertion.
        var documentTextBeforeFlush = ""
        var documentTextAfterFlush = ""
        SwingUtilities.invokeAndWait {
            consolePanel.append("1")
            consolePanel.append("2")
            consolePanel.append("3")
            documentTextBeforeFlush = consolePanel.textToCopy()
            consolePanel.flush()
            documentTextAfterFlush = consolePanel.textToCopy()
        }

        documentTextBeforeFlush shouldBe ""
        documentTextAfterFlush shouldContain "123"
    }

    "should not color text by what an earlier turn left unfinished" {
        SwingUtilities.invokeAndWait {
            val consolePanel = ConsolePanel()
            consolePanel.append("\u001b[31mred\n", 1)
            consolePanel.append("plain", 2)
            consolePanel.flush()

            val lastRow = consolePanel.list.model.run { getElementAt(size - 1) }
            lastRow.parts.last() shouldBe StyledText(" plain")
        }
    }

    "should go on in the same color when text without a turn comes in pieces" {
        SwingUtilities.invokeAndWait {
            val consolePanel = ConsolePanel()
            consolePanel.append("\u001b[31mred\n")
            consolePanel.append("also red")
            consolePanel.flush()

            consolePanel.list.model.getElementAt(1).parts shouldBe
                listOf(StyledText("also red", TextStyle(AnsiColor.Indexed(1))))
        }
    }

    "should start over when it is cleared" {
        SwingUtilities.invokeAndWait {
            val consolePanel = ConsolePanel()
            consolePanel.append("\u001b[31munfinished")
            consolePanel.flush()
            consolePanel.clear()
            consolePanel.append("new")
            consolePanel.flush()

            consolePanel.list.model.size shouldBe 1
            consolePanel.list.model.getElementAt(0).parts shouldBe listOf(StyledText("new"))
        }
    }
})

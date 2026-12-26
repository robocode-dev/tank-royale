package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.gui.ansi.AnsiLineParser
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import java.awt.Point
import java.awt.event.ActionEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.lang.reflect.InvocationTargetException
import javax.swing.JViewport
import javax.swing.KeyStroke
import javax.swing.SwingUtilities

class LogListTest : FunSpec({

    test("a long line goes on in the next row, broken between words").config(tags = setOf(Tag("Unit"))) {
        onEdt {
            val log = Log(columns = 20)
            log.add("the quick brown fox jumps over\n" + "x".repeat(45) + "\n")

            log.rows() shouldContainExactly
                listOf("the quick brown fox ", "jumps over", "x".repeat(20), "x".repeat(20), "x".repeat(5))
            log.list.text() shouldBe "the quick brown fox jumps over\n" + "x".repeat(45) + "\n"

            log.resize(columns = 60)
            log.rows() shouldContainExactly listOf("the quick brown fox jumps over", "x".repeat(45))
        }
    }

    test("empty lines are kept, and more text can be added to the last line").config(tags = setOf(Tag("Unit"))) {
        onEdt {
            val log = Log()
            log.add("a\n\nb")
            log.add("c")

            log.rows() shouldContainExactly listOf("a", "", "bc")
            log.list.text() shouldBe "a\n\nbc"
        }
    }

    test("what is read stays at the top when the window gets narrower and wider").config(tags = setOf(Tag("Unit"))) {
        onEdt {
            val log = Log(columns = 40)
            log.add((1..100).joinToString("") { "$it: some words that take more than one row of the log\n" })
            log.scrollTo(100)
            val top = log.topRow().entry.number

            for (columns in 39 downTo 20) log.resize(columns)
            log.topRow().entry.number shouldBe top
            for (columns in 20..60) log.resize(columns)
            log.topRow().entry.number shouldBe top
        }
    }

    test("text is marked with the mouse across rows and lines").config(tags = setOf(Tag("Unit"))) {
        onEdt {
            val log = Log(columns = 20)
            log.add("the quick brown fox jumps over\nthe lazy dog\n")

            log.drag(4 to 0, 3 to 2)
            log.list.markedText() shouldBe "quick brown fox jumps over\nthe"
            log.drag(3 to 2, 4 to 0) // backwards
            log.list.markedText() shouldBe "quick brown fox jumps over\nthe"

            log.press(5 to 2, clicks = 2)
            log.list.markedText() shouldBe "lazy"
            log.press(2 to 1, clicks = 3)
            log.list.markedText() shouldBe "the quick brown fox jumps over"
            log.press(2 to 1)
            log.list.markedText() shouldBe null
        }
    }

    test("marked text stays marked and in view while text arrives").config(tags = setOf(Tag("Unit"))) {
        onEdt {
            val log = Log()
            log.add((1..50).joinToString("") { "line $it\n" })
            val last = log.rows().lastIndex
            log.drag(0 to last, 4 to last)
            val y = log.viewport.viewPosition.y

            log.add((51..90).joinToString("") { "line $it\n" })
            log.viewport.viewPosition.y shouldBe y
            log.list.markedText() shouldBe "line"

            log.key(KeyEvent.VK_END)
            log.add("the end")
            log.isAtBottom() shouldBe true
        }
    }

    test("GBC-002: Positive: what is read stays in view while text arrives").config(tags = setOf(Tag("GBC-002"))) {
        onEdt {
            val log = Log(maxCharacters = 1000)
            log.add((100..199).joinToString("") { "line $it\n" }) // 9 characters each
            log.isAtBottom() shouldBe true
            log.key(KeyEvent.VK_PAGE_UP)
            val top = log.topRow().toString()

            repeat(20) { log.add("line ${200 + it}\n") }
            log.topRow().toString() shouldBe top

            log.scrollTo(log.rows().size)
            log.add("line 300\n")
            log.isAtBottom() shouldBe true
        }
    }

    test("GBC-003: Positive: only the newest text is kept").config(tags = setOf(Tag("GBC-003"))) {
        onEdt {
            val log = Log(maxCharacters = 100)
            repeat(500) { log.add("line $it\n") }

            log.list.text().length shouldBeLessThanOrEqual 100
            log.rows().size shouldBeGreaterThan 9
            log.rows().last() shouldBe "line 499"
        }
    }

    test("GBC-003: Negative: nothing is removed below the limit").config(tags = setOf(Tag("GBC-003"))) {
        onEdt {
            val log = Log(maxCharacters = 100)
            log.add("x".repeat(9).plus("\n").repeat(10))

            log.rows() shouldHaveSize 10
        }
    }
})

/** A log in a view of 10 rows, with positions given as column and row. */
private class Log(columns: Int = 40, maxCharacters: Int = 100_000) {
    private val parser = AnsiLineParser { maxCharacters }
    val list = LogList(LogListModel(maxCharacters))
    val viewport = JViewport().apply {
        view = list
        addChangeListener { list.onViewChanged() }
    }
    private val columnWidth = list.getFontMetrics(list.font).charWidth(' ')

    init {
        resize(columns)
    }

    fun resize(columns: Int) {
        viewport.setSize(columns * columnWidth + 6, 10 * list.fixedCellHeight)
        viewport.doLayout()
    }

    fun add(text: String) {
        list.add(parser.parse(text))
        viewport.doLayout()
    }

    fun rows() = (0 until list.model.size).map { list.model.getElementAt(it).toString() }
    fun topRow(): LogRow = list.model.getElementAt(viewport.viewPosition.y / list.fixedCellHeight)
    fun isAtBottom() = viewport.viewRect.run { y + height } == list.height

    fun scrollTo(row: Int) {
        viewport.viewPosition = Point(0, (row * list.fixedCellHeight).coerceAtMost(list.height - viewport.height))
    }

    fun drag(from: Pair<Int, Int>, to: Pair<Int, Int>) {
        press(from)
        send(MouseEvent.MOUSE_DRAGGED, to, 1)
        send(MouseEvent.MOUSE_RELEASED, to, 1)
    }

    fun press(at: Pair<Int, Int>, clicks: Int = 1) = send(MouseEvent.MOUSE_PRESSED, at, clicks)

    private fun send(id: Int, at: Pair<Int, Int>, clicks: Int) {
        val (column, row) = at
        val modifiers = if (id == MouseEvent.MOUSE_RELEASED) 0 else InputEvent.BUTTON1_DOWN_MASK
        val button = if (id == MouseEvent.MOUSE_DRAGGED) MouseEvent.NOBUTTON else MouseEvent.BUTTON1
        list.dispatchEvent(
            MouseEvent(list, id, 0, modifiers, 3 + column * columnWidth, row * list.fixedCellHeight + 2, clicks, false, button)
        )
    }

    fun key(code: Int) = list.getActionForKeyStroke(KeyStroke.getKeyStroke(code, 0))
        .actionPerformed(ActionEvent(list, ActionEvent.ACTION_PERFORMED, null))
}

private fun onEdt(block: () -> Unit) =
    try {
        SwingUtilities.invokeAndWait(block)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

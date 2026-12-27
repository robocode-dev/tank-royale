package dev.robocode.tankroyale.gui.ansi

import io.kotest.assertions.withClue
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.Color
import java.io.File

private fun styledTextOf(part: JsonObject): StyledText {
    fun has(style: String) = part[style]?.jsonPrimitive?.boolean ?: false
    fun color(name: String) = part[name]?.jsonPrimitive?.let {
        if (it.isString) AnsiColor.Rgb(Color.decode(it.content)) else AnsiColor.Indexed(it.int)
    }
    val style = TextStyle(color("color") ?: AnsiColor.Default, color("background"), has("isBold"), has("isItalic"), has("isUnderlined"))
    return StyledText(part.getValue("text").jsonPrimitive.content, style)
}

class AnsiLineParserTest : FunSpec({

    val esc = "\u001b["
    fun partsOf(text: String) = AnsiLineParser().parse(text).single().parts

    test("GBC-004: Positive: foreground, background and reset are shown as given").config(tags = setOf(Tag("GBC-004"))) {
        partsOf("a${esc}31mb${esc}1;92;44mc${esc}39;49md${esc}0me") shouldContainExactly listOf(
            StyledText("a"),
            StyledText("b", TextStyle(AnsiColor.Indexed(1))),
            StyledText("c", TextStyle(AnsiColor.Indexed(10), AnsiColor.Indexed(4), isBold = true)),
            StyledText("d", TextStyle(isBold = true)),
            StyledText("e"),
        )
        partsOf("${esc}38;2;1;2;3ma${esc}48;5;196mb") shouldContainExactly listOf(
            StyledText("a", TextStyle(AnsiColor.Rgb(Color(1, 2, 3)))),
            StyledText("b", TextStyle(AnsiColor.Rgb(Color(1, 2, 3)), AnsiColor.Rgb(Color(255, 0, 0)))),
        )
    }

    test("GBC-004: Positive: the examples shared with the web client are shown as given").config(tags = setOf(Tag("GBC-004"))) {
        val examples = Json.parseToJsonElement(File("../lib/look/src/test/resources/terminal-text.json").readText()).jsonArray
        examples.size shouldBeGreaterThan 5
        for (example in examples.map { it.jsonObject }) {
            val text = example.getValue("text").jsonPrimitive.content
            withClue(text) {
                AnsiLineParser().parse(text).map { it.parts } shouldContainExactly
                    example.getValue("lines").jsonArray.map { line -> line.jsonArray.map { styledTextOf(it.jsonObject) } }
            }
        }
    }

    test("GBC-004: Positive: text after a reset has the default color of the theme").config(tags = setOf(Tag("GBC-004"))) {
        val lines = AnsiLineParser().parse("${esc}1m${esc}32mTank Royale${esc}0m\nServer")

        lines.last().parts.single().style shouldBe TextStyle()
        TextStyle().foreground.resolve(DefaultAnsiColors) shouldBe DefaultAnsiColors.default
    }

    test("GBC-004: Negative: codes that are not supported change nothing and are not shown").config(tags = setOf(Tag("GBC-004"))) {
        partsOf("${esc}31ma${esc}5mb${esc}999mc") shouldContainExactly
            listOf(StyledText("abc", TextStyle(AnsiColor.Indexed(1))))
    }

    test("an unfinished line and its style go on in the next piece").config(tags = setOf(Tag("Unit"))) {
        val parser = AnsiLineParser()
        val first = parser.parse("one\r\n${esc}31mtw")
        val second = parser.parse("o\nthree")

        first.map { it.text to it.isComplete } shouldContainExactly listOf("one" to true, "tw" to false)
        second.map { it.text to it.isComplete } shouldContainExactly listOf("two" to true, "three" to false)
        second.first().number shouldBe first.last().number
        second.last().parts.single().style shouldBe TextStyle(AnsiColor.Indexed(1))
    }

    test("GBC-003: Positive: a line that never ends is limited").config(tags = setOf(Tag("GBC-003"))) {
        val parser = AnsiLineParser { 10 }
        repeat(100) { parser.parse("abc$it,") }

        parser.parse("end").single().text shouldBe "98,abc99,end".takeLast(10)
    }
})

package dev.robocode.tankroyale.gui.ui.console

import dev.robocode.tankroyale.client.model.BotState
import dev.robocode.tankroyale.client.model.BulletState
import dev.robocode.tankroyale.client.model.Event
import dev.robocode.tankroyale.client.model.Participant
import dev.robocode.tankroyale.client.model.ScannedBotEvent
import dev.robocode.tankroyale.client.model.TickEvent
import dev.robocode.tankroyale.gui.client.ClientEvents
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.awt.Container
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.event.ActionEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.lang.reflect.InvocationTargetException
import javax.swing.JFrame
import javax.swing.JViewport
import javax.swing.KeyStroke
import javax.swing.SwingUtilities

class BotEventsPanelTest : FunSpec({

    test("GBC-009: Positive: each event is one line with its most important values").config(tags = setOf(Tag("GBC-009"))) {
        onEdt {
            val panel = panel()
            panel.receive(tick(7, scan(7)))

            panel.eventLines() shouldContainExactly listOf(
                "▸ 7    TickEvent            round 1 · bullets in flight 1",
                "▸ 7    ScannedBotEvent      2 (unknown) · energy 87.7 · x 10 · y 20.3",
            )
        }
    }

    test("GBC-009: Negative: events of other bots are not shown").config(tags = setOf(Tag("GBC-009"))) {
        onEdt {
            val panel = panel()
            panel.receive(tick(7, ScannedBotEvent(7, 2, BOT_ID, 1.0, 1.0, 1.0, 1.0, 1.0)))

            panel.eventLines() shouldHaveSize 1
        }
    }

    test("GBC-010: Positive: a click or the arrow keys open and close an event").config(tags = setOf(Tag("GBC-010"))) {
        onEdt {
            val panel = panel()
            panel.receive(tick(7, scan(7)))
            val closed = panel.lines()
            val tickLine = closed.indexOfFirst { "TickEvent" in it }

            panel.click(tickLine)
            panel.lines().subList(tickLine, tickLine + 12) shouldContainExactly listOf(
                "▾ 7    TickEvent            round 1 · bullets in flight 1",
                "       turnNumber: 7",
                "       roundNumber: 1",
                "       bulletStates: ",
                "         bulletState: ",
                "           bulletId: 5",
                "           power: 1.0",
                "           x: 1.0",
                "           y: 2.0",
                "           direction: 3.0",
                "           color: null",
                closed.last(),
            )
            panel.click(tickLine)
            panel.lines() shouldContainExactly closed

            panel.list.selectedIndex = closed.lastIndex
            panel.press(KeyEvent.VK_RIGHT)
            panel.lines().drop(closed.size) shouldContainExactly listOf(
                "       turnNumber: 7",
                "       scannedBotId: 2 (unknown)",
                "       energy: 87.65",
                "       x: 10.0",
                "       y: 20.25",
                "       direction: 30.0",
                "       speed: 4.0",
            )
            // Also from one of the fields
            panel.list.selectedIndex = panel.lines().lastIndex
            panel.press(KeyEvent.VK_LEFT)
            panel.lines() shouldContainExactly closed
            panel.list.selectedIndex shouldBe closed.lastIndex
        }
    }

    test("GBC-010: Negative: a click on a field or below the last line changes nothing").config(tags = setOf(Tag("GBC-010"))) {
        onEdt {
            val panel = panel()
            panel.receive(tick(7))
            panel.click(panel.lines().lastIndex)
            val opened = panel.lines()

            panel.click(opened.lastIndex)
            panel.clickAt(y = (opened.size + 2) * panel.list.fixedCellHeight)

            panel.lines() shouldContainExactly opened
        }
    }

    test("GBC-011: Positive: an opened event stays open and in view while events arrive").config(tags = setOf(Tag("GBC-011"))) {
        onEdt {
            val panel = panel()
            (1..60).forEach { panel.receive(tick(it, scan(it))) }
            val opened = panel.lines().lastIndex
            panel.click(opened)
            val y = panel.viewY()
            val lines = panel.lines()

            (61..120).forEach { panel.receive(tick(it, scan(it))) }

            panel.lines().take(lines.size) shouldContainExactly lines
            panel.viewY() shouldBe y
        }
    }

    test("GBC-011: Positive: what is read stays in view when the oldest events are dropped").config(tags = setOf(Tag("GBC-011"))) {
        onEdt {
            val list = BotEventList(BotEventListModel(maxSize = 100))
            val viewport = JViewport().apply {
                view = list
                addChangeListener { list.onViewChanged() }
                setSize(400, 200)
                doLayout()
            }
            fun add(turns: IntRange) = list.add(turns.map { BotEventEntry.Banner("line $it") })
            fun firstLineInView() = list.model.getElementAt(list.locationToIndex(viewport.viewPosition)).toString()
            add(1..100)
            viewport.viewPosition = Point(0, 50 * list.fixedCellHeight)
            firstLineInView() shouldBe "line 51"

            add(101..130)

            list.model.size shouldBe 100
            firstLineInView() shouldBe "line 51"
        }
    }

    test("GBC-011: Positive: a chosen event stays in view, also the newest, until End is pressed").config(tags = setOf(Tag("GBC-011"))) {
        onEdt {
            val panel = panel()
            (1..60).forEach { panel.receive(tick(it)) }
            val up = KeyEvent.VK_UP
            for (keys in listOf(listOf(up), listOf(up, KeyEvent.VK_LEFT), listOf(up, KeyEvent.VK_RIGHT, KeyEvent.VK_LEFT), listOf(up, up, KeyEvent.VK_DOWN))) {
                keys.forEach { panel.press(it) }
                val chosen = panel.list.selectedIndex
                chosen shouldBe panel.lines().lastIndex
                val y = panel.viewY()

                (61..90).forEach { panel.receive(tick(it)) }
                panel.viewY() shouldBe y
                // Moving down to the last line in view scrolls the list, but is still choosing
                repeat(5) { panel.press(KeyEvent.VK_DOWN) }
                panel.list.selectedIndex shouldBe chosen + 5
                val scrolledY = panel.viewY()
                panel.receive(tick(91))
                panel.viewY() shouldBe scrolledY

                panel.press(KeyEvent.VK_END)
                panel.receive(tick(92))
                panel.isAtBottom() shouldBe true
            }
        }
    }

    // Swing corrects the scroll position itself only in a window, so this needs one. It is never shown.
    test("GBC-010: Positive: an event longer than the window is in view when it is closed from its last field")
        .config(tags = setOf(Tag("GBC-010")), enabled = !GraphicsEnvironment.isHeadless()) {
            onEdt {
                val panel = panel()
                val frame = JFrame().apply { add(panel); pack(); setSize(500, 300); validate() }
                try {
                    val bullets = (1..5).map { BulletState(it, BOT_ID, 1.0, 1.0, 2.0, 3.0) }.toSet()
                    (1..60).forEach { panel.receive(TickEvent(it, 1, setOf(botState(BOT_ID)), bullets, emptySet())) }
                    panel.press(KeyEvent.VK_UP)
                    val headline = panel.list.selectedIndex
                    panel.press(KeyEvent.VK_RIGHT)
                    while (panel.list.selectedIndex < panel.lines().lastIndex) panel.press(KeyEvent.VK_DOWN)

                    panel.press(KeyEvent.VK_LEFT)

                    panel.list.selectedIndex shouldBe headline
                    val line = panel.list.getCellBounds(headline, headline).apply { width = 1 }
                    (panel.list.parent as JViewport).viewRect.contains(line) shouldBe true
                } finally {
                    frame.dispose()
                }
            }
        }

    test("GBC-011: Positive: a chosen event stays in view when the window is enlarged").config(tags = setOf(Tag("GBC-011"))) {
        onEdt {
            val panel = panel()
            (1..60).forEach { panel.receive(tick(it)) }
            panel.press(KeyEvent.VK_UP)
            panel.setSize(500, 500)
            layOut(panel)
            val y = panel.viewY()

            (61..120).forEach { panel.receive(tick(it)) }
            panel.viewY() shouldBe y

            panel.scrollTo(panel.list.height)
            panel.receive(tick(121))
            panel.isAtBottom() shouldBe true
        }
    }

    test("GBC-011: Negative: the newest event is followed only at the bottom of the list").config(tags = setOf(Tag("GBC-011"))) {
        onEdt {
            val panel = panel()
            (1..60).forEach { panel.receive(tick(it)) }
            panel.isAtBottom() shouldBe true

            panel.scrollTo(100)
            panel.receive(tick(61))
            panel.viewY() shouldBe 100

            panel.scrollTo(panel.list.height)
            (62..90).forEach { panel.receive(tick(it)) }
            panel.isAtBottom() shouldBe true
        }
    }

    test("GBC-012: Positive: all fields are copied from opened and closed events").config(tags = setOf(Tag("GBC-012"))) {
        onEdt {
            val panel = panel()
            panel.receive(tick(7, scan(7)))
            val copied = panel.textToCopy()

            copied shouldContain """
                |7${" "}
                |  TickEvent:
                |    turnNumber: 7
                |    roundNumber: 1
                |    bulletStates:${" "}
                |      bulletState:${" "}
                |        bulletId: 5
                |        power: 1.0
                |        x: 1.0
                |        y: 2.0
                |        direction: 3.0
                |        color: null
                |7${" "}
                |  ScannedBotEvent:
                |    turnNumber: 7
                |    scannedBotId: 2 (unknown)
                |    energy: 87.65
                |    x: 10.0
                |    y: 20.25
                |    direction: 30.0
                |    speed: 4.0
                |""".trimMargin()

            panel.click(panel.lines().lastIndex)
            panel.textToCopy() shouldBe copied
        }
    }

    test("GBC-012: Negative: cleared events are not copied").config(tags = setOf(Tag("GBC-012"))) {
        onEdt {
            val panel = panel()
            panel.receive(tick(7))
            panel.clear()

            panel.textToCopy() shouldBe ""
            panel.receive(tick(8))
            panel.textToCopy().lines().first() shouldBe "8 "
        }
    }

    test("a closed panel no longer listens to the battle").config(tags = setOf(Tag("Unit"))) {
        onEdt {
            val panel = panel()
            panel.close()
            panel.receive(tick(7))

            panel.list.model.size shouldBe 0
        }
    }

    test("a long battle keeps a limited number of events").config(tags = setOf(Tag("Unit"))) {
        val model = BotEventListModel(maxSize = 10)
        (1..50).forEach { model.add(listOf(BotEventEntry.Banner("$it"), BotEventEntry.Banner("$it"))) }

        model.size shouldBe 10
        model.getElementAt(0).toString() shouldBe "46"
    }
})

private const val BOT_ID = 1

private fun onEdt(block: () -> Unit) =
    try {
        SwingUtilities.invokeAndWait(block)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }

private fun panel() = BotEventsPanel(Participant(BOT_ID, "session", "Bot", "1.0", listOf("me"), countryCodes = emptyList()))
    .apply {
        setSize(500, 300)
        layOut(this)
        flush() // the banner of the first round
    }

private fun layOut(container: Container) {
    container.doLayout()
    container.components.filterIsInstance<Container>().forEach(::layOut)
}

private fun BotEventsPanel.receive(tick: TickEvent) {
    ClientEvents.onTickEvent(tick)
    flush()
    layOut(this)
}

private fun BotEventsPanel.lines() = (0 until list.model.size).map { list.model.getElementAt(it).toString() }
private fun BotEventsPanel.eventLines() = lines().filter { it.startsWith("▸") || it.startsWith("▾") }

private fun BotEventsPanel.viewY() = (list.parent as JViewport).viewPosition.y
private fun BotEventsPanel.isAtBottom() = (list.parent as JViewport).viewRect.run { y + height } == list.height
private fun BotEventsPanel.scrollTo(y: Int) {
    val viewport = list.parent as JViewport
    viewport.viewPosition = Point(0, y.coerceAtMost(list.height - viewport.height))
}

private fun BotEventsPanel.click(line: Int) = clickAt(list.getCellBounds(line, line).y + 1)

private fun BotEventsPanel.clickAt(y: Int) {
    for ((id, modifiers) in listOf(
        MouseEvent.MOUSE_PRESSED to InputEvent.BUTTON1_DOWN_MASK,
        MouseEvent.MOUSE_RELEASED to 0,
        MouseEvent.MOUSE_CLICKED to 0,
    )) {
        list.dispatchEvent(MouseEvent(list, id, 0, modifiers, 40, y, 1, false, MouseEvent.BUTTON1))
    }
    layOut(this)
}

private fun BotEventsPanel.press(keyCode: Int) {
    list.getActionForKeyStroke(KeyStroke.getKeyStroke(keyCode, 0))
        .actionPerformed(ActionEvent(list, ActionEvent.ACTION_PERFORMED, null))
    layOut(this)
}

private fun tick(turn: Int, vararg events: Event) = TickEvent(
    turn, 1, setOf(botState(BOT_ID), botState(2)), setOf(BulletState(5, BOT_ID, 1.0, 1.0, 2.0, 3.0)), events.toSet()
)

private fun scan(turn: Int) = ScannedBotEvent(turn, BOT_ID, 2, 87.65, 10.0, 20.25, 30.0, 4.0)

private fun botState(id: Int) = BotState(
    isDroid = false, id = id, sessionId = "session$id", energy = 100.0, x = 1.0, y = 2.0, direction = 3.0,
    gunDirection = 4.0, radarDirection = 5.0, radarSweep = 6.0, speed = 7.0, turnRate = 8.0, gunTurnRate = 9.0,
    radarTurnRate = 10.0, gunHeat = 11.0, enemyCount = 1,
)

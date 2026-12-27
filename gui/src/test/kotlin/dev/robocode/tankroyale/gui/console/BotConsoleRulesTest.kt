package dev.robocode.tankroyale.gui.console

import dev.robocode.tankroyale.client.model.BotDeathEvent
import dev.robocode.tankroyale.client.model.BotHitWallEvent
import dev.robocode.tankroyale.client.model.BotState
import dev.robocode.tankroyale.client.model.BulletFiredEvent
import dev.robocode.tankroyale.client.model.BulletHitBotEvent
import dev.robocode.tankroyale.client.model.BulletState
import dev.robocode.tankroyale.client.model.Event
import dev.robocode.tankroyale.client.model.Message
import dev.robocode.tankroyale.client.model.MessageConstants
import dev.robocode.tankroyale.client.model.ScannedBotEvent
import dev.robocode.tankroyale.client.model.TickEvent
import io.kotest.assertions.withClue
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

class BotConsoleRulesTest : FunSpec({

    fun eventsFor(botId: Int, tickEvent: TickEvent) = BotConsoleRules.eventsFor(botId, tickEvent) { "Bot$it 1.0" }

    test("GBC-005: Positive: only the events of the current turn are shown").config(tags = setOf(Tag("GBC-005"))) {
        val tick = tick(events = setOf(BotHitWallEvent(TURN - 1, 1), BotHitWallEvent(TURN, 1)))

        eventsFor(1, tick).map { it.name to it.turnNumber } shouldContainExactly
                listOf("TickEvent" to TURN, "BotHitWallEvent" to TURN)
    }

    test("GBC-009: Positive: an event is named as the bot sees it and has all its fields").config(tags = setOf(Tag("GBC-009"))) {
        val tick = tick(events = setOf(BulletHitBotEvent(TURN, 1, bullet(7, ownerId = 2), 4.0, 96.0)))

        val hitByBullet = eventsFor(1, tick).last()
        hitByBullet.name shouldBe "HitByBulletEvent"
        hitByBullet.summary shouldBe "bullet from 2 (Bot2 1.0) · power 1 · damage 4 · energy 96"
        hitByBullet.fields shouldContainExactly listOf(
            BotConsoleField(
                "bullet", fields = listOf(
                    BotConsoleField("bulletId", "7"),
                    BotConsoleField("ownerId", "2 (Bot2 1.0)"),
                    BotConsoleField("power", "1.0"),
                    BotConsoleField("x", "10.5"),
                    BotConsoleField("y", "20.0"),
                    BotConsoleField("direction", "90.0"),
                    BotConsoleField("color", null),
                )
            ),
            BotConsoleField("damage", "4.0"),
            BotConsoleField("energy", "96.0"),
        )
        val hitBot = eventsFor(2, tick).last()
        hitBot.name shouldBe "BulletHitBotEvent"
        hitBot.summary shouldBe "1 (Bot1 1.0) · power 1 · damage 4 · energy 96" // its own id is left out
    }

    test("GBC-009: Negative: events that do not concern the bot are left out").config(tags = setOf(Tag("GBC-009"))) {
        val tick = tick(
            events = setOf(
                BotHitWallEvent(TURN, 2),
                BulletFiredEvent(TURN, bullet(7, ownerId = 2)),
                ScannedBotEvent(TURN, 2, 1, 100.0, 1.0, 2.0, 3.0, 4.0),
            )
        )

        eventsFor(1, tick).map { it.name } shouldContainExactly listOf("TickEvent")
    }

    test("GBC-009: Negative: a bot sees its own death and nothing afterwards").config(tags = setOf(Tag("GBC-009"))) {
        val survivor = setOf(botState(2))

        eventsFor(1, tick(survivor, events = setOf(BotDeathEvent(TURN, 1)))).map { it.name } shouldContainExactly
                listOf("TickEvent", "DeathEvent")
        eventsFor(1, tick(survivor)).shouldBeEmpty()
    }

    test("GBC-010: Positive: the bot's own bullets are grouped under bulletStates").config(tags = setOf(Tag("GBC-010"))) {
        val tick = tick(bullets = setOf(bullet(7, ownerId = 1), bullet(8, ownerId = 2), bullet(9, ownerId = 1)))

        val bulletStates = eventsFor(1, tick).single().fields.last()
        eventsFor(1, tick).single().summary shouldBe "round 3 · bullets in flight 2"
        bulletStates.name shouldBe "bulletStates"
        bulletStates.fields!!.map { it.name } shouldContainExactly listOf("bulletState", "bulletState")
        bulletStates.fields.map { it.fields!!.first().text } shouldContainExactly listOf("7", "9")
    }

    test("GBC-010: Negative: a bot without bullets has no bulletStates").config(tags = setOf(Tag("GBC-010"))) {
        val tick = tick(bullets = setOf(bullet(8, ownerId = 2)))

        eventsFor(1, tick).single().fields.map { it.name } shouldContainExactly listOf("roundNumber")
        eventsFor(1, tick).single().summary shouldBe "round 3"
    }

    test("GBC-009: Positive: the examples shared with the web client are shown as given").config(tags = setOf(Tag("GBC-009"))) {
        val examples = Json.parseToJsonElement(File("../lib/look/src/test/resources/bot-events.json").readText()).jsonArray
        examples.size shouldBeGreaterThan 8
        for (example in examples.map { it.jsonObject }) withClue(example["about"]) {
            val botId = example.getValue("botId").jsonPrimitive.int
            val tick = MessageConstants.json.decodeFromJsonElement(Message.serializer(), example.getValue("tick")) as TickEvent
            val events = eventsFor(botId, tick)
            val expected = example.getValue("events").jsonArray.map { it.jsonObject }

            events.map { it.name to it.summary } shouldContainExactly
                    expected.map { it.getValue("name").jsonPrimitive.content to it.getValue("summary").jsonPrimitive.content }
            events.zip(expected).forEach { (event, wanted) ->
                wanted["fields"]?.let { event.fields shouldContainExactly fieldsIn(it.jsonArray) }
            }
            example["properties"]?.jsonObject?.let { properties ->
                BotConsoleRules.propertyNames shouldContainExactly properties.keys.toList()
                BotConsoleRules.propertyValues(tick, tick.botStates.first { it.id == botId }) shouldContainExactly
                        properties.values.map { it.jsonPrimitive.contentOrNull }
            }
        }
    }

    test("every property has its value, and a value that is not set stays empty").config(tags = setOf(Tag("Unit"))) {
        val state = botState(1)
        val values = BotConsoleRules.propertyNames.zip(BotConsoleRules.propertyValues(tick(), state)).toMap()

        // The bot state sets everything but the scan color.
        values.filterValues { it == null }.keys shouldBe setOf("scan color")
        values["round"] shouldBe "3"
        values["turn"] shouldBe "$TURN"
        values["energy"] shouldBe "100.0"
        values["graph. debugging"] shouldBe "false"
    }
})

private const val TURN = 42

/** Each field is a list with its name and its value, which is a text or a list of fields. */
private fun fieldsIn(fields: JsonArray): List<BotConsoleField> = fields.map { field ->
    val (name, value) = field.jsonArray
    if (value is JsonArray) BotConsoleField(name.jsonPrimitive.content, fields = fieldsIn(value))
    else BotConsoleField(name.jsonPrimitive.content, value.jsonPrimitive.contentOrNull)
}

private fun tick(
    bots: Set<BotState> = setOf(botState(1), botState(2)),
    bullets: Set<BulletState> = emptySet(),
    events: Set<Event> = emptySet(),
) = TickEvent(TURN, 3, bots, bullets, events)

private fun bullet(id: Int, ownerId: Int) = BulletState(id, ownerId, 1.0, 10.5, 20.0, 90.0)

private fun botState(id: Int) = BotState(
    isDroid = false, id = id, sessionId = "session$id", energy = 100.0, x = 1.0, y = 2.0, direction = 3.0,
    gunDirection = 4.0, radarDirection = 5.0, radarSweep = 6.0, speed = 7.0, turnRate = 8.0, gunTurnRate = 9.0,
    radarTurnRate = 10.0, gunHeat = 11.0, enemyCount = 1, bodyColor = "#000001", turretColor = "#000002",
    radarColor = "#000003", bulletColor = "#000004", tracksColor = "#000005", gunColor = "#000006",
    stdOut = "out", stdErr = "err",
)

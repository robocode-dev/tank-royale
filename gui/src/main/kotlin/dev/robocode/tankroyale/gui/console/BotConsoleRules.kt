package dev.robocode.tankroyale.gui.console

import dev.robocode.tankroyale.client.model.BotDeathEvent
import dev.robocode.tankroyale.client.model.BotState
import dev.robocode.tankroyale.client.model.Event
import dev.robocode.tankroyale.client.model.MessageConstants
import dev.robocode.tankroyale.client.model.TickEvent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import kotlin.math.floor

/**
 * One event as a bot sees it: its name seen from that bot, its most important values on one line, and its fields in the
 * order they are shown.
 */
data class BotConsoleEvent(val turnNumber: Int, val name: String, val summary: String, val fields: List<BotConsoleField>) {

    /** The turn number, which every event has, and the [fields]. */
    val allFields get() = listOf(BotConsoleField("turnNumber", turnNumber.toString())) + fields
}

/** A field of an event. It holds either a text, where `null` means that the value is not set, or fields of its own. */
data class BotConsoleField(val name: String, val text: String? = null, val fields: List<BotConsoleField>? = null)

/**
 * What a bot's console contains, read once from the file `bot-console.json`, which the web client reads too, so the
 * rules are kept in one place. This class knows nothing about how the console looks.
 */
object BotConsoleRules {

    private const val FILE = "/bot-console.json"
    private const val TICK_EVENT = "TickEvent"
    private val PLACEHOLDER = Regex("\\{([^}]+)}")

    // Writes every field, also those that hold their default value.
    private val messageJson = Json(MessageConstants.json) { encodeDefaults = true }

    @Serializable
    private class Rules(
        val events: Map<String, EventRule>,
        val bots: Set<String>,
        val bullets: BulletRule,
        val properties: List<List<String>>,
        val ansi: Ansi,
    )

    /**
     * @param summary the parts of the line about the event, each with the path of a field in braces.
     * @param concerns the paths of the fields that name the bots the event concerns, or `null` when it concerns every bot.
     * @param name another name for the event, by the field that holds the id of the bot itself.
     */
    @Serializable
    private class EventRule(
        val concerns: List<String>? = null,
        val name: Map<String, String> = emptyMap(),
        val fields: List<String>,
        val summary: List<String>,
    )

    /** @param ownBulletsIn the lists of which only the bot's own bullets are shown, with the name of each entry. */
    @Serializable
    private class BulletRule(
        @SerialName("in") val fieldNames: Set<String>,
        val ownBulletsIn: Map<String, String>,
        val fields: List<String>,
    )

    @Serializable
    private class Ansi(val dark: AnsiPalette, val light: AnsiPalette)

    /** The 16 ANSI colors in their standard order, and the default color, as `#rrggbb`. */
    @Serializable
    class AnsiPalette(val default: String, val colors: List<String>)

    private val rules: Rules by lazy {
        val text = BotConsoleRules::class.java.getResource(FILE)?.readText() ?: error("Missing $FILE")
        Json { ignoreUnknownKeys = true }.decodeFromString<Rules>(text)
    }

    val darkAnsiPalette: AnsiPalette get() = rules.ansi.dark
    val lightAnsiPalette: AnsiPalette get() = rules.ansi.light

    /** The names of the bot properties in the order they are shown. */
    val propertyNames: List<String> by lazy { rules.properties.map { (name, _) -> name } }

    /** The values of the bot properties in the same order as [propertyNames]; `null` when a value is not set. */
    fun propertyValues(tickEvent: TickEvent, botState: BotState): List<String?> {
        // The debug graphics can be large and are no property.
        val values = messageJson.encodeToJsonElement(botState.copy(debugGraphics = null)).jsonObject +
                mapOf(
                    "roundNumber" to JsonPrimitive(tickEvent.roundNumber),
                    "turnNumber" to JsonPrimitive(tickEvent.turnNumber),
                )
        return rules.properties.map { (_, key) -> values[key].text() }
    }

    /**
     * The events of the turn that the bot with id [botId] sees, the turn itself first. There are none when the bot was
     * destroyed on an earlier turn.
     * @param botName gives the text to show for the id of another bot.
     */
    fun eventsFor(botId: Int, tickEvent: TickEvent, botName: (Int) -> String): List<BotConsoleEvent> {
        val isAlive = tickEvent.botStates.any { it.id == botId && it.energy >= 0 }
        val events = tickEvent.events.filter { it.turnNumber == tickEvent.turnNumber }
        if (!isAlive && events.none { it is BotDeathEvent && it.victimId == botId }) return emptyList()

        val reader = Reader(botId, botName)
        return listOfNotNull(reader.read(TICK_EVENT, tickEvent.turnNumber, tickFields(tickEvent))) +
                events.mapNotNull { event ->
                    val fields = messageJson.encodeToJsonElement(Event.serializer(), event).jsonObject
                    reader.read(fields.getValue("type").jsonPrimitive.content, event.turnNumber, fields)
                }
    }

    // Only the fields the rules can show, because a whole turn holds the state of every bot.
    private fun tickFields(tickEvent: TickEvent) = JsonObject(
        mapOf(
            "roundNumber" to JsonPrimitive(tickEvent.roundNumber),
            "bulletStates" to messageJson.encodeToJsonElement(tickEvent.bulletStates.toList()),
        )
    )

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull

    private class Reader(private val botId: Int, private val botName: (Int) -> String) {

        private val ownId = botId.toString()

        fun read(type: String, turnNumber: Int, values: JsonObject): BotConsoleEvent? {
            val rule = rules.events[type] ?: return null
            if (rule.concerns != null && rule.concerns.none { path -> valueAt(values, path).text() == ownId }) return null

            val name = rule.name.entries.firstOrNull { (field, _) -> values[field].text() == ownId }?.value ?: type
            val fields = fields(values, rule.fields)
            return BotConsoleEvent(turnNumber, name, summary(rule.summary, fields), fields)
        }

        /** The parts whose field is shown and set. */
        private fun summary(parts: List<String>, shownFields: List<BotConsoleField>): String =
            parts.mapNotNull { part ->
                val placeholder = PLACEHOLDER.find(part) ?: return@mapNotNull part
                summaryValue(placeholder.groupValues[1], shownFields)?.let { part.replaceRange(placeholder.range, it) }
            }.joinToString(" · ")

        private fun summaryValue(path: String, shownFields: List<BotConsoleField>): String? {
            val (parents, name) = path.split('.').let { it.dropLast(1) to it.last() }
            val siblings = parents.fold(shownFields) { fields, parent ->
                fields.firstOrNull { it.name == parent }?.fields ?: return null
            }
            val field = siblings.firstOrNull { it.name == name } ?: return null
            return field.fields?.size?.toString() ?: field.text?.let(::shorten)
        }

        /** Cuts decimals to one, and to none when the number is whole. */
        private fun shorten(text: String): String {
            val number = text.takeIf { '.' in it }?.toDoubleOrNull() ?: return text
            return if (number == floor(number)) "%.0f".format(Locale.ROOT, number) else "%.1f".format(Locale.ROOT, number)
        }

        private fun valueAt(values: JsonObject, path: String): JsonElement? =
            path.split('.').fold(values as JsonElement?) { value, key -> (value as? JsonObject)?.get(key) }

        private fun fields(values: JsonObject, names: List<String>): List<BotConsoleField> =
            names.mapNotNull { name -> field(name, values[name] ?: JsonNull) }

        private fun field(name: String, value: JsonElement): BotConsoleField? {
            val entryName = rules.bullets.ownBulletsIn[name]
            return when {
                name in rules.bots -> value.text()?.takeIf { it != ownId }
                    ?.let { BotConsoleField(name, "$it (${botName(it.toInt())})") }

                name in rules.bullets.fieldNames -> bullet(name, value.jsonObject)

                entryName != null -> (value as JsonArray).map { it.jsonObject }
                    .filter { it["ownerId"].text() == ownId }
                    .map { bullet(entryName, it) }
                    .takeIf { it.isNotEmpty() }
                    ?.let { BotConsoleField(name, fields = it) }

                else -> BotConsoleField(name, value.text())
            }
        }

        private fun bullet(name: String, values: JsonObject) =
            BotConsoleField(name, fields = fields(values, rules.bullets.fields))
    }
}

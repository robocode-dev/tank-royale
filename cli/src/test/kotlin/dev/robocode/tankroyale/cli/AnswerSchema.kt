package dev.robocode.tankroyale.cli

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Checks an answer against the schema the jar carries. It knows the parts of JSON Schema that schema uses: `type`,
 * `enum`, `required`, `properties`, `additionalProperties: false`, `items`, `anyOf` and `$ref` to `$defs`.
 */
object AnswerSchema {
    private val schema: JsonObject = Json.parseToJsonElement(
        AnswerSchema::class.java.getResourceAsStream("/battle-answer.schema.json")!!.bufferedReader().use { it.readText() },
    ).jsonObject

    /** What is wrong with [answer], each with the place it is at; empty when it follows the schema. */
    fun problems(answer: JsonElement): List<String> = mutableListOf<String>().also { check(answer, schema, "answer", it) }

    private fun check(value: JsonElement, rule: JsonObject, at: String, problems: MutableList<String>) {
        rule["\$ref"]?.let { ref ->
            val name = ref.jsonPrimitive.content.removePrefix("#/\$defs/")
            return check(value, schema.getValue("\$defs").jsonObject.getValue(name).jsonObject, at, problems)
        }
        rule["anyOf"]?.let { choices ->
            val tries = choices.jsonArray.map { choice -> mutableListOf<String>().also { check(value, choice.jsonObject, at, it) } }
            if (tries.none { it.isEmpty() }) problems += tries.minByOrNull { it.size }!!
            return
        }
        rule["type"]?.let { type ->
            val allowed = if (type is JsonArray) type.map { it.jsonPrimitive.content } else listOf(type.jsonPrimitive.content)
            if (allowed.none { isOfType(value, it) }) {
                problems += "$at is not ${allowed.joinToString(" or ")}: $value"
                return
            }
        }
        rule["enum"]?.let { if (value !in it.jsonArray) problems += "$at is none of ${it.jsonArray}: $value" }
        if (value is JsonObject) {
            val properties = rule["properties"]?.jsonObject.orEmpty()
            rule["required"]?.jsonArray?.map { it.jsonPrimitive.content }?.filter { it !in value }?.forEach { problems += "$at has no $it" }
            value.forEach { (key, member) ->
                val memberRule = properties[key]
                if (memberRule != null) check(member, memberRule.jsonObject, "$at.$key", problems)
                else if (rule["additionalProperties"]?.jsonPrimitive?.booleanOrNull == false) problems += "$at.$key is not in the schema"
            }
        }
        if (value is JsonArray) rule["items"]?.let { items -> value.forEachIndexed { index, item -> check(item, items.jsonObject, "$at[$index]", problems) } }
    }

    private fun isOfType(value: JsonElement, type: String): Boolean = when (type) {
        "null" -> value is JsonNull
        "object" -> value is JsonObject
        "array" -> value is JsonArray
        "string" -> value is JsonPrimitive && value.isString
        "boolean" -> value is JsonPrimitive && !value.isString && value.booleanOrNull != null
        "integer" -> value is JsonPrimitive && !value.isString && value.longOrNull != null
        "number" -> value is JsonPrimitive && !value.isString && value.doubleOrNull != null
        else -> false
    }
}

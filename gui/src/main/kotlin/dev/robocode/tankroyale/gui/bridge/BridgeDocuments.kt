package dev.robocode.tankroyale.gui.bridge

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** The bridge's version and compatibility, from `--version --json`. */
data class BridgeVersion(
    val version: String,
    val revision: String,
    val botApiVersion: String,
    val tankRoyaleMinimum: String,
    val tankRoyaleMajor: String,
    val javaMinimum: String,
)

/** One unique robot jar of an import. [status] is `imported`, `reused` or `failed`. */
data class BridgeJar(val path: String, val sha256: String, val status: String, val bots: List<String>, val error: String?)

/** What an import with `--json` reported. [outcome] is `success` or `failed-jars`. */
data class BridgeImport(val outcome: String, val botRoot: String, val sources: List<String>, val jars: List<BridgeJar>)

/** A failure the bridge reported with a stable [code], such as `missing-jdk`. */
data class BridgeError(val code: String, val message: String)

/** One document of the bridge's machine interface. */
sealed interface BridgeDocument {
    data class Version(val value: BridgeVersion) : BridgeDocument
    data class Import(val value: BridgeImport) : BridgeDocument
    data class Error(val value: BridgeError) : BridgeDocument
}

/**
 * Reads the documents of the bridge's machine interface. Format 1 may gain fields but never loses or redefines one,
 * so unknown fields are ignored; a document of another format, or one that is not what the bridge writes, is null.
 */
object BridgeDocuments {
    const val FORMAT = 1L

    fun read(text: String): BridgeDocument? {
        val root = try {
            Json.parseToJsonElement(text.trim()) as? JsonObject
        } catch (e: IllegalArgumentException) {
            null
        } ?: return null
        if ((root["format"] as? JsonPrimitive)?.longOrNull != FORMAT) return null
        return when (string(root["kind"])) {
            "version" -> version(root)?.let { BridgeDocument.Version(it) }
            "import" -> import(root)?.let { BridgeDocument.Import(it) }
            "error" -> (root["error"] as? JsonObject)?.let { error ->
                val code = string(error["code"]) ?: return null
                BridgeDocument.Error(BridgeError(code, string(error["message"]) ?: code))
            }
            else -> null
        }
    }

    private fun version(root: JsonObject): BridgeVersion? {
        val bridge = root["bridge"] as? JsonObject ?: return null
        val botApi = root["botApi"] as? JsonObject ?: return null
        val tankRoyale = root["tankRoyale"] as? JsonObject ?: return null
        val java = root["java"] as? JsonObject ?: return null
        return BridgeVersion(
            version = string(bridge["version"]) ?: return null,
            revision = string(bridge["revision"]) ?: "unrecorded",
            botApiVersion = string(botApi["version"]) ?: return null,
            tankRoyaleMinimum = string(tankRoyale["minimum"]) ?: return null,
            tankRoyaleMajor = string(tankRoyale["compatibleMajor"]) ?: return null,
            javaMinimum = string(java["minimum"]) ?: return null,
        )
    }

    private fun import(root: JsonObject): BridgeImport? {
        val jars = (root["jars"] as? JsonArray ?: return null).map { element ->
            val jar = element as? JsonObject ?: return null
            BridgeJar(
                path = string(jar["path"]) ?: return null,
                sha256 = string(jar["sha256"]) ?: "",
                status = string(jar["status"]) ?: return null,
                bots = (jar["bots"] as? JsonArray)?.mapNotNull { string(it) } ?: emptyList(),
                error = string(jar["error"]),
            )
        }
        return BridgeImport(
            outcome = string(root["outcome"]) ?: return null,
            botRoot = string(root["botRoot"]) ?: return null,
            sources = (root["sources"] as? JsonArray)?.mapNotNull { string(it) } ?: emptyList(),
            jars = jars,
        )
    }

    private fun string(element: JsonElement?): String? = (element as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    /**
     * Whether [bridge] runs with the Tank Royale [tankRoyaleVersion]: the same major version, and a minimum no later
     * than it. A version that cannot be read is not compatible.
     */
    fun compatible(bridge: BridgeVersion, tankRoyaleVersion: String): Boolean {
        val own = numbers(tankRoyaleVersion) ?: return false
        val minimum = numbers(bridge.tankRoyaleMinimum) ?: return false
        if (bridge.tankRoyaleMajor != own.first().toString()) return false
        for (i in 0 until maxOf(own.size, minimum.size)) {
            val a = own.getOrElse(i) { 0 }
            val b = minimum.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return true
    }

    /** Compares two versions number by number; a version that cannot be read sorts first. */
    fun compareVersions(a: String, b: String): Int {
        val x = numbers(a) ?: return if (numbers(b) == null) 0 else -1
        val y = numbers(b) ?: return 1
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    private fun numbers(version: String): List<Int>? =
        Regex("(\\d+(?:\\.\\d+)*)").find(version)?.groupValues?.get(1)?.split('.')?.map { it.toIntOrNull() ?: return null }
}

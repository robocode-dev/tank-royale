package dev.robocode.tankroyale.cli

import dev.robocode.tankroyale.common.util.UserDataDirectory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Where a running service is reached: its port on this computer, the key its requests need, and its process. */
internal data class ServiceAddress(val port: Int, val key: String, val pid: Long)

/** The folder the command line keeps its files in. The commands find the running service and the last battle here. */
internal class Home(val folder: Path) {
    private val serviceFile: Path = folder.resolve("service.json")
    val lockFile: Path = folder.resolve("service.lock")
    val logFile: Path = folder.resolve("service.log")
    private val lastBattleFile: Path = folder.resolve("last-battle.json")

    init {
        Files.createDirectories(folder)
    }

    /** The service the file names, or null when there is none or it cannot be read. It may no longer run. */
    fun service(): ServiceAddress? = read(serviceFile)?.let { json ->
        runCatching {
            ServiceAddress(json.getValue("port").jsonPrimitive.int, json.getValue("key").jsonPrimitive.content, json.getValue("pid").jsonPrimitive.long)
        }.getOrNull()
    }

    fun writeService(address: ServiceAddress) = write(serviceFile, buildJsonObject {
        put("port", address.port)
        put("key", address.key)
        put("pid", address.pid)
    })

    /** Removes the file of the service, but only when it still names [address]. */
    fun forgetService(address: ServiceAddress) {
        if (service() == address) Files.deleteIfExists(serviceFile)
    }

    /** The last battle that ended, as it was answered, or null when there is none. */
    fun lastBattle(): JsonObject? = read(lastBattleFile)

    fun writeLastBattle(battle: JsonObject) = write(lastBattleFile, battle)

    private fun read(file: Path): JsonObject? =
        runCatching { Json.parseToJsonElement(Files.readString(file)).jsonObject }.getOrNull()

    /** Writes the whole file or nothing, so a reader never sees half of it. */
    private fun write(file: Path, json: JsonObject) {
        val part = Files.createTempFile(folder, file.fileName.toString(), ".part")
        Files.writeString(part, json.toString())
        try {
            Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        /** Names another folder than the one in the player's Tank Royale folder. Tests use it to stay apart. */
        const val ENVIRONMENT_VARIABLE = "TANK_ROYALE_CLI_HOME"

        fun of(environment: (String) -> String?): Home =
            Home(environment(ENVIRONMENT_VARIABLE)?.takeIf { it.isNotBlank() }?.let { Path.of(it) } ?: UserDataDirectory.getSubdir("cli").toPath())
    }
}

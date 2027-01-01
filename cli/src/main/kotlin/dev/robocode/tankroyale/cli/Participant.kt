package dev.robocode.tankroyale.cli

import dev.robocode.tankroyale.botproject.TreeHash
import dev.robocode.tankroyale.botproject.ValidationRules
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.util.stream.Collectors

/** Input a command cannot act on. */
internal class BadInput(message: String) : Exception(message)

/** A bot or team folder that takes part in a battle, with what identifies the revision that ran. */
internal data class Participant(val name: String, val version: String, val folder: Path, val hash: String, val isTeam: Boolean) {
    companion object {
        /** Reads the bot or team in [folder]. A folder without a bot file is a bot named after the folder, as the booter sees it. */
        fun of(folder: Path): Participant {
            val absolute = folder.toAbsolutePath().normalize()
            if (!Files.isDirectory(absolute)) throw BadInput("$folder is not a folder.")
            val file = absolute.resolve("${absolute.fileName}.json")
            val json = if (Files.isRegularFile(file)) {
                runCatching { Json.parseToJsonElement(Files.readString(file)).jsonObject }
                    .getOrElse { throw BadInput("The bot file $file cannot be read as JSON.") }
            } else {
                null
            }
            fun text(key: String) = (json?.get(key) as? JsonPrimitive)?.contentOrNull
            return Participant(
                name = text("name") ?: absolute.fileName.toString(),
                version = text("version") ?: "0.0.1",
                folder = absolute,
                hash = hash(absolute),
                isTeam = json?.containsKey("teamMembers") == true,
            )
        }

        /**
         * The hash of the files in [folder], the way the Rumble hashes a bot. Files a build or a run leaves behind, such as
         * `bin` and `obj`, are left out, so a bot that has run is not taken for a changed bot.
         */
        fun hash(folder: Path): String {
            val rules = ValidationRules.current
            val files = Files.walk(folder).use { paths ->
                paths.filter { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) }.collect(Collectors.toList())
            }
                .map { folder.relativize(it).joinToString("/") to it }
                .filter { (path, _) ->
                    path.split('/').dropLast(1).none { it in rules.forbiddenDirectories } && rules.forbiddenSuffixes.none { path.endsWith(it) }
                }
                .associate { (path, file) -> path to Files.readAllBytes(file) }
            return TreeHash.of(files)
        }
    }
}

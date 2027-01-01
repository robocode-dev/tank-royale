package dev.robocode.tankroyale.cli

import dev.robocode.tankroyale.botproject.TreeHash
import dev.robocode.tankroyale.botproject.ValidationRules
import dev.robocode.tankroyale.common.util.TeamMemberMatch
import dev.robocode.tankroyale.common.util.TeamMembers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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
                hash = hash(absolute, (json?.get("teamMembers") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()),
                isTeam = json?.containsKey("teamMembers") == true,
            )
        }

        /**
         * The hash of the files in [folder], the way the Rumble hashes a bot, and for a team also of the files of its
         * members. Files a build or a run leaves behind, such as `bin` and `obj`, are left out, so a bot that has run is
         * not taken for a changed bot.
         */
        fun hash(folder: Path, teamMembers: List<String> = emptyList()): String {
            if (teamMembers.isEmpty()) return TreeHash.of(files(folder))
            // A team is what its members are, and they are in folders beside it. Each folder is hashed under its name.
            val members = teamMembers.mapNotNull { entry -> (TeamMembers.find(folder, entry, ::identity) as? TeamMemberMatch.Found)?.folder }.distinct()
            return TreeHash.of((listOf(folder) + members).flatMap { part -> files(part).map { (path, bytes) -> "${part.fileName}/$path" to bytes } }.toMap())
        }

        private fun files(folder: Path): Map<String, ByteArray> {
            val rules = ValidationRules.current
            return Files.walk(folder).use { paths ->
                paths.filter { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) }.collect(Collectors.toList())
            }
                .map { folder.relativize(it).joinToString("/") to it }
                .filter { (path, _) ->
                    path.split('/').dropLast(1).none { it in rules.forbiddenDirectories } && rules.forbiddenSuffixes.none { path.endsWith(it) }
                }
                .associate { (path, file) -> path to Files.readAllBytes(file) }
        }

        /** The name and version of the bot in [folder], which a team can name its member by. */
        private fun identity(folder: Path): Pair<String, String>? {
            val file = folder.resolve("${folder.fileName}.json")
            if (!Files.isRegularFile(file)) return null
            val json = runCatching { Json.parseToJsonElement(Files.readString(file)).jsonObject }.getOrNull() ?: return null
            val name = (json["name"] as? JsonPrimitive)?.contentOrNull ?: return null
            val version = (json["version"] as? JsonPrimitive)?.contentOrNull ?: return null
            return name to version
        }
    }
}

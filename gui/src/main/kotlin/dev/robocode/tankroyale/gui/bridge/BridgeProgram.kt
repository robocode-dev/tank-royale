package dev.robocode.tankroyale.gui.bridge

import dev.robocode.tankroyale.rumble.GitHubApi
import dev.robocode.tankroyale.rumble.ProgramDownload
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Where the bridge is, and whether it fits this version of Tank Royale. */
sealed interface BridgeStatus {
    /** The bridge at [jar] answered with [version] and runs with this Tank Royale. */
    data class Ready(val jar: Path, val version: BridgeVersion) : BridgeStatus

    /** Nothing is at [jar]. */
    data class Missing(val jar: Path) : BridgeStatus

    /** A bridge is at [jar], but it did not answer ([version] is null) or does not run with this Tank Royale. */
    data class Unusable(val jar: Path, val version: BridgeVersion?) : BridgeStatus
}

/** Why the bridge could not be planned for or fetched. Each comes with a plain message in [BridgeUnavailable]. */
enum class BridgeProblem { NO_RELEASE, NO_FILE, NO_HASH, TOO_BIG, RATE_LIMITED, OFFLINE, BAD_ANSWER, DOWNLOAD_FAILED, HASH_MISMATCH, INCOMPATIBLE, NOT_WRITABLE }

data class BridgeUnavailable(val problem: BridgeProblem, val message: String)

/** What fetching the bridge would involve, so the screen can ask the person first and show the size. */
sealed interface BridgePlan {
    /** The installed bridge is the latest release. */
    data class Current(val status: BridgeStatus.Ready) : BridgePlan

    /** Releases newer than the installed bridge, newest first; the first that runs with this Tank Royale is kept. */
    data class Needed(val candidates: List<BridgeCandidate>) : BridgePlan {
        init { require(candidates.isNotEmpty()) }

        /** The newest release, which the person is asked about. */
        val newest: BridgeCandidate get() = candidates.first()
    }

    data class Unavailable(val reason: BridgeUnavailable) : BridgePlan
}

/** The release [version] holds [fileName] of [size] bytes with the SHA-256 [sha256], at [url]. */
data class BridgeCandidate(val version: String, val fileName: String, val size: Long, val sha256: String, val url: String)

/** How fetching ended. Only [Fetched] leaves anything at the bridge's place. */
sealed interface BridgeFetch {
    data class Fetched(val status: BridgeStatus.Ready) : BridgeFetch
    data class Failed(val reason: BridgeUnavailable) : BridgeFetch
}

/** Asks a bridge jar for its version document. Returns null when it does not answer as the bridge. */
fun interface BridgeVersionAsking {
    fun ask(jar: Path): BridgeVersion?
}

/**
 * Finds, plans the fetching of, and fetches the Robocode API bridge for this Tank Royale [tankRoyaleVersion]. The
 * bridge is kept at `<userData>/bridge/robocode-api-bridge.jar`.
 *
 * It reads the bridge's published releases newer than the installed bridge, newest first, and keeps the newest that runs
 * with this Tank Royale, taking only the one file `robocode-api-bridge-<version>.jar` of a release. The file is
 * downloaded under a temporary name, compared with the size and SHA-256 that GitHub reports for it, asked for its
 * version and compatibility, and only then moved into place. A bridge whose minimum Tank Royale is later than
 * this one, or whose compatible major version differs, is refused. Any failure leaves no file and never touches an
 * earlier good copy. The hash protects against a broken or changed file, not against a release that has been taken over.
 */
class BridgeProgram(
    private val userData: Path,
    val tankRoyaleVersion: String,
    private val api: GitHubApi,
    private val download: ProgramDownload,
    private val asking: BridgeVersionAsking,
    private val sizeCeiling: Long = SIZE_CEILING,
) {
    /** Where the bridge is kept. */
    val jar: Path = userData.resolve(FOLDER).resolve(FILE)

    /** Looks, and changes nothing. It runs the installed bridge to ask its version, so a screen calls it off its event thread. */
    fun look(): BridgeStatus {
        if (!Files.isRegularFile(jar)) return BridgeStatus.Missing(jar)
        val version = asking.ask(jar)
        return if (version != null && BridgeDocuments.compatible(version, tankRoyaleVersion)) BridgeStatus.Ready(jar, version)
        else BridgeStatus.Unusable(jar, version)
    }

    /**
     * What fetching would involve: the bridge's published releases newer than the installed bridge, newest first, each
     * with its file, size and SHA-256. Which of them runs with this Tank Royale is only known by asking the file, so
     * [fetch] tries them in that order. Nothing is downloaded or written; GitHub is asked.
     */
    fun plan(): BridgePlan {
        val status = look()
        val answer = try {
            api.get("/repos/$REPOSITORY/releases?per_page=$RELEASES_ASKED", null)
        } catch (e: IOException) {
            return unavailable(BridgeProblem.OFFLINE, "GitHub could not be reached, so the Robocode API bridge could not be looked up.")
        } catch (e: RuntimeException) {
            return unavailable(BridgeProblem.OFFLINE, "GitHub could not be asked about the Robocode API bridge.")
        }
        when (answer.status) {
            200 -> Unit
            404 -> return unavailable(BridgeProblem.NO_RELEASE, "The Robocode API bridge has no published release yet.")
            403, 429 -> return unavailable(BridgeProblem.RATE_LIMITED, "GitHub refused the request (HTTP ${answer.status}), most often because of its limit on requests. Try again later.")
            in 500..599 -> return unavailable(BridgeProblem.OFFLINE, "GitHub is not answering properly right now (HTTP ${answer.status}). Try again later.")
            else -> return unavailable(BridgeProblem.BAD_ANSWER, "GitHub gave an unexpected answer (HTTP ${answer.status}) about the bridge's releases.")
        }
        val releases = try {
            Json.parseToJsonElement(answer.body) as? JsonArray
        } catch (e: IllegalArgumentException) {
            null
        } ?: return unavailable(BridgeProblem.BAD_ANSWER, "GitHub's answer about the bridge's releases could not be understood.")
        val installed = (status as? BridgeStatus.Ready)?.version?.version
        val candidates = releases.mapNotNull { it as? JsonObject }
            .filter { (it["draft"] as? JsonPrimitive)?.contentOrNull != "true" && (it["prerelease"] as? JsonPrimitive)?.contentOrNull != "true" }
            .mapNotNull { release -> candidate(release) }
            .filter { installed == null || BridgeDocuments.compareVersions(it.version, installed) > 0 }
            .sortedWith { a, b -> BridgeDocuments.compareVersions(b.version, a.version) }
            .take(MAX_TRIED)
        if (candidates.isEmpty()) {
            if (status is BridgeStatus.Ready) return BridgePlan.Current(status)
            return unavailable(BridgeProblem.NO_RELEASE, "The Robocode API bridge has no published release with a file that can be checked.")
        }
        return BridgePlan.Needed(candidates)
    }

    /** The bridge file of [release], or null when the release has no readable version, file, hash or size within the limit. */
    private fun candidate(release: JsonObject): BridgeCandidate? {
        val version = text(release["tag_name"])?.removePrefix("v")?.takeIf { VERSION.matches(it) } ?: return null
        val fileName = "robocode-api-bridge-$version.jar"
        val asset = (release["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.firstOrNull { text(it["name"]) == fileName } ?: return null
        val digest = text(asset["digest"]) ?: return null
        val sha256 = digest.removePrefix("sha256:").takeIf { digest.startsWith("sha256:") && SHA256.matches(it) } ?: return null
        val size = (asset["size"] as? JsonPrimitive)?.longOrNull?.takeIf { it in 1..sizeCeiling } ?: return null
        return BridgeCandidate(version, fileName, size, sha256, "https://github.com/$REPOSITORY/releases/download/v$version/$fileName")
    }

    /**
     * Fetches the newest of [plan]'s releases that runs with this Tank Royale. The person was asked first. A release
     * that needs a later or another major Tank Royale is left for the next older one; any other failure stops. Runs
     * off the event thread.
     */
    fun fetch(plan: BridgePlan.Needed): BridgeFetch {
        val refused = mutableListOf<String>()
        for (candidate in plan.candidates) {
            val result = fetchOne(candidate)
            if (result is BridgeFetch.Failed && result.reason.problem == BridgeProblem.INCOMPATIBLE) {
                refused += candidate.version
                continue
            }
            return result
        }
        return failed(BridgeProblem.INCOMPATIBLE, "None of the bridge releases ${refused.joinToString(", ")} runs with Tank Royale $tankRoyaleVersion, so the installed bridge was kept.")
    }

    private fun fetchOne(plan: BridgeCandidate): BridgeFetch {
        val folder = jar.parent
        try {
            Files.createDirectories(folder)
        } catch (e: IOException) {
            return failed(BridgeProblem.NOT_WRITABLE, "The folder $folder cannot be written, so the bridge cannot be kept there.")
        }
        // A download cut off when the program ended leaves its partial file; it is never a bridge, so it goes.
        Files.newDirectoryStream(folder, "robocode-api-bridge-*.part").use { stale -> stale.forEach { runCatching { Files.deleteIfExists(it) } } }
        val partial = try {
            Files.createTempFile(folder, "robocode-api-bridge-", ".part")
        } catch (e: IOException) {
            return failed(BridgeProblem.NOT_WRITABLE, "The folder $folder cannot be written, so the bridge cannot be kept there.")
        }
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var written = 0L
            try {
                download.open(plan.url).use { input ->
                    Files.newOutputStream(partial).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            written += read
                            if (written > plan.size) return failed(BridgeProblem.DOWNLOAD_FAILED, "${plan.fileName} was larger than GitHub reported, so it was not kept.")
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                    }
                }
            } catch (e: IOException) {
                return failed(BridgeProblem.DOWNLOAD_FAILED, "${plan.fileName} could not be downloaded: ${e.message ?: e.javaClass.simpleName}")
            }
            if (written != plan.size) return failed(BridgeProblem.DOWNLOAD_FAILED, "${plan.fileName} was not downloaded completely, so it was not kept.")
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            if (hex != plan.sha256.lowercase()) return failed(BridgeProblem.HASH_MISMATCH, "${plan.fileName} does not match the SHA-256 GitHub reports, so it was not kept.")
            val version = asking.ask(partial)
            if (version == null || version.version != plan.version) {
                return failed(BridgeProblem.BAD_ANSWER, "${plan.fileName} did not answer as the Robocode API bridge ${plan.version}, so it was not kept.")
            }
            if (!BridgeDocuments.compatible(version, tankRoyaleVersion)) {
                return failed(BridgeProblem.INCOMPATIBLE, "The Robocode API bridge ${version.version} needs Tank Royale ${version.tankRoyaleMinimum} or a newer ${version.tankRoyaleMajor}.x release, and this is Tank Royale $tankRoyaleVersion.")
            }
            try {
                Files.move(partial, jar, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (e: AtomicMoveNotSupportedException) {
                try {
                    Files.move(partial, jar, StandardCopyOption.REPLACE_EXISTING)
                } catch (e: IOException) {
                    return failed(BridgeProblem.NOT_WRITABLE, "The bridge could not be put in place at $jar. Close anything that uses it and try again.")
                }
            } catch (e: IOException) {
                return failed(BridgeProblem.NOT_WRITABLE, "The bridge could not be put in place at $jar. Close anything that uses it and try again.")
            }
            return BridgeFetch.Fetched(BridgeStatus.Ready(jar, version))
        } finally {
            Files.deleteIfExists(partial)
        }
    }

    private fun unavailable(problem: BridgeProblem, message: String) = BridgePlan.Unavailable(BridgeUnavailable(problem, message))

    private fun failed(problem: BridgeProblem, message: String) = BridgeFetch.Failed(BridgeUnavailable(problem, message))

    private fun text(element: kotlinx.serialization.json.JsonElement?): String? = (element as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    companion object {
        const val REPOSITORY = "robocode-dev/robocode-api-bridge"
        const val RELEASES = "https://github.com/$REPOSITORY/releases/download/"
        private const val FOLDER = "bridge"
        private const val FILE = "robocode-api-bridge.jar"
        private const val SIZE_CEILING = 100L * 1024 * 1024
        private const val RELEASES_ASKED = 30
        private const val MAX_TRIED = 5
        private val VERSION = Regex("\\d+\\.\\d+\\.\\d+")
        private val SHA256 = Regex("[0-9a-fA-F]{64}")
    }
}

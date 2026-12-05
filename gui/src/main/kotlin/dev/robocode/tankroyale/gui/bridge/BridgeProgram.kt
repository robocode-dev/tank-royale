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

    /** The release [version] holds [fileName] of [size] bytes with the SHA-256 [sha256], at [url]. */
    data class Needed(val version: String, val fileName: String, val size: Long, val sha256: String, val url: String) : BridgePlan

    data class Unavailable(val reason: BridgeUnavailable) : BridgePlan
}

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
 * It reads the latest release of the bridge's repository and the one file `robocode-api-bridge-<version>.jar` on it.
 * The file is downloaded under a temporary name, compared with the size and SHA-256 that GitHub reports for it, asked
 * for its version and compatibility, and only then moved into place. A bridge whose minimum Tank Royale is later than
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

    /** What fetching the latest release would involve. Nothing is downloaded or written; GitHub is asked. */
    fun plan(): BridgePlan {
        val status = look()
        val answer = try {
            api.get("/repos/$REPOSITORY/releases/latest", null)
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
            else -> return unavailable(BridgeProblem.BAD_ANSWER, "GitHub gave an unexpected answer (HTTP ${answer.status}) about the bridge's latest release.")
        }
        val release = try {
            Json.parseToJsonElement(answer.body) as? JsonObject
        } catch (e: IllegalArgumentException) {
            null
        } ?: return unavailable(BridgeProblem.BAD_ANSWER, "GitHub's answer about the bridge's latest release could not be understood.")
        val version = text(release["tag_name"])?.removePrefix("v")?.takeIf { VERSION.matches(it) }
            ?: return unavailable(BridgeProblem.BAD_ANSWER, "The bridge's latest release has no version tag that can be read.")
        if (status is BridgeStatus.Ready && status.version.version == version) return BridgePlan.Current(status)
        val fileName = "robocode-api-bridge-$version.jar"
        val asset = (release["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.firstOrNull { text(it["name"]) == fileName }
            ?: return unavailable(BridgeProblem.NO_FILE, "The bridge's release v$version holds no $fileName.")
        val digest = text(asset["digest"])
        val sha256 = digest?.removePrefix("sha256:")?.takeIf { digest.startsWith("sha256:") && SHA256.matches(it) }
            ?: return unavailable(BridgeProblem.NO_HASH, "GitHub reports no SHA-256 for $fileName, so it cannot be checked and is not fetched.")
        val size = (asset["size"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 }
            ?: return unavailable(BridgeProblem.BAD_ANSWER, "GitHub reports no size for $fileName.")
        if (size > sizeCeiling) return unavailable(BridgeProblem.TOO_BIG, "$fileName is larger than a bridge can be, so it is not fetched.")
        return BridgePlan.Needed(version, fileName, size, sha256, "https://github.com/$REPOSITORY/releases/download/v$version/$fileName")
    }

    /** Fetches what [plan] names. The person was asked first. Runs off the event thread. */
    fun fetch(plan: BridgePlan.Needed): BridgeFetch {
        val folder = jar.parent
        try {
            Files.createDirectories(folder)
        } catch (e: IOException) {
            return failed(BridgeProblem.NOT_WRITABLE, "The folder $folder cannot be written, so the bridge cannot be kept there.")
        }
        val partial = Files.createTempFile(folder, "robocode-api-bridge-", ".part")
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
                Files.move(partial, jar, StandardCopyOption.REPLACE_EXISTING)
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
        private val VERSION = Regex("\\d+\\.\\d+\\.\\d+")
        private val SHA256 = Regex("[0-9a-fA-F]{64}")
    }
}

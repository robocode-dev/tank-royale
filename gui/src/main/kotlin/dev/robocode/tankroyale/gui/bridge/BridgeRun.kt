package dev.robocode.tankroyale.gui.bridge

import dev.robocode.tankroyale.rumble.BotFolderSetting
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * The Java the bridge runs with: the one generated bots start with, from `JAVA_HOME` when it is set and otherwise
 * `java` on the path. The bridge needs a full JDK and says so with the code `missing-jdk` when this one is not.
 */
object BridgeJava {
    fun executable(environment: Map<String, String> = System.getenv(), windows: Boolean = isWindows()): String {
        val home = environment["JAVA_HOME"]?.takeIf { it.isNotBlank() } ?: return "java"
        return Path.of(home, "bin", if (windows) "java.exe" else "java").toString()
    }

    private fun isWindows() = System.getProperty("os.name").lowercase(Locale.ROOT).contains("win")
}

/** What running the bridge gave: its exit code, its one JSON document (null when it wrote none) and its progress text. */
data class BridgeRunResult(val exitCode: Int, val document: BridgeDocument?, val progress: String)

/** Starts the bridge. Tests use a fake; the program uses [ProcessBridgeRunner]. */
fun interface BridgeRunner {
    fun run(arguments: List<String>): BridgeRunResult
}

/** Runs `java -jar <bridge> <arguments> --json` and reads its document from standard output and progress from standard error. */
class ProcessBridgeRunner(private val jar: Path, private val java: String = BridgeJava.executable(), private val timeoutMinutes: Long = 60) : BridgeRunner {
    override fun run(arguments: List<String>): BridgeRunResult {
        val process = try {
            ProcessBuilder(listOf(java, "-jar", jar.toString()) + arguments + "--json").start()
        } catch (e: IOException) {
            return BridgeRunResult(-1, BridgeDocument.Error(BridgeError("no-java", "Java could not be started ($java): ${e.message}")), "")
        }
        process.outputStream.close()
        val progress = StringBuilder()
        val reader = Thread { runCatching { process.errorStream.bufferedReader().forEachLine { synchronized(progress) { if (progress.length < 1_000_000) progress.appendLine(it) } } } }
        reader.isDaemon = true
        reader.start()
        // Standard output is read on a thread of its own too, so the timeout below holds even when the bridge hangs.
        val output = StringBuilder()
        val outputReader = Thread { runCatching { output.append(process.inputStream.bufferedReader(StandardCharsets.UTF_8).readText()) } }
        outputReader.isDaemon = true
        outputReader.start()
        if (!process.waitFor(timeoutMinutes, TimeUnit.MINUTES)) {
            process.descendants().forEach { it.destroyForcibly() }
            process.destroyForcibly()
            return BridgeRunResult(-1, BridgeDocument.Error(BridgeError("timeout", "The bridge did not finish within $timeoutMinutes minutes.")), synchronized(progress) { progress.toString() })
        }
        outputReader.join(5000)
        reader.join(5000)
        return BridgeRunResult(process.exitValue(), BridgeDocuments.read(output.toString()), synchronized(progress) { progress.toString() })
    }
}

/** Asks a bridge jar for its version document with [BridgeRunner]. */
class RunnerVersionAsking(private val runner: (Path) -> BridgeRunner) : BridgeVersionAsking {
    override fun ask(jar: Path): BridgeVersion? {
        val result = runner(jar).run(listOf("--version"))
        return (result.document as? BridgeDocument.Version)?.value?.takeIf { result.exitCode == 0 }
    }
}

/** Imports Classic Robocode robots through the bridge into the program's own bot root. */
object ClassicRobotsImport {
    /** The bot root the program imports into, under the user's data folder. */
    fun botRoot(userData: Path): Path = userData.resolve("classic-robots")

    /** The arguments that import [source] into [botRoot]. */
    fun arguments(source: Path, botRoot: Path): List<String> = listOf(source.toString(), "--output", botRoot.toString())

    /**
     * The arguments that import [botRoot]'s remembered sources again. After a bridge update this replaces the shared
     * runtime libraries in `lib`, which every bot loads from the folder above it, and regenerates the bots' own files where
     * the new bridge needs it; learned data is kept.
     */
    fun refreshArguments(botRoot: Path): List<String> = listOf("--output", botRoot.toString())

    /** Whether robots were imported into [botRoot] before, so a bridge update should import them again. */
    fun imported(botRoot: Path): Boolean = java.nio.file.Files.isRegularFile(botRoot.resolve(".bridge-state.properties"))

    /**
     * The bot directories with [botRoot] among them and enabled, so the imported robots can be chosen for a battle.
     * An existing entry for the same folder is enabled in place; nothing else changes.
     */
    fun withBotRoot(folders: List<BotFolderSetting>, botRoot: String): List<BotFolderSetting> {
        val same = { folder: BotFolderSetting -> normalized(folder.path) == normalized(botRoot) }
        return if (folders.any(same)) folders.map { if (same(it)) it.copy(enabled = true) else it }
        else folders + BotFolderSetting(botRoot, true)
    }

    private fun normalized(path: String) = path.replace('\\', '/').trimEnd('/').lowercase(Locale.ROOT)

    /** The message key for a bridge error [code]; codes this program does not know share one key. */
    fun messageKey(code: String): String = when (code) {
        "missing-jdk", "source-required", "no-robot-jars", "output-busy", "damaged-package", "invalid-arguments", "no-java", "timeout" -> "bridge.error.$code"
        else -> "bridge.error.failed"
    }
}

/**
 * The address of the bridge's problem form, prefilled with what the person would otherwise copy by hand. The person
 * reviews and edits everything in the browser before submitting. Only the robot jar's file name is given, never a
 * path, and no log is put in the address, which keeps it short and private.
 */
object BridgeProblemForm {
    const val BASE = "https://github.com/${BridgeProgram.REPOSITORY}/issues/new?template=bridge_problem.yml"
    private const val MAX_SUMMARY = 1500

    fun address(
        bridgeVersion: String?,
        tankRoyaleVersion: String,
        javaVersion: String,
        os: String,
        jar: BridgeJar?,
        summary: String,
    ): String {
        val fields = linkedMapOf(
            "bridge-version" to (bridgeVersion ?: "not installed"),
            "tank-royale" to tankRoyaleVersion,
            "java" to javaVersion,
            "os" to os,
        )
        if (jar != null) {
            val name = jar.path.substringAfterLast('/').substringAfterLast('\\')
            fields["robot"] = if (jar.sha256.isBlank()) name else "$name (SHA-256 ${jar.sha256})"
        }
        fields["command"] = "Imported from the Tank Royale desktop program.\n" + summary.take(MAX_SUMMARY)
        return BASE + fields.entries.joinToString("") { (key, value) -> "&$key=" + URLEncoder.encode(value, StandardCharsets.UTF_8) }
    }

    /** A short import summary without paths: each jar's file name, status and error, with paths in errors masked. */
    fun summary(import: BridgeImport): String = import.jars.joinToString("\n") { jar ->
        val name = jar.path.substringAfterLast('/').substringAfterLast('\\')
        "$name: ${jar.status}" + (jar.error?.let { " (${withoutPaths(it)})" } ?: "")
    }

    /**
     * [text] with every folder of an absolute Windows, UNC or Unix path replaced by `<path>`, keeping only the final
     * name, so no folder or account name leaves the computer. Folder names may hold spaces, so a path runs to the last
     * separator on its line; masking a little too much is preferred to leaking a folder name.
     */
    fun withoutPaths(text: String): String = text
        .replace(Regex("""(?:[A-Za-z]:|\\\\[^\\/\r\n]+)[\\/](?:[^\\/\r\n]*[\\/])*"""), "<path>\\\\")
        .replace(Regex("""(?<![\w.<>])/(?:[^/\r\n]*/)+"""), "<path>/")
}

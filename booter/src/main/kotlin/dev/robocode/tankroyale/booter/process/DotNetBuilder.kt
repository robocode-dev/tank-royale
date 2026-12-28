package dev.robocode.tankroyale.booter.process

import dev.robocode.tankroyale.booter.util.Log
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/** Builds a .NET bot the way its boot template runs it, so that starting it afterwards finds it built. */
internal object DotNetBuilder {

    private const val TIMEOUT_MINUTES = 3L

    /** Builds the bot in [botDir]. If that fails, the output of the build is logged and `false` is returned. */
    fun build(botDir: Path): Boolean =
        build(botDir, listOf("dotnet", "build", "-c", "Release", "-nodeReuse:false"))

    internal fun build(botDir: Path, command: List<String>): Boolean {
        // The output goes to a file, because reading it through a pipe could wait for a process that the build leaves behind.
        val output = Files.createTempFile("tank-royale-build", ".log")
        return try {
            val process = ProcessBuilder(command).directory(botDir.toFile())
                .redirectErrorStream(true).redirectOutput(output.toFile()).start()
            val ended = process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES)
            if (!ended) {
                process.descendants().forEach { it.destroyForcibly() }
                process.destroyForcibly()
            }
            val built = ended && process.exitValue() == 0
            if (!built) {
                val reason = if (ended) "The bot could not be built" else "The build of the bot took over $TIMEOUT_MINUTES minutes"
                Log.error("$reason, so it is not started:\n${output.toFile().readText()}", botDir)
            }
            built
        } catch (ex: Exception) {
            Log.error(ex, botDir)
            false
        } finally {
            runCatching { Files.deleteIfExists(output) }
        }
    }
}

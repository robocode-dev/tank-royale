package dev.robocode.tankroyale.gui.test

import dev.robocode.tankroyale.common.util.UserDataDirectory
import dev.robocode.tankroyale.rumble.RumbleEnvironments
import dev.robocode.tankroyale.rumble.SessionControlRequest
import dev.robocode.tankroyale.rumble.SessionEnded
import dev.robocode.tankroyale.rumble.SessionFolder
import dev.robocode.tankroyale.rumble.SessionOwner
import dev.robocode.tankroyale.rumble.SessionStatus
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.jar.Attributes
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import kotlin.system.exitProcess

/**
 * A stand-in for the Rumble command line's `contribute`, which the desktop program starts as the developer's own jar.
 * It runs no battle and needs no container, sign-in or network. It speaks the session folder protocol through the
 * library's own [SessionFolder] and [SessionStatus]: it takes the folder, reports a running session owned by the
 * `--owner-pid` process, and ends as `stopped` when it is asked to stop or its owner is gone, or as `cancelled` when it
 * is asked to stop now. A session that hears nothing ends as `failed` after a few minutes, so it never outlives a test.
 */
object FixtureSessionProgram {
    private val LIFETIME: Duration = Duration.ofMinutes(3)

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.firstOrNull() == "--version") {
            println("fixture")
            return
        }
        require(args.firstOrNull() == "contribute") { "Only contribute is supported: ${args.joinToString(" ")}" }
        val environment = RumbleEnvironments.all.single { it.name == value(args, "-e") }
        val formats = values(args, "--format")
        val battles = value(args, "--battles")?.toInt()
        val owner = value(args, "--owner-pid")?.toLong()?.let { SessionOwner.of(it) }
        val folder = SessionFolder.of(environment, UserDataDirectory.get().toPath())
        val session = folder.claim() ?: exitProcess(3)
        val started = Instant.now().toString()
        fun status(state: String, ended: SessionEnded? = null) = SessionStatus(
            environment = environment.name, pid = ProcessHandle.current().pid(), startedAt = started, owner = owner,
            state = state, formats = formats, battleLimit = battles, updatedAt = Instant.now().toString(), ended = ended,
        )
        session.use {
            session.write(status("running"))
            val deadline = Instant.now().plus(LIFETIME)
            var outcome = "failed"
            loop@ while (Instant.now().isBefore(deadline)) {
                for (request in session.take()) {
                    when (request) {
                        SessionControlRequest.STOP -> { outcome = "stopped"; break@loop }
                        SessionControlRequest.STOP_NOW -> { outcome = "cancelled"; break@loop }
                        SessionControlRequest.PAUSE -> session.write(status("paused"))
                        SessionControlRequest.RESUME -> session.write(status("running"))
                        SessionControlRequest.RELEASE -> Unit
                    }
                }
                if (owner != null && !owner.isAlive()) { outcome = "stopped"; break@loop }
                Thread.sleep(100)
            }
            session.write(status("stopping"))
            session.write(status("stopping", SessionEnded(outcome, Instant.now().toString())))
        }
    }

    private fun value(args: Array<String>, name: String): String? =
        args.indexOf(name).takeIf { it >= 0 && it + 1 < args.size }?.let { args[it + 1] }

    private fun values(args: Array<String>, name: String): List<String> =
        args.indices.filter { args[it] == name && it + 1 < args.size }.map { args[it + 1] }

    /**
     * Writes a jar that runs this program with the test's own class path, so the desktop program can start it with
     * `java -jar` as it starts the developer's jar.
     */
    fun writeJar(target: Path): Path {
        val classPath = System.getProperty("java.class.path").split(java.io.File.pathSeparator)
            .filter { it.isNotBlank() }
            .joinToString(" ") { Path.of(it).toAbsolutePath().toUri().toString() }
        val manifest = Manifest().apply {
            mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            mainAttributes[Attributes.Name.MAIN_CLASS] = FixtureSessionProgram::class.java.name
            mainAttributes[Attributes.Name.CLASS_PATH] = classPath
        }
        Files.createDirectories(target.parent)
        JarOutputStream(Files.newOutputStream(target), manifest).use { }
        return target
    }
}

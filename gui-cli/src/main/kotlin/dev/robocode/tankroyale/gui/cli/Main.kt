package dev.robocode.tankroyale.gui.cli

import com.github.ajalt.clikt.core.CoreCliktCommand
import com.github.ajalt.clikt.core.PrintHelpMessage
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import dev.robocode.tankroyale.gui.main as startGui
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun main(args: Array<String>) {
    val cli = GuiCli()
    val status = try {
        cli.parse(args)
        cli.status
    } catch (help: PrintHelpMessage) {
        println(cli.getFormattedHelp(help))
        if (help.error) 2 else 0
    } catch (error: UsageError) {
        System.err.println(cli.getFormattedHelp(error))
        2
    }
    exitProcess(status)
}

private class GuiCli : CoreCliktCommand(name = "gui-cli") {
    var status = 0
        private set

    override fun run() {
        val profile = Files.createTempDirectory("tank-royale-gui-cli-").toFile()
        try {
            val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
            val classpath = System.getProperty("java.class.path").split(File.pathSeparator)
                .joinToString(File.pathSeparator) { Path.of(it).toAbsolutePath().toString() }
            val command = buildList {
                add(java)
                if (Runtime.version().feature() >= 17) add("--enable-native-access=ALL-UNNAMED")
                addAll(listOf("-Duser.home=${profile.absolutePath}", "-cp", classpath, GuiSession::class.java.name))
            }
            val process = ProcessBuilder(command).directory(profile).inheritIO().apply {
                for (variable in listOf("LOCALAPPDATA", "APPDATA", "XDG_CONFIG_HOME")) {
                    environment()[variable] = profile.absolutePath
                }
            }.start()
            val stopChild = Thread {
                process.destroyForcibly().waitFor()
                profile.deleteRecursively()
            }
            Runtime.getRuntime().addShutdownHook(stopChild)
            status = try {
                process.waitFor()
            } finally {
                Runtime.getRuntime().removeShutdownHook(stopChild)
                if (process.isAlive) stopChild.run()
            }
        } finally {
            profile.deleteRecursively()
        }
    }
}

object GuiSession {
    @JvmStatic
    fun main(args: Array<String>) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("gui-cli requires a graphical display.")
            exitProcess(1)
        }
        val output = System.out
        System.setOut(System.err)
        val status = try {
            // Let the normal launcher configure graphics before the event queue starts.
            startGui(emptyArray())
            EventQueue.invokeAndWait {}
            SwingCommands(output).run()
        } catch (error: Throwable) {
            output.println(buildJsonObject {
                put("error", error.message ?: error.javaClass.simpleName)
            })
            error.printStackTrace(System.err)
            1
        }
        exitProcess(status)
    }
}

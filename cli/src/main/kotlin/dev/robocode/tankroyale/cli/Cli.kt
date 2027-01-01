package dev.robocode.tankroyale.cli

import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.CoreCliktCommand
import com.github.ajalt.clikt.core.PrintHelpMessage
import com.github.ajalt.clikt.core.PrintMessage
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.output.Localization
import com.github.ajalt.clikt.output.ParameterFormatter
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.multiple
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.options.versionOption
import com.github.ajalt.clikt.parameters.types.double
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.long
import com.github.ajalt.clikt.parameters.types.restrictTo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.PrintStream
import java.nio.file.Path
import java.time.Duration

/** The exit codes of the command line, the same as those of the Rumble command line. */
object ExitCodes {
    const val DONE = 0
    const val FAILED = 1
    const val REFUSED = 2

    /** Not finished; run the same command again. */
    const val NOT_FINISHED = 4
}

private const val PROGRAM = "robocode-tankroyale-cli"
private const val SCHEMA_VERSION = 1
private val PRETTY = Json { prettyPrint = true }

/** The program version, from the resource the build fills in. */
internal fun programVersion(): String {
    val text = Cli::class.java.getResourceAsStream("/tankroyale-cli.properties")?.bufferedReader()?.use { it.readText() }.orEmpty()
    val version = text.lineSequence().firstOrNull { it.startsWith("version=") }?.removePrefix("version=")?.trim().orEmpty()
    return if (version.isEmpty() || version.startsWith("$")) "unknown" else version
}

/**
 * The Tank Royale command line: commands a person, a script or an agent can use to run battles. Every command answers
 * with one JSON document, never asks anything, and ends with an exit code: 0 done, 1 failed, 2 refused or given bad
 * input, 4 not finished so run the same command again.
 */
object Cli {
    /** Runs the command line with [args] and returns the exit code. */
    fun run(args: Array<String>, out: PrintStream, err: PrintStream, environment: (String) -> String? = System::getenv): Int {
        val io = Io(out, environment)
        val root = Root().subcommands(
            BattleGroup().subcommands(StartCommand(io), StatusCommand(io), StopCommand(io), ResultCommand(io)),
            ServiceCommand(),
        )
        return try {
            root.parse(args.toList())
            ExitCodes.DONE
        } catch (done: ProgramResult) {
            done.statusCode
        } catch (help: PrintHelpMessage) {
            // Help that was asked for is text for a person. A command that is not complete is bad input like any other.
            if (help.error) {
                io.problem(args, "bad-input", "The command is not complete. Run $PROGRAM --help for what is possible.")
                ExitCodes.REFUSED
            } else {
                out.println(help.context?.command?.getFormattedHelp(help).orEmpty())
                ExitCodes.DONE
            }
        } catch (message: PrintMessage) {
            out.println(message.message.orEmpty())
            ExitCodes.DONE
        } catch (usage: UsageError) {
            io.problem(args, "bad-input", usage.formatMessage(object : Localization {}, ParameterFormatter.Plain).ifBlank { "Bad input." } + " Run $PROGRAM --help for what is possible.")
            ExitCodes.REFUSED
        } catch (error: CliktError) {
            io.problem(args, "bad-input", (error.message ?: "Bad input.") + " Run $PROGRAM --help for what is possible.")
            ExitCodes.REFUSED
        } catch (unavailable: ServiceUnavailable) {
            io.problem(args, "service-unavailable", unavailable.message.orEmpty())
            ExitCodes.FAILED
        } catch (e: Exception) {
            err.println("$PROGRAM: ${e.message}")
            io.problem(args, "failed", "The command failed unexpectedly. Run it again.")
            ExitCodes.FAILED
        }
    }

    private class Root : CoreCliktCommand(name = PROGRAM) {
        init {
            versionOption(programVersion(), names = setOf("-v", "--version"), help = "Show the program version and exit", message = { "$PROGRAM $it" })
        }

        override fun help(context: Context): String =
            "Runs Robocode Tank Royale battles from the command line. Every command answers with one JSON document and never asks anything. Experimental: the commands and their answers can change in a later release."

        override fun helpEpilog(context: Context): String =
            "Exit codes:" +
                "\n  0  done" +
                "\n  1  failed; the answer says why" +
                "\n  2  refused or bad input" +
                "\n  4  not finished; run the same command again"

        override fun run() {
            // No work of its own; the commands do it.
        }
    }

    private class BattleGroup : CoreCliktCommand(name = "battle") {
        override fun help(context: Context): String = "Start a battle, follow it, stop it and fetch its result. One battle runs at a time."

        override fun run() {
            // No work of its own; the commands do it.
        }
    }
}

/** Where a command writes its answer and finds its service. */
internal class Io(private val out: PrintStream, val environment: (String) -> String?) {
    val home: Home by lazy { Home.of(environment) }
    val client: ServiceClient by lazy { ServiceClient(home, environment) }

    /** Writes the one JSON document of [command] and ends the command with [exitCode]. */
    fun answer(command: String, answer: JsonObject, exitCode: Int, service: ServiceAddress?) {
        out.println(PRETTY.encodeToString(JsonObject.serializer(), buildJsonObject {
            put("schemaVersion", SCHEMA_VERSION)
            put("command", command)
            answer.forEach { (key, value) -> put(key, value) }
            put("service", buildJsonObject {
                put("running", service != null)
                service?.let { put("pid", it.pid) }
            })
        }))
        out.flush()
        if (exitCode != ExitCodes.DONE) throw ProgramResult(exitCode)
    }

    /** Answers a problem no command answered. */
    fun problem(args: Array<String>, outcome: String, message: String) {
        val words = args.takeWhile { !it.startsWith("-") }.take(2)
        out.println(PRETTY.encodeToString(JsonObject.serializer(), buildJsonObject {
            put("schemaVersion", SCHEMA_VERSION)
            put("command", words.joinToString(" ").ifEmpty { PROGRAM })
            put("outcome", outcome)
            put("message", message)
        }))
        out.flush()
    }

    /** The answer when no service runs: the last battle that ended, if any, is all there is to tell. */
    fun withoutService(outcome: String, message: String? = null): JsonObject = buildJsonObject {
        put("outcome", outcome)
        message?.let { put("message", it) }
        put("battle", home.lastBattle() ?: JsonNull)
    }
}

private fun outcomeOf(answer: JsonObject): String = (answer["outcome"] as? JsonPrimitive)?.content.orEmpty()

private fun exitCodeOf(outcome: String): Int = when (outcome) {
    "started", "status", "ended" -> ExitCodes.DONE
    "failed", "stopped" -> ExitCodes.FAILED
    "not-finished" -> ExitCodes.NOT_FINISHED
    else -> ExitCodes.REFUSED
}

private class StartCommand(private val io: Io) : CoreCliktCommand(name = "start") {
    private val folders by argument("BOT_FOLDER", help = "The folder of a bot or a team. Name one for each participant.").multiple(required = true)
    private val gameType by option("--game-type", help = "classic, melee, 1v1, twinduel or custom").default("classic")
    private val rounds by option("--rounds", help = "The number of rounds").int()
    private val arenaWidth by option("--arena-width").int()
    private val arenaHeight by option("--arena-height").int()
    private val minParticipants by option("--min-participants").int()
    private val maxParticipants by option("--max-participants").int()
    private val gunCoolingRate by option("--gun-cooling-rate").double()
    private val maxInactivityTurns by option("--max-inactivity-turns").int()
    private val turnTimeout by option("--turn-timeout-micros", help = "The time a bot has for a turn, in microseconds").int()
    private val firstTurnTimeout by option("--first-turn-timeout-micros").int()
    private val readyTimeout by option("--ready-timeout-micros").int()
    private val tps by option("--tps", help = "Turns per second, 1 or more. Without it, or with -1, the battle runs as fast as it can. Use 30 to watch it.").int()
    private val connectTimeout by option("--connect-timeout", help = "How long to wait for the bots to connect, in seconds")
        .int().restrictTo(1..Service.MAX_CONNECT_SECONDS).default(Service.DEFAULT_CONNECT_SECONDS)

    override fun help(context: Context): String =
        "Starts a battle between the bots in the folders. Answers when the battle has started or could not start. The battle goes on after the command has ended."

    override fun run() {
        // The server takes 0 as a pause, which no command could end.
        if (tps != null && tps != -1 && tps!! < 1) throw UsageError("--tps must be 1 or more, or -1 for as fast as the battle can run.")
        val setup = buildJsonObject {
            rounds?.let { put("numberOfRounds", it) }
            arenaWidth?.let { put("arenaWidth", it) }
            arenaHeight?.let { put("arenaHeight", it) }
            minParticipants?.let { put("minNumberOfParticipants", it) }
            maxParticipants?.let { put("maxNumberOfParticipants", it) }
            gunCoolingRate?.let { put(SetupRequest.GUN_COOLING_RATE, it) }
            maxInactivityTurns?.let { put("maxInactivityTurns", it) }
            turnTimeout?.let { put("turnTimeoutMicros", it) }
            firstTurnTimeout?.let { put("firstTurnTimeoutMicros", it) }
            readyTimeout?.let { put("readyTimeoutMicros", it) }
            tps?.let { put("defaultTurnsPerSecond", it) }
        }
        val request = buildJsonObject {
            // The service has another working folder than the command, so it gets whole paths.
            put("folders", buildJsonArray { folders.forEach { add(JsonPrimitive(Path.of(it).toAbsolutePath().normalize().toString())) } })
            put("gameType", gameType)
            put("setup", setup)
            put("connectTimeoutSeconds", connectTimeout)
        }
        val service = io.client.ensure()
        val answer = io.client.call(service, "POST", "/start", request, Duration.ofSeconds(connectTimeout + 60L))
        io.answer("battle start", answer, exitCodeOf(outcomeOf(answer)), service)
    }
}

private class StatusCommand(private val io: Io) : CoreCliktCommand(name = "status") {
    override fun help(context: Context): String =
        "Tells what the battle is doing: its state, round and turn, who takes part, and the standings after the last round that ended."

    override fun run() {
        val service = io.client.running()
        val answer = service?.let { io.client.call(it, "GET", "/status", null, Duration.ofSeconds(10)) } ?: io.withoutService("status")
        io.answer("battle status", answer, ExitCodes.DONE, service)
    }
}

private class StopCommand(private val io: Io) : CoreCliktCommand(name = "stop") {
    override fun help(context: Context): String = "Ends the battle and stops the bots that were started for it."

    override fun run() {
        val service = io.client.running()
        val answer = service?.let { io.client.call(it, "POST", "/stop", null, Duration.ofSeconds(30)) }
            ?: io.withoutService("no-battle-running", "No battle is running.")
        val outcome = outcomeOf(answer)
        io.answer("battle stop", answer, if (outcome == "stopped") ExitCodes.DONE else exitCodeOf(outcome), service)
    }
}

private class ResultCommand(private val io: Io) : CoreCliktCommand(name = "result") {
    private val wait by option("--wait", help = "Answer when the battle has ended").flag()
    private val timeout by option("--timeout", help = "With --wait: give up after this many seconds and answer that the battle is not finished").long()

    override fun help(context: Context): String =
        "Gives the result of the last battle, with what ran: each bot's folder and the hash of its files, the Tank Royale version and the battle setup."

    override fun run() {
        val limit = timeout?.let { System.nanoTime() + Duration.ofSeconds(it).toNanos() }
        while (true) {
            val service = io.client.running()
            val answer = service?.let { io.client.call(it, "GET", "/result", null, Duration.ofSeconds(10)) } ?: fromFile()
            val outcome = outcomeOf(answer)
            if (outcome != "not-finished" || !wait || (limit != null && System.nanoTime() >= limit)) {
                return io.answer("battle result", answer, exitCodeOf(outcome), service)
            }
            Thread.sleep(WAIT_MILLIS)
        }
    }

    private fun fromFile(): JsonObject {
        val battle = io.home.lastBattle() ?: return io.withoutService("no-battle", "No battle has been run.")
        return buildJsonObject {
            put("outcome", Battles.resultOutcome(battle))
            put("battle", battle)
        }
    }

    private companion object {
        const val WAIT_MILLIS = 300L
    }
}

/** The service itself. A command starts it; a person has no use for it. */
private class ServiceCommand : CoreCliktCommand(name = "service") {
    private val home by option("--home").required()
    private val idleSeconds by option("--idle-seconds").long().default(ServiceClient.DEFAULT_IDLE_SECONDS)

    override val hiddenFromHelp: Boolean = true

    override fun run() = Service.run(Home(Path.of(home)), Duration.ofSeconds(idleSeconds))
}

package dev.robocode.tankroyale.cli

import dev.robocode.tankroyale.common.rules.CURRENT_BEHAVIOR_VERSION
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit
import kotlin.streams.toList

/**
 * The commands as real processes, with the real service, a real server and the Java sample bots. Every test has a folder
 * of its own for the service, so the tests can run at the same time.
 */
@Tag("integration")
@Timeout(120)
class CliBattleProcessTest {

    private val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
    private val jar = System.getProperty("cli.jar") ?: error("System property 'cli.jar' not set — run via :cli:integrationTest")
    private val bots = Path.of(System.getProperty("sampleBots.java.dir") ?: error("System property 'sampleBots.java.dir' not set"))
    private val corners = bots.resolve("Corners").toString()
    private val fire = bots.resolve("Fire").toString()

    /** Not a folder JUnit removes: Windows lets go of a killed program's files a moment after the program has ended. */
    private val temp: Path = Files.createTempDirectory("cli-battle-test")

    private var servicePid: Long? = null

    private class Run(val exit: Int, val json: JsonObject) {
        val outcome: String get() = json.getValue("outcome").jsonPrimitive.content
        val battle: JsonObject get() = json.getValue("battle").jsonObject
        val state: String get() = battle.getValue("state").jsonPrimitive.content
        val serviceRuns: Boolean get() = json.getValue("service").jsonObject.getValue("running").jsonPrimitive.boolean
    }

    private fun process(vararg args: String): Pair<Process, Path> {
        val out = Files.createTempFile(temp, "out", ".json")
        val builder = ProcessBuilder(listOf(java, "-jar", jar) + args)
            .redirectOutput(out.toFile())
            .redirectError(ProcessBuilder.Redirect.DISCARD)
        builder.environment()[Home.ENVIRONMENT_VARIABLE] = temp.resolve("home").toString()
        builder.environment()[ServiceClient.IDLE_SECONDS_VARIABLE] = "3"
        return builder.start() to out
    }

    /** Runs one command to its end. The whole of what it wrote must be one JSON document. */
    private fun cli(vararg args: String): Run {
        val (process, out) = process(*args)
        check(process.waitFor(90, TimeUnit.SECONDS)) { "The command did not end: ${args.joinToString(" ")}" }
        val run = Run(process.exitValue(), Json.parseToJsonElement(Files.readString(out)).jsonObject)
        assertThat(AnswerSchema.problems(run.json)).describedAs("the answer follows the schema the jar carries").isEmpty()
        (run.json["service"] as? JsonObject)?.get("pid")?.let { servicePid = it.jsonPrimitive.long }
        return run
    }

    private fun startSlow(vararg more: String): Run =
        cli("battle", "start", "--tps", "30", *more, corners, fire).also { assertThat(it.exit).describedAs(it.json.toString()).isZero() }

    /** The processes the service has started and that run now: the server, the booter and the bots. */
    private fun started(): List<ProcessHandle> =
        ProcessHandle.of(servicePid!!).map { it.descendants().toList() }.orElse(emptyList())
            // Windows gives a program without a window a console host of its own, which ends with the program.
            .filter { it.isAlive && it.info().command().map { command -> !command.endsWith("conhost.exe") }.orElse(true) }

    private fun await(what: String, seconds: Long = 20, test: () -> Boolean) {
        val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
        while (!test()) {
            check(System.nanoTime() < limit) { "Timed out: $what" }
            Thread.sleep(100)
        }
    }

    @AfterEach
    fun stopEverything() {
        servicePid?.let { ProcessHandle.of(it).orElse(null) }?.let { service ->
            runCatching { cli("battle", "stop") }
            val all = service.descendants().toList() + service
            all.forEach { it.destroyForcibly() }
            await("the service of the test ends") { all.none { it.isAlive } }
        }
        // The folder cannot be removed while a program that has ended still has a file open in it.
        val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!temp.toFile().deleteRecursively() && System.nanoTime() < limit) Thread.sleep(200)
    }

    // ---- BCL-001 --------------------------------------------------------------------------------------------------

    @Tag("BCL-001")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL001_IntegrationPositive_startAnswersWhenTheBattleRunsOnAServerOfItsOwnAndTheBattleGoesOnAfterTheCommand() {
        val start = startSlow()
        assertThat(start.outcome).isEqualTo("started")
        assertThat(start.state).isEqualTo("running")
        assertThat(start.battle.getValue("server").jsonObject.getValue("url").jsonPrimitive.content).startsWith("ws://")

        // The start command has ended. Another command finds the battle still running.
        assertThat(cli("battle", "status").state).isEqualTo("running")
    }

    @Tag("BCL-001")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL001_IntegrationNegative_aFolderOrAGameTypeThatDoesNotExistIsRefusedAndStartsNothing() {
        val missing = cli("battle", "start", temp.resolve("NoSuchBot").toString(), fire)
        assertThat(missing.exit).isEqualTo(ExitCodes.REFUSED)
        assertThat(missing.outcome).isEqualTo("bad-input")

        val chess = cli("battle", "start", "--game-type", "chess", corners, fire)
        assertThat(chess.exit).isEqualTo(ExitCodes.REFUSED)
        assertThat(chess.outcome).isEqualTo("bad-input")

        // One bot is not enough for the game type. That is found out after the folders are read.
        val alone = cli("battle", "start", corners)
        assertThat(alone.exit).isEqualTo(ExitCodes.REFUSED)
        assertThat(alone.outcome).isEqualTo("bad-input")

        assertThat(cli("battle", "status").json.getValue("battle")).isEqualTo(JsonNull)
        assertThat(cli("battle", "result").outcome).isEqualTo("no-battle")
        assertThat(started()).isEmpty()
    }

    // ---- BCL-002 --------------------------------------------------------------------------------------------------

    @Tag("BCL-002")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL002_IntegrationPositive_statusTellsTheStateTheRoundWhoTakesPartAndTheStandingsAfterTheLastRoundThatEnded() {
        assertThat(cli("battle", "start", "--tps", "500", "--rounds", "8", corners, fire).exit).isZero()
        lateinit var status: Run
        await("a round has ended", 60) {
            status = cli("battle", "status")
            status.battle.getValue("standings").jsonObject.getValue("afterRound").jsonPrimitive.int >= 1
        }
        val rows = status.battle.getValue("standings").jsonObject.getValue("rows").jsonArray.map { it.jsonObject }
        assertThat(rows.map { it.getValue("rank").jsonPrimitive.int }).containsExactly(1, 2)
        assertThat(rows.map { it.getValue("name").jsonPrimitive.content }).containsExactlyInAnyOrder("Corners", "Fire")
        assertThat(rows.first().getValue("totalScore").jsonPrimitive.int).isPositive()
        assertThat(status.state).isIn("running", "ended")
        assertThat(status.battle.getValue("round").jsonPrimitive.int).isGreaterThanOrEqualTo(1)
        assertThat(status.battle.getValue("rounds").jsonPrimitive.int).isEqualTo(8)
        assertThat(status.battle.getValue("participants").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content })
            .containsExactly("Corners", "Fire")
    }

    @Tag("BCL-002")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL002_IntegrationNegative_theStandingsAreEmptyUntilTheFirstRoundHasEnded() {
        startSlow()
        val standings = cli("battle", "status").battle.getValue("standings").jsonObject
        assertThat(standings.getValue("afterRound").jsonPrimitive.int).isZero()
        assertThat(standings.getValue("rows").jsonArray).isEmpty()

        // The battle has the speed that was asked for: at 30 turns a second it is still early in its first round.
        Thread.sleep(3000)
        val later = cli("battle", "status").battle
        assertThat(later.getValue("round").jsonPrimitive.int).isEqualTo(1)
        assertThat(later.getValue("turn").jsonPrimitive.int).isBetween(30, 400)
    }

    // ---- BCL-003 --------------------------------------------------------------------------------------------------

    @Tag("BCL-003")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL003_IntegrationPositive_theAddressOfARunningBattleHandsOutThePageAndLetsItFollowThatBattleOnItsServer() {
        startSlow()
        val status = cli("battle", "status")
        val address = URI.create(status.battle.getValue("watch").jsonObject.getValue("url").jsonPrimitive.content)
        val site = "http://${address.authority}"
        val http = HttpClient.newHttpClient()
        fun get(path: String, key: String? = null) = http.send(
            HttpRequest.newBuilder(URI.create("$site$path")).apply { key?.let { header("Authorization", "Bearer $it") } }.build(),
            HttpResponse.BodyHandlers.ofInputStream(),
        )

        // What a browser does with the address: it fetches the page, and the page asks with the key after the `#`.
        get("/").let { page ->
            assertThat(page.statusCode()).isEqualTo(200)
            assertThat(page.body().use { String(it.readAllBytes()) }).contains("app.js")
        }
        assertThat(get("/session").also { it.body().close() }.statusCode()).describedAs("without the key").isEqualTo(403)
        val hello = get("/session", address.fragment).let { session ->
            assertThat(session.statusCode()).isEqualTo(200)
            session.body().bufferedReader().use { Json.parseToJsonElement(it.readLine()).jsonObject }
        }
        val server = hello.getValue("server").jsonObject
        assertThat(server.getValue("url")).isEqualTo(status.battle.getValue("server").jsonObject.getValue("url"))

        // With what it was told, the page follows the turns of that battle on the server, as an observer.
        val turn = CompletableFuture<JsonObject>()
        HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI.create(server.getValue("url").jsonPrimitive.content), object : WebSocket.Listener {
            private val text = StringBuilder()
            override fun onText(socket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                text.append(data)
                if (last) {
                    val message = Json.parseToJsonElement(text.toString()).jsonObject
                    text.setLength(0)
                    when (message.getValue("type").jsonPrimitive.content) {
                        "ServerHandshake" -> socket.sendText(
                            """{"type":"ObserverHandshake","sessionId":"${message.getValue("sessionId").jsonPrimitive.content}","name":"Page","version":"1","secret":"${server.getValue("secret").jsonPrimitive.content}"}""",
                            true,
                        )
                        "TickEventForObserver" -> turn.complete(message)
                    }
                }
                socket.request(1)
                return null
            }
        }).get(10, TimeUnit.SECONDS)
        val seen = turn.get(15, TimeUnit.SECONDS)
        assertThat(seen.getValue("botStates").jsonArray).hasSize(2)
        assertThat(seen.getValue("roundNumber").jsonPrimitive.int).isEqualTo(1)
    }

    // ---- BCL-004 --------------------------------------------------------------------------------------------------

    @Tag("BCL-004")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL004_IntegrationPositive_stopEndsTheBattleAndItsBotsAndServerAreGoneWhenTheCommandAnswers() {
        startSlow()
        val running = started()
        assertThat(running.size).describedAs("the server, the booter and two bots").isGreaterThanOrEqualTo(4)

        val stop = cli("battle", "stop")
        assertThat(stop.exit).isZero()
        assertThat(stop.outcome).isEqualTo("stopped")
        assertThat(stop.state).isEqualTo("stopped")
        assertThat(running.filter { it.isAlive }).isEmpty()
        assertThat(stop.battle.containsKey("server")).isFalse()
    }

    @Tag("BCL-004")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL004_IntegrationPositive_stopEndsABattleThatStillWaitsForItsBotsAndTheStartCommandAnswersThatItWasStopped() {
        // A bot that runs but never connects: the start waits for it until it is stopped.
        val sleeper = Files.createDirectories(temp.resolve("Sleeper"))
        Files.writeString(sleeper.resolve("Sleeper.json"), """{"name":"Sleeper","version":"1.0","authors":["Test"]}""")
        Files.writeString(sleeper.resolve("Sleeper.cmd"), "@ping -n 120 127.0.0.1 >NUL\r\n")
        Files.writeString(sleeper.resolve("Sleeper.sh"), "#!/bin/sh\nsleep 120\n")
        sleeper.resolve("Sleeper.sh").toFile().setExecutable(true)

        val (starting, out) = process("battle", "start", "--connect-timeout", "100", corners, sleeper.toString())
        await("the battle waits for its bots", 40) { cli("battle", "status").let { it.json.getValue("battle") != JsonNull && it.state == "starting" } }
        await("the bots were started") { started().size >= 3 }
        val running = started()

        val stop = cli("battle", "stop")
        assertThat(stop.exit).isZero()
        assertThat(stop.state).isEqualTo("stopped")
        assertThat(running.filter { it.isAlive }).isEmpty()

        assertThat(starting.waitFor(20, TimeUnit.SECONDS)).isTrue()
        assertThat(starting.exitValue()).isEqualTo(ExitCodes.FAILED)
        val answer = Json.parseToJsonElement(Files.readString(out)).jsonObject
        assertThat(answer.getValue("outcome").jsonPrimitive.content).isEqualTo("stopped")
        assertThat(answer.getValue("battle").jsonObject.getValue("problem").jsonObject.getValue("code").jsonPrimitive.content).isEqualTo("stopped-while-starting")
        assertThat(AnswerSchema.problems(answer)).isEmpty()
    }

    @Tag("BCL-004")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL004_IntegrationNegative_stopIsRefusedWhenNoBattleIsRunning() {
        val stop = cli("battle", "stop")
        assertThat(stop.exit).isEqualTo(ExitCodes.REFUSED)
        assertThat(stop.outcome).isEqualTo("no-battle-running")
    }

    // ---- BCL-005 --------------------------------------------------------------------------------------------------

    @Tag("BCL-005")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL005_IntegrationPositive_aSecondStartIsRefusedWhileABattleRuns() {
        startSlow()
        val second = cli("battle", "start", bots.resolve("Walls").toString(), bots.resolve("SpinBot").toString())
        assertThat(second.exit).isEqualTo(ExitCodes.REFUSED)
        assertThat(second.outcome).isEqualTo("battle-running")
    }

    @Tag("BCL-005")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL005_IntegrationNegative_theRunningBattleGoesOnAsBeforeAfterARefusedStart() {
        val first = startSlow()
        val before = started().size
        cli("battle", "start", bots.resolve("Walls").toString(), bots.resolve("SpinBot").toString())

        val status = cli("battle", "status")
        assertThat(status.state).isEqualTo("running")
        assertThat(status.battle.getValue("startedAt")).isEqualTo(first.battle.getValue("startedAt"))
        assertThat(status.battle.getValue("participants")).isEqualTo(first.battle.getValue("participants"))
        assertThat(started().size).describedAs("no bots were started for the refused battle").isEqualTo(before)
    }

    // ---- BCL-006 --------------------------------------------------------------------------------------------------

    @Tag("BCL-006")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL006_IntegrationPositive_theResultHasTheScoresAndWhatRanAlsoAfterTheServiceHasEnded() {
        assertThat(cli("battle", "start", "--rounds", "2", corners, fire).exit).isZero()
        val result = cli("battle", "result", "--wait", "--timeout", "90")
        assertThat(result.exit).isZero()
        assertThat(result.outcome).isEqualTo("ended")

        val rows = result.battle.getValue("results").jsonArray.map { it.jsonObject }
        assertThat(rows.map { it.getValue("rank").jsonPrimitive.int }).containsExactly(1, 2)
        assertThat(rows.map { it.getValue("name").jsonPrimitive.content }).containsExactlyInAnyOrder("Corners", "Fire")
        assertThat(rows.sumOf { it.getValue("totalScore").jsonPrimitive.int }).isPositive()

        val participant = result.battle.getValue("participants").jsonArray.first().jsonObject
        assertThat(participant.getValue("name").jsonPrimitive.content).isEqualTo("Corners")
        assertThat(participant.getValue("version").jsonPrimitive.content).isEqualTo("1.0")
        assertThat(Path.of(participant.getValue("folder").jsonPrimitive.content)).isEqualTo(Path.of(corners).toAbsolutePath().normalize())
        assertThat(participant.getValue("hash").jsonPrimitive.content).isEqualTo(Participant.hash(Path.of(corners)))

        val engine = result.battle.getValue("engine").jsonObject
        assertThat(jar).contains("-${engine.getValue("tankRoyaleVersion").jsonPrimitive.content}.jar")
        assertThat(engine.getValue("behaviorVersion").jsonPrimitive.int).isEqualTo(CURRENT_BEHAVIOR_VERSION)
        val setup = result.battle.getValue("setup").jsonObject
        assertThat(setup.getValue("gameType").jsonPrimitive.content).isEqualTo("classic")
        assertThat(setup.getValue("numberOfRounds").jsonPrimitive.int).isEqualTo(2)
        assertThat(setup.keys).contains("arenaWidth", "arenaHeight", "gunCoolingRate", "maxInactivityTurns", "turnTimeoutMicros", "readyTimeoutMicros")

        // A start that is refused because the game type needs more bots leaves this result the last one.
        assertThat(cli("battle", "start", corners).outcome).isEqualTo("bad-input")
        assertThat(cli("battle", "result").battle.getValue("results")).isEqualTo(result.battle.getValue("results"))

        // The service ends by itself when it has nothing to do. The result is still there.
        // Asking it would keep it: a request is something to do.
        await("the service ends") { !ProcessHandle.of(servicePid!!).isPresent }
        assertThat(cli("battle", "status").serviceRuns).isFalse()
        val later = cli("battle", "result")
        assertThat(later.exit).isZero()
        assertThat(later.battle.getValue("results")).isEqualTo(result.battle.getValue("results"))
        assertThat(later.battle.getValue("participants")).isEqualTo(result.battle.getValue("participants"))
    }

    @Tag("BCL-006")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL006_IntegrationPositive_theHashOfATeamInTheResultCoversTheFilesOfItsMembers() {
        // A team and its members in a folder of the test, so that a member can be changed.
        val folder = Files.createDirectories(temp.resolve("bots"))
        for (name in listOf("MyFirstTeam", "MyFirstLeader", "MyFirstDroid", "lib")) bots.resolve(name).toFile().copyRecursively(folder.resolve(name).toFile())
        val team = folder.resolve("MyFirstTeam")

        assertThat(cli("battle", "start", "--rounds", "1", team.toString(), corners).exit).isZero()
        val result = cli("battle", "result", "--wait", "--timeout", "90")
        assertThat(result.outcome).isEqualTo("ended")

        val participant = result.battle.getValue("participants").jsonArray.first().jsonObject
        assertThat(participant.getValue("team").jsonPrimitive.boolean).isTrue()
        val hash = participant.getValue("hash").jsonPrimitive.content
        assertThat(hash).isEqualTo(Participant.of(team).hash)
        assertThat(hash).describedAs("more than the team's own folder").isNotEqualTo(Participant.hash(team))

        Files.writeString(folder.resolve("MyFirstDroid").resolve("MyFirstDroid.java"), "// changed\n", StandardOpenOption.APPEND)
        assertThat(Participant.of(team).hash).describedAs("after a member has changed").isNotEqualTo(hash)
    }

    @Tag("BCL-006")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL006_IntegrationNegative_theResultOfABattleThatStillRunsIsNotFinishedAlsoAfterWaitingForAWhile() {
        startSlow()
        val now = cli("battle", "result")
        assertThat(now.exit).isEqualTo(ExitCodes.NOT_FINISHED)
        assertThat(now.outcome).isEqualTo("not-finished")
        assertThat(now.battle.containsKey("results")).isFalse()
        assertThat(cli("battle", "result", "--wait", "--timeout", "1").exit).isEqualTo(ExitCodes.NOT_FINISHED)
    }

    // ---- BCL-007 --------------------------------------------------------------------------------------------------

    @Tag("BCL-007")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL007_IntegrationPositive_aCommandWritesOneJSONDocumentWithTheCommandWhatCameOfItAndASchemaVersion() {
        val status = cli("battle", "status")
        assertThat(status.exit).isEqualTo(ExitCodes.DONE)
        assertThat(status.json.getValue("schemaVersion").jsonPrimitive.int).isEqualTo(1)
        assertThat(status.json.getValue("command").jsonPrimitive.content).isEqualTo("battle status")
        assertThat(status.outcome).isEqualTo("status")
        assertThat(status.serviceRuns).isFalse()
    }

    @Tag("BCL-007")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL007_IntegrationNegative_badInputIsAnsweredWithAJSONDocumentAndExitCode2() {
        val inputs = listOf(
            listOf("battle", "start"), listOf("battle", "start", "--rounds", "many", corners), listOf("battle", "dance"),
            // A command that is not complete, a speed that would pause the battle for good, and a time that is none.
            listOf("battle"), emptyList(), listOf("battle", "start", "--tps", "0", corners, fire),
            listOf("battle", "start", "--connect-timeout", "-60", corners, fire),
        )
        for (args in inputs) {
            val run = cli(*args.toTypedArray())
            assertThat(run.exit).describedAs(args.toString()).isEqualTo(ExitCodes.REFUSED)
            assertThat(run.outcome).isEqualTo("bad-input")
            assertThat(run.json.getValue("message").jsonPrimitive.content).isNotBlank()
            assertThat(run.json.getValue("schemaVersion").jsonPrimitive.int).isEqualTo(1)
        }
    }

    // ---- BCL-008 --------------------------------------------------------------------------------------------------

    @Tag("BCL-008")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL008_IntegrationPositive_aBotThatCannotStartIsNamedWithTheErrorsTheBotsWroteAndTheOtherBotsAreStopped() {
        val broken = Files.createDirectories(temp.resolve("Broken"))
        Files.writeString(broken.resolve("Broken.json"), """{"name":"Broken","version":"1.0","authors":["Test"],"platform":"JVM","programmingLang":"Java"}""")
        Files.writeString(broken.resolve("Broken.java"), "public class Broken { this does not compile }")

        val start = cli("battle", "start", "--connect-timeout", "40", corners, broken.toString())
        assertThat(start.exit).isEqualTo(ExitCodes.FAILED)
        assertThat(start.outcome).isEqualTo("failed")
        assertThat(start.state).isEqualTo("failed")
        val problem = start.battle.getValue("problem").jsonObject
        assertThat(problem.getValue("notConnected").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content }).containsExactly("Broken")
        assertThat(problem.getValue("errors").jsonArray.joinToString("\n") { it.jsonPrimitive.content }).contains("Broken.java")
        assertThat(started()).isEmpty()
    }

    @Tag("BCL-008")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL008_IntegrationNegative_aBattleWhoseBotsAllConnectCarriesNoProblem() {
        assertThat(startSlow().battle.containsKey("problem")).isFalse()
        assertThat(cli("battle", "status").battle.containsKey("problem")).isFalse()
    }

    // ---- BCL-009 --------------------------------------------------------------------------------------------------

    @Tag("BCL-009")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL009_IntegrationNegative_theServerOfABattleClosesTheConnectionOfAClientWithoutItsSecret() {
        val url = startSlow().battle.getValue("server").jsonObject.getValue("url").jsonPrimitive.content
        val closed = CompletableFuture<String>()
        val received = mutableListOf<String>()
        HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI.create(url), object : WebSocket.Listener {
            private val text = StringBuilder()
            override fun onText(socket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                text.append(data)
                if (last) {
                    val message = Json.parseToJsonElement(text.toString()).jsonObject
                    text.setLength(0)
                    val type = message.getValue("type").jsonPrimitive.content
                    received += type
                    if (type == "ServerHandshake") {
                        val session = message.getValue("sessionId").jsonPrimitive.content
                        socket.sendText("""{"type":"ObserverHandshake","sessionId":"$session","name":"Stranger","version":"1"}""", true)
                    }
                }
                socket.request(1)
                return null
            }

            override fun onClose(socket: WebSocket, status: Int, reason: String): CompletionStage<*>? {
                closed.complete(reason)
                return null
            }
        }).get(10, TimeUnit.SECONDS)

        assertThat(closed.get(10, TimeUnit.SECONDS)).containsIgnoringCase("secret")
        assertThat(received).describedAs("nothing of the battle was sent").containsExactly("ServerHandshake")
    }

    // ---- BCL-010 --------------------------------------------------------------------------------------------------

    @Tag("BCL-010")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL010_IntegrationPositive_theBotsAndTheServerAreStoppedWhenTheServiceIsKilled() {
        startSlow()
        val running = started()
        assertThat(running.size).isGreaterThanOrEqualTo(4)

        ProcessHandle.of(servicePid!!).get().destroyForcibly()
        await("the bots and the server of the killed service end") { running.none { it.isAlive } }
    }

    @Tag("BCL-010")
    @Tag("Integration")
    @Tag("Positive")
    @Test
    fun testBCL010_IntegrationPositive_theBotsAreStoppedAndTheBattleHasFailedWhenTheProgramThatStartsTheBotsIsKilled() {
        startSlow()
        val running = started()
        // The service has started the server and the booter. The booter is the one that has started programs itself.
        val booter = ProcessHandle.of(servicePid!!).get().children().toList().single { it.children().findAny().isPresent }
        val bots = booter.descendants().toList()
        assertThat(bots).isNotEmpty()

        booter.destroyForcibly()
        lateinit var status: Run
        await("the battle has failed") { cli("battle", "status").also { status = it }.state == "failed" }
        assertThat(status.battle.getValue("problem").jsonObject.getValue("code").jsonPrimitive.content).isEqualTo("launcher-ended")
        assertThat(bots.filter { it.isAlive }).isEmpty()
        assertThat(running.filter { it.isAlive }).isEmpty()
    }

    @Tag("BCL-010")
    @Tag("Integration")
    @Tag("Negative")
    @Test
    fun testBCL010_IntegrationNegative_aCommandThatIsKilledLeavesTheBattleRunning() {
        startSlow()
        val running = started()
        val (waiting, _) = process("battle", "result", "--wait")
        Thread.sleep(1500)
        waiting.destroyForcibly()
        waiting.waitFor(10, TimeUnit.SECONDS)

        assertThat(cli("battle", "status").state).isEqualTo("running")
        assertThat(running.filter { it.isAlive }).hasSameSizeAs(running)
    }
}

package dev.robocode.tankroyale.cli

import dev.robocode.tankroyale.client.model.Results
import dev.robocode.tankroyale.common.rules.CURRENT_BEHAVIOR_VERSION
import dev.robocode.tankroyale.common.util.Version
import dev.robocode.tankroyale.runner.BattleException
import dev.robocode.tankroyale.runner.BattleHandle
import dev.robocode.tankroyale.runner.BattleResults
import dev.robocode.tankroyale.runner.BattleRunner
import dev.robocode.tankroyale.runner.BattleSetup
import dev.robocode.tankroyale.runner.BotEntry
import dev.robocode.tankroyale.runner.BotResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import kotlin.concurrent.thread

/** What a battle is doing. The text is what the answers carry. */
internal enum class BattleState(val text: String) {
    STARTING("starting"), RUNNING("running"), ENDED("ended"), STOPPED("stopped"), FAILED("failed");

    val isBusy: Boolean get() = this == STARTING || this == RUNNING
}

/** The answer of the service to one operation: what came of it, and the battle it is about, if any. */
internal data class Answer(val outcome: String, val battle: JsonObject? = null, val message: String? = null)

/**
 * What the page that shows a battle needs: the address and the secret of the battle's server, and the key that lets the
 * page ask for them. Every battle has a key of its own, so the address of one battle is of no use for the next.
 */
internal data class Watched(val serverUrl: String, val serverSecret: String, val key: String)

/** The operations on battles that the commands, and later the browser, share. */
internal interface BattleOperations {
    fun start(folders: List<Path>, setup: BattleSetup, connectTimeout: Duration): Answer
    fun status(): Answer
    fun stop(): Answer
    fun result(): Answer

    /** True while a battle starts or runs, so the service must stay. */
    val isBusy: Boolean

    /** What the page that shows the running battle needs; null when none runs. */
    fun watched(): Watched? = null
}

/**
 * Owns the battles of the service, one at a time. A battle runs on a Tank Royale server that the Battle Runner starts
 * for it, with bots the booter starts. This class only asks for them and keeps what the server tells.
 */
internal class Battles(private val home: Home, private val now: () -> Instant = Instant::now) : BattleOperations {

    private class Battle(val participants: List<Participant>, val setup: BattleSetup, val started: Instant) {
        @Volatile var state = BattleState.STARTING
        @Volatile var round = 0
        @Volatile var turn = 0
        @Volatile var standings: List<Results> = emptyList()
        @Volatile var standingsRound = 0
        @Volatile var results: BattleResults? = null
        @Volatile var problem: JsonObject? = null
        @Volatile var ended: Instant? = null
        @Volatile var runner: BattleRunner? = null
        @Volatile var handle: BattleHandle? = null
        @Volatile var stopRequested = false
        @Volatile var serverUrl: String? = null
        @Volatile var serverSecret: String? = null
        val watchKey: String = Service.newKey()
    }

    private val lock = Any()

    @Volatile
    private var battle: Battle? = null

    override val isBusy: Boolean
        get() = battle?.state?.isBusy == true

    override fun start(folders: List<Path>, setup: BattleSetup, connectTimeout: Duration): Answer {
        val participants = try {
            folders.map(Participant::of)
        } catch (bad: BadInput) {
            return Answer("bad-input", message = bad.message)
        }
        var previous: Battle? = null
        val battle = synchronized(lock) {
            this.battle?.takeIf { it.state.isBusy }?.let {
                return Answer("battle-running", json(it), "A battle is already running. Stop it first, or wait for it to end.")
            }
            previous = this.battle
            Battle(participants, setup, now()).also { this.battle = it }
        }
        val runner = BattleRunner.create {
            embeddedServer()
            suppressServerOutput()
            botConnectTimeout(connectTimeout)
        }
        battle.runner = runner
        return try {
            val handle = runner.startBattleAsync(setup, participants.map { BotEntry.of(it.folder) })
            battle.handle = handle
            battle.serverUrl = runner.serverUrl
            battle.serverSecret = runner.controllerSecret
            handle.onTickEvent.on(battle) {
                battle.round = it.roundNumber
                battle.turn = it.turnNumber
            }
            handle.onRoundEnded.on(battle) {
                battle.standings = it.results
                battle.standingsRound = it.roundNumber
            }
            battle.state = BattleState.RUNNING
            thread(name = "battle", isDaemon = true) { follow(battle, runner, handle) }
            // A stop that came while the bots connected could not reach the battle before now.
            if (battle.stopRequested) handle.stop()
            Answer("started", json(battle))
        } catch (e: BattleException) {
            runCatching { runner.close() }
            val badInput = e.cause is IllegalArgumentException
            if (badInput) {
                // Nothing was started, for example because the game type needs more bots. The battle before stays the last one.
                battle.state = BattleState.FAILED // for a stop that waits for it
                synchronized(lock) { if (this.battle === battle) this.battle = previous }
                return Answer("bad-input", message = e.message)
            }
            battle.problem = problem(if (e.cancelled) "stopped-while-starting" else "not-started", e)
            end(battle, if (e.cancelled) BattleState.STOPPED else BattleState.FAILED)
            Answer(if (e.cancelled) "stopped" else "failed", json(battle), e.message)
        } catch (e: Exception) {
            // Whatever went wrong, the battle must not be left as starting, or no other battle could ever start.
            runCatching { runner.close() }
            battle.problem = problem("not-started", message = e.message ?: e.toString())
            end(battle, BattleState.FAILED)
            Answer("failed", json(battle), e.message)
        }
    }

    /** Waits for the battle to end, then stops its bots and its server. The state changes last, when nothing is left. */
    private fun follow(battle: Battle, runner: BattleRunner, handle: BattleHandle) {
        val following = java.util.concurrent.atomic.AtomicBoolean(true)
        val launcherEnded = java.util.concurrent.atomic.AtomicBoolean(false)
        thread(name = "battle-launcher-watch", isDaemon = true) {
            while (following.get()) {
                Thread.sleep(LAUNCHER_CHECK_MILLIS)
                if (following.get() && !runner.isLauncherRunning) {
                    // The booter stops its bots when it ends the usual way. One that was killed leaves them.
                    launcherEnded.set(true)
                    runner.stopLaunchedBots()
                    runCatching { handle.stop() }
                    return@thread
                }
            }
        }
        val state = try {
            battle.results = handle.awaitResults()
            BattleState.ENDED
        } catch (e: BattleException) {
            when {
                launcherEnded.get() -> {
                    battle.problem = problem("launcher-ended", message = "The program that starts the bots ended during the battle. The bots were stopped.")
                    BattleState.FAILED
                }
                battle.stopRequested -> BattleState.STOPPED
                else -> {
                    battle.problem = problem("battle-lost", e)
                    BattleState.FAILED
                }
            }
        }
        following.set(false)
        runCatching { handle.close() }
        runCatching { runner.close() }
        end(battle, state)
    }

    private fun end(battle: Battle, state: BattleState) {
        battle.ended = now()
        battle.state = state
        runCatching { home.writeLastBattle(json(battle)) }
    }

    override fun watched(): Watched? = battle?.takeIf { it.state == BattleState.RUNNING }?.let { battle ->
        battle.serverUrl?.let { url -> battle.serverSecret?.let { secret -> Watched(url, secret, battle.watchKey) } }
    }

    override fun status(): Answer = Answer("status", battle?.let(::json) ?: home.lastBattle())

    override fun stop(): Answer {
        val battle = battle?.takeIf { it.state.isBusy } ?: return Answer("no-battle-running", message = "No battle is running.")
        battle.stopRequested = true
        if (battle.state == BattleState.STARTING) battle.runner?.cancelStart() else battle.handle?.let { runCatching { it.stop() } }
        val limit = System.nanoTime() + STOP_LIMIT.toNanos()
        while (battle.state.isBusy && System.nanoTime() < limit) Thread.sleep(50)
        return if (battle.state.isBusy) Answer("not-finished", json(battle), "The battle has not stopped yet.") else Answer("stopped", json(battle))
    }

    override fun result(): Answer {
        val battle = battle?.let(::json) ?: home.lastBattle() ?: return Answer("no-battle", message = "No battle has been run.")
        return Answer(resultOutcome(battle), battle)
    }

    private fun problem(code: String, e: BattleException? = null, message: String? = null): JsonObject = buildJsonObject {
        put("code", code)
        put("message", message ?: e?.message.orEmpty())
        if (e != null && e.notConnected.isNotEmpty()) {
            putJsonArray("notConnected") {
                e.notConnected.distinct().forEach { add(buildJsonObject { put("name", it.name); put("version", it.version) }) }
            }
        }
        if (e != null && e.errorOutput.isNotEmpty()) putJsonArray("errors") { e.errorOutput.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
    }

    private fun json(battle: Battle): JsonObject = buildJsonObject {
        put("state", battle.state.text)
        put("startedAt", battle.started.toString())
        battle.ended?.let { put("endedAt", it.toString()) }
        put("round", battle.round)
        put("rounds", battle.setup.numberOfRounds)
        put("turn", battle.turn)
        putJsonArray("participants") {
            battle.participants.forEach {
                add(buildJsonObject {
                    put("name", it.name)
                    put("version", it.version)
                    put("folder", it.folder.toString())
                    put("hash", it.hash)
                    put("team", it.isTeam)
                })
            }
        }
        putJsonObject("standings") {
            put("afterRound", battle.standingsRound)
            put("rows", buildJsonArray { battle.standings.sortedBy { it.rank }.forEach { add(buildJsonObject { scores(it) }) } })
        }
        battle.results?.let { results -> putJsonArray("results") { results.results.sortedBy { it.rank }.forEach { add(buildJsonObject { scores(it) }) } } }
        battle.problem?.let { put("problem", it) }
        // The server of a battle is gone when the battle is over.
        battle.serverUrl?.takeIf { battle.state.isBusy }?.let { url -> putJsonObject("server") { put("url", url) } }
        putJsonObject("engine") {
            put("tankRoyaleVersion", Version.version)
            put("behaviorVersion", CURRENT_BEHAVIOR_VERSION)
        }
        putJsonObject("setup") {
            val setup = battle.setup
            put("gameType", setup.gameType.displayName)
            put("arenaWidth", setup.arenaWidth)
            put("arenaHeight", setup.arenaHeight)
            put("minNumberOfParticipants", setup.minNumberOfParticipants)
            put("maxNumberOfParticipants", setup.maxNumberOfParticipants)
            put("numberOfRounds", setup.numberOfRounds)
            put("gunCoolingRate", setup.gunCoolingRate)
            put("maxInactivityTurns", setup.maxInactivityTurns)
            put("turnTimeoutMicros", setup.turnTimeoutMicros)
            put("firstTurnTimeoutMicros", setup.firstTurnTimeoutMicros)
            put("readyTimeoutMicros", setup.readyTimeoutMicros)
            put("defaultTurnsPerSecond", setup.defaultTurnsPerSecond)
        }
    }

    private fun JsonObjectBuilder.scores(row: Results) = scores(
        row.rank, row.name, row.version, row.isTeam == true, row.totalScore, row.survival, row.lastSurvivorBonus, row.bulletDamage,
        row.bulletKillBonus, row.ramDamage, row.ramKillBonus, row.firstPlaces, row.secondPlaces, row.thirdPlaces,
    )

    private fun JsonObjectBuilder.scores(row: BotResult) = scores(
        row.rank, row.name, row.version, row.isTeam, row.totalScore, row.survival, row.lastSurvivorBonus, row.bulletDamage,
        row.bulletKillBonus, row.ramDamage, row.ramKillBonus, row.firstPlaces, row.secondPlaces, row.thirdPlaces,
    )

    @Suppress("LongParameterList")
    private fun JsonObjectBuilder.scores(
        rank: Int, name: String, version: String, team: Boolean, totalScore: Int, survival: Int, lastSurvivorBonus: Int, bulletDamage: Int,
        bulletKillBonus: Int, ramDamage: Int, ramKillBonus: Int, firstPlaces: Int, secondPlaces: Int, thirdPlaces: Int,
    ) {
        put("rank", rank)
        put("name", name)
        put("version", version)
        put("team", team)
        put("totalScore", totalScore)
        put("survival", survival)
        put("lastSurvivorBonus", lastSurvivorBonus)
        put("bulletDamage", bulletDamage)
        put("bulletKillBonus", bulletKillBonus)
        put("ramDamage", ramDamage)
        put("ramKillBonus", ramKillBonus)
        put("firstPlaces", firstPlaces)
        put("secondPlaces", secondPlaces)
        put("thirdPlaces", thirdPlaces)
    }

    companion object {
        private const val LAUNCHER_CHECK_MILLIS = 250L
        private val STOP_LIMIT: Duration = Duration.ofSeconds(15)

        /** What asking for the result of [battle] comes to. */
        fun resultOutcome(battle: JsonObject): String =
            when ((battle["state"] as? kotlinx.serialization.json.JsonPrimitive)?.content) {
                BattleState.ENDED.text -> "ended"
                BattleState.STOPPED.text -> "stopped"
                BattleState.FAILED.text -> "failed"
                else -> "not-finished"
            }
    }
}

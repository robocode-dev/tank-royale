package dev.robocode.tankroyale.runner

import dev.robocode.tankroyale.client.model.Features
import dev.robocode.tankroyale.client.model.GameEndedEvent
import dev.robocode.tankroyale.client.model.GamePausedEvent
import dev.robocode.tankroyale.client.model.Results
import java.time.Duration
import dev.robocode.tankroyale.common.rules.GameType
import dev.robocode.tankroyale.runner.internal.ServerConnection
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Unit tests for [BattleRunner] orchestration logic — configuration, conversion,
 * validation, and lifecycle. These tests do NOT connect to a real server.
 */
class BattleRunnerTest {

    private var runner: BattleRunner? = null

    @AfterEach
    fun cleanup() {
        runner?.close()
    }

    // -------------------------------------------------------------------------------------
    // GameSetup conversion (8.1)
    // -------------------------------------------------------------------------------------

    @Tag("Unit")
    @Test
    fun `toClientGameSetup converts classic preset correctly`() {
        val setup = BattleSetup.classic()
        val gs = BattleRunner.toClientGameSetup(setup)

        assertThat(gs.gameType).isEqualTo("classic")
        assertThat(gs.arenaWidth).isEqualTo(setup.arenaWidth)
        assertThat(gs.arenaHeight).isEqualTo(setup.arenaHeight)
        assertThat(gs.minNumberOfParticipants).isEqualTo(setup.minNumberOfParticipants)
        assertThat(gs.maxNumberOfParticipants).isEqualTo(setup.maxNumberOfParticipants)
        assertThat(gs.numberOfRounds).isEqualTo(setup.numberOfRounds)
        assertThat(gs.gunCoolingRate).isEqualTo(setup.gunCoolingRate)
        assertThat(gs.maxInactivityTurns).isEqualTo(setup.maxInactivityTurns)
        assertThat(gs.turnTimeout).isEqualTo(setup.turnTimeoutMicros)
        assertThat(gs.readyTimeout).isEqualTo(setup.readyTimeoutMicros)
        assertThat(gs.defaultTurnsPerSecond).isEqualTo(setup.defaultTurnsPerSecond)
        assertThat(gs.firstTurnTimeout).isEqualTo(setup.firstTurnTimeoutMicros)
    }

    @Tag("Unit")
    @Test
    fun `testPRO018_UnitPositive_copyRaisingTheTurnTimeoutNeverSendsAShorterFirstTurn`() {
        val setup = BattleSetup.classic().copy(turnTimeoutMicros = 500_000)
        val gs = BattleRunner.toClientGameSetup(setup)

        assertThat(gs.turnTimeout).isEqualTo(500_000)
        assertThat(gs.firstTurnTimeout).isEqualTo(500_000)
    }

    @Tag("Unit")
    @Test
    fun `toClientGameSetup forwards custom defaultTurnsPerSecond`() {
        val setup = BattleSetup.classic { defaultTurnsPerSecond = 5 }
        val gs = BattleRunner.toClientGameSetup(setup)

        assertThat(gs.defaultTurnsPerSecond).isEqualTo(5)
    }

    @Tag("Unit")
    @Test
    fun `toClientGameSetup converts 1v1 preset correctly`() {
        val setup = BattleSetup.oneVsOne { numberOfRounds = 3 }
        val gs = BattleRunner.toClientGameSetup(setup)

        assertThat(gs.gameType).isEqualTo("1v1")
        assertThat(gs.numberOfRounds).isEqualTo(3)
        assertThat(gs.minNumberOfParticipants).isEqualTo(2)
        assertThat(gs.maxNumberOfParticipants).isEqualTo(2)
    }

    @Tag("Unit")
    @Test
    fun `toClientGameSetup converts melee preset correctly`() {
        val setup = BattleSetup.melee()
        val gs = BattleRunner.toClientGameSetup(setup)

        assertThat(gs.gameType).isEqualTo("melee")
    }

    @Tag("Unit")
    @Test
    fun `toClientGameSetup converts custom preset correctly`() {
        val setup = BattleSetup.custom { arenaWidth = 1200; arenaHeight = 900 }
        val gs = BattleRunner.toClientGameSetup(setup)

        assertThat(gs.gameType).isEqualTo("custom")
        assertThat(gs.arenaWidth).isEqualTo(1200)
        assertThat(gs.arenaHeight).isEqualTo(900)
    }

    @Tag("Unit")
    @Test
    fun `toClientGameSetup sets all locked fields to false`() {
        val setup = BattleSetup.classic()
        val gs = BattleRunner.toClientGameSetup(setup)

        assertThat(gs.isArenaWidthLocked).isFalse()
        assertThat(gs.isArenaHeightLocked).isFalse()
        assertThat(gs.isMinNumberOfParticipantsLocked).isFalse()
        assertThat(gs.isMaxNumberOfParticipantsLocked).isFalse()
        assertThat(gs.isNumberOfRoundsLocked).isFalse()
        assertThat(gs.isGunCoolingRateLocked).isFalse()
        assertThat(gs.isMaxInactivityTurnsLocked).isFalse()
        assertThat(gs.isTurnTimeoutLocked).isFalse()
        assertThat(gs.isReadyTimeoutLocked).isFalse()
    }

    // -------------------------------------------------------------------------------------
    // -------------------------------------------------------------------------------------
    // captureServerOutput config (Builder)
    // -------------------------------------------------------------------------------------

    @Tag("Unit")
    @Test
    fun `default config has captureServerOutput true`() {
        runner = BattleRunner.create { embeddedServer() }
        assertThat(runner!!.config.captureServerOutput).isTrue()
    }

    @Tag("Unit")
    @Test
    fun `enableServerOutput sets captureServerOutput to true`() {
        runner = BattleRunner.create { embeddedServer(); enableServerOutput() }
        assertThat(runner!!.config.captureServerOutput).isTrue()
    }

    @Tag("Unit")
    @Test
    fun `suppressServerOutput sets captureServerOutput to false`() {
        runner = BattleRunner.create { embeddedServer(); suppressServerOutput() }
        assertThat(runner!!.config.captureServerOutput).isFalse()
    }

    @Tag("Unit")
    @Test
    fun `suppressServerOutput is chainable with other builder calls`() {
        runner = BattleRunner.create { embeddedServer().suppressServerOutput().enableIntentDiagnostics() }
        assertThat(runner!!.config.captureServerOutput).isFalse()
        assertThat(runner!!.config.intentDiagnosticsEnabled).isTrue()
    }

    @Tag("Unit")
    @Test
    fun `create with no arguments defaults captureServerOutput to true`() {
        runner = BattleRunner.create()
        assertThat(runner!!.config.captureServerOutput).isTrue()
    }

    // -------------------------------------------------------------------------------------
    // botConnectTimeout config (3.3)
    // -------------------------------------------------------------------------------------

    @Tag("Unit")
    @Test
    fun `default config has botConnectTimeoutMs of 30000`() {
        runner = BattleRunner.create { embeddedServer() }
        assertThat(runner!!.config.botConnectTimeoutMs).isEqualTo(30_000L)
    }

    @Tag("Unit")
    @Test
    fun `botConnectTimeout of 120 seconds sets botConnectTimeoutMs to 120000`() {
        runner = BattleRunner.create { embeddedServer(); botConnectTimeout(Duration.ofSeconds(120)) }
        assertThat(runner!!.config.botConnectTimeoutMs).isEqualTo(120_000L)
    }

    @Tag("Unit")
    @Test
    fun `botConnectTimeout of 500 milliseconds sets botConnectTimeoutMs to 500`() {
        runner = BattleRunner.create { embeddedServer(); botConnectTimeout(Duration.ofMillis(500)) }
        assertThat(runner!!.config.botConnectTimeoutMs).isEqualTo(500L)
    }

    @Tag("Unit")
    @Test
    fun `builder without botConnectTimeout preserves default of 30000`() {
        runner = BattleRunner.create { embeddedServer().suppressServerOutput() }
        assertThat(runner!!.config.botConnectTimeoutMs).isEqualTo(30_000L)
    }

    @Test
    @Tag("Unit")
    fun `behavior version is unpinned by default`() {
        runner = BattleRunner.create { embeddedServer() }

        assertThat(runner!!.config.requiredBehaviorVersion).isNull()
    }

    @Test
    @Tag("Unit")
    fun `requireBehaviorVersion stores a positive precondition`() {
        runner = BattleRunner.create { embeddedServer(); requireBehaviorVersion(7) }

        assertThat(runner!!.config.requiredBehaviorVersion).isEqualTo(7)
    }

    @Test
    @Tag("Unit")
    fun `requireBehaviorVersion rejects non-positive values`() {
        assertThatThrownBy { BattleRunner.create { requireBehaviorVersion(0) } }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("positive")
    }

    // -------------------------------------------------------------------------------------
    // Lifecycle (8.4)
    // -------------------------------------------------------------------------------------

    @Tag("Unit")
    @Test
    fun `close is idempotent`() {
        runner = BattleRunner.create { embeddedServer() }
        runner!!.close()
        runner!!.close() // should not throw
        runner = null // already closed
    }

    @Tag("Unit")
    @Test
    fun `startBattleAsync throws after close`() {
        runner = BattleRunner.create { embeddedServer() }
        runner!!.close()

        assertThatThrownBy {
            runner!!.startBattleAsync(BattleSetup.classic(), emptyList())
        }.isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("closed")

        runner = null // already closed
    }

    @Test
    @Tag("BR-047")
    fun `TwinDuel validates expanded team members and preserves config-less fallback`() {
        val team = listOf(
            BotIdentity("Member A", "1.0", "Author"),
            BotIdentity("Member B", "1.0", "Author"),
        )

        BattleRunner.validateParticipantCount(BattleSetup.twinDuel(), listOf(team, team))

        assertThatThrownBy {
            BattleRunner.validateParticipantCount(BattleSetup.twinDuel(), listOf(emptyList(), emptyList()))
        }.isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("only 2 provided")

        assertThatThrownBy {
            BattleRunner.validateParticipantCount(BattleSetup.twinDuel(), listOf(team, team, team))
        }.isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("At most 4 bots allowed, but 6 provided")
    }

    // -------------------------------------------------------------------------------------
    // BattleHandle — awaitResults (8.2)
    // -------------------------------------------------------------------------------------

    @Tag("Unit")
    @Test
    fun `BattleHandle awaitResults returns when game ends`() {
        val conn = ServerConnection("ws://localhost:9999", "secret")
        val closeLatch = CountDownLatch(1)

        val handle = BattleHandle(conn) { closeLatch.countDown() }

        // Simulate GameEndedEvent
        val event = GameEndedEvent(
            numberOfRounds = 5,
            results = listOf(
                Results(
                    id = 1, name = "Bot", version = "1.0", isTeam = false,
                    rank = 1, survival = 50, lastSurvivorBonus = 10,
                    bulletDamage = 200, bulletKillBonus = 30,
                    ramDamage = 15, ramKillBonus = 5,
                    totalScore = 310, firstPlaces = 5, secondPlaces = 0, thirdPlaces = 0
                ),
            )
        )

        // Fire event on a background thread
        Thread {
            Thread.sleep(100)
            conn.onGameEnded(event)
        }.start()

        val results = handle.awaitResults()
        assertThat(results.numberOfRounds).isEqualTo(5)
        assertThat(results.results).hasSize(1)
        assertThat(results.results[0].name).isEqualTo("Bot")

        handle.close()
        assertThat(closeLatch.await(1, TimeUnit.SECONDS)).isTrue()
    }

    @Tag("Unit")
    @Test
    fun `BattleHandle awaitResults throws on game abort`() {
        val conn = ServerConnection("ws://localhost:9999", "secret")
        val handle = BattleHandle(conn) {}

        // Fire abort on a background thread
        Thread {
            Thread.sleep(100)
            conn.onGameAborted(dev.robocode.tankroyale.client.model.GameAbortedEvent)
        }.start()

        assertThatThrownBy { handle.awaitResults() }
            .isInstanceOf(BattleException::class.java)
            .hasMessageContaining("aborted")

        handle.close()
    }

    @Tag("Unit")
    @Test
    fun `BattleHandle close unsubscribes event handlers`() {
        val conn = ServerConnection("ws://localhost:9999", "secret")
        val handle = BattleHandle(conn) {}

        handle.close()

        // Fire event after close — should not affect handle
        conn.onGameEnded(
            GameEndedEvent(
                numberOfRounds = 1,
                results = emptyList()
            )
        )
        // No assertion needed — just verifying no exceptions
    }

    // -------------------------------------------------------------------------------------
    // BattleHandle — serverFeatures and debug/breakpoint control (6.8 / 6.9)
    // -------------------------------------------------------------------------------------

    @Tag("Unit")
    @Test
    fun `BattleHandle serverFeatures returns null when no handshake received`() {
        val conn = ServerConnection("ws://localhost:9999", "secret")
        val handle = BattleHandle(conn) {}

        assertThat(handle.serverFeatures).isNull()

        handle.close()
    }

    @Tag("Unit")
    @Test
    fun `BattleHandle serverFeatures reflects Features set on connection`() {
        val conn = ServerConnection("ws://localhost:9999", "secret")
        conn.serverFeatures.set(Features(debugMode = true, breakpointMode = true))
        val handle = BattleHandle(conn) {}

        assertThat(handle.serverFeatures?.debugMode).isTrue()
        assertThat(handle.serverFeatures?.breakpointMode).isTrue()

        handle.close()
    }

    @Tag("Unit")
    @Test
    fun `BattleHandle onGamePaused delivers pauseCause from event`() {
        val conn = ServerConnection("ws://localhost:9999", "secret")
        val handle = BattleHandle(conn) {}
        val owner = Any()
        var receivedCause: String? = "not-set"
        val latch = CountDownLatch(1)

        handle.onGamePaused.on(owner) { event ->
            receivedCause = event.pauseCause
            latch.countDown()
        }

        conn.onGamePaused(GamePausedEvent(pauseCause = "debug_step"))

        assertThat(latch.await(1, TimeUnit.SECONDS)).isTrue()
        assertThat(receivedCause).isEqualTo("debug_step")

        handle.close()
    }
}

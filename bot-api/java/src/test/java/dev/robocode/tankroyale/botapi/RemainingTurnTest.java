package dev.robocode.tankroyale.botapi;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import test_utils.MockedServer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * What is left of a turn of the gun and radar when the parts below carry them (TURN-004). The .NET and Python twins are
 * RemainingTurnTest.cs and test_remaining_turn.py, and the TypeScript twin is RemainingTurn.test.ts.
 */
@Tag("Unit")
@Tag("CMD")
@Tag("TR-API-CMD-004")
class RemainingTurnTest extends AbstractBotTest {

    /** Turns the gun 45 degrees and the radar 100, and tells what is left after one turn. */
    private static class TurningBot extends Bot {
        private final boolean independent;
        final CompletableFuture<double[]> remaining = new CompletableFuture<>();

        TurningBot(boolean independent) {
            super(botInfo, MockedServer.getServerUrl());
            this.independent = independent;
        }

        @Override
        public void run() {
            setAdjustGunForBodyTurn(independent);
            setAdjustRadarForBodyTurn(independent);
            setAdjustRadarForGunTurn(independent);
            setTurnGunLeft(45);
            setTurnRadarLeft(100);
            double direction = getDirection();
            while (isRunning() && getDirection() == direction) go(); // the mocked server turns the bot one turn late
            remaining.complete(new double[]{getGunTurnRemaining(), getRadarTurnRemaining()});
        }
    }

    private double[] remainingAfterOneTurn(boolean independent) throws Exception {
        // The body turned 10 degrees, and all motors turned at full speed
        server.setTurnIncrement(10);
        server.setGunTurnIncrement(30);
        server.setRadarTurnIncrement(75);

        var bot = new TurningBot(independent);
        server.resetBotIntentLatch();
        startAsync(bot);
        server.continueBotIntent();
        awaitBotIntent();

        assertThat(server.getBotIntent().getGunTurnRate()).isEqualTo(30);
        assertThat(server.getBotIntent().getRadarTurnRate()).isEqualTo(75);
        assertThat(awaitCondition(() -> {
            server.continueBotIntent();
            return bot.remaining.isDone();
        }, 5000)).isTrue();
        return bot.remaining.get();
    }

    @Test
    void what_the_body_and_gun_carry_does_not_count_as_turning() throws Exception {
        assertThat(remainingAfterOneTurn(false)).containsExactly(new double[]{25, 55}, within(1e-6));
    }

    /** Changes the settings after its first turn, and is so late that the next turn is over before it sends them. */
    private static class LateBot extends Bot {
        private final boolean stops;
        final CompletableFuture<Void> late = new CompletableFuture<>();
        final CompletableFuture<double[]> remaining = new CompletableFuture<>();

        LateBot() {
            this(false);
        }

        LateBot(boolean stops) {
            super(botInfo, MockedServer.getServerUrl());
            this.stops = stops;
        }

        @Override
        public void run() {
            setTurnGunLeft(45);
            setTurnRadarLeft(100);
            go();
            setAdjustGunForBodyTurn(true);
            setAdjustRadarForBodyTurn(true);
            setAdjustRadarForGunTurn(true);
            if (stops) setStop();
            late.complete(null);
            while (isRunning() && (getGunTurnRemaining() == 45 || getRadarTurnRemaining() == 100)) Thread.onSpinWait();
            if (stops) {
                setResume();
                go();
            }
            remaining.complete(new double[]{getGunTurnRemaining(), getRadarTurnRemaining()});
        }
    }

    @Test
    void a_late_bot_counts_with_the_settings_it_sent_for_the_turn() throws Exception {
        var bot = new LateBot();
        startAsync(bot);
        server.continueBotIntent();
        bot.late.get(5, TimeUnit.SECONDS);
        // The body turned 10 degrees, and all motors turned at full speed
        server.setBotStateAndAwaitTick(null, null, null,
                MockedServer.BOT_DIRECTION + 10, MockedServer.BOT_GUN_DIRECTION + 30, MockedServer.BOT_RADAR_DIRECTION + 75);

        assertThat(bot.remaining.get(5, TimeUnit.SECONDS)).containsExactly(new double[]{25, 55}, within(1e-6));
    }

    @Test
    void what_the_server_tells_was_made_counts() throws Exception {
        var bot = new LateBot();
        startAsync(bot);
        server.continueBotIntent();
        bot.late.get(5, TimeUnit.SECONDS);
        // Neither the settings that were sent nor the current ones fit what the server tells
        server.setTurnMade(5, 7);
        server.setBotStateAndAwaitTick(null, null, null,
                MockedServer.BOT_DIRECTION + 10, MockedServer.BOT_GUN_DIRECTION + 30, MockedServer.BOT_RADAR_DIRECTION + 75);

        assertThat(bot.remaining.get(5, TimeUnit.SECONDS)).containsExactly(new double[]{40, 93}, within(1e-6));
    }

    @Test
    void what_was_made_while_the_bot_was_stopped_counts_when_it_resumes() throws Exception {
        var bot = new LateBot(true);
        startAsync(bot);
        server.continueBotIntent();
        bot.late.get(5, TimeUnit.SECONDS);
        // The turn that ends after the bot has stopped, and then the first turn after it has resumed
        server.setTurnMade(5, 7);
        server.setBotStateAndAwaitTick(null, null, null,
                MockedServer.BOT_DIRECTION + 10, MockedServer.BOT_GUN_DIRECTION + 30, MockedServer.BOT_RADAR_DIRECTION + 75);
        assertThat(awaitCondition(() -> {
            server.continueBotIntent();
            return bot.remaining.isDone();
        }, 5000)).isTrue();

        assertThat(bot.remaining.get()).containsExactly(new double[]{35, 86}, within(1e-6));
    }

    @Test
    void the_whole_turn_of_independent_parts_counts() throws Exception {
        assertThat(remainingAfterOneTurn(true)).containsExactly(new double[]{15, 25}, within(1e-6));
    }
}

package dev.robocode.tankroyale.botapi;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import test_utils.MockedServer;

import java.util.concurrent.CompletableFuture;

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

    @Test
    void the_whole_turn_of_independent_parts_counts() throws Exception {
        assertThat(remainingAfterOneTurn(true)).containsExactly(new double[]{15, 25}, within(1e-6));
    }
}

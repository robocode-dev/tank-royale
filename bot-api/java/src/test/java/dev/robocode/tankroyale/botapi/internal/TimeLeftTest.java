package dev.robocode.tankroyale.botapi.internal;

import dev.robocode.tankroyale.botapi.GameSetup;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TimeLeftTest {

    private static final GameSetup SETUP = new GameSetup("classic", 800, 600, 10, 0.1, 450, 30_007, 1_000_003, 300_011);

    @Test
    @Tag("PRO-019")
    void testPRO019_UnitPositive_timeLeftInTurn1IsCountedFromTheFirstTurnTimeout() {
        assertThat(BaseBotInternals.timeLeftMicros(SETUP, 1, 100_000)).isEqualTo(200_011);
    }

    @Test
    @Tag("PRO-019")
    void testPRO019_UnitNegative_timeLeftInLaterTurnsIsCountedFromTheTurnTimeout() {
        assertThat(BaseBotInternals.timeLeftMicros(SETUP, 2, 10_000)).isEqualTo(20_007);
        assertThat(BaseBotInternals.timeLeftMicros(SETUP, 2, 100_000)).isZero();
    }
}

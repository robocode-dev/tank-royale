package dev.robocode.tankroyale.botapi.internal;

import dev.robocode.tankroyale.botapi.BotInfo;
import dev.robocode.tankroyale.botapi.GameSetup;
import dev.robocode.tankroyale.botapi.IBaseBot;
import dev.robocode.tankroyale.botapi.events.TickEvent;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Drives the time left that {@code BaseBot.getTimeLeft()} returns, with a tick that started a known time ago.
 */
class TimeLeftTest {

    private static final int TURN_TIMEOUT = 30_007;
    private static final int FIRST_TURN_TIMEOUT = 300_011;

    private static BaseBotInternals internalsInTurn(int turnNumber, int roundNumber, long elapsedMicros) {
        var internals = new BaseBotInternals(baseBotProxy(), botInfo(), null, null);
        internals.setGameSetup(
                new GameSetup("classic", 800, 600, 10, 0.1, 450, TURN_TIMEOUT, 1_000_003, FIRST_TURN_TIMEOUT));
        internals.setTickEvent(new TickEvent(turnNumber, roundNumber, null, List.of(), List.of()));
        internals.setTickStartNanoTime(System.nanoTime() - elapsedMicros * 1000);
        return internals;
    }

    @Test
    @Tag("PRO-019")
    void testPRO019_UnitPositive_timeLeftInTurn1OfEveryRoundIsCountedFromTheFirstTurnTimeout() {
        // 100 ms into turn 1 there is still most of the first-turn timeout left, far more than a whole turn timeout
        int round1 = internalsInTurn(1, 1, 100_000).getTimeLeft();
        assertThat(round1).isGreaterThan(TURN_TIMEOUT).isLessThanOrEqualTo(FIRST_TURN_TIMEOUT - 100_000);

        int round3 = internalsInTurn(1, 3, 100_000).getTimeLeft();
        assertThat(round3).isGreaterThan(TURN_TIMEOUT).isLessThanOrEqualTo(FIRST_TURN_TIMEOUT - 100_000);
    }

    @Test
    @Tag("PRO-019")
    void testPRO019_UnitNegative_timeLeftInLaterTurnsIsCountedFromTheTurnTimeout() {
        assertThat(internalsInTurn(2, 1, 10_000).getTimeLeft()).isBetween(0, TURN_TIMEOUT - 10_000);
        assertThat(internalsInTurn(5, 1, 100_000).getTimeLeft()).isZero();
    }

    private static BotInfo botInfo() {
        return BotInfo.builder()
                .setName("TimeLeftTest")
                .setVersion("1.0")
                .addAuthor("Test")
                .addGameType("classic")
                .build();
    }

    private static IBaseBot baseBotProxy() {
        return (IBaseBot) Proxy.newProxyInstance(
                IBaseBot.class.getClassLoader(),
                new Class<?>[]{IBaseBot.class},
                (proxy, method, args) -> {
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) return false;
                    if (type == int.class) return 0;
                    if (type == long.class) return 0L;
                    if (type == double.class) return 0.0;
                    return null;
                });
    }
}

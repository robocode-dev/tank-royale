package dev.robocode.tankroyale.botapi;

import dev.robocode.tankroyale.botapi.events.TickEvent;
import dev.robocode.tankroyale.botapi.internal.BaseBotInternals;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import test_utils.MockedServer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A bot goes on only when the Bot API has counted the turn, also when its thread wakes while that is going on (MOVE-009).
 * The .NET and Python twins are TurnCountedTest.cs and test_turn_counted.py. TypeScript has no twin, because the bot and its
 * ticks share one thread there.
 */
@Tag("Unit")
@Tag("CMD")
@Tag("TR-API-CMD-006")
class TurnCountedTest extends AbstractBotTest {

    /** Turns the radar 100 degrees, and tells what is left after one turn. */
    private static class RadarBot extends Bot {
        final CompletableFuture<Double> remaining = new CompletableFuture<>();

        RadarBot() {
            super(botInfo, MockedServer.getServerUrl());
        }

        @Override
        public void run() {
            setTurnRadarLeft(100);
            pause(400); // time enough for the Bot API to count the turn if it has not done so yet
            go();
            remaining.complete(getRadarTurnRemaining());
        }
    }

    private static void pause(int milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Wakes the bot's thread when the Bot API has the tick of a turn, and lets it take its time before it counts the turn. */
    private static void wakeBeforeCounting(Bot bot, int turnNumber) throws Exception {
        var getHandlers = BaseBotInternals.class.getDeclaredMethod("getInstantEventHandlers");
        getHandlers.setAccessible(true);
        var handlers = getHandlers.invoke(bot.baseBotInternals);
        var onNextTurn = handlers.getClass().getDeclaredField("onNextTurn");
        onNextTurn.setAccessible(true);
        var monitorField = BaseBotInternals.class.getDeclaredField("nextTurnMonitor");
        monitorField.setAccessible(true);
        var monitor = monitorField.get(bot.baseBotInternals);

        Consumer<TickEvent> wake = tick -> {
            if (tick.getTurnNumber() != turnNumber) return;
            synchronized (monitor) {
                monitor.notifyAll();
            }
            pause(200);
        };
        var subscribe = onNextTurn.getType().getDeclaredMethod("subscribe", Consumer.class, int.class);
        subscribe.setAccessible(true);
        subscribe.invoke(onNextTurn.get(handlers), wake, 120); // before the turn is counted
    }

    private void assertRadarTurnIsKept(int slowTurnNumber) throws Exception {
        var bot = new RadarBot();
        wakeBeforeCounting(bot, slowTurnNumber);
        server.setTurnMade(0, 75);
        startAsync(bot);
        server.continueBotIntent();
        awaitBotIntent();
        assertThat(server.getBotIntent().getRadarTurnRate()).isEqualTo(75);
        assertThat(bot.remaining.get(5, TimeUnit.SECONDS)).isEqualTo(25);
    }

    @Test
    void orders_given_at_the_start_of_run_are_not_lost() throws Exception {
        assertRadarTurnIsKept(1);
    }

    @Test
    void the_turn_is_counted_when_go_returns() throws Exception {
        assertRadarTurnIsKept(2);
    }
}

package dev.robocode.tankroyale.botapi;

import dev.robocode.tankroyale.botapi.events.*;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Makes blocking calls in the handlers that run when the bot has no turn to take. Such a call ends its handler, and
 * nothing else (EVH-004). The .NET and Python twins are BlockingCallOutsideTurnTest.cs and
 * test_blocking_call_outside_turn.py, and the TypeScript twin is in BotLifecycle.test.ts.
 */
@Tag("Unit")
@Tag("TCK")
@Tag("TR-API-TCK-025")
@Timeout(20)
class BlockingCallOutsideTurnTest extends AbstractBotTest {

    private final List<String> trace = new CopyOnWriteArrayList<>();
    private final CountDownLatch stopped = new CountDownLatch(1);

    @Test
    void blocking_call_when_a_round_ends_keeps_the_last_events_and_the_next_round() throws Exception {
        startBot("round ended");

        server.sendRawText(tick(1, 100, "{\"type\":\"WonRoundEvent\",\"turnNumber\":100}"));
        server.sendRawText("{\"type\":\"RoundEndedEventForBot\",\"roundNumber\":1,\"turnNumber\":100}");
        startRound2();

        awaitTrace("tick in run 2");
        assertThat(trace).containsSubsequence("round ended", "won round", "tick in run 2");
        assertThat(trace).doesNotContain("not reached");
    }

    @Test
    void blocking_call_when_a_game_ends_keeps_the_last_events_and_the_next_game() throws Exception {
        startBot("game ended");

        server.sendRawText(tick(1, 100, "{\"type\":\"WonRoundEvent\",\"turnNumber\":100}"));
        server.sendRawText("{\"type\":\"GameEndedEventForBot\",\"numberOfRounds\":1,\"results\":" + RESULTS + "}");
        startNextGame();

        awaitTrace("tick in run 2");
        assertThat(trace).containsSubsequence("game ended", "won round", "game started", "tick in run 2");
        assertThat(trace).doesNotContain("not reached");
    }

    @Test
    void blocking_call_when_the_next_game_starts_keeps_that_game() throws Exception {
        startBot("game started");
        server.sendRawText("{\"type\":\"GameEndedEventForBot\",\"numberOfRounds\":1,\"results\":" + RESULTS + "}");
        awaitTrace("game ended");
        trace.clear();

        startNextGame();

        awaitTrace("tick in run 2");
        assertThat(trace).containsSubsequence("game started", "tick in run 2");
        assertThat(trace).doesNotContain("not reached");
    }

    @Test
    void blocking_call_when_the_connection_is_lost_lets_the_bot_stop() throws Exception {
        startBot("disconnected");

        server.sendRawText(tick(1, 100, "{\"type\":\"WonRoundEvent\",\"turnNumber\":100}"));
        awaitTrace("tick 100 received");
        server.closeConnections();

        assertThat(stopped.await(5, TimeUnit.SECONDS)).as("start() returns").isTrue();
        assertThat(trace).containsSubsequence("disconnected", "won round");
        assertThat(trace).doesNotContain("not reached");
    }

    /** Starts a bot that makes a blocking call in the given handler, and waits until it runs. */
    private void startBot(String blockingHandler) throws Exception {
        var bot = new TracingBot(blockingHandler);
        var starter = new Thread(() -> {
            bot.start();
            stopped.countDown();
        });
        starter.setDaemon(true);
        starter.start();
        awaitTrace("run 1");
    }

    private void startNextGame() {
        server.continueBotIntent(); // the blocking call sends an intent, and the server takes one message at a time
        server.sendRawText(GAME_STARTED); // the server starts a round when the bot is ready
    }

    private void startRound2() {
        server.sendRawText("{\"type\":\"RoundStartedEvent\",\"roundNumber\":2}");
        server.sendRawText(tick(2, 1, ""));
    }

    private void awaitTrace(String entry) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!trace.contains(entry) && System.nanoTime() < deadline) {
            Thread.sleep(5);
        }
        assertThat(trace).contains(entry);
    }

    /** Leaves the events in the queue in its first run, and plays in the next. */
    private class TracingBot extends Bot {
        private final String blockingHandler;
        private volatile int runs;

        TracingBot(String blockingHandler) {
            super(botInfo, server.getServerUri());
            this.blockingHandler = blockingHandler;
        }

        private void handle(String handler) {
            trace.add(handler);
            if (handler.equals(blockingHandler) && hasTurn()) {
                go(); // ends the handler, because the bot has no turn to take
                trace.add("not reached");
            }
        }

        /** Before the first turn, a blocking call sends the intent and returns. */
        private boolean hasTurn() {
            try {
                return getTurnNumber() >= 0;
            } catch (BotException e) {
                return false;
            }
        }

        @Override
        public void run() {
            trace.add("run " + ++runs);
            if (runs == 1) {
                try {
                    while (getTurnNumber() != 100) Thread.sleep(1);
                    trace.add("tick 100 received");
                    Thread.sleep(10_000);
                } catch (InterruptedException e) {
                    return; // the round is over
                }
            }
            while (isRunning()) go();
        }

        @Override
        public void onTick(TickEvent e) {
            trace.add("tick in run " + runs);
        }

        @Override
        public void onWonRound(WonRoundEvent e) {
            trace.add("won round");
        }

        @Override
        public void onRoundEnded(RoundEndedEvent e) {
            handle("round ended");
        }

        @Override
        public void onGameStarted(GameStartedEvent e) {
            handle("game started");
        }

        @Override
        public void onGameEnded(GameEndedEvent e) {
            handle("game ended");
        }

        @Override
        public void onDisconnected(DisconnectedEvent e) {
            handle("disconnected");
        }
    }

    private static String tick(int round, int turn, String events) {
        return "{\"type\":\"TickEventForBot\",\"roundNumber\":" + round + ",\"turnNumber\":" + turn
                + ",\"botState\":{\"isDroid\":false,\"energy\":100,\"x\":100,\"y\":100,\"direction\":0,\"gunDirection\":0,"
                + "\"radarDirection\":0,\"radarSweep\":0,\"speed\":0,\"turnRate\":0,\"gunTurnRate\":0,\"radarTurnRate\":0,"
                + "\"gunHeat\":0,\"enemyCount\":1,\"isDebuggingEnabled\":false},\"bulletStates\":[],\"events\":[" + events + "]}";
    }

    private static final String RESULTS = "{\"rank\":1,\"survival\":0,\"lastSurvivorBonus\":0,\"bulletDamage\":0,"
            + "\"bulletKillBonus\":0,\"ramDamage\":0,\"ramKillBonus\":0,\"totalScore\":0,\"firstPlaces\":0,"
            + "\"secondPlaces\":0,\"thirdPlaces\":0}";

    private static final String GAME_STARTED = "{\"type\":\"GameStartedEventForBot\",\"myId\":1,\"teammateIds\":[],"
            + "\"startX\":0,\"startY\":0,\"startDirection\":0,\"gameSetup\":{\"gameType\":\"classic\",\"arenaWidth\":800,"
            + "\"arenaHeight\":600,\"numberOfRounds\":2,\"gunCoolingRate\":0.1,\"maxInactivityTurns\":450,"
            + "\"turnTimeout\":30000,\"readyTimeout\":1000000}}";
}

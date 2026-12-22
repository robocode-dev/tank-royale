package dev.robocode.tankroyale.botapi.internal;

import dev.robocode.tankroyale.botapi.BaseBot;
import dev.robocode.tankroyale.botapi.Bot;
import dev.robocode.tankroyale.botapi.BotInfo;
import dev.robocode.tankroyale.botapi.events.ScannedBotEvent;
import dev.robocode.tankroyale.botapi.events.TickEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import test_utils.MockedServer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Interrupts the handlers of a bot that runs on its own thread, through its own blocking calls. The shared scenarios
 * cover the event queue alone. The .NET and Python twins are InterruptibleHandlerTest.cs and
 * test_interruptible_handler.py.
 */
@Tag("EVT")
@Timeout(20)
class InterruptibleHandlerTest {

    private static final int HANDLERS = 5;

    private MockedServer server;

    @BeforeEach
    void setUp() {
        server = new MockedServer();
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    @Tag("TR-API-EVT-012")
    void interruptible_handler_ends_at_its_blocking_call() throws Exception {
        assertThat(traceOf(bot -> {
            bot.setInterruptible(true);
            bot.go();
        })).allMatch(entry -> entry.startsWith("begin"));
    }

    @Test
    @Tag("TR-API-EVT-012")
    void handler_that_is_not_interruptible_runs_to_its_end() throws Exception {
        assertThatEveryHandlerEnds(traceOf(Bot::go));
    }

    @Test
    @Tag("TR-API-EVT-013")
    void scan_handler_ends_at_its_rescan() throws Exception {
        assertThat(traceOf(Bot::rescan)).allMatch(entry -> entry.startsWith("begin"));
    }

    @Test
    @Tag("TR-API-EVT-013")
    void scan_handler_is_not_interruptible_after_its_rescan() throws Exception {
        // The first scan after the rescan would interrupt it, so the rescan is made in a turn without a scan
        assertThatEveryHandlerEnds(traceOf(bot -> {
            ((ScannedEveryTurnBot) bot).skipScans = 1;
            bot.rescan();
            bot.go();
        }));
    }

    private static void assertThatEveryHandlerEnds(List<String> trace) {
        for (int i = 0; i + 1 < trace.size(); i += 2) {
            assertThat(trace.get(i)).startsWith("begin");
            assertThat(trace.get(i + 1)).isEqualTo(trace.get(i).replace("begin", "end"));
        }
    }

    private List<String> traceOf(Consumer<Bot> blockingCall) throws Exception {
        var bot = new ScannedEveryTurnBot(blockingCall);
        var starter = new Thread(bot::start);
        starter.setDaemon(true);
        starter.start();
        while (bot.trace.stream().filter(entry -> entry.startsWith("begin")).count() < HANDLERS) {
            server.continueBotIntent();
            Thread.sleep(5);
        }
        return new ArrayList<>(bot.trace);
    }

    /** Is scanned in every turn from a given one, and records how far each scan handler gets. */
    private static class ScannedEveryTurnBot extends Bot {
        // The mocked servers of .NET and Python send scans of turn 1 in every turn; those are too old from here on
        private static final int FIRST_TURN = 5;

        final List<String> trace = new CopyOnWriteArrayList<>();
        final Consumer<Bot> blockingCall;
        final BaseBotInternals internals;
        volatile int skipScans;

        ScannedEveryTurnBot(Consumer<Bot> blockingCall) throws ReflectiveOperationException {
            super(BotInfo.builder().setName("TestBot").setVersion("1.0").addAuthor("Author").addGameType("classic").build(),
                    MockedServer.getServerUrl());
            this.blockingCall = blockingCall;
            var field = BaseBot.class.getDeclaredField("baseBotInternals");
            field.setAccessible(true);
            internals = (BaseBotInternals) field.get(this);
        }

        @Override
        public void run() {
            while (isRunning()) {
                go();
            }
        }

        @Override
        public void onTick(TickEvent e) {
            if (skipScans > 0) {
                skipScans--;
            } else if (e.getTurnNumber() >= FIRST_TURN) {
                internals.addEvent(new ScannedBotEvent(e.getTurnNumber(), 1, 2, 100, 0, 0, 0, 0));
            }
        }

        @Override
        public void onScannedBot(ScannedBotEvent e) {
            if (e.getTurnNumber() < FIRST_TURN) return;
            trace.add("begin " + e.getTurnNumber());
            blockingCall.accept(this);
            trace.add("end " + e.getTurnNumber());
        }
    }
}

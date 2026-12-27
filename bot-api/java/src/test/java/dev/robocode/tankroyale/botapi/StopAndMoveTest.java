package dev.robocode.tankroyale.botapi;

import dev.robocode.tankroyale.botapi.events.SkippedTurnEvent;
import dev.robocode.tankroyale.schema.BotHitBotEvent;
import dev.robocode.tankroyale.schema.BotHitWallEvent;
import dev.robocode.tankroyale.schema.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import test_utils.MockedServer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What is left of a move, which maximum counts, and what a bot does while it is stopped and when it resumes
 * (MOVE-002, MOVE-003, MOVE-004, MOVE-006). The
 * .NET and Python twins are StopAndMoveTest.cs and test_stop_and_move.py, and the TypeScript twin is StopAndMove.test.ts.
 */
@Tag("Unit")
@Tag("CMD")
@Tag("TR-API-CMD-005")
class StopAndMoveTest extends AbstractBotTest {

    /** Does in its own thread what the test asks for. */
    private static class SteppedBot extends Bot {
        private final LinkedBlockingQueue<Runnable> steps = new LinkedBlockingQueue<>();

        SteppedBot() {
            super(botInfo, MockedServer.getServerUrl());
        }

        @Override
        public void run() {
            while (isRunning()) {
                try {
                    var step = steps.poll(10, TimeUnit.MILLISECONDS);
                    if (step != null) step.run();
                } catch (InterruptedException e) {
                    return;
                }
            }
        }

        void step(Runnable step) throws Exception {
            var done = new CompletableFuture<Void>();
            steps.add(() -> {
                try {
                    step.run();
                    done.complete(null);
                } catch (Throwable t) {
                    done.completeExceptionally(t);
                    throw t;
                }
            });
            done.get(5, TimeUnit.SECONDS);
        }
    }

    private SteppedBot bot;
    private double direction = MockedServer.BOT_DIRECTION;

    @BeforeEach
    void startBot() throws Exception {
        bot = new SteppedBot();
        server.setTurnMade(0, 0);
        startAsync(bot);
        bot.step(() -> { });
    }

    /** The bot sends its orders, and the server makes a turn with them. */
    private void turn(double speed, double bodyTurn, double gunTurn, double radarTurn) throws Exception {
        direction += bodyTurn;
        server.setTurnMade(gunTurn, radarTurn);
        server.setInitialBotState(null, null, speed, direction, null, null);
        server.continueBotIntent();
        bot.step(bot::go);
    }

    private void turn(double speed) throws Exception {
        turn(speed, 0, 0, 0);
    }

    /** The server makes a turn with the orders that the bot sent last, because the bot is late. */
    private void lateTurn(double speed, double gunTurn) throws Exception {
        int turnNumber = bot.getTurnNumber() + 1;
        server.setTurnMade(gunTurn, 0);
        server.setBotStateAndAwaitTick(null, null, speed, direction, null, null);
        // The bot takes one message at a time, so it is done with the tick when it has the next message
        server.sendRaw("{\"type\":\"SkippedTurnEvent\",\"turnNumber\":" + turnNumber + "}");
        bot.step(() -> assertThat(awaitCondition(() -> bot.getTurnNumber() == turnNumber
                && bot.getEvents().stream().anyMatch(SkippedTurnEvent.class::isInstance), 4000)).isTrue());
    }

    private void assertRemaining(double distance, double turn, double gunTurn, double radarTurn) {
        assertThat(new double[]{bot.getDistanceRemaining(), bot.getTurnRemaining(), bot.getGunTurnRemaining(),
                bot.getRadarTurnRemaining()}).containsExactly(distance, turn, gunTurn, radarTurn);
    }

    private void assertSent(double speed, double turnRate, double gunTurnRate, double radarTurnRate) {
        var intent = server.getBotIntent();
        assertThat(new double[]{intent.getTargetSpeed(), intent.getTurnRate(), intent.getGunTurnRate(),
                intent.getRadarTurnRate()}).containsExactly(speed, turnRate, gunTurnRate, radarTurnRate);
    }

    private void moveAndTurn() throws Exception {
        bot.step(() -> {
            bot.setForward(100);
            bot.setTurnLeft(45);
            bot.setTurnGunLeft(90);
            bot.setTurnRadarLeft(200);
        });
        turn(1, 10, 20, 45);
        assertRemaining(99, 35, 70, 155);
    }

    @Test
    void the_distance_is_reduced_by_the_speed_in_each_turn() throws Exception {
        bot.step(() -> bot.setForward(4));
        turn(1);
        assertRemaining(3, 0, 0, 0);
        turn(2);
        assertRemaining(1, 0, 0, 0);
        turn(1);
        assertRemaining(0, 0, 0, 0);
        turn(0);
        assertRemaining(0, 0, 0, 0);
    }

    @Test
    void nothing_is_left_when_the_bot_drove_past_its_goal_and_stands_still() throws Exception {
        bot.step(() -> bot.setForward(100));
        turn(8);
        bot.step(() -> bot.setForward(1));
        turn(6);
        turn(4);
        turn(2);
        assertRemaining(-11, 0, 0, 0);
        turn(0);
        assertRemaining(0, 0, 0, 0);
        turn(0);
        assertSent(0, 0, 0, 0);
    }

    @Test
    void a_turn_made_before_the_server_knew_of_a_move_does_not_count() throws Exception {
        bot.step(() -> bot.setForward(100));
        turn(1);
        bot.step(() -> bot.setForward(50));
        lateTurn(2, 0);
        turn(3);
        assertRemaining(47, 0, 0, 0);
    }

    @Test
    void the_last_maximum_speed_counts_for_a_move() throws Exception {
        turn(0);
        bot.step(() -> {
            bot.setMaxSpeed(0);
            bot.setForward(100);
            bot.setMaxSpeed(8);
        });
        turn(1);
        assertSent(1, 0, 0, 0);
        turn(2);
        turn(3);
        bot.step(() -> {
            bot.setForward(100);
            bot.setMaxSpeed(2);
        });
        turn(2);
        assertSent(2, 0, 0, 0);
        bot.step(() -> {
            bot.setForward(Double.POSITIVE_INFINITY);
            bot.setMaxSpeed(5);
        });
        turn(3);
        assertSent(5, 0, 0, 0);
        bot.step(() -> bot.setMaxSpeed(2));
        turn(2);
        assertSent(2, 0, 0, 0);
    }

    @Test
    void the_last_maximums_count_for_a_target_speed_and_turns() throws Exception {
        bot.step(() -> {
            bot.setTargetSpeed(8);
            bot.setTurnLeft(90);
            bot.setTurnGunLeft(90);
            bot.setTurnRadarLeft(90);
            bot.setMaxSpeed(1);
            bot.setMaxTurnRate(2);
            bot.setMaxGunTurnRate(3);
            bot.setMaxRadarTurnRate(4);
        });
        turn(0);
        assertSent(1, 2, 3, 4);
        bot.step(() -> {
            bot.setTargetSpeed(-8);
            bot.setTurnRate(-10);
            bot.setGunTurnRate(-20);
            bot.setRadarTurnRate(-45);
            bot.setMaxSpeed(5);
            bot.setMaxTurnRate(6);
            bot.setMaxGunTurnRate(7);
            bot.setMaxRadarTurnRate(8);
        });
        turn(0);
        assertSent(-5, -6, -7, -8);
    }

    @Test
    void a_new_maximum_does_not_start_a_stopped_bot() throws Exception {
        bot.step(() -> {
            bot.setTargetSpeed(8);
            bot.setTurnRate(10);
            bot.setStop();
            bot.setMaxSpeed(5);
            bot.setMaxTurnRate(6);
        });
        turn(0);
        assertSent(0, 0, 0, 0);
        bot.step(bot::setResume);
        turn(1);
        assertSent(5, 6, 0, 0);
    }

    @Test
    void a_stopped_bot_stays_stopped() throws Exception {
        moveAndTurn();
        bot.step(bot::setStop);
        assertRemaining(0, 0, 0, 0);
        for (int i = 0; i < 3; i++) {
            turn(0);
            assertSent(0, 0, 0, 0);
            assertRemaining(0, 0, 0, 0);
            assertThat(bot.isStopped()).isTrue();
        }
    }

    @Test
    void a_stopped_bot_brakes_and_stays_where_it_stands() throws Exception {
        bot.step(() -> bot.setForward(100));
        turn(3);
        bot.step(bot::setStop);
        for (double speed : new double[]{1, 0, 0}) {
            turn(speed);
            assertSent(0, 0, 0, 0);
            assertRemaining(0, 0, 0, 0);
        }
    }

    @Test
    void an_order_given_while_a_stopped_bot_brakes_is_carried_out() throws Exception {
        bot.step(() -> bot.setForward(100));
        turn(8);
        bot.step(bot::setStop);
        turn(6);
        reverseWhileBraking();
    }

    @Test
    void an_order_given_while_the_bot_brakes_past_its_goal_is_carried_out() throws Exception {
        bot.step(() -> bot.setForward(100));
        turn(8);
        bot.step(() -> bot.setForward(1));
        turn(6);
        assertRemaining(-5, 0, 0, 0);
        reverseWhileBraking();
    }

    private void reverseWhileBraking() throws Exception {
        bot.step(() -> bot.setForward(-100));
        turn(4);
        turn(2);
        turn(0);
        assertRemaining(-106, 0, 0, 0);
        turn(-1);
        assertSent(-1, 0, 0, 0);
        assertRemaining(-105, 0, 0, 0);
    }

    @Test
    void a_stopped_bot_keeps_its_rates_from_being_sent() throws Exception {
        bot.step(() -> {
            bot.setTargetSpeed(5);
            bot.setTurnRate(4);
            bot.setGunTurnRate(3);
            bot.setRadarTurnRate(2);
        });
        turn(1);
        bot.step(bot::setStop);
        turn(0);
        turn(0);
        assertSent(0, 0, 0, 0);
        bot.step(bot::setResume);
        turn(1);
        assertSent(5, 4, 3, 2);
        assertRemaining(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
                Double.POSITIVE_INFINITY);
    }

    @Test
    void a_bot_that_resumes_gets_back_what_it_had_left() throws Exception {
        moveAndTurn();
        bot.step(bot::setStop);
        turn(0);
        turn(0);
        bot.step(bot::setResume);
        assertRemaining(99, 35, 70, 155);
        assertThat(bot.isStopped()).isFalse();
        turn(1, 10, 20, 45);
        assertSent(1, 10, 30, 75);
        assertRemaining(98, 25, 50, 110);
    }

    @Test
    void an_order_given_while_stopped_is_carried_out_until_the_bot_resumes() throws Exception {
        moveAndTurn();
        bot.step(bot::setStop);
        turn(0);
        bot.step(() -> bot.setForward(-20));
        turn(-1);
        assertSent(-1, 0, 0, 0);
        assertRemaining(-19, 0, 0, 0);
        bot.step(bot::setStop); // already stopped
        assertRemaining(-19, 0, 0, 0);
        bot.step(bot::setResume);
        assertRemaining(99, 35, 70, 155);
    }

    @Test
    void a_stop_that_overwrites_saves_the_newest_orders() throws Exception {
        moveAndTurn();
        bot.step(bot::setStop);
        turn(0);
        bot.step(() -> bot.setForward(-20));
        turn(-1);
        bot.step(() -> bot.setStop(true));
        assertRemaining(0, 0, 0, 0);
        turn(0);
        bot.step(bot::setResume);
        assertRemaining(-19, 0, 0, 0);
    }

    @Test
    void a_turn_made_before_the_server_knew_of_the_stop_counts() throws Exception {
        moveAndTurn();
        bot.step(bot::setStop);
        lateTurn(2, 20);
        turn(0);
        assertRemaining(0, 0, 0, 0);
        bot.step(bot::setResume);
        assertRemaining(97, 35, 50, 155);
    }

    @Test
    void a_wall_hit_before_the_server_knew_of_the_stop_ends_the_move_for_good() throws Exception {
        moveAndTurn();
        bot.step(bot::setStop);
        server.setNextTickEvent(hitWall());
        lateTurn(0, 0);
        turn(0);
        bot.step(bot::setResume);
        assertRemaining(0, 35, 70, 155);
    }

    @Test
    void ramming_another_bot_before_the_server_knew_of_the_stop_ends_the_move_for_good() throws Exception {
        assertThat(distanceAfterHitBot(true)).isZero();
    }

    @Test
    void being_hit_by_another_bot_does_not_end_the_move() throws Exception {
        assertThat(distanceAfterHitBot(false)).isEqualTo(99);
    }

    private double distanceAfterHitBot(boolean rammed) throws Exception {
        moveAndTurn();
        bot.step(bot::setStop);
        var hitBot = new BotHitBotEvent();
        hitBot.setType(Message.Type.BOT_HIT_BOT_EVENT);
        hitBot.setTurnNumber(bot.getTurnNumber() + 1);
        hitBot.setVictimId(2);
        hitBot.setBotId(MockedServer.MY_ID);
        hitBot.setEnergy(100d);
        hitBot.setX(100d);
        hitBot.setY(100d);
        hitBot.setRammed(rammed);
        server.setNextTickEvent(hitBot);
        lateTurn(0, 0);
        turn(0);
        bot.step(bot::setResume);
        return bot.getDistanceRemaining();
    }

    @Test
    void a_wall_hit_before_the_server_knew_of_an_order_does_not_end_it() throws Exception {
        bot.step(() -> bot.setForward(100));
        turn(8);
        bot.step(bot::setStop);
        turn(6);
        bot.step(() -> bot.setForward(-100));
        server.setNextTickEvent(hitWall());
        lateTurn(0, 0);
        turn(-1);
        assertSent(-1, 0, 0, 0);
        assertRemaining(-99, 0, 0, 0);
    }

    @Test
    void a_wall_hit_does_not_end_a_target_speed() throws Exception {
        bot.step(() -> bot.setTargetSpeed(5));
        turn(1);
        bot.step(bot::setStop);
        server.setNextTickEvent(hitWall());
        lateTurn(0, 0);
        bot.step(bot::setResume);
        turn(1);
        assertSent(5, 0, 0, 0);
    }

    private BotHitWallEvent hitWall() {
        var hitWall = new BotHitWallEvent();
        hitWall.setType(Message.Type.BOT_HIT_WALL_EVENT);
        hitWall.setTurnNumber(bot.getTurnNumber() + 1);
        hitWall.setVictimId(MockedServer.MY_ID);
        return hitWall;
    }

    @Test
    void a_turn_made_before_the_server_knew_that_the_bot_resumed_does_not_count() throws Exception {
        moveAndTurn();
        bot.step(bot::setStop);
        turn(0);
        bot.step(bot::setResume);
        lateTurn(2, 20);
        turn(1);
        assertRemaining(98, 35, 70, 155);
    }
}

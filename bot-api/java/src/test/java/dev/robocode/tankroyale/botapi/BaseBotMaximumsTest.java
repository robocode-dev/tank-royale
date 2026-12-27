package dev.robocode.tankroyale.botapi;

import dev.robocode.tankroyale.botapi.events.GameStartedEvent;
import dev.robocode.tankroyale.botapi.events.RoundStartedEvent;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import test_utils.MockedServer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * The maximums count for what a {@link BaseBot} asked for in an earlier turn (MOVE-006), and a new round starts without what
 * it asked for in the round before (MOVE-008). The .NET and Python twins are BaseBotMaximumsTest.cs and test_base_bot_maximums.py, and
 * the TypeScript twin is BaseBotMaximums.test.ts.
 */
@Tag("Unit")
@Tag("CMD")
@Tag("TR-API-CMD-005")
class BaseBotMaximumsTest extends AbstractBotTest {

    private BaseBot bot;

    private void setMaximums(double speed, double turnRate, double gunTurnRate, double radarTurnRate) {
        bot.setMaxSpeed(speed);
        bot.setMaxTurnRate(turnRate);
        bot.setMaxGunTurnRate(gunTurnRate);
        bot.setMaxRadarTurnRate(radarTurnRate);
    }

    private void assertNextIntent(Double speed, Double turnRate, Double gunTurnRate, Double radarTurnRate) {
        int turnNumber = bot.getTurnNumber();
        server.resetBotIntentLatch();
        server.continueBotIntent();
        catchThrowable(bot::go); // a base bot has no thread of its own to wait in for the next turn
        assertThat(server.awaitBotIntent(4000)).isTrue();
        var intent = server.getBotIntent();
        assertThat(new Double[]{intent.getTargetSpeed(), intent.getTurnRate(), intent.getGunTurnRate(),
                intent.getRadarTurnRate()}).containsExactly(speed, turnRate, gunTurnRate, radarTurnRate);
        assertThat(awaitCondition(() -> bot.getTurnNumber() > turnNumber, 4000)).isTrue();
    }

    private void startNextRound() {
        int turnNumber = bot.getTurnNumber();
        server.sendRaw("{\"type\":\"RoundStartedEvent\",\"roundNumber\":2}");
        server.setBotStateAndAwaitTick(100.0, 0.0, null, null, null, null);
        assertThat(awaitCondition(() -> bot.getTurnNumber() > turnNumber, 4000)).isTrue();
    }

    private void startNextGame() {
        int turnNumber = bot.getTurnNumber();
        server.sendGameStarted(); // the first round starts when the bot is ready
        assertThat(awaitCondition(() -> bot.getTurnNumber() > turnNumber, 4000)).isTrue();
    }

    @Test
    void a_new_maximum_counts_for_what_the_bot_asked_for_in_an_earlier_turn() {
        bot = startAndAwaitTick();
        bot.setTargetSpeed(8);
        bot.setTurnRate(10);
        bot.setGunTurnRate(20);
        bot.setRadarTurnRate(45);
        assertNextIntent(8.0, 10.0, 20.0, 45.0);
        setMaximums(1, 2, 3, 4);
        assertNextIntent(1.0, 2.0, 3.0, 4.0);
        bot.setStop();
        assertNextIntent(0.0, 0.0, 0.0, 0.0);
        setMaximums(5, 6, 7, 8);
        assertNextIntent(0.0, 0.0, 0.0, 0.0);
        bot.setResume();
        assertNextIntent(5.0, 6.0, 7.0, 8.0);
    }

    @Test
    void a_new_maximum_does_not_bring_back_what_the_bot_asked_for_in_an_earlier_round() {
        bot = startAndAwaitTick();
        bot.setTargetSpeed(8);
        bot.setTurnRate(10);
        bot.setGunTurnRate(20);
        bot.setRadarTurnRate(45);
        assertNextIntent(8.0, 10.0, 20.0, 45.0);
        startNextRound();
        setMaximums(1, 2, 3, 4);
        assertNextIntent(null, null, null, null);
    }

    @Test
    void a_new_round_starts_without_what_the_bot_asked_for_in_the_round_before() {
        bot = startAndAwaitTick();
        assertNextIntent(null, null, null, null);
        bot.setTargetSpeed(8);
        bot.setTurnRate(10);
        bot.setGunTurnRate(20);
        bot.setRadarTurnRate(45);
        assertNextIntent(8.0, 10.0, 20.0, 45.0);
        startNextRound();
        assertNextIntent(null, null, null, null);
    }

    @Test
    void what_the_bot_asks_for_before_the_first_turn_counts_in_the_first_turn() {
        bot = new BaseBot(botInfo, MockedServer.getServerUrl()) {
            {
                setTurnRate(10);
            }

            @Override
            public void onGameStarted(GameStartedEvent event) {
                setGunTurnRate(20);
            }

            @Override
            public void onRoundStarted(RoundStartedEvent event) {
                setTargetSpeed(8);
            }
        };
        startAsync(bot);
        awaitGameStarted(bot);
        awaitTick(bot);
        bot.setMaxTurnRate(4);
        assertNextIntent(8.0, 4.0, 20.0, null);
        startNextRound();
        assertNextIntent(8.0, null, null, null);
        startNextGame();
        assertNextIntent(8.0, null, 20.0, null);
    }

    @Test
    void a_new_round_starts_without_a_shot_the_bot_asked_for_in_the_round_before() {
        bot = startAndAwaitTick();
        startNextRound(); // with a cold gun
        assertNextIntent(null, null, null, null);
        assertThat(bot.setFire(1)).isTrue();
        startNextRound();
        assertNextIntent(null, null, null, null);
        assertThat(server.getBotIntent().getFirepower()).isNull();
    }
}

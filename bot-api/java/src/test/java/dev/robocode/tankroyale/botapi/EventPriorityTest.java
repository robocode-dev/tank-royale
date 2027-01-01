package dev.robocode.tankroyale.botapi;

import dev.robocode.tankroyale.botapi.events.CustomEvent;
import dev.robocode.tankroyale.botapi.events.ScannedBotEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A bot names the event type it wants to know or change the priority of by its class, without a cast.
 */
class EventPriorityTest {

    private static class TestBot extends BaseBot {
        TestBot() {
            super(BotInfo.builder().setName("TestBot").setVersion("1.0").addAuthor("Author").build());
        }
    }

    @Test
    @Tag("Unit")
    @DisplayName("A bot changes the priority of one event type and leaves the others")
    void givenEventClass_whenSettingItsPriority_thenOnlyThatPriorityChanges() {
        IBaseBot bot = new TestBot();
        int customPriority = bot.getEventPriority(CustomEvent.class);
        int scannedBotPriority = bot.getEventPriority(ScannedBotEvent.class);
        assertThat(customPriority).isEqualTo(DefaultEventPriority.CUSTOM);
        assertThat(scannedBotPriority).isEqualTo(DefaultEventPriority.SCANNED_BOT);

        try {
            bot.setEventPriority(CustomEvent.class, 15);

            assertThat(bot.getEventPriority(CustomEvent.class)).isEqualTo(15);
            assertThat(bot.getEventPriority(ScannedBotEvent.class)).isEqualTo(scannedBotPriority);
        } finally {
            // The priorities are shared by all bots in the process
            bot.setEventPriority(CustomEvent.class, customPriority);
        }
    }
}

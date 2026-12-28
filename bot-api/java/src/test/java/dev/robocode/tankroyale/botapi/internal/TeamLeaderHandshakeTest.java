package dev.robocode.tankroyale.botapi.internal;

import dev.robocode.tankroyale.botapi.BotInfo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import uk.org.webcompere.systemstubs.environment.EnvironmentVariables;
import uk.org.webcompere.systemstubs.jupiter.SystemStub;
import uk.org.webcompere.systemstubs.jupiter.SystemStubsExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(SystemStubsExtension.class)
class TeamLeaderHandshakeTest {

    @SystemStub
    private final EnvironmentVariables envVars = new EnvironmentVariables();

    private static Boolean isTeamLeaderInHandshake() {
        var info = BotInfo.builder().setName("Bot").setVersion("1.0").addAuthor("Author").build();
        return BotHandshakeFactory.create("session", info, false, null).getIsTeamLeader();
    }

    @Test
    @Tag("TEAM-003")
    @Tag("Unit")
    @Tag("Positive")
    @DisplayName("TR-API-TCK-027: the handshake of a team leader says so")
    void testTEAM003_UnitPositive_TR_API_TCK_027_leaderSaysSo() {
        envVars.set("TEAM_LEADER", "true");
        assertThat(isTeamLeaderInHandshake()).isTrue();
    }

    @Test
    @Tag("TEAM-003")
    @Tag("Unit")
    @Tag("Negative")
    @DisplayName("TR-API-TCK-027: the handshake of any other bot leaves it out")
    void testTEAM003_UnitNegative_TR_API_TCK_027_otherBotsLeaveItOut() {
        assertThat(isTeamLeaderInHandshake()).isNull();
        envVars.set("TEAM_LEADER", "false");
        assertThat(isTeamLeaderInHandshake()).isNull();
    }
}

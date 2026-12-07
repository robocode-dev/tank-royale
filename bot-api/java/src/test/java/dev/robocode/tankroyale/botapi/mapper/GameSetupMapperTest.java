package dev.robocode.tankroyale.botapi.mapper;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GameSetupMapperTest {

    private static dev.robocode.tankroyale.schema.GameSetup schemaSetup(Integer firstTurnTimeout) {
        var setup = new dev.robocode.tankroyale.schema.GameSetup();
        setup.setGameType("classic");
        setup.setArenaWidth(801);
        setup.setArenaHeight(602);
        setup.setNumberOfRounds(13);
        setup.setGunCoolingRate(0.25);
        setup.setMaxInactivityTurns(451);
        setup.setTurnTimeout(30_007);
        setup.setReadyTimeout(1_000_003);
        setup.setFirstTurnTimeout(firstTurnTimeout);
        return setup;
    }

    @Test
    @Tag("PRO-019")
    void testPRO019_UnitPositive_firstTurnTimeoutIsReportedFromTheGameSetup() {
        var setup = GameSetupMapper.map(schemaSetup(300_011));

        assertThat(setup.getFirstTurnTimeout()).isEqualTo(300_011);
        assertThat(setup.getTurnTimeout()).isEqualTo(30_007);
        assertThat(setup.getReadyTimeout()).isEqualTo(1_000_003);
        assertThat(setup.getMaxInactivityTurns()).isEqualTo(451);
    }

    @Test
    @Tag("PRO-019")
    void testPRO019_UnitNegative_absentFirstTurnTimeoutIsReportedAsTheTurnTimeout() {
        var setup = GameSetupMapper.map(schemaSetup(null));

        assertThat(setup.getFirstTurnTimeout()).isEqualTo(30_007);
    }
}

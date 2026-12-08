package dev.robocode.tankroyale.botapi.mapper;

import dev.robocode.tankroyale.botapi.GameSetup;

/**
 * Utility class for mapping a game setup.
 */
public final class GameSetupMapper {

    // Hide constructor to prevent instantiation
    private GameSetupMapper() {
    }

    public static GameSetup map(final dev.robocode.tankroyale.schema.GameSetup source) {
        // A server without a first-turn timeout applies the turn timeout to the first turn too
        Integer firstTurnTimeout = source.getFirstTurnTimeout();
        return new GameSetup(
                source.getGameType(),
                source.getArenaWidth(),
                source.getArenaHeight(),
                source.getNumberOfRounds(),
                source.getGunCoolingRate(),
                source.getMaxInactivityTurns(),
                source.getTurnTimeout(),
                source.getReadyTimeout(),
                firstTurnTimeout != null ? firstTurnTimeout : source.getTurnTimeout());
    }
}

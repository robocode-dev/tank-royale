package dev.robocode.tankroyale.botapi;

/**
 * Game setup retrieved when game is started.
 */
@SuppressWarnings("unused")
public final class GameSetup {

    /**
     * Game type, e.g. "melee"..
     */
    private final String gameType;

    /**
     * Width of the arena measured in units.
     */
    private final int arenaWidth;

    /**
     * Height of the arena measured in units.
     */
    private final int arenaHeight;

    /**
     * Number of rounds in a battle.
     */
    private final int numberOfRounds;

    /**
     * Gun cooling rate. The gun needs to cool down to a gun heat of zero before the gun is able to
     * fire.
     */
    private final double gunCoolingRate;

    /**
     * Maximum number of inactive turns allowed, where a bot does not take any action before it is
     * zapped by the game.
     */
    private final int maxInactivityTurns;

    /**
     * Timeout duration in microseconds (µs) (where 1 microsecond equals 1/1,000,000 of a second) for sending intent
     * after receiving a 'tick' message.
     */
    private final int turnTimeout;

    /**
     * Time limit in microseconds (µs) (where 1 microsecond equals 1/1,000,000 of a second) for sending a 'ready'
     * message after receiving a 'new battle' message.
     */
    private final int readyTimeout;

    /**
     * Timeout in microseconds (µs) for sending intent after receiving the 'tick' message of the first turn of each
     * round. It is never lower than the turn timeout.
     */
    private final int firstTurnTimeout;

    /**
     * Creates a game setup whose first turn of each round has the same timeout as every other turn.
     */
    public GameSetup(
            String gameType,
            int arenaWidth,
            int arenaHeight,
            int numberOfRounds,
            double gunCoolingRate,
            int maxInactivityTurns,
            int turnTimeout,
            int readyTimeout) {
        this(gameType, arenaWidth, arenaHeight, numberOfRounds, gunCoolingRate, maxInactivityTurns, turnTimeout,
                readyTimeout, turnTimeout);
    }

    /**
     * Creates a game setup with its own timeout for the first turn of each round.
     */
    public GameSetup(
            String gameType,
            int arenaWidth,
            int arenaHeight,
            int numberOfRounds,
            double gunCoolingRate,
            int maxInactivityTurns,
            int turnTimeout,
            int readyTimeout,
            int firstTurnTimeout) {
        this.gameType = gameType;
        this.arenaWidth = arenaWidth;
        this.arenaHeight = arenaHeight;
        this.numberOfRounds = numberOfRounds;
        this.gunCoolingRate = gunCoolingRate;
        this.maxInactivityTurns = maxInactivityTurns;
        this.turnTimeout = turnTimeout;
        this.readyTimeout = readyTimeout;
        this.firstTurnTimeout = firstTurnTimeout;
    }

    /**
     * Returns the game type, e.g. "melee".
     *
     * @return The game type.
     */
    public String getGameType() {
        return gameType;
    }

    /**
     * Returns the width of the arena measured in units.
     *
     * @return The width of the arena measured in units.
     */
    public int getArenaWidth() {
        return arenaWidth;
    }

    /**
     * Returns the height of the arena measured in units.
     *
     * @return The height of the arena measured in units.
     */
    public int getArenaHeight() {
        return arenaHeight;
    }

    /**
     * Returns the number of rounds in a battle.
     *
     * @return The number of rounds in a battle.
     */
    public int getNumberOfRounds() {
        return numberOfRounds;
    }

    /**
     * Returns the gun cooling rate. The gun needs to cool down to a gun heat of zero before the gun
     * is able to fire.
     *
     * @return The gun cooling rate.
     */
    public double getGunCoolingRate() {
        return gunCoolingRate;
    }

    /**
     * Returns the Maximum number of inactive turns allowed, where a bot does not take any action
     * before it is zapped by the game.
     *
     * @return The Maximum number of inactive turns allowed.
     */
    public int getMaxInactivityTurns() {
        return maxInactivityTurns;
    }

    /**
     * Returns the timeout in microseconds (µs) for sending intent after having received 'tick' message.
     *
     * @return The turn timeout in microseconds (µs) (where 1 microsecond equals 1/1,000,000 of a second).
     */
    public int getTurnTimeout() {
        return turnTimeout;
    }

    /**
     * Returns the time limit in microseconds (µs) for sending ready message after having received 'new battle' message.
     *
     * @return The ready timeout in microseconds (µs) (where 1 microsecond equals 1/1,000,000 of a second).
     */
    public int getReadyTimeout() {
        return readyTimeout;
    }

    /**
     * Returns the timeout in microseconds (µs) for sending intent after having received the 'tick' message of the
     * first turn of each round. The first turn gives a bot time for its cold start and round setup, so it is never
     * shorter than the turn timeout. A server that does not send a first-turn timeout applies the turn timeout to the
     * first turn as well, and so this method returns the turn timeout in that case.
     *
     * @return The first-turn timeout in microseconds (µs) (where 1 microsecond equals 1/1,000,000 of a second).
     */
    public int getFirstTurnTimeout() {
        return firstTurnTimeout;
    }
}

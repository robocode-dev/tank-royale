package dev.robocode.tankroyale.server.model

import dev.robocode.tankroyale.common.rules.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.microseconds

/** Game setup. */
data class GameSetup(
    /** Game type */
    val gameType: String = DEFAULT_GAME_TYPE,

    /** Arena width */
    val arenaWidth: Int = DEFAULT_ARENA_WIDTH,

    /** Arena height */
    val arenaHeight: Int = DEFAULT_ARENA_HEIGHT,

    /** Minimum number of bot participants */
    val minNumberOfParticipants: Int = DEFAULT_MIN_NUMBER_OF_PARTICIPANTS,

    /** Maximum number of bot participants */
    val maxNumberOfParticipants: Int?,

    /** Number of rounds */
    val numberOfRounds: Int = DEFAULT_NUMBER_OF_ROUNDS,

    /** Gun cooling rate */
    val gunCoolingRate: Double = DEFAULT_GUN_COOLING_RATE,

    /** Number of turns in a row where no bullet hits a bot, before every bot loses energy in each turn */
    val maxInactivityTurns: Int = DEFAULT_INACTIVITY_TURNS,

    /** Turn timeout */
    val turnTimeout: Duration = DEFAULT_TURN_TIMEOUT_MICROS.microseconds,

    /** Ready timeout */
    val readyTimeout: Duration = DEFAULT_READY_TIMEOUT_MICROS.microseconds,

    /**
     * First-turn timeout: the deadline for turn 1 of every round (ADR-060), or null when the game setup did not
     * give one. Read [effectiveFirstTurnTimeout] for the deadline the server applies.
     */
    val firstTurnTimeout: Duration? = null,

    /** Default turns per second (TPS) */
    val defaultTurnsPerSecond: Int = DEFAULT_TURNS_PER_SECOND,

    /** Flag specifying if the arena width is locked */
    val isArenaWidthLocked: Boolean,

    /** Flag specifying if the arena height is locked */
    val isArenaHeightLocked: Boolean,

    /** Flag specifying if the minimum number of bot participants is locked */
    val isMinNumberOfParticipantsLocked: Boolean,

    /** Flag specifying if the maximum number of bot participants is locked */
    val isMaxNumberOfParticipantsLocked: Boolean,

    /** Flag specifying if the number of rounds is locked */
    val isNumberOfRoundsLocked: Boolean,

    /** Flag specifying if the gun cooling rate is locked */
    val isGunCoolingRateLocked: Boolean,

    /** Flag specifying if the number of allowed inactivity turns is locked */
    val isMaxInactivityTurnsLocked: Boolean,

    /** Flag specifying if the turn timeout is locked */
    val isTurnTimeoutLocked: Boolean,

    /** Flag specifying if the ready timeout is locked */
    val isReadyTimeoutLocked: Boolean,

    /** Flag specifying if the first-turn timeout is locked */
    val isFirstTurnTimeoutLocked: Boolean = false,
) {
    /**
     * The deadline for turn 1 of every round: the given first-turn timeout, or, when none was given, the larger of
     * the default first-turn timeout and the turn timeout.
     */
    val effectiveFirstTurnTimeout: Duration
        get() = effectiveFirstTurnTimeoutMicros(
            firstTurnTimeout?.inWholeMicroseconds?.toInt(),
            turnTimeout.inWholeMicroseconds.toInt(),
        ).microseconds

    /** The deadline for bot intents in turn [turnNumber] of any round: turn 1 gets the first-turn timeout. */
    fun turnTimeoutFor(turnNumber: Int): Duration =
        if (turnNumber == 1) effectiveFirstTurnTimeout else turnTimeout
}
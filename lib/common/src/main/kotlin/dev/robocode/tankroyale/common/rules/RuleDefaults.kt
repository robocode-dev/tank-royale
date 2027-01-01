package dev.robocode.tankroyale.common.rules

/** Default game type. */
const val DEFAULT_GAME_TYPE = "classic"

/** Current server-owned behavior compatibility version. */
const val CURRENT_BEHAVIOR_VERSION = 5

/** Default comma-separated list of game types supported by the server. */
const val DEFAULT_GAME_TYPES = "classic,1v1,twinduel,melee,custom"

/** Default arena width. */
const val DEFAULT_ARENA_WIDTH = 800

/** Default arena height. */
const val DEFAULT_ARENA_HEIGHT = 600

/** Default minimum number of bot participants. */
const val DEFAULT_MIN_NUMBER_OF_PARTICIPANTS = 2

/** Default number of rounds. */
const val DEFAULT_NUMBER_OF_ROUNDS = 35

/** Default gun cooling rate. */
const val DEFAULT_GUN_COOLING_RATE = 0.1

/** Default number of turns in a row where no bullet hits a bot, before every bot loses energy in each turn. */
const val DEFAULT_INACTIVITY_TURNS = 450

/** Default turn timeout in microseconds (5 ms). */
const val DEFAULT_TURN_TIMEOUT_MICROS = 5_000

/**
 * Default first-turn timeout in microseconds (300 ms): the deadline for turn 1 of every round, which
 * covers a bot's cold start and round setup (ADR-060).
 */
const val DEFAULT_FIRST_TURN_TIMEOUT_MICROS = 300_000

/** Default ready timeout in microseconds (10 seconds). */
const val DEFAULT_READY_TIMEOUT_MICROS = 10_000_000

/** Default turns per second (TPS). */
const val DEFAULT_TURNS_PER_SECOND = 30

/**
 * The first-turn timeout a game applies, in microseconds (ADR-060): [firstTurnTimeoutMicros] when it is given, otherwise
 * the larger of [defaultMicros] and [turnTimeoutMicros], so that a filled-in value is never below the turn timeout.
 */
fun effectiveFirstTurnTimeoutMicros(
    firstTurnTimeoutMicros: Int?,
    turnTimeoutMicros: Int,
    defaultMicros: Int = DEFAULT_FIRST_TURN_TIMEOUT_MICROS,
): Int = firstTurnTimeoutMicros ?: maxOf(defaultMicros, turnTimeoutMicros)

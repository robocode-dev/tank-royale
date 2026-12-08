package dev.robocode.tankroyale.server.connection

import dev.robocode.tankroyale.schema.GameSetup

/**
 * Returns why a start-game request's first-turn timeout is invalid, or null when it is valid. The field is optional;
 * when given, it must be at least the turn timeout, since it is the longer deadline of turn 1 (ADR-060).
 */
internal fun firstTurnTimeoutError(gameSetup: GameSetup): String? {
    val firstTurnTimeout = gameSetup.firstTurnTimeout ?: return null
    val turnTimeout = gameSetup.turnTimeout ?: return null
    return if (firstTurnTimeout < turnTimeout) "firstTurnTimeout must be >= turnTimeout" else null
}

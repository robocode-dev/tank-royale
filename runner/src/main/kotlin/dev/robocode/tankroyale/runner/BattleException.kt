package dev.robocode.tankroyale.runner

/**
 * Thrown when a battle cannot start or fails to complete.
 *
 * @param message human-readable description of the failure
 * @param cause the underlying exception, if any
 */
class BattleException @JvmOverloads constructor(
    message: String,
    cause: Throwable? = null,
    /** The bots that had not connected when the battle could not start, in time or at all; empty for every other failure. */
    val notConnected: List<BotIdentity> = emptyList(),
    /** The last lines the launched bots wrote as errors before the battle could not start; from all of them, in the order written. */
    val errorOutput: List<String> = emptyList(),
    /** True when the start was given up because [BattleRunner.cancelStart] was called. */
    val cancelled: Boolean = false,
) : RuntimeException(message, cause)

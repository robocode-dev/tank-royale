package dev.robocode.tankroyale.cli

import dev.robocode.tankroyale.common.rules.GameType
import dev.robocode.tankroyale.runner.BattleSetup
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** The settings of a battle as a command sends them to the service: a game type and the settings that differ from it. */
internal object SetupRequest {
    /** The settings a command can change, by the name they have in the request and in the answers. */
    val INT_SETTINGS = listOf(
        "numberOfRounds", "arenaWidth", "arenaHeight", "minNumberOfParticipants", "maxNumberOfParticipants", "maxInactivityTurns",
        "turnTimeoutMicros", "firstTurnTimeoutMicros", "readyTimeoutMicros", "defaultTurnsPerSecond",
    )
    const val GUN_COOLING_RATE = "gunCoolingRate"

    /** The setup for [gameType] with the [changes] applied. Throws [BadInput] for a game type or a value that cannot be used. */
    fun setup(gameType: String, changes: JsonObject): BattleSetup {
        val type = GameType.entries.firstOrNull { it.displayName == gameType }
            ?: throw BadInput("There is no game type called $gameType. The game types are ${GameType.entries.joinToString { it.displayName }}.")
        fun int(name: String): Int? = changes[name]?.let { (it as? JsonPrimitive)?.intOrNull ?: throw BadInput("$name must be a whole number.") }
        val change: BattleSetup.Builder.() -> Unit = {
            int("numberOfRounds")?.let { numberOfRounds = it }
            int("arenaWidth")?.let { arenaWidth = it }
            int("arenaHeight")?.let { arenaHeight = it }
            int("minNumberOfParticipants")?.let { minNumberOfParticipants = it }
            int("maxNumberOfParticipants")?.let { maxNumberOfParticipants = it }
            int("maxInactivityTurns")?.let { maxInactivityTurns = it }
            int("turnTimeoutMicros")?.let { turnTimeoutMicros = it }
            int("firstTurnTimeoutMicros")?.let { firstTurnTimeoutMicros = it }
            int("readyTimeoutMicros")?.let { readyTimeoutMicros = it }
            // The server takes 0 as a pause, which nothing here could end.
            int("defaultTurnsPerSecond")?.let {
                if (it != -1 && it < 1) throw BadInput("defaultTurnsPerSecond must be 1 or more, or -1 for as fast as the battle can run.")
                defaultTurnsPerSecond = it
            }
            changes[GUN_COOLING_RATE]?.let { gunCoolingRate = (it as? JsonPrimitive)?.doubleOrNull ?: throw BadInput("$GUN_COOLING_RATE must be a number.") }
        }
        return try {
            when (type) {
                GameType.CLASSIC -> BattleSetup.classic(change)
                GameType.MELEE -> BattleSetup.melee(change)
                GameType.ONE_VS_ONE -> BattleSetup.oneVsOne(change)
                GameType.TWIN_DUEL -> BattleSetup.twinDuel(change)
                GameType.CUSTOM -> BattleSetup.custom(change)
            }
        } catch (e: IllegalArgumentException) {
            throw BadInput(e.message ?: "The settings cannot be used together.")
        }
    }
}

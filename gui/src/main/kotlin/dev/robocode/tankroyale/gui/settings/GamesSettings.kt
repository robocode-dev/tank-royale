package dev.robocode.tankroyale.gui.settings

import dev.robocode.tankroyale.client.model.GameSetup
import dev.robocode.tankroyale.client.model.IGameSetup
import dev.robocode.tankroyale.common.rules.GAME_TYPE_PRESETS
import dev.robocode.tankroyale.common.rules.GameTypePreset
import java.util.*

/**
 * Builds the game setups from the presets and the saved settings, where each saved property is named
 * `<game type>.<field>`. A saved game type that is not a preset starts from the custom preset. Kept
 * outside [GamesSettings] so it can be used without reading or writing the settings file.
 */
internal fun gameSetupsFromSaved(saved: Map<String, String>): HashMap<String, MutableGameSetup?> {
    val gameSetups = HashMap<String, MutableGameSetup?>()

    // Initialize all game types with their defaults
    for ((gameTypeName, preset) in GAME_TYPE_PRESETS) {
        gameSetups[gameTypeName.displayName] = preset.toClientGameSetup().toMutableGameSetup()
    }

    // Apply the saved settings, overriding defaults
    for ((propName, value) in saved) {
        val strings = propName.split(".", limit = 2)
        if (strings.size != 2) continue

        val gameName = strings[0]
        val fieldName = strings[1]

        if (gameSetups[gameName] == null) {
            gameSetups[gameName] = defaultGameSetups()[GameType.CUSTOM.displayName]?.toMutableGameSetup()
        }

        val gameType = gameSetups[gameName] ?: continue
        try {
            val theField = MutableGameSetup::class.java.getDeclaredField(fieldName)
            theField.isAccessible = true
            when (theField.type.name) {
                "boolean" -> theField.setBoolean(gameType, value.toBoolean())
                "int" -> theField.setInt(gameType, value.toInt())
                "double" -> theField.setDouble(gameType, value.toDouble())
                "java.lang.Integer" -> theField[gameType] = try {
                    Integer.parseInt(value)
                } catch (_: NumberFormatException) {
                    null
                }
                "java.lang.String" -> theField[gameType] = value
                else -> throw RuntimeException("Type is missing implementation: ${theField.type.name}")
            }
        } catch (e: NoSuchFieldException) {
            // Field doesn't exist (possibly schema version mismatch), skip it
        }
    }

    gameSetups.values.forEach { it?.keepFirstTurnTimeoutAtLeastTurnTimeout() }
    return gameSetups
}

private fun GameTypePreset.toClientGameSetup() = GameSetup(
    gameType = gameType.displayName,
    arenaWidth = arenaWidth,
    isArenaWidthLocked = isArenaWidthLocked,
    arenaHeight = arenaHeight,
    isArenaHeightLocked = isArenaHeightLocked,
    minNumberOfParticipants = minNumberOfParticipants,
    isMinNumberOfParticipantsLocked = isMinNumberOfParticipantsLocked,
    maxNumberOfParticipants = maxNumberOfParticipants,
    isMaxNumberOfParticipantsLocked = isMaxNumberOfParticipantsLocked,
    numberOfRounds = numberOfRounds,
    isNumberOfRoundsLocked = isNumberOfRoundsLocked,
    gunCoolingRate = gunCoolingRate,
    isGunCoolingRateLocked = isGunCoolingRateLocked,
    maxInactivityTurns = maxInactivityTurns,
    isMaxInactivityTurnsLocked = isMaxInactivityTurnsLocked,
    turnTimeout = turnTimeoutMicros,
    isTurnTimeoutLocked = isTurnTimeoutLocked,
    readyTimeout = readyTimeoutMicros,
    isReadyTimeoutLocked = isReadyTimeoutLocked,
    defaultTurnsPerSecond = defaultTurnsPerSecond,
    firstTurnTimeout = firstTurnTimeoutMicros,
    isFirstTurnTimeoutLocked = isFirstTurnTimeoutLocked,
)

private fun defaultGameSetups(): Map<String, GameSetup> =
    GAME_TYPE_PRESETS.values.associate { it.gameType.displayName to it.toClientGameSetup() }

object GamesSettings : PropertiesStore("Robocode Games Setups", "game-setups.properties") {

    val defaultGameSetup: Map<String, GameSetup>
        get() = defaultGameSetups()

    private val gameSetups = HashMap<String, MutableGameSetup?>()

    init {
        load()

        gameSetups.putAll(gameSetupsFromSaved(propertyNames().associateWith { load(it) as String }))

        // Ensure all properties are saved to file
        setProperties(gameSetups as Map<String, IGameSetup?>)
    }

    val games: MutableMap<String, MutableGameSetup?>
        get() = Collections.unmodifiableMap(gameSetups)

    private fun setProperties(gameSetup: Map<String, IGameSetup?>) {
        for (key in gameSetup.keys) {
            val gameType = gameSetup[key]
            if (gameType != null) {
                putGameType(key, gameType)
            }
        }
    }

    private fun putGameType(name: String, gameSetup: IGameSetup) {
        val javaClass = (if (gameSetup is GameSetup) GameSetup::class else MutableGameSetup::class).java

        for (prop in javaClass.declaredFields) {
            if (prop.name == "Companion")
                continue

            val field = javaClass.getDeclaredField(prop.name)
            field.isAccessible = true
            var value = field[gameSetup]?.toString()
            if (value == null) {
                value = ""
            }
            set("$name.${prop.name}", value)
        }
    }

    override fun save() {
        setProperties(gameSetups as Map<String, IGameSetup?>)
        super.save()
    }
}
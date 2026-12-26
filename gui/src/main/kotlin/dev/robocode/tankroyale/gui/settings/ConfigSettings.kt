package dev.robocode.tankroyale.gui.settings

import dev.robocode.tankroyale.rumble.BotFolderSetting
import dev.robocode.tankroyale.rumble.CloseChoice
import dev.robocode.tankroyale.rumble.DownloadFolders
import java.util.*

object ConfigSettings : PropertiesStore("Robocode Misc Settings", "gui.properties") {

    const val DEFAULT_TPS = 30
    const val SOUNDS_DIR = "sounds/"

    private const val BOT_DIRECTORIES = "bot-directories"
    private const val GAME_TYPE = "game-type"
    private const val TPS = "tps"
    private const val UI_SCALE = "ui-scale"
    private const val LANGUAGE = "language"
    private const val CONSOLE_MAX_CHARACTERS = "console-max-characters"
    private const val BOOT_TIMEOUT = "boot-timeout"
    private const val TANK_COLOR_MODE = "tank-color-mode"
    private const val THEME = "theme"
    private const val RUMBLE_CLOSE_CHOICE = "rumble-contribute-on-close"
    private const val RUMBLE_SEEN_SESSION_END = "rumble-contribute-seen-end"
    private const val RUMBLE_MY_BOTS_SHOW_INACTIVE = "rumble-my-bots-show-inactive"
    private const val RUMBLE_SESSION_SHOW = "rumble-session-show"

    private const val DEFAULT_CONSOLE_MAX_CHARACTERS = 100000
    const val DEFAULT_BOOT_TIMEOUT = 30

    private const val ENABLE_SOUNDS = "enable-sounds"
    private const val ENABLE_GUNSHOT_SOUND = "enable-gunshot-sound"
    private const val ENABLE_BULLET_HIT_SOUND = "enable-bullet-hit-sound"
    private const val ENABLE_WALL_COLLISION_SOUND = "enable-wall-collision-sound"
    private const val ENABLE_BOT_COLLISION_SOUND = "enable-bot-collision-sound"
    private const val ENABLE_BULLET_COLLISION_SOUND = "enable-bullet-collision-sound"
    private const val ENABLE_DEATH_EXPLOSION_SOUND = "enable-death-explosion-sound"
    private const val SOUND_VOLUME = "sound-volume"

    private const val ENABLE_AUTO_RECORDING = "enable-auto-recording"
    private const val CHECK_BOT_API_UPDATES = "check-bot-api-updates"

    private const val BOT_DIRS_SEPARATOR = ','
    private const val BOT_DIRECTORY_LABELS = "bot-directory-labels"

    var enableAutoRecording: Boolean
        get() = load(ENABLE_AUTO_RECORDING)?.lowercase() == "true"
        set(value) {
            save(ENABLE_AUTO_RECORDING, if (value) "true" else "false")
        }

    var checkBotApiUpdates: Boolean
        get() = load(CHECK_BOT_API_UPDATES)?.lowercase() != "false"
        set(value) {
            save(CHECK_BOT_API_UPDATES, if (value) "true" else "false")
        }

    /** The bot directories; they are saved with their labels by [saveBotFolders]. */
    val botDirectories: List<BotDirectoryConfig>
        get() = getBotDirectoryConfigs()

    /**
     * The labels of bot directories, by path. They are kept in a setting of their own, so [botDirectories] is read and
     * written exactly as before, and an older version of the program sees the same bot directories. Only the labels of
     * folders among the bot directories count, so a label left behind when an older version removed its folder never
     * comes back with a folder the person adds later.
     */
    val botDirectoryLabels: Map<String, String>
        get() = DownloadFolders.keepLabelsOf(botFolders, DownloadFolders.parseLabels(load(BOT_DIRECTORY_LABELS, "")))

    /** The bot directories as the shared Rumble library sees them; they are saved with [saveBotFolders]. */
    val botFolders: List<BotFolderSetting>
        get() = botDirectories.map { BotFolderSetting(it.path, it.enabled) }

    var gameType: GameType
        get() {
            val displayName = load(GAME_TYPE, GameType.CLASSIC.displayName)
            return GameType.from(displayName)
        }
        set(value) {
            save(GAME_TYPE, value.displayName)
        }

    var tps: Int
        get() {
            load()

            val tpsStr = load(TPS)?.lowercase(Locale.getDefault())
            if (tpsStr in listOf("m", "ma", "max")) {
                return -1 // infinite tps
            }
            return try {
                tpsStr?.toInt() ?: DEFAULT_TPS
            } catch (_: NumberFormatException) {
                DEFAULT_TPS
            }
        }
        set(value) {
            save(TPS, value.toString())
        }

    var enableSounds: Boolean
        get() = load(ENABLE_SOUNDS)?.lowercase() != "false"
        set(value) {
            save(ENABLE_SOUNDS, if (value) "true" else "false")
        }

    var soundVolume: Int
        get() = try {
            load(SOUND_VOLUME, "50").toInt().coerceIn(0, 100)
        } catch (_: NumberFormatException) {
            50
        }
        set(value) {
            val clamped = value.coerceIn(0, 100)
            save(SOUND_VOLUME, clamped.toString())
        }

    var uiScale: Int
        get() = try {
            load(UI_SCALE, "100").toInt()
        } catch (_: NumberFormatException) {
            100
        }
        set(value) {
            val clamped = value.coerceIn(50, 400)
            save(UI_SCALE, clamped.toString())
        }

    var language: String
        get() {
            val lang = load(LANGUAGE, "en").lowercase(Locale.getDefault())
            return when (lang) {
                "es" -> "es"
                "da" -> "da"
                "ca" -> "ca"
                else -> "en"
            }
        }
        set(value) {
            val v = when (value.lowercase(Locale.getDefault())) {
                "es" -> "es"
                "da" -> "da"
                "ca" -> "ca"
                else -> "en"
            }
            save(LANGUAGE, v)
        }

    var tankColorMode: TankColorMode
        get() = try {
            TankColorMode.fromString(load(TANK_COLOR_MODE))
        } catch (_: Exception) {
            TankColorMode.BOT_COLORS
        }
        set(value) {
            save(TANK_COLOR_MODE, value.value)
        }

    /** What closing the program does with a contribution session it started: ask the first time, keep it running, or let it stop. */
    var rumbleCloseChoice: CloseChoice
        get() = CloseChoice.entries.firstOrNull { it.name.equals(load(RUMBLE_CLOSE_CHOICE, ""), ignoreCase = true) } ?: CloseChoice.ASK
        set(value) {
            save(RUMBLE_CLOSE_CHOICE, value.name.lowercase())
        }

    /** When the last contribution session that the program told about ended, so a summary is told about only once. */
    var rumbleSeenSessionEnd: String
        get() = load(RUMBLE_SEEN_SESSION_END, "")
        set(value) {
            save(RUMBLE_SEEN_SESSION_END, value)
        }

    /** How a contribution session shows itself while it runs: `tray` unless the person chose `window` or `none`. */
    var rumbleSessionShow: String
        get() = load(RUMBLE_SESSION_SHOW, "tray").lowercase().takeIf { it in setOf("tray", "window", "none") } ?: "tray"
        set(value) {
            save(RUMBLE_SESSION_SHOW, value)
        }

    /** Whether My bots also lists retired bots and sent bots that were closed. Off unless the person turned it on. */
    var rumbleMyBotsShowInactive: Boolean
        get() = load(RUMBLE_MY_BOTS_SHOW_INACTIVE)?.lowercase() == "true"
        set(value) {
            save(RUMBLE_MY_BOTS_SHOW_INACTIVE, if (value) "true" else "false")
        }

    var theme: String
        get() = when (load(THEME, "system").lowercase()) {
            "light" -> "light"
            "dark" -> "dark"
            else -> "system"
        }
        set(value) {
            save(THEME, when (value) {
                "light" -> "light"
                "dark" -> "dark"
                else -> "system"
            })
        }

    var consoleMaxCharacters: Int
        get() = try {
            load(CONSOLE_MAX_CHARACTERS, DEFAULT_CONSOLE_MAX_CHARACTERS.toString()).toInt()
        } catch (_: NumberFormatException) {
            DEFAULT_CONSOLE_MAX_CHARACTERS
        }
        set(value) {
            save(CONSOLE_MAX_CHARACTERS, value.toString())
        }

    var bootTimeout: Int
        get() = try {
            load(BOOT_TIMEOUT, DEFAULT_BOOT_TIMEOUT.toString()).toInt().coerceAtLeast(1)
        } catch (_: NumberFormatException) {
            DEFAULT_BOOT_TIMEOUT
        }
        set(value) {
            save(BOOT_TIMEOUT, value.coerceAtLeast(1).toString())
        }

    var enableGunshotSound: Boolean
        get() = load(ENABLE_GUNSHOT_SOUND)?.lowercase() != "false"
        set(value) {
            save(ENABLE_GUNSHOT_SOUND, if (value) "true" else "false")
        }

    var enableBulletHitSound: Boolean
        get() = load(ENABLE_BULLET_HIT_SOUND)?.lowercase() != "false"
        set(value) {
            save(ENABLE_BULLET_HIT_SOUND, if (value) "true" else "false")
        }

    var enableWallCollisionSound: Boolean
        get() = load(ENABLE_WALL_COLLISION_SOUND)?.lowercase() != "false"
        set(value) {
            save(ENABLE_WALL_COLLISION_SOUND, if (value) "true" else "false")
        }

    var enableBotCollisionSound: Boolean
        get() = load(ENABLE_BOT_COLLISION_SOUND)?.lowercase() != "false"
        set(value) {
            save(ENABLE_BOT_COLLISION_SOUND, if (value) "true" else "false")
        }

    var enableBulletCollisionSound: Boolean
        get() = load(ENABLE_BULLET_COLLISION_SOUND)?.lowercase() != "false"
        set(value) {
            save(ENABLE_BULLET_COLLISION_SOUND, if (value) "true" else "false")
        }

    var enableDeathExplosionSound: Boolean
        get() = load(ENABLE_DEATH_EXPLOSION_SOUND)?.lowercase() != "false"
        set(value) {
            save(ENABLE_DEATH_EXPLOSION_SOUND, if (value) "true" else "false")
        }

    private fun getBotDirectoryConfigs(): List<BotDirectoryConfig> {
        val botDirectoryConfigs = mutableListOf<BotDirectoryConfig>()

        var lastPath: String? = null
        load(BOT_DIRECTORIES, "")
            .split(BOT_DIRS_SEPARATOR)
            .filter { it.isNotBlank() }
            .forEach { path ->
                if ("true".equals(path, ignoreCase = true)) {
                    botDirectoryConfigs.add(BotDirectoryConfig(lastPath!!, true))
                } else if ("false".equals(path, ignoreCase = true)) {
                    botDirectoryConfigs.add(BotDirectoryConfig(lastPath!!, false))
                } else {
                    lastPath = path
                }
            }
        return botDirectoryConfigs
    }

    /**
     * Saves the bot directories and their labels in one write, so a screen listening for saved settings reads them once
     * and never sees one without the other.
     */
    fun saveBotFolders(folders: List<BotFolderSetting>, labels: Map<String, String>) {
        set(BOT_DIRECTORY_LABELS, DownloadFolders.formatLabels(labels))
        set(BOT_DIRECTORIES, botDirectoriesText(folders.map { BotDirectoryConfig(it.path, it.enabled) }))
        save()
    }

    private fun botDirectoriesText(botDirectoryConfigs: List<BotDirectoryConfig>): String {
        val stringBuffer = StringBuilder()
        botDirectoryConfigs.filter { it.path.isNotBlank() }.forEach { botDirectoryConfig ->
            // Normalize path separators to forward slashes to avoid escape sequence issues in properties files
            val normalizedPath = botDirectoryConfig.path.replace('\\', '/')
            stringBuffer
                .append(normalizedPath).append(BOT_DIRS_SEPARATOR)
                .append(if (botDirectoryConfig.enabled) "true" else "false").append(BOT_DIRS_SEPARATOR)
        }
        return stringBuffer.toString().trimEnd(BOT_DIRS_SEPARATOR)
    }
}

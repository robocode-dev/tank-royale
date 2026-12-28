package dev.robocode.tankroyale.gui.audio

import dev.robocode.tankroyale.client.model.*
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import dev.robocode.tankroyale.gui.web.WebClient

/**
 * Plays what happens in the battle. How loud each sound is, and the shortest time between two of the same, are as on the
 * page in the browser, which has the same numbers in `sound.ts`.
 */
object SoundActions {

    internal enum class Kind(val file: String, val level: Float, val gapMillis: Int, val isOn: () -> Boolean) {
        GUNSHOT("gunshot", 0.42f, 30, { ConfigSettings.enableGunshotSound }),
        BULLET_HIT("bullet_hit", 0.7f, 45, { ConfigSettings.enableBulletHitSound }),
        BULLETS_COLLISION("bullets_collision", 0.6f, 50, { ConfigSettings.enableBulletCollisionSound }),
        WALL_COLLISION("wall_collision", 0.5f, 90, { ConfigSettings.enableWallCollisionSound }),
        BOTS_COLLISION("bots_collision", 0.6f, 90, { ConfigSettings.enableBotCollisionSound }),
        DEATH("death", 1f, 50, { ConfigSettings.enableDeathExplosionSound });

        val sound = Sound.load("$file.wav")
        private var lastPlayed: Long? = null

        /** Many of the same sound at once would only be louder, so one is enough. */
        fun mayPlay(nanos: Long): Boolean {
            val last = lastPlayed
            if (last != null && nanos - last < gapMillis * 1_000_000L) return false
            lastPlayed = nanos
            return true
        }
    }

    /** How loud the page plays a battle that is seen from above, where all of it is equally far away. */
    private const val FROM_ABOVE = 0.8f
    private const val MAX_POWER = 3f

    init {
        Kind.values() // reads the sounds now, so the first of them in a battle does not wait for the files
        ClientEvents.onTickEvent.on(this) { tick -> if (isHeard) tick.events.forEach(::play) }
    }

    /** The page plays the sounds of the battle it shows. */
    internal val isHeard get() = ConfigSettings.enableSounds && !WebClient.isShowingBattle

    private fun play(event: Event) {
        val kind = kindOf(event) ?: return
        if (kind.mayPlay(System.nanoTime())) kind.sound?.play(loudnessOf(event, kind))
    }

    /** What is heard, unless nothing is, or the player has turned that kind of sound off. */
    internal fun kindOf(event: Event): Kind? = when (event) {
        is BulletFiredEvent -> Kind.GUNSHOT
        is BulletHitBotEvent -> Kind.BULLET_HIT
        is BulletHitBulletEvent -> Kind.BULLETS_COLLISION
        is BotHitWallEvent -> Kind.WALL_COLLISION
        is BotHitBotEvent -> Kind.BOTS_COLLISION
        is BotDeathEvent -> Kind.DEATH
        else -> null
    }?.takeIf { it.isOn() }

    /** From 0 to 1. A more powerful bullet is louder. */
    internal fun loudnessOf(event: Event, kind: Kind): Float {
        val power = when (event) {
            is BulletFiredEvent -> event.bullet.power
            is BulletHitBotEvent -> event.bullet.power
            else -> null
        }
        return FROM_ABOVE * kind.level * (if (power == null) 1f else 0.55f + 0.45f * power.toFloat() / MAX_POWER)
    }
}

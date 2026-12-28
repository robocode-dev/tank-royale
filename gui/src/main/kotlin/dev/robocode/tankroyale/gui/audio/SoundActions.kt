package dev.robocode.tankroyale.gui.audio

import dev.robocode.tankroyale.client.model.*
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import dev.robocode.tankroyale.gui.web.WebClient

object SoundActions {

    private val gunshot = Sound.load("gunshot.wav")
    private val bulletHit = Sound.load("bullet_hit.wav")
    private val wallCollision = Sound.load("wall_collision.wav")
    private val botsCollision = Sound.load("bots_collision.wav")
    private val bulletsCollision = Sound.load("bullets_collision.wav")
    private val deathExplosion = Sound.load("death.wav")

    init {
        ClientEvents.onTickEvent.on(this) { tick ->
            if (isHeard) tick.events.forEach { soundOf(it)?.play() }
        }
    }

    /** The page plays the sounds of the battle it shows. */
    internal val isHeard get() = ConfigSettings.enableSounds && !WebClient.isShowingBattle

    /** The sound of what has happened, unless it has none or the player has turned that kind of sound off. */
    internal fun soundOf(event: Event): Sound? = when (event) {
        is BulletFiredEvent -> gunshot.takeIf { ConfigSettings.enableGunshotSound }
        is BulletHitBotEvent -> bulletHit.takeIf { ConfigSettings.enableBulletHitSound }
        is BotHitWallEvent -> wallCollision.takeIf { ConfigSettings.enableWallCollisionSound }
        is BotHitBotEvent -> botsCollision.takeIf { ConfigSettings.enableBotCollisionSound }
        is BulletHitBulletEvent -> bulletsCollision.takeIf { ConfigSettings.enableBulletCollisionSound }
        is BotDeathEvent -> deathExplosion.takeIf { ConfigSettings.enableDeathExplosionSound }
        else -> null
    }
}

package dev.robocode.tankroyale.gui.audio

import dev.robocode.tankroyale.client.model.*
import dev.robocode.tankroyale.gui.client.ClientEvents
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import dev.robocode.tankroyale.gui.settings.ConfigSettings.SOUNDS_DIR
import dev.robocode.tankroyale.gui.web.WebClient

object SoundActions {

    private val gunshot = Sound.fromFile("$SOUNDS_DIR/gunshot.wav")
    private val bulletHit = Sound.fromFile("$SOUNDS_DIR/bullet_hit.wav")
    private val wallCollision = Sound.fromFile("$SOUNDS_DIR/wall_collision.wav")
    private val botsCollision = Sound.fromFile("$SOUNDS_DIR/bots_collision.wav")
    private val bulletsCollision = Sound.fromFile("$SOUNDS_DIR/bullets_collision.wav")
    private val deathExplosion = Sound.fromFile("$SOUNDS_DIR/death.wav")

    init {
        ClientEvents.onTickEvent.on(this) { playEventSounds(it) }
    }

    /** The page plays the sounds of the battle it shows. */
    internal val isHeard get() = ConfigSettings.enableSounds && !WebClient.isShowingBattle

    private fun playEventSounds(tickEvent: TickEvent) {
        if (isHeard) {
            tickEvent.events.forEach { event ->
                when (event) {
                    is BulletFiredEvent -> playGunshot()
                    is BulletHitBotEvent -> playBulletHit()
                    is BotHitWallEvent -> playWallCollision()
                    is BotHitBotEvent -> playBotsCollision()
                    is BulletHitBulletEvent -> playBulletsCollision()
                    is BotDeathEvent -> playDeathExplosion()
                    else -> {
                        // Do nothing
                    }
                }
            }
        }
    }

    private fun playGunshot() {
        if (ConfigSettings.enableGunshotSound) {
            gunshot.play()
        }
    }

    private fun playBulletHit() {
        if (ConfigSettings.enableBulletHitSound) {
            bulletHit.play()
        }
    }

    private fun playWallCollision() {
        if (ConfigSettings.enableWallCollisionSound) {
            wallCollision.play()
        }
    }

    private fun playBotsCollision() {
        if (ConfigSettings.enableBotCollisionSound) {
            botsCollision.play()
        }
    }

    private fun playBulletsCollision() {
        if (ConfigSettings.enableBulletCollisionSound) {
            bulletsCollision.play()
        }
    }

    private fun playDeathExplosion() {
        if (ConfigSettings.enableDeathExplosionSound) {
            deathExplosion.play()
        }
    }
}

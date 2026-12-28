package dev.robocode.tankroyale.gui.audio

import dev.robocode.tankroyale.client.model.*
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.spec.tempdir
import io.kotest.matchers.collections.shouldContainOnlyNulls
import io.kotest.matchers.collections.shouldNotContainNull
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.ByteArrayInputStream
import java.io.File
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.roundToInt

class SoundTest : FunSpec({

    val names = listOf(
        "gunshot.wav", "bullet_hit.wav", "bullets_collision.wav", "wall_collision.wav", "bots_collision.wav", "death.wav",
    )

    /** The page has the same rules for how loud a sound is, written in another language. */
    val pageCode = File("../web-ui/client/src/sound.ts").readText()

    fun File.writeSound(format: AudioFormat, frames: Int) = AudioSystem.write(
        AudioInputStream(ByteArrayInputStream(ByteArray(frames * format.frameSize) { it.toByte() }), format, frames.toLong()),
        AudioFileFormat.Type.WAVE, this,
    )

    context("SND-001").config(tags = setOf(Tag("SND-001"))) {
        test("SND-001: Positive: each of the six sounds can be played without any files beside the jar") {
            for (name in names) {
                val sound = Sound.load(name, folder = File("there-is-no-such-folder"))!!
                sound.format.run { listOf(sampleSizeInBits, channels, sampleRate.toInt()) } shouldBe listOf(16, 2, 44100)
                (sound.samples.size / sound.format.frameSize / sound.format.frameRate > 0.4) shouldBe true
                sound.samples.any { it.toInt() != 0 } shouldBe true
            }
        }

        test("SND-001: Positive: each of the six events has its own sound, which the player can turn off") {
            val bullet = BulletState(1, 1, 1.0, 10.0, 10.0, 0.0)
            val events = listOf(
                BulletFiredEvent(1, bullet), BulletHitBotEvent(1, 2, bullet, 4.0, 96.0), BulletHitBulletEvent(1, bullet, bullet),
                BotHitWallEvent(1, 1), BotHitBotEvent(1, 1, 2, 99.0, 10.0, 10.0, true), BotDeathEvent(1, 2),
            )
            events.map { "${SoundActions.kindOf(it)?.file}.wav" } shouldBe names
            SoundActions.Kind.values().map { it.sound }.shouldNotContainNull()
            SoundActions.kindOf(BulletHitWallEvent(1, bullet)) shouldBe null

            val switches = listOf(
                ConfigSettings::enableGunshotSound, ConfigSettings::enableBulletHitSound, ConfigSettings::enableBulletCollisionSound,
                ConfigSettings::enableWallCollisionSound, ConfigSettings::enableBotCollisionSound, ConfigSettings::enableDeathExplosionSound,
            )
            val before = switches.map { it.get() }
            try {
                switches.forEach { it.set(false) }
                events.map(SoundActions::kindOf).shouldContainOnlyNulls()
            } finally {
                switches.zip(before).forEach { (switch, wasOn) -> switch.set(wasOn) }
            }
        }

        test("SND-001: Positive: a volume is as loud as on the page, and 0 is silent") {
            listOf(100, 50, 0).map(Sound::share) shouldBe listOf(1f, 0.25f, 0f)
            pageCode shouldContain "gain.value = this.volume ** 2"
        }

        test("SND-001: Positive: each sound is as loud, and comes as often, as on the page") {
            val page = Regex("""\{file: '(\w+)', level: ([\d.]+), gap: ([\d.]+)}""")
                .findAll(pageCode)
                .associate { it.groupValues[1] to (it.groupValues[2].toFloat() to (it.groupValues[3].toFloat() * 1000).roundToInt()) }
            SoundActions.Kind.values().associate { it.file to (it.level to it.gapMillis) } shouldBe page
        }

        test("SND-001: Positive: a more powerful bullet is louder") {
            fun loudness(power: Double) =
                SoundActions.loudnessOf(BulletFiredEvent(1, BulletState(1, 1, power, 0.0, 0.0, 0.0)), SoundActions.Kind.GUNSHOT)
            loudness(3.0) shouldBe (0.8f * 0.42f plusOrMinus 0.001f)
            loudness(0.0) shouldBe (0.8f * 0.42f * 0.55f plusOrMinus 0.001f)
            pageCode shouldContain "0.55 + 0.45 * power" // where the power is a share of the largest
            pageCode shouldContain "happening.power / 3"
        }

        test("SND-001: Negative: the same sound is not played twice at once") {
            val start = 10_000_000_000L
            SoundActions.Kind.DEATH.run {
                listOf(0L, 49, 50, 51, 100).map { mayPlay(start + it * 1_000_000) } shouldBe listOf(true, false, true, false, true)
            }
        }
    }

    context("SND-002").config(tags = setOf(Tag("SND-002"))) {
        test("SND-002: Positive: the player's own file is used, and the built-in sounds for the rest") {
            val folder = tempdir()
            File(folder, "gunshot.wav").writeSound(AudioFormat(22050f, 16, 1, true, false), 100)
            Sound.load("gunshot.wav", folder)!!.run { format.sampleRate to samples.size } shouldBe (22050f to 200)
            Sound.load("death.wav", folder)!!.samples.contentEquals(Sound.load("death.wav")!!.samples) shouldBe true
        }

        test("SND-002: Positive: the player's own file can have 8 or 24 bits") {
            val folder = tempdir()
            File(folder, "gunshot.wav").writeSound(AudioFormat(8000f, 8, 1, false, false), 100)
            File(folder, "death.wav").writeSound(AudioFormat(48000f, 24, 2, true, false), 100)
            Sound.load("gunshot.wav", folder)!!.run { format.sampleSizeInBits to samples.size } shouldBe (16 to 200)
            Sound.load("death.wav", folder)!!.run { format.sampleSizeInBits to samples.size } shouldBe (16 to 400)
        }

        test("SND-002: Negative: a file that is empty, no sound or has too many channels is replaced by the built-in") {
            val folder = tempdir()
            File(folder, "gunshot.wav").writeText("This is not a sound, whatever its name says.")
            File(folder, "bullet_hit.wav").createNewFile()
            File(folder, "wall_collision.wav").mkdir()
            File(folder, "death.wav").writeSound(AudioFormat(44100f, 16, 2, true, false), 0)
            File(folder, "bots_collision.wav").writeSound(AudioFormat(44100f, 16, 6, true, false), 100)
            for (name in listOf("bots_collision.wav", "gunshot.wav", "bullet_hit.wav", "wall_collision.wav", "death.wav")) {
                Sound.load(name, folder)!!.samples.contentEquals(Sound.load(name)!!.samples) shouldBe true
            }
        }
    }
})

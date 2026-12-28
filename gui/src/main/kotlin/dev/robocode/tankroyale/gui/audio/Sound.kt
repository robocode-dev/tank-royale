package dev.robocode.tankroyale.gui.audio

import dev.robocode.tankroyale.gui.settings.ConfigSettings
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioFormat.Encoding.PCM_SIGNED
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.FloatControl
import javax.sound.sampled.LineEvent
import kotlin.math.log10

/** A sound that has been read completely, so that only a loudspeaker is needed to play it. */
class Sound private constructor(val format: AudioFormat, val samples: ByteArray) {

    companion object {
        /** The sounds are in the jar once, where the page in the browser gets them too. */
        private const val BUILT_IN = "/web-client/sounds"

        /** The player's own file in the [folder] if it is there and can be read, and otherwise the built-in sound. */
        fun load(name: String, folder: File = File(ConfigSettings.SOUNDS_DIR)): Sound? =
            File(folder, name).takeIf { it.isFile }?.let { read { it.inputStream() } }
                ?: read { Sound::class.java.getResourceAsStream("$BUILT_IN/$name") }

        private fun read(open: () -> InputStream?): Sound? = try {
            open()?.use { file ->
                AudioSystem.getAudioInputStream(BufferedInputStream(file)).use { audio ->
                    if (audio.format.channels > 2) return null // Java reads it, but cannot play it on most computers
                    // Every computer with sound can play 16 bits, which is not so for all that a WAV file can have.
                    val format = audio.format.run {
                        AudioFormat(PCM_SIGNED, sampleRate, 16, channels, channels * 2, sampleRate, false)
                    }
                    val samples = AudioSystem.getAudioInputStream(format, audio).use { it.readBytes() }
                    val length = samples.size - samples.size % format.frameSize // the file may have been cut off
                    if (length == 0) null else Sound(format, samples.copyOf(length))
                }
            }
        } catch (_: Exception) {
            null // it is not a sound that Java can read
        }

        /**
         * The share of a sound that is left at a volume from 0 to 100. It is a quarter at 50, as on the page in the browser,
         * so that a number means the same in both.
         */
        internal fun share(volume: Int): Float = (volume.coerceIn(0, 100) / 100f).let { it * it }
    }

    /** Plays it at the volume the player has set. A [loudness] below 1 makes it quieter than that. */
    fun play(loudness: Float) {
        try {
            AudioSystem.getClip().apply {
                addLineListener { if (it.type == LineEvent.Type.STOP) close() }
                open(format, samples, 0, samples.size)
                try {
                    turnDownTo(share(ConfigSettings.soundVolume) * loudness)
                } catch (_: Exception) {
                    // Ignore if volume control is not supported or fails
                }
                start()
            }
        } catch (_: Exception) {
            // Ignore if the audio format is not supported by the system or playback fails
        }
    }

    private fun javax.sound.sampled.Clip.turnDownTo(share: Float) {
        when {
            isControlSupported(FloatControl.Type.MASTER_GAIN) -> {
                val control = getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                control.value = (20 * log10(share)).coerceIn(control.minimum, control.maximum)
            }
            isControlSupported(FloatControl.Type.VOLUME) -> {
                val control = getControl(FloatControl.Type.VOLUME) as FloatControl
                control.value = control.minimum + (control.maximum - control.minimum) * share
            }
        }
    }
}

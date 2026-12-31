package en.ludo.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import en.ludo.R
import kotlin.random.Random

/** Short sound effects. Call [release] when the screen is gone. */
class SoundPlayer(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val ids = IntArray(Sound.entries.size) { pool.load(context, Sound.entries[it].resource, 1) }

    fun play(sound: Sound) {
        // Real steps never sound exactly the same.
        val rate = if (sound == Sound.STEP) 0.94f + Random.nextFloat() * 0.12f else 1f
        pool.play(ids[sound.ordinal], 1f, 1f, 1, 0, rate)
    }

    fun release() = pool.release()

    private val Sound.resource: Int
        get() = when (this) {
            Sound.ROLL -> R.raw.roll
            Sound.STEP -> R.raw.step
            Sound.CAPTURE -> R.raw.capture
            Sound.HOME -> R.raw.home
            Sound.WIN -> R.raw.win
            Sound.NO_MOVE -> R.raw.no_move
        }
}

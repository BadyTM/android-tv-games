package en.hiddenbadge.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import en.hiddenbadge.R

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
        pool.play(ids[sound.ordinal], 1f, 1f, 1, 0, 1f)
    }

    fun release() = pool.release()

    private val Sound.resource: Int
        get() = when (this) {
            Sound.CARD -> R.raw.card
            Sound.FLIP -> R.raw.flip
            Sound.SHOT -> R.raw.shot
            Sound.DODGE -> R.raw.dodge
            Sound.HIT -> R.raw.hit
            Sound.HEAL -> R.raw.heal
            Sound.EXPLOSION -> R.raw.explosion
            Sound.OUT -> R.raw.out
            Sound.TURN -> R.raw.turn
            Sound.WIN -> R.raw.win
        }
}

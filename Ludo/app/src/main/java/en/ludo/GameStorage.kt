package en.ludo

import android.content.Context
import en.ludo.rules.GameState
import en.ludo.rules.SavedGame

/** Keeps the unfinished game and the sound setting on the device. */
class GameStorage(context: Context) {
    private val preferences = context.getSharedPreferences("ludo", Context.MODE_PRIVATE)

    fun loadGame(): GameState? = preferences.getString(KEY_GAME, null)?.let(SavedGame::decode)

    fun loadSoundOn(): Boolean = preferences.getBoolean(KEY_SOUND, true)

    /** A null [game] means there is nothing to continue. */
    fun save(game: GameState?, isSoundOn: Boolean) {
        preferences.edit()
            .putString(KEY_GAME, game?.let(SavedGame::encode))
            .putBoolean(KEY_SOUND, isSoundOn)
            .apply()
    }

    private companion object {
        const val KEY_GAME = "game"
        const val KEY_SOUND = "sound"
    }
}

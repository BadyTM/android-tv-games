package en.ludo

import android.content.Context
import en.ludo.rules.GameState
import en.ludo.rules.PLAYER_COUNTS
import en.ludo.rules.SavedGame

/** Keeps the unfinished game and the settings on the device. */
class GameStorage(context: Context) {
    private val preferences = context.getSharedPreferences("ludo", Context.MODE_PRIVATE)

    fun loadGame(): GameState? = preferences.getString(KEY_GAME, null)?.let(SavedGame::decode)

    fun loadSoundOn(): Boolean = preferences.getBoolean(KEY_SOUND, true)

    fun loadPlayerCount(): Int =
        preferences.getInt(KEY_PLAYERS, PLAYER_COUNTS.first).coerceIn(PLAYER_COUNTS)

    /** A null [game] means there is nothing to continue. */
    fun save(game: GameState?, isSoundOn: Boolean, playerCount: Int) {
        preferences.edit()
            .putString(KEY_GAME, game?.let(SavedGame::encode))
            .putBoolean(KEY_SOUND, isSoundOn)
            .putInt(KEY_PLAYERS, playerCount)
            .apply()
    }

    private companion object {
        const val KEY_GAME = "game"
        const val KEY_SOUND = "sound"
        const val KEY_PLAYERS = "players"
    }
}

package en.ludo

import android.content.Context
import en.ludo.rules.GameState
import en.ludo.rules.PLAYER_COUNTS
import en.ludo.rules.Player
import en.ludo.rules.SEAT_COUNT
import en.ludo.rules.SavedGame
import en.ludo.ui.GameSession
import en.ludo.ui.PieceColor
import en.ludo.ui.PlayerName

/** Keeps the unfinished game and the settings on the device. */
class GameStorage(context: Context) {
    private val preferences = context.getSharedPreferences("ludo", Context.MODE_PRIVATE)

    fun loadGame(): GameState? = preferences.getString(KEY_GAME, null)?.let(SavedGame::decode)

    fun loadSoundOn(): Boolean = preferences.getBoolean(KEY_SOUND, true)

    fun loadPhoneOn(): Boolean = preferences.getBoolean(KEY_PHONE, false)

    fun loadPlayerCount(): Int =
        preferences.getInt(KEY_PLAYERS, PLAYER_COUNTS.first).coerceIn(PLAYER_COUNTS)

    /** Names by player. Never contain a line break, see [PlayerName]. */
    fun loadNames(): List<String> {
        val names = preferences.getString(KEY_NAMES, null)?.split("\n").orEmpty()
        return List(Player.entries.size) { PlayerName.clean(names.getOrElse(it) { "" }) }
    }

    /** Colors chosen for the next new game, by seat. */
    fun loadChosenColors(): List<PieceColor> = loadColors(KEY_CHOSEN_COLORS)

    /** Colors of the unfinished game, by seat. */
    fun loadGameColors(): List<PieceColor> = loadColors(KEY_GAME_COLORS)

    /** Anything unexpected falls back to the default. */
    private fun loadColors(key: String): List<PieceColor> {
        val names = preferences.getString(key, null)?.split(",").orEmpty()
        val colors = names.mapNotNull { name -> PieceColor.entries.find { it.name == name } }.distinct()
        return colors.takeIf { it.size == SEAT_COUNT } ?: PieceColor.DEFAULTS
    }

    fun save(session: GameSession) {
        preferences.edit()
            .putString(KEY_GAME, session.gameToSave?.let(SavedGame::encode))
            .putString(KEY_GAME_COLORS, encode(session.gameColors))
            .putString(KEY_CHOSEN_COLORS, encode(session.chosenColors))
            .putString(KEY_NAMES, session.names.joinToString("\n"))
            .putBoolean(KEY_SOUND, session.isSoundOn)
            .putBoolean(KEY_PHONE, session.isPhoneOn)
            .putInt(KEY_PLAYERS, session.playerCount)
            .apply()
    }

    private fun encode(colors: List<PieceColor>): String = colors.joinToString(",") { it.name }

    private companion object {
        const val KEY_GAME = "game"
        const val KEY_SOUND = "sound"
        const val KEY_NAMES = "names"
        const val KEY_PHONE = "phone"
        const val KEY_PLAYERS = "players"
        const val KEY_GAME_COLORS = "game_colors"
        const val KEY_CHOSEN_COLORS = "chosen_colors"
    }
}

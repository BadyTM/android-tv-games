package en.hiddenbadge

import android.content.Context
import en.hiddenbadge.remote.PhoneRoster
import en.hiddenbadge.remote.SavedSeats
import en.hiddenbadge.rules.PLAYER_COUNTS
import en.hiddenbadge.rules.SavedGame
import en.hiddenbadge.ui.GameSession

/** Keeps the unfinished game with the seats of its phones on the device. It has all the secrets. */
class GameStorage(context: Context) {
    private val preferences = context.getSharedPreferences("hiddenbadge", Context.MODE_PRIVATE)

    /** The game and its seats are useless without each other. */
    private val game = preferences.getString(KEY_GAME, null)?.let(SavedGame::decode)
    private val seats = preferences.getString(KEY_SEATS, null)?.let(SavedSeats::decode)
    private val isComplete = game != null && game.players.size == seats?.size

    val savedGame = game.takeIf { isComplete }

    val isSoundOn = preferences.getBoolean(KEY_SOUND, true)

    fun createRoster() = PhoneRoster(
        gameSeats = seats.takeIf { isComplete }.orEmpty(),
        seatCount = preferences.getInt(KEY_PLAYERS, PLAYER_COUNTS.first).coerceIn(PLAYER_COUNTS),
    )

    fun save(session: GameSession, roster: PhoneRoster) {
        val game = session.gameToSave
        preferences.edit()
            .putString(KEY_GAME, game?.let(SavedGame::encode))
            .putString(KEY_SEATS, game?.let { SavedSeats.encode(roster.gameSeats) })
            .putInt(KEY_PLAYERS, roster.seatCount)
            .putBoolean(KEY_SOUND, session.isSoundOn)
            .apply()
    }

    private companion object {
        const val KEY_GAME = "game"
        const val KEY_SEATS = "seats"
        const val KEY_PLAYERS = "players"
        const val KEY_SOUND = "sound"
    }
}

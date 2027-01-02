package en.hiddenbadge.remote

import en.hiddenbadge.ui.PlayerName

/** Turns the seats of a game into a text and back. One line is the id of the phone, a space and the name. */
object SavedSeats {
    fun encode(seats: List<GameSeat>): String = seats.joinToString("\n") { "${it.phoneId} ${it.name}" }

    /** Returns null for damaged text. */
    fun decode(text: String): List<GameSeat>? {
        val seats = text.split("\n").map { GameSeat(it.substringBefore(" "), PlayerName.clean(it.substringAfter(" ", ""))) }
        val ids = seats.map { it.phoneId }
        return seats.takeIf { ids.all(HttpRequest.PHONE_ID::matches) && ids.toSet().size == ids.size }
    }
}

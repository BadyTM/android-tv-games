package en.ludo.rules

const val TRACK_SIZE = 40
const val SEAT_COUNT = 4
const val PIECES_PER_SEAT = 4
const val DIE_MAX = 6
val PLAYER_COUNTS = 2..SEAT_COUNT

/** Rolls a seat gets to throw a 6 when it has nothing to move. */
const val MAX_TRIES = 3

/*
 * A piece's position is the number of steps it has made from its seat's start field:
 * YARD, then 0..39 on the track, then 40..43 in the home fields.
 */
const val YARD = -1
const val FIRST_HOME = TRACK_SIZE
const val LAST_HOME = FIRST_HOME + PIECES_PER_SEAT - 1

/**
 * Immutable state of one game.
 *
 * @property pieces positions of the pieces, by seat ordinal and piece index
 * @property current seat whose turn it is
 * @property lastRoll the last rolled value, kept after the turn passes so it can be shown
 * @property awaitingMove true when [lastRoll] must be used for a move, false when it is time to roll
 * @property failedRolls rolls already spent in this turn trying to get a 6
 * @property playerCount every player has one seat, see [playerOf]
 */
data class GameState(
    val pieces: List<List<Int>> = List(SEAT_COUNT) { List(PIECES_PER_SEAT) { YARD } },
    val current: Seat = Seat.A,
    val lastRoll: Int? = null,
    val awaitingMove: Boolean = false,
    val failedRolls: Int = 0,
    val playerCount: Int = 2,
) {
    val winner: Player?
        get() = Seat.entries.firstOrNull(::isFinished)?.let(::playerOf)

    /** The player who owns [seat], or null when the seat does not play. */
    fun playerOf(seat: Seat): Player? = playerOf(seat, playerCount)

    fun piecesOf(seat: Seat): List<Int> = pieces[seat.ordinal]

    fun isFinished(seat: Seat): Boolean = piecesOf(seat).all { it >= FIRST_HOME }

    fun hasPieceOnTrack(seat: Seat): Boolean = piecesOf(seat).any(::isOnTrack)
}

/** Two players sit opposite each other, more players fill the seats in order. */
fun playerOf(seat: Seat, playerCount: Int): Player? {
    val seats = if (playerCount == 2) OPPOSITE_SEATS else Seat.entries
    return Player.entries.getOrNull(seats.indexOf(seat))?.takeIf { it.ordinal < playerCount }
}

private val OPPOSITE_SEATS = listOf(Seat.A, Seat.C)

fun isOnTrack(position: Int): Boolean = position in 0 until TRACK_SIZE

/** Shared track index of a piece of [seat] that is on the track at [position]. */
fun trackField(seat: Seat, position: Int): Int {
    require(isOnTrack(position)) { "Position $position is not on the track" }
    return (seat.startField + position) % TRACK_SIZE
}

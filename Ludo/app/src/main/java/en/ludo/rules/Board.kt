package en.ludo.rules

const val FIELDS_PER_SEAT = 10

/**
 * Sizes of a board, which has a seat for every player but never fewer than four.
 * Every seat has as many home fields as pieces.
 *
 * A piece's position is the number of steps it has made from its seat's start field:
 * [YARD], then 0 until [trackSize] on the track, then [firstHome]..[lastHome] in the home fields.
 */
class Board private constructor(val seatCount: Int, val pieceCount: Int) {
    val seats: List<Seat> = Seat.entries.take(seatCount)
    val trackSize = seatCount * FIELDS_PER_SEAT
    val firstHome = trackSize
    val lastHome = firstHome + pieceCount - 1

    fun isOnTrack(position: Int): Boolean = position in 0 until trackSize

    /** Index of the seat's start field on the shared track. */
    fun startField(seat: Seat): Int = seat.ordinal * FIELDS_PER_SEAT

    /** Shared track index of a piece of [seat] that is on the track at [position]. */
    fun trackField(seat: Seat, position: Int): Int {
        require(isOnTrack(position)) { "Position $position is not on the track" }
        return (startField(seat) + position) % trackSize
    }

    fun next(seat: Seat): Seat = seats[(seat.ordinal + 1) % seatCount]

    companion object {
        private const val MIN_SEATS = 4
        private val boards = (MIN_SEATS..PLAYER_COUNTS.last).map { seats -> PIECE_COUNTS.map { Board(seats, it) } }

        fun of(playerCount: Int, pieceCount: Int = PIECE_COUNTS.last): Board =
            boards[(playerCount - MIN_SEATS).coerceAtLeast(0)][pieceCount - PIECE_COUNTS.first]
    }
}

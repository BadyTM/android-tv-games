package en.ludo.rules

const val PIECES_PER_SEAT = 4
const val DIE_MAX = 6
val PLAYER_COUNTS = 2..6

/** Rolls a seat gets to throw a 6 when it has nothing to move. */
const val MAX_TRIES = 3

/** Position of a piece that is not in the game yet. For the others see [Board]. */
const val YARD = -1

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
    val pieces: List<List<Int>> = emptyPieces(Board.of(2)),
    val current: Seat = Seat.A,
    val lastRoll: Int? = null,
    val awaitingMove: Boolean = false,
    val failedRolls: Int = 0,
    val playerCount: Int = 2,
) {
    /** Given by the number of players, the same object every time. */
    val board: Board get() = Board.of(playerCount)

    init {
        require(pieces.size == board.seatCount) { "${pieces.size} seats for $playerCount players" }
    }

    val winner: Player?
        get() = board.seats.firstOrNull(::isFinished)?.let(::playerOf)

    /** The player who owns [seat], or null when the seat does not play. */
    fun playerOf(seat: Seat): Player? = playerOf(seat, playerCount)

    fun piecesOf(seat: Seat): List<Int> = pieces[seat.ordinal]

    fun isFinished(seat: Seat): Boolean = piecesOf(seat).all { it >= board.firstHome }

    fun hasPieceOnTrack(seat: Seat): Boolean = piecesOf(seat).any(board::isOnTrack)

    companion object {
        fun newGame(playerCount: Int) =
            GameState(pieces = emptyPieces(Board.of(playerCount)), playerCount = playerCount)
    }
}

private fun emptyPieces(board: Board) = List(board.seatCount) { List(PIECES_PER_SEAT) { YARD } }

/** Two players sit opposite each other, more players fill the seats in order. */
fun playerOf(seat: Seat, playerCount: Int): Player? {
    val seats = if (playerCount == 2) OPPOSITE_SEATS else Seat.entries
    return Player.entries.getOrNull(seats.indexOf(seat))?.takeIf { it.ordinal < playerCount }
}

private val OPPOSITE_SEATS = listOf(Seat.A, Seat.C)

package en.ludo.ui

import en.ludo.rules.Board
import en.ludo.rules.PIECE_COUNTS
import en.ludo.rules.PLAYER_COUNTS
import en.ludo.rules.Seat
import en.ludo.rules.YARD
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Center of a field. Neighbors on the track are 1 apart, 0,0 is the middle of the board. */
data class Spot(val x: Float, val y: Float)

/**
 * Where the fields of a [board] are. Independent of the screen size.
 *
 * Every seat has an arm pointing out from the middle: two lanes of the track with the home
 * fields between them. Four arms make the usual cross, more of them a star.
 */
class BoardGeometry private constructor(private val board: Board) {
    private val seatCount = board.seatCount

    /** The cross is on a square board, a star on a round one. */
    val isSquare = seatCount == 4

    /** Distance from the middle to where the lanes of two arms meet. */
    private val inner = 1 / tan(PI / seatCount)
    private val tip = inner + LANE_LENGTH

    /** Spots of the shared track, by track index. */
    val track: List<Spot> = board.seats.flatMap { seat ->
        val own = (LANE_LENGTH downTo 0).map { spot(angleOf(seat), inner + it, 1.0) }
        val next = angleOf(board.next(seat))
        own + (1..LANE_LENGTH).map { spot(next, inner + it, -1.0) } + spot(next, tip, 0.0)
    }

    private val homes = board.seats.map { seat ->
        List(board.pieceCount) { spot(angleOf(seat), tip - 1 - it, 0.0) }
    }

    private val fullYards = board.seats.map { seat ->
        val angle = angleOf(seat) + PI / seatCount // Between two arms.
        if (isSquare) {
            val side = sqrt(0.5)
            listOf(0.0 to side, -side to 0.0, side to 0.0, 0.0 to -side).map { (x, y) -> spot(angle, SQUARE_YARD + x, y) }
        } else {
            val middle = tip * 0.93 + 0.15
            listOf(0.5 to 0.5, -0.5 to 0.5, 0.5 to -0.5, -0.5 to -0.5).map { (x, y) -> spot(angle, middle + x, y) }
        }
    }

    /** With fewer pieces they stand together in the middle of the yard, the same way for every seat. */
    private val yards = if (board.pieceCount == PIECE_COUNTS.last) fullYards else fullYards.map { spots ->
        val x = spots.map { it.x }.average().toFloat()
        val y = spots.map { it.y }.average().toFloat()
        SMALL_YARDS[board.pieceCount - 1].map { Spot(x + it.x, y + it.y) }
    }

    /** From the middle of the board to its edge. */
    val radius: Float =
        if (isSquare) tip.toFloat() + 0.75f
        else (track + fullYards.flatten()).maxOf { hypot(it.x, it.y) } + 0.6f

    /** Home spots of [seat], from the first one to the last one. */
    fun home(seat: Seat): List<Spot> = homes[seat.ordinal]

    fun yard(seat: Seat): List<Spot> = yards[seat.ordinal]

    /** Spot of piece number [piece] of [seat] at a [position] used by the rules. */
    fun spotOf(seat: Seat, piece: Int, position: Int): Spot = when {
        position == YARD -> yard(seat)[piece]
        board.isOnTrack(position) -> track[board.trackField(seat, position)]
        else -> home(seat)[position - board.firstHome]
    }

    /** Clockwise from the bottom. Six arms are turned, so that the first one is on the left like its card. */
    private fun angleOf(seat: Seat): Double {
        val first = if (seatCount == 6) PI / 2 + PI / seatCount else PI / 2
        return first + 2 * PI * seat.ordinal / seatCount
    }

    /** @param side distance from the axis of the arm, clockwise */
    private fun spot(angle: Double, distance: Double, side: Double) = Spot(
        (distance * cos(angle) - side * sin(angle)).toFloat(),
        (distance * sin(angle) + side * cos(angle)).toFloat(),
    )

    companion object {
        /** Fields of a lane after the one shared with the next arm. */
        private const val LANE_LENGTH = 4
        private val SQUARE_YARD = 3.5 * sqrt(2.0)

        /** One piece, a pair and a triangle. */
        private val SMALL_YARDS = listOf(
            listOf(Spot(0f, 0f)),
            listOf(Spot(-0.5f, 0f), Spot(0.5f, 0f)),
            listOf(Spot(0f, -0.58f), Spot(-0.5f, 0.29f), Spot(0.5f, 0.29f)),
        )

        private val geometries = PLAYER_COUNTS.flatMap { players -> PIECE_COUNTS.map { Board.of(players, it) } }
            .distinct().associateWith(::BoardGeometry)

        fun of(board: Board): BoardGeometry = geometries.getValue(board)
    }
}

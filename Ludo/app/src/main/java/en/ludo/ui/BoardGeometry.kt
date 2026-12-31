package en.ludo.ui

import en.ludo.rules.FIRST_HOME
import en.ludo.rules.PIECES_PER_SEAT
import en.ludo.rules.Seat
import en.ludo.rules.TRACK_SIZE
import en.ludo.rules.YARD
import en.ludo.rules.isOnTrack
import en.ludo.rules.trackField

/** A cell of the 11x11 board grid, counted from the top left corner. */
data class Cell(val column: Int, val row: Int) {
    /** This cell after turning the whole board by a quarter clockwise. */
    fun turned(): Cell = Cell(BoardGeometry.GRID_SIZE - 1 - row, column)
}

/** Where the board fields are on the grid. Independent of the screen size. */
object BoardGeometry {
    const val GRID_SIZE = 11

    // Fields are listed for seat A, whose start is at the bottom. Other seats are quarter turns.
    private val firstTrack = listOf(
        Cell(4, 10), Cell(4, 9), Cell(4, 8), Cell(4, 7), Cell(4, 6),
        Cell(3, 6), Cell(2, 6), Cell(1, 6), Cell(0, 6), Cell(0, 5),
    )
    private val firstHome = List(PIECES_PER_SEAT) { Cell(5, 9 - it) }
    private val firstYard = listOf(Cell(1, 8), Cell(2, 8), Cell(1, 9), Cell(2, 9))

    /** Cells of the shared track, by track index. */
    val track: List<Cell> = Seat.entries.flatMap { firstTrack.turnedFor(it) }

    private val homes = Seat.entries.map { firstHome.turnedFor(it) }
    private val yards = Seat.entries.map { firstYard.turnedFor(it) }

    init {
        check(track.size == TRACK_SIZE)
    }

    /** Home cells of [seat], from the first one to the last one. */
    fun home(seat: Seat): List<Cell> = homes[seat.ordinal]

    fun yard(seat: Seat): List<Cell> = yards[seat.ordinal]

    /** Cell of piece number [piece] of [seat] at a [position] used by the rules. */
    fun cellOf(seat: Seat, piece: Int, position: Int): Cell = when {
        position == YARD -> yard(seat)[piece]
        isOnTrack(position) -> track[trackField(seat, position)]
        else -> home(seat)[position - FIRST_HOME]
    }

    private fun List<Cell>.turnedFor(seat: Seat): List<Cell> = map { cell ->
        var result = cell
        repeat(seat.ordinal) { result = result.turned() }
        result
    }
}

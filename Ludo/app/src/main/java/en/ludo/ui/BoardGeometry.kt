package en.ludo.ui

import en.ludo.rules.FIRST_HOME
import en.ludo.rules.PIECES_PER_COLOR
import en.ludo.rules.PlayerColor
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

    // Fields are listed for red, whose start is at the bottom. Other colors are quarter turns.
    private val redTrack = listOf(
        Cell(4, 10), Cell(4, 9), Cell(4, 8), Cell(4, 7), Cell(4, 6),
        Cell(3, 6), Cell(2, 6), Cell(1, 6), Cell(0, 6), Cell(0, 5),
    )
    private val redHome = List(PIECES_PER_COLOR) { Cell(5, 9 - it) }
    private val redYard = listOf(Cell(1, 8), Cell(2, 8), Cell(1, 9), Cell(2, 9))

    /** Cells of the shared track, by track index. */
    val track: List<Cell> = PlayerColor.entries.flatMap { redTrack.turnedFor(it) }

    private val homes = PlayerColor.entries.map { redHome.turnedFor(it) }
    private val yards = PlayerColor.entries.map { redYard.turnedFor(it) }

    init {
        check(track.size == TRACK_SIZE)
    }

    /** Home cells of [color], from the first one to the last one. */
    fun home(color: PlayerColor): List<Cell> = homes[color.ordinal]

    fun yard(color: PlayerColor): List<Cell> = yards[color.ordinal]

    /** Cell of piece number [piece] of [color] at a [position] used by the rules. */
    fun cellOf(color: PlayerColor, piece: Int, position: Int): Cell = when {
        position == YARD -> yard(color)[piece]
        isOnTrack(position) -> track[trackField(color, position)]
        else -> home(color)[position - FIRST_HOME]
    }

    private fun List<Cell>.turnedFor(color: PlayerColor): List<Cell> = map { cell ->
        var result = cell
        repeat(color.ordinal) { result = result.turned() }
        result
    }
}

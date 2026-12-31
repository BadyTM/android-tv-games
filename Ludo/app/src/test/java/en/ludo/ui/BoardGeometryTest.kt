package en.ludo.ui

import en.ludo.rules.LAST_HOME
import en.ludo.rules.PlayerColor
import en.ludo.rules.YARD
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardGeometryTest {
    private val track = BoardGeometry.track

    @Test
    fun `all 72 fields are distinct and on the grid`() {
        val cells = track + PlayerColor.entries.flatMap { BoardGeometry.home(it) + BoardGeometry.yard(it) }
        assertEquals(72, cells.toSet().size)
        val grid = 0 until BoardGeometry.GRID_SIZE
        assertTrue(cells.all { it.column in grid && it.row in grid })
    }

    @Test
    fun `track is a closed loop of neighbors`() {
        track.forEachIndexed { index, cell ->
            assertNeighbors(cell, track[(index + 1) % track.size])
        }
    }

    @Test
    fun `home continues from the last track field before the start`() {
        for (color in PlayerColor.entries) {
            val lastField = track[(color.startField + track.size - 1) % track.size]
            (listOf(lastField) + BoardGeometry.home(color)).zipWithNext(::assertNeighbors)
        }
    }

    @Test
    fun `piece walks from its start field to the last home field`() {
        for (color in PlayerColor.entries) {
            val path = (0..LAST_HOME).map { BoardGeometry.cellOf(color, piece = 0, position = it) }
            assertEquals(track[color.startField], path.first())
            assertEquals(BoardGeometry.home(color).last(), path.last())
            path.zipWithNext(::assertNeighbors)
            assertEquals(BoardGeometry.yard(color)[2], BoardGeometry.cellOf(color, piece = 2, position = YARD))
        }
    }

    private fun assertNeighbors(a: Cell, b: Cell) =
        assertEquals("$a and $b", 1, abs(a.column - b.column) + abs(a.row - b.row))
}

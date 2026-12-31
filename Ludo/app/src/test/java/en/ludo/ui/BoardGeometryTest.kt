package en.ludo.ui

import en.ludo.rules.PlayerColor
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

    private fun assertNeighbors(a: Cell, b: Cell) =
        assertEquals("$a and $b", 1, abs(a.column - b.column) + abs(a.row - b.row))
}

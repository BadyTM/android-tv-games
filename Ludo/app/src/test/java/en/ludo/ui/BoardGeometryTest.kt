package en.ludo.ui

import en.ludo.rules.Board
import en.ludo.rules.PIECE_COUNTS
import en.ludo.rules.PLAYER_COUNTS
import en.ludo.rules.Seat
import en.ludo.rules.YARD
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardGeometryTest {
    private val boards = PLAYER_COUNTS.flatMap { players -> PIECE_COUNTS.map { Board.of(players, it) } }.distinct()

    private fun distance(a: Spot, b: Spot) = hypot(a.x - b.x, a.y - b.y)

    private fun assertNeighbors(a: Spot, b: Spot) = assertEquals("$a and $b", 1f, distance(a, b), 0.001f)

    @Test
    fun `fields never overlap and fit on the board`() {
        assertEquals(listOf(4, 5, 6), boards.map { it.seatCount }.distinct())
        for (board in boards) {
            val geometry = BoardGeometry.of(board)
            val spots = geometry.track + board.seats.flatMap { geometry.home(it) + geometry.yard(it) }
            assertEquals(board.seatCount * (10 + 2 * board.pieceCount), spots.size)
            for (i in spots.indices) for (j in 0 until i) {
                assertTrue("${board.seatCount}: ${spots[i]} ${spots[j]}", distance(spots[i], spots[j]) > 0.9f)
            }
            val edge = geometry.radius - 0.5f
            assertTrue(spots.all { if (geometry.isSquare) maxOf(abs(it.x), abs(it.y)) < edge else hypot(it.x, it.y) < edge })
        }
    }

    @Test
    fun `four seats make the usual cross`() {
        val geometry = BoardGeometry.of(Board.of(2))
        fun List<Spot>.rounded() = map { Math.round(it.x * 2) / 2f to Math.round(it.y * 2) / 2f }.toSet()
        assertEquals(-1f, geometry.track[0].x, 0.001f)
        assertEquals(5f, geometry.track[0].y, 0.001f)
        assertEquals(setOf(0f to 4f, 0f to 3f, 0f to 2f, 0f to 1f), geometry.home(Seat.A).rounded().map { (x, y) -> x + 0f to y }.toSet())
        assertEquals(setOf(-4f to 3f, -3f to 3f, -4f to 4f, -3f to 4f), geometry.yard(Seat.A).rounded())
    }

    @Test
    fun `piece walks from its start field around the track to the last home field`() {
        for (board in boards) {
            val geometry = BoardGeometry.of(board)
            (geometry.track + geometry.track.first()).zipWithNext(::assertNeighbors)
            for (seat in board.seats) {
                val path = (0..board.lastHome).map { geometry.spotOf(seat, piece = 0, position = it) }
                assertEquals(geometry.track[board.startField(seat)], path.first())
                assertEquals(geometry.home(seat).last(), path.last())
                path.zipWithNext(::assertNeighbors)
                assertEquals(geometry.yard(seat).last(), geometry.spotOf(seat, piece = board.pieceCount - 1, position = YARD))
            }
        }
    }
}

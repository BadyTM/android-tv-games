package en.ludo.rules

import en.ludo.rules.Seat.B
import en.ludo.rules.Seat.D
import en.ludo.rules.Seat.A
import en.ludo.rules.Seat.C
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRulesTest {
    private val yard = listOf(YARD, YARD, YARD, YARD)
    private val finished = listOf(40, 41, 42, 43)

    private fun state(
        a: List<Int> = yard,
        b: List<Int> = yard,
        c: List<Int> = yard,
        d: List<Int> = yard,
        current: Seat = A,
        players: Int = 2,
    ) = GameState(listOf(a, b, c, d), current, playerCount = players)

    private fun GameState.roll(value: Int) = GameRules { value }.roll(this)
    private fun GameState.targets() = GameRules { 1 }.legalMoves(this).map { it.to }
    private fun GameState.move(piece: Int): GameState {
        val rules = GameRules { 1 }
        return rules.move(this, rules.legalMoves(this).single { it.piece == piece })
    }

    // Setup

    @Test
    fun `new game has all pieces in the yard and a starts`() {
        val game = GameState()
        assertEquals(state(), game)
        assertNull(game.winner)
        assertFalse(game.awaitingMove)
    }

    @Test
    fun `seats are split by the number of players`() {
        fun owners(players: Int) = Seat.entries.map { state(players = players).playerOf(it) }
        assertEquals(listOf(Player.ONE, Player.TWO, Player.ONE, Player.TWO), owners(2))
        assertEquals(listOf(Player.ONE, Player.TWO, Player.THREE, null), owners(3))
        assertEquals(listOf(Player.ONE, Player.TWO, Player.THREE, Player.FOUR), owners(4))
    }

    @Test
    fun `starts are ten fields apart`() {
        assertEquals(listOf(0, 10, 20, 30), Seat.entries.map { it.startField })
    }

    @Test
    fun `turn order is a, b, c, d`() {
        val onTrack = listOf(5, YARD, YARD, YARD)
        var game = state(onTrack, onTrack, onTrack, onTrack)
        val order = List(5) { game.current.also { game = game.roll(1).move(0) } }
        assertEquals(listOf(A, B, C, D, A), order)
    }

    @Test
    fun `d is skipped with three players`() {
        val onTrack = listOf(5, YARD, YARD, YARD)
        val game = state(onTrack, onTrack, onTrack, current = C, players = 3).roll(1).move(0)
        assertEquals(A, game.current)
    }

    // Rolling

    @Test
    fun `three rolls without a six pass the turn`() {
        val first = state().roll(1)
        assertEquals(A, first.current)
        val second = first.roll(5)
        assertEquals(A, second.current)
        val third = second.roll(3)
        assertEquals(B, third.current)
        assertEquals(0, third.failedRolls)
        assertEquals(3, third.lastRoll)
    }

    @Test
    fun `six on the third try brings a piece out and rolls again`() {
        val game = state().roll(1).roll(2).roll(6).move(0)
        assertEquals(listOf(0, YARD, YARD, YARD), game.piecesOf(A))
        assertEquals(A, game.current)
        assertFalse(game.awaitingMove)
        assertEquals(0, game.failedRolls)
    }

    @Test
    fun `only one roll with a piece on the track`() {
        val game = state(a = listOf(39, YARD, 42, 43)).roll(5)
        assertEquals(B, game.current)
    }

    @Test
    fun `more tries when pieces at home cannot use the roll`() {
        val game = state(a = listOf(40, YARD, YARD, YARD)).roll(5)
        assertEquals(A, game.current)
        assertEquals(1, game.failedRolls)
    }

    @Test
    fun `usable roll at home must be played and ends the tries`() {
        val game = state(a = listOf(40, YARD, YARD, YARD)).roll(5).roll(3)
        assertEquals(listOf(43), game.targets())
        assertEquals(B, game.move(0).current)
    }

    @Test
    fun `unusable six passes the turn`() {
        // C piece blocks a's start field.
        val game = state(c = listOf(20, YARD, YARD, YARD)).roll(6)
        assertEquals(B, game.current)
    }

    @Test
    fun `cannot roll while a move is pending`() {
        val game = state().roll(6)
        assertThrows(IllegalStateException::class.java) { game.roll(1) }
    }

    @Test
    fun `random dice give exactly one to six`() {
        val dice = RandomDice(Random(1))
        assertEquals((1..6).toSet(), List(1000) { dice.roll() }.toSet())
    }

    // Moving

    @Test
    fun `leaving the yard is optional when another move is legal`() {
        val game = state(a = listOf(5, YARD, YARD, YARD)).roll(6)
        assertEquals(listOf(11, 0, 0, 0), game.targets())
        assertEquals(listOf(11, YARD, YARD, YARD), game.move(0).piecesOf(A))
    }

    @Test
    fun `only a six leaves the yard`() {
        val game = state(a = listOf(5, YARD, YARD, YARD)).roll(5)
        assertEquals(listOf(10), game.targets())
    }

    @Test
    fun `roll other than six passes the turn after the move`() {
        val game = state(a = listOf(5, YARD, YARD, YARD)).roll(4).move(0)
        assertEquals(B, game.current)
        assertEquals(listOf(9, YARD, YARD, YARD), game.piecesOf(A))
    }

    @Test
    fun `illegal move is rejected`() {
        val game = state(a = listOf(5, YARD, YARD, YARD)).roll(4)
        assertThrows(IllegalArgumentException::class.java) {
            GameRules { 1 }.move(game, Move(piece = 0, from = 5, to = 10))
        }
    }

    // Landing

    @Test
    fun `landing on an opponent sends it to the yard`() {
        // B at 2 stands on field 12.
        val game = state(a = listOf(9, YARD, YARD, YARD), b = listOf(2, 7, YARD, YARD)).roll(3).move(0)
        assertEquals(listOf(12, YARD, YARD, YARD), game.piecesOf(A))
        assertEquals(listOf(YARD, 7, YARD, YARD), game.piecesOf(B))
    }

    @Test
    fun `leaving the yard captures an opponent on the start field`() {
        // D at 10 stands on field 0.
        val game = state(d = listOf(10, YARD, YARD, YARD)).roll(6).move(0)
        assertEquals(0, game.piecesOf(A)[0])
        assertEquals(yard, game.piecesOf(D))
    }

    @Test
    fun `piece of the same seat blocks the field`() {
        val game = state(a = listOf(5, 8, YARD, YARD)).roll(3)
        assertEquals(listOf(11), game.targets())
    }

    @Test
    fun `piece of the player's other seat blocks the field`() {
        // C at 30 stands on field 10.
        val game = state(a = listOf(7, 20, YARD, YARD), c = listOf(30, YARD, YARD, YARD)).roll(3)
        assertEquals(listOf(23), game.targets())
    }

    @Test
    fun `a and c are opponents with more than two players`() {
        // C at 30 stands on field 10.
        val c = listOf(30, YARD, YARD, YARD)
        for (players in 3..4) {
            val game = state(a = listOf(7, YARD, YARD, YARD), c = c, players = players).roll(3).move(0)
            assertEquals(yard, game.piecesOf(C))
        }
    }

    @Test
    fun `passing over pieces leaves them in place`() {
        val b = listOf(0, YARD, YARD, YARD)
        val game = state(a = listOf(8, 9, YARD, YARD), b = b).roll(4).move(0)
        assertEquals(listOf(12, 9, YARD, YARD), game.piecesOf(A))
        assertEquals(b, game.piecesOf(B))
    }

    // Home

    @Test
    fun `home needs an exact count`() {
        val a = listOf(39, YARD, YARD, YARD)
        assertEquals(listOf(43), state(a = a).roll(4).targets())
        assertEquals(B, state(a = a).roll(5).current)
    }

    @Test
    fun `occupied home field is blocked but can be passed`() {
        val a = listOf(39, 41, YARD, YARD)
        assertEquals(listOf(43), state(a = a).roll(2).targets())
        assertEquals(listOf(42), state(a = a).roll(3).targets())
    }

    @Test
    fun `pieces at home are never captured`() {
        val home = listOf(40, 41, YARD, YARD)
        val game = state(a = listOf(9, YARD, YARD, YARD), b = home, d = home).roll(1).move(0)
        assertEquals(home, game.piecesOf(B))
        assertEquals(home, game.piecesOf(D))
    }

    @Test
    fun `position wraps around the end of the track for other seats`() {
        // D from field 38 to field 1, where a stands.
        val game = state(a = listOf(1, YARD, YARD, YARD), d = listOf(8, YARD, YARD, YARD), current = D)
            .roll(3).move(0)
        assertEquals(yard, game.piecesOf(A))
        assertEquals(A, game.current)
    }

    // End

    @Test
    fun `finished seat is skipped`() {
        val game = state(a = listOf(5, YARD, YARD, YARD), b = finished).roll(1).move(0)
        assertEquals(C, game.current)
    }

    @Test
    fun `finishing a seat with a six passes the turn`() {
        val game = state(a = listOf(37, 40, 41, 42)).roll(6).move(0)
        assertTrue(game.isFinished(A))
        assertNull(game.winner)
        assertEquals(B, game.current)
    }

    @Test
    fun `player with both seats home wins and the game ends`() {
        val game = state(a = listOf(39, 41, 42, 43), c = finished).roll(1).move(0)
        assertEquals(Player.ONE, game.winner)
        assertThrows(IllegalStateException::class.java) { game.roll(1) }
    }

    @Test
    fun `one seat is enough to win with more than two players`() {
        for (players in 3..4) {
            val c = listOf(39, 41, 42, 43)
            val game = state(c = c, current = C, players = players).roll(1).move(0)
            assertEquals(Player.THREE, game.winner)
        }
    }

    @Test
    fun `random games always finish and never stack pieces`() {
        repeat(100) { seed ->
            val random = Random(seed)
            val rules = GameRules(RandomDice(random))
            var game = GameState(playerCount = 2 + seed % 3)
            var steps = 0
            while (game.winner == null && steps++ < 20_000) {
                game = if (game.awaitingMove) rules.move(game, rules.legalMoves(game).random(random)) else rules.roll(game)

                val fields = Seat.entries.flatMap { seat ->
                    game.piecesOf(seat).filter(::isOnTrack).map { trackField(seat, it) }
                }
                assertEquals(fields.size, fields.toSet().size)
                for (seat in Seat.entries) {
                    val home = game.piecesOf(seat).filter { it >= FIRST_HOME }
                    assertEquals(home.size, home.toSet().size)
                }
            }
            assertNotNull("Game $seed did not finish", game.winner)
        }
    }
}

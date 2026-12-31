package en.ludo.rules

import en.ludo.rules.PlayerColor.BLUE
import en.ludo.rules.PlayerColor.GREEN
import en.ludo.rules.PlayerColor.RED
import en.ludo.rules.PlayerColor.YELLOW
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
        red: List<Int> = yard,
        blue: List<Int> = yard,
        yellow: List<Int> = yard,
        green: List<Int> = yard,
        current: PlayerColor = RED,
        players: Int = 2,
    ) = newGame(PlayerColor.entries.take(players))
        .copy(pieces = listOf(red, blue, yellow, green), current = current)

    private fun GameState.roll(value: Int) = GameRules { value }.roll(this)
    private fun GameState.targets() = GameRules { 1 }.legalMoves(this).map { it.to }
    private fun GameState.move(piece: Int): GameState {
        val rules = GameRules { 1 }
        return rules.move(this, rules.legalMoves(this).single { it.piece == piece })
    }

    // Setup

    @Test
    fun `new game has all pieces in the yard and red starts`() {
        val game = GameState()
        assertEquals(state(), game)
        assertNull(game.winner)
        assertFalse(game.awaitingMove)
    }

    @Test
    fun `colors are split by the number of players`() {
        fun owners(players: Int) = PlayerColor.entries.map { state(players = players).playerOf(it) }
        assertEquals(listOf(Player.ONE, Player.TWO, Player.ONE, Player.TWO), owners(2))
        assertEquals(listOf(Player.ONE, Player.TWO, Player.THREE, null), owners(3))
        assertEquals(listOf(Player.ONE, Player.TWO, Player.THREE, Player.FOUR), owners(4))
    }

    @Test
    fun `players can choose their colors`() {
        val two = newGame(listOf(GREEN, YELLOW))
        assertEquals(listOf(Player.TWO, Player.ONE, Player.TWO, Player.ONE), PlayerColor.entries.map(two::playerOf))
        assertEquals(BLUE, two.current)

        val three = newGame(listOf(GREEN, RED, BLUE))
        assertEquals(listOf(Player.TWO, Player.THREE, null, Player.ONE), PlayerColor.entries.map(three::playerOf))
        assertEquals(GREEN, three.current)
        assertEquals(3, three.playerCount)
    }

    @Test
    fun `players cannot share a color`() {
        assertThrows(IllegalArgumentException::class.java) { newGame(listOf(RED, YELLOW)) }
        assertThrows(IllegalArgumentException::class.java) { newGame(listOf(RED, BLUE, RED)) }
        assertThrows(IllegalArgumentException::class.java) { newGame(listOf(RED)) }
    }

    @Test
    fun `a color without a player is skipped wherever it is`() {
        val onTrack = listOf(5, YARD, YARD, YARD)
        val game = newGame(listOf(GREEN, RED, YELLOW)).copy(pieces = listOf(onTrack, yard, onTrack, onTrack))
        val afterGreen = game.roll(1).move(0)
        assertEquals(RED, afterGreen.current)
        assertEquals(YELLOW, afterGreen.roll(1).move(0).current)
    }

    @Test
    fun `starts are ten fields apart`() {
        assertEquals(listOf(0, 10, 20, 30), PlayerColor.entries.map { it.startField })
    }

    @Test
    fun `turn order is red, blue, yellow, green`() {
        val onTrack = listOf(5, YARD, YARD, YARD)
        var game = state(onTrack, onTrack, onTrack, onTrack)
        val order = List(5) { game.current.also { game = game.roll(1).move(0) } }
        assertEquals(listOf(RED, BLUE, YELLOW, GREEN, RED), order)
    }

    @Test
    fun `green is skipped with three players`() {
        val onTrack = listOf(5, YARD, YARD, YARD)
        val game = state(onTrack, onTrack, onTrack, current = YELLOW, players = 3).roll(1).move(0)
        assertEquals(RED, game.current)
    }

    // Rolling

    @Test
    fun `three rolls without a six pass the turn`() {
        val first = state().roll(1)
        assertEquals(RED, first.current)
        val second = first.roll(5)
        assertEquals(RED, second.current)
        val third = second.roll(3)
        assertEquals(BLUE, third.current)
        assertEquals(0, third.failedRolls)
        assertEquals(3, third.lastRoll)
    }

    @Test
    fun `six on the third try brings a piece out and rolls again`() {
        val game = state().roll(1).roll(2).roll(6).move(0)
        assertEquals(listOf(0, YARD, YARD, YARD), game.piecesOf(RED))
        assertEquals(RED, game.current)
        assertFalse(game.awaitingMove)
        assertEquals(0, game.failedRolls)
    }

    @Test
    fun `only one roll with a piece on the track`() {
        val game = state(red = listOf(39, YARD, 42, 43)).roll(5)
        assertEquals(BLUE, game.current)
    }

    @Test
    fun `more tries when pieces at home cannot use the roll`() {
        val game = state(red = listOf(40, YARD, YARD, YARD)).roll(5)
        assertEquals(RED, game.current)
        assertEquals(1, game.failedRolls)
    }

    @Test
    fun `usable roll at home must be played and ends the tries`() {
        val game = state(red = listOf(40, YARD, YARD, YARD)).roll(5).roll(3)
        assertEquals(listOf(43), game.targets())
        assertEquals(BLUE, game.move(0).current)
    }

    @Test
    fun `unusable six passes the turn`() {
        // Yellow piece blocks red's start field.
        val game = state(yellow = listOf(20, YARD, YARD, YARD)).roll(6)
        assertEquals(BLUE, game.current)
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
        val game = state(red = listOf(5, YARD, YARD, YARD)).roll(6)
        assertEquals(listOf(11, 0, 0, 0), game.targets())
        assertEquals(listOf(11, YARD, YARD, YARD), game.move(0).piecesOf(RED))
    }

    @Test
    fun `only a six leaves the yard`() {
        val game = state(red = listOf(5, YARD, YARD, YARD)).roll(5)
        assertEquals(listOf(10), game.targets())
    }

    @Test
    fun `roll other than six passes the turn after the move`() {
        val game = state(red = listOf(5, YARD, YARD, YARD)).roll(4).move(0)
        assertEquals(BLUE, game.current)
        assertEquals(listOf(9, YARD, YARD, YARD), game.piecesOf(RED))
    }

    @Test
    fun `illegal move is rejected`() {
        val game = state(red = listOf(5, YARD, YARD, YARD)).roll(4)
        assertThrows(IllegalArgumentException::class.java) {
            GameRules { 1 }.move(game, Move(piece = 0, from = 5, to = 10))
        }
    }

    // Landing

    @Test
    fun `landing on an opponent sends it to the yard`() {
        // Blue at 2 stands on field 12.
        val game = state(red = listOf(9, YARD, YARD, YARD), blue = listOf(2, 7, YARD, YARD)).roll(3).move(0)
        assertEquals(listOf(12, YARD, YARD, YARD), game.piecesOf(RED))
        assertEquals(listOf(YARD, 7, YARD, YARD), game.piecesOf(BLUE))
    }

    @Test
    fun `leaving the yard captures an opponent on the start field`() {
        // Green at 10 stands on field 0.
        val game = state(green = listOf(10, YARD, YARD, YARD)).roll(6).move(0)
        assertEquals(0, game.piecesOf(RED)[0])
        assertEquals(yard, game.piecesOf(GREEN))
    }

    @Test
    fun `piece of the same color blocks the field`() {
        val game = state(red = listOf(5, 8, YARD, YARD)).roll(3)
        assertEquals(listOf(11), game.targets())
    }

    @Test
    fun `piece of the player's other color blocks the field`() {
        // Yellow at 30 stands on field 10.
        val game = state(red = listOf(7, 20, YARD, YARD), yellow = listOf(30, YARD, YARD, YARD)).roll(3)
        assertEquals(listOf(23), game.targets())
    }

    @Test
    fun `red and yellow are opponents with more than two players`() {
        // Yellow at 30 stands on field 10.
        val yellow = listOf(30, YARD, YARD, YARD)
        for (players in 3..4) {
            val game = state(red = listOf(7, YARD, YARD, YARD), yellow = yellow, players = players).roll(3).move(0)
            assertEquals(yard, game.piecesOf(YELLOW))
        }
    }

    @Test
    fun `passing over pieces leaves them in place`() {
        val blue = listOf(0, YARD, YARD, YARD)
        val game = state(red = listOf(8, 9, YARD, YARD), blue = blue).roll(4).move(0)
        assertEquals(listOf(12, 9, YARD, YARD), game.piecesOf(RED))
        assertEquals(blue, game.piecesOf(BLUE))
    }

    // Home

    @Test
    fun `home needs an exact count`() {
        val red = listOf(39, YARD, YARD, YARD)
        assertEquals(listOf(43), state(red = red).roll(4).targets())
        assertEquals(BLUE, state(red = red).roll(5).current)
    }

    @Test
    fun `occupied home field is blocked but can be passed`() {
        val red = listOf(39, 41, YARD, YARD)
        assertEquals(listOf(43), state(red = red).roll(2).targets())
        assertEquals(listOf(42), state(red = red).roll(3).targets())
    }

    @Test
    fun `pieces at home are never captured`() {
        val home = listOf(40, 41, YARD, YARD)
        val game = state(red = listOf(9, YARD, YARD, YARD), blue = home, green = home).roll(1).move(0)
        assertEquals(home, game.piecesOf(BLUE))
        assertEquals(home, game.piecesOf(GREEN))
    }

    @Test
    fun `position wraps around the end of the track for other colors`() {
        // Green from field 38 to field 1, where red stands.
        val game = state(red = listOf(1, YARD, YARD, YARD), green = listOf(8, YARD, YARD, YARD), current = GREEN)
            .roll(3).move(0)
        assertEquals(yard, game.piecesOf(RED))
        assertEquals(RED, game.current)
    }

    // End

    @Test
    fun `finished color is skipped`() {
        val game = state(red = listOf(5, YARD, YARD, YARD), blue = finished).roll(1).move(0)
        assertEquals(YELLOW, game.current)
    }

    @Test
    fun `finishing a color with a six passes the turn`() {
        val game = state(red = listOf(37, 40, 41, 42)).roll(6).move(0)
        assertTrue(game.isFinished(RED))
        assertNull(game.winner)
        assertEquals(BLUE, game.current)
    }

    @Test
    fun `player with both colors home wins and the game ends`() {
        val game = state(red = listOf(39, 41, 42, 43), yellow = finished).roll(1).move(0)
        assertEquals(Player.ONE, game.winner)
        assertThrows(IllegalStateException::class.java) { game.roll(1) }
    }

    @Test
    fun `one color is enough to win with more than two players`() {
        for (players in 3..4) {
            val yellow = listOf(39, 41, 42, 43)
            val game = state(yellow = yellow, current = YELLOW, players = players).roll(1).move(0)
            assertEquals(Player.THREE, game.winner)
        }
    }

    @Test
    fun `random games always finish and never stack pieces`() {
        repeat(100) { seed ->
            val random = Random(seed)
            val rules = GameRules(RandomDice(random))
            var game = if (seed % 3 == 0) GameState() else newGame(PlayerColor.entries.shuffled(random).take(2 + seed % 3))
            var steps = 0
            while (game.winner == null && steps++ < 20_000) {
                game = if (game.awaitingMove) rules.move(game, rules.legalMoves(game).random(random)) else rules.roll(game)

                val fields = PlayerColor.entries.flatMap { color ->
                    game.piecesOf(color).filter(::isOnTrack).map { trackField(color, it) }
                }
                assertEquals(fields.size, fields.toSet().size)
                for (color in PlayerColor.entries) {
                    val home = game.piecesOf(color).filter { it >= FIRST_HOME }
                    assertEquals(home.size, home.toSet().size)
                }
            }
            assertNotNull("Game $seed did not finish", game.winner)
        }
    }
}

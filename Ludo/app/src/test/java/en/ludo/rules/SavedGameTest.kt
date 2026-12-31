package en.ludo.rules

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedGameTest {
    private val yards = List(12) { -1 }.joinToString(",")

    @Test
    fun `every state of a game survives saving`() {
        val random = Random(3)
        val rules = GameRules(RandomDice(random))
        var game = GameState()
        while (game.winner == null) {
            assertEquals(game, SavedGame.decode(SavedGame.encode(game)))
            game = if (game.awaitingMove) rules.move(game, rules.legalMoves(game).random(random)) else rules.roll(game)
        }
        assertNull("A finished game is not playable", SavedGame.decode(SavedGame.encode(game)))
    }

    @Test
    fun `damaged text is ignored`() {
        val valid = "1;RED;4;true;0;5,-1,-1,-1,$yards"
        assertEquals(valid, SavedGame.encode(SavedGame.decode(valid)!!))
        listOf(
            "",
            "nonsense",
            valid.replaceFirst("1;", "2;"),
            valid.replace("RED", "PINK"),
            valid.replace(";4;", ";7;"),
            valid.replace(";4;", ";x;"),
            valid.replace("true", "yes"),
            valid.replace(";5,", ";44,"),
            valid.replace(";5,", ";"),
            valid.replace(";5,", ";-1,"), // Waits for a move, but there is none.
            "1;RED;0;false;3;5,-1,-1,-1,$yards",
            "1;RED;0;false;0;40,41,42,43,$yards",
        ).forEach { assertNull(it, SavedGame.decode(it)) }
    }
}

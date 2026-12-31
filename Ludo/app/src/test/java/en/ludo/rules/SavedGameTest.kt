package en.ludo.rules

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedGameTest {
    private val yards = List(12) { -1 }.joinToString(",")

    @Test
    fun `every state of a game survives saving`() {
        for (playerCount in PLAYER_COUNTS) {
            val random = Random(3)
            val rules = GameRules(RandomDice(random))
            var game = newGame(PlayerColor.entries.reversed().take(playerCount))
            while (game.winner == null) {
                assertEquals(game, SavedGame.decode(SavedGame.encode(game)))
                game = if (game.awaitingMove) rules.move(game, rules.legalMoves(game).random(random)) else rules.roll(game)
            }
            assertNull("A finished game is not playable", SavedGame.decode(SavedGame.encode(game)))
        }
    }

    @Test
    fun `damaged text is ignored`() {
        val valid = "3;RED;4;true;0;0,1,0,1;5,-1,-1,-1,$yards"
        assertEquals(valid, SavedGame.encode(SavedGame.decode(valid)!!))
        listOf(
            "",
            "nonsense",
            valid.replaceFirst("3;", "2;"),
            valid.replace("RED", "PINK"),
            valid.replace(";4;", ";7;"),
            valid.replace(";4;", ";x;"),
            valid.replace("true", "yes"),
            valid.replace(";5,", ";44,"),
            valid.replace(";5,", ";"),
            valid.replace(";5,", ";-1,"), // Waits for a move, but there is none.
            "3;RED;0;false;3;0,1,0,1;5,-1,-1,-1,$yards",
            "3;RED;0;false;0;0,1,0,1;40,41,42,43,$yards",
            valid.replace("0,1,0,1", "0,0,1,1"),
            valid.replace("0,1,0,1", "0,-1,0,1"),
            valid.replace("0,1,0,1", "0,-1,1,-1"),
            valid.replace("0,1,0,1", "0,2,3,-1"),
            valid.replace("0,1,0,1", "0,1,2,0"),
            valid.replace("0,1,0,1", "0,1,0"),
            valid.replace("0,1,0,1", "0,0,0,0"),
            valid.replace("0,1,0,1", "x"),
            "3;GREEN;0;false;0;0,1,2,-1;5,-1,-1,-1,$yards", // Green does not play in three.
            "3;RED;0;false;0;0,1,2,-1;5,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,7,-1,-1,-1",
        ).forEach { assertNull(it, SavedGame.decode(it)) }
    }
}

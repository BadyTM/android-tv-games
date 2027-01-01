package en.ludo.rules

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedGameTest {
    private val yards = List(12) { -1 }.joinToString(",")

    @Test
    fun `every state of a game survives saving`() {
        for (playerCount in PLAYER_COUNTS) for (pieceCount in PIECE_COUNTS) {
            val random = Random(3)
            val rules = GameRules(RandomDice(random))
            var game = GameState.newGame(playerCount, pieceCount)
            while (game.winner == null) {
                assertEquals(game, SavedGame.decode(SavedGame.encode(game)))
                game = if (game.awaitingMove) rules.move(game, rules.legalMoves(game).random(random)) else rules.roll(game)
            }
            assertNull("A finished game is not playable", SavedGame.decode(SavedGame.encode(game)))
        }
    }

    @Test
    fun `damaged text is ignored`() {
        val valid = "5;A;4;true;0;2;5,-1,-1,-1,$yards"
        assertEquals(valid, SavedGame.encode(SavedGame.decode(valid)!!))
        listOf(
            "",
            "nonsense",
            valid.replaceFirst("5;", "4;"),
            valid.replace("A", "PINK"),
            valid.replace(";4;", ";7;"),
            valid.replace(";4;", ";x;"),
            valid.replace("true", "yes"),
            valid.replace(";5,", ";44,"),
            valid.replace(";5,", ";"),
            valid.replace(";5,", ";-1,"), // Waits for a move, but there is none.
            "5;A;0;false;3;2;5,-1,-1,-1,$yards",
            "5;A;0;false;0;2;40,41,42,43,$yards",
            valid.replace(";0;2;", ";0;5;"), // Five players need five seats.
            valid.replace(";0;2;", ";0;7;"),
            valid + ",-1,-1,-1,-1", // Five pieces each.
            valid.replace(yards, ""),
            valid.replace(";0;2;", ";0;1;"),
            "5;B;0;false;0;2;5,-1,-1,-1,$yards", // B does not play in two.
            "5;D;0;false;0;3;5,-1,-1,-1,$yards", // D does not play in three.
            "5;A;0;false;0;3;5,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,7,-1,-1,-1",
        ).forEach { assertNull(it, SavedGame.decode(it)) }
    }
}

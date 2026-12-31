package en.ludo.ui

import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.PlayerColor.BLUE
import en.ludo.rules.PlayerColor.RED
import en.ludo.rules.RandomDice
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSessionTest {
    private var quits = 0

    private fun session(vararg rolls: Int): GameSession {
        val queue = rolls.iterator()
        return GameSession(GameRules { queue.next() }, onQuit = { quits++ })
    }

    private fun GameSession.pressOk(times: Int) = repeat(times) { ok() }

    @Test
    fun `failed tries show the roll and the last one waits for OK before passing`() {
        val session = session(1, 2, 3)
        assertNull(session.shownRoll)
        session.ok()
        assertEquals(Prompt.TRY_AGAIN, session.prompt)
        assertEquals(1, session.shownRoll)

        session.pressOk(2)
        assertEquals(Prompt.NO_MOVE, session.prompt)
        assertEquals(3, session.shownRoll)
        assertEquals(RED, session.state.current)

        session.ok()
        assertEquals(Prompt.ROLL, session.prompt)
        assertNull(session.shownRoll)
        assertEquals(BLUE, session.state.current)
    }

    @Test
    fun `yard pieces are offered once and a six rolls again`() {
        val session = session(6)
        session.ok()
        assertEquals(Prompt.CHOOSE_PIECE, session.prompt)
        assertEquals(1, session.moves.size)
        session.ok()
        assertEquals(Prompt.ROLL_AGAIN, session.prompt)
        assertEquals(0, session.state.piecesOf(RED)[0])
        assertNull(session.selectedMove)
    }

    @Test
    fun `left and right cycle through movable pieces`() {
        val session = session(6, 6, 6)
        session.pressOk(5)
        assertEquals(2, session.moves.size)
        val first = session.selectedMove
        session.nextPiece()
        val second = session.selectedMove
        assertNotEquals(first, second)
        session.nextPiece()
        assertEquals(first, session.selectedMove)
        session.previousPiece()
        assertEquals(second, session.selectedMove)

        session.ok()
        assertEquals(second!!.to, session.state.piecesOf(RED)[second.piece])
    }

    @Test
    fun `pause keeps the game and its selection`() {
        val session = session(6, 6, 6)
        session.pressOk(5)
        session.nextPiece()
        val state = session.state
        val move = session.selectedMove

        session.back()
        assertTrue(session.isMenuOpen)
        session.nextPiece()
        session.ok() // Continue
        assertFalse(session.isMenuOpen)
        session.back()
        session.back()
        assertFalse(session.isMenuOpen)
        assertEquals(state, session.state)
        assertEquals(move, session.selectedMove)
    }

    @Test
    fun `menu starts a new game`() {
        val session = session(6, 1)
        session.pressOk(2)
        session.back()
        session.menuDown()
        session.ok()
        assertFalse(session.isMenuOpen)
        assertEquals(GameState(), session.state)
        assertEquals(Prompt.ROLL, session.prompt)
    }

    @Test
    fun `new game also cancels a waiting pass`() {
        val session = session(1, 1, 1, 6)
        session.pressOk(3)
        session.back()
        session.menuDown()
        session.pressOk(2)
        assertEquals(RED, session.state.current)
        assertEquals(6, session.shownRoll)
    }

    @Test
    fun `menu quits`() {
        val session = session()
        session.back()
        session.menuUp()
        session.ok()
        assertEquals(1, quits)
    }

    @Test
    fun `whole games can be played with the remote only`() {
        repeat(20) { seed ->
            val random = Random(seed)
            val session = GameSession(GameRules(RandomDice(random)), onQuit = { quits++ })
            var presses = 0
            while (session.winner == null && presses++ < 50_000) {
                repeat(random.nextInt(4)) { session.nextPiece() }
                session.ok()
            }
            assertNotNull(session.winner)
            assertEquals(session.state.winner, session.winner)
            assertEquals(listOf(MenuItem.NEW_GAME, MenuItem.QUIT), session.menuItems)

            session.ok()
            assertNull(session.winner)
            assertEquals(GameState(), session.state)
        }
        assertEquals(0, quits)
    }
}

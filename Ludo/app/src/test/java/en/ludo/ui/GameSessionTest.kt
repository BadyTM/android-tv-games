package en.ludo.ui

import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.Player
import en.ludo.rules.PlayerColor
import en.ludo.rules.PlayerColor.BLUE
import en.ludo.rules.PlayerColor.GREEN
import en.ludo.rules.PlayerColor.RED
import en.ludo.rules.PlayerColor.YELLOW
import en.ludo.rules.RandomDice
import en.ludo.rules.newGame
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

    /** A session with a new game already started from the main menu. */
    private fun session(vararg rolls: Int): GameSession {
        val queue = rolls.iterator()
        return GameSession(GameRules { queue.next() }, onQuit = { quits++ }).apply { startNewGame() }
    }

    private fun GameSession.startNewGame() {
        choose(MenuItem.NEW_GAME)
        choose(MenuItem.PLAY)
    }

    private fun GameSession.choose(item: MenuItem) {
        while (menuItems[selectedMenuIndex] != item) menuDown()
        ok()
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
        session.right()
        val second = session.selectedMove
        assertNotEquals(first, second)
        session.right()
        assertEquals(first, session.selectedMove)
        session.left()
        assertEquals(second, session.selectedMove)

        session.ok()
        assertEquals(second!!.to, session.state.piecesOf(RED)[second.piece])
    }

    @Test
    fun `back opens the main menu and keeps the game and its selection`() {
        val session = session(6, 6, 6)
        session.pressOk(5)
        session.right()
        val state = session.state
        val move = session.selectedMove

        session.back()
        assertEquals(Menu.MAIN, session.menu)
        assertEquals(MenuItem.CONTINUE, session.menuItems[session.selectedMenuIndex])
        session.right()
        session.ok()
        assertNull(session.menu)
        assertEquals(0, quits)
        assertEquals(state, session.state)
        assertEquals(move, session.selectedMove)
    }

    @Test
    fun `menu starts a new game`() {
        val session = session(6, 1)
        session.pressOk(2)
        session.back()
        session.startNewGame()
        assertFalse(session.isMenuOpen)
        assertEquals(GameState(), session.state)
        assertEquals(Prompt.ROLL, session.prompt)
    }

    @Test
    fun `new game also cancels a waiting pass`() {
        val session = session(1, 1, 1, 6)
        session.pressOk(3)
        session.back()
        session.startNewGame()
        session.ok()
        assertEquals(RED, session.state.current)
        assertEquals(6, session.shownRoll)
    }

    @Test
    fun `app opens in the main menu without a game to continue`() {
        val session = GameSession(GameRules { 1 }, onQuit = { quits++ })
        assertEquals(Menu.MAIN, session.menu)
        assertEquals(listOf(MenuItem.NEW_GAME, MenuItem.SOUND, MenuItem.QUIT), session.menuItems)
        assertNull(session.gameToSave)
        session.choose(MenuItem.QUIT)
        assertEquals(1, quits)
        session.back()
        assertEquals(2, quits)
    }

    @Test
    fun `number of players is used for the next new game`() {
        val session = GameSession(GameRules { 1 }, onQuit = {})
        session.choose(MenuItem.NEW_GAME)
        assertEquals(Menu.SETUP, session.menu)
        val counts = List(4) { session.playerCount.also { session.right() } }
        assertEquals(listOf(2, 3, 4, 2), counts)
        session.left()
        session.left()
        assertEquals(4, session.playerCount)
        session.pressOk(5) // Confirms the number and four colors.
        assertEquals(MenuItem.PLAY, session.menuItems[session.selectedMenuIndex])
        session.ok()
        assertNull(session.menu)
        assertEquals(4, session.state.playerCount)
    }

    private fun GameSession.select(item: MenuItem) {
        while (menuItems[selectedMenuIndex] != item) menuDown()
    }

    @Test
    fun `taking a color swaps it with its owner`() {
        val session = GameSession(GameRules { 1 }, playerCount = 3, onQuit = {})
        session.choose(MenuItem.NEW_GAME)
        assertEquals(listOf(listOf(RED), listOf(BLUE), listOf(YELLOW)), session.chosenColors)

        session.select(MenuItem.COLOR_1)
        session.right()
        assertEquals(listOf(listOf(BLUE), listOf(RED), listOf(YELLOW)), session.chosenColors)

        session.select(MenuItem.COLOR_3)
        session.right() // Green is free, so nobody else changes.
        assertEquals(listOf(listOf(BLUE), listOf(RED), listOf(GREEN)), session.chosenColors)

        session.choose(MenuItem.PLAY)
        assertEquals(BLUE, session.state.current)
        assertEquals(listOf(Player.TWO, Player.ONE, null, Player.THREE), session.state.owners)
        assertEquals(listOf(BLUE, RED, GREEN, YELLOW), session.colorOrder)
    }

    @Test
    fun `two players swap their pairs of colors`() {
        val session = GameSession(GameRules { 1 }, onQuit = {})
        session.choose(MenuItem.NEW_GAME)
        assertEquals(listOf(listOf(RED, YELLOW), listOf(BLUE, GREEN)), session.chosenColors)
        for (item in listOf(MenuItem.COLOR_1, MenuItem.COLOR_2)) {
            session.select(item)
            session.left()
            assertEquals(listOf(listOf(BLUE, GREEN), listOf(RED, YELLOW)), session.chosenColors)
            session.left()
            assertEquals(listOf(listOf(RED, YELLOW), listOf(BLUE, GREEN)), session.chosenColors)
        }
        session.right()
        session.choose(MenuItem.PLAY)
        assertEquals(BLUE, session.state.current)
    }

    @Test
    fun `setup offers a color for every player`() {
        val session = GameSession(GameRules { 1 }, onQuit = {})
        session.choose(MenuItem.NEW_GAME)
        assertEquals(listOf(MenuItem.PLAYERS, MenuItem.COLOR_1, MenuItem.COLOR_2, MenuItem.PLAY), session.menuItems)
        session.left()
        assertEquals(6, session.menuItems.size)
        assertEquals(MenuItem.PLAYERS, session.menuItems[session.selectedMenuIndex])
        assertEquals(PlayerColor.entries.map { listOf(it) }, session.chosenColors)
    }

    @Test
    fun `leaving the setup keeps the unfinished game`() {
        val session = session(6)
        session.ok()
        val state = session.state
        session.showMainMenu()
        session.choose(MenuItem.NEW_GAME)
        session.right()
        session.back()
        assertEquals(Menu.MAIN, session.menu)
        assertEquals(MenuItem.NEW_GAME, session.menuItems[session.selectedMenuIndex])
        assertEquals(state, session.gameToSave)
        session.choose(MenuItem.CONTINUE)
        assertEquals(state, session.state)
    }

    @Test
    fun `sound is switched in the menu, which stays open`() {
        val session = session()
        assertTrue(session.isSoundOn)
        session.back()
        repeat(2) { session.menuDown() }
        session.ok()
        assertFalse(session.isSoundOn)
        assertTrue(session.isMenuOpen)
        session.ok()
        assertTrue(session.isSoundOn)
    }

    @Test
    fun `OK reports rolls, moves and captures`() {
        // Red walks to field 11, where blue stands after leaving the yard and one step.
        val session = session(6, 5, 6, 1, 1, 1, 1, 1, 1, 1, 6)
        assertEquals(GameEvent.Rolled(6, isUsable = true), session.ok())
        val left = session.ok() as GameEvent.Moved
        assertEquals(1, left.stepCount)
        assertNull(left.captured)

        session.pressOk(2) // Red moves to 5.
        session.pressOk(4) // Blue leaves the yard and moves to field 11.
        repeat(2) { // Yellow and green fail three times.
            repeat(2) { session.ok() }
            assertEquals(GameEvent.Rolled(1, isUsable = false), session.ok())
            assertNull(session.ok())
        }
        assertEquals(RED, session.state.current)
        session.ok()
        while (session.selectedMove?.from != 5) session.right()
        val capture = session.ok() as GameEvent.Moved
        assertEquals(CapturedPiece(BLUE, 0, 1), capture.captured)
        assertFalse(capture.isWin)
    }

    @Test
    fun `saved game continues where it stopped`() {
        val session = session(6, 6, 6)
        session.pressOk(5)
        val restored = GameSession(GameRules { 1 }, savedGame = session.gameToSave, onQuit = {})
        assertEquals(Menu.MAIN, restored.menu)
        assertEquals(MenuItem.CONTINUE, restored.menuItems.first())
        restored.ok()
        assertNull(restored.menu)
        assertEquals(session.state, restored.state)
        assertEquals(Prompt.CHOOSE_PIECE, restored.prompt)
        assertEquals(session.moves, restored.moves)
    }

    @Test
    fun `saving after an unusable roll does not give it back`() {
        val session = session(1, 2, 3)
        session.pressOk(3)
        assertEquals(RED, session.state.current)
        assertEquals(BLUE, session.gameToSave?.current)
    }

    @Test
    fun `whole games can be played with the remote only`() {
        repeat(20) { seed ->
            val random = Random(seed)
            val session = GameSession(GameRules(RandomDice(random)), onQuit = { quits++ })
            session.choose(MenuItem.NEW_GAME)
            repeat(seed % 3) { session.right() }
            session.choose(MenuItem.PLAY)
            var presses = 0
            while (session.winner == null && presses++ < 50_000) {
                repeat(random.nextInt(4)) { session.right() }
                session.ok()
            }
            assertNotNull(session.winner)
            assertEquals(session.state.winner, session.winner)
            assertNull(session.gameToSave)
            assertEquals(Menu.END, session.menu)
            assertEquals(2 + seed % 3, session.state.playerCount)

            session.back()
            assertEquals(Menu.MAIN, session.menu)
            assertFalse(MenuItem.CONTINUE in session.menuItems)

            session.startNewGame()
            assertNull(session.winner)
            assertEquals(newGame(PlayerColor.entries.take(2 + seed % 3)), session.state)
        }
        assertEquals(0, quits)
    }
}

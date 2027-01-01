package en.ludo.ui

import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.Player
import en.ludo.rules.RandomDice
import en.ludo.rules.Seat.A
import en.ludo.rules.Seat.C
import en.ludo.rules.YARD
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

    private fun GameSession.select(item: MenuItem) {
        while (selectedMenuItem != item) menuDown()
    }

    private fun GameSession.choose(item: MenuItem) {
        while (menuItems[selectedMenuIndex] != item) menuDown()
        ok()
    }

    private fun GameSession.pressOk(times: Int) = repeat(times) { ok() }

    @Test
    fun `failed tries show the roll and the last one waits for OK before passing`() {
        val session = session(1, 2, 3)
        assertTrue("Opening face", session.shownRoll in 1..6)
        session.ok()
        assertEquals(Prompt.TRY_AGAIN, session.prompt)
        assertEquals(1, session.shownRoll)

        session.pressOk(2)
        assertEquals(Prompt.NO_MOVE, session.prompt)
        assertEquals(3, session.shownRoll)
        assertEquals(A, session.state.current)

        session.ok()
        assertEquals(Prompt.ROLL, session.prompt)
        assertEquals("The next player sees the previous roll", 3, session.shownRoll)
        assertEquals(C, session.state.current)
    }

    @Test
    fun `yard pieces are offered once and a six rolls again`() {
        val session = session(6)
        session.ok()
        assertEquals(Prompt.CHOOSE_PIECE, session.prompt)
        assertEquals(1, session.moves.size)
        session.ok()
        assertEquals(Prompt.ROLL_AGAIN, session.prompt)
        assertEquals(6, session.shownRoll)
        assertEquals(0, session.state.piecesOf(A)[0])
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
        assertEquals(second!!.to, session.state.piecesOf(A)[second.piece])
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
        assertEquals(A, session.state.current)
        assertEquals(6, session.shownRoll)
    }

    @Test
    fun `app opens in the main menu without a game to continue`() {
        val session = GameSession(GameRules { 1 }, onQuit = { quits++ })
        assertEquals(Menu.MAIN, session.menu)
        assertEquals(listOf(MenuItem.NEW_GAME, MenuItem.SOUND, MenuItem.PHONE, MenuItem.QUIT), session.menuItems)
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
        val counts = List(6) { session.playerCount.also { session.right() } }
        assertEquals(listOf(2, 3, 4, 5, 6, 2), counts)
        session.left()
        session.left()
        assertEquals(6, session.playerCount)
        session.choose(MenuItem.PLAY)
        assertNull(session.menu)
        assertEquals(GameState.newGame(6), session.state)
    }

    @Test
    fun `number of pieces is used for the next new game`() {
        val session = session()
        session.back()
        session.choose(MenuItem.NEW_GAME)
        session.select(MenuItem.PIECES)
        val counts = List(5) { session.pieceCount.also { session.left() } }
        assertEquals(listOf(4, 3, 2, 1, 4), counts)
        session.left()
        assertEquals("The running game keeps its pieces", 4, session.gameToSave?.pieceCount)
        session.choose(MenuItem.PLAY)
        assertEquals(GameState.newGame(2, pieceCount = 2), session.state)
    }

    @Test
    fun `changing a color skips those of other players`() {
        val session = GameSession(GameRules { 1 }, playerCount = 4, onQuit = {})
        session.choose(MenuItem.NEW_GAME)
        session.select(MenuItem.COLOR_A)
        val seen = List(6) { session.chosenColors[0].also { session.right() } }
        assertEquals(
            listOf(PieceColor.RED, PieceColor.ORANGE, PieceColor.TEAL, PieceColor.PURPLE, PieceColor.PINK, PieceColor.BLACK),
            seen,
        )
        assertEquals(PieceColor.DEFAULTS.take(4), session.chosenColors.take(4))
        assertEquals(6, session.chosenColors.distinct().size)
        session.left()
        assertEquals(PieceColor.BLACK, session.chosenColors[0])
    }

    @Test
    fun `color of an empty seat can be taken and stays unique`() {
        val session = GameSession(GameRules { 1 }, playerCount = 3, onQuit = {})
        session.choose(MenuItem.NEW_GAME)
        session.select(MenuItem.COLOR_C)
        session.right()
        assertEquals(
            listOf(PieceColor.RED, PieceColor.BLUE, PieceColor.GREEN, PieceColor.YELLOW),
            session.chosenColors.take(4),
        )
    }

    @Test
    fun `saved colors of four seats get two more`() {
        fun decode(text: String) = PieceColor.decode(text.split(",")).joinToString(",")
        assertEquals("PURPLE,BLACK,ORANGE,TEAL,RED,BLUE", decode("PURPLE,BLACK,ORANGE,TEAL"))
        assertEquals("PINK,BLACK,ORANGE,TEAL,GREEN,RED", decode("PINK,BLACK,ORANGE,TEAL,GREEN,RED"))
        val defaults = PieceColor.DEFAULTS.joinToString(",")
        for (text in listOf("", "RED,RED,BLUE,GREEN", "RED,SILVER,BLUE,GREEN")) assertEquals(defaults, decode(text))
    }

    @Test
    fun `color picked on a phone changes the running and the next game`() {
        val session = session(6)
        session.chooseColor(Player.TWO, PieceColor.PINK)
        assertEquals("Not during the game", PieceColor.YELLOW, session.gameColors[2])
        session.back()
        session.chooseColor(Player.TWO, PieceColor.PINK)
        assertEquals(PieceColor.PINK, session.gameColors[2])
        assertEquals(PieceColor.PINK, session.chosenColors[2])
        session.chooseColor(Player.TWO, PieceColor.RED)
        assertEquals("Player 1 has it", PieceColor.PINK, session.gameColors[2])
        session.chooseColor(Player.FIVE, PieceColor.BLACK)
        assertFalse("Does not play", PieceColor.BLACK in session.gameColors)
        session.chooseColor(Player.TWO, PieceColor.BLUE)
        assertEquals("An empty seat gives its color away", PieceColor.BLUE, session.gameColors[2])
        assertEquals(6, session.gameColors.distinct().size)

        session.choose(MenuItem.NEW_GAME)
        session.chooseColor(Player.ONE, PieceColor.TEAL)
        assertEquals(PieceColor.RED, session.gameColors[0])
        assertEquals(PieceColor.TEAL, session.chosenColors[0])
    }

    @Test
    fun `phones that are ready continue the game or start a new one`() {
        val session = session(6)
        session.ok()
        val state = session.state
        session.startWhenReady()
        assertEquals("Already playing", state, session.state)
        session.back()
        assertTrue(session.continuesWhenReady)
        session.startWhenReady()
        assertNull(session.menu)
        assertEquals(state, session.state)

        session.back()
        session.choose(MenuItem.NEW_GAME)
        session.right()
        assertFalse(session.continuesWhenReady)
        session.startWhenReady()
        assertEquals(GameState.newGame(3), session.state)

        val first = GameSession(GameRules { 1 }, playerCount = 5, onQuit = {})
        first.startWhenReady()
        assertNull(first.menu)
        assertEquals(GameState.newGame(5), first.state)
    }

    @Test
    fun `setup offers a color for every player`() {
        val session = GameSession(GameRules { 1 }, onQuit = {})
        session.choose(MenuItem.NEW_GAME)
        fun seats() = session.menuItems.mapNotNull { it.seat?.name }.joinToString("")
        assertEquals("AC", seats())
        session.right()
        assertEquals("ABC", seats())
        session.right()
        assertEquals("ABCD", seats())
        repeat(2) { session.right() }
        assertEquals("ABCDEF", seats())
        assertEquals(MenuItem.PLAYERS, session.selectedMenuItem)
        assertEquals(MenuItem.PLAY, session.menuItems.last())
    }

    @Test
    fun `running game keeps its colors until play`() {
        val saved = listOf(PieceColor.PINK, PieceColor.BLACK, PieceColor.TEAL, PieceColor.RED)
        val session = GameSession(GameRules { 1 }, savedGame = GameState(), savedColors = saved, onQuit = {})
        assertEquals(saved, session.gameColors)
        session.choose(MenuItem.NEW_GAME)
        session.select(MenuItem.COLOR_A)
        session.right()
        assertEquals(saved, session.gameColors)
        session.choose(MenuItem.PLAY)
        assertEquals(session.chosenColors, session.gameColors)
        assertEquals(PieceColor.ORANGE, session.gameColors[0])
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
    fun `names are typed on the setup screen and kept`() {
        val asked = mutableListOf<Player>()
        val session = GameSession(GameRules { 1 }, onEditName = { asked += it }, onQuit = {})
        session.choose(MenuItem.NEW_GAME)
        session.ok()
        assertEquals(MenuItem.PIECES, session.selectedMenuItem)
        session.ok()
        assertEquals(MenuItem.COLOR_A, session.selectedMenuItem)
        session.choose(MenuItem.COLOR_C)
        assertEquals("The second of two players sits opposite", listOf(Player.TWO), asked)
        session.finishEditingName(Player.TWO, "  Eva\n Nov\u00e1 ")
        assertEquals(listOf("", "Eva Nov\u00e1", "", "", "", ""), session.names)
        assertEquals(MenuItem.PLAY, session.selectedMenuItem)
        session.ok()
        assertEquals("Eva Nov\u00e1", session.names[1])
    }

    @Test
    fun `name moves with the phone to another player`() {
        val session = GameSession(GameRules { 1 }, names = listOf("Anna", "Ben", "", "", "", ""), onQuit = {})
        fun names() = session.names.take(4).joinToString(",")
        session.moveName(Player.ONE, Player.THREE, "", emptyList())
        assertEquals(",Ben,Anna,", names())
        session.moveName(Player.THREE, Player.TWO, "", emptyList())
        assertEquals("Replaces an old name", ",Anna,,", names())
        session.moveName(Player.ONE, Player.TWO, "Eva", emptyList())
        assertEquals("A default name does not move", ",Anna,,", names())
    }

    @Test
    fun `phone without a player brings the name it remembers`() {
        val session = GameSession(GameRules { 1 }, names = listOf("Anna", "Ben", "", "", "", ""), onQuit = {})
        fun names() = session.names.take(4).joinToString(",")
        session.moveName(null, Player.TWO, "Anna", emptyList())
        assertEquals("Ben picks himself", "Anna,Ben,,", names())
        session.moveName(null, Player.THREE, "Anna", listOf(Player.ONE))
        assertEquals("Another Anna is playing", "Anna,Ben,Anna,", names())
        session.moveName(null, Player.FOUR, "Ben", emptyList())
        assertEquals("Anna,,Anna,Ben", names())
    }

    @Test
    fun `typed names become one short line`() {
        assertEquals("", PlayerName.clean(" \n\t "))
        assertEquals("abcdefghijkl", PlayerName.clean("abcdefghijklmnop"))
        assertEquals("\uD83D\uDE00".repeat(12), PlayerName.clean("\uD83D\uDE00".repeat(13)))
    }

    @Test
    fun `phone is off until turned on in the menu`() {
        val session = GameSession(GameRules { 1 }, onQuit = {})
        assertFalse(session.isPhoneOn)
        session.choose(MenuItem.PHONE)
        assertTrue(session.isPhoneOn)
        assertTrue(session.isMenuOpen)
        session.left()
        assertFalse(session.isPhoneOn)
    }

    @Test
    fun `OK reports rolls and moves`() {
        val session = session(6, 1, 1, 1, 1)
        assertEquals(GameEvent.Rolled(6, isUsable = true), session.ok())
        val left = session.ok() as GameEvent.Moved
        assertEquals(1, left.stepCount)
        assertNull(left.captured)
        session.pressOk(2) // A moves to 1.

        session.pressOk(2) // C fails three times.
        assertEquals(GameEvent.Rolled(1, isUsable = false), session.ok())
        assertNull(session.ok())
    }

    @Test
    fun `OK reports captures`() {
        // C at 32 stands on field 12.
        val yard = List(4) { YARD }
        val saved = GameState(listOf(listOf(9, YARD, YARD, YARD), yard, listOf(32, YARD, YARD, YARD), yard))
        val session = GameSession(GameRules { 3 }, savedGame = saved, onQuit = {})
        session.pressOk(2) // Continue and roll.
        val capture = session.ok() as GameEvent.Moved
        assertEquals(CapturedPiece(C, 0, 32), capture.captured)
        assertEquals(3, capture.stepCount)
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
        assertEquals(A, session.state.current)
        assertEquals(C, session.gameToSave?.current)
    }

    @Test
    fun `whole games can be played with the remote only`() {
        repeat(20) { seed ->
            val random = Random(seed)
            val session = GameSession(GameRules(RandomDice(random)), onQuit = { quits++ })
            session.choose(MenuItem.NEW_GAME)
            repeat(seed % 5) { session.right() }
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
            assertEquals(2 + seed % 5, session.state.playerCount)

            session.back()
            assertEquals(Menu.MAIN, session.menu)
            assertFalse(MenuItem.CONTINUE in session.menuItems)

            session.startNewGame()
            assertNull(session.winner)
            assertEquals(GameState.newGame(2 + seed % 5), session.state)
        }
        assertEquals(0, quits)
    }
}

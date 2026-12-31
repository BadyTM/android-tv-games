package en.ludo.ui

import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.Move
import en.ludo.rules.PLAYER_COUNTS
import en.ludo.rules.Player
import en.ludo.rules.PlayerColor
import en.ludo.rules.YARD

/** What the current player is asked to do. */
enum class Prompt { ROLL, ROLL_AGAIN, TRY_AGAIN, CHOOSE_PIECE, NO_MOVE }

enum class Menu { MAIN, SETUP, PAUSE, END }

enum class MenuItem { CONTINUE, NEW_GAME, PLAYERS, PLAY, SOUND, MAIN_MENU, QUIT }

/**
 * One sitting at the TV: turns remote control buttons into game actions and holds what
 * the screen shows. Has no Android dependencies, so whole games can be played in tests.
 */
class GameSession(
    private val rules: GameRules,
    savedGame: GameState? = null,
    isSoundOn: Boolean = true,
    playerCount: Int = PLAYER_COUNTS.first,
    private val onQuit: () -> Unit,
) {
    var isSoundOn = isSoundOn
        private set

    /** Used for the next new game. The running one keeps its own number. */
    var playerCount = playerCount
        private set

    var state = GameState()
        private set

    /** Moves to choose from. Pieces in the yard are all alike, so only one of them is offered. */
    var moves: List<Move> = emptyList()
        private set
    private var selectedIndex = 0
    val selectedMove: Move? get() = moves.getOrNull(selectedIndex)

    var prompt = Prompt.ROLL
        private set

    var winner: Player? = null
        private set

    /** The open menu, or null during the game. */
    var menu: Menu? = null
        private set
    var menuItems: List<MenuItem> = emptyList()
        private set
    var selectedMenuIndex = 0
        private set
    val isMenuOpen: Boolean get() = menu != null

    /** The value on the die, or null before the first roll of a turn. */
    val shownRoll: Int?
        get() = when (prompt) {
            Prompt.ROLL, Prompt.ROLL_AGAIN -> null
            Prompt.TRY_AGAIN, Prompt.CHOOSE_PIECE, Prompt.NO_MOVE -> state.lastRoll
        }

    /** State after a turn that passed without a move. Waits until the players have seen the roll. */
    private var passedState: GameState? = null

    /** The menu from which the setup of a new game was opened. */
    private var menuBeforeSetup = Menu.MAIN

    private var isGameStarted = savedGame != null

    /** The game to continue later, or null when there is none or it is over. */
    val gameToSave: GameState?
        get() = if (!isGameStarted || winner != null) null else passedState ?: state

    init {
        if (savedGame != null) {
            val prompt = when {
                savedGame.awaitingMove -> Prompt.CHOOSE_PIECE
                savedGame.failedRolls > 0 -> Prompt.TRY_AGAIN
                else -> Prompt.ROLL
            }
            show(savedGame, prompt)
        }
        openMenu(Menu.MAIN)
    }

    /** Returns what happened in the game, or null when only the screen changed. */
    fun ok(): GameEvent? {
        val passed = passedState
        when {
            isMenuOpen -> activate(menuItems[selectedMenuIndex])
            passed != null -> show(passed, Prompt.ROLL)
            state.awaitingMove -> return movePiece()
            else -> return roll()
        }
        return null
    }

    /** Selects another piece, or changes the selected setting in a menu. */
    fun left() = if (isMenuOpen) changeSetting(-1) else selectPiece(-1)

    fun right() = if (isMenuOpen) changeSetting(1) else selectPiece(1)

    fun menuUp() = selectMenuItem(-1)

    fun menuDown() = selectMenuItem(1)

    fun back() {
        when (menu) {
            null -> openMenu(Menu.PAUSE)
            Menu.PAUSE -> closeMenu()
            Menu.SETUP -> openMenu(menuBeforeSetup, MenuItem.NEW_GAME)
            Menu.END -> openMenu(Menu.MAIN)
            Menu.MAIN -> onQuit()
        }
    }

    fun showMainMenu() {
        if (menu != Menu.MAIN) openMenu(Menu.MAIN)
    }

    private fun roll(): GameEvent {
        val rolled = rules.roll(state)
        when {
            rolled.current != state.current -> {
                show(state.copy(lastRoll = rolled.lastRoll), Prompt.NO_MOVE)
                passedState = rolled
            }
            rolled.awaitingMove -> show(rolled, Prompt.CHOOSE_PIECE)
            else -> show(rolled, Prompt.TRY_AGAIN)
        }
        return GameEvent.Rolled(checkNotNull(rolled.lastRoll), isUsable = rolled.awaitingMove)
    }

    private fun movePiece(): GameEvent {
        val before = state
        val move = moves[selectedIndex]
        val color = before.current
        val moved = rules.move(before, move)
        show(moved, if (moved.current == color) Prompt.ROLL_AGAIN else Prompt.ROLL)
        winner = moved.winner
        if (winner != null) openMenu(Menu.END)
        return GameEvent.Moved(before, move, capturedPiece(before, moved), isWin = winner != null)
    }

    private fun capturedPiece(before: GameState, after: GameState): CapturedPiece? {
        for (color in PlayerColor.entries) {
            before.piecesOf(color).forEachIndexed { piece, position ->
                if (position != YARD && after.piecesOf(color)[piece] == YARD) {
                    return CapturedPiece(color, piece, position)
                }
            }
        }
        return null
    }

    private fun show(newState: GameState, newPrompt: Prompt) {
        state = newState
        prompt = newPrompt
        passedState = null
        moves = rules.legalMoves(newState)
            .sortedBy { it.from }
            .distinctBy { it.from }
        selectedIndex = 0
    }

    private fun selectPiece(step: Int) {
        if (moves.isNotEmpty()) selectedIndex = (selectedIndex + step).mod(moves.size)
    }

    private fun selectMenuItem(step: Int) {
        if (isMenuOpen) selectedMenuIndex = (selectedMenuIndex + step).mod(menuItems.size)
    }

    private fun changeSetting(step: Int) {
        when (menuItems[selectedMenuIndex]) {
            MenuItem.PLAYERS -> {
                val offset = playerCount - PLAYER_COUNTS.first + step
                playerCount = PLAYER_COUNTS.first + offset.mod(PLAYER_COUNTS.count())
            }
            MenuItem.SOUND -> isSoundOn = !isSoundOn
            else -> Unit
        }
    }

    private fun activate(item: MenuItem) {
        when (item) {
            MenuItem.CONTINUE -> closeMenu()
            MenuItem.NEW_GAME -> {
                menuBeforeSetup = menu ?: Menu.MAIN
                openMenu(Menu.SETUP)
            }
            MenuItem.PLAYERS -> selectMenuItem(1) // Confirms the number and goes on.
            MenuItem.PLAY -> {
                closeMenu()
                winner = null
                isGameStarted = true
                show(GameState(playerCount = playerCount), Prompt.ROLL)
            }
            MenuItem.SOUND -> changeSetting(1)
            MenuItem.MAIN_MENU -> openMenu(Menu.MAIN)
            MenuItem.QUIT -> onQuit()
        }
    }

    private fun openMenu(newMenu: Menu, selected: MenuItem? = null) {
        menu = newMenu
        menuItems = when (newMenu) {
            Menu.MAIN -> if (gameToSave != null) listOf(MenuItem.CONTINUE) + MAIN_MENU else MAIN_MENU
            Menu.SETUP -> SETUP_MENU
            Menu.PAUSE -> PAUSE_MENU
            Menu.END -> END_MENU
        }
        selectedMenuIndex = menuItems.indexOf(selected).coerceAtLeast(0)
    }

    private fun closeMenu() {
        menu = null
        menuItems = emptyList()
    }

    private companion object {
        val MAIN_MENU = listOf(MenuItem.NEW_GAME, MenuItem.SOUND, MenuItem.QUIT)
        val SETUP_MENU = listOf(MenuItem.PLAYERS, MenuItem.PLAY)
        val PAUSE_MENU = listOf(MenuItem.CONTINUE, MenuItem.NEW_GAME, MenuItem.SOUND, MenuItem.MAIN_MENU)
        val END_MENU = listOf(MenuItem.NEW_GAME, MenuItem.MAIN_MENU)
    }
}

package en.ludo.ui

import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.Move
import en.ludo.rules.Player

/** What the current player is asked to do. */
enum class Prompt { ROLL, ROLL_AGAIN, TRY_AGAIN, CHOOSE_PIECE, NO_MOVE }

enum class MenuItem { CONTINUE, NEW_GAME, QUIT }

/**
 * One sitting at the TV: turns remote control buttons into game actions and holds what
 * the screen shows. Has no Android dependencies, so whole games can be played in tests.
 */
class GameSession(private val rules: GameRules, private val onQuit: () -> Unit) {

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
    var menuItems: List<MenuItem> = emptyList()
        private set
    var selectedMenuIndex = 0
        private set
    val isMenuOpen: Boolean get() = menuItems.isNotEmpty()

    /** The value on the die, or null before the first roll of a turn. */
    val shownRoll: Int?
        get() = when (prompt) {
            Prompt.ROLL, Prompt.ROLL_AGAIN -> null
            Prompt.TRY_AGAIN, Prompt.CHOOSE_PIECE, Prompt.NO_MOVE -> state.lastRoll
        }

    /** State after a turn that passed without a move. Waits until the players have seen the roll. */
    private var passedState: GameState? = null

    fun ok() {
        val passed = passedState
        when {
            isMenuOpen -> activate(menuItems[selectedMenuIndex])
            passed != null -> show(passed, Prompt.ROLL)
            state.awaitingMove -> movePiece()
            else -> roll()
        }
    }

    fun previousPiece() = selectPiece(-1)

    fun nextPiece() = selectPiece(1)

    fun menuUp() = selectMenuItem(-1)

    fun menuDown() = selectMenuItem(1)

    /** Opens and closes the pause menu. After the game there is nothing to go back to, so it quits. */
    fun back() {
        when {
            winner != null -> onQuit()
            isMenuOpen -> closeMenu()
            else -> openMenu(PAUSE_MENU)
        }
    }

    private fun roll() {
        val rolled = rules.roll(state)
        when {
            rolled.current != state.current -> {
                show(state.copy(lastRoll = rolled.lastRoll), Prompt.NO_MOVE)
                passedState = rolled
            }
            rolled.awaitingMove -> show(rolled, Prompt.CHOOSE_PIECE)
            else -> show(rolled, Prompt.TRY_AGAIN)
        }
    }

    private fun movePiece() {
        val color = state.current
        val moved = rules.move(state, moves[selectedIndex])
        show(moved, if (moved.current == color) Prompt.ROLL_AGAIN else Prompt.ROLL)
        winner = moved.winner
        if (winner != null) openMenu(END_MENU)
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
        if (!isMenuOpen && moves.isNotEmpty()) selectedIndex = (selectedIndex + step).mod(moves.size)
    }

    private fun selectMenuItem(step: Int) {
        if (isMenuOpen) selectedMenuIndex = (selectedMenuIndex + step).mod(menuItems.size)
    }

    private fun activate(item: MenuItem) {
        when (item) {
            MenuItem.CONTINUE -> closeMenu()
            MenuItem.NEW_GAME -> {
                closeMenu()
                winner = null
                show(GameState(), Prompt.ROLL)
            }
            MenuItem.QUIT -> onQuit()
        }
    }

    private fun openMenu(items: List<MenuItem>) {
        menuItems = items
        selectedMenuIndex = 0
    }

    private fun closeMenu() {
        menuItems = emptyList()
    }

    private companion object {
        val PAUSE_MENU = listOf(MenuItem.CONTINUE, MenuItem.NEW_GAME, MenuItem.QUIT)
        val END_MENU = listOf(MenuItem.NEW_GAME, MenuItem.QUIT)
    }
}

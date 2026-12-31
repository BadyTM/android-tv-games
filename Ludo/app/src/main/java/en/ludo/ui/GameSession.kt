package en.ludo.ui

import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.Move
import en.ludo.rules.PLAYER_COUNTS
import en.ludo.rules.Player
import en.ludo.rules.PlayerColor
import en.ludo.rules.YARD
import en.ludo.rules.newGame

/** What the current player is asked to do. */
enum class Prompt { ROLL, ROLL_AGAIN, TRY_AGAIN, CHOOSE_PIECE, NO_MOVE }

enum class Menu { MAIN, SETUP, END }

/** @property player whose color the item sets */
enum class MenuItem(val player: Player? = null) {
    CONTINUE,
    NEW_GAME,
    PLAYERS,
    COLOR_1(Player.ONE),
    COLOR_2(Player.TWO),
    COLOR_3(Player.THREE),
    COLOR_4(Player.FOUR),
    PLAY,
    SOUND,
    MAIN_MENU,
    QUIT,
}

/**
 * One sitting at the TV: turns remote control buttons into game actions and holds what
 * the screen shows. Has no Android dependencies, so whole games can be played in tests.
 */
class GameSession(
    private val rules: GameRules,
    savedGame: GameState? = null,
    isSoundOn: Boolean = true,
    playerCount: Int = PLAYER_COUNTS.first,
    colorOrder: List<PlayerColor> = PlayerColor.entries,
    private val onQuit: () -> Unit,
) {
    var isSoundOn = isSoundOn
        private set

    /** Used for the next new game. The running one keeps its own number. */
    var playerCount = playerCount
        private set

    /** All four colors, those of the players first. Used for the next new game. */
    var colorOrder = colorOrder
        private set

    /** What the setup screen shows: colors of every player in the next new game. */
    var chosenColors: List<List<PlayerColor>> = emptyList()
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
            null, Menu.END -> openMenu(Menu.MAIN)
            Menu.SETUP -> openMenu(menuBeforeSetup, MenuItem.NEW_GAME)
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
                openMenu(Menu.SETUP)
            }
            MenuItem.SOUND -> isSoundOn = !isSoundOn
            else -> menuItems[selectedMenuIndex].player?.let { changeColor(it, step) }
        }
    }

    /** Takes the next color. Whoever had it gets the old one, so colors never repeat. */
    private fun changeColor(player: Player, step: Int) {
        // Two players have opposite pairs, so there are only two ways to split them.
        val index = if (playerCount == 2) 0 else player.ordinal
        val old = colorOrder[index]
        val new = PlayerColor.entries[(old.ordinal + step).mod(PlayerColor.entries.size)]
        colorOrder = colorOrder.map {
            when (it) {
                old -> new
                new -> old
                else -> it
            }
        }
        updateChosenColors()
    }

    private fun startingColors(): List<PlayerColor> =
        if (playerCount == 2) listOf(colorOrder[0], colorOrder[0].next) else colorOrder.take(playerCount)

    private fun updateChosenColors() {
        val owners = newGame(startingColors()).owners
        chosenColors = Player.entries.take(playerCount).map { player ->
            PlayerColor.entries.filter { owners[it.ordinal] == player }
        }
    }

    private fun activate(item: MenuItem) {
        when (item) {
            MenuItem.CONTINUE -> closeMenu()
            MenuItem.NEW_GAME -> {
                menuBeforeSetup = menu ?: Menu.MAIN
                openMenu(Menu.SETUP)
            }
            MenuItem.PLAYERS, MenuItem.COLOR_1, MenuItem.COLOR_2, MenuItem.COLOR_3, MenuItem.COLOR_4 ->
                selectMenuItem(1) // Confirms the setting and goes on.
            MenuItem.PLAY -> {
                closeMenu()
                winner = null
                isGameStarted = true
                show(newGame(startingColors()), Prompt.ROLL)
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
            Menu.SETUP -> listOf(MenuItem.PLAYERS) + COLOR_ITEMS.take(playerCount) + MenuItem.PLAY
            Menu.END -> END_MENU
        }
        if (newMenu == Menu.SETUP) updateChosenColors()
        selectedMenuIndex = menuItems.indexOf(selected).coerceAtLeast(0)
    }

    private fun closeMenu() {
        menu = null
        menuItems = emptyList()
    }

    private companion object {
        val MAIN_MENU = listOf(MenuItem.NEW_GAME, MenuItem.SOUND, MenuItem.QUIT)
        val COLOR_ITEMS = MenuItem.entries.filter { it.player != null }
        val END_MENU = listOf(MenuItem.NEW_GAME, MenuItem.MAIN_MENU)
    }
}

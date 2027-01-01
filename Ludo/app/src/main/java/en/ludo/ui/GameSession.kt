package en.ludo.ui

import en.ludo.rules.DIE_MAX
import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.Move
import en.ludo.rules.PIECE_COUNTS
import en.ludo.rules.PLAYER_COUNTS
import en.ludo.rules.Player
import en.ludo.rules.Seat
import en.ludo.rules.YARD
import en.ludo.rules.playerOf
import kotlin.random.Random

/** What the current player is asked to do. */
enum class Prompt { ROLL, ROLL_AGAIN, TRY_AGAIN, CHOOSE_PIECE, NO_MOVE }

enum class Menu { MAIN, SETUP, END }

/** @property seat whose color the item sets */
enum class MenuItem(val seat: Seat? = null) {
    CONTINUE,
    NEW_GAME,
    PLAYERS,
    PIECES,
    COLOR_A(Seat.A),
    COLOR_B(Seat.B),
    COLOR_C(Seat.C),
    COLOR_D(Seat.D),
    COLOR_E(Seat.E),
    COLOR_F(Seat.F),
    PLAY,
    SOUND,
    PHONE,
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
    savedColors: List<PieceColor> = PieceColor.DEFAULTS,
    isSoundOn: Boolean = true,
    isPhoneOn: Boolean = false,
    playerCount: Int = PLAYER_COUNTS.first,
    pieceCount: Int = PIECE_COUNTS.last,
    chosenColors: List<PieceColor> = PieceColor.DEFAULTS,
    names: List<String> = List(Player.entries.size) { "" },
    private val onEditName: (Player) -> Unit = {},
    private val onQuit: () -> Unit,
) {
    var isSoundOn = isSoundOn
        private set

    /** True when phones may roll and move pieces too. */
    var isPhoneOn = isPhoneOn
        private set

    /** Used for the next new game. The running one keeps its own number. */
    var playerCount = playerCount
        private set

    /** Pieces of every player in the next new game. */
    var pieceCount = pieceCount
        private set

    /** Names by player, empty for those who have not typed any. Kept for the next games. */
    var names = names
        private set

    /** Colors for the next new game, by seat. Always different ones for all seats, even with fewer players. */
    var chosenColors = chosenColors
        private set

    /** Colors of the running game, by seat. */
    var gameColors = if (savedGame != null) savedColors else chosenColors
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
    val selectedMenuItem: MenuItem? get() = menuItems.getOrNull(selectedMenuIndex)
    val isMenuOpen: Boolean get() = menu != null

    /** The face shown before the first roll of a game. Has no effect on the game. */
    private var openingFace = randomFace()

    /** The value on the die. Before a roll it is still the previous one, so the die is never blank. */
    val shownRoll: Int get() = state.lastRoll ?: openingFace

    /** State after a turn that passed without a move. Waits until the players have seen the roll. */
    private var passedState: GameState? = null

    /** The menu from which the setup of a new game was opened. */
    private var menuBeforeSetup = Menu.MAIN

    private var isGameStarted = savedGame != null

    /** The game to continue later, or null when there is none or it is over. */
    val gameToSave: GameState?
        get() = if (!isGameStarted || winner != null) null else passedState ?: state

    /** True when there is no game to show, or a new one is being set up. */
    val isNextGameShown: Boolean get() = menu == Menu.SETUP || gameToSave == null && winner == null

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

    fun rename(player: Player, name: String) {
        names = names.mapIndexed { index, old -> if (index == player.ordinal) PlayerName.clean(name) else old }
    }

    /**
     * A phone picked the player [to] and takes its name along, so nobody is left with a name twice.
     *
     * @param from the player the phone had until now, or null
     * @param remembered the last name used on the phone. Without [from] it is used when [to] has none.
     * @param taken players of other phones, who keep their names
     */
    fun moveName(from: Player?, to: Player, remembered: String, taken: List<Player>) {
        val name = if (from != null) names[from.ordinal] else PlayerName.clean(remembered)
        if (name.isEmpty() || from == null && names[to.ordinal].isNotEmpty()) return
        names = names.mapIndexed { index, old ->
            val player = Player.entries[index]
            when {
                player == to -> name
                player == from -> ""
                // The same person before the game was restarted.
                from == null && old == name && player !in taken -> ""
                else -> old
            }
        }
    }

    /** What [startWhenReady] would do: go on with the unfinished game, or start a new one. */
    val continuesWhenReady: Boolean get() = menu == Menu.MAIN && gameToSave != null

    /** Everybody is ready on their phones. Does nothing when a game is already open. */
    fun startWhenReady() {
        if (menu != Menu.MAIN && menu != Menu.SETUP) return
        activate(if (continuesWhenReady) MenuItem.CONTINUE else MenuItem.PLAY)
    }

    /**
     * A color picked on a phone. Changes the running game too when that is what the phone shows.
     * Does nothing outside the menu or when another player has the color.
     */
    fun chooseColor(player: Player, color: PieceColor) {
        if (menu != Menu.MAIN && menu != Menu.SETUP) return
        if (!isNextGameShown) gameColors = withColor(gameColors, state.playerCount, player, color) ?: return
        chosenColors = withColor(chosenColors, playerCount, player, color) ?: chosenColors
    }

    /** The name asked for by onEditName was typed on the TV. Goes on to the next setting. */
    fun finishEditingName(player: Player, name: String) {
        rename(player, name)
        val seat = selectedMenuItem?.seat
        if (menu == Menu.SETUP && seat != null && playerOf(seat, playerCount) == player) selectMenuItem(1)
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
        val seat = before.current
        val moved = rules.move(before, move)
        show(moved, if (moved.current == seat) Prompt.ROLL_AGAIN else Prompt.ROLL)
        winner = moved.winner
        if (winner != null) openMenu(Menu.END)
        return GameEvent.Moved(before, move, capturedPiece(before, moved), isWin = winner != null)
    }

    private fun capturedPiece(before: GameState, after: GameState): CapturedPiece? {
        for (seat in before.board.seats) {
            before.piecesOf(seat).forEachIndexed { piece, position ->
                if (position != YARD && after.piecesOf(seat)[piece] == YARD) {
                    return CapturedPiece(seat, piece, position)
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
            MenuItem.PIECES -> {
                val offset = pieceCount - PIECE_COUNTS.first + step
                pieceCount = PIECE_COUNTS.first + offset.mod(PIECE_COUNTS.count())
            }
            MenuItem.SOUND -> isSoundOn = !isSoundOn
            MenuItem.PHONE -> isPhoneOn = !isPhoneOn
            else -> menuItems[selectedMenuIndex].seat?.let { changeColor(it, step) }
        }
    }

    /** One item for every player. */
    private fun colorItems(): List<MenuItem> = MenuItem.entries
        .filter { it.seat != null && playerOf(it.seat, playerCount) != null }

    /** Goes to the next color that no playing seat has. */
    private fun changeColor(seat: Seat, step: Int) {
        val taken = Seat.entries.filter { it != seat && playerOf(it, playerCount) != null }.map { chosenColors[it.ordinal] }
        var new = chosenColors[seat.ordinal]
        do {
            new = PieceColor.entries[(new.ordinal + step).mod(PieceColor.entries.size)]
        } while (new in taken)
        chosenColors = swapped(chosenColors, seat, new)
    }

    /** Returns null when the player does not play or somebody else has the color. */
    private fun withColor(colors: List<PieceColor>, count: Int, player: Player, new: PieceColor): List<PieceColor>? {
        val seat = Seat.entries.find { playerOf(it, count) == player } ?: return null
        val isTaken = Seat.entries.any { it != seat && playerOf(it, count) != null && colors[it.ordinal] == new }
        return if (isTaken) null else swapped(colors, seat, new)
    }

    /** A seat that does not play now may have had the new color, so it gets the old one. */
    private fun swapped(colors: List<PieceColor>, seat: Seat, new: PieceColor): List<PieceColor> {
        val old = colors[seat.ordinal]
        return colors.mapIndexed { index, color ->
            if (index == seat.ordinal) new else if (color == new) old else color
        }
    }

    private fun activate(item: MenuItem) {
        when (item) {
            MenuItem.CONTINUE -> closeMenu()
            MenuItem.NEW_GAME -> {
                menuBeforeSetup = menu ?: Menu.MAIN
                openMenu(Menu.SETUP)
            }
            MenuItem.PLAYERS, MenuItem.PIECES -> selectMenuItem(1) // Confirms the setting and goes on.
            MenuItem.COLOR_A, MenuItem.COLOR_B, MenuItem.COLOR_C, MenuItem.COLOR_D,
            MenuItem.COLOR_E, MenuItem.COLOR_F ->
                item.seat?.let { playerOf(it, playerCount) }?.let(onEditName)
            MenuItem.PLAY -> {
                closeMenu()
                winner = null
                isGameStarted = true
                openingFace = randomFace()
                gameColors = chosenColors
                show(GameState.newGame(playerCount, pieceCount), Prompt.ROLL)
            }
            MenuItem.SOUND, MenuItem.PHONE -> changeSetting(1)
            MenuItem.MAIN_MENU -> openMenu(Menu.MAIN)
            MenuItem.QUIT -> onQuit()
        }
    }

    private fun openMenu(newMenu: Menu, selected: MenuItem? = null) {
        menu = newMenu
        menuItems = when (newMenu) {
            Menu.MAIN -> if (gameToSave != null) listOf(MenuItem.CONTINUE) + MAIN_MENU else MAIN_MENU
            Menu.SETUP -> listOf(MenuItem.PLAYERS, MenuItem.PIECES) + colorItems() + MenuItem.PLAY
            Menu.END -> END_MENU
        }
        selectedMenuIndex = menuItems.indexOf(selected).coerceAtLeast(0)
    }

    private fun closeMenu() {
        menu = null
        menuItems = emptyList()
    }

    private companion object {
        fun randomFace(): Int = Random.nextInt(1, DIE_MAX + 1)

        val MAIN_MENU = listOf(MenuItem.NEW_GAME, MenuItem.SOUND, MenuItem.PHONE, MenuItem.QUIT)
        val END_MENU = listOf(MenuItem.NEW_GAME, MenuItem.MAIN_MENU)
    }
}

package en.hiddenbadge.ui

import en.hiddenbadge.remote.LobbySeat
import en.hiddenbadge.remote.MoveRequest
import en.hiddenbadge.remote.PhoneRoster
import en.hiddenbadge.rules.GameRules
import en.hiddenbadge.rules.GameState
import en.hiddenbadge.rules.PLAYER_COUNTS
import en.hiddenbadge.rules.PlayerView
import en.hiddenbadge.rules.PublicView
import en.hiddenbadge.rules.playerView
import en.hiddenbadge.rules.publicView

/** LOBBY is where phones pick seats for a new game. CONFIRM asks before a player is moved. */
enum class Menu { MAIN, LOBBY, PAUSE, CONFIRM }

sealed interface MenuItem {
    data object Continue : MenuItem
    data object NewGame : MenuItem
    data object Players : MenuItem
    data object MainMenu : MenuItem
    data object Quit : MenuItem
    data object Back : MenuItem

    /** Opens the question whether to move a player, [ConfirmMove] does it. */
    data class Move(val request: MoveRequest) : MenuItem
    data class ConfirmMove(val request: MoveRequest) : MenuItem
}

/**
 * One sitting at the TV: the menus, the running game and who sits where. Has no Android
 * dependencies. Keeps the whole truth about the game for itself and shows only views of it.
 *
 * @param roster has the seats of [savedGame] when there is one
 */
class GameSession(
    private val rules: GameRules,
    private val roster: PhoneRoster,
    savedGame: GameState? = null,
    private val onQuit: () -> Unit,
) {
    /** The unfinished game, for saving only. */
    var gameToSave: GameState? = savedGame
        private set

    var menu: Menu? = null
        private set
    var menuItems: List<MenuItem> = emptyList()
        private set
    var selectedMenuIndex = 0
        private set
    val isMenuOpen: Boolean get() = menu != null

    /** Seat of the player who has just moved to another phone, until [clearNotice]. */
    var movedSeat: Int? = null
        private set

    val playerCount: Int get() = roster.seatCount
    val lobbySeats: List<LobbySeat?> get() = roster.lobbySeats()
    val moveRequests: List<MoveRequest> get() = roster.moveRequests()

    /** Names of the players of the game, empty for those who have not typed any. */
    val names: List<String> get() = roster.gameSeats.map { it.name }

    /** What everybody may see, or null without a game. */
    val publicView: PublicView? get() = gameToSave?.publicView()

    /** What each phone may see on top of [publicView], by its id. Empty unless the game is on the screen. */
    val privateViews: Map<String, PlayerView>
        get() {
            val game = gameToSave
            if (game == null || isMenuOpen) return emptyMap()
            return roster.gameSeats.withIndex().associate { (player, seat) -> seat.phoneId to rules.playerView(game, player) }
        }

    init {
        if (savedGame != null) {
            check(roster.gameSeats.size == savedGame.players.size) { "Seats do not fit the game" }
            openMenu(Menu.MAIN)
        } else {
            openMenu(Menu.LOBBY)
        }
    }

    fun ok() {
        menuItems.getOrNull(selectedMenuIndex)?.let(::activate)
    }

    fun left() = changeSetting(-1)

    fun right() = changeSetting(1)

    fun menuUp() = selectMenuItem(-1)

    fun menuDown() = selectMenuItem(1)

    fun back() {
        when (menu) {
            null, Menu.CONFIRM -> openMenu(Menu.PAUSE)
            Menu.PAUSE -> closeMenu()
            Menu.LOBBY -> if (gameToSave != null) openMenu(Menu.MAIN) else onQuit()
            Menu.MAIN -> onQuit()
        }
    }

    /** The game has left the screen. */
    fun showMainMenu() {
        if (gameToSave != null && menu != Menu.LOBBY) openMenu(Menu.MAIN)
    }

    /** Must be called after every change of the roster. Starts the game when everybody is ready. */
    fun updatePhones() {
        when (menu) {
            Menu.LOBBY -> if (roster.startGame()) {
                gameToSave = rules.newGame(roster.gameSeats.size).state
                closeMenu()
            }
            // Keeps what is selected. When it is gone, goes back to the safe first item.
            Menu.PAUSE -> openMenu(Menu.PAUSE, menuItems.getOrNull(selectedMenuIndex))
            Menu.CONFIRM -> {
                val request = menuItems.firstNotNullOf { (it as? MenuItem.ConfirmMove)?.request }
                if (request !in roster.moveRequests()) openMenu(Menu.PAUSE)
            }
            Menu.MAIN, null -> Unit
        }
    }

    fun clearNotice() {
        movedSeat = null
    }

    private fun activate(item: MenuItem) {
        when (item) {
            MenuItem.Continue -> closeMenu()
            MenuItem.NewGame -> openMenu(Menu.LOBBY)
            MenuItem.Players -> selectMenuItem(1) // Confirms the setting and goes on.
            MenuItem.MainMenu -> openMenu(Menu.MAIN)
            MenuItem.Quit -> onQuit()
            MenuItem.Back -> back()
            is MenuItem.Move -> {
                menu = Menu.CONFIRM
                menuItems = listOf(MenuItem.Back, MenuItem.ConfirmMove(item.request))
                selectedMenuIndex = 0
            }
            is MenuItem.ConfirmMove ->
                if (roster.confirmMove(item.request)) {
                    closeMenu()
                    movedSeat = item.request.seat
                } else {
                    openMenu(Menu.PAUSE)
                }
        }
    }

    private fun selectMenuItem(step: Int) {
        if (isMenuOpen) selectedMenuIndex = (selectedMenuIndex + step).mod(menuItems.size)
    }

    private fun changeSetting(step: Int) {
        if (menuItems.getOrNull(selectedMenuIndex) != MenuItem.Players) return
        val offset = playerCount - PLAYER_COUNTS.first + step
        roster.changeSeatCount(PLAYER_COUNTS.first + offset.mod(PLAYER_COUNTS.count()))
    }

    private fun openMenu(newMenu: Menu, selected: MenuItem? = null) {
        menu = newMenu
        movedSeat = null
        if (newMenu == Menu.LOBBY) roster.openLobby()
        if (newMenu == Menu.MAIN) roster.resumeGame()
        menuItems = when (newMenu) {
            Menu.MAIN -> listOf(MenuItem.Continue, MenuItem.NewGame, MenuItem.Quit)
            Menu.LOBBY -> listOf(MenuItem.Players, if (gameToSave != null) MenuItem.MainMenu else MenuItem.Quit)
            Menu.PAUSE -> listOf(MenuItem.Continue) + roster.moveRequests().map(MenuItem::Move) + MenuItem.MainMenu
            Menu.CONFIRM -> error("Opened by its item")
        }
        selectedMenuIndex = menuItems.indexOf(selected).coerceAtLeast(0)
    }

    private fun closeMenu() {
        menu = null
        menuItems = emptyList()
        selectedMenuIndex = 0
    }
}

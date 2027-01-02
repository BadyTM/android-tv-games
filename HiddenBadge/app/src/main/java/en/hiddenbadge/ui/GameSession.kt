package en.hiddenbadge.ui

import en.hiddenbadge.remote.LobbySeat
import en.hiddenbadge.remote.MoveRequest
import en.hiddenbadge.remote.PhoneRoster
import en.hiddenbadge.rules.GameEvent
import en.hiddenbadge.rules.GameRules
import en.hiddenbadge.rules.GameState
import en.hiddenbadge.rules.Outcome
import en.hiddenbadge.rules.PLAYER_COUNTS
import en.hiddenbadge.rules.PlayerView
import en.hiddenbadge.rules.PublicView
import en.hiddenbadge.rules.Role
import en.hiddenbadge.rules.playerView
import en.hiddenbadge.rules.publicView
import en.hiddenbadge.rules.visibleTo

/** LOBBY is where phones pick seats for a new game. CONFIRM asks before a player is moved or leaves. */
enum class Menu { MAIN, LOBBY, PAUSE, LEAVE, CONFIRM }

sealed interface MenuItem {
    data object Continue : MenuItem
    data object NewGame : MenuItem
    data object Players : MenuItem
    data object Sound : MenuItem
    data object MainMenu : MenuItem
    data object Quit : MenuItem
    data object Back : MenuItem

    /** Opens the question whether to move a player, [ConfirmMove] does it. */
    data class Move(val request: MoveRequest) : MenuItem
    data class ConfirmMove(val request: MoveRequest) : MenuItem

    /** Opens the list of players, [Leave] the question and [ConfirmLeave] puts the player out. */
    data object SomebodyLeaves : MenuItem
    data class Leave(val seat: Int) : MenuItem
    data class ConfirmLeave(val seat: Int) : MenuItem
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
    isSoundOn: Boolean = true,
    private val onQuit: () -> Unit,
) {
    var isSoundOn = isSoundOn
        private set

    /** What has happened since [takeMoments]. */
    private var moments: List<Moment> = emptyList()

    /** The game on the table. Stays there when it is over, until a new one is wanted. */
    private var game: GameState? = savedGame

    /** The unfinished game, for saving only. */
    val gameToSave: GameState? get() = game?.takeIf { it.winner == null }
    private val isOver: Boolean get() = game?.winner != null

    /** What has happened, the newest last. Only what everybody may know. */
    var log: List<GameEvent> = emptyList()
        private set

    /** What only some players may know about the last things that happened, by player. */
    private var news: Map<Int, List<GameEvent>> = emptyMap()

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
    val publicView: PublicView? get() = game?.publicView()

    /** What each phone may see on top of [publicView], by its id. Empty unless the game is on the screen. */
    val privateViews: Map<String, PlayerView>
        get() {
            val game = game
            if (game == null || isMenuOpen) return emptyMap()
            return roster.gameSeats.withIndex().associate { (player, seat) -> seat.phoneId to rules.playerView(game, player) }
        }

    /** Cards that [player] has just drawn, taken or lost, as long as the others do not know them. */
    fun newsFor(player: Int): List<GameEvent> = news[player].orEmpty()

    init {
        if (savedGame != null) {
            check(roster.gameSeats.size == savedGame.players.size) { "Seats do not fit the game" }
            openMenu(Menu.MAIN)
        } else {
            openMenu(Menu.LOBBY)
        }
    }

    /**
     * An answer from a phone.
     *
     * @param number [PlayerView.number] that the phone has got
     * @param action its place in the legal actions of that player
     * @return false when it is late or not allowed, then nothing happens
     */
    fun act(phoneId: String, number: Int, action: Int): Boolean {
        val state = game ?: return false
        val player = roster.gameSeats.indexOfFirst { it.phoneId == phoneId }
        if (isMenuOpen || player < 0 || number != state.numberFor(player)) return false
        val chosen = rules.legalActions(state, player).getOrNull(action) ?: return false
        news = news - player
        show(rules.act(state, player, number, chosen))
        return true
    }

    /** What the TV should show one by one before the table as it is now. */
    fun takeMoments(): List<Moment> = moments.also { moments = emptyList() }

    private fun show(outcome: Outcome) {
        game = outcome.state
        val new = outcome.events.indices.filter { !isRoutine(outcome.events[it], outcome.events.take(it)) }
            .map { Moment(outcome.events[it].visibleTo(null), outcome.states[it].publicView().withoutEnd()) }
        moments = moments + new
        log = (log + new.map { it.event }).takeLast(LOG_SIZE)
        for (player in outcome.state.players.indices) {
            val own = outcome.events.map { it.visibleTo(player) }.filterIndexed { index, it -> it != outcome.events[index].visibleTo(null) }
            if (own.isNotEmpty()) news = news + (player to own)
        }
    }

    /** Who has won and the roles of the others come after everything that happened before it. */
    private fun PublicView.withoutEnd() = if (winner == null) this else copy(
        winner = null,
        winners = emptyList(),
        players = players.map { if (it.isOut || it.role == Role.MARSHAL) it else it.copy(role = null) },
    )

    /** Things that the table shows anyway, or that happen in every turn. */
    private fun isRoutine(event: GameEvent, before: List<GameEvent>): Boolean = when (event) {
        is GameEvent.TurnStarted, is GameEvent.TurnLost, is GameEvent.MarketOpened, is GameEvent.GameWon -> true
        is GameEvent.Drew -> event.count == 0 || event.count == 2 && GameEvent.TurnStarted(event.player) in before
        is GameEvent.LifeGained -> before.lastOrNull() is GameEvent.Patched
        is GameEvent.Discarded -> (before.lastOrNull() as? GameEvent.WentOut)?.player == event.player
        else -> false
    }

    fun ok() {
        if (!isMenuOpen && isOver) return clearTable()
        menuItems.getOrNull(selectedMenuIndex)?.let(::activate)
    }

    fun left() = changeSetting(-1)

    fun right() = changeSetting(1)

    fun menuUp() = selectMenuItem(-1)

    fun menuDown() = selectMenuItem(1)

    fun back() {
        when (menu) {
            null -> if (isOver) clearTable() else openMenu(Menu.PAUSE)
            Menu.LEAVE, Menu.CONFIRM -> openMenu(Menu.PAUSE)
            Menu.PAUSE -> closeMenu()
            Menu.LOBBY -> if (game != null) openMenu(Menu.MAIN) else onQuit()
            Menu.MAIN -> onQuit()
        }
    }

    /** The game has left the screen. */
    fun showMainMenu() {
        if (isOver) clearTable()
        if (game != null && menu != Menu.LOBBY) openMenu(Menu.MAIN)
    }

    /** Everybody has seen who won. */
    private fun clearTable() {
        game = null
        openMenu(Menu.LOBBY)
    }

    /** Must be called after every change of the roster. Starts the game when everybody is ready. */
    fun updatePhones() {
        when (menu) {
            Menu.LOBBY -> if (roster.startGame()) {
                log = emptyList()
                news = emptyMap()
                show(rules.newGame(roster.gameSeats.size))
                closeMenu()
            }
            // Keeps what is selected. When it is gone, goes back to the safe first item.
            Menu.PAUSE -> openMenu(Menu.PAUSE, menuItems.getOrNull(selectedMenuIndex))
            Menu.CONFIRM -> {
                val request = menuItems.firstNotNullOfOrNull { (it as? MenuItem.ConfirmMove)?.request }
                if (request != null && request !in roster.moveRequests()) openMenu(Menu.PAUSE)
            }
            Menu.MAIN, Menu.LEAVE, null -> Unit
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
            MenuItem.Sound -> isSoundOn = !isSoundOn
            MenuItem.MainMenu -> openMenu(Menu.MAIN)
            MenuItem.Quit -> onQuit()
            MenuItem.Back -> back()
            MenuItem.SomebodyLeaves -> openMenu(Menu.LEAVE)
            is MenuItem.Move -> confirm(MenuItem.ConfirmMove(item.request))
            is MenuItem.Leave -> confirm(MenuItem.ConfirmLeave(item.seat))
            is MenuItem.ConfirmLeave -> {
                show(rules.leave(checkNotNull(game), item.seat - 1))
                closeMenu()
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

    private fun confirm(item: MenuItem) {
        menu = Menu.CONFIRM
        menuItems = listOf(MenuItem.Back, item)
        selectedMenuIndex = 0
    }

    private fun selectMenuItem(step: Int) {
        if (isMenuOpen) selectedMenuIndex = (selectedMenuIndex + step).mod(menuItems.size)
    }

    private fun changeSetting(step: Int) {
        val item = menuItems.getOrNull(selectedMenuIndex)
        if (item == MenuItem.Sound) isSoundOn = !isSoundOn
        if (item != MenuItem.Players) return
        val offset = playerCount - PLAYER_COUNTS.first + step
        roster.changeSeatCount(PLAYER_COUNTS.first + offset.mod(PLAYER_COUNTS.count()))
    }

    private fun openMenu(newMenu: Menu, selected: MenuItem? = null) {
        menu = newMenu
        movedSeat = null
        if (newMenu == Menu.LOBBY) roster.openLobby()
        if (newMenu == Menu.MAIN) roster.resumeGame()
        menuItems = when (newMenu) {
            Menu.MAIN -> listOf(MenuItem.Continue, MenuItem.NewGame, MenuItem.Sound, MenuItem.Quit)
            Menu.LOBBY -> listOf(MenuItem.Players, if (game != null) MenuItem.MainMenu else MenuItem.Quit)
            Menu.PAUSE -> listOf(MenuItem.Continue) + roster.moveRequests().map(MenuItem::Move) +
                MenuItem.SomebodyLeaves + MenuItem.Sound + MenuItem.MainMenu
            Menu.LEAVE -> listOf(MenuItem.Back) + checkNotNull(game).alive.map { MenuItem.Leave(it + 1) }
            Menu.CONFIRM -> error("Opened by its item")
        }
        selectedMenuIndex = menuItems.indexOf(selected).coerceAtLeast(0)
    }

    private fun closeMenu() {
        menu = null
        menuItems = emptyList()
        selectedMenuIndex = 0
    }

    private companion object {
        const val LOG_SIZE = 3
    }
}

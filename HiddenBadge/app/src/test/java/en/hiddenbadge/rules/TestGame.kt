package en.hiddenbadge.rules

import en.hiddenbadge.rules.Role.BANDIT
import en.hiddenbadge.rules.Role.DRIFTER
import en.hiddenbadge.rules.Role.MARSHAL
import en.hiddenbadge.rules.Role.RANGER
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows

/** Shuffling turns the cards around and a random card is always number [pick], so tests know what comes. */
class FixedChance(private val pick: Int = 0) : Chance {
    override fun <T> shuffle(items: List<T>): List<T> = items.reversed()
    override fun pick(count: Int): Int = pick.coerceAtMost(count - 1)
}

class TestPlayer(
    val hand: List<CardKind> = emptyList(),
    val table: List<CardKind> = emptyList(),
    val lives: Int = 4,
    val isOut: Boolean = false,
    val character: Character? = null,
)

fun hand(vararg kinds: CardKind) = TestPlayer(kinds.asList())

val FIVE_ROLES = listOf(MARSHAL, BANDIT, RANGER, DRIFTER, BANDIT)
val FOUR_ROLES = listOf(MARSHAL, BANDIT, DRIFTER, BANDIT)

/** Flips of each sort that are not needed for anything else. */
val HEARTS = card("H 10 FIRE")
val CLUBS = card("C 10 FIRE")
val EXPLOSION = card("S 9 FIRE")

fun card(text: String): Card {
    val (suit, value, kind) = text.split(" ")
    return ALL_CARDS.single { it.suit.name.startsWith(suit) && it.value == value.toInt() && it.kind.name == kind }
}

/**
 * A game in the middle of a turn. Players are given from seat 0, the others have no cards.
 *
 * @param top first cards of the deck
 * @param freeAll players may also get the cards kept for flips
 * @param deckSize the rest goes to the discard pile, null for everything in the deck
 */
class TestGame(
    vararg players: TestPlayer,
    roles: List<Role> = FIVE_ROLES,
    top: List<Card> = emptyList(),
    deckSize: Int? = null,
    current: Int = 0,
    chance: Chance = FixedChance(),
    freeAll: Boolean = false,
) {
    val rules = GameRules(chance)
    var state: GameState
        private set
    var events: List<GameEvent> = emptyList()
        private set

    init {
        val free = (ALL_CARDS - top.toSet() - if (freeAll) emptySet() else setOf(HEARTS, CLUBS, EXPLOSION)).toMutableList()
        fun take(kinds: List<CardKind>) = kinds.map { kind -> free.first { it.kind == kind }.also(free::remove) }
        val seats = roles.mapIndexed { seat, role ->
            val given = players.getOrElse(seat) { TestPlayer() }
            PlayerState(
                role = role,
                maxLives = if (role == MARSHAL) 5 else 4,
                lives = if (given.isOut) 0 else given.lives,
                hand = take(given.hand),
                table = take(given.table),
                isOut = given.isOut,
                character = given.character,
            )
        }
        val used = seats.flatMap { it.hand + it.table } + top
        val deck = top + (ALL_CARDS - used.toSet())
        state = GameState(
            players = seats,
            current = current,
            deck = deck.take(deckSize ?: deck.size),
            discard = deck.drop(deckSize ?: deck.size),
            agenda = listOf(Question.PlayCards(current), Step.NextTurn),
        )
    }

    val waitingFor: Int get() = state.questions.single().player
    val question: Question get() = state.questions.single()

    fun lives(player: Int) = state.players[player].lives
    fun isOut(player: Int) = state.players[player].isOut
    fun handOf(player: Int) = state.players[player].hand.map { it.kind }
    fun tableOf(player: Int) = state.players[player].table.map { it.kind }
    fun actions(player: Int = waitingFor) = rules.legalActions(state, player)
    fun plays(kind: CardKind) = actions(state.current).filterIsInstance<Action.Play>().filter { it.card.kind == kind }
    fun targets(kind: CardKind) = plays(kind).map { it.target }.distinct()

    fun play(kind: CardKind, target: Int? = null, loot: CardKind? = null) =
        act(plays(kind).first { it.target == target && it.loot?.kind == loot })

    /** Answers with a card of this kind. */
    fun choose(kind: CardKind) = act(actions().filterIsInstance<Action.Choose>().first { it.card.kind == kind })

    fun pass() = act(Action.Pass)

    fun act(action: Action) = apply { update(rules.act(state, waitingFor, state.questionNumber, action)) }

    /** Scrap Hattie trades her first two cards for a life, also when somebody else is asked. */
    fun patch(player: Int) = apply {
        val action = actions(player).first { it is Action.ChooseTwo }
        update(rules.act(state, player, state.numberFor(player), action))
    }

    fun leave(player: Int) = apply { update(rules.leave(state, player)) }

    fun assertRefused(action: Action, player: Int = waitingFor, number: Int = state.numberFor(player)) {
        assertThrows(IllegalArgumentException::class.java) { rules.act(state, player, number, action) }
    }

    private fun update(outcome: Outcome) {
        state = outcome.state
        events = outcome.events
        assertAllCards(state)
        if (state.winner == null) assertEquals(state, SavedGame.decode(SavedGame.encode(state)))
    }
}

fun GameState.allCards(): List<Card> = deck + discard + market + peeked + players.flatMap { it.hand + it.table }

fun assertAllCards(state: GameState) {
    assertEquals(80, state.allCards().size)
    assertEquals(ALL_CARDS.toSet(), state.allCards().toSet())
}

/** The same game for [viewer], with everything that they cannot know changed at random. */
fun withOtherSecrets(state: GameState, viewer: Int?, random: Random): GameState {
    val strangers = state.players.indices.filter { it != viewer }
    val isPeeking = viewer == state.current
    val cards = (state.deck + (if (isPeeking) emptyList() else state.peeked) + strangers.flatMap { state.players[it].hand }).shuffled(random).toMutableList()
    val hidden = strangers.filter { !state.players[it].isOut && state.players[it].role != Role.MARSHAL }
    val roles = hidden.map { state.players[it].role }.shuffled(random).toMutableList()
    // Only the top of the discard pile is shown.
    val discard = state.discard.dropLast(1).shuffled(random) + state.discard.takeLast(1)
    val players = state.players.mapIndexed { seat, player ->
        if (seat == viewer) return@mapIndexed player
        val hand = List(player.hand.size) { cards.removeAt(0) }
        player.copy(hand = hand, role = if (seat in hidden) roles.removeAt(0) else player.role)
    }
    val peeked = if (isPeeking) state.peeked else List(state.peeked.size) { cards.removeAt(0) }
    return state.copy(players = players, deck = cards, peeked = peeked, discard = discard)
}

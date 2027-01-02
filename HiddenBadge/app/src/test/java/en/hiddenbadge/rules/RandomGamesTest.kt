package en.hiddenbadge.rules

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whole games played with random legal actions. The seed is fixed, so a failure can be repeated. */
class RandomGamesTest {
    private companion object {
        const val GAMES = 1000
        const val MAX_ACTIONS = 20_000
    }

    /** Calls [onStep] for the start and after each action. */
    private fun playGame(playerCount: Int, seed: Int, mayLeave: Boolean, onStep: (GameRules, Outcome, Random) -> Unit): GameState {
        val random = Random(seed)
        val rules = GameRules(RandomChance(random))
        var outcome = rules.newGame(playerCount)
        onStep(rules, outcome, random)
        var actions = 0
        while (outcome.state.winner == null) {
            assertTrue("Game $seed of $playerCount does not end", actions++ < MAX_ACTIONS)
            val state = outcome.state
            outcome = if (mayLeave && random.nextInt(100) == 0) {
                rules.leave(state, state.alive.random(random))
            } else {
                val player = state.questions.single().player
                rules.act(state, player, state.questionNumber, rules.legalActions(state, player).random(random))
            }
            onStep(rules, outcome, random)
        }
        return outcome.state
    }

    @Test
    fun `thousands of games end and always have 80 cards`() {
        val winners = mutableMapOf<Side, Int>()
        for (players in PLAYER_COUNTS) for (seed in 1..GAMES) {
            val end = playGame(players, seed, mayLeave = false) { _, outcome, _ -> assertValid(outcome.state) }
            assertEquals(emptyList<Step>(), end.agenda)
            winners.merge(end.winner!!, 1, Int::plus)
        }
        assertEquals("Every side wins sometimes", Side.entries.toSet(), winners.keys)
    }

    @Test
    fun `games with players who leave end too`() {
        for (players in PLAYER_COUNTS) for (seed in 1..GAMES) {
            playGame(players, seed, mayLeave = true) { _, outcome, _ -> assertValid(outcome.state) }
        }
    }

    @Test
    fun `every state survives saving`() {
        for (players in PLAYER_COUNTS) for (seed in 1..50) {
            playGame(players, seed, mayLeave = seed % 2 == 0) { _, outcome, _ ->
                val loaded = SavedGame.decode(SavedGame.encode(outcome.state))
                assertEquals(outcome.state.takeIf { it.winner == null }, loaded)
            }
        }
    }

    /** Whatever a player cannot know is changed at random. If a view changed with it, it would leak. */
    @Test
    fun `views do not depend on anything secret`() {
        for (players in PLAYER_COUNTS) for (seed in 1..50) {
            playGame(players, seed, mayLeave = false) { rules, outcome, _ ->
                val state = outcome.state
                if (state.winner != null) return@playGame // All roles are public after the end.
                val random = Random(seed)
                for (viewer in listOf(null) + state.players.indices) {
                    val other = withOtherSecrets(state, viewer, random)
                    assertAllCards(other)
                    assertEquals(state.publicView(), other.publicView())
                    if (viewer != null) assertEquals(rules.playerView(state, viewer), rules.playerView(other, viewer))
                }
            }
        }
    }

    @Test
    fun `events show foreign cards only when they are face up`() {
        for (players in PLAYER_COUNTS) for (seed in 1..50) {
            playGame(players, seed, mayLeave = false) { _, outcome, _ ->
                for (viewer in listOf(null) + outcome.state.players.indices) for (event in outcome.events) {
                    when (val seen = event.visibleTo(viewer)) {
                        is GameEvent.Drew -> assertEquals(viewer == seen.player, seen.cards != null)
                        is GameEvent.Stolen ->
                            assertEquals(!seen.fromHand || viewer == seen.by || viewer == seen.from, seen.card != null)
                        is GameEvent.Collected ->
                            assertEquals(viewer == seen.by || viewer == seen.from, seen.cards != null)
                        else -> assertEquals(event, seen)
                    }
                }
            }
        }
    }

    @Test
    fun `every power is used in real games`() {
        val seen = mutableSetOf<Character>()
        for (players in PLAYER_COUNTS) for (seed in 1..20) {
            var before: GameState? = null
            playGame(players, seed, mayLeave = false) { _, outcome, _ ->
                val state = outcome.state
                fun who(player: Int) = state.players[player].character!!
                for ((index, event) in outcome.events.withIndex()) {
                    val next = outcome.events.getOrNull(index + 1)
                    when (event) {
                        is GameEvent.Collected -> seen += who(event.by)
                        is GameEvent.LivesLost ->
                            if (next is GameEvent.Drew && next.player == event.player && next.count == event.count) seen += who(event.player)
                        is GameEvent.Flipped ->
                            if (event.reason == CardKind.WATER_TROUGH && before!!.players[event.player].table.none { it.kind == event.reason }) {
                                seen += who(event.player)
                            }
                        is GameEvent.Stolen -> if (before!!.questions.single() is Question.DrawFirst) seen += who(event.by)
                        is GameEvent.Drew -> {
                            if (before?.questions?.single() is Question.PutBack) seen += who(event.player)
                            if (event.count == 1 && who(event.player) == Character.MAYOR_BELLAMY) seen += who(event.player)
                        }
                        is GameEvent.Played -> {
                            val old = before!!.players[event.player]
                            val isFire = event.card.kind == CardKind.FIRE
                            if (isFire && before!!.firesPlayed > 0 && !old.has(CardKind.TWIN_PISTOLS)) seen += who(event.player)
                        }
                        else -> Unit
                    }
                }
                for (player in state.alive) for (other in state.othersFrom(player)) {
                    val plain = state.copy(players = state.players.map { it.copy(character = null) }).distance(player, other)
                    if (state.distance(player, other) > plain) seen += who(other)
                    if (state.distance(player, other) < plain) seen += who(player)
                }
                before = state
            }
        }
        assertEquals(Character.entries.toSet(), seen)
    }

    private fun assertValid(state: GameState) {
        assertAllCards(state)
        for (player in state.players) {
            val kinds = player.table.map { it.kind }
            assertEquals(kinds.distinct(), kinds)
            assertTrue(kinds.count { it.isWeapon } <= 1)
            assertTrue(player.lives <= player.maxLives)
            if (player.isOut) assertTrue(player.hand.isEmpty() && player.table.isEmpty())
        }
        if (state.winner == null) {
            val rules = GameRules(FixedChance())
            for (player in state.players.indices) {
                val usable = rules.legalActions(state, player).mapNotNull { (it as? Action.Play)?.card ?: (it as? Action.Choose)?.card }
                val refused = rules.refusals(state, player).keys
                val isAsked = state.questions.single().player == player
                // A card is either usable or says why not.
                assertEquals(if (isAsked) state.players[player].hand.toSet() - usable.toSet() else emptySet<Card>(), refused)
            }
            val question = state.questions.single()
            assertNotNull(state.alive.find { it == question.player })
            val losing = state.alive.filter { state.players[it].lives < 1 }
            assertEquals(listOfNotNull((question as? Question.SaveLife)?.player), losing)
        } else {
            assertEquals(emptyList<Question>(), state.questions)
        }
    }
}

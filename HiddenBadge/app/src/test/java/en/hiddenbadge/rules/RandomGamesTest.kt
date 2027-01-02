package en.hiddenbadge.rules

import java.util.concurrent.ConcurrentHashMap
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

    /** Games do not depend on each other, so they are played at the same time. */
    private fun forGames(count: Int, play: (players: Int, seed: Int) -> Unit) {
        val games = PLAYER_COUNTS.flatMap { players -> (1..count).map { players to it } }
        games.parallelStream().forEach { (players, seed) -> play(players, seed) }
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
                val asked = state.questions.single().player
                // Scrap Hattie may act out of turn.
                val other = state.alive.find { it != asked && rules.legalActions(state, it).isNotEmpty() }
                val player = if (other != null && random.nextInt(10) == 0) other else asked
                rules.act(state, player, state.numberFor(player), rules.legalActions(state, player).random(random))
            }
            onStep(rules, outcome, random)
        }
        return outcome.state
    }

    @Test
    fun `thousands of games end and always have 80 cards`() {
        val winners = ConcurrentHashMap<Side, Int>()
        forGames(GAMES) { players, seed ->
            val end = playGame(players, seed, mayLeave = false) { _, outcome, _ -> assertValid(outcome.state) }
            assertEquals(emptyList<Step>(), end.agenda)
            winners.merge(end.winner!!, 1, Int::plus)
        }
        assertEquals("Every side wins sometimes", Side.entries.toSet(), winners.keys.toSet())
    }

    @Test
    fun `games with players who leave end too`() {
        forGames(GAMES) { players, seed ->
            playGame(players, seed, mayLeave = true) { _, outcome, _ -> assertValid(outcome.state) }
        }
    }

    @Test
    fun `every state survives saving`() {
        forGames(50) { players, seed ->
            playGame(players, seed, mayLeave = seed % 2 == 0) { _, outcome, _ ->
                val loaded = SavedGame.decode(SavedGame.encode(outcome.state))
                assertEquals(outcome.state.takeIf { it.winner == null }, loaded)
            }
        }
    }

    /** Whatever a player cannot know is changed at random. If a view changed with it, it would leak. */
    @Test
    fun `views do not depend on anything secret`() {
        forGames(50) { players, seed ->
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
    fun `every event has the state right after it`() {
        forGames(50) { players, seed ->
            var before: GameState? = null
            playGame(players, seed, mayLeave = seed % 2 == 0) { _, outcome, _ ->
                assertEquals(outcome.events.size, outcome.states.size)
                var last = before
                outcome.events.zip(outcome.states) { event, state ->
                    val old = last ?: state
                    fun hand(of: GameState, player: Int) = of.players[player].hand.size
                    when (event) {
                        is GameEvent.LivesLost ->
                            assertTrue("$event", last == null || state.players[event.player].lives < old.players[event.player].lives)
                        is GameEvent.LifeGained ->
                            assertTrue("$event", last == null || state.players[event.player].lives > old.players[event.player].lives)
                        is GameEvent.WentOut -> assertTrue("$event", state.players[event.player].isOut)
                        is GameEvent.Drew ->
                            assertTrue("$event", last == null || event.count == 0 || hand(state, event.player) > hand(old, event.player))
                        else -> Unit
                    }
                    last = state
                }
                before = outcome.state
            }
        }
    }

    @Test
    fun `events show foreign cards only when they are face up`() {
        forGames(50) { players, seed ->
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
                        is GameEvent.Stolen -> {
                            if (before!!.questions.single() is Question.DrawFirst) seen += who(event.by)
                            val isRevenge = outcome.events.take(index).any { it is GameEvent.LivesLost && it.player == event.by }
                            if (isRevenge) seen += who(event.by)
                        }
                        is GameEvent.Drew -> {
                            if (before?.questions?.single() is Question.PutBack) seen += who(event.player)
                            if (event.count == 1 && who(event.player) == Character.MAYOR_BELLAMY) seen += who(event.player)
                        }
                        is GameEvent.Played -> {
                            val old = before!!.players[event.player]
                            val isFire = event.card.kind == CardKind.FIRE
                            if (event.card.kind == CardKind.DODGE) seen += who(event.player)
                            if (isFire && before!!.firesPlayed > 0 && !old.has(CardKind.TWIN_PISTOLS)) seen += who(event.player)
                        }
                        is GameEvent.Patched -> seen += who(event.player)
                        is GameEvent.Revealed -> seen += who(event.player)
                        is GameEvent.TurnedUp -> seen += who(event.player)
                        is GameEvent.TookDiscard -> seen += who(event.player)
                        else -> Unit
                    }
                }
                val shot = state.questions.singleOrNull() as? Question.DodgeShot
                if (shot?.dodges == 2) seen += who(shot.by)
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
                val isShot = state.questions.single() is Question.DodgeShot
                val usable = rules.legalActions(state, player).flatMap {
                    when (it) {
                        is Action.Play -> listOf(it.card)
                        is Action.Choose -> listOf(it.card)
                        // Trading cards for a life does not count.
                        is Action.ChooseTwo -> if (isShot) listOf(it.first, it.second) else emptyList()
                        else -> emptyList()
                    }
                }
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

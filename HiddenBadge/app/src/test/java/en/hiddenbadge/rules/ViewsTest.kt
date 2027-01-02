package en.hiddenbadge.rules

import en.hiddenbadge.rules.CardKind.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewsTest {
    @Test
    fun `public view shows the table`() {
        val game = TestGame(
            TestPlayer(listOf(FIRE, COLA), listOf(LONG_REVOLVER), lives = 3),
            TestPlayer(table = listOf(SKITTISH_HORSE)), hand(DODGE), TestPlayer(isOut = true),
            deckSize = 30,
        )
        val view = game.state.publicView()
        assertEquals(listOf(Role.MARSHAL, null, null, Role.DRIFTER, null), view.players.map { it.role })
        assertEquals(listOf(2, 0, 1, 0, 0), view.players.map { it.handCount })
        assertEquals(listOf(null, 2, 2, null, 1), view.players.map { it.distance })
        assertEquals(listOf(3, 4, 4, 0, 4), view.players.map { it.lives })
        assertEquals(2, view.players[0].reach)
        assertEquals(30, view.deckCount)
        assertEquals(game.state.discard.size, view.discardCount)
        assertEquals(game.state.discard.last(), view.discardTop)
        assertEquals(listOf(0), view.waitingFor)
        assertNull(view.inPlay)
        assertNull(view.winner)
        assertEquals(emptyList<Int>(), view.winners)
    }

    @Test
    fun `private view has the own hand, role and choices`() {
        val game = TestGame(hand(FIRE), hand(DODGE))
        val mine = game.rules.playerView(game.state, 0)
        assertEquals(game.state.players[0].hand, mine.hand)
        assertEquals(Role.MARSHAL, mine.role)
        assertEquals(game.actions(0), mine.actions)
        assertEquals(game.state.questionNumber, mine.questionNumber)
        assertEquals(listOf(null, 1, 2, 2, 1), mine.distances)

        val other = game.rules.playerView(game.state, 1)
        assertEquals(Role.BANDIT, other.role)
        assertNull(other.question)
        assertNull(other.questionNumber)
        assertEquals(emptyList<Action>(), other.actions)
    }

    @Test
    fun `the card in play is known from the state alone`() {
        fun inPlay(game: TestGame) = game.state.publicView().inPlay
        assertEquals(CardInPlay(FIRE, 0, 1), inPlay(TestGame(hand(FIRE)).play(FIRE, 1)))
        assertEquals(CardInPlay(CROSSFIRE, 0, 1), inPlay(TestGame(hand(CROSSFIRE)).play(CROSSFIRE)))
        assertEquals(CardInPlay(AMBUSH, 0, 1), inPlay(TestGame(hand(AMBUSH)).play(AMBUSH)))
        assertEquals(CardInPlay(MARKET_DAY, 0, null), inPlay(TestGame(hand(MARKET_DAY)).play(MARKET_DAY)))
        val duel = TestGame(hand(DUEL), hand(FIRE)).play(DUEL, 1)
        assertEquals(CardInPlay(DUEL, 0, 1), inPlay(duel))
        assertEquals(CardInPlay(DUEL, 0, 1), inPlay(duel.choose(FIRE)))
    }

    @Test
    fun `everybody is asked and others cannot tell who has the right card`() {
        fun assertSame(attack: CardKind, answer: CardKind, lives: Int = 4, prepare: (TestGame) -> Unit) {
            val views = listOf(answer, SUPPLY_CRATE).map { card ->
                // Somebody else holds the other card, so that the piles look the same.
                val game = TestGame(hand(attack), TestPlayer(listOf(card), lives = lives)).also(prepare)
                assertEquals(1, game.waitingFor)
                assertEquals(card == answer, game.actions().any { it is Action.Choose })
                assertTrue(Action.Pass in game.actions())
                val seen = game.events.map { it.visibleTo(0) }
                Triple(game.state.publicView(), game.rules.playerView(game.state, 0), seen)
            }
            assertEquals(views[0], views[1])
        }
        assertSame(FIRE, DODGE) { it.play(FIRE, 1) }
        assertSame(CROSSFIRE, DODGE) { it.play(CROSSFIRE) }
        assertSame(AMBUSH, FIRE) { it.play(AMBUSH) }
        assertSame(DUEL, FIRE) { it.play(DUEL, 1) }
        assertSame(FIRE, COLA, lives = 1) { it.play(FIRE, 1).pass() }
    }

    @Test
    fun `even an empty hand is asked`() {
        val game = TestGame(hand(FIRE), TestPlayer(lives = 1)).play(FIRE, 1)
        assertEquals(Question.DodgeShot(1, 0, FIRE), game.question)
        game.pass()
        assertEquals(Question.SaveLife(1, 0), game.question)
        assertEquals(1, game.rules.playerView(game.state, 1).missingLives)
        assertEquals(0, game.state.publicView().players[1].lives)
    }

    @Test
    fun `drawn cards are seen only by who drew them`() {
        val game = TestGame(hand(SUPPLY_CRATE)).play(SUPPLY_CRATE)
        val drew = game.events.filterIsInstance<GameEvent.Drew>().single()
        assertEquals(game.state.players[0].hand, drew.cards)
        assertEquals(drew, drew.visibleTo(0))
        for (viewer in listOf(null, 1, 2, 3, 4)) assertEquals(GameEvent.Drew(0, 2, null), drew.visibleTo(viewer))
    }

    @Test
    fun `a card taken from a hand is seen only by both players`() {
        val game = TestGame(hand(PICKPOCKET, PICKPOCKET), TestPlayer(listOf(COLA), listOf(SPYGLASS)))
        fun stolen() = game.events.filterIsInstance<GameEvent.Stolen>().single()
        val secret = game.play(PICKPOCKET, 1).let { stolen() }
        assertEquals(COLA, secret.card?.kind)
        for (viewer in listOf(0, 1)) assertEquals(secret, secret.visibleTo(viewer))
        for (viewer in listOf(null, 2, 3, 4)) assertEquals(secret.copy(card = null), secret.visibleTo(viewer))

        val open = game.play(PICKPOCKET, 1, SPYGLASS).let { stolen() }
        for (viewer in listOf(null, 0, 1, 2)) assertEquals("It lay on the table", open, open.visibleTo(viewer))
    }

    @Test
    fun `a role is public once its player is out`() {
        val game = TestGame()
        assertNull(game.state.publicView().players[1].role)
        game.leave(1)
        assertEquals(Role.BANDIT, game.state.publicView().players[1].role)
    }

    @Test
    fun `all roles are public after the end, but hands are not`() {
        val game = TestGame(hand(FIRE), hand(DODGE))
        assertEquals(listOf(Role.MARSHAL, null, null, null, null), game.state.publicView().players.map { it.role })
        game.leave(0)
        assertEquals(Side.BANDITS, game.state.winner)
        assertEquals(FIVE_ROLES, game.state.publicView().players.map { it.role })
        val dodge = game.state.players[1].hand.single().toString()
        assertFalse(dodge in "${game.state.publicView()} ${game.rules.playerView(game.state, 2)}")
    }

    @Test
    fun `no view contains foreign cards`() {
        val game = TestGame(hand(FIRE, COLA), hand(DODGE, DUEL), hand(AMBUSH), TestPlayer(table = listOf(SPYGLASS)))
        val open = game.state.players.flatMap { it.table } + listOfNotNull(game.state.discard.lastOrNull())
        for (viewer in 0..4) {
            val text = "${game.state.publicView()} ${game.rules.playerView(game.state, viewer)}"
            for (card in ALL_CARDS - open.toSet() - game.state.players[viewer].hand.toSet()) {
                assertFalse(card.toString() in text)
            }
        }
    }
}

package en.hiddenbadge.rules

import en.hiddenbadge.rules.CardKind.*
import en.hiddenbadge.rules.Character.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seats: 0 Marshal on turn, 1 Bandit, 2 Ranger, 3 Drifter, 4 Bandit. */
class CharacterTest {
    private fun player(
        character: Character,
        vararg hand: CardKind,
        table: List<CardKind> = emptyList(),
        lives: Int = 4,
    ) = TestPlayer(hand.asList(), table, lives, character = character)

    private val nobody = TestPlayer()

    // Always on

    @Test
    fun `Quinn plays any number of fire cards`() {
        val game = TestGame(player(QUICKDRAW_QUINN, FIRE, FIRE, FIRE))
        repeat(3) { game.play(FIRE, 1).pass() }
        assertEquals(1, game.lives(1))
    }

    @Test
    fun `Sorrel is farther and Finn sees closer, both add up with equipment`() {
        fun distance(from: TestPlayer, to: TestPlayer) = TestGame(from, nobody, to).state.distance(0, 2)
        assertEquals(2, distance(nobody, nobody))
        assertEquals(3, distance(nobody, player(SHADOW_SORREL)))
        assertEquals(4, distance(nobody, player(SHADOW_SORREL, table = listOf(SKITTISH_HORSE))))
        assertEquals(1, distance(player(FARSIGHT_FINN), nobody))
        assertEquals(2, distance(player(FARSIGHT_FINN), player(SHADOW_SORREL)))
        assertEquals(2, distance(player(FARSIGHT_FINN, table = listOf(SPYGLASS)), player(SHADOW_SORREL, table = listOf(SKITTISH_HORSE))))
        assertEquals("Only others see Sorrel farther", 2, distance(player(SHADOW_SORREL), nobody))
        assertEquals("Never below 1", 1, TestGame(player(FARSIGHT_FINN)).state.distance(0, 1))
    }

    @Test
    fun `Tilly has a trough that adds up with a real one`() {
        fun shoot(target: TestPlayer, vararg top: Card) =
            TestGame(hand(FIRE), target, top = top.asList()).play(FIRE, 1)
        assertEquals("Hearts dodge", 0, shoot(player(TILLY_TUBBS), HEARTS).waitingFor)
        assertEquals(Question.DodgeShot(1, 0, FIRE), shoot(player(TILLY_TUBBS), CLUBS).question)

        val both = player(TILLY_TUBBS, DODGE, table = listOf(WATER_TROUGH))
        val second = shoot(both, CLUBS, HEARTS)
        assertEquals(0, second.waitingFor)
        assertEquals(2, second.events.count { it is GameEvent.Flipped })
        assertEquals("The second flip is not needed", 1, shoot(both, HEARTS, CLUBS).events.count { it is GameEvent.Flipped })
        val neither = shoot(both, CLUBS, EXPLOSION)
        assertEquals(1, neither.waitingFor)
        assertEquals(4, neither.choose(DODGE).lives(1))
    }

    @Test
    fun `the trough of Tilly does not help in an Ambush and cannot be taken`() {
        val ambush = TestGame(hand(AMBUSH), player(TILLY_TUBBS), top = listOf(HEARTS)).play(AMBUSH)
        assertEquals(Question.AnswerAmbush(1, 0), ambush.question)
        assertEquals(emptyList<Action.Play>(), TestGame(hand(SABOTAGE), player(TILLY_TUBBS)).plays(SABOTAGE))
    }

    // Lost lives

    @Test
    fun `Ezra draws a card for each life he loses`() {
        val shot = TestGame(hand(FIRE), player(OLD_EZRA)).play(FIRE, 1)
        assertEquals("Not before the life is lost", 0, shot.handOf(1).size)
        assertEquals(1, shot.pass().handOf(1).size)

        val bomb = TestGame(nobody, player(OLD_EZRA, table = listOf(BOMB)), top = listOf(EXPLOSION)).pass()
        assertEquals(1, bomb.lives(1))
        assertEquals("3 for the bomb and 2 for the turn", 5, bomb.handOf(1).size)
    }

    @Test
    fun `Ezra draws only after he has saved himself`() {
        val ezra = player(OLD_EZRA, COLA, COLA, table = listOf(BOMB), lives = 2)
        val game = TestGame(nobody, ezra, top = listOf(EXPLOSION)).pass()
        assertEquals(Question.SaveLife(1, null, lost = 3), game.question)
        game.choose(COLA)
        assertEquals("Not saved yet", listOf(COLA), game.handOf(1))
        game.choose(COLA)
        assertEquals(1, game.lives(1))
        assertEquals("3 for the bomb and 2 for the turn", 5, game.handOf(1).size)

        val lost = TestGame(hand(FIRE), player(OLD_EZRA, lives = 1)).play(FIRE, 1).pass().pass()
        assertTrue(lost.isOut(1))
        assertEquals(0, lost.handOf(1).size)
    }

    // Empty hand

    @Test
    fun `Bellamy draws when his hand is empty`() {
        val game = TestGame(player(MAYOR_BELLAMY, SPYGLASS)).play(SPYGLASS)
        assertEquals(1, game.handOf(0).size)
        val stolen = TestGame(hand(PICKPOCKET), player(MAYOR_BELLAMY, DODGE)).play(PICKPOCKET, 1)
        assertEquals(listOf(DODGE), stolen.handOf(0))
        assertEquals("Also in turns of others", 1, stolen.handOf(1).size)
    }

    @Test
    fun `Bellamy waits until the card being played is finished`() {
        val shot = TestGame(player(MAYOR_BELLAMY, FIRE), top = listOf(HEARTS)).play(FIRE, 1)
        assertEquals(0, shot.handOf(0).size)
        assertEquals(1, shot.pass().handOf(0).size)

        val duel = TestGame(hand(DUEL, FIRE), player(MAYOR_BELLAMY, FIRE)).play(DUEL, 1).choose(FIRE)
        assertEquals(0, duel.handOf(1).size)
        duel.choose(FIRE)
        assertEquals("It is his move again with nothing in the hand", listOf<Action>(Action.Pass), duel.actions())
        assertEquals(1, duel.pass().handOf(1).size)

        val crate = TestGame(player(MAYOR_BELLAMY, SUPPLY_CRATE)).play(SUPPLY_CRATE)
        assertEquals("The hand is not empty any more", 2, crate.handOf(0).size)
    }

    @Test
    fun `Bellamy stays empty when there are no cards`() {
        val cards = ALL_CARDS.size - 1
        val others = TestGame(player(MAYOR_BELLAMY, SPYGLASS), freeAll = true).play(SPYGLASS).state
        assertEquals(cards - 1, others.deck.size + others.discard.size)
        val empty = others.copy(
            deck = emptyList(),
            discard = emptyList(),
            players = others.players.mapIndexed { seat, it ->
                when (seat) {
                    0 -> it.copy(hand = emptyList())
                    1 -> it.copy(hand = others.deck + others.discard + others.players[0].hand)
                    else -> it
                }
            },
        )
        val outcome = GameRules(FixedChance()).act(empty, 0, empty.questionNumber, Action.Pass)
        assertEquals(0, outcome.state.players[0].hand.size)
    }

    // First draw

    @Test
    fun `Marigold may take the first card from any hand`() {
        val game = TestGame(nobody, player(DOC_MARIGOLD), nobody, hand(DODGE), top = listOf(HEARTS, CLUBS)).pass()
        assertEquals(Question.DrawFirst(1), game.question)
        assertEquals("Only from those who have cards", listOf(Action.DrawFrom(3), Action.Pass), game.actions())
        game.act(Action.DrawFrom(3))
        assertEquals(listOf(DODGE, HEARTS.kind), game.handOf(1))
        assertEquals(0, game.handOf(3).size)
        assertEquals(Question.PlayCards(1), game.question)
        val stolen = game.events.filterIsInstance<GameEvent.Stolen>().single()
        assertNull(stolen.visibleTo(null).let { it as GameEvent.Stolen }.card)
    }

    @Test
    fun `Marigold may draw both cards from the deck`() {
        val game = TestGame(nobody, player(DOC_MARIGOLD), hand(DODGE), top = listOf(HEARTS, CLUBS)).pass().pass()
        assertEquals(listOf(HEARTS, CLUBS), game.state.players[1].hand)
        assertEquals(listOf(DODGE), game.handOf(2))
    }

    @Test
    fun `Marigold is not asked when nobody has cards, nor without a turn`() {
        val game = TestGame(nobody, player(DOC_MARIGOLD)).pass()
        assertEquals(Question.PlayCards(1), game.question)
        assertEquals(2, game.handOf(1).size)
        val cuffed = TestGame(nobody, player(DOC_MARIGOLD, table = listOf(HANDCUFFS)), hand(DODGE), top = listOf(CLUBS)).pass()
        assertEquals(2, cuffed.waitingFor)
    }

    @Test
    fun `Penny keeps two of three cards and puts one back on top`() {
        val game = TestGame(nobody, player(PENNY_LEDGER), top = listOf(HEARTS, CLUBS, EXPLOSION)).pass()
        val deck = game.state.publicView().deckCount
        assertEquals(Question.PutBack(1), game.question)
        assertEquals(listOf(HEARTS, CLUBS, EXPLOSION).map(Action::Choose), game.actions())
        game.assertRefused(Action.Pass)
        game.act(Action.Choose(CLUBS))
        assertEquals(listOf(HEARTS, EXPLOSION), game.state.players[1].hand)
        assertEquals(CLUBS, game.state.deck.first())
        assertEquals(emptyList<Card>(), game.state.peeked)
        assertEquals(deck - 2, game.state.publicView().deckCount)
    }

    @Test
    fun `only Penny sees the three cards`() {
        val game = TestGame(nobody, player(PENNY_LEDGER), top = listOf(HEARTS, CLUBS, EXPLOSION)).pass()
        for (seat in 0..4) {
            val view = game.rules.playerView(game.state, seat)
            assertEquals(if (seat == 1) listOf(HEARTS, CLUBS, EXPLOSION) else emptyList(), view.peeked)
        }
        game.act(Action.Choose(CLUBS))
        val drew = game.events.filterIsInstance<GameEvent.Drew>().single()
        assertEquals(GameEvent.Drew(1, 2, null), drew.visibleTo(0))
    }

    @Test
    fun `cards go back to the deck when Penny leaves while looking at them`() {
        val game = TestGame(nobody, player(PENNY_LEDGER), top = listOf(HEARTS, CLUBS, EXPLOSION)).pass()
        game.leave(1)
        assertEquals(emptyList<Card>(), game.state.peeked)
        assertEquals("The next one has drawn two of them", listOf(HEARTS, CLUBS), game.state.players[2].hand)
        assertEquals(EXPLOSION, game.state.deck.first())
    }

    // Being out

    @Test
    fun `Crow gets the cards of everybody who is out, before the reward`() {
        val victim = TestPlayer(listOf(DODGE, AMBUSH), listOf(SPYGLASS), lives = 1)
        val game = TestGame(player(CROW_ABERNATHY, FIRE), victim).play(FIRE, 1).pass().pass()
        assertTrue(game.isOut(1))
        assertEquals(listOf(DODGE, AMBUSH, SPYGLASS), game.handOf(0).take(3))
        assertEquals("And 3 for a Bandit", 6, game.handOf(0).size)
        val collected = game.events.filterIsInstance<GameEvent.Collected>().single()
        for (viewer in listOf(null, 2, 3, 4)) assertEquals(GameEvent.Collected(0, 1, 3, null), collected.visibleTo(viewer))
        assertEquals(collected, collected.visibleTo(0))
        assertEquals(collected, collected.visibleTo(1))

        val left = TestGame(nobody, hand(DODGE), player(CROW_ABERNATHY)).leave(1)
        assertEquals("Also when somebody has to leave", listOf(DODGE), left.handOf(2))
    }

    @Test
    fun `a Marshal Crow who puts a Ranger out loses the collected cards too`() {
        val ranger = TestPlayer(listOf(DODGE), lives = 1)
        val game = TestGame(
            player(CROW_ABERNATHY, FIRE, COLA, table = listOf(LONG_REVOLVER)), nobody, ranger,
        ).play(FIRE, 2).pass().pass()
        assertEquals(0, game.handOf(0).size + game.tableOf(0).size)
        assertTrue(game.state.discard.any { it.kind == DODGE })
    }

    @Test
    fun `cards of Crow are discarded when he is out himself`() {
        val game = TestGame(nobody, player(CROW_ABERNATHY, DODGE)).leave(1)
        assertFalse(game.events.any { it is GameEvent.Collected })
        assertEquals(DODGE, game.state.discard.last().kind)
    }
}

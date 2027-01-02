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

    // Callahan

    @Test
    fun `Callahan may take the top discard first`() {
        fun game() = TestGame(hand(SPYGLASS, COLA), player(GRIT_CALLAHAN), top = listOf(HEARTS, CLUBS)).play(COLA).pass()
        val game = game()
        assertEquals(Question.DrawFirst(1), game.question)
        assertEquals(listOf(Action.Choose(game.state.discard.last()), Action.Pass), game.actions())
        game.choose(COLA)
        assertEquals(listOf(COLA, HEARTS.kind), game.handOf(1))
        assertEquals(0, game.state.discard.size)
        assertTrue(game.events.any { it is GameEvent.TookDiscard && it.visibleTo(null) == it })
        assertEquals(listOf(HEARTS, CLUBS), game().pass().state.players[1].hand)
        assertEquals("Not asked without a discard", Question.PlayCards(1), TestGame(nobody, player(GRIT_CALLAHAN)).pass().question)
    }

    // Vesper

    @Test
    fun `Vesper shows the second card and gets one more for a red one`() {
        val red = TestGame(nobody, player(MADAME_VESPER), top = listOf(CLUBS, HEARTS, EXPLOSION)).pass()
        assertEquals(listOf(CLUBS, HEARTS, EXPLOSION), red.state.players[1].hand)
        val public = red.events.map { it.visibleTo(null) }
        assertEquals(listOf(GameEvent.Revealed(1, HEARTS)), public.filterIsInstance<GameEvent.Revealed>())
        assertTrue("The others are not shown", public.filterIsInstance<GameEvent.Drew>().all { it.cards == null })
        val black = TestGame(nobody, player(MADAME_VESPER), top = listOf(HEARTS, CLUBS)).pass()
        assertEquals(listOf(HEARTS, CLUBS), black.state.players[1].hand)
        val crate = TestGame(player(MADAME_VESPER, SUPPLY_CRATE), top = listOf(CLUBS, HEARTS)).play(SUPPLY_CRATE)
        assertEquals("Only when drawing for the turn", 2, crate.handOf(0).size)
    }

    // Dale

    @Test
    fun `Dale shoots with a Dodge and dodges with a Fire card`() {
        val dale = TestGame(player(DUCKING_DALE, DODGE, DODGE, FIRE)).play(DODGE, 1)
        assertEquals(Question.DodgeShot(1, 0, FIRE), dale.question)
        dale.pass()
        assertEquals(3, dale.lives(1))
        assertEquals("It was the one Fire card", listOf<Action>(Action.Pass), dale.actions())
        assertEquals(setOf(Refusal.ALREADY_FIRED), dale.rules.refusals(dale.state, 0).values.toSet())

        assertEquals(4, TestGame(hand(FIRE), player(DUCKING_DALE, FIRE)).play(FIRE, 1).choose(FIRE).lives(1))
        assertEquals(4, TestGame(hand(AMBUSH), player(DUCKING_DALE, DODGE)).play(AMBUSH).choose(DODGE).lives(1))
        val duel = TestGame(hand(DUEL), player(DUCKING_DALE, DODGE)).play(DUEL, 1).choose(DODGE)
        assertEquals(0, duel.waitingFor)
    }

    @Test
    fun `nobody can tell from a question what Dale has`() {
        val views = listOf(FIRE, COLA).map { TestGame(hand(FIRE), player(DUCKING_DALE, it)).play(FIRE, 1) }
        assertEquals(views[0].state.publicView(), views[1].state.publicView())
        assertEquals(listOf(2, 1), views.map { it.actions().size })
    }

    // Greta

    @Test
    fun `it takes two Dodges to stop a Fire card of Greta`() {
        val greta = player(IRON_GRETA, FIRE, CROSSFIRE, DUEL)
        val both = TestGame(greta, hand(DODGE, DODGE)).play(FIRE, 1)
        assertEquals(Question.DodgeShot(1, 0, FIRE, dodges = 2), both.question)
        assertEquals(2, both.actions().size)
        both.act(both.actions().first())
        assertEquals(4, both.lives(1))
        assertEquals(0, both.handOf(1).size)

        val one = TestGame(greta, hand(DODGE)).play(FIRE, 1)
        assertEquals(listOf<Action>(Action.Pass), one.actions())
        assertEquals(setOf(Refusal.NEEDS_TWO), one.rules.refusals(one.state, 1).values.toSet())
        one.pass()
        assertEquals("It stays in the hand", listOf(DODGE), one.handOf(1))
        assertEquals("Only Fire cards", Question.DodgeShot(1, 0, CROSSFIRE), TestGame(greta).play(CROSSFIRE).question)
    }

    @Test
    fun `a trough counts as one Dodge against Greta`() {
        fun shoot(target: TestPlayer, vararg top: Card) =
            TestGame(player(IRON_GRETA, FIRE), target, top = top.asList()).play(FIRE, 1)
        val trough = TestPlayer(listOf(DODGE), listOf(WATER_TROUGH))
        assertEquals(Question.DodgeShot(1, 0, FIRE, dodges = 1), shoot(trough, HEARTS).question)
        assertEquals(4, shoot(trough, HEARTS).choose(DODGE).lives(1))
        assertEquals(Question.DodgeShot(1, 0, FIRE, dodges = 2), shoot(trough, CLUBS).question)
        val tilly = player(TILLY_TUBBS, table = listOf(WATER_TROUGH))
        val second = card("H 9 FIRE")
        assertEquals("Two troughs stop it alone", 0, shoot(tilly, HEARTS, second).waitingFor)
        assertEquals(Question.DodgeShot(1, 0, FIRE, dodges = 1), shoot(tilly, CLUBS, HEARTS).question)
    }

    // Avery

    @Test
    fun `Avery takes a card from whoever hurts him`() {
        val shot = TestGame(hand(FIRE, COLA), player(THORN_AVERY, lives = 3)).play(FIRE, 1).pass()
        assertEquals(listOf(COLA), shot.handOf(1))
        assertEquals(0, shot.handOf(0).size)
        assertNull((shot.events.first { it is GameEvent.Stolen }.visibleTo(2) as GameEvent.Stolen).card)
        assertEquals("There may be none", 0, TestGame(hand(FIRE), player(THORN_AVERY)).play(FIRE, 1).pass().handOf(1).size)
        assertEquals(listOf(COLA), TestGame(hand(DUEL, COLA), player(THORN_AVERY)).play(DUEL, 1).pass().handOf(1))

        val own = TestGame(player(THORN_AVERY, DUEL), hand(FIRE, COLA)).play(DUEL, 1).choose(FIRE).pass()
        assertEquals("Not in his own Duel", 0, own.handOf(0).size)
        val bomb = TestGame(hand(COLA), player(THORN_AVERY, table = listOf(BOMB)), top = listOf(EXPLOSION)).pass()
        assertEquals("Nor for the Bomb", listOf(COLA), bomb.handOf(0))
    }

    @Test
    fun `Avery takes the card only when he stays in the game`() {
        fun game() = TestGame(hand(FIRE, SPYGLASS), player(THORN_AVERY, COLA, lives = 1)).play(FIRE, 1).pass()
        assertEquals(listOf(COLA), game().handOf(1))
        assertEquals(listOf(SPYGLASS), game().choose(COLA).handOf(1))
        assertEquals(SPYGLASS, game().pass().handOf(0).first())
        val left = game().leave(0)
        assertEquals("The game is over with the Marshal", Side.BANDITS, left.state.winner)
    }

    // Tobias

    @Test
    fun `Tobias picks one of two flips`() {
        fun shoot(vararg top: Card) =
            TestGame(hand(FIRE), player(TWO_COIN_TOBIAS, table = listOf(WATER_TROUGH)), top = top.asList()).play(FIRE, 1)
        val game = shoot(CLUBS, HEARTS)
        assertEquals(Question.PickFlip(1, WATER_TROUGH, CLUBS, HEARTS), game.question)
        assertEquals("The table still shows the shot", CardInPlay(FIRE, 0, 1), game.state.publicView().inPlay)
        assertEquals(listOf(CLUBS, HEARTS), game.state.discard.takeLast(2))
        assertEquals(0, game.act(Action.Choose(HEARTS)).waitingFor)
        assertEquals(Question.DodgeShot(1, 0, FIRE), shoot(CLUBS, HEARTS).act(Action.Choose(CLUBS)).question)
        assertEquals("Not asked when both are the same", Question.DodgeShot(1, 0, FIRE), shoot(CLUBS, EXPLOSION).question)
    }

    @Test
    fun `Tobias picks for the Bomb and the Handcuffs`() {
        fun turn(equipment: CardKind, vararg top: Card) =
            TestGame(nobody, player(TWO_COIN_TOBIAS, table = listOf(equipment)), top = top.asList()).pass()
        val bomb = turn(BOMB, EXPLOSION, CLUBS).act(Action.Choose(CLUBS))
        assertEquals(listOf(BOMB), bomb.tableOf(2))
        assertEquals(1, turn(BOMB, EXPLOSION, CLUBS).act(Action.Choose(EXPLOSION)).lives(1))
        val free = turn(HANDCUFFS, CLUBS, HEARTS)
        assertEquals(listOf(HANDCUFFS), free.tableOf(1))
        assertEquals(Question.PlayCards(1), free.act(Action.Choose(HEARTS)).question)
        assertEquals(0, free.tableOf(1).size)
        assertEquals(2, turn(HANDCUFFS, CLUBS, HEARTS).act(Action.Choose(CLUBS)).waitingFor)
    }

    @Test
    fun `Tobias with a trough against Greta still needs one Dodge`() {
        val tobias = player(TWO_COIN_TOBIAS, DODGE, table = listOf(WATER_TROUGH))
        val game = TestGame(player(IRON_GRETA, FIRE), tobias, top = listOf(CLUBS, HEARTS)).play(FIRE, 1)
        assertEquals(Question.DodgeShot(1, 0, FIRE, dodges = 1), game.act(Action.Choose(HEARTS)).question)
    }

    // Hattie

    @Test
    fun `Hattie trades two cards for a life in any turn`() {
        val hattie = player(SCRAP_HATTIE, FIRE, FIRE, COLA, lives = 2)
        val own = TestGame(hattie).patch(0)
        assertEquals(3, own.lives(0))
        assertEquals(listOf(COLA), own.handOf(0))
        assertEquals(Question.PlayCards(0), own.question)

        val game = TestGame(hand(DUEL), hattie)
        val number = game.state.questionNumber
        game.patch(1)
        assertEquals(3, game.lives(1))
        assertEquals("The player on turn can still answer", number, game.state.questionNumber)
        game.assertRefused(Action.Pass, player = 1)
        assertEquals(1, game.play(DUEL, 1).waitingFor)
        assertEquals(emptyList<Action>(), TestGame(nobody, player(SCRAP_HATTIE, FIRE, FIRE)).actions(1))
    }

    @Test
    fun `a second tap of Hattie does nothing`() {
        val game = TestGame(nobody, player(SCRAP_HATTIE, FIRE, FIRE, COLA, COLA, lives = 1))
        val old = game.state.numberFor(1)
        game.patch(1)
        assertTrue(game.actions(1).isNotEmpty())
        game.assertRefused(game.actions(1).first(), player = 1, number = old)
    }

    @Test
    fun `the decision changes when Hattie takes a choice away`() {
        val game = TestGame(hand(PICKPOCKET), player(SCRAP_HATTIE, FIRE, FIRE, lives = 2))
        val number = game.state.questionNumber
        val action = game.plays(PICKPOCKET).first { it.target == 1 }
        game.patch(1)
        game.assertRefused(action)
        assertFalse(number == game.state.questionNumber)
    }

    @Test
    fun `Hattie waits until a card is finished`() {
        val hattie = player(SCRAP_HATTIE, COLA, COLA, lives = 2)
        val game = TestGame(hand(CROSSFIRE), hattie).play(CROSSFIRE)
        assertEquals(listOf<Action>(Action.Pass), game.actions(1))
        game.pass()
        assertEquals("Others still answer", emptyList<Action>(), game.actions(1))
        repeat(3) { game.pass() }
        assertEquals(1, game.actions(1).size)
    }

    @Test
    fun `Hattie saves her last life`() {
        val game = TestGame(hand(FIRE), player(SCRAP_HATTIE, FIRE, FIRE, lives = 1)).play(FIRE, 1).pass()
        assertEquals(Question.SaveLife(1, 0), game.question)
        game.patch(1)
        assertEquals(1, game.lives(1))
        assertEquals(0, game.waitingFor)
    }

    @Test
    fun `Hattie can save herself also with two players left`() {
        val out = TestPlayer(isOut = true)
        fun shoot(vararg cards: CardKind) =
            TestGame(hand(FIRE), player(SCRAP_HATTIE, *cards, lives = 1), out, out, out).play(FIRE, 1).pass()
        val game = shoot(COLA, COLA)
        assertEquals("A Cola gives nothing now", 2, game.actions().size)
        assertEquals(1, game.patch(1).lives(1))
        assertEquals("Everybody sees that one card is not enough", Side.LAW, shoot(COLA).state.winner)
    }
}

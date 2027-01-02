package en.hiddenbadge.rules

import en.hiddenbadge.rules.CardKind.*
import en.hiddenbadge.rules.Role.BANDIT
import en.hiddenbadge.rules.Role.DRIFTER
import en.hiddenbadge.rules.Role.MARSHAL
import en.hiddenbadge.rules.Role.RANGER
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seats in most tests: 0 Marshal on turn, 1 Bandit, 2 Ranger, 3 Drifter, 4 Bandit. */
class GameRulesTest {
    private val gone = TestPlayer(isOut = true)

    // Setup

    @Test
    fun `roles match the number of players`() {
        val counts = PLAYER_COUNTS.map { players ->
            val roles = GameRules(RandomChance(Random(1))).newGame(players).state.players.map { it.role }
            listOf(MARSHAL, RANGER, BANDIT, DRIFTER).map { role -> roles.count { it == role } }
        }
        assertEquals(listOf(listOf(1, 0, 2, 1), listOf(1, 1, 2, 1), listOf(1, 1, 3, 1), listOf(1, 2, 3, 1)), counts)
        assertThrows(IllegalArgumentException::class.java) { GameRules(FixedChance()).newGame(3) }
        assertThrows(IllegalArgumentException::class.java) { GameRules(FixedChance()).newGame(8) }
    }

    @Test
    fun `everybody starts with as many cards as lives and the marshal starts`() {
        for (players in PLAYER_COUNTS) {
            val game = GameRules(RandomChance(Random(players))).newGame(players).state
            assertAllCards(game)
            assertEquals(game.marshal, game.current)
            assertEquals(game.marshal, game.questions.single().player)
            for ((seat, player) in game.players.withIndex()) {
                assertEquals(player.character!!.lives + if (seat == game.marshal) 1 else 0, player.lives)
                assertEquals(player.maxLives, player.lives)
                // The Marshal has already drawn two cards, or is asked about it.
                val drawn = if (seat == game.marshal && game.questions.single() is Question.PlayCards) 2 else 0
                assertEquals(player.lives + drawn, player.hand.size)
            }
            assertEquals(players, game.players.map { it.character }.toSet().size)
        }
    }

    @Test
    fun `shuffling decides the whole setup`() {
        fun game(seed: Int) = GameRules(RandomChance(Random(seed))).newGame(6)
        assertEquals(game(5), game(5))
        assertFalse(game(5) == game(6))
    }

    // Turn

    @Test
    fun `turns go clockwise, skip those who are out, and start with two cards`() {
        val game = TestGame(TestPlayer(), gone)
        assertEquals(2, game.pass().waitingFor)
        assertEquals(2, game.handOf(2).size)
        assertEquals(listOf(3, 4, 0), List(3) { game.pass().waitingFor })
    }

    @Test
    fun `cards over the limit are discarded at the end of the turn`() {
        val game = TestGame(TestPlayer(listOf(FIRE, DODGE, COLA, DUEL), lives = 2)).pass()
        assertEquals(Question.DiscardExtra(0), game.question)
        game.assertRefused(Action.Pass)
        assertEquals(4, game.actions().size)
        game.choose(FIRE)
        assertEquals(Question.DiscardExtra(0), game.question)
        game.choose(DODGE)
        assertEquals(1, game.waitingFor)
        assertEquals(listOf(COLA, DUEL), game.handOf(0))
    }

    @Test
    fun `only one fire card in a turn`() {
        val game = TestGame(hand(FIRE, FIRE)).play(FIRE, 1).pass()
        assertEquals(0, game.waitingFor)
        assertEquals(emptyList<Int?>(), game.targets(FIRE))
        repeat(5) { game.pass() }
        assertEquals("A new turn allows it again", listOf<Int?>(1, 4), game.targets(FIRE))
    }

    @Test
    fun `only the player on turn may act, and only with legal actions`() {
        val game = TestGame(hand(FIRE, DODGE), hand(FIRE))
        assertEquals(emptyList<Action>(), game.actions(1))
        game.assertRefused(Action.Pass, player = 1)
        val (fire, dodge) = game.state.players[0].hand
        game.assertRefused(Action.Play(dodge))
        game.assertRefused(Action.Play(fire))
        game.assertRefused(Action.Play(fire, 0))
        game.assertRefused(Action.Play(fire, 2))
        game.assertRefused(Action.Play(fire, 9))
        game.assertRefused(Action.Choose(fire))
        game.assertRefused(Action.Play(game.state.players[1].hand[0], 1))
    }

    @Test
    fun `late and double answers are refused`() {
        val game = TestGame(hand(FIRE, COLA))
        val number = game.state.questionNumber
        game.play(COLA)
        assertEquals(0, game.waitingFor)
        game.assertRefused(Action.Pass, number = number)
        game.assertRefused(Action.Pass, number = number + 2)
    }

    // Distance and equipment

    @Test
    fun `distance is the shorter way without players who are out`() {
        val five = TestGame().state
        assertEquals(listOf(1, 2, 2, 1), (1..4).map { five.distance(0, it) })
        val four = TestGame(TestPlayer(), gone).state
        assertEquals(listOf(1, 2, 1), (2..4).map { four.distance(0, it) })
    }

    @Test
    fun `horse and spyglass change the distance of their owners only`() {
        val horse = TestGame(TestPlayer(), TestPlayer(table = listOf(SKITTISH_HORSE))).state
        assertEquals(2, horse.distance(0, 1))
        assertEquals(1, horse.distance(1, 0))

        val glass = TestGame(TestPlayer(table = listOf(SPYGLASS)), TestPlayer(table = listOf(SKITTISH_HORSE))).state
        assertEquals(1, glass.distance(0, 1))
        assertEquals(1, glass.distance(0, 2))
        assertEquals("Never below 1", 1, glass.distance(0, 4))
        assertEquals(2, glass.distance(2, 0))
    }

    @Test
    fun `weapons say how far fire reaches but do not change the distance`() {
        val roles = Role.forPlayers(7)
        fun targets(vararg table: CardKind) =
            TestGame(TestPlayer(listOf(FIRE, PICKPOCKET), table.asList()), hand(FIRE), hand(FIRE), roles = roles)
                .also { assertEquals(listOf<Int?>(1), it.targets(PICKPOCKET)) }
                .targets(FIRE)
        assertEquals(listOf<Int?>(1, 6), targets())
        assertEquals(listOf<Int?>(1, 6), targets(TWIN_PISTOLS))
        assertEquals(listOf<Int?>(1, 2, 5, 6), targets(LONG_REVOLVER))
        assertEquals(listOf<Int?>(1, 2, 3, 4, 5, 6), targets(SADDLE_RIFLE))
    }

    @Test
    fun `the longest rifles reach over a horse`() {
        fun targets(weapon: CardKind) = TestGame(
            TestPlayer(listOf(FIRE), listOf(weapon)),
            TestPlayer(), TestPlayer(),
            TestPlayer(table = listOf(SKITTISH_HORSE)),
            roles = Role.forPlayers(7),
        ).targets(FIRE)
        assertFalse(3 in targets(SADDLE_RIFLE))
        assertTrue(3 in targets(HUNTING_RIFLE))
        assertTrue(3 in targets(BUFFALO_RIFLE))
    }

    @Test
    fun `a new weapon replaces the old one`() {
        val game = TestGame(hand(LONG_REVOLVER, SADDLE_RIFLE, LONG_REVOLVER, LONG_REVOLVER, SPYGLASS))
        game.play(SPYGLASS).play(LONG_REVOLVER)
        assertEquals(2, game.state.players[0].reach)
        game.play(SADDLE_RIFLE)
        assertEquals(listOf(SPYGLASS, SADDLE_RIFLE), game.tableOf(0))
        assertEquals(LONG_REVOLVER, game.state.discard.last().kind)
        game.play(LONG_REVOLVER).play(LONG_REVOLVER)
        assertEquals(listOf(SPYGLASS, LONG_REVOLVER), game.tableOf(0))
    }

    @Test
    fun `nobody may have two of the same name`() {
        for (kind in listOf(SKITTISH_HORSE, WATER_TROUGH)) {
            val game = TestGame(hand(kind, kind)).play(kind)
            assertEquals(listOf(kind), game.tableOf(0))
            assertEquals(emptyList<Action>(), game.plays(kind))
        }
    }

    @Test
    fun `twin pistols allow any number of fire cards while they are on the table`() {
        val game = TestGame(hand(FIRE, FIRE, FIRE, FIRE, TWIN_PISTOLS, LONG_REVOLVER))
        game.play(FIRE, 1).pass()
        assertEquals(emptyList<Int?>(), game.targets(FIRE))
        game.play(TWIN_PISTOLS).play(FIRE, 1).pass().play(FIRE, 4).pass()
        assertEquals(listOf(2, 3), listOf(1, 4).map(game::lives))
        game.play(LONG_REVOLVER)
        assertEquals(emptyList<Int?>(), game.targets(FIRE))
    }

    // Fire, Dodge and Water Trough

    @Test
    fun `fire takes a life unless dodged`() {
        val game = TestGame(hand(FIRE), hand(DODGE, FIRE)).play(FIRE, 1)
        assertEquals(Question.DodgeShot(1, 0, FIRE), game.question)
        assertEquals(listOf(DODGE), game.actions().filterIsInstance<Action.Choose>().map { it.card.kind })
        game.choose(DODGE)
        assertEquals(4, game.lives(1))
        assertEquals(listOf(FIRE), game.handOf(1))
        assertEquals(0, game.waitingFor)

        val hit = TestGame(hand(FIRE), hand(DODGE)).play(FIRE, 1).pass()
        assertEquals(3, hit.lives(1))
        assertEquals(listOf(DODGE), hit.handOf(1))
    }

    @Test
    fun `hearts on the trough dodge without a question`() {
        val trough = TestPlayer(table = listOf(WATER_TROUGH))
        val game = TestGame(hand(FIRE), trough, top = listOf(HEARTS)).play(FIRE, 1)
        assertEquals(4, game.lives(1))
        assertEquals(0, game.waitingFor)
        assertEquals(HEARTS, game.state.discard.last())
        assertTrue(GameEvent.Flipped(1, WATER_TROUGH, HEARTS, true) in game.events)
    }

    @Test
    fun `a dodge can be played when the trough fails`() {
        val trough = TestPlayer(listOf(DODGE), listOf(WATER_TROUGH))
        val game = TestGame(hand(FIRE), trough, top = listOf(CLUBS)).play(FIRE, 1)
        assertEquals(1, game.waitingFor)
        assertEquals(4, game.choose(DODGE).lives(1))
    }

    // Drawing and lives

    @Test
    fun `cola gives a life up to the maximum`() {
        val game = TestGame(TestPlayer(listOf(COLA, COLA), lives = 4)).play(COLA)
        assertEquals(5, game.lives(0))
        assertEquals("Allowed but does nothing", 5, game.play(COLA).lives(0))
        assertEquals(emptyList<CardKind>(), game.handOf(0))
    }

    @Test
    fun `with two players left cola gives nothing but stew works`() {
        val game = TestGame(
            TestPlayer(listOf(COLA, CAMPFIRE_STEW), lives = 2), TestPlayer(lives = 2), gone, gone, gone,
        ).play(COLA)
        assertEquals(2, game.lives(0))
        game.play(CAMPFIRE_STEW)
        assertEquals(listOf(3, 3), listOf(0, 1).map(game::lives))
    }

    @Test
    fun `stew gives a life to everybody in the game`() {
        val game = TestGame(
            TestPlayer(listOf(CAMPFIRE_STEW), lives = 1), TestPlayer(lives = 3), TestPlayer(lives = 4), gone,
            TestPlayer(lives = 1),
        ).play(CAMPFIRE_STEW)
        assertEquals(listOf(2, 4, 4, 0, 2), (0..4).map(game::lives))
    }

    @Test
    fun `crate draws two cards and gold three`() {
        val game = TestGame(hand(SUPPLY_CRATE, GOLD_SHIPMENT))
        val deck = game.state.deck
        game.play(SUPPLY_CRATE)
        assertEquals(deck.take(2), game.state.players[0].hand.drop(1))
        game.play(GOLD_SHIPMENT)
        assertEquals(deck.take(5), game.state.players[0].hand)
    }

    @Test
    fun `an empty deck is made from the discard pile when a card is needed`() {
        val game = TestGame(hand(SUPPLY_CRATE), deckSize = 1)
        val last = game.state.deck.single()
        val shuffled = (game.state.discard + game.state.players[0].hand).reversed()
        game.play(SUPPLY_CRATE)
        assertEquals(listOf(last, shuffled.first()), game.state.players[0].hand)
        assertEquals(shuffled.drop(1), game.state.deck)
        assertEquals(emptyList<Card>(), game.state.discard)
    }

    @Test
    fun `with both piles empty as many cards as there are are drawn`() {
        val game = gameWithoutCards(GOLD_SHIPMENT)
        game.play(GOLD_SHIPMENT)
        assertEquals("Only the played card was left", listOf(GOLD_SHIPMENT), game.handOf(0))
        assertEquals(0, game.state.deck.size + game.state.discard.size)
    }

    @Test
    fun `a flip without a card fails`() {
        val trough = gameWithoutCards(FIRE, table = listOf(WATER_TROUGH))
        // The played Fire card is the only one left. It is spades, so the trough does not help.
        assertEquals(1, trough.play(FIRE, 1).waitingFor)

        val bomb = gameWithoutCards(table = listOf(BOMB)).pass()
        assertTrue(GameEvent.Flipped(1, BOMB, null, true) in bomb.events)
        assertEquals("The bomb goes on", listOf(BOMB), bomb.tableOf(2))
        assertEquals(1, bomb.waitingFor)

        val handcuffs = gameWithoutCards(table = listOf(HANDCUFFS)).pass()
        assertTrue(GameEvent.Flipped(1, HANDCUFFS, null, false) in handcuffs.events)
        assertEquals("The turn is lost", 2, handcuffs.waitingFor)
    }

    /** Both piles are empty, seat 3 holds all the cards that nobody else has. */
    private fun gameWithoutCards(vararg hand: CardKind, table: List<CardKind> = emptyList()): TestGame {
        val used = hand.asList() + table
        val rest = ALL_CARDS.map { it.kind }.toMutableList().apply { used.forEach(::remove) }
        return TestGame(
            hand(*hand), TestPlayer(table = table), TestPlayer(), TestPlayer(rest),
            freeAll = true,
        )
    }

    // Cards against others

    @Test
    fun `market day gives a card to everybody, starting with the one who played it`() {
        val game = TestGame(hand(MARKET_DAY), TestPlayer(), gone)
        val cards = game.state.deck.take(4)
        game.play(MARKET_DAY)
        assertEquals(cards, game.state.market)
        for ((seat, count) in listOf(0 to 4, 1 to 3, 3 to 2, 4 to 1)) {
            assertEquals(Question.TakeFromMarket(seat), game.question)
            assertEquals("Asked even with one choice", count, game.actions().size)
            game.act(game.actions().last())
        }
        assertEquals(cards.reversed(), listOf(0, 1, 3, 4).map { game.state.players[it].hand.single() })
        assertEquals(Question.PlayCards(0), game.question)
    }

    @Test
    fun `market day with too few cards skips those who have nothing to take`() {
        val game = gameWithoutCards(MARKET_DAY).play(MARKET_DAY)
        assertEquals(listOf(MARKET_DAY), game.state.market.map { it.kind })
        game.choose(MARKET_DAY)
        assertEquals(Question.PlayCards(0), game.question)
    }

    @Test
    fun `pickpocket takes from distance one only`() {
        val game = TestGame(
            TestPlayer(listOf(PICKPOCKET, PICKPOCKET), listOf(SADDLE_RIFLE)),
            TestPlayer(listOf(FIRE, COLA), listOf(SPYGLASS)), hand(FIRE), TestPlayer(), TestPlayer(),
            chance = FixedChance(pick = 1),
        )
        assertEquals("Not from who has nothing, nor too far", listOf<Int?>(1), game.targets(PICKPOCKET))
        game.play(PICKPOCKET, 1)
        assertEquals("Random card from the hand", listOf(PICKPOCKET, COLA), game.handOf(0))
        game.play(PICKPOCKET, 1, SPYGLASS)
        assertEquals(listOf(COLA, SPYGLASS), game.handOf(0))
        assertEquals(listOf(FIRE), game.handOf(1))
        assertEquals(emptyList<CardKind>(), game.tableOf(1))
    }

    @Test
    fun `sabotage discards a card of anybody`() {
        val game = TestGame(
            TestPlayer(listOf(SABOTAGE, SABOTAGE), listOf(SPYGLASS)), TestPlayer(),
            TestPlayer(listOf(FIRE, COLA), listOf(BOMB)), gone, TestPlayer(table = listOf(HANDCUFFS)),
        )
        assertEquals("Not oneself, nor who has nothing", listOf<Int?>(2, 4), game.targets(SABOTAGE))
        assertEquals("No choice of cards in the hand", 2, game.plays(SABOTAGE).count { it.target == 2 && it.loot == null })
        game.play(SABOTAGE, 2)
        assertEquals(listOf(COLA), game.handOf(2))
        assertEquals(FIRE, game.state.discard.last().kind)
        game.play(SABOTAGE, 2, BOMB)
        assertEquals(emptyList<CardKind>(), game.tableOf(2))
        assertEquals(BOMB, game.state.discard.last().kind)
    }

    @Test
    fun `crossfire is dodged one after another`() {
        val game = TestGame(
            hand(CROSSFIRE, FIRE), hand(DODGE), gone, TestPlayer(table = listOf(WATER_TROUGH)), TestPlayer(),
            top = listOf(HEARTS),
        ).play(CROSSFIRE)
        assertEquals(Question.DodgeShot(1, 0, CROSSFIRE), game.question)
        game.choose(DODGE)
        assertEquals("The trough of 3 helped", 4, game.waitingFor)
        game.pass()
        assertEquals(listOf(4, 4, 3), listOf(1, 3, 4).map(game::lives))
        assertEquals("Not a Fire card", listOf<Int?>(1, 4), game.targets(FIRE))
    }

    @Test
    fun `ambush needs fire, dodges and the trough do nothing`() {
        val game = TestGame(
            hand(AMBUSH, FIRE), TestPlayer(listOf(DODGE, FIRE), listOf(WATER_TROUGH)), hand(DODGE),
            top = listOf(HEARTS),
        ).play(AMBUSH)
        assertEquals(Question.AnswerAmbush(1, 0), game.question)
        assertEquals(listOf(FIRE), game.actions().filterIsInstance<Action.Choose>().map { it.card.kind })
        game.choose(FIRE)
        assertEquals(listOf<Action>(Action.Pass), game.actions())
        game.pass().pass().pass()
        assertEquals(listOf(5 - 1, 4, 3, 3, 3), (0..4).map(game::lives))
        assertEquals(HEARTS, game.state.deck.first())
        assertEquals(listOf<Int?>(1, 4), game.targets(FIRE))
    }

    @Test
    fun `duel goes back and forth until somebody stops`() {
        val game = TestGame(hand(DUEL, FIRE, FIRE), TestPlayer(), TestPlayer(listOf(FIRE, FIRE, DODGE), listOf(WATER_TROUGH)))
        assertEquals("Any distance", listOf<Int?>(1, 2, 3, 4), game.targets(DUEL))
        game.play(DUEL, 2)
        assertEquals(2, game.waitingFor)
        game.choose(FIRE)
        assertEquals(0, game.waitingFor)
        game.choose(FIRE).choose(FIRE).choose(FIRE)
        assertEquals(listOf<Action>(Action.Pass), game.actions())
        game.pass()
        assertEquals(listOf(4, 3), listOf(0, 2).map(game::lives))
        assertEquals(0, game.waitingFor)
    }

    @Test
    fun `fire cards in a duel do not count for the turn`() {
        val game = TestGame(hand(DUEL, FIRE, FIRE), hand(FIRE)).play(DUEL, 1).choose(FIRE).choose(FIRE).pass()
        assertEquals(listOf<Int?>(1, 4), game.targets(FIRE))
    }

    // Handcuffs and bomb

    @Test
    fun `handcuffs go on anybody else but the marshal and not twice`() {
        val game = TestGame(
            TestPlayer(), hand(HANDCUFFS), TestPlayer(table = listOf(HANDCUFFS)), gone, TestPlayer(), current = 1,
        )
        assertEquals(listOf<Int?>(4), game.targets(HANDCUFFS))
        game.play(HANDCUFFS, 4)
        assertEquals(listOf(HANDCUFFS), game.tableOf(4))
    }

    @Test
    fun `handcuffs take the turn unless hearts come`() {
        val cuffed = TestPlayer(table = listOf(HANDCUFFS))
        val lost = TestGame(TestPlayer(), cuffed, top = listOf(CLUBS)).pass()
        assertEquals(2, lost.waitingFor)
        assertEquals(emptyList<CardKind>(), lost.handOf(1))
        assertEquals(emptyList<CardKind>(), lost.tableOf(1))

        val free = TestGame(TestPlayer(), cuffed, top = listOf(HEARTS)).pass()
        assertEquals(1, free.waitingFor)
        assertEquals(2, free.handOf(1).size)
        assertEquals(emptyList<CardKind>(), free.tableOf(1))
    }

    @Test
    fun `the bomb waits for the next turn and then goes around`() {
        val game = TestGame(hand(BOMB), TestPlayer(), gone, top = listOf(CLUBS)).play(BOMB)
        assertEquals(listOf(BOMB), game.tableOf(0))
        repeat(3) { game.pass() }
        assertEquals(listOf(BOMB), game.tableOf(0))
        val first = game.state.deck.first()
        game.pass()
        assertEquals(first.explodes, BOMB !in game.tableOf(1))

        val passed = TestGame(TestPlayer(), TestPlayer(table = listOf(BOMB)), gone, top = listOf(CLUBS)).pass()
        assertEquals(listOf(BOMB), passed.tableOf(3))
        assertEquals(4, passed.lives(1))
        assertEquals(1, passed.waitingFor)
    }

    @Test
    fun `the bomb takes three lives, then handcuffs are checked`() {
        val game = TestGame(
            TestPlayer(), TestPlayer(table = listOf(HANDCUFFS, BOMB)), top = listOf(EXPLOSION, HEARTS),
        ).pass()
        assertEquals(1, game.lives(1))
        assertEquals(1, game.waitingFor)
        assertEquals(emptyList<CardKind>(), game.tableOf(1))
        val reasons = game.events.filterIsInstance<GameEvent.Flipped>().map { it.reason }
        assertEquals(listOf(BOMB, HANDCUFFS), reasons)
    }

    @Test
    fun `the bomb puts its owner out without a reward`() {
        val game = TestGame(
            TestPlayer(), TestPlayer(listOf(COLA), listOf(BOMB), lives = 2), top = listOf(EXPLOSION),
        ).pass()
        assertEquals(Question.SaveLife(1, null, lost = 3), game.question)
        game.choose(COLA)
        assertEquals("One Cola is not enough", Question.SaveLife(1, null, lost = 3), game.question)
        game.pass()
        assertTrue(game.isOut(1))
        assertEquals(emptyList<CardKind>(), game.handOf(0))
        assertTrue(game.state.discard.any { it.kind == BOMB })
        assertEquals(2, game.waitingFor)
    }

    @Test
    fun `enough colas save from the bomb and the turn goes on`() {
        val game = TestGame(
            TestPlayer(), TestPlayer(listOf(COLA, COLA, COLA), listOf(BOMB), lives = 2), top = listOf(EXPLOSION),
        ).pass().choose(COLA).choose(COLA)
        assertEquals(1, game.lives(1))
        assertEquals(Question.PlayCards(1), game.question)
        assertEquals(3, game.handOf(1).size)
    }

    // Being out

    @Test
    fun `cola saves the last life in the turn of somebody else`() {
        val game = TestGame(hand(FIRE), TestPlayer(listOf(COLA, CAMPFIRE_STEW), lives = 1)).play(FIRE, 1).pass()
        assertEquals(Question.SaveLife(1, 0), game.question)
        assertEquals("Stew does not help", 2, game.actions().size)
        game.choose(COLA)
        assertEquals(1, game.lives(1))
        assertEquals(0, game.waitingFor)
    }

    @Test
    fun `cards are discarded, first the hand and then the table`() {
        val game = TestGame(hand(FIRE), TestPlayer(listOf(DODGE, COLA), listOf(SPYGLASS), lives = 1))
        game.play(FIRE, 1).pass().pass()
        assertEquals(listOf(FIRE, DODGE, COLA, SPYGLASS), game.state.discard.map { it.kind })
        assertTrue(GameEvent.WentOut(1, BANDIT) in game.events)
        assertEquals(emptyList<Card>(), game.state.players[1].run { hand + table })
    }

    @Test
    fun `anybody draws three cards for a bandit`() {
        val law = TestGame(hand(FIRE), TestPlayer(lives = 1)).play(FIRE, 1).pass().pass()
        assertEquals(3, law.handOf(0).size)
        val bandit = TestGame(
            TestPlayer(), TestPlayer(lives = 1), TestPlayer(), TestPlayer(),
            TestPlayer(listOf(FIRE), listOf(LONG_REVOLVER)), current = 4,
        ).play(FIRE, 1).pass().pass()
        assertEquals(3, bandit.handOf(4).size)
    }

    @Test
    fun `only the marshal pays for a ranger`() {
        val target = TestPlayer(lives = 1)
        val game = TestGame(TestPlayer(listOf(FIRE, COLA), listOf(LONG_REVOLVER)), TestPlayer(), target)
            .play(FIRE, 2).pass().pass()
        assertEquals(emptyList<Card>(), game.state.players[0].run { hand + table })
        assertEquals(0, game.waitingFor)

        val bandit = TestGame(TestPlayer(), hand(FIRE, COLA), target, current = 1).play(FIRE, 2).pass().pass()
        assertEquals(listOf(COLA), bandit.handOf(1))
    }

    @Test
    fun `nothing happens for the drifter`() {
        val game = TestGame(TestPlayer(), TestPlayer(), hand(FIRE, COLA), TestPlayer(lives = 1), current = 2)
            .play(FIRE, 3).pass().pass()
        assertTrue(game.isOut(3))
        assertEquals(listOf(COLA), game.handOf(2))
    }

    @Test
    fun `crossfire and ambush count for the one who played them`() {
        val weak = TestPlayer(lives = 1)
        for (kind in listOf(CROSSFIRE, AMBUSH)) {
            val game = TestGame(hand(kind), weak).play(kind).pass().pass()
            assertTrue(game.isOut(1))
            assertEquals("The reward comes before the next player answers", 3, game.handOf(0).size)
            assertEquals(2, game.waitingFor)
        }
    }

    @Test
    fun `the one who started a duel is responsible only for the other`() {
        val won = TestGame(hand(DUEL), TestPlayer(lives = 1)).play(DUEL, 1).pass().pass()
        assertEquals(3, won.handOf(0).size)

        val lost = TestGame(TestPlayer(), TestPlayer(listOf(DUEL), lives = 1), hand(FIRE), current = 1)
            .play(DUEL, 2).choose(FIRE).pass()
        assertEquals(Question.SaveLife(1, null), lost.question)
        lost.pass()
        assertTrue(lost.isOut(1))
        assertEquals("No reward, and the turn of 1 ended", 2, lost.waitingFor)
        assertEquals("Only the two cards of a new turn", 2, lost.handOf(2).size)
    }

    // End

    @Test
    fun `bandits win when the marshal is out`() {
        val game = TestGame(TestPlayer(lives = 1), hand(FIRE), current = 1).play(FIRE, 0).pass().pass()
        assertEquals(Side.BANDITS, game.state.winner)
        assertEquals(emptyList<Question>(), game.state.questions)
        assertEquals(listOf(1, 4), game.state.publicView().winners)
        assertEquals(GameEvent.GameWon(Side.BANDITS), game.events.last())
        assertEquals(emptyList<Action>(), game.actions(1))
        assertThrows(IllegalArgumentException::class.java) { game.leave(1) }
    }

    @Test
    fun `bandits win even when they are all out`() {
        val game = TestGame(TestPlayer(lives = 1), gone, hand(DUEL), TestPlayer(), gone, current = 2)
            .play(DUEL, 0).pass().pass()
        assertEquals(Side.BANDITS, game.state.winner)
        assertEquals(listOf(1, 4), game.state.publicView().winners)
    }

    @Test
    fun `drifter wins as the last one`() {
        val game = TestGame(TestPlayer(listOf(COLA), lives = 1), gone, gone, hand(DUEL), gone, current = 3)
            .play(DUEL, 0).pass()
        assertEquals("With two players left nobody is asked about Cola", Side.DRIFTER, game.state.winner)
        assertEquals(listOf(3), game.state.publicView().winners)
    }

    @Test
    fun `law wins when all bandits and the drifter are out, also with rangers who are out`() {
        val game = TestGame(hand(FIRE), TestPlayer(lives = 1), gone, gone, gone).play(FIRE, 1).pass()
        assertEquals(Side.LAW, game.state.winner)
        assertEquals(listOf(0, 2), game.state.publicView().winners)
        assertEquals("No reward after the end", 0, game.handOf(0).size)
    }

    @Test
    fun `the game goes on while the drifter or a bandit is left`() {
        assertNull(TestGame(TestPlayer(), gone, TestPlayer(), TestPlayer(), gone).state.winner)
        assertNull(TestGame(TestPlayer(), gone, TestPlayer(), gone, TestPlayer()).state.winner)
        assertNull(TestGame(TestPlayer(), gone, TestPlayer(), roles = FOUR_ROLES).state.winner)
    }

    @Test
    fun `the end is checked after each player in crossfire`() {
        val game = TestGame(
            TestPlayer(lives = 1), TestPlayer(lives = 1), TestPlayer(), hand(CROSSFIRE), gone, current = 3,
        ).play(CROSSFIRE).pass().pass()
        assertEquals("The Marshal is out first, nobody else is asked", Side.BANDITS, game.state.winner)
        assertEquals(1, game.lives(1))
    }

    // Leaving

    @Test
    fun `who leaves is out with nobody responsible`() {
        val game = TestGame(hand(FIRE), hand(DODGE)).play(FIRE, 1).leave(1)
        assertTrue(game.isOut(1))
        assertEquals(Question.PlayCards(0), game.question)
        assertEquals(emptyList<CardKind>(), game.handOf(0))
        assertThrows(IllegalArgumentException::class.java) { game.leave(1) }
    }

    @Test
    fun `leaving in one's own turn ends it`() {
        assertEquals(1, TestGame(roles = FIVE_ROLES.drop(1) + MARSHAL).leave(0).waitingFor)
        val shot = TestGame(TestPlayer(), hand(CROSSFIRE), current = 1).play(CROSSFIRE).leave(1)
        assertEquals("Crossfire stops", Question.PlayCards(2), shot.question)
    }

    @Test
    fun `leaving ends a duel from both sides`() {
        assertEquals(Question.PlayCards(0), TestGame(hand(DUEL), hand(FIRE)).play(DUEL, 1).leave(1).question)
        val game = TestGame(hand(DUEL), hand(FIRE)).play(DUEL, 1).choose(FIRE)
        assertEquals(Question.PlayCards(0), game.leave(1).question)
    }

    @Test
    fun `leaving during market day returns what nobody takes`() {
        val other = TestGame(hand(MARKET_DAY)).play(MARKET_DAY).leave(3)
        repeat(4) { other.act(other.actions().first()) }
        assertEquals(Question.PlayCards(0), other.question)
        assertEquals(emptyList<Card>(), other.state.market)

        val own = TestGame(TestPlayer(), hand(MARKET_DAY), current = 1).play(MARKET_DAY).leave(1)
        assertEquals(Question.PlayCards(2), own.question)
        assertEquals(emptyList<Card>(), own.state.market)
    }

    @Test
    fun `the last life can still be saved when the attacker leaves`() {
        fun game() = TestGame(
            TestPlayer(), hand(FIRE), TestPlayer(listOf(COLA), lives = 1), current = 1,
        ).play(FIRE, 2).pass().leave(1)
        assertEquals(Question.SaveLife(2, 1), game().question)
        assertEquals(1, game().choose(COLA).lives(2))
        val lost = game().pass()
        assertTrue(lost.isOut(2))
        assertEquals("No reward for who is out", emptyList<CardKind>(), lost.handOf(1))
        assertEquals(3, lost.waitingFor)
    }

    @Test
    fun `a cola stops helping when only two players stay`() {
        val game = TestGame(hand(FIRE), TestPlayer(listOf(COLA), lives = 1), gone, TestPlayer(), gone)
            .play(FIRE, 1).pass()
        assertEquals(Question.SaveLife(1, 0), game.question)
        game.leave(3)
        assertEquals(Side.LAW, game.state.winner)
    }

    @Test
    fun `every card that cannot be used says why`() {
        val game = TestGame(
            TestPlayer(listOf(FIRE, FIRE, DODGE, SPYGLASS, PICKPOCKET, COLA), table = listOf(SKITTISH_HORSE)),
            hand(DODGE, FIRE, COLA),
        )
        fun refusals(player: Int) = game.rules.refusals(game.state, player).mapKeys { it.key.kind }
        assertEquals(mapOf(DODGE to Refusal.NOT_AN_ANSWER), refusals(0))
        assertEquals("Only the one who is asked", emptyMap<CardKind, Refusal>(), refusals(1))
        game.play(FIRE, target = 1)
        assertEquals(mapOf(FIRE to Refusal.NOT_AN_ANSWER, COLA to Refusal.NOT_AN_ANSWER), refusals(1))
        game.choose(DODGE)
        assertEquals(Refusal.ALREADY_FIRED, refusals(0)[FIRE])

        val other = TestGame(
            TestPlayer(listOf(FIRE, SKITTISH_HORSE, PICKPOCKET, LONG_REVOLVER), table = listOf(SKITTISH_HORSE)),
            TestPlayer(isOut = true), TestPlayer(table = listOf(SADDLE_RIFLE)), TestPlayer(), TestPlayer(isOut = true),
            freeAll = true,
        )
        val why = other.rules.refusals(other.state, 0).mapKeys { it.key.kind }
        assertEquals(mapOf(SKITTISH_HORSE to Refusal.ALREADY_HAS_IT), why)
        val lonely = TestGame(hand(PICKPOCKET, SABOTAGE, HANDCUFFS))
        assertEquals(setOf(PICKPOCKET, SABOTAGE), lonely.rules.refusals(lonely.state, 0).keys.map { it.kind }.toSet())
    }
}

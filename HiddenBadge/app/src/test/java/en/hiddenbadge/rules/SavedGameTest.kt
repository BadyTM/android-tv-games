package en.hiddenbadge.rules

import en.hiddenbadge.rules.CardKind.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedGameTest {
    /** [TestGame] also saves and loads after every action of every other test. */
    private fun assertContinues(game: TestGame, type: Class<out Question>) {
        assertEquals(type, game.question.javaClass)
        val loaded = SavedGame.decode(SavedGame.encode(game.state))!!
        assertEquals(game.state, loaded)
        for (action in game.actions()) {
            val expected = game.rules.act(game.state, game.waitingFor, game.state.questionNumber, action)
            assertEquals(expected, game.rules.act(loaded, game.waitingFor, loaded.questionNumber, action))
        }
    }

    @Test
    fun `a game continues from every kind of decision`() {
        val weak = TestPlayer(listOf(COLA), lives = 1)
        assertContinues(TestGame(hand(FIRE)), Question.PlayCards::class.java)
        assertContinues(TestGame(hand(FIRE), hand(DODGE)).play(FIRE, 1), Question.DodgeShot::class.java)
        assertContinues(TestGame(hand(CROSSFIRE), hand(DODGE)).play(CROSSFIRE), Question.DodgeShot::class.java)
        assertContinues(TestGame(hand(AMBUSH), hand(FIRE)).play(AMBUSH), Question.AnswerAmbush::class.java)
        assertContinues(TestGame(hand(DUEL), hand(FIRE)).play(DUEL, 1), Question.AnswerDuel::class.java)
        assertContinues(TestGame(hand(MARKET_DAY)).play(MARKET_DAY), Question.TakeFromMarket::class.java)
        assertContinues(TestGame(hand(FIRE), weak).play(FIRE, 1).pass(), Question.SaveLife::class.java)
        val doc = TestPlayer(character = Character.DOC_MARIGOLD)
        assertContinues(TestGame(hand(FIRE), doc).pass(), Question.DrawFirst::class.java)
        val penny = TestPlayer(character = Character.PENNY_LEDGER)
        assertContinues(TestGame(TestPlayer(), penny).pass(), Question.PutBack::class.java)
        val tobias = TestPlayer(table = listOf(WATER_TROUGH), character = Character.TWO_COIN_TOBIAS)
        assertContinues(TestGame(hand(FIRE), tobias, top = listOf(HEARTS, CLUBS)).play(FIRE, 1), Question.PickFlip::class.java)
        val greta = TestPlayer(listOf(FIRE), character = Character.IRON_GRETA)
        assertContinues(TestGame(greta, hand(DODGE, DODGE)).play(FIRE, 1), Question.DodgeShot::class.java)
        assertContinues(
            TestGame(TestPlayer(List(3) { FIRE }, lives = 1)).pass(),
            Question.DiscardExtra::class.java,
        )
    }

    @Test
    fun `damaged text is ignored`() {
        val game = TestGame(hand(FIRE, COLA), TestPlayer(table = listOf(SPYGLASS)))
        val valid = SavedGame.encode(game.state)
        assertEquals(game.state, SavedGame.decode(valid))

        fun assertDamaged(text: String) {
            assertNotEquals("The test changed nothing", valid, text)
            assertNull(text, SavedGame.decode(text))
        }
        listOf("", "nonsense", ";;;;;;;;", "$valid;", valid.replaceFirst("3;", "2;")).forEach(::assertDamaged)
        for (length in valid.indices) assertNull(SavedGame.decode(valid.take(length)))
        val parts = valid.split(";")
        fun with(index: Int, text: String) = parts.toMutableList().also { it[index] = text }.joinToString(";")
        listOf(
            with(1, "9"), with(1, "1"), with(1, "x"), with(2, "-1"),
            with(4, parts[4] + ",80"), with(4, parts[4] + ",0"), with(4, parts[4].substringAfter(",")),
            with(7, ""), with(7, "next"), with(7, "play:0"), with(7, "play:1,next"), with(7, "play:0:1,next"),
            with(7, "play,next"), with(7, "draw,next"), with(7, "jump:0,next"), with(7, "discard:0,next"),
            with(7, "market:0,close,next"), with(7, "save:0:-,next"), with(7, "ambush:0:0,next"),
            with(7, "duel:0:7,next"), with(7, "duel:0:1:2,next"), with(7, "dodge:1:0:COLA,next"),
            with(7, "dodge:1:0:NOTHING,next"),
            valid.replace("RANGER", "BANDIT"), valid.replace("RANGER", "SHERPA"),
            valid.replace(":false:", ":no:"), valid.replace("MARSHAL:5:4", "MARSHAL:5:0"),
            valid.replace("MARSHAL:5:4", "MARSHAL:5:6"), valid.replace("MARSHAL:5:4:false", "MARSHAL:5:0:true"),
        ).forEach(::assertDamaged)
    }

    @Test
    fun `impossible characters are ignored`() {
        val twins = TestPlayer(character = Character.OLD_EZRA)
        assertNull(SavedGame.decode(SavedGame.encode(TestGame(twins, twins).state)))
        val valid = SavedGame.encode(TestGame(twins).state)
        assertNull(SavedGame.decode(valid.replace("OLD_EZRA", "NOBODY")))
        val state = TestGame().state
        // Cards that Penny Ledger looks at make no sense without the question.
        assertNull(SavedGame.decode(SavedGame.encode(state.copy(deck = state.deck.drop(3), peeked = state.deck.take(3)))))
    }

    @Test
    fun `impossible tables are ignored`() {
        fun decoded(vararg table: CardKind) =
            SavedGame.decode(SavedGame.encode(TestGame(TestPlayer(table = table.asList())).state))
        assertNull(decoded(FIRE))
        assertNull(decoded(WATER_TROUGH, WATER_TROUGH))
        assertNull(decoded(SADDLE_RIFLE, LONG_REVOLVER))
    }

    @Test
    fun `a finished game is not playable`() {
        val game = TestGame().leave(0)
        assertEquals(Side.BANDITS, game.state.winner)
        assertNull(SavedGame.decode(SavedGame.encode(game.state)))
    }
}

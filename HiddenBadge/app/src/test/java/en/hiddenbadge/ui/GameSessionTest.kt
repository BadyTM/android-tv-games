package en.hiddenbadge.ui

import en.hiddenbadge.remote.PhoneRoster
import en.hiddenbadge.rules.GameEvent
import en.hiddenbadge.rules.GameRules
import en.hiddenbadge.rules.RandomChance
import en.hiddenbadge.rules.Role
import en.hiddenbadge.rules.SavedGame
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSessionTest {
    private var time = 0L
    private var quits = 0
    private val rules = GameRules(RandomChance(Random(1)))
    private val roster = PhoneRoster { time }
    private val session = GameSession(rules, roster) { quits++ }
    private val phones = listOf("anna", "ben", "clara", "david", "eva", "filip", "hana")

    private fun everybodyReady() {
        phones.take(session.playerCount).forEachIndexed { index, id ->
            roster.join(id, index + 1, id)
            roster.setReady(id, true)
        }
        session.updatePhones()
    }

    @Test
    fun `a game starts when all seats are ready`() {
        assertEquals(Menu.LOBBY, session.menu)
        assertNull(session.publicView)
        session.updatePhones()
        assertEquals(Menu.LOBBY, session.menu)
        everybodyReady()
        assertNull(session.menu)
        assertEquals(4, session.publicView?.players?.size)
        assertEquals(phones.take(4), session.names)
        assertEquals(phones.take(4).toSet(), session.privateViews.keys)
    }

    @Test
    fun `number of players goes from 4 to 7`() {
        val counts = List(5) { session.playerCount.also { session.right() } }
        assertEquals(listOf(4, 5, 6, 7, 4), counts)
        session.left()
        session.left()
        session.left()
        assertEquals(6, session.playerCount)
        session.right()
        everybodyReady()
        assertEquals(7, session.publicView?.players?.size)
    }

    @Test
    fun `private views are for the phones of their players and never in a menu`() {
        everybodyReady()
        val game = checkNotNull(session.gameToSave)
        for ((index, id) in phones.take(4).withIndex()) {
            assertEquals(index, session.privateViews[id]?.player)
            assertEquals(game.players[index].hand, session.privateViews[id]?.hand)
        }
        session.back()
        assertEquals(Menu.PAUSE, session.menu)
        assertTrue(session.privateViews.isEmpty())
        session.back()
        assertEquals(4, session.privateViews.size)
    }

    @Test
    fun `moving a player needs the menu and a second confirmation`() {
        everybodyReady()
        roster.requestMove("zora", 2)
        session.updatePhones()
        assertNull("The game goes on", session.menu)
        session.back()
        assertEquals(MenuItem.Continue, session.menuItems[session.selectedMenuIndex])
        session.menuDown()
        session.ok()
        assertEquals(Menu.CONFIRM, session.menu)
        assertEquals("Back is the default", MenuItem.Back, session.menuItems[session.selectedMenuIndex])
        session.ok()
        assertEquals(Menu.PAUSE, session.menu)
        assertEquals("ben", roster.gameSeats[1].phoneId)

        val before = session.gameToSave
        session.menuDown()
        session.ok()
        session.menuDown()
        session.ok()
        assertNull(session.menu)
        assertEquals(2, session.movedSeat)
        assertEquals(before, session.gameToSave)
        assertEquals(setOf("anna", "zora", "clara", "david"), session.privateViews.keys)
        assertEquals(1, session.privateViews["zora"]?.player)
        session.clearNotice()
        assertNull(session.movedSeat)
    }

    @Test
    fun `a request that has ended cannot be confirmed`() {
        everybodyReady()
        roster.requestMove("zora", 2)
        session.back()
        session.menuDown()
        session.ok()
        session.menuDown()
        time += PhoneRoster.MOVE_TIME
        session.ok()
        assertEquals(Menu.PAUSE, session.menu)
        assertEquals("ben", roster.gameSeats[1].phoneId)

        roster.requestMove("zora", 2)
        session.updatePhones()
        session.menuDown()
        session.ok()
        time += PhoneRoster.MOVE_TIME
        session.updatePhones()
        assertEquals("The question closes", Menu.PAUSE, session.menu)
        assertEquals(MenuItem.Continue, session.menuItems[session.selectedMenuIndex])
    }

    @Test
    fun `sound is switched in the pause menu by OK and by arrows`() {
        everybodyReady()
        session.back()
        repeat(2) { session.menuDown() }
        assertEquals(MenuItem.Sound, session.menuItems[session.selectedMenuIndex])
        assertEquals(true, session.isSoundOn)
        session.ok()
        assertEquals(false, session.isSoundOn)
        session.right()
        assertEquals(true, session.isSoundOn)
        session.left()
        assertEquals(false, session.isSoundOn)
        assertEquals(Menu.PAUSE, session.menu)
    }

    @Test
    fun `what happened is taken once`() {
        everybodyReady()
        session.takeMoments()
        playToTheEnd()
        val moments = session.takeMoments()
        assertEquals(session.log, moments.takeLast(3).map { it.event })
        assertTrue(moments.none { it.event is GameEvent.Drew && it.event.cards != null })
        assertTrue("Roles of the living are shown after the last one", moments.all { moment ->
            moment.table.winner == null && moment.table.players.all { it.role == null || it.isOut || it.role == Role.MARSHAL }
        })
        assertEquals(emptyList<Moment>(), session.takeMoments())
    }

    @Test
    fun `a new request does not change what is selected`() {
        everybodyReady()
        session.back()
        repeat(3) { session.menuDown() }
        assertEquals(MenuItem.MainMenu, session.menuItems[session.selectedMenuIndex])
        roster.requestMove("zora", 2)
        session.updatePhones()
        assertEquals(MenuItem.MainMenu, session.menuItems[session.selectedMenuIndex])
    }

    @Test
    fun `an unfinished game can be continued until a new one starts`() {
        everybodyReady()
        val game = checkNotNull(session.gameToSave)
        val loaded = GameSession(rules, roster, game) { quits++ }
        assertEquals(Menu.MAIN, loaded.menu)
        assertTrue("Cards stay hidden until somebody continues", loaded.privateViews.isEmpty())
        loaded.menuDown()
        loaded.ok()
        assertEquals(Menu.LOBBY, loaded.menu)
        assertEquals(game, loaded.gameToSave)
        loaded.back()
        loaded.ok()
        assertNull(loaded.menu)
        assertEquals(game, loaded.gameToSave)
        assertEquals(4, loaded.privateViews.size)
    }

    @Test
    fun `back leaves the game only from the first menu`() {
        session.back()
        assertEquals(1, quits)
        everybodyReady()
        session.back()
        session.menuUp()
        session.ok()
        assertEquals(Menu.MAIN, session.menu)
        assertEquals(1, quits)
        session.back()
        assertEquals(2, quits)
        assertNotNull(session.gameToSave)
    }

    /** Random legal answers until the game is over. */
    private fun playToTheEnd(random: Random = Random(5)) {
        while (true) {
            val game = session.gameToSave ?: return
            assertEquals("Can be saved after every action", game, SavedGame.decode(SavedGame.encode(game)))
            val player = game.questions.single().player
            val actions = session.privateViews.getValue(phones[player]).actions
            assertTrue(session.act(phones[player], game.questionNumber, random.nextInt(actions.size)))
            assertTrue(session.log.size <= 3)
            assertTrue(session.log.none { it is GameEvent.Drew && it.cards != null })
        }
    }

    @Test
    fun `a finished game stays on the table until somebody wants a new one`() {
        everybodyReady()
        playToTheEnd()
        assertNull("Nothing to save", session.gameToSave)
        assertNull(session.menu)
        assertNotNull(session.publicView?.winner)
        assertTrue(session.publicView!!.players.all { it.role != null })
        assertEquals(4, session.privateViews.size)
        session.ok()
        assertEquals(Menu.LOBBY, session.menu)
        assertNull(session.publicView)
        session.back()
        assertEquals("There is no game to go back to", 1, quits)
    }

    @Test
    fun `a finished game is gone after leaving the TV app`() {
        everybodyReady()
        playToTheEnd()
        session.showMainMenu()
        assertEquals(Menu.LOBBY, session.menu)
        everybodyReady()
        assertNotNull(session.gameToSave)
    }

    @Test
    fun `a player leaves only after a second confirmation`() {
        everybodyReady()
        session.back()
        session.menuDown()
        session.ok()
        assertEquals(Menu.LEAVE, session.menu)
        assertEquals(listOf(MenuItem.Back) + (1..4).map(MenuItem::Leave), session.menuItems)
        val leaver = session.publicView!!.players.indexOfFirst { it.role == null }
        repeat(leaver + 1) { session.menuDown() }
        session.ok()
        assertEquals(Menu.CONFIRM, session.menu)
        session.updatePhones()
        assertEquals("Phones do not close the question", Menu.CONFIRM, session.menu)
        session.ok()
        assertEquals("Back is the default", Menu.PAUSE, session.menu)
        assertFalse(session.publicView!!.players[leaver].isOut)

        session.menuDown()
        session.ok()
        repeat(leaver + 1) { session.menuDown() }
        session.ok()
        session.menuDown()
        session.ok()
        assertNull(session.menu)
        assertTrue(session.publicView!!.players[leaver].isOut)
        assertNotNull(session.publicView!!.players[leaver].role)
        assertEquals("The phone keeps the seat", 4, session.privateViews.size)
        assertTrue(session.log.any { it is GameEvent.WentOut })
        session.back()
        session.menuDown()
        session.ok()
        assertEquals("Who is out cannot leave again", 4, session.menuItems.size)
    }

    @Test
    fun `the game ends when the Marshal leaves`() {
        everybodyReady()
        val marshal = session.gameToSave!!.marshal
        session.back()
        session.menuDown()
        session.ok()
        repeat(marshal + 1) { session.menuDown() }
        session.ok()
        session.menuDown()
        session.ok()
        assertNotNull(session.publicView?.winner)
        assertNull(session.gameToSave)
    }

    @Test
    fun `drawn cards are told only to their player`() {
        everybodyReady()
        val game = session.gameToSave!!
        for (player in 0..3) {
            val drew = session.newsFor(player).filterIsInstance<GameEvent.Drew>()
            assertEquals(if (player == game.current) 1 else 0, drew.size)
            assertTrue(drew.all { it.cards == game.players[player].hand.takeLast(2) })
        }
        session.act(phones[game.current], game.questionNumber, rules.legalActions(game, game.current).lastIndex)
        assertTrue("Old news are gone", session.newsFor(game.current).isEmpty())
    }
}

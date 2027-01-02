package en.hiddenbadge.ui

import en.hiddenbadge.remote.PhoneRoster
import en.hiddenbadge.rules.GameRules
import en.hiddenbadge.rules.RandomChance
import kotlin.random.Random
import org.junit.Assert.assertEquals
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
    fun `a new request does not change what is selected`() {
        everybodyReady()
        session.back()
        session.menuDown()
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
}

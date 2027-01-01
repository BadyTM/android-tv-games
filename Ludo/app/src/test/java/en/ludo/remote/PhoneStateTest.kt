package en.ludo.remote

import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.Seat
import en.ludo.rules.YARD
import en.ludo.ui.GameSession
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneStateTest {
    private val yard = List(4) { YARD }

    /** Colors are 1 for red, 6 for blue and so on. */
    private fun encode(session: GameSession, isBusy: Boolean = false) =
        PhoneState.encode(session, isBusy) { 0xFF000001.toInt() + it.ordinal }

    @Test
    fun `follows the game and hides the result during an animation`() {
        val saved = GameState(listOf(listOf(5, YARD, YARD, YARD), yard, yard, yard), lastRoll = 2)
        val session = GameSession(GameRules { 6 }, savedGame = saved, onQuit = {})
        val players = """"players":["#000001","#000003"]}"""
        assertEquals("""{"screen":"MENU","player":1,"die":2,"choices":0,$players""", encode(session))
        session.ok()
        assertEquals("""{"screen":"ROLL","player":1,"die":2,"choices":0,$players""", encode(session))
        session.ok()
        assertEquals("""{"screen":"BUSY","player":1,"die":0,"choices":2,$players""", encode(session, isBusy = true))
        assertEquals("""{"screen":"CHOOSE_PIECE","player":1,"die":6,"choices":2,$players""", encode(session))
    }

    @Test
    fun `names the winner`() {
        val saved = GameState(listOf(yard, yard, listOf(39, 41, 42, 43), yard), current = Seat.C)
        val session = GameSession(GameRules { 1 }, savedGame = saved, onQuit = {})
        repeat(3) { session.ok() }
        assertEquals(
            """{"screen":"WON","player":2,"die":1,"choices":0,"players":["#000001","#000003"]}""",
            encode(session),
        )
    }

    @Test
    fun `players of the next game are offered while it is set up`() {
        val session = GameSession(GameRules { 1 }, savedGame = GameState(), playerCount = 3, onQuit = {})
        fun players() = encode(session).substringAfter("\"players\":")
        assertEquals("""["#000001","#000003"]}""", players())
        session.menuDown()
        session.ok()
        assertEquals("""["#000001","#000006","#000003"]}""", players())
        session.right()
        assertEquals("""["#000001","#000006","#000003","#000004"]}""", players())
    }
}

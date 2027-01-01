package en.ludo.remote

import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.YARD
import en.ludo.ui.GameSession
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneStateTest {
    private val yard = List(4) { YARD }

    private fun encode(session: GameSession, isBusy: Boolean = false) = PhoneState.encode(session, isBusy, 0xFF0A0B0C.toInt())

    @Test
    fun `follows the game and hides the result during an animation`() {
        val saved = GameState(listOf(listOf(5, YARD, YARD, YARD), yard, yard, yard), lastRoll = 2)
        val session = GameSession(GameRules { 6 }, savedGame = saved, onQuit = {})
        assertEquals("""{"screen":"MENU","player":1,"color":"#0a0b0c","die":2,"choices":0}""", encode(session))
        session.ok()
        assertEquals("""{"screen":"ROLL","player":1,"color":"#0a0b0c","die":2,"choices":0}""", encode(session))
        session.ok()
        assertEquals("""{"screen":"BUSY","player":1,"color":"#0a0b0c","die":0,"choices":2}""", encode(session, isBusy = true))
        assertEquals("""{"screen":"CHOOSE_PIECE","player":1,"color":"#0a0b0c","die":6,"choices":2}""", encode(session))
    }

    @Test
    fun `names the winner`() {
        val saved = GameState(listOf(yard, yard, listOf(39, 41, 42, 43), yard), current = en.ludo.rules.Seat.C)
        val session = GameSession(GameRules { 1 }, savedGame = saved, onQuit = {})
        repeat(3) { session.ok() }
        assertEquals("""{"screen":"WON","player":2,"color":"#0a0b0c","die":1,"choices":0}""", encode(session))
    }
}

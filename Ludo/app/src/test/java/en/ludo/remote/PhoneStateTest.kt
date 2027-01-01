package en.ludo.remote

import en.ludo.rules.GameRules
import en.ludo.rules.GameState
import en.ludo.rules.Player
import en.ludo.rules.Seat
import en.ludo.rules.YARD
import en.ludo.ui.GameSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneStateTest {
    private val yard = List(4) { YARD }

    /** Colors are 1 for red, 6 for blue and so on. */
    private fun encodeAll(session: GameSession, isBusy: Boolean = false) =
        PhoneState.encode(session, isBusy) { 0xFF000001.toInt() + it.ordinal }

    private fun encode(session: GameSession, isBusy: Boolean = false) =
        encodeAll(session, isBusy).replace(Regex(""","continues":(true|false),"palette":\{[^}]*\}"""), "")

    @Test
    fun `colors to choose from are sent only in the menu`() {
        val session = GameSession(GameRules { 1 }, savedGame = GameState(), onQuit = {})
        assertTrue("\"continues\":true" in encodeAll(session))
        val palette = encodeAll(session).substringAfter("\"palette\":")
        assertTrue(palette, palette.startsWith("""{"RED":"#000001","ORANGE":"#000002",""") && palette.endsWith(""""BLACK":"#000009"}}"""))
        session.ok()
        assertFalse("palette" in encodeAll(session))
    }

    @Test
    fun `follows the game and hides the result during an animation`() {
        val saved = GameState(listOf(listOf(5, YARD, YARD, YARD), yard, yard, yard), lastRoll = 2)
        val session = GameSession(GameRules { 6 }, savedGame = saved, onQuit = {})
        val players = """"players":[{"name":"","color":"#000001"},{"name":"","color":"#000003"}]}"""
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
            """{"screen":"WON","player":2,"die":1,"choices":0,"players":[{"name":"","color":"#000001"},{"name":"","color":"#000003"}]}""",
            encode(session),
        )
    }

    @Test
    fun `players of the next game are offered while it is set up`() {
        val session = GameSession(GameRules { 1 }, savedGame = GameState(), playerCount = 3, onQuit = {})
        fun players() = encode(session).substringAfter("\"players\":")
        assertEquals("""[{"name":"","color":"#000001"},{"name":"","color":"#000003"}]}""", players())
        session.menuDown()
        session.ok()
        assertEquals("""[{"name":"","color":"#000001"},{"name":"","color":"#000006"},{"name":"","color":"#000003"}]}""", players())
        session.right()
        assertEquals("""[{"name":"","color":"#000001"},{"name":"","color":"#000006"},{"name":"","color":"#000003"},{"name":"","color":"#000004"}]}""", players())
    }

    @Test
    fun `names cannot break the JSON`() {
        val session = GameSession(GameRules { 1 }, savedGame = GameState(), onQuit = {})
        session.rename(Player.TWO, "a\"\\\u0159")
        assertEquals("""{"name":"a\u0022\u005c\u0159","color":"#000003"}]}""", encode(session).substringAfter("},"))
    }
}

package en.ludo.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRosterTest {
    private var time = 0L
    private val roster = PhoneRoster { time }

    @Test
    fun `a player belongs to one phone, which may change its mind`() {
        assertTrue(roster.join("anna", 1))
        assertFalse(roster.join("ben", 1))
        assertEquals(listOf(1), roster.takenFor("ben"))
        assertTrue(roster.takenFor("anna").isEmpty())
        assertTrue(roster.join("anna", 2))
        assertTrue(roster.join("ben", 1))
        assertEquals(2, roster.choiceOf("anna"))
        assertFalse(roster.join("ben", 5))
        assertEquals(1, roster.choiceOf("ben"))
        assertTrue(roster.join("ben", PhoneRoster.NOBODY))
        assertEquals(PhoneRoster.NOBODY, roster.choiceOf("ben"))
    }

    @Test
    fun `only the player on turn may play`() {
        roster.join("anna", 1)
        roster.join("ben", 2)
        assertTrue(roster.mayPlay("anna", 1))
        assertFalse(roster.mayPlay("ben", 1))
        assertFalse(roster.mayPlay("stranger", 1))
    }

    @Test
    fun `shared phone plays for players without a phone`() {
        roster.join("anna", 1)
        roster.join("shared", PhoneRoster.REST)
        assertFalse(roster.mayPlay("shared", 1))
        assertTrue(roster.mayPlay("shared", 3))
        time += PhoneRoster.AWAY_TIME
        assertTrue("Anna is away", roster.mayPlay("shared", 1))
    }

    @Test
    fun `phone that was away keeps its player unless somebody took it`() {
        roster.join("anna", 1)
        time += PhoneRoster.AWAY_TIME * 10
        assertTrue(roster.takenFor("ben").isEmpty())
        roster.touch("anna")
        assertFalse(roster.join("ben", 1))
        time += PhoneRoster.AWAY_TIME
        assertTrue(roster.join("ben", 1))
        roster.touch("anna")
        assertEquals(PhoneRoster.NOBODY, roster.choiceOf("anna"))
    }
}

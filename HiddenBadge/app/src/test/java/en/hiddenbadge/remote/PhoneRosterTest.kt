package en.hiddenbadge.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRosterTest {
    private var time = 0L
    private val roster = PhoneRoster { time }.apply { openLobby() }
    private val players = listOf("anna", "ben", "clara", "david")

    private fun PhoneRoster.seat(id: String) = stateOf(id).seat

    private fun startGame() {
        players.forEachIndexed { index, id ->
            assertTrue(roster.join(id, index + 1, id.uppercase()))
            assertTrue(roster.setReady(id, true))
        }
        assertTrue(roster.startGame())
    }

    // Before a game

    @Test
    fun `a seat belongs to one phone, which may change its mind`() {
        assertTrue(roster.join("anna", 1, "Anna"))
        assertFalse(roster.join("ben", 1, "Ben"))
        assertTrue(roster.join("anna", 2, "Anna"))
        assertTrue(roster.join("ben", 1, "Ben"))
        assertEquals(listOf(LobbySeat("Ben", false), LobbySeat("Anna", false), null, null), roster.lobbySeats())
        assertFalse(roster.join("ben", 5, "Ben"))
        assertFalse(roster.join("ben", -1, "Ben"))
        assertEquals(1, roster.seat("ben"))
        assertTrue(roster.join("ben", PhoneRoster.NOBODY, ""))
        assertEquals(PhoneRoster.NOBODY, roster.seat("ben"))
    }

    @Test
    fun `a phone that is away keeps its seat unless somebody takes it`() {
        roster.join("anna", 1, "Anna")
        time += PhoneRoster.AWAY_TIME
        assertEquals(null, roster.lobbySeats()[0])
        assertTrue(roster.touch("anna"))
        assertFalse(roster.touch("anna"))
        assertEquals("Anna", roster.lobbySeats()[0]?.name)
        time += PhoneRoster.AWAY_TIME
        assertTrue(roster.join("ben", 1, "Ben"))
        roster.touch("anna")
        assertEquals(PhoneRoster.NOBODY, roster.seat("anna"))
    }

    @Test
    fun `the game starts when every seat has a phone that is here and ready`() {
        for ((index, id) in players.withIndex()) {
            assertFalse(roster.setReady(id, true))
            roster.join(id, index + 1, id)
            assertFalse(roster.startGame())
            assertTrue(roster.setReady(id, true))
        }
        roster.touch("somebody watching")
        assertTrue(roster.isEveryoneReady())
        roster.setReady("ben", false)
        assertFalse(roster.startGame())
        roster.setReady("ben", true)
        time += PhoneRoster.AWAY_TIME
        listOf("anna", "ben", "clara").forEach(roster::touch)
        assertFalse("David is away", roster.startGame())
        roster.touch("david")
        assertTrue(roster.startGame())
        assertEquals(players, roster.gameSeats.map { it.phoneId })
    }

    @Test
    fun `a new name keeps ready, another seat does not`() {
        roster.join("anna", 1, "Anna")
        roster.setReady("anna", true)
        roster.join("anna", 1, "  Annie\n")
        assertEquals(LobbySeat("Annie", true), roster.lobbySeats()[0])
        roster.join("anna", 2, "Annie")
        assertEquals(LobbySeat("Annie", false), roster.lobbySeats()[1])
    }

    @Test
    fun `seats that are taken away free their phones`() {
        roster.changeSeatCount(7)
        roster.join("anna", 7, "Anna")
        roster.changeSeatCount(6)
        assertEquals(PhoneRoster.NOBODY, roster.seat("anna"))
        assertEquals(6, roster.lobbySeats().size)
    }

    // During a game

    @Test
    fun `seats are locked however long a phone is away`() {
        startGame()
        time += PhoneRoster.AWAY_TIME * 1000
        roster.touch("eva")
        assertFalse(roster.join("eva", 1, "Eva"))
        assertFalse(roster.join("anna", 2, "Anna"))
        assertFalse(roster.setReady("anna", true))
        assertEquals(PhoneRoster.NOBODY, roster.seat("eva"))
        assertEquals(listOf(1, 2, 3, 4), players.map { roster.seat(it) })
    }

    @Test
    fun `a player moves only with a confirmed request`() {
        startGame()
        assertTrue(roster.requestMove("eva", 1))
        val request = roster.moveRequests().single()
        assertEquals(request, roster.stateOf("eva").move)
        assertTrue(request.code in 1000..9999)
        assertEquals("Nothing has happened yet", 1, roster.seat("anna"))

        assertFalse(roster.confirmMove(request.copy(code = request.code - 1)))
        assertFalse(roster.confirmMove(request.copy(seat = 2)))
        assertTrue(roster.confirmMove(request))
        assertEquals(listOf(1, 0), listOf("eva", "anna").map { roster.seat(it) })
        assertEquals(listOf(false, true, false), listOf("eva", "anna", "ben").map { roster.stateOf(it).hasLostSeat })
        assertEquals(listOf("ANNA", "BEN", "CLARA", "DAVID"), roster.gameSeats.map { it.name })
        assertFalse("Only once", roster.confirmMove(request))

        assertTrue("And back", roster.requestMove("anna", 1))
        assertTrue(roster.confirmMove(roster.moveRequests().single()))
        assertEquals(listOf(true, false), listOf("eva", "anna").map { roster.stateOf(it).hasLostSeat })
    }

    @Test
    fun `a phone has one request, which can be changed and taken back`() {
        startGame()
        roster.requestMove("eva", 1)
        val first = roster.moveRequests().single()
        roster.requestMove("eva", 1)
        assertEquals("Asking again keeps the code", listOf(first), roster.moveRequests())
        roster.requestMove("eva", 2)
        assertEquals(listOf(2), roster.moveRequests().map { it.seat })
        assertNotEquals(first, roster.moveRequests().single())
        assertFalse(roster.confirmMove(first))
        assertTrue(roster.requestMove("eva", PhoneRoster.NOBODY))
        assertTrue(roster.moveRequests().isEmpty())
    }

    @Test
    fun `a request ends after two minutes`() {
        startGame()
        roster.requestMove("eva", 1)
        val request = roster.moveRequests().single()
        time += PhoneRoster.MOVE_TIME - 1
        assertEquals(listOf(request), roster.moveRequests())
        time++
        assertFalse(roster.confirmMove(request))
        assertEquals(null, roster.stateOf("eva").move)
        assertEquals(1, roster.seat("anna"))
    }

    @Test
    fun `who may not ask for a player`() {
        assertFalse("Before a game", roster.requestMove("eva", 1))
        startGame()
        assertFalse("Has a player", roster.requestMove("ben", 1))
        assertFalse(roster.requestMove("eva", 5))
        assertFalse(roster.requestMove("eva", -1))
        for (i in 1..PhoneRoster.MAX_MOVES) assertTrue(roster.requestMove("new$i", 1 + i % 4))
        assertFalse("Too many", roster.requestMove("eva", 1))
        assertEquals(PhoneRoster.MAX_MOVES, roster.moveRequests().map { it.code }.toSet().size)
    }

    @Test
    fun `other requests for a player end when one is confirmed`() {
        startGame()
        roster.requestMove("eva", 1)
        roster.requestMove("filip", 1)
        roster.requestMove("hana", 2)
        roster.confirmMove(roster.moveRequests().first())
        assertEquals(listOf(2), roster.moveRequests().map { it.seat })
    }

    @Test
    fun `seats of an unfinished game survive picking seats for a new one`() {
        startGame()
        time += PhoneRoster.AWAY_TIME
        players.take(3).forEach(roster::touch)
        roster.openLobby()
        assertEquals("Those who are here keep their seats", listOf("ANNA", "BEN", "CLARA", null), roster.lobbySeats().map { it?.name })
        roster.join("anna", 4, "Anna")
        roster.resumeGame()
        assertEquals(listOf(1, 2, 3, 4), players.map { roster.seat(it) })
    }

    @Test
    fun `a saved game starts with locked seats`() {
        val seats = listOf("anna0001", "ben00002", "clara003", "david004").map { GameSeat(it, "Name $it") }
        val restored = PhoneRoster(checkNotNull(SavedSeats.decode(SavedSeats.encode(seats)))) { time }
        assertEquals(seats.map { it.name.take(12) }, restored.gameSeats.map { it.name })
        assertEquals(listOf(1, 2, 3, 4), seats.map { restored.seat(it.phoneId) })
        assertFalse(restored.join("eva00005", 1, "Eva"))
    }

    @Test
    fun `damaged seats are ignored`() {
        for (text in listOf("", "x", "anna0001 Anna\nanna0001 Ben", "anna0001 Anna\n", "ANNA0001 Anna")) {
            assertEquals(text, null, SavedSeats.decode(text))
        }
        assertEquals("", SavedSeats.decode("anna0001 ")?.single()?.name)
    }
}

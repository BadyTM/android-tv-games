package en.hiddenbadge.remote

import en.hiddenbadge.rules.CardKind
import en.hiddenbadge.rules.Character
import en.hiddenbadge.rules.FOUR_ROLES
import en.hiddenbadge.rules.GameEvent
import en.hiddenbadge.rules.GameRules
import en.hiddenbadge.rules.GameState
import en.hiddenbadge.rules.PLAYER_COUNTS
import en.hiddenbadge.rules.RandomChance
import en.hiddenbadge.rules.Role
import en.hiddenbadge.rules.TestGame
import en.hiddenbadge.rules.TestPlayer
import en.hiddenbadge.rules.card
import en.hiddenbadge.rules.hand
import en.hiddenbadge.rules.withOtherSecrets
import en.hiddenbadge.ui.GameSession
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reads the real answers of the server, the same bytes that a phone gets. */
class PhoneServerTest {
    private val ids = listOf("anna0001", "ben00002", "clara003", "david004", "eva00005", "filip006", "hana0007")
    private val stranger = "zora0008"
    private val changes = AtomicInteger()
    private val rules = GameRules(RandomChance(Random(1)))
    private val servers = mutableListOf<PhoneServer>()

    /** A server with a session behind it, connected like in the activity. */
    private inner class Table(val roster: PhoneRoster = PhoneRoster(), game: GameState? = null) {
        val session = GameSession(rules, roster, game) {}
        val server = PhoneServer(
            "<p>page</p>".toByteArray(),
            roster,
            onAct = { id, questionNumber, action -> session.act(id, questionNumber, action) },
            onChange = { changes.incrementAndGet() },
        ).also(servers::add)
        val port: Int

        init {
            val ready = LinkedBlockingQueue<Int>()
            server.start(port = 0) { ready += it ?: -1 }
            port = checkNotNull(ready.poll(5, TimeUnit.SECONDS))
            assertTrue(port > 0)
            show()
        }

        fun show() {
            session.updatePhones()
            server.publish(PhoneState.encodePublic(session), PhoneState.encodePrivate(session))
        }

        fun sendRaw(line: String, headers: String): String = Socket("127.0.0.1", port).use {
            it.soTimeout = 5_000
            it.getOutputStream().write("$line HTTP/1.1\r\n$headers\r\n".toByteArray())
            it.getInputStream().readBytes().decodeToString()
        }

        fun send(line: String, id: String) = sendRaw(line, "Host: 127.0.0.1:$port\r\nX-HiddenBadge: $id\r\n")

        fun state(id: String, known: Int = 0) = send("GET /state?v=$known", id).substringAfter("\r\n\r\n")

        fun waitInBackground(id: String): LinkedBlockingQueue<String> {
            val version = state(id).version()
            val answers = LinkedBlockingQueue<String>()
            thread { answers += state(id, version) }
            Thread.sleep(100) // Lets the request arrive.
            return answers
        }

        fun everybodyReady(count: Int) {
            roster.changeSeatCount(count)
            ids.take(count).forEachIndexed { index, id ->
                assertOk(send("POST /join?p=${index + 1}&name=Name${index + 1}", id))
                assertOk(send("POST /ready?on=1", id))
            }
            show()
        }
    }

    @After
    fun stop() = servers.forEach { it.stop() }

    private fun String.version() = substringAfter("\"v\":").substringBefore(",").toInt()
    private fun String.withoutVersion() = replace(Regex(""""v":\d+,"""), "")
    private fun assertOk(answer: String) = assertTrue(answer, answer.startsWith("HTTP/1.1 200"))
    private fun assertStatus(status: Int, answer: String) = assertTrue(answer, answer.startsWith("HTTP/1.1 $status"))

    /** A table with this game on the screen. */
    private fun tableWith(game: GameState): Table {
        val seats = game.players.indices.map { GameSeat(ids[it], "Name${it + 1}") }
        return Table(PhoneRoster(seats), game).apply {
            session.ok() // Continue.
            show()
        }
    }

    // Protocol

    @Test
    fun `serves the page and nothing else`() {
        val table = Table()
        val page = table.send("GET /", ids[0])
        assertOk(page)
        assertTrue(page.endsWith("<p>page</p>"))
        assertStatus(404, table.send("GET /other", ids[0]))
        assertStatus(400, table.send("nonsense", ids[0]))
        assertStatus(405, table.send("GET /join?p=1", ids[0]))
        assertStatus(400, table.send("POST /join", ids[0]))
        assertStatus(400, table.send("POST /join?p=1&name=%zz", ids[0]))
        assertStatus(400, table.send("POST /ready", ids[0]))
        assertStatus(400, table.send("POST /move", ids[0]))
        assertStatus(400, table.send("POST /act", ids[0]))
        assertStatus(400, table.send("POST /act?n=1", ids[0]))
    }

    @Test
    fun `other web sites cannot reach the game`() {
        val table = Table()
        assertStatus(400, table.sendRaw("GET /state", "Host: 127.0.0.1:${table.port}\r\n"))
        assertStatus(403, table.sendRaw("GET /state", "Host: example.com\r\nX-HiddenBadge: ${ids[0]}\r\n"))
        assertStatus(400, table.sendRaw("GET /state", "Host: 127.0.0.1\r\nX-HiddenBadge: <b>\r\n"))
        assertStatus(400, table.sendRaw("GET /state", "Host: 127.0.0.1\r\nX-Ludo: ${ids[0]}\r\n"))
    }

    @Test
    fun `stopping closes the port and releases waiting phones`() {
        val table = Table()
        val answers = table.waitInBackground(ids[0])
        table.server.stop()
        assertNotNull(answers.poll(3, TimeUnit.SECONDS))
        assertFalse(runCatching { Socket("127.0.0.1", table.port).close() }.isSuccess)
    }

    // Seats

    @Test
    fun `phones pick seats and names`() {
        val table = Table()
        assertEquals(
            """{"you":0,"ready":false,"code":null,"wanted":null,"moved":false,"s":{"screen":"LOBBY","seats":[null,null,null,null]},"me":null}""",
            table.state(ids[0]).withoutVersion(),
        )
        assertOk(table.send("POST /join?p=2&name=Ji%C5%99%C3%AD%20%22E%22", ids[0]))
        assertStatus(409, table.send("POST /join?p=2&name=Ben", ids[1]))
        assertStatus(409, table.send("POST /join?p=5&name=Ben", ids[1]))
        assertStatus(409, table.send("POST /ready?on=1", ids[1]))
        assertEquals(1, changes.get())
        table.show()
        val state = table.state(ids[1])
        assertTrue(state, """"seats":[null,{"name":"Ji\u0159\u00ed \u0022E\u0022","ready":false},null,null]""" in state)
        assertTrue(""""you":2""" in table.state(ids[0]))
    }

    @Test
    fun `the game starts with 4 to 7 ready phones`() {
        for (count in PLAYER_COUNTS) {
            val table = Table()
            table.everybodyReady(count)
            for ((index, id) in ids.take(count).withIndex()) {
                val state = table.state(id)
                assertTrue(state, """"you":${index + 1},""" in state && """"screen":"GAME"""" in state)
                assertEquals(table.session.gameToSave!!.players[index].hand.map { it.kind.name }, state.hand())
                assertEquals(table.session.gameToSave!!.players[index].role.name, state.ownRole())
            }
            assertStatus(409, table.send("POST /join?p=1&name=Zora", stranger))
            assertStatus(409, table.send("POST /ready?on=0", ids[0]))
        }
    }

    // Coming back and moving

    @Test
    fun `reloading, a long sleep and a restart of the game give the same player back`() {
        val table = Table()
        table.everybodyReady(4)
        val before = ids.take(4).map { table.state(it).withoutVersion() }
        assertEquals("Reloaded", before, ids.take(4).map { table.state(it).withoutVersion() })
        table.server.stop()

        val seats = checkNotNull(SavedSeats.decode(SavedSeats.encode(table.roster.gameSeats)))
        val restarted = Table(PhoneRoster(seats), table.session.gameToSave)
        for (id in ids.take(4)) {
            val state = restarted.state(id)
            assertTrue("No cards before somebody continues", state.endsWith("\"me\":null}") && "PAUSED" in state)
        }
        restarted.session.ok()
        restarted.show()
        // What somebody has just drawn is told only once, the cards themselves are in the hand.
        fun String.withoutNews() = replace(Regex(""""news":\[.*?]}]"""), "\"news\":[]")
        assertEquals(before.map { it.withoutNews() }, ids.take(4).map { restarted.state(it).withoutVersion() })
    }

    @Test
    fun `a player moves to another phone only after the TV confirms it`() {
        val table = Table()
        table.everybodyReady(4)
        val annas = table.state(ids[0]).substringAfter("\"s\":")
        assertStatus(409, table.send("POST /move?p=1", ids[1]))
        assertOk(table.send("POST /move?p=1", stranger))
        table.show()
        val code = table.roster.moveRequests().single().code
        val asking = table.state(stranger)
        assertTrue(asking, """"you":0,"ready":false,"code":$code,"wanted":1""" in asking && asking.endsWith("\"me\":null}"))
        for (id in ids.take(4)) assertFalse("The code is only on the new phone and the TV", "$code" in table.state(id).withoutVersion())
        assertEquals(annas, table.state(ids[0]).substringAfter("\"s\":"))

        table.roster.confirmMove(table.roster.moveRequests().single())
        assertTrue("The old phone loses the cards even before the next publish", table.state(ids[0]).endsWith("\"me\":null}"))
        table.show()
        assertEquals(annas, table.state(stranger).substringAfter("\"s\":"))
        val old = table.state(ids[0])
        assertTrue(old, """"you":0,""" in old && "\"moved\":true" in old && old.endsWith("\"me\":null}"))
    }

    @Test
    fun `the old phone is told at once`() {
        val table = Table()
        table.everybodyReady(4)
        table.send("POST /move?p=1", stranger)
        val waiting = table.waitInBackground(ids[0])
        table.roster.confirmMove(table.roster.moveRequests().single())
        table.show()
        val answer = checkNotNull(waiting.poll(3, TimeUnit.SECONDS))
        assertTrue(answer, "\"moved\":true" in answer)
    }

    // Privacy

    private fun String.hand() = Regex(""""hand":\[(.*?)]""").find(this)?.groupValues?.get(1)
        ?.split(",")?.map { it.trim('"') }.orEmpty()

    private fun String.ownRole() = substringAfter("\"me\":{\"role\":\"", "").substringBefore("\"")

    @Test
    fun `no phone gets a foreign id, role or hand`() {
        for (count in PLAYER_COUNTS) {
            val table = Table()
            table.everybodyReady(count)
            val game = table.session.gameToSave!!
            for (id in ids.take(count) + stranger) {
                val answer = table.send("GET /state", id)
                for (other in ids) assertFalse("An id in the answer", other in answer)
                val seat = ids.indexOf(id).takeIf { it in game.players.indices }
                // The public Marshal, and the own role in the private part.
                val expected = listOf(Role.MARSHAL) + listOfNotNull(seat?.let { game.players[it].role })
                val roles = Regex("MARSHAL|RANGER|BANDIT|DRIFTER").findAll(answer).map { Role.valueOf(it.value) }.toList()
                assertEquals(expected, roles)
                assertEquals(if (seat == null) 0 else 1, Regex("\"hand\"").findAll(answer).count())
                if (seat == null) assertTrue(answer.endsWith("\"me\":null}"))
            }
        }
    }

    /** Everything a player cannot know is changed. Their phone must get the same answer. */
    @Test
    fun `answers do not depend on anything secret`() {
        val random = Random(7)
        for (count in PLAYER_COUNTS) {
            val game = rules.newGame(count).state
            val table = tableWith(game)
            for ((seat, id) in (ids.take(count) + stranger).withIndex()) {
                val viewer = seat.takeIf { it < count }
                val other = tableWith(withOtherSecrets(game, viewer, random))
                assertEquals(table.state(id).withoutVersion(), other.state(id).withoutVersion())
                other.server.stop()
            }
            val own = ids.take(count).map { table.state(it).withoutVersion() }
            assertEquals("But they are not all the same", count, own.toSet().size)
        }
    }

    @Test
    fun `a phone is not woken up by a secret of somebody else`() {
        val table = Table()
        table.everybodyReady(4)
        val version = table.state(ids[0]).version()
        val waiting = table.waitInBackground(ids[0])
        val public = PhoneState.encodePublic(table.session)
        val own = PhoneState.encodePrivate(table.session)
        table.server.publish(public, own + (ids[1] to """{"role":"RANGER","hand":["BOMB"]}"""))
        assertEquals(null, waiting.poll(400, TimeUnit.MILLISECONDS))
        assertOk(table.send("POST /move?p=2", stranger))
        assertEquals("Nor by a request of another phone", null, waiting.poll(400, TimeUnit.MILLISECONDS))
        assertTrue("BOMB" in table.state(ids[1]))

        table.server.publish(public, own + (ids[0] to """{"role":"RANGER","hand":["COLA"]}"""))
        val answer = checkNotNull(waiting.poll(3, TimeUnit.SECONDS))
        assertEquals("The version tells only about own changes", version + 1, answer.version())
        assertFalse("BOMB" in answer)
    }

    @Test
    fun `cards are gone from the phones while the game is paused`() {
        val table = Table()
        table.everybodyReady(4)
        table.session.back()
        table.show()
        for (id in ids.take(4)) {
            val state = table.state(id)
            assertEquals(
                """{"screen":"PAUSED","names":["Name1","Name2","Name3","Name4"]},"me":null}""",
                state.substringAfter("\"s\":"),
            )
        }
    }

    @Test
    fun `seats for a new game show nothing of the old one`() {
        val table = Table()
        table.everybodyReady(4)
        val old = table.state(ids[0])
        table.session.back()
        table.session.menuUp()
        table.session.ok() // Main menu.
        table.session.menuDown()
        table.session.ok() // New game.
        table.show()
        for (id in ids.take(4) + stranger) assertTrue(table.state(id).endsWith("]},\"me\":null}"))
        assertOk(table.send("POST /join?p=0&name=", ids[0]))
        assertOk(table.send("POST /join?p=1&name=Zora", stranger))
        table.session.back()
        table.session.ok() // Continue the old one.
        table.show()
        assertEquals("Anna has her cards back", old.withoutVersion(), table.state(ids[0]).withoutVersion())
        assertTrue(table.state(stranger).endsWith("\"me\":null}"))
        assertNotEquals(old, table.state(stranger))
    }

    // Playing

    private fun String.questionNumber() = substringAfter("\"number\":").substringBefore(",").toInt()

    private fun String.actionCount() = Regex(""""card":(null|\d+),"take"""").findAll(this).count()

    @Test
    fun `only the phone that is asked can answer, and only once`() {
        val table = Table()
        table.everybodyReady(4)
        val asked = table.session.publicView!!.waitingFor.single()
        val question = table.state(ids[asked])
        val number = question.questionNumber()
        for (id in ids.take(4) + stranger) {
            if (id == ids[asked]) continue
            val answer = table.state(id)
            if (id != stranger) assertTrue(answer, "\"question\":null,\"actions\":[]" in answer && "\"refusals\":[null,null" in answer)
            assertStatus(409, table.send("POST /act?n=$number&a=0", id))
        }
        assertStatus(409, table.send("POST /act?n=${number - 1}&a=0", ids[asked]))
        assertStatus(409, table.send("POST /act?n=$number&a=${question.actionCount()}", ids[asked]))
        assertStatus(409, table.send("POST /act?n=$number&a=-1", ids[asked]))
        assertOk(table.send("POST /act?n=$number&a=${question.actionCount() - 1}", ids[asked]))
        assertStatus(409, table.send("POST /act?n=$number&a=0", ids[asked]))
        table.session.back()
        val next = table.session.gameToSave!!
        assertStatus(409, table.send("POST /act?n=${next.questionNumber}&a=0", ids[next.questions.single().player]))
    }

    /** Whole games through the real answers of the server, checking in each step that they keep the secrets. */
    @Test
    fun `games can be played with phones only`() {
        val random = Random(3)
        for (count in PLAYER_COUNTS) {
            val table = Table()
            table.everybodyReady(count)
            var steps = 0
            while (table.session.gameToSave != null) {
                assertTrue(steps++ < 20_000)
                val game = table.session.gameToSave!!
                val asked = game.questions.single().player
                val state = table.state(ids[asked])
                assertEquals(rules.legalActions(game, asked).size, state.actionCount())
                assertOk(table.send("POST /act?n=${state.questionNumber()}&a=${random.nextInt(state.actionCount())}", ids[asked]))
                table.show()
                if (steps % 10 == 0 && table.session.gameToSave != null) {
                    val others = ids.take(count) + stranger
                    val viewer = others.random(random)
                    val seat = ids.indexOf(viewer).takeIf { it in 0 until count }
                    val now = table.session.gameToSave!!
                    val answer = table.state(viewer)
                    val secret = now.players.indices.filter { it != seat && !now.players[it].isOut && now.players[it].role != Role.MARSHAL }
                    for (player in secret) assertEquals(null, table.session.publicView!!.players[player].role)
                    assertEquals(if (seat == null) 0 else 1, Regex("\"hand\"").findAll(answer).count())
                }
            }
            val end = table.state(stranger)
            assertTrue(end, Regex(""""winner":"(LAW|BANDITS|DRIFTER)"""").containsMatchIn(end))
            assertEquals(count, Regex(""""character":"[A-Z_]+","role":"[A-Z]+"""").findAll(end).count())
        }
    }

    @Test
    fun `Scrap Hattie can trade cards while another phone is asked`() {
        val hattie = TestPlayer(listOf(CardKind.FIRE, CardKind.COLA), lives = 2, character = Character.SCRAP_HATTIE)
        val table = tableWith(TestGame(hand(CardKind.FIRE), hattie, roles = FOUR_ROLES).state)
        val asked = table.state(ids[0])
        val own = table.state(ids[1])
        assertTrue(own, "\"question\":null" in own)
        assertEquals(1, own.actionCount())
        for (id in listOf(ids[2], ids[3])) assertEquals(0, table.state(id).actionCount())
        assertOk(table.send("POST /act?n=${own.questionNumber()}&a=0", ids[1]))
        assertStatus(409, table.send("POST /act?n=${own.questionNumber()}&a=0", ids[1]))
        table.show()
        assertEquals(3, table.session.publicView!!.players[1].lives)
        assertOk(table.send("POST /act?n=${asked.questionNumber()}&a=${asked.actionCount() - 1}", ids[0]))
    }

    @Test
    fun `a stolen card is named only to both players`() {
        val stolen = card("H 9 DODGE")
        val test = TestGame(hand(CardKind.PICKPOCKET), TestPlayer(), roles = FOUR_ROLES)
        val state = test.state.copy(
            deck = test.state.deck - stolen,
            players = test.state.players.mapIndexed { seat, it -> if (seat == 1) it.copy(hand = listOf(stolen)) else it },
        )
        val table = tableWith(state)
        val question = table.state(ids[0])
        assertTrue(question, """{"card":0,"take":null,"target":2,"loot":null,"second":null}""" in question)
        assertOk(table.send("POST /act?n=${question.questionNumber()}&a=0", ids[0]))
        table.show()
        assertTrue(""""news":[{"type":"TOOK","who":2,"cards":["DODGE"]}]""" in table.state(ids[0]))
        assertTrue(""""news":[{"type":"LOST","who":1,"cards":["DODGE"]}]""" in table.state(ids[1]))
        for (id in listOf(ids[2], ids[3], stranger)) {
            assertFalse("LOST" in table.state(id) || "TOOK" in table.state(id))
        }
        assertEquals(null, (table.session.log.last() as GameEvent.Stolen).card)
    }
}

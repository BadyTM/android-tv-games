package en.ludo.remote

import en.ludo.ui.PieceColor
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PhoneServerTest {
    private val presses = CopyOnWriteArrayList<Pair<PhoneAction, Int>>()
    private val names = CopyOnWriteArrayList<Pair<Int, String>>()
    private val colors = CopyOnWriteArrayList<Pair<Int, PieceColor>>()
    private val picks = CopyOnWriteArrayList<PhonePick>()
    private val starts = AtomicInteger()
    private val server = PhoneServer(
        "<p>page</p>".toByteArray(), PhoneRoster(), { picks += it }, { player, name -> names += player to name },
        { player, color -> colors += player to color },
        { starts.incrementAndGet() },
    ) { action, version -> presses += action to version }
    private var port = 0

    @Before
    fun start() {
        val ready = LinkedBlockingQueue<Int>()
        server.start(port = 0) { ready += it ?: -1 }
        port = checkNotNull(ready.poll(5, TimeUnit.SECONDS))
        assertTrue(port > 0)
    }

    @After
    fun stop() = server.stop()

    private fun send(line: String, headers: String = "Host: 127.0.0.1:$port\r\n"): String =
        Socket("127.0.0.1", port).use {
            it.soTimeout = 5_000
            it.getOutputStream().write("$line HTTP/1.1\r\n$headers\r\n".toByteArray())
            it.getInputStream().readBytes().decodeToString()
        }

    @Test
    fun `serves the page and nothing else`() {
        val page = send("GET /")
        assertTrue(page, page.startsWith("HTTP/1.1 200") && page.endsWith("<p>page</p>"))
        assertTrue(send("GET /other").startsWith("HTTP/1.1 404"))
        assertTrue(send("nonsense").startsWith("HTTP/1.1 400"))
    }

    private fun headers(id: String) = "Host: 127.0.0.1:$port\r\nX-Ludo: $id\r\n"

    /** The part of an answer behind the version, which starts at random. */
    private fun String.withoutVersions() = substringAfter("\r\n\r\n").replace(Regex(""""[vg]":\d+,"""), "")

    private fun String.version() = substringAfter("\"v\":").substringBefore(",").toInt()

    @Test
    fun `new state is sent at once, the known one only after a change`() {
        server.publish("""{"a":1}""", 1, isBeforeGame = false)
        val first = send("GET /state?v=0", headers(ANNA))
        assertEquals("""{"you":0,"mine":false,"taken":[],"ready":false,"s":{"a":1}}""", first.withoutVersions())

        val answers = LinkedBlockingQueue<String>()
        thread { answers += send("GET /state?v=${first.version()}", headers(ANNA)) }
        server.publish("""{"a":1}""", 1, isBeforeGame = false)
        assertEquals("The same state is not news", null, answers.poll(300, TimeUnit.MILLISECONDS))
        server.publish("""{"a":2}""", 1, isBeforeGame = false)
        val answer = answers.poll(3, TimeUnit.SECONDS)
        assertNotNull(answer)
        assertEquals("""{"you":0,"mine":false,"taken":[],"ready":false,"s":{"a":2}}""", answer!!.withoutVersions())
    }

    @Test
    fun `phones pick players and only the one on turn may press`() {
        server.publish("""{"a":1}""", 2, isBeforeGame = false)
        val version = server.gameVersion
        assertTrue(send("POST /press?a=OK&g=$version", headers(ANNA)).startsWith("HTTP/1.1 409"))
        assertTrue(send("POST /join?p=1", headers(ANNA)).startsWith("HTTP/1.1 200"))
        assertTrue(send("POST /join?p=1", headers(BEN)).startsWith("HTTP/1.1 409"))
        assertTrue(send("POST /join?p=2", headers(BEN)).startsWith("HTTP/1.1 200"))
        assertEquals("""{"you":1,"mine":false,"taken":[2],"ready":false,"s":{"a":1}}""", send("GET /state", headers(ANNA)).withoutVersions())
        assertEquals("""{"you":2,"mine":true,"taken":[1],"ready":false,"s":{"a":1}}""", send("GET /state", headers(BEN)).withoutVersions())

        assertEquals("Joining does not change the game", version, server.gameVersion)
        assertTrue(send("POST /press?a=OK&g=$version", headers(ANNA)).startsWith("HTTP/1.1 409"))
        assertTrue(send("POST /press?a=OK&g=${version - 1}", headers(BEN)).startsWith("HTTP/1.1 409"))
        assertTrue(send("POST /press?a=JUMP&g=$version", headers(BEN)).startsWith("HTTP/1.1 400"))
        assertTrue(presses.isEmpty())
        assertTrue(send("POST /press?a=OK&g=$version", headers(BEN)).startsWith("HTTP/1.1 200"))
        assertEquals(listOf(PhoneAction.OK to version), presses)
    }

    @Test
    fun `picking a player tells who it was before and only its phone renames it`() {
        send("POST /join?p=2&name=Ji%C5%99%C3%AD%20%26%20Eva", headers(ANNA))
        assertTrue(send("POST /join?p=2&name=Ben", headers(BEN)).startsWith("HTTP/1.1 409"))
        send("POST /join?p=9&name=Ben", headers(BEN))
        send("POST /join?p=3&name=Ben", headers(BEN))
        send("POST /join?p=1&name=Anna", headers(ANNA))
        assertTrue(send("POST /join?p=1&name=%zz", headers(ANNA)).startsWith("HTTP/1.1 400"))
        assertEquals(
            listOf(
                PhonePick(2, PhoneRoster.NOBODY, "Ji\u0159\u00ed & Eva", emptyList()),
                PhonePick(3, PhoneRoster.REST, "Ben", listOf(2)),
                PhonePick(1, 2, "Anna", listOf(3)),
            ),
            picks,
        )
        assertTrue(names.isEmpty())
        send("POST /join?p=1", headers(ANNA))
        send("POST /join?p=1&name=Ann", headers(ANNA))
        send("POST /join?p=1&name=", headers(ANNA))
        assertEquals(listOf(1 to "Ann", 1 to ""), names)
    }

    @Test
    fun `new player is shown together with the moved name`() {
        server.publish("""{"a":1}""", 1, isBeforeGame = true)
        val version = send("GET /state", headers(ANNA)).version()
        val answers = LinkedBlockingQueue<String>()
        thread { answers += send("GET /state?v=$version", headers(ANNA)) }
        send("POST /join?p=2", headers(ANNA))
        assertEquals("The name has not moved yet", null, answers.poll(300, TimeUnit.MILLISECONDS))
        server.publish("""{"a":2}""", 1, isBeforeGame = true)
        val answer = checkNotNull(answers.poll(3, TimeUnit.SECONDS))
        assertTrue(answer, "\"you\":2" in answer && "{\"a\":2}" in answer)
    }

    @Test
    fun `color is changed only for the player of the phone`() {
        assertTrue(send("POST /color?c=PINK", headers(ANNA)).startsWith("HTTP/1.1 409"))
        send("POST /join?p=2", headers(ANNA))
        send("POST /join?p=9", headers(BEN))
        assertTrue(send("POST /color?c=PINK", headers(BEN)).startsWith("HTTP/1.1 409"))
        assertTrue(send("POST /color?c=SILVER", headers(ANNA)).startsWith("HTTP/1.1 400"))
        assertTrue(send("POST /color?c=PINK", headers(ANNA)).startsWith("HTTP/1.1 200"))
        assertEquals(listOf(2 to PieceColor.PINK), colors)
    }

    @Test
    fun `game starts once all phones are ready`() {
        fun isReady(id: String) = "\"ready\":true" in send("GET /state", headers(id))
        server.publish("""{"a":1}""", 1, isBeforeGame = true)
        send("POST /join?p=1", headers(ANNA))
        send("GET /state", headers(BEN))
        assertTrue(send("POST /ready?on=1", headers(BEN)).startsWith("HTTP/1.1 409"))
        assertTrue(send("POST /ready?on=1", headers(ANNA)).startsWith("HTTP/1.1 200"))
        assertTrue("Ben is still picking", isReady(ANNA) && starts.get() == 0)
        send("POST /join?p=2", headers(BEN))
        send("POST /ready?on=0", headers(ANNA))
        send("POST /ready?on=1", headers(BEN))
        assertTrue(!isReady(ANNA) && isReady(BEN) && starts.get() == 0)
        send("POST /ready?on=1", headers(ANNA))
        assertEquals(1, starts.get())
        assertFalse("Asked again before the next game", isReady(ANNA) || isReady(BEN))

        server.publish("""{"a":2}""", 1, isBeforeGame = false)
        assertTrue(send("POST /ready?on=1", headers(ANNA)).startsWith("HTTP/1.1 409"))
        assertEquals(1, starts.get())
    }

    @Test
    fun `other web sites cannot reach the game`() {
        assertTrue(send("POST /join?p=1").startsWith("HTTP/1.1 400"))
        assertTrue(send("GET /state").startsWith("HTTP/1.1 400"))
        assertTrue(send("POST /join?p=1", "Host: example.com\r\nX-Ludo: $ANNA\r\n").startsWith("HTTP/1.1 403"))
        assertTrue(send("POST /join?p=1", headers("<b>")).startsWith("HTTP/1.1 400"))
    }

    @Test
    fun `stopping closes the port and releases waiting phones`() {
        val answers = LinkedBlockingQueue<String>()
        val version = send("GET /state", headers(ANNA)).version()
        thread { answers += send("GET /state?v=$version", headers(ANNA)) }
        assertEquals(null, answers.poll(300, TimeUnit.MILLISECONDS))
        server.stop()
        assertNotNull(answers.poll(3, TimeUnit.SECONDS))
        assertFalse(runCatching { Socket("127.0.0.1", port).close() }.isSuccess)
    }

    private companion object {
        const val ANNA = "anna0001"
        const val BEN = "ben00002"
    }
}

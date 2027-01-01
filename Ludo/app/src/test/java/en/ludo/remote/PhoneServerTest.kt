package en.ludo.remote

import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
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
    private val server = PhoneServer("<p>page</p>".toByteArray()) { action, version -> presses += action to version }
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

    @Test
    fun `new state is sent at once, the known one only after a change`() {
        server.publish("""{"a":1}""")
        val known = server.version
        assertTrue(send("GET /state?v=0").endsWith("""{"v":$known,"s":{"a":1}}"""))

        val answers = LinkedBlockingQueue<String>()
        thread { answers += send("GET /state?v=$known") }
        server.publish("""{"a":1}""")
        assertEquals("The same state is not news", null, answers.poll(300, TimeUnit.MILLISECONDS))
        server.publish("""{"a":2}""")
        val answer = answers.poll(3, TimeUnit.SECONDS)
        assertNotNull(answer)
        assertTrue(answer!!.endsWith("""{"v":${known + 1},"s":{"a":2}}"""))
    }

    @Test
    fun `button presses carry the version the phone was showing`() {
        val headers = "Host: 10.0.0.5:$port\r\nX-Ludo: 1\r\n"
        assertTrue(send("POST /press?a=OK&v=7", headers).startsWith("HTTP/1.1 200"))
        assertEquals(listOf(PhoneAction.OK to 7), presses)
        assertTrue(send("POST /press?a=JUMP&v=7", headers).startsWith("HTTP/1.1 400"))
        assertTrue(send("POST /press?a=OK", headers).startsWith("HTTP/1.1 400"))
        assertEquals(1, presses.size)
    }

    @Test
    fun `other web sites cannot press buttons`() {
        assertTrue(send("POST /press?a=OK&v=7").startsWith("HTTP/1.1 400"))
        assertTrue(send("POST /press?a=OK&v=7", "Host: example.com\r\nX-Ludo: 1\r\n").startsWith("HTTP/1.1 403"))
        assertTrue(presses.isEmpty())
    }

    @Test
    fun `stopping closes the port and releases waiting phones`() {
        val answers = LinkedBlockingQueue<String>()
        val version = server.version
        thread { answers += send("GET /state?v=$version") }
        assertEquals(null, answers.poll(300, TimeUnit.MILLISECONDS))
        server.stop()
        assertNotNull(answers.poll(3, TimeUnit.SECONDS))
        assertFalse(runCatching { Socket("127.0.0.1", port).close() }.isSuccess)
    }
}

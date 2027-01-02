package en.hiddenbadge.remote

import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * A tiny web server for phones on the same Wi-Fi. It serves one page, which waits for the newest
 * state of its own phone and sends choices back. Has no Android dependencies.
 *
 * A phone is woken up only when something changes for it. So nobody can tell from the traffic of
 * their own phone that a secret of somebody else has changed.
 *
 * @param page the HTML page
 * @param roster who plays for whom. Outlives the server, which stops whenever the game is not on screen.
 * @param onAct a phone answers: its id, the number of the decision and the place of the action in its list.
 * Returns whether it was accepted. Called on a server thread.
 * @param onChange a phone changed something in [roster], or all may be ready. Called on a server thread.
 */
class PhoneServer(
    private val page: ByteArray,
    private val roster: PhoneRoster,
    private val onAct: (id: String, questionNumber: Int, action: Int) -> Boolean,
    private val onChange: () -> Unit,
) {
    /** The last answer for one phone. Versions start at random, so an old page never matches by accident. */
    private class Sent(var body: String, var version: Int = Random.nextInt(1, 1_000_000))

    private val lock = Object()
    private var socket: ServerSocket? = null
    private var isStopped = false
    private var publicState = "{}"

    /** By id of the phone and not by seat, so that a phone can never get the cards of another one. */
    private var privateStates: Map<String, String> = emptyMap()
    private val sent = HashMap<String, Sent>()

    private val workers = ThreadPoolExecutor(0, MAX_CONNECTIONS, 10, TimeUnit.SECONDS, SynchronousQueue())

    /** Opens the port in the background. [onReady] gets the port, or null when none could be opened. */
    fun start(port: Int = DEFAULT_PORT, onReady: (Int?) -> Unit) {
        thread(name = "phone-server", isDaemon = true) {
            val server = open(port) ?: open(0)
            val isUsable = synchronized(lock) {
                if (!isStopped) socket = server
                !isStopped
            }
            if (!isUsable) server?.close()
            if (!isUsable || server == null) {
                onReady(null)
                return@thread
            }
            onReady(server.localPort)
            accept(server)
        }
    }

    /**
     * Shows new states on the phones. Must also be called after every change of the roster.
     *
     * @param publicState JSON for everybody
     * @param privateStates JSON for single phones, by their ids
     */
    fun publish(publicState: String, privateStates: Map<String, String>) = synchronized(lock) {
        this.publicState = publicState
        this.privateStates = privateStates
        lock.notifyAll()
    }

    fun stop() {
        synchronized(lock) {
            isStopped = true
            lock.notifyAll()
            // Closing a listening socket does not wait for the network.
            socket?.close()
        }
        workers.shutdown()
    }

    private fun open(port: Int): ServerSocket? {
        val server = ServerSocket()
        return try {
            server.reuseAddress = true
            server.bind(InetSocketAddress(port))
            server
        } catch (_: IOException) {
            server.close()
            null
        }
    }

    private fun accept(server: ServerSocket) {
        while (true) {
            val client = try {
                server.accept()
            } catch (_: IOException) {
                return // Stopped.
            }
            try {
                workers.execute { client.use(::serve) }
            } catch (_: RejectedExecutionException) {
                client.close() // Too many at once. The page tries again.
            }
        }
    }

    private fun serve(client: Socket) {
        try {
            client.soTimeout = READ_TIMEOUT
            val request = HttpRequest.read(BufferedInputStream(client.getInputStream()))
            val response = if (request == null) Response("400 Bad Request") else answer(request)
            val head = "HTTP/1.1 ${response.status}\r\n" +
                "Content-Type: ${response.type}; charset=utf-8\r\n" +
                "Content-Length: ${response.body.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "Connection: close\r\n\r\n"
            client.getOutputStream().run {
                write(head.toByteArray())
                write(response.body)
                flush()
            }
        } catch (_: IOException) {
            // The phone went away. It asks again when it is back.
        }
    }

    private fun answer(request: HttpRequest): Response = when {
        // Other web sites opened on the phone must not reach the game under a name of their own.
        !request.isForIpAddress -> Response("403 Forbidden")
        request.method == "GET" && request.path == "/" -> Response("200 OK", "text/html", page)
        request.path !in PHONE_PATHS -> Response("404 Not Found")
        // A page of another site cannot add this header without asking first.
        request.phoneId == null -> Response("400 Bad Request")
        request.method == "GET" && request.path == "/state" ->
            Response("200 OK", "application/json", awaitState(request.phoneId, request.number("v")).toByteArray())
        request.method == "POST" && request.path == "/join" -> join(request.phoneId, request)
        request.method == "POST" && request.path == "/ready" -> ready(request.phoneId, request)
        request.method == "POST" && request.path == "/move" -> move(request.phoneId, request)
        request.method == "POST" && request.path == "/act" -> act(request.phoneId, request)
        else -> Response("405 Method Not Allowed")
    }

    private fun join(id: String, request: HttpRequest): Response {
        val seat = request.number("p") ?: return Response("400 Bad Request")
        val name = request.text("name") ?: return Response("400 Bad Request")
        return changed(roster.join(id, seat, name))
    }

    private fun ready(id: String, request: HttpRequest): Response {
        val isReady = request.number("on") ?: return Response("400 Bad Request")
        return changed(roster.setReady(id, isReady == 1))
    }

    /** Asks for the player of another phone. The game does nothing until it is confirmed on the TV. */
    private fun move(id: String, request: HttpRequest): Response {
        val seat = request.number("p") ?: return Response("400 Bad Request")
        return changed(roster.requestMove(id, seat))
    }

    /** Only the phone that asked learns that it was refused. */
    private fun act(id: String, request: HttpRequest): Response {
        val questionNumber = request.number("n") ?: return Response("400 Bad Request")
        val action = request.number("a") ?: return Response("400 Bad Request")
        return Response(if (onAct(id, questionNumber, action)) "200 OK" else "409 Conflict")
    }

    private fun changed(isDone: Boolean): Response {
        if (!isDone) return Response("409 Conflict")
        synchronized(lock) { lock.notifyAll() }
        onChange()
        return Response("200 OK")
    }

    /** Waits until there is something newer than [known], but not so long that the phone gives up. */
    private fun awaitState(id: String, known: Int?): String {
        // The last one everybody has been waiting for may be back.
        if (roster.touch(id) && roster.isEveryoneReady()) onChange()
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(POLL_TIME)
        synchronized(lock) {
            sent.keys.retainAll(roster::isKnown)
            while (true) {
                val body = bodyFor(id)
                val last = sent.getOrPut(id) { Sent(body) }
                if (last.body != body) {
                    last.body = body
                    last.version++
                }
                val left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
                if (last.version != known || isStopped || left <= 0) return """{"v":${last.version},$body}"""
                lock.wait(left)
            }
        }
    }

    private fun bodyFor(id: String): String {
        val phone = roster.stateOf(id)
        // A phone that has just lost its player must not keep the cards until the next publish.
        val secrets = privateStates[id].takeIf { phone.seat != PhoneRoster.NOBODY }
        return """"you":${phone.seat},"ready":${phone.isReady},"code":${phone.move?.code},"wanted":${phone.move?.seat},""" +
            """"moved":${phone.hasLostSeat},"s":$publicState,"me":$secrets"""
    }

    private class Response(val status: String, val type: String = "text/plain", val body: ByteArray = ByteArray(0))

    companion object {
        /** Not the port of Ludo, because a browser would mix up the two games on one address. */
        const val DEFAULT_PORT = 8081
        private const val MAX_CONNECTIONS = 24
        private val PHONE_PATHS = setOf("/state", "/join", "/ready", "/move", "/act")
        private const val READ_TIMEOUT = 5_000
        private const val POLL_TIME = 15_000L

        /** The address of this device on the home network, or null without one. */
        fun localAddress(): String? = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
                // Wi-Fi and cable first, other interfaces are usually virtual.
                .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
                ?.hostAddress
        } catch (_: IOException) {
            null
        }
    }
}

/** The few parts of an HTTP request that the server needs. */
internal class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    private val headers: Map<String, String>,
) {
    val isForIpAddress: Boolean get() = headers["host"]?.matches(IP_HOST) == true

    /** Random id of the phone, made up by the page. */
    val phoneId: String? = headers["x-hiddenbadge"]?.takeIf { it.matches(PHONE_ID) }

    fun number(name: String): Int? = query[name]?.toIntOrNull()

    /** Empty when it is missing, null when it is not encoded well. */
    fun text(name: String): String? = try {
        URLDecoder.decode(query[name].orEmpty(), "UTF-8")
    } catch (_: IllegalArgumentException) {
        null
    }

    companion object {
        private const val MAX_HEAD = 8192
        val PHONE_ID = Regex("[a-z0-9]{8,32}")
        private val IP_HOST = Regex("""\d{1,3}(\.\d{1,3}){3}(:\d{1,5})?""")

        /** Returns null for anything that is not a short, well formed request. */
        fun read(input: InputStream): HttpRequest? {
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val byte = input.read()
                if (byte < 0 || head.length >= MAX_HEAD) return null
                head.append(byte.toChar())
            }
            val lines = head.trimEnd().split("\r\n")
            val parts = lines.first().split(" ")
            if (parts.size != 3) return null

            val headers = lines.drop(1).associate {
                it.substringBefore(":").trim().lowercase() to it.substringAfter(":", "").trim()
            }
            val query = parts[1].substringAfter("?", "").split("&")
                .associate { it.substringBefore("=") to it.substringAfter("=", "") }
            return HttpRequest(parts[0], parts[1].substringBefore("?"), query, headers)
        }
    }
}

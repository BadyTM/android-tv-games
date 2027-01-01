package en.ludo.remote

import en.ludo.ui.PieceColor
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

enum class PhoneAction { OK, LEFT, RIGHT }

/**
 * @property previous player of the phone until now, or one of the other choices of [PhoneRoster]
 * @property name the last name used on the phone, may be empty
 * @property taken players of the other phones
 */
data class PhonePick(val player: Int, val previous: Int, val name: String, val taken: List<Int>)

/**
 * A tiny web server for phones on the same Wi-Fi. It serves one page, which waits for the newest
 * [publish]ed state and sends button presses back. Has no Android dependencies.
 *
 * @param page the HTML page
 * @param roster who plays for whom. Outlives the server, which stops whenever the game is not on screen.
 * @param onPick a phone picked a player. Must end with [announcePick]. Called on a server thread.
 * @param onName somebody changed the name of their player. Called on a server thread.
 * @param onColor somebody picked another color for their player. Called on a server thread.
 * @param onEveryoneReady all phones are ready for the game to start. Called on a server thread.
 * @param onAction a button press of a phone that is on turn, with the [gameVersion] it was showing.
 * Called on a server thread.
 */
class PhoneServer(
    private val page: ByteArray,
    private val roster: PhoneRoster,
    private val onPick: (PhonePick) -> Unit,
    private val onName: (player: Int, name: String) -> Unit,
    private val onColor: (player: Int, color: PieceColor) -> Unit,
    private val onEveryoneReady: () -> Unit,
    private val onAction: (action: PhoneAction, version: Int) -> Unit,
) {
    private val lock = Object()
    private var socket: ServerSocket? = null
    private var isStopped = false
    private var state = "{}"
    private var playerOnTurn = 0

    /** Phones can be ready only before a game. */
    private var isBeforeGame = false

    /** Starts at random, so that a page left open from an earlier run never matches by accident. */
    var gameVersion = Random.nextInt(1, 1_000_000)
        get() = synchronized(lock) { field }
        private set

    /** Also changes when a phone picks a player. */
    private var version = gameVersion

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

    /** Shows [json] on the phones. Does nothing when it has not changed. */
    fun publish(json: String, player: Int, isBeforeGame: Boolean) = synchronized(lock) {
        if (json != state) {
            this.isBeforeGame = isBeforeGame
            if (!isBeforeGame) roster.clearReady()
            state = json
            playerOnTurn = player
            gameVersion++
            notifyPhones()
        }
    }

    /** Tells the phones who plays for whom. Waits for the moved name, so that the old one never shows. */
    fun announcePick() = synchronized(lock) { notifyPhones() }

    private fun notifyPhones() {
        version++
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
        request.method == "POST" && request.path == "/color" -> color(request.phoneId, request)
        request.method == "POST" && request.path == "/ready" -> ready(request.phoneId, request)
        request.method == "POST" && request.path == "/press" -> press(request.phoneId, request)
        else -> Response("405 Method Not Allowed")
    }

    private fun join(id: String, request: HttpRequest): Response {
        val player = request.number("p") ?: return Response("400 Bad Request")
        val hasName = "name" in request.query
        val name = request.text("name") ?: return Response("400 Bad Request")
        val pick = synchronized(lock) {
            val previous = roster.choiceOf(id)
            if (!roster.join(id, player)) return Response("409 Conflict")
            PhonePick(player, previous, name, roster.takenFor(id))
        }
        when {
            player !in PhoneRoster.PLAYERS -> announcePick()
            player != pick.previous -> onPick(pick)
            hasName -> onName(player, name) // An empty one removes it.
        }
        return Response("200 OK")
    }

    private fun color(id: String, request: HttpRequest): Response {
        val color = PieceColor.entries.find { it.name == request.query["c"] } ?: return Response("400 Bad Request")
        val player = synchronized(lock) { roster.choiceOf(id) }
        if (player !in PhoneRoster.PLAYERS) return Response("409 Conflict")
        onColor(player, color)
        return Response("200 OK")
    }

    private fun ready(id: String, request: HttpRequest): Response {
        val isReady = request.number("on") ?: return Response("400 Bad Request")
        synchronized(lock) {
            if (!isBeforeGame || !roster.setReady(id, isReady == 1)) return Response("409 Conflict")
            notifyPhones()
        }
        startWhenReady()
        return Response("200 OK")
    }

    private fun startWhenReady() {
        synchronized(lock) {
            if (!isBeforeGame || !roster.isEveryoneReady()) return
            roster.clearReady() // Starts only once.
        }
        onEveryoneReady()
    }

    private fun press(id: String, request: HttpRequest): Response {
        val action = PhoneAction.entries.find { it.name == request.query["a"] } ?: return Response("400 Bad Request")
        val shown = request.number("g") ?: return Response("400 Bad Request")
        synchronized(lock) {
            // A late or repeated tap meant something that is no longer on the screen.
            if (shown != gameVersion || !roster.mayPlay(id, playerOnTurn)) return Response("409 Conflict")
        }
        onAction(action, shown)
        return Response("200 OK")
    }

    /** Waits until there is something newer than [known], but not so long that the phone gives up. */
    private fun awaitState(id: String, known: Int?): String {
        synchronized(lock) { roster.touch(id) }
        startWhenReady() // The last phone that was not ready may have gone away.
        return synchronized(lock) { awaitChange(id, known) }
    }

    private fun awaitChange(id: String, known: Int?): String {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(POLL_TIME)
        while (version == known && !isStopped) {
            val left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
            if (left <= 0) break
            lock.wait(left)
        }
        return """{"v":$version,"g":$gameVersion,"you":${roster.choiceOf(id)},"mine":${roster.mayPlay(id, playerOnTurn)},""" +
            """"taken":${roster.takenFor(id)},"ready":${roster.isReady(id)},"s":$state}"""
    }

    private class Response(val status: String, val type: String = "text/plain", val body: ByteArray = ByteArray(0))

    companion object {
        const val DEFAULT_PORT = 8080
        private const val MAX_CONNECTIONS = 24
        private val PHONE_PATHS = setOf("/state", "/join", "/color", "/ready", "/press")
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
    val phoneId: String? = headers["x-ludo"]?.takeIf { it.matches(PHONE_ID) }

    fun number(name: String): Int? = query[name]?.toIntOrNull()

    /** Empty when it is missing, null when it is not encoded well. */
    fun text(name: String): String? = try {
        URLDecoder.decode(query[name].orEmpty(), "UTF-8")
    } catch (_: IllegalArgumentException) {
        null
    }

    companion object {
        private const val MAX_HEAD = 8192
        private val PHONE_ID = Regex("[a-z0-9]{8,32}")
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

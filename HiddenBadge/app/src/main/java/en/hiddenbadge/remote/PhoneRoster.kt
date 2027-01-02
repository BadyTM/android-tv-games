package en.hiddenbadge.remote

import en.hiddenbadge.rules.PLAYER_COUNTS
import en.hiddenbadge.ui.PlayerName
import kotlin.random.Random

/** One player of a game. The id of the phone opens the cards of the player, so it must stay secret. */
class GameSeat(val phoneId: String, val name: String)

/** A phone sitting at the table before the game. */
data class LobbySeat(val name: String, val isReady: Boolean)

/** Somebody wants to go on as the player of [seat] on another phone, which shows [code]. */
data class MoveRequest(val code: Int, val seat: Int)

/** What the roster knows about one phone. [hasLostSeat] after its player has moved to another phone. */
class PhoneInfo(val seat: Int, val isReady: Boolean, val move: MoveRequest?, val hasLostSeat: Boolean)

/**
 * Which phone plays for which player. A phone is known by a random id that it keeps, so it stays
 * the same player after its screen was locked or the page reloaded.
 *
 * Before a game phones pick free seats, and a phone that is away may lose its seat. During a game
 * the seats are locked. Only [confirmMove] gives a player to another phone.
 *
 * Seats are numbered from 1. Safe to use from any thread.
 */
class PhoneRoster(
    gameSeats: List<GameSeat> = emptyList(),
    seatCount: Int = PLAYER_COUNTS.first,
    private val random: Random = Random.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class LobbyPhone(val seat: Int, val name: String, val isReady: Boolean)
    private class PendingMove(val request: MoveRequest, val since: Long)

    /** Seats before a game. */
    var seatCount = seatCount
        @Synchronized get
        private set

    /** Players of the unfinished game, also while the seats for a new one are being picked. */
    var gameSeats = gameSeats
        @Synchronized get
        private set

    /** True when phones belong to [gameSeats], false when they are picking seats for a new game. */
    private var isLocked = gameSeats.isNotEmpty()

    private val lobby = HashMap<String, LobbyPhone>()
    private val lastSeen = HashMap<String, Long>()
    private val moves = LinkedHashMap<String, PendingMove>()
    private val lostSeats = HashSet<String>()

    /** Must be called for every sign of life. Returns whether the phone was away. */
    @Synchronized
    fun touch(id: String): Boolean {
        lastSeen.keys.removeAll { !isHere(it) && seatOf(it) == NOBODY }
        val wasAway = !isHere(id)
        lastSeen[id] = now()
        return wasAway
    }

    @Synchronized
    fun isKnown(id: String): Boolean = id in lastSeen

    @Synchronized
    fun stateOf(id: String) = PhoneInfo(
        seat = seatOf(id),
        isReady = !isLocked && lobby[id]?.isReady == true,
        move = pendingMoves()[id]?.request,
        hasLostSeat = isLocked && id in lostSeats,
    )

    // Before a game

    /** Lets phones pick seats for a new game. Those who are still here keep the seats of the last one. */
    @Synchronized
    fun openLobby() {
        if (!isLocked && lobby.isNotEmpty()) return
        isLocked = false
        moves.clear()
        lobby.clear()
        gameSeats.take(seatCount).forEachIndexed { index, it ->
            if (isHere(it.phoneId)) lobby[it.phoneId] = LobbyPhone(index + 1, it.name, isReady = false)
        }
    }

    @Synchronized
    fun changeSeatCount(count: Int) {
        require(count in PLAYER_COUNTS) { "Invalid number of seats $count" }
        seatCount = count
        lobby.values.removeAll { it.seat > count }
    }

    /** Takes a seat or changes the name. Returns false when another phone that is still there has the seat. */
    @Synchronized
    fun join(id: String, seat: Int, name: String): Boolean {
        if (isLocked || seat != NOBODY && seat !in 1..seatCount) return false
        if (lobby.any { (other, phone) -> other != id && phone.seat == seat && isHere(other) }) return false
        lastSeen.getOrPut(id) { now() }
        val old = lobby.remove(id)
        lobby.values.removeAll { it.seat == seat } // Whoever had the seat is away.
        if (seat != NOBODY) {
            lobby[id] = LobbyPhone(seat, PlayerName.clean(name), isReady = old?.seat == seat && old.isReady)
        }
        return true
    }

    /** Returns false for a phone without a seat. */
    @Synchronized
    fun setReady(id: String, isReady: Boolean): Boolean {
        val phone = lobby[id]?.takeIf { !isLocked } ?: return false
        lobby[id] = LobbyPhone(phone.seat, phone.name, isReady)
        return true
    }

    /** Seats by order, null for a free one. A seat of a phone that is away is free. */
    @Synchronized
    fun lobbySeats(): List<LobbySeat?> = List(seatCount) { index ->
        lobby.entries.find { it.value.seat == index + 1 && isHere(it.key) }?.value?.let { LobbySeat(it.name, it.isReady) }
    }

    @Synchronized
    fun isEveryoneReady(): Boolean = !isLocked && lobbySeats().all { it?.isReady == true }

    /** Locks the seats for a new game. Returns false when somebody is not ready any more. */
    @Synchronized
    fun startGame(): Boolean {
        if (!isEveryoneReady()) return false
        gameSeats = lobby.entries.sortedBy { it.value.seat }.map { GameSeat(it.key, it.value.name) }
        lobby.clear()
        lostSeats.clear()
        isLocked = true
        return true
    }

    // During a game

    /** Gives the seats back to the players of the unfinished game. */
    @Synchronized
    fun resumeGame() {
        check(gameSeats.isNotEmpty()) { "There is no game" }
        lobby.clear()
        isLocked = true
    }

    /** Asks for [seat] of another phone, [NOBODY] takes the request back. */
    @Synchronized
    fun requestMove(id: String, seat: Int): Boolean {
        if (!isLocked || seatOf(id) != NOBODY || seat !in 0..gameSeats.size) return false
        val pending = pendingMoves()
        if (seat == NOBODY) {
            moves.remove(id)
            return true
        }
        if (pending[id]?.request?.seat == seat) return true
        if (id !in pending && pending.size >= MAX_MOVES) return false
        val used = pending.values.map { it.request.code }
        val code = generateSequence { random.nextInt(1000, 10_000) }.first { it !in used }
        moves.remove(id)
        moves[id] = PendingMove(MoveRequest(code, seat), now())
        return true
    }

    /** The oldest one first. */
    @Synchronized
    fun moveRequests(): List<MoveRequest> = pendingMoves().values.map { it.request }

    /** Gives the player to the new phone. The old one loses them at once. Returns false when it is too late. */
    @Synchronized
    fun confirmMove(request: MoveRequest): Boolean {
        val id = pendingMoves().entries.find { it.value.request == request }?.key ?: return false
        val old = gameSeats[request.seat - 1]
        gameSeats = gameSeats.mapIndexed { index, it -> if (index == request.seat - 1) GameSeat(id, it.name) else it }
        lostSeats += old.phoneId
        lostSeats -= id
        moves.values.removeAll { it.request.seat == request.seat }
        return true
    }

    private fun seatOf(id: String): Int =
        if (isLocked) gameSeats.indexOfFirst { it.phoneId == id } + 1 else lobby[id]?.seat ?: NOBODY

    private fun pendingMoves(): Map<String, PendingMove> {
        moves.values.removeAll { now() - it.since >= MOVE_TIME }
        return moves
    }

    private fun isHere(id: String): Boolean = lastSeen[id]?.let { now() - it < AWAY_TIME } == true

    companion object {
        const val NOBODY = 0

        /** Longer than one waiting request of the page. */
        const val AWAY_TIME = 25_000L

        /** How long a request to move a player can be confirmed. */
        const val MOVE_TIME = 120_000L

        /** All players at once, for example after the address of the TV has changed. */
        val MAX_MOVES = PLAYER_COUNTS.last
    }
}

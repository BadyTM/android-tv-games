package en.ludo.remote

import en.ludo.rules.PLAYER_COUNTS

/**
 * Which phone plays for which player. A phone is known by a random id that it keeps, so it stays
 * the same player after its screen was locked or the page reloaded. When it has been away for a
 * while, another phone may take its place. Not thread safe, [PhoneServer] guards it.
 */
class PhoneRoster(private val now: () -> Long = System::currentTimeMillis) {
    private class Phone(val choice: Int, var lastSeen: Long)

    private val phones = HashMap<String, Phone>()

    /** Player number from 1, [REST] or [NOBODY]. */
    fun choiceOf(id: String): Int = phones[id]?.choice ?: NOBODY

    /** Must be called for every sign of life. */
    fun touch(id: String) {
        phones[id]?.lastSeen = now()
    }

    /** Returns false when another phone that is still there has the player. */
    fun join(id: String, choice: Int): Boolean {
        if (choice != NOBODY && choice != REST && choice !in PLAYERS) return false
        if (choice in takenFor(id)) return false
        phones.remove(id)
        // Whoever had the player is away, otherwise it would be taken. Others away are of no use either.
        phones.values.removeAll { it.choice == choice && choice != REST || it.choice == REST && !isHere(it) }
        if (choice != NOBODY) phones[id] = Phone(choice, now())
        return true
    }

    /** Players of the other phones that are still there. */
    fun takenFor(id: String): List<Int> = phones
        .filter { (other, phone) -> other != id && phone.choice != REST && isHere(phone) }
        .map { it.value.choice }.sorted()

    fun mayPlay(id: String, player: Int): Boolean = when (choiceOf(id)) {
        player -> true
        REST -> player !in takenFor(id)
        else -> false
    }

    private fun isHere(phone: Phone) = now() - phone.lastSeen < AWAY_TIME

    companion object {
        const val NOBODY = 0

        /** One phone shared by all players who do not have their own. */
        const val REST = 9
        val PLAYERS = 1..PLAYER_COUNTS.last

        /** Longer than one waiting request of the page. */
        const val AWAY_TIME = 25_000L
    }
}

package en.hiddenbadge.rules

import kotlin.math.abs

/**
 * @property character null only in tests of the rules without characters
 * @property lives zero or less only while the player is asked to save the last life, or is out
 * @property table equipment in front of the player
 */
data class PlayerState(
    val role: Role,
    val maxLives: Int,
    val lives: Int = maxLives,
    val hand: List<Card> = emptyList(),
    val table: List<Card> = emptyList(),
    val isOut: Boolean = false,
    val character: Character? = null,
) {
    val weapon: Card? get() = table.find { it.kind.isWeapon }
    val reach: Int get() = weapon?.kind?.reach ?: DEFAULT_REACH

    fun has(kind: CardKind): Boolean = table.any { it.kind == kind }
}

/**
 * Immutable state of one game with the whole truth. Only [PublicView] and [PlayerView] may be shown.
 *
 * @property players by seat, clockwise
 * @property current seat of the player on turn
 * @property deck the top card is first
 * @property discard the top card is last
 * @property market cards turned up by Market Day
 * @property peeked cards from the top of the deck that only the player on turn sees, before one goes back
 * @property firesPlayed Fire cards played in this turn
 * @property agenda what is still to happen, the next step is first. Between two actions it starts
 * with a [Question]. Empty when the game is over
 * @property questionNumber number of the open decision, different for each one
 */
data class GameState(
    val players: List<PlayerState>,
    val current: Int,
    val deck: List<Card>,
    val discard: List<Card> = emptyList(),
    val market: List<Card> = emptyList(),
    val peeked: List<Card> = emptyList(),
    val firesPlayed: Int = 0,
    val agenda: List<Step> = emptyList(),
    val questionNumber: Int = 0,
) {
    /** Open decisions. So far there is never more than one. */
    val questions: List<Question> get() = listOfNotNull(agenda.firstOrNull() as? Question)

    val alive: List<Int> get() = players.indices.filter { !players[it].isOut }

    val marshal: Int get() = players.indexOfFirst { it.role == Role.MARSHAL }

    /** The side that has won, or null while the game goes on. */
    val winner: Side?
        get() {
            val left = players.filter { !it.isOut }.map { it.role }
            return when {
                left == listOf(Role.DRIFTER) -> Side.DRIFTER
                Role.MARSHAL !in left -> Side.BANDITS
                left.all { it.side == Side.LAW } -> Side.LAW
                else -> null
            }
        }

    /** Everybody else in the game, clockwise from [player]. */
    fun othersFrom(player: Int): List<Int> =
        (1 until players.size).map { (player + it) % players.size }.filter { !players[it].isOut }

    /** How far [from] sees [to]. Both must be in the game. */
    fun distance(from: Int, to: Int): Int {
        val seats = alive
        val places = abs(seats.indexOf(from) - seats.indexOf(to))
        val target = players[to]
        val viewer = players[from]
        val farther = listOf(target.has(CardKind.SKITTISH_HORSE), target.character == Character.SHADOW_SORREL).count { it }
        val closer = listOf(viewer.has(CardKind.SPYGLASS), viewer.character == Character.FARSIGHT_FINN).count { it }
        return maxOf(1, minOf(places, seats.size - places) + farther - closer)
    }
}

package en.ludo.rules

const val TRACK_SIZE = 40
const val COLOR_COUNT = 4
const val PIECES_PER_COLOR = 4
const val DIE_MAX = 6
val PLAYER_COUNTS = 2..COLOR_COUNT

/** Rolls a color gets to throw a 6 when it has nothing to move. */
const val MAX_TRIES = 3

/*
 * A piece's position is the number of steps it has made from its color's start field:
 * YARD, then 0..39 on the track, then 40..43 in the home fields.
 */
const val YARD = -1
const val FIRST_HOME = TRACK_SIZE
const val LAST_HOME = FIRST_HOME + PIECES_PER_COLOR - 1

/**
 * Immutable state of one game.
 *
 * @property pieces positions of the pieces, by color ordinal and piece index
 * @property current color whose turn it is
 * @property lastRoll the last rolled value, kept after the turn passes so it can be shown
 * @property awaitingMove true when [lastRoll] must be used for a move, false when it is time to roll
 * @property failedRolls rolls already spent in this turn trying to get a 6
 * @property playerCount two players have two colors each, more players have one
 */
data class GameState(
    val pieces: List<List<Int>> = List(COLOR_COUNT) { List(PIECES_PER_COLOR) { YARD } },
    val current: PlayerColor = PlayerColor.RED,
    val lastRoll: Int? = null,
    val awaitingMove: Boolean = false,
    val failedRolls: Int = 0,
    val playerCount: Int = 2,
) {
    val winner: Player?
        get() = Player.entries.take(playerCount).firstOrNull { player ->
            PlayerColor.entries.all { playerOf(it) != player || isFinished(it) }
        }

    /** The player who owns [color], or null when the color does not play. */
    fun playerOf(color: PlayerColor): Player? = when {
        playerCount == 2 -> Player.entries[color.ordinal % 2]
        color.ordinal < playerCount -> Player.entries[color.ordinal]
        else -> null
    }

    fun piecesOf(color: PlayerColor): List<Int> = pieces[color.ordinal]

    fun isFinished(color: PlayerColor): Boolean = piecesOf(color).all { it >= FIRST_HOME }

    fun hasPieceOnTrack(color: PlayerColor): Boolean = piecesOf(color).any(::isOnTrack)
}

fun isOnTrack(position: Int): Boolean = position in 0 until TRACK_SIZE

/** Shared track index of a piece of [color] that is on the track at [position]. */
fun trackField(color: PlayerColor, position: Int): Int {
    require(isOnTrack(position)) { "Position $position is not on the track" }
    return (color.startField + position) % TRACK_SIZE
}

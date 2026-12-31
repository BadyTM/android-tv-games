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
 * @property owners who plays each color, by color ordinal, or null when the color does not play
 */
data class GameState(
    val pieces: List<List<Int>> = List(COLOR_COUNT) { List(PIECES_PER_COLOR) { YARD } },
    val current: PlayerColor = PlayerColor.RED,
    val lastRoll: Int? = null,
    val awaitingMove: Boolean = false,
    val failedRolls: Int = 0,
    val owners: List<Player?> = ownersOf(listOf(PlayerColor.RED, PlayerColor.BLUE)),
) {
    val playerCount: Int = owners.filterNotNull().distinct().size

    val winner: Player?
        get() = Player.entries.take(playerCount).firstOrNull { player ->
            PlayerColor.entries.all { playerOf(it) != player || isFinished(it) }
        }

    /** The player who owns [color], or null when the color does not play. */
    fun playerOf(color: PlayerColor): Player? = owners[color.ordinal]

    fun piecesOf(color: PlayerColor): List<Int> = pieces[color.ordinal]

    fun isFinished(color: PlayerColor): Boolean = piecesOf(color).all { it >= FIRST_HOME }

    fun hasPieceOnTrack(color: PlayerColor): Boolean = piecesOf(color).any(::isOnTrack)
}

/** A new game for as many players as there are [colors], in player order. Player 1 starts. */
fun newGame(colors: List<PlayerColor>): GameState {
    val owners = ownersOf(colors)
    return GameState(current = PlayerColor.entries.first { owners[it.ordinal] == Player.ONE }, owners = owners)
}

/** Two players also get the color opposite to theirs, more players have one color each. */
private fun ownersOf(colors: List<PlayerColor>): List<Player?> {
    require(colors.size in PLAYER_COUNTS) { "Wrong number of players: ${colors.size}" }
    val owners = PlayerColor.entries.map { color ->
        val index = colors.indexOfFirst { it == color || colors.size == 2 && it.opposite == color }
        Player.entries.getOrNull(index)
    }
    require(owners.filterNotNull().distinct().size == colors.size) { "Players share a color: $colors" }
    return owners
}

fun isOnTrack(position: Int): Boolean = position in 0 until TRACK_SIZE

/** Shared track index of a piece of [color] that is on the track at [position]. */
fun trackField(color: PlayerColor, position: Int): Int {
    require(isOnTrack(position)) { "Position $position is not on the track" }
    return (color.startField + position) % TRACK_SIZE
}

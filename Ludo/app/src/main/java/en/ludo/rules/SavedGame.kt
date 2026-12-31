package en.ludo.rules

/** Turns a game into a short text and back, so it can be stored between runs. */
object SavedGame {
    private const val VERSION = "3"

    private const val NOBODY = -1

    fun encode(state: GameState): String = listOf(
        VERSION,
        state.current.name,
        state.lastRoll ?: 0,
        state.awaitingMove,
        state.failedRolls,
        state.owners.joinToString(",") { (it?.ordinal ?: NOBODY).toString() },
        state.pieces.flatten().joinToString(","),
    ).joinToString(";")

    /** Returns null for text that is damaged, from another version, or not a playable game. */
    fun decode(text: String): GameState? {
        val parts = text.split(";")
        if (parts.size != 7 || parts[0] != VERSION) return null

        val positions = parts[6].split(",").map { it.toIntOrNull() ?: return null }
        if (positions.size != COLOR_COUNT * PIECES_PER_COLOR) return null

        val state = GameState(
            pieces = positions.chunked(PIECES_PER_COLOR),
            current = PlayerColor.entries.find { it.name == parts[1] } ?: return null,
            lastRoll = (parts[2].toIntOrNull() ?: return null).takeIf { it != 0 },
            awaitingMove = parts[3].toBooleanStrictOrNull() ?: return null,
            failedRolls = parts[4].toIntOrNull() ?: return null,
            owners = parts[5].split(",").map { Player.entries.getOrNull(it.toIntOrNull() ?: return null) },
        )
        return state.takeIf(::isPlayable)
    }

    private fun areOwnersValid(owners: List<Player?>): Boolean {
        val players = owners.filterNotNull().distinct().sorted()
        if (owners.size != COLOR_COUNT || players.size !in PLAYER_COUNTS) return false
        if (players != Player.entries.take(players.size)) return false

        // The first colors of the players must lead to the same owners as in a new game.
        val colors = players.map { PlayerColor.entries[owners.indexOf(it)] }
        if (players.size == 2 && colors[0].opposite == colors[1]) return false
        return owners == newGame(colors).owners
    }

    private fun isPlayable(state: GameState): Boolean {
        val positionsAreValid = state.pieces.flatten().all { it in YARD..LAST_HOME }
        return positionsAreValid &&
            areOwnersValid(state.owners) &&
            state.playerOf(state.current) != null &&
            PlayerColor.entries.all { state.playerOf(it) != null || state.piecesOf(it).all { piece -> piece == YARD } } &&
            (state.lastRoll ?: 1) in 1..DIE_MAX &&
            state.failedRolls in 0 until MAX_TRIES &&
            !state.isFinished(state.current) &&
            state.winner == null &&
            (!state.awaitingMove || GameRules { 1 }.legalMoves(state).isNotEmpty())
    }
}

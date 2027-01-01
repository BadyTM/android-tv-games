package en.ludo.rules

/** Turns a game into a short text and back, so it can be stored between runs. */
object SavedGame {
    private const val VERSION = "5"

    fun encode(state: GameState): String = listOf(
        VERSION,
        state.current.name,
        state.lastRoll ?: 0,
        state.awaitingMove,
        state.failedRolls,
        state.playerCount,
        state.pieces.flatten().joinToString(","),
    ).joinToString(";")

    /** Returns null for text that is damaged, from another version, or not a playable game. */
    fun decode(text: String): GameState? {
        val parts = text.split(";")
        if (parts.size != 7 || parts[0] != VERSION) return null

        val playerCount = parts[5].toIntOrNull()?.takeIf { it in PLAYER_COUNTS } ?: return null
        val positions = parts[6].split(",").map { it.toIntOrNull() ?: return null }
        val seatCount = Board.of(playerCount).seatCount
        val pieceCount = positions.size / seatCount
        if (pieceCount !in PIECE_COUNTS || positions.size != seatCount * pieceCount) return null

        val state = GameState(
            pieces = positions.chunked(pieceCount),
            current = Seat.entries.find { it.name == parts[1] } ?: return null,
            lastRoll = (parts[2].toIntOrNull() ?: return null).takeIf { it != 0 },
            awaitingMove = parts[3].toBooleanStrictOrNull() ?: return null,
            failedRolls = parts[4].toIntOrNull() ?: return null,
            playerCount = playerCount,
        )
        return state.takeIf(::isPlayable)
    }

    private fun isPlayable(state: GameState): Boolean {
        val positionsAreValid = state.pieces.flatten().all { it in YARD..state.board.lastHome }
        return positionsAreValid &&
            state.playerOf(state.current) != null &&
            state.board.seats.all { state.playerOf(it) != null || state.piecesOf(it).all { piece -> piece == YARD } } &&
            (state.lastRoll ?: 1) in 1..DIE_MAX &&
            state.failedRolls in 0 until MAX_TRIES &&
            state.winner == null &&
            (!state.awaitingMove || GameRules { 1 }.legalMoves(state).isNotEmpty())
    }
}

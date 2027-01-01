package en.ludo.rules

/** Moving piece number [piece] of the current seat between two positions. */
data class Move(val piece: Int, val from: Int, val to: Int)

/** The rules from GAME_PLAN.md. Holds no game state, every call returns a new one. */
class GameRules(private val dice: Dice) {

    /** Rolls the die. If the roll cannot be used, the turn passes or the seat tries again. */
    fun roll(state: GameState): GameState {
        check(state.winner == null) { "The game is over" }
        check(!state.awaitingMove) { "A move must be made before the next roll" }

        val value = dice.roll()
        check(value in 1..DIE_MAX) { "Invalid roll $value" }

        val rolled = state.copy(lastRoll = value, awaitingMove = true)
        if (legalMoves(rolled).isNotEmpty()) return rolled

        val failedRolls = state.failedRolls + 1
        val mayTryAgain = !state.hasPieceOnTrack(state.current) && failedRolls < MAX_TRIES
        return if (mayTryAgain) {
            rolled.copy(awaitingMove = false, failedRolls = failedRolls)
        } else {
            passTurn(rolled)
        }
    }

    /** Moves the current seat can make with the last roll. Empty when it is time to roll. */
    fun legalMoves(state: GameState): List<Move> {
        val roll = state.lastRoll
        if (!state.awaitingMove || roll == null || state.winner != null) return emptyList()

        val positions = state.piecesOf(state.current)
        val lastHome = state.board.lastHome
        return positions.mapIndexedNotNull { piece, from ->
            targetOf(from, roll, lastHome)
                ?.takeUnless { it in positions } // Own pieces block the field.
                ?.let { Move(piece, from, it) }
        }
    }

    fun move(state: GameState, move: Move): GameState {
        require(move in legalMoves(state)) { "Illegal move $move" }

        val seat = state.current
        val board = state.board
        val field = if (board.isOnTrack(move.to)) board.trackField(seat, move.to) else null
        val pieces = board.seats.map { other ->
            state.piecesOf(other).mapIndexed { piece, position ->
                when {
                    other == seat && piece == move.piece -> move.to
                    // Own pieces block the field, so whoever stands there is an opponent.
                    field != null && board.isOnTrack(position) && board.trackField(other, position) == field -> YARD
                    else -> position
                }
            }
        }

        val moved = state.copy(pieces = pieces, awaitingMove = false, failedRolls = 0)
        return when {
            moved.winner != null -> moved
            state.lastRoll == DIE_MAX -> moved
            else -> passTurn(moved)
        }
    }

    private fun targetOf(from: Int, roll: Int, lastHome: Int): Int? = when {
        from == YARD -> if (roll == DIE_MAX) 0 else null
        from + roll <= lastHome -> from + roll
        else -> null
    }

    private fun passTurn(state: GameState): GameState {
        var next = state.board.next(state.current)
        while (state.playerOf(next) == null) next = state.board.next(next)
        return state.copy(current = next, awaitingMove = false, failedRolls = 0)
    }
}

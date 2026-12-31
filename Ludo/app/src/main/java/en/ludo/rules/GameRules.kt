package en.ludo.rules

/** Moving piece number [piece] of the current color between two positions. */
data class Move(val piece: Int, val from: Int, val to: Int)

/** The rules from GAME_PLAN.md. Holds no game state, every call returns a new one. */
class GameRules(private val dice: Dice) {

    /** Rolls the die. If the roll cannot be used, the turn passes or the color tries again. */
    fun roll(state: GameState): GameState {
        check(state.winner == null) { "The game is over" }
        check(!state.awaitingMove) { "A move must be made before the next roll" }

        val value = dice.roll()
        check(value in 1..DIE_MAX) { "Invalid roll $value" }

        val rolled = state.copy(lastRoll = value, awaitingMove = true)
        if (legalMoves(rolled).isNotEmpty()) return rolled

        val failedRolls = state.failedRolls + 1
        val mayTryAgain = value != DIE_MAX &&
            !state.hasPieceOnTrack(state.current) &&
            failedRolls < MAX_TRIES
        return if (mayTryAgain) {
            rolled.copy(awaitingMove = false, failedRolls = failedRolls)
        } else {
            passTurn(rolled)
        }
    }

    /** Moves the current color can make with the last roll. Empty when it is time to roll. */
    fun legalMoves(state: GameState): List<Move> {
        val roll = state.lastRoll
        if (!state.awaitingMove || roll == null || state.winner != null) return emptyList()

        return state.piecesOf(state.current).mapIndexedNotNull { piece, from ->
            targetOf(from, roll)
                ?.takeUnless { isBlocked(state, it) }
                ?.let { Move(piece, from, it) }
        }
    }

    fun move(state: GameState, move: Move): GameState {
        require(move in legalMoves(state)) { "Illegal move $move" }

        val color = state.current
        val field = if (isOnTrack(move.to)) trackField(color, move.to) else null
        val pieces = PlayerColor.entries.map { other ->
            state.piecesOf(other).mapIndexed { piece, position ->
                when {
                    other == color && piece == move.piece -> move.to
                    // Own pieces block the field, so whoever stands there is an opponent.
                    field != null && isOnTrack(position) && trackField(other, position) == field -> YARD
                    else -> position
                }
            }
        }

        val moved = state.copy(pieces = pieces, awaitingMove = false, failedRolls = 0)
        return when {
            moved.winner != null -> moved
            state.lastRoll == DIE_MAX && !moved.isFinished(color) -> moved
            else -> passTurn(moved)
        }
    }

    private fun targetOf(from: Int, roll: Int): Int? = when {
        from == YARD -> if (roll == DIE_MAX) 0 else null
        from + roll <= LAST_HOME -> from + roll
        else -> null
    }

    /** True when a piece of the current player, in either color, stands on the target. */
    private fun isBlocked(state: GameState, target: Int): Boolean {
        val color = state.current
        if (!isOnTrack(target)) return target in state.piecesOf(color)

        val field = trackField(color, target)
        return PlayerColor.entries.any { other ->
            other.player == color.player &&
                state.piecesOf(other).any { isOnTrack(it) && trackField(other, it) == field }
        }
    }

    private fun passTurn(state: GameState): GameState {
        var next = state.current.next
        while (state.isFinished(next)) next = next.next
        return state.copy(current = next, awaitingMove = false, failedRolls = 0)
    }

    private companion object {
        const val MAX_TRIES = 3
    }
}

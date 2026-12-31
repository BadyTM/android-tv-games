package en.ludo.ui

import en.ludo.rules.FIRST_HOME
import en.ludo.rules.GameState
import en.ludo.rules.Move
import en.ludo.rules.PlayerColor
import en.ludo.rules.YARD

/** Something that just happened in the game and is worth showing and hearing. */
sealed interface GameEvent {

    data class Rolled(val value: Int, val isUsable: Boolean) : GameEvent

    /** @property before the state in which the move was made */
    data class Moved(
        val before: GameState,
        val move: Move,
        val captured: CapturedPiece?,
        val isWin: Boolean,
    ) : GameEvent {
        /** Fields to walk over. Leaving the yard is a single step. */
        val stepCount: Int get() = if (move.from == YARD) 1 else move.to - move.from
        val reachesHome: Boolean get() = move.from < FIRST_HOME && move.to >= FIRST_HOME
    }
}

data class CapturedPiece(val color: PlayerColor, val piece: Int, val position: Int)

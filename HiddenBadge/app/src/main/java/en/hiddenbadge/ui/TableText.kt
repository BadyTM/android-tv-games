package en.hiddenbadge.ui

import android.content.Context
import en.hiddenbadge.R
import en.hiddenbadge.rules.CardKind
import en.hiddenbadge.rules.GameEvent
import en.hiddenbadge.rules.PublicView
import en.hiddenbadge.rules.Role
import en.hiddenbadge.rules.Side
import en.hiddenbadge.rules.face

/**
 * Sentences about the table, made only from what everybody may know.
 *
 * @param nameOf name of a player, counted from 0
 */
class TableText(private val context: Context, private val nameOf: (Int) -> String) {

    fun title(table: PublicView): String {
        val card = table.inPlay
        val target = card?.target
        val losing = table.waitingFor.find { table.players[it].lives == 0 }
        return when {
            table.winner != null -> winner(table, table.winner)
            losing != null -> text(R.string.table_last_life, nameOf(losing))
            card == null -> text(R.string.table_turn, nameOf(table.current))
            card.kind == CardKind.FIRE && target != null -> text(R.string.table_fire, nameOf(card.by), nameOf(target))
            card.kind == CardKind.DUEL && target != null -> text(R.string.table_duel, nameOf(card.by), nameOf(target))
            else -> text(R.string.event_played, nameOf(card.by), nameOf(card.kind))
        }
    }

    fun hint(table: PublicView): String = when {
        table.winner != null -> table.winners.joinToString { nameOf(it) }
        table.inPlay == null && table.waitingFor == listOf(table.current) && table.players[table.current].lives > 0 ->
            text(R.string.table_choosing)
        else -> text(R.string.table_waiting, table.waitingFor.joinToString { nameOf(it) })
    }

    /** Null for events that are not worth a line. */
    fun event(event: GameEvent): String? = when (event) {
        is GameEvent.Drew ->
            if (event.count == 1) text(R.string.event_drew_one, nameOf(event.player))
            else text(R.string.event_drew, nameOf(event.player), event.count)
        is GameEvent.Played -> {
            val target = event.target
            // Only Ducking Dale plays a Dodge.
            if (event.card.kind == CardKind.DODGE && target != null) text(R.string.event_fired_dodge, nameOf(event.player), nameOf(target))
            else if (target == null) text(R.string.event_played, nameOf(event.player), nameOf(event.card.kind))
            else text(R.string.event_played_on, nameOf(event.player), nameOf(event.card.kind), nameOf(target))
        }
        is GameEvent.Answered -> text(R.string.event_answered, nameOf(event.player), nameOf(event.card.kind))
        is GameEvent.Flipped -> text(flip(event), nameOf(event.player), event.card?.face ?: text(R.string.event_no_card))
        is GameEvent.TurnedUp -> text(R.string.event_turned_up, nameOf(event.player), event.cards[0].face, event.cards[1].face)
        is GameEvent.Revealed -> text(R.string.event_revealed, nameOf(event.player), event.card.face, nameOf(event.card.kind))
        is GameEvent.TookDiscard -> text(R.string.event_took_discard, nameOf(event.player), nameOf(event.card.kind))
        is GameEvent.Patched -> text(R.string.event_patched, nameOf(event.player))
        is GameEvent.LivesLost ->
            if (event.count == 1) text(R.string.event_lost_one, nameOf(event.player))
            else text(R.string.event_lost, nameOf(event.player), event.count)
        is GameEvent.LifeGained -> text(R.string.event_gained, nameOf(event.player))
        is GameEvent.BombPassed -> text(R.string.event_bomb_passed, nameOf(event.to))
        is GameEvent.Discarded ->
            if (event.cards.size == 1) text(R.string.event_discarded_one, nameOf(event.player), nameOf(event.cards[0].kind))
            else text(R.string.event_discarded, nameOf(event.player), event.cards.size)
        is GameEvent.Stolen -> {
            val card = event.card?.let { nameOf(it.kind) } ?: text(R.string.event_secret_card)
            text(R.string.event_stolen, nameOf(event.by), card, nameOf(event.from))
        }
        is GameEvent.Collected ->
            if (event.count == 1) text(R.string.event_collected_one, nameOf(event.by), nameOf(event.from))
            else text(R.string.event_collected, nameOf(event.by), nameOf(event.from), event.count)
        is GameEvent.TookFromMarket -> text(R.string.event_took, nameOf(event.player), nameOf(event.card.kind))
        GameEvent.DeckShuffled -> text(R.string.event_shuffled)
        is GameEvent.WentOut -> text(R.string.event_out, nameOf(event.player), nameOf(event.role))
        is GameEvent.TurnStarted, is GameEvent.TurnLost, is GameEvent.MarketOpened, is GameEvent.GameWon -> null
    }

    fun nameOf(kind: CardKind): String = text(kind.look.name)

    fun nameOf(role: Role): String = text(
        when (role) {
            Role.MARSHAL -> R.string.role_marshal
            Role.RANGER -> R.string.role_ranger
            Role.BANDIT -> R.string.role_bandit
            Role.DRIFTER -> R.string.role_drifter
        },
    )

    private fun winner(table: PublicView, side: Side): String = text(
        when (side) {
            // With four players there are no Rangers.
            Side.LAW -> if (table.winners.size > 1) R.string.won_law else R.string.won_marshal
            Side.BANDITS -> R.string.won_bandits
            Side.DRIFTER -> R.string.won_drifter
        },
    )

    private fun flip(event: GameEvent.Flipped): Int = when (event.reason) {
        CardKind.BOMB -> if (event.succeeded) R.string.event_bomb_good else R.string.event_bomb_bad
        CardKind.HANDCUFFS -> if (event.succeeded) R.string.event_handcuffs_good else R.string.event_handcuffs_bad
        else -> if (event.succeeded) R.string.event_trough_good else R.string.event_trough_bad
    }

    private fun text(id: Int, vararg values: Any): String = context.getString(id, *values)
}

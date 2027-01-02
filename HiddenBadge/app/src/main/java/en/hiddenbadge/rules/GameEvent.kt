package en.hiddenbadge.rules

/** What happened during an action, in order. Show it only through [visibleTo]. */
sealed interface GameEvent {
    data class TurnStarted(val player: Int) : GameEvent

    /** [cards] are null for those who may not see them. */
    data class Drew(val player: Int, val count: Int, val cards: List<Card>?) : GameEvent
    data class Played(val player: Int, val card: Card, val target: Int?) : GameEvent

    /** A card discarded to dodge, in an Ambush or a Duel, or to save the last life. */
    data class Answered(val player: Int, val card: Card) : GameEvent

    /** A flip for [reason], which is equipment of [player]. [card] is null when there was none left. */
    data class Flipped(val player: Int, val reason: CardKind, val card: Card?, val succeeded: Boolean) : GameEvent

    /** Two-Coin Tobias flipped two cards. [Flipped] with the one that counts follows. */
    data class TurnedUp(val player: Int, val cards: List<Card>) : GameEvent

    /** Madame Vesper shows the second card of her draw. */
    data class Revealed(val player: Int, val card: Card) : GameEvent

    /** Grit Callahan took the top discard. */
    data class TookDiscard(val player: Int, val card: Card) : GameEvent

    /** Scrap Hattie traded [cards] for a life. [LifeGained] follows. */
    data class Patched(val player: Int, val cards: List<Card>) : GameEvent
    data class LivesLost(val player: Int, val count: Int) : GameEvent
    data class LifeGained(val player: Int) : GameEvent
    data class TurnLost(val player: Int) : GameEvent
    data class BombPassed(val from: Int, val to: Int) : GameEvent
    data class Discarded(val player: Int, val cards: List<Card>) : GameEvent

    /** [card] is null for those who may not see it. */
    data class Stolen(val by: Int, val from: Int, val card: Card?, val fromHand: Boolean) : GameEvent

    /** [by] got all cards of [from], who is out. [cards] are null for those who may not see them. */
    data class Collected(val by: Int, val from: Int, val count: Int, val cards: List<Card>?) : GameEvent
    data class MarketOpened(val cards: List<Card>) : GameEvent
    data class TookFromMarket(val player: Int, val card: Card) : GameEvent
    data object DeckShuffled : GameEvent
    data class WentOut(val player: Int, val role: Role) : GameEvent
    data class GameWon(val side: Side) : GameEvent
}

/** The event as [viewer] may see it. Null is the TV or a phone without a player. */
fun GameEvent.visibleTo(viewer: Int?): GameEvent = when (this) {
    is GameEvent.Drew -> if (viewer == player) this else copy(cards = null)
    is GameEvent.Stolen -> if (!fromHand || viewer == by || viewer == from) this else copy(card = null)
    is GameEvent.Collected -> if (viewer == by || viewer == from) this else copy(cards = null)
    else -> this
}

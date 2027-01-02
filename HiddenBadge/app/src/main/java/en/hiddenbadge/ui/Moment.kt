package en.hiddenbadge.ui

import en.hiddenbadge.rules.Card
import en.hiddenbadge.rules.CardKind
import en.hiddenbadge.rules.GameEvent
import en.hiddenbadge.rules.PublicView

enum class Sound { CARD, FLIP, SHOT, DODGE, HIT, HEAL, EXPLOSION, OUT, TURN, WIN }

/** One thing that happened and the table right after it. Only what everybody may know. */
data class Moment(val event: GameEvent, val table: PublicView)

/** Where a card flies from or to. */
sealed interface Place {
    data object Middle : Place
    data object Deck : Place
    data object Discard : Place
    data class Player(val index: Int) : Place
}

/**
 * How the TV shows a [GameEvent].
 *
 * @property time in milliseconds, long enough to read the sentence
 * @property cards at most two, null is a card that nobody may see
 * @property isFlip the suit and value matter, not what the card does
 * @property hurt a player whose box shakes
 */
data class MomentLook(
    val sound: Sound,
    val time: Long = 1400,
    val from: Place = Place.Middle,
    val to: Place = Place.Middle,
    val cards: List<Card?> = emptyList(),
    val isFlip: Boolean = false,
    val hurt: Int? = null,
)

val GameEvent.look: MomentLook
    get() = when (this) {
        is GameEvent.Drew ->
            MomentLook(Sound.CARD, 1000, Place.Deck, Place.Player(player), if (count == 0) emptyList() else listOf(null))
        is GameEvent.Played -> {
            val isShot = card.kind == CardKind.FIRE || card.kind == CardKind.DODGE || card.kind == CardKind.CROSSFIRE
            MomentLook(if (isShot) Sound.SHOT else Sound.CARD, 1600, Place.Player(player), cards = listOf(card))
        }
        is GameEvent.Answered -> {
            val sound = when (card.kind) {
                CardKind.DODGE -> Sound.DODGE
                CardKind.FIRE -> Sound.SHOT
                else -> Sound.CARD
            }
            MomentLook(sound, from = Place.Player(player), cards = listOf(card))
        }
        is GameEvent.Flipped -> {
            val isExplosion = reason == CardKind.BOMB && !succeeded
            MomentLook(if (isExplosion) Sound.EXPLOSION else Sound.FLIP, 2000, Place.Deck, cards = listOfNotNull(card), isFlip = true)
        }
        is GameEvent.TurnedUp -> MomentLook(Sound.FLIP, 1800, Place.Deck, cards = cards, isFlip = true)
        is GameEvent.Revealed -> MomentLook(Sound.FLIP, 1600, Place.Deck, cards = listOf(card), isFlip = true)
        is GameEvent.TookDiscard -> MomentLook(Sound.CARD, from = Place.Discard, to = Place.Player(player), cards = listOf(card))
        is GameEvent.TookFromMarket -> MomentLook(Sound.CARD, 1000, to = Place.Player(player), cards = listOf(card))
        is GameEvent.Stolen -> MomentLook(Sound.CARD, from = Place.Player(from), to = Place.Player(by), cards = listOf(card))
        is GameEvent.Collected -> MomentLook(Sound.CARD, from = Place.Player(from), to = Place.Player(by), cards = listOf(null))
        is GameEvent.Discarded ->
            MomentLook(Sound.CARD, from = Place.Player(player), to = Place.Discard, cards = listOf(cards.singleOrNull()))
        is GameEvent.Patched -> MomentLook(Sound.HEAL, from = Place.Player(player), to = Place.Discard, cards = cards)
        is GameEvent.LivesLost -> MomentLook(Sound.HIT, 1200, hurt = player)
        is GameEvent.LifeGained -> MomentLook(Sound.HEAL, 1000)
        is GameEvent.WentOut -> MomentLook(Sound.OUT, 2400, hurt = player)
        is GameEvent.BombPassed, GameEvent.DeckShuffled, is GameEvent.TurnStarted, is GameEvent.TurnLost,
        is GameEvent.MarketOpened, is GameEvent.GameWon,
        -> MomentLook(Sound.CARD, 1200)
    }

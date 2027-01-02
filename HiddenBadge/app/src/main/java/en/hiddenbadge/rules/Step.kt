package en.hiddenbadge.rules

/**
 * One thing that is still to happen, see [GameState.agenda]. Players are numbers of their seats.
 *
 * [player] is whom the step is about, null when it belongs to the turn as a whole.
 */
sealed interface Step {
    val player: Int? get() = null

    data object CheckBomb : Step
    data object CheckHandcuffs : Step
    data object Draw : Step
    data object CloseMarket : Step
    data object NextTurn : Step

    /** A Fire card or Crossfire reaches [player]. The Water Trough comes before the question. */
    data class Shot(override val player: Int, val by: Int, val kind: CardKind) : Step
}

/**
 * An open decision. The game waits while one is on top of the agenda.
 *
 * It holds only what everybody may know, so it must never depend on the cards in a hand.
 */
sealed interface Question : Step {
    override val player: Int

    /** Doc Marigold may take the first card of the turn from a hand, Grit Callahan the top discard. */
    data class DrawFirst(override val player: Int) : Question

    /** Penny Ledger returns one of [GameState.peeked] to the deck. */
    data class PutBack(override val player: Int) : Question
    data class PlayCards(override val player: Int) : Question

    /** Too many cards at the end of the turn. Asked again after each discarded card. */
    data class DiscardExtra(override val player: Int) : Question

    /**
     * Two-Coin Tobias picks one of two flipped cards. Not asked when both mean the same.
     *
     * @property reason equipment that the cards were flipped for
     */
    data class PickFlip(override val player: Int, val reason: CardKind, val first: Card, val second: Card) : Question

    /**
     * @property kind Fire or Crossfire
     * @property dodges how many Dodges stop it. They are played together
     */
    data class DodgeShot(override val player: Int, val by: Int, val kind: CardKind, val dodges: Int = 1) : Question
    data class AnswerAmbush(override val player: Int, val by: Int) : Question
    data class AnswerDuel(override val player: Int, val opponent: Int, val startedBy: Int) : Question
    data class TakeFromMarket(override val player: Int) : Question

    /**
     * The last life is lost. Asked again after each Cola.
     *
     * @property by who is responsible, if anybody
     * @property lost how many lives were lost at once
     */
    data class SaveLife(override val player: Int, val by: Int?, val lost: Int = 1) : Question
}

/** True when no card is being played. Only then may powers that wait for it be used. */
val Step.isBetweenCards: Boolean
    get() = when (this) {
        Step.CheckBomb, Step.CheckHandcuffs, Step.Draw, Step.NextTurn,
        is Question.DrawFirst, is Question.PutBack, is Question.PlayCards, is Question.DiscardExtra,
        -> true
        Step.CloseMarket, is Step.Shot, is Question.PickFlip, is Question.DodgeShot, is Question.AnswerAmbush,
        is Question.AnswerDuel, is Question.TakeFromMarket, is Question.SaveLife,
        -> false
    }

/** Why a card cannot be used in an open decision. */
enum class Refusal {
    /** The card does not fit the question, or it is a Dodge in one's own turn. */
    NOT_AN_ANSWER,

    /** The one Fire card of the turn was played. */
    ALREADY_FIRED,

    /** It takes two Dodges and there is only one. */
    NEEDS_TWO,

    /** There is nobody it could be played on. */
    NO_TARGET,

    /** The same equipment is already on the table. */
    ALREADY_HAS_IT,
}

/** An answer to a [Question]. Scrap Hattie may also use [ChooseTwo] when nobody asks her. */
sealed interface Action {
    /**
     * Plays a card in one's own turn.
     *
     * @property loot for Pickpocket and Sabotage a card on the table of [target], or null for
     * a random one from the hand
     */
    data class Play(val card: Card, val target: Int? = null, val loot: Card? = null) : Action

    /** Takes a random card from the hand of [target] instead of the deck. */
    data class DrawFrom(val target: Int) : Action

    /** Discards a card from the hand as an answer, takes an open one, puts one back on the deck or picks a flip. */
    data class Choose(val card: Card) : Action

    /** Discards two cards from the hand: two Dodges against Iron Greta, or any two of Scrap Hattie for 1 life. */
    data class ChooseTwo(val first: Card, val second: Card) : Action

    /** Ends the turn, draws from the deck, or gives up: takes the hit, loses the Duel, does not save the last life. */
    data object Pass : Action
}

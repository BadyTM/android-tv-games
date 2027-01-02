package en.hiddenbadge.rules

/**
 * What everybody sees of one player.
 *
 * @property character null only in tests
 * @property role null while it is secret, which ends when the player is out or the game is over
 * @property distance from the player on turn, null for that player and for those who are out
 */
data class PublicPlayer(
    val character: Character?,
    val role: Role?,
    val lives: Int,
    val maxLives: Int,
    val handCount: Int,
    val table: List<Card>,
    val reach: Int,
    val distance: Int?,
    val isOut: Boolean,
)

/** The card that the open decision is about. */
data class CardInPlay(val kind: CardKind, val by: Int, val target: Int?)

/**
 * What the TV draws and every phone gets. Contains nothing secret.
 *
 * @property waitingFor players who have an open decision, nothing more about it
 * @property deckCount also counts cards that Penny Ledger is looking at
 * @property winners players who have won, also those who are out
 */
data class PublicView(
    val players: List<PublicPlayer>,
    val current: Int,
    val waitingFor: List<Int>,
    val inPlay: CardInPlay?,
    val deckCount: Int,
    val discardCount: Int,
    val discardTop: Card?,
    val market: List<Card>,
    val winner: Side?,
    val winners: List<Int>,
)

/**
 * What one player may know on top of [PublicView].
 *
 * @property question the open decision of this player, null when the game waits for somebody else
 * @property number has to be sent back with the action, null when there is none to choose from
 * @property peeked cards from the top of the deck, one of which has to go back
 * @property refusals why cards of the hand cannot be used in the open decision. Empty without one
 * @property distances how far this player sees the others, by seat. Null for those who are out and for oneself
 * @property missingLives how many lives are needed to stay in the game, zero when none
 */
data class PlayerView(
    val player: Int,
    val role: Role,
    val hand: List<Card>,
    val peeked: List<Card>,
    val question: Question?,
    val number: Int?,
    val actions: List<Action>,
    val refusals: Map<Card, Refusal>,
    val distances: List<Int?>,
    val missingLives: Int,
)

fun GameState.publicView(): PublicView {
    val distances = distancesFrom(current)
    return PublicView(
        players = players.mapIndexed { seat, it ->
            PublicPlayer(
                character = it.character,
                role = it.role.takeIf { _ -> it.role == Role.MARSHAL || it.isOut || winner != null },
                lives = maxOf(0, it.lives),
                maxLives = it.maxLives,
                handCount = it.hand.size,
                table = it.table,
                reach = it.reach,
                distance = distances[seat],
                isOut = it.isOut,
            )
        },
        current = current,
        waitingFor = questions.map { it.player },
        inPlay = questions.firstOrNull()?.let(::cardInPlay),
        deckCount = deck.size + peeked.size,
        discardCount = discard.size,
        discardTop = discard.lastOrNull(),
        market = market,
        winner = winner,
        winners = players.indices.filter { winner != null && players[it].role.side == winner },
    )
}

fun GameRules.playerView(state: GameState, player: Int): PlayerView {
    val question = state.questions.find { it.player == player }
    val me = state.players[player]
    val actions = legalActions(state, player)
    return PlayerView(
        player = player,
        role = me.role,
        hand = me.hand,
        peeked = if (question is Question.PutBack) state.peeked else emptyList(),
        question = question,
        number = state.numberFor(player).takeIf { actions.isNotEmpty() },
        actions = actions,
        refusals = refusals(state, player),
        distances = state.distancesFrom(player),
        missingLives = if (question is Question.SaveLife) 1 - me.lives else 0,
    )
}

private fun GameState.distancesFrom(player: Int): List<Int?> = players.indices.map { other ->
    if (other == player || players[player].isOut || players[other].isOut) null else distance(player, other)
}

private fun GameState.cardInPlay(question: Question): CardInPlay? = when (question) {
    is Question.DodgeShot -> CardInPlay(question.kind, question.by, question.player)
    // For a trough, the shot is under it.
    is Question.PickFlip -> (agenda.getOrNull(1) as? Question.DodgeShot)?.let(::cardInPlay)
    is Question.AnswerAmbush -> CardInPlay(CardKind.AMBUSH, question.by, question.player)
    is Question.AnswerDuel -> {
        val challenged = if (question.player == question.startedBy) question.opponent else question.player
        CardInPlay(CardKind.DUEL, question.startedBy, challenged)
    }
    is Question.TakeFromMarket -> CardInPlay(CardKind.MARKET_DAY, current, null)
    is Question.DrawFirst, is Question.PutBack, is Question.PlayCards, is Question.DiscardExtra, is Question.SaveLife -> null
}

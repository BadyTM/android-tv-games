package en.hiddenbadge.rules

const val BOMB_DAMAGE = 3

/**
 * The state after an action and what happened on the way to it.
 *
 * @property states the state right after each of [events], so that they can be shown one by one
 */
data class Outcome(val state: GameState, val events: List<GameEvent>, val states: List<GameState>)

/** The rules from GAME_PLAN.md. Holds no game state, every call returns a new one. */
class GameRules(private val chance: Chance) {

    fun newGame(playerCount: Int): Outcome {
        var deck = chance.shuffle(ALL_CARDS)
        val roles = chance.shuffle(Role.forPlayers(playerCount))
        val players = roles.zip(chance.shuffle(Character.entries)) { role, character ->
            val lives = character.lives + if (role == Role.MARSHAL) 1 else 0
            PlayerState(role, lives, hand = deck.take(lives), character = character).also { deck = deck.drop(lives) }
        }
        val marshal = players.indexOfFirst { it.role == Role.MARSHAL }
        return Resolver(GameState(players, marshal, deck), chance).start()
    }

    /** Everything [player] may do now. Almost always empty when the game does not wait for them. */
    fun legalActions(state: GameState, player: Int): List<Action> {
        val answers = state.questions.find { it.player == player }?.let { answersTo(it, state) }.orEmpty()
        return if (state.mayPatch(player)) pairsOf(state.players[player].hand) + answers else answers
    }

    private fun answersTo(question: Question, state: GameState): List<Action> {
        val player = question.player
        val me = state.players[player]
        val hand = me.hand
        fun answerWith(kind: CardKind) = hand.filter { me.canUse(it, kind) }.map(Action::Choose) + Action.Pass
        return when (question) {
            is Question.DrawFirst -> {
                val offered = if (me.character == Character.GRIT_CALLAHAN) {
                    listOfNotNull(state.discard.lastOrNull()).map(Action::Choose)
                } else {
                    state.othersFrom(player).filter { state.players[it].hand.isNotEmpty() }.map(Action::DrawFrom)
                }
                offered + Action.Pass
            }
            is Question.PutBack -> state.peeked.map(Action::Choose)
            is Question.PlayCards -> hand.flatMap { playsOf(state, player, it) } + Action.Pass
            is Question.DiscardExtra -> hand.map(Action::Choose)
            is Question.PickFlip -> listOf(question.first, question.second).map(Action::Choose)
            is Question.DodgeShot ->
                if (question.dodges == 1) {
                    answerWith(CardKind.DODGE)
                } else {
                    pairsOf(hand.filter { me.canUse(it, CardKind.DODGE) }) + Action.Pass
                }
            is Question.AnswerAmbush, is Question.AnswerDuel -> answerWith(CardKind.FIRE)
            is Question.TakeFromMarket -> state.market.map(Action::Choose)
            // With two players left a Cola gives nothing.
            is Question.SaveLife -> if (state.alive.size > 2) answerWith(CardKind.COLA) else listOf(Action.Pass)
        }
    }

    private fun pairsOf(cards: List<Card>): List<Action.ChooseTwo> =
        cards.flatMapIndexed { index, first -> cards.drop(index + 1).map { Action.ChooseTwo(first, it) } }

    /** Why [player] cannot use some cards of their hand in the open decision. Says nothing about trading them for a life. */
    fun refusals(state: GameState, player: Int): Map<Card, Refusal> {
        val question = state.questions.find { it.player == player } ?: return emptyMap()
        val usable = answersTo(question, state).flatMap {
            when (it) {
                is Action.Play -> listOf(it.card)
                is Action.Choose -> listOf(it.card)
                is Action.ChooseTwo -> listOf(it.first, it.second)
                is Action.DrawFrom, Action.Pass -> emptyList()
            }
        }
        val me = state.players[player]
        return (me.hand - usable.toSet()).associateWith { card ->
            when {
                question is Question.DodgeShot && me.canUse(card, CardKind.DODGE) -> Refusal.NEEDS_TWO
                question !is Question.PlayCards -> Refusal.NOT_AN_ANSWER
                card.kind == CardKind.DODGE && !me.canUse(card, CardKind.FIRE) -> Refusal.NOT_AN_ANSWER
                me.canUse(card, CardKind.FIRE) && !mayFire(state, player) -> Refusal.ALREADY_FIRED
                card.kind.isEquipment && card.kind != CardKind.HANDCUFFS -> Refusal.ALREADY_HAS_IT
                else -> Refusal.NO_TARGET
            }
        }
    }

    /**
     * Does [action] of [player] and everything that follows, until the next decision.
     *
     * @param number [PlayerView.number] that the player saw, so that a late or double tap is refused
     */
    fun act(state: GameState, player: Int, number: Int, action: Action): Outcome {
        require(number == state.numberFor(player)) { "Decision $number is not open" }
        // The message must not say which card it was.
        require(action in legalActions(state, player)) { "Illegal action of player $player" }
        val question = state.questions.find { it.player == player }
        if (question != null) return Resolver(state, chance).answer(question, action)

        val outcome = Resolver(state, chance).patchOutOfTurn(player, action as Action.ChooseTwo)
        val asked = state.questions.single().player
        val isSame = legalActions(state, asked) == legalActions(outcome.state, asked)
        return if (isSame) outcome.copy(state = outcome.state.copy(questionNumber = state.questionNumber)) else outcome
    }

    /** [player] has to go home. They are out with nobody responsible. */
    fun leave(state: GameState, player: Int): Outcome {
        require(state.winner == null) { "The game is over" }
        require(player in state.alive) { "Player $player is not in the game" }
        return Resolver(state, chance).leave(player)
    }

    private fun mayFire(state: GameState, player: Int): Boolean =
        state.firesPlayed == 0 ||
            state.players[player].run { has(CardKind.TWIN_PISTOLS) || character == Character.QUICKDRAW_QUINN }

    private fun playsOf(state: GameState, player: Int, card: Card): List<Action.Play> {
        val me = state.players[player]
        val others = state.othersFrom(player)
        fun at(targets: List<Int>) = targets.map { Action.Play(card, it) }
        fun lootOf(targets: List<Int>) = targets.flatMap { target ->
            val fromHand = if (state.players[target].hand.isEmpty()) emptyList() else listOf(null)
            (fromHand + state.players[target].table).map { Action.Play(card, target, it) }
        }
        return when (card.kind) {
            CardKind.FIRE, CardKind.DODGE ->
                if (me.canUse(card, CardKind.FIRE) && mayFire(state, player)) at(others.filter { state.distance(player, it) <= me.reach }) else emptyList()
            CardKind.PICKPOCKET -> lootOf(others.filter { state.distance(player, it) == 1 })
            CardKind.SABOTAGE -> lootOf(others)
            CardKind.DUEL -> at(others)
            CardKind.HANDCUFFS ->
                at(others.filter { it != state.marshal && !state.players[it].has(CardKind.HANDCUFFS) })
            CardKind.SKITTISH_HORSE, CardKind.SPYGLASS, CardKind.WATER_TROUGH, CardKind.BOMB ->
                if (me.has(card.kind)) emptyList() else listOf(Action.Play(card))
            // A weapon replaces the old one, even one with the same name.
            else -> listOf(Action.Play(card))
        }
    }
}

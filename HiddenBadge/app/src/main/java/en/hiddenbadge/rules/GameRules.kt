package en.hiddenbadge.rules

const val BOMB_DAMAGE = 3

/** The state after an action and what happened on the way to it. */
data class Outcome(val state: GameState, val events: List<GameEvent>)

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

    /** Everything [player] may do now. Empty when the game does not wait for them. */
    fun legalActions(state: GameState, player: Int): List<Action> {
        val question = state.questions.find { it.player == player } ?: return emptyList()
        val hand = state.players[player].hand
        fun answerWith(kind: CardKind) = hand.filter { it.kind == kind }.map(Action::Choose) + Action.Pass
        return when (question) {
            is Question.DrawFirst ->
                state.othersFrom(player).filter { state.players[it].hand.isNotEmpty() }.map(Action::DrawFrom) + Action.Pass
            is Question.PutBack -> state.peeked.map(Action::Choose)
            is Question.PlayCards -> hand.flatMap { playsOf(state, player, it) } + Action.Pass
            is Question.DiscardExtra -> hand.map(Action::Choose)
            is Question.DodgeShot -> answerWith(CardKind.DODGE)
            is Question.AnswerAmbush, is Question.AnswerDuel -> answerWith(CardKind.FIRE)
            is Question.TakeFromMarket -> state.market.map(Action::Choose)
            is Question.SaveLife -> answerWith(CardKind.COLA)
        }
    }

    /** Why [player] cannot use some cards of their hand in the open decision. */
    fun refusals(state: GameState, player: Int): Map<Card, Refusal> {
        val question = state.questions.find { it.player == player } ?: return emptyMap()
        val usable = legalActions(state, player).mapNotNull {
            when (it) {
                is Action.Play -> it.card
                is Action.Choose -> it.card
                is Action.DrawFrom, Action.Pass -> null
            }
        }
        return (state.players[player].hand - usable.toSet()).associateWith { card ->
            when {
                question !is Question.PlayCards || card.kind == CardKind.DODGE -> Refusal.NOT_AN_ANSWER
                card.kind == CardKind.FIRE && !mayFire(state, player) -> Refusal.ALREADY_FIRED
                card.kind.isEquipment && card.kind != CardKind.HANDCUFFS -> Refusal.ALREADY_HAS_IT
                else -> Refusal.NO_TARGET
            }
        }
    }

    /**
     * Does [action] of [player] and everything that follows, until the next decision.
     *
     * @param questionNumber the decision that is answered, so that a late or double tap is refused
     */
    fun act(state: GameState, player: Int, questionNumber: Int, action: Action): Outcome {
        require(questionNumber == state.questionNumber) { "Decision $questionNumber is not open" }
        // The message must not say which card it was.
        require(action in legalActions(state, player)) { "Illegal action of player $player" }
        return Resolver(state, chance).answer(state.questions.first { it.player == player }, action)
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
            CardKind.DODGE -> emptyList()
            CardKind.FIRE ->
                if (mayFire(state, player)) at(others.filter { state.distance(player, it) <= me.reach }) else emptyList()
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

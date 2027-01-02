package en.hiddenbadge.rules

/** Turns a game into a text and back, so it can be stored after every action. The text has all the secrets. */
object SavedGame {
    private const val VERSION = "3"
    private const val NOBODY = "-"

    fun encode(state: GameState): String = listOf(
        VERSION,
        state.current,
        state.firesPlayed,
        state.questionNumber,
        encodeCards(state.deck),
        encodeCards(state.discard),
        encodeCards(state.market),
        state.agenda.joinToString(",", transform = ::encodeStep),
        state.players.joinToString("/") {
            listOf(it.role, it.maxLives, it.lives, it.isOut, encodeCards(it.hand), encodeCards(it.table))
                .plus(it.character ?: NOBODY).joinToString(":")
        },
        encodeCards(state.peeked),
        state.changeNumber,
    ).joinToString(";")

    /** Returns null for text that is damaged, from another version, or not a playable game. */
    fun decode(text: String): GameState? = try {
        decodeParts(text.split(";")).takeIf(::isPlayable)
    } catch (_: IllegalArgumentException) {
        null // Includes NumberFormatException.
    }

    private fun decodeParts(parts: List<String>): GameState {
        require(parts.size == 11 && parts[0] == VERSION)
        return GameState(
            current = parts[1].toInt(),
            firesPlayed = parts[2].toInt(),
            questionNumber = parts[3].toInt(),
            deck = decodeCards(parts[4]),
            discard = decodeCards(parts[5]),
            market = decodeCards(parts[6]),
            agenda = parts[7].split(",").map(::decodeStep),
            players = parts[8].split("/").map(::decodePlayer),
            peeked = decodeCards(parts[9]),
            changeNumber = parts[10].toInt(),
        )
    }

    private fun decodePlayer(text: String): PlayerState {
        val parts = text.split(":")
        require(parts.size == 7)
        return PlayerState(
            role = Role.valueOf(parts[0]),
            maxLives = parts[1].toInt(),
            lives = parts[2].toInt(),
            isOut = requireNotNull(parts[3].toBooleanStrictOrNull()),
            hand = decodeCards(parts[4]),
            table = decodeCards(parts[5]),
            character = if (parts[6] == NOBODY) null else Character.valueOf(parts[6]),
        )
    }

    /** Cards are saved as their places in [ALL_CARDS]. Change [VERSION] when that list changes. */
    private fun encodeCards(cards: List<Card>): String = cards.joinToString(",") { "${ALL_CARDS.indexOf(it)}" }

    private fun decodeCards(text: String): List<Card> =
        if (text.isEmpty()) emptyList() else text.split(",").map { cardAt(it.toInt()) }

    private fun cardAt(index: Int): Card = requireNotNull(ALL_CARDS.getOrNull(index))

    private fun encodeStep(step: Step): String = when (step) {
        Step.CheckBomb -> "bomb"
        Step.CheckHandcuffs -> "handcuffs"
        Step.Draw -> "draw"
        Step.CloseMarket -> "close"
        Step.NextTurn -> "next"
        is Step.Shot -> "shot:${step.player}:${step.by}:${step.kind}"
        is Question.DrawFirst -> "first:${step.player}"
        is Question.PutBack -> "back:${step.player}"
        is Question.PlayCards -> "play:${step.player}"
        is Question.DiscardExtra -> "discard:${step.player}"
        is Question.PickFlip ->
            "flip:${step.player}:${ALL_CARDS.indexOf(step.first)}:${step.reason}:${ALL_CARDS.indexOf(step.second)}"
        is Question.DodgeShot -> "dodge:${step.player}:${step.by}:${step.kind}:${step.dodges}"
        is Question.AnswerAmbush -> "ambush:${step.player}:${step.by}"
        is Question.AnswerDuel -> "duel:${step.player}:${step.opponent}:${step.startedBy}"
        is Question.TakeFromMarket -> "market:${step.player}"
        is Question.SaveLife -> "save:${step.player}:${step.by ?: NOBODY}:${step.lost}"
    }

    private fun decodeStep(text: String): Step {
        val parts = text.split(":")
        fun seat(index: Int): Int = requireNotNull(parts.getOrNull(index)).toInt()
        fun kind(): CardKind = CardKind.valueOf(requireNotNull(parts.getOrNull(3)))
        val step = when (parts[0]) {
            "bomb" -> Step.CheckBomb
            "handcuffs" -> Step.CheckHandcuffs
            "draw" -> Step.Draw
            "close" -> Step.CloseMarket
            "next" -> Step.NextTurn
            "shot" -> Step.Shot(seat(1), seat(2), kind())
            "first" -> Question.DrawFirst(seat(1))
            "back" -> Question.PutBack(seat(1))
            "play" -> Question.PlayCards(seat(1))
            "discard" -> Question.DiscardExtra(seat(1))
            "flip" -> Question.PickFlip(seat(1), kind(), cardAt(seat(2)), cardAt(seat(4)))
            "dodge" -> Question.DodgeShot(seat(1), seat(2), kind(), dodges = seat(4))
            "ambush" -> Question.AnswerAmbush(seat(1), seat(2))
            "duel" -> Question.AnswerDuel(seat(1), seat(2), seat(3))
            "market" -> Question.TakeFromMarket(seat(1))
            "save" -> Question.SaveLife(seat(1), if (parts.getOrNull(2) == NOBODY) null else seat(2), lost = seat(3))
            else -> throw IllegalArgumentException("Unknown step")
        }
        require(encodeStep(step) == text)
        return step
    }

    private fun isPlayable(state: GameState): Boolean {
        val players = state.players
        val cards = state.deck + state.discard + state.market + state.peeked + players.flatMap { it.hand + it.table }
        return players.size in PLAYER_COUNTS &&
            players.map { it.role }.sorted() == Role.forPlayers(players.size).sorted() &&
            players.mapNotNull { it.character }.run { toSet().size == size } &&
            cards.size == ALL_CARDS.size && cards.toSet().size == ALL_CARDS.size &&
            state.current in players.indices &&
            state.firesPlayed >= 0 &&
            state.questionNumber <= state.changeNumber &&
            state.winner == null &&
            players.all(::isPlayerValid) &&
            isAgendaValid(state)
    }

    private fun isPlayerValid(player: PlayerState): Boolean {
        val kinds = player.table.map { it.kind }
        return player.maxLives > 0 &&
            player.lives <= player.maxLives &&
            kinds.all { it.isEquipment } && kinds.toSet().size == kinds.size && kinds.count { it.isWeapon } <= 1 &&
            (!player.isOut || player.lives == 0 && player.hand.isEmpty() && kinds.isEmpty())
    }

    private fun isAgendaValid(state: GameState): Boolean {
        val question = state.agenda.first() as? Question ?: return false
        val losingLastLife = state.alive.filter { state.players[it].lives < 1 }
        val isQuestionValid = when (question) {
            is Question.PutBack -> state.peeked.isNotEmpty()
            is Question.DiscardExtra -> state.players.getOrNull(question.player)?.run { hand.size > lives } == true
            is Question.TakeFromMarket -> state.market.isNotEmpty()
            is Question.SaveLife ->
                state.alive.size > 2 || state.players.getOrNull(question.player)?.character == Character.SCRAP_HATTIE
            is Question.PickFlip ->
                if (question.reason == CardKind.WATER_TROUGH) {
                    (state.agenda.getOrNull(1) as? Question.DodgeShot)?.player == question.player
                } else {
                    question.player == state.current
                }
            else -> true
        }
        return isQuestionValid &&
            state.agenda.indexOf(Step.NextTurn) == state.agenda.lastIndex &&
            (state.peeked.isEmpty() || question is Question.PutBack) &&
            (state.market.isEmpty() || Step.CloseMarket in state.agenda) &&
            losingLastLife == listOfNotNull((question as? Question.SaveLife)?.player) &&
            state.agenda.all { isStepValid(state, it) }
    }

    private fun isStepValid(state: GameState, step: Step): Boolean {
        fun areOpponents(one: Int, other: Int) = one != other && one in state.alive && other in state.alive
        fun isShot(kind: CardKind) = kind == CardKind.FIRE || kind == CardKind.CROSSFIRE
        return when (step) {
            is Step.Shot -> areOpponents(step.player, step.by) && isShot(step.kind)
            is Question.PickFlip ->
                step.player in state.alive && state.players[step.player].has(step.reason) &&
                    step.reason in listOf(CardKind.BOMB, CardKind.HANDCUFFS, CardKind.WATER_TROUGH) &&
                    state.discard.containsAll(listOf(step.first, step.second)) && step.first != step.second
            is Question.DodgeShot -> areOpponents(step.player, step.by) && isShot(step.kind) && step.dodges in 1..2
            is Question.AnswerAmbush -> areOpponents(step.player, step.by)
            is Question.AnswerDuel ->
                areOpponents(step.player, step.opponent) && step.startedBy in listOf(step.player, step.opponent)
            is Question.DrawFirst -> step.player == state.current && step.player in state.alive
            is Question.PutBack -> step.player == state.current && step.player in state.alive
            is Question.PlayCards -> step.player == state.current && step.player in state.alive
            is Question.DiscardExtra -> step.player == state.current && step.player in state.alive
            is Question.TakeFromMarket -> step.player in state.alive
            // Whoever is responsible may have left in the meantime.
            is Question.SaveLife -> step.player in state.alive && (step.by == null || step.by in state.players.indices) &&
                step.lost in 1..BOMB_DAMAGE
            else -> true
        }
    }
}

package en.hiddenbadge.rules

/** Carries out one action and the steps after it. Used once, then thrown away. */
internal class Resolver(private var state: GameState, private val chance: Chance) {
    private val events = mutableListOf<GameEvent>()

    fun start(): Outcome {
        startTurn(state.current)
        return finish()
    }

    fun leave(player: Int): Outcome {
        putOut(player, by = null)
        return finish()
    }

    fun answer(question: Question, action: Action): Outcome {
        val player = question.player
        val card = (action as? Action.Choose)?.card
        nextStep() // Questions that are asked again put themselves back.
        when (question) {
            is Question.DrawFirst ->
                if (action is Action.DrawFrom) {
                    steal(player, action.target, loot = null)
                    draw(player, 1)
                } else {
                    draw(player, 2)
                }
            is Question.PutBack -> {
                val kept = state.peeked - card!!
                state = state.copy(deck = listOf(card) + state.deck, peeked = emptyList())
                give(player, kept)
            }
            is Question.PlayCards ->
                if (action is Action.Play) {
                    addSteps(question)
                    play(player, action)
                } else {
                    addSteps(Question.DiscardExtra(player))
                }
            is Question.DiscardExtra -> {
                addSteps(question)
                discardFromHand(player, card!!)
                events += GameEvent.Discarded(player, listOf(card))
            }
            is Question.DodgeShot -> if (card == null) hurt(player, 1, question.by) else answerWith(player, card)
            is Question.AnswerAmbush -> if (card == null) hurt(player, 1, question.by) else answerWith(player, card)
            is Question.AnswerDuel ->
                if (card == null) {
                    hurt(player, 1, by = question.startedBy.takeIf { it != player })
                } else {
                    answerWith(player, card)
                    addSteps(Question.AnswerDuel(question.opponent, player, question.startedBy))
                }
            is Question.TakeFromMarket -> {
                state = state.copy(market = state.market - card!!)
                change(player) { it.copy(hand = it.hand + card) }
                events += GameEvent.TookFromMarket(player, card)
            }
            is Question.SaveLife ->
                if (card == null) {
                    putOut(player, question.by)
                } else {
                    answerWith(player, card)
                    gainLife(player)
                    if (state.players[player].lives < 1) addSteps(question) else drawForLostLives(player, question.lost)
                }
        }
        return finish()
    }

    /** Goes through the agenda until somebody has to decide or the game is over. */
    private fun finish(): Outcome {
        while (state.winner == null) {
            val step = state.agenda.first()
            if (isBetweenCards(step)) fillEmptyHand()
            if (step is Question && !isPointless(step)) break
            nextStep()
            when (step) {
                // With two players left everybody knows that a Cola gives nothing, so nobody is asked.
                is Question.SaveLife -> putOut(step.player, step.by)
                is Question -> Unit
                else -> resolve(step)
            }
        }
        state.winner?.let {
            state = state.copy(agenda = emptyList())
            events += GameEvent.GameWon(it)
        }
        return Outcome(state.copy(questionNumber = state.questionNumber + 1), events)
    }

    /** True when no card is being played. */
    private fun isBetweenCards(step: Step): Boolean = when (step) {
        Step.CheckBomb, Step.CheckHandcuffs, Step.Draw, Step.NextTurn,
        is Question.DrawFirst, is Question.PutBack, is Question.PlayCards, is Question.DiscardExtra,
        -> true
        Step.CloseMarket, is Step.Shot, is Question.DodgeShot, is Question.AnswerAmbush, is Question.AnswerDuel,
        is Question.TakeFromMarket, is Question.SaveLife,
        -> false
    }

    /** Only what everybody can see may decide this, never the cards in a hand. */
    private fun isPointless(question: Question): Boolean = when (question) {
        is Question.DiscardExtra -> state.players[question.player].run { hand.size <= lives }
        is Question.TakeFromMarket -> state.market.isEmpty()
        is Question.SaveLife -> state.alive.size == 2
        else -> false
    }

    private fun resolve(step: Step) {
        val player = state.current
        when (step) {
            Step.CheckBomb -> checkBomb(player)
            Step.CheckHandcuffs -> checkHandcuffs(player)
            Step.Draw -> drawForTurn(player)
            Step.CloseMarket -> state = state.copy(discard = state.discard + state.market, market = emptyList())
            Step.NextTurn -> startTurn(state.othersFrom(player).first())
            is Step.Shot -> {
                val target = state.players[step.player]
                val troughs = listOf(target.character == Character.TILLY_TUBBS, target.has(CardKind.WATER_TROUGH)).count { it }
                val dodged = (1..troughs).any { flip(step.player, CardKind.WATER_TROUGH) { it?.isHearts == true } }
                if (!dodged) addSteps(Question.DodgeShot(step.player, step.by, step.kind))
            }
            is Question -> error("Questions are answered by players")
        }
    }

    // Turn

    private fun startTurn(player: Int) {
        state = state.copy(
            current = player,
            firesPlayed = 0,
            agenda = listOf(
                Step.CheckBomb,
                Step.CheckHandcuffs,
                Step.Draw,
                Question.PlayCards(player),
                Step.NextTurn,
            ),
        )
        events += GameEvent.TurnStarted(player)
    }

    private fun drawForTurn(player: Int) {
        when (state.players[player].character) {
            Character.DOC_MARIGOLD ->
                if (state.othersFrom(player).any { state.players[it].hand.isNotEmpty() }) {
                    addSteps(Question.DrawFirst(player))
                } else {
                    draw(player, 2)
                }
            Character.PENNY_LEDGER -> {
                val cards = takeFromDeck(PEEKED_CARDS)
                if (cards.size == PEEKED_CARDS) {
                    state = state.copy(peeked = cards)
                    addSteps(Question.PutBack(player))
                } else {
                    give(player, cards)
                }
            }
            else -> draw(player, 2)
        }
    }

    /** Mayor Bellamy never stays without cards, unless there are none left. */
    private fun fillEmptyHand() {
        val mayor = state.alive.find { state.players[it].character == Character.MAYOR_BELLAMY } ?: return
        if (state.players[mayor].hand.isEmpty() && state.deck.size + state.discard.size > 0) draw(mayor, 1)
    }

    private fun checkBomb(player: Int) {
        val bomb = state.players[player].table.find { it.kind == CardKind.BOMB } ?: return
        if (flip(player, CardKind.BOMB) { it?.explodes != true }) {
            val next = state.othersFrom(player).first()
            change(player) { it.copy(table = it.table - bomb) }
            change(next) { it.copy(table = it.table + bomb) }
            events += GameEvent.BombPassed(player, next)
        } else {
            discardFromTable(player, bomb)
            hurt(player, BOMB_DAMAGE, by = null)
        }
    }

    private fun checkHandcuffs(player: Int) {
        val handcuffs = state.players[player].table.find { it.kind == CardKind.HANDCUFFS } ?: return
        val isFree = flip(player, CardKind.HANDCUFFS) { it?.isHearts == true }
        discardFromTable(player, handcuffs)
        if (!isFree) {
            state = state.copy(agenda = listOf(Step.NextTurn))
            events += GameEvent.TurnLost(player)
        }
    }

    // Cards

    private fun play(player: Int, action: Action.Play) {
        val card = action.card
        val target = action.target
        events += GameEvent.Played(player, card, target)
        if (card.kind.isEquipment) {
            equip(player, target ?: player, card)
            return
        }
        discardFromHand(player, card)
        when (card.kind) {
            CardKind.FIRE -> {
                state = state.copy(firesPlayed = state.firesPlayed + 1)
                addSteps(Step.Shot(target!!, player, CardKind.FIRE))
            }
            CardKind.COLA -> if (state.alive.size > 2) gainLife(player)
            CardKind.CAMPFIRE_STEW -> (listOf(player) + state.othersFrom(player)).forEach(::gainLife)
            CardKind.SUPPLY_CRATE -> draw(player, 2)
            CardKind.GOLD_SHIPMENT -> draw(player, 3)
            CardKind.MARKET_DAY -> openMarket(player)
            CardKind.PICKPOCKET -> steal(player, target!!, action.loot)
            CardKind.SABOTAGE -> sabotage(target!!, action.loot)
            CardKind.CROSSFIRE -> addSteps(state.othersFrom(player).map { Step.Shot(it, player, CardKind.CROSSFIRE) })
            CardKind.AMBUSH -> addSteps(state.othersFrom(player).map { Question.AnswerAmbush(it, player) })
            CardKind.DUEL -> addSteps(Question.AnswerDuel(target!!, opponent = player, startedBy = player))
            else -> error("${card.kind} cannot be played")
        }
    }

    private fun equip(player: Int, owner: Int, card: Card) {
        change(player) { it.copy(hand = it.hand - card) }
        val oldWeapon = state.players[owner].weapon.takeIf { card.kind.isWeapon }
        if (oldWeapon != null) {
            discardFromTable(owner, oldWeapon)
            events += GameEvent.Discarded(owner, listOf(oldWeapon))
        }
        change(owner) { it.copy(table = it.table + card) }
    }

    private fun openMarket(player: Int) {
        val buyers = listOf(player) + state.othersFrom(player)
        val cards = takeFromDeck(buyers.size)
        state = state.copy(market = cards)
        events += GameEvent.MarketOpened(cards)
        addSteps(buyers.map(Question::TakeFromMarket) + Step.CloseMarket)
    }

    private fun steal(player: Int, target: Int, loot: Card?) {
        val card = loot ?: randomFromHand(target)
        change(target) { it.copy(hand = it.hand - card, table = it.table - card) }
        change(player) { it.copy(hand = it.hand + card) }
        events += GameEvent.Stolen(player, target, card, fromHand = loot == null)
    }

    private fun sabotage(target: Int, loot: Card?) {
        val card = loot ?: randomFromHand(target)
        if (loot == null) discardFromHand(target, card) else discardFromTable(target, card)
        events += GameEvent.Discarded(target, listOf(card))
    }

    private fun randomFromHand(player: Int): Card = state.players[player].hand.let { it[chance.pick(it.size)] }

    private fun answerWith(player: Int, card: Card) {
        discardFromHand(player, card)
        events += GameEvent.Answered(player, card)
    }

    // Lives

    private fun gainLife(player: Int) {
        if (state.players[player].run { lives >= maxLives }) return
        change(player) { it.copy(lives = it.lives + 1) }
        events += GameEvent.LifeGained(player)
    }

    private fun hurt(player: Int, count: Int, by: Int?) {
        change(player) { it.copy(lives = it.lives - count) }
        events += GameEvent.LivesLost(player, count)
        if (state.players[player].lives < 1) addSteps(Question.SaveLife(player, by, count)) else drawForLostLives(player, count)
    }

    private fun drawForLostLives(player: Int, count: Int) {
        if (state.players[player].character == Character.OLD_EZRA) draw(player, count)
    }

    private fun putOut(player: Int, by: Int?) {
        val role = state.players[player].role
        change(player) { it.copy(lives = 0, isOut = true) }
        events += GameEvent.WentOut(player, role)
        if (player == state.current) state = state.copy(deck = state.peeked + state.deck, peeked = emptyList())
        val heir = state.alive.find { state.players[it].character == Character.CROW_ABERNATHY }
        if (heir == null) discardEverything(player) else collectEverything(heir, player)
        if (state.winner != null) return

        state = state.copy(
            agenda = state.agenda.filter { step ->
                if (player == state.current) {
                    // The turn ends. Only somebody else who is losing the last life still gets the chance.
                    step == Step.NextTurn || step == Step.CloseMarket ||
                        step is Question.SaveLife && step.player != player
                } else {
                    step.player != player && (step as? Question.AnswerDuel)?.opponent != player
                }
            },
        )
        if (by == null || state.players[by].isOut) return
        when (role) {
            Role.BANDIT -> draw(by, 3)
            Role.RANGER -> if (by == state.marshal) discardEverything(by)
            else -> Unit
        }
    }

    // Moving cards

    /** Takes as many as there are when both the deck and the discard pile run out. */
    private fun takeFromDeck(count: Int): List<Card> = buildList {
        while (size < count) {
            if (state.deck.isEmpty()) {
                if (state.discard.isEmpty()) break
                state = state.copy(deck = chance.shuffle(state.discard), discard = emptyList())
                events += GameEvent.DeckShuffled
            }
            add(state.deck.first())
            state = state.copy(deck = state.deck.drop(1))
        }
    }

    private fun draw(player: Int, count: Int) = give(player, takeFromDeck(count))

    /** [cards] come from the deck. */
    private fun give(player: Int, cards: List<Card>) {
        change(player) { it.copy(hand = it.hand + cards) }
        events += GameEvent.Drew(player, cards.size, cards)
    }

    /** Returns whether the flip helped. [isGood] gets null when there is no card left. */
    private fun flip(player: Int, reason: CardKind, isGood: (Card?) -> Boolean): Boolean {
        val card = takeFromDeck(1).firstOrNull()
        if (card != null) state = state.copy(discard = state.discard + card)
        return isGood(card).also { events += GameEvent.Flipped(player, reason, card, it) }
    }

    private fun discardFromHand(player: Int, card: Card) {
        change(player) { it.copy(hand = it.hand - card) }
        state = state.copy(discard = state.discard + card)
    }

    private fun discardFromTable(player: Int, card: Card) {
        change(player) { it.copy(table = it.table - card) }
        state = state.copy(discard = state.discard + card)
    }

    private fun discardEverything(player: Int) {
        val cards = state.players[player].run { hand + table }
        if (cards.isEmpty()) return
        change(player) { it.copy(hand = emptyList(), table = emptyList()) }
        state = state.copy(discard = state.discard + cards)
        events += GameEvent.Discarded(player, cards)
    }

    private fun collectEverything(player: Int, from: Int) {
        val cards = state.players[from].run { hand + table }
        if (cards.isEmpty()) return
        change(from) { it.copy(hand = emptyList(), table = emptyList()) }
        change(player) { it.copy(hand = it.hand + cards) }
        events += GameEvent.Collected(player, from, cards.size, cards)
    }

    private fun change(player: Int, edit: (PlayerState) -> PlayerState) {
        state = state.copy(players = state.players.mapIndexed { seat, it -> if (seat == player) edit(it) else it })
    }

    // Agenda

    private fun nextStep() {
        state = state.copy(agenda = state.agenda.drop(1))
    }

    private fun addSteps(vararg steps: Step) = addSteps(steps.asList())

    private fun addSteps(steps: List<Step>) {
        state = state.copy(agenda = steps + state.agenda)
    }

    private companion object {
        /** How many cards Penny Ledger looks at. */
        const val PEEKED_CARDS = 3
    }
}

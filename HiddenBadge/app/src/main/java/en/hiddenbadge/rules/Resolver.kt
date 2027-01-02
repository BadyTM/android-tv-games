package en.hiddenbadge.rules

/** Carries out one action and the steps after it. Used once, then thrown away. */
internal class Resolver(private var state: GameState, private val chance: Chance) {
    private val events = mutableListOf<GameEvent>()

    /** The state right after each of [events]. */
    private val states = mutableListOf<GameState>()

    fun start(): Outcome {
        startTurn(state.current)
        return finish()
    }

    fun leave(player: Int): Outcome {
        putOut(player, by = null)
        return finish()
    }

    /** Scrap Hattie trades cards while somebody else is asked. */
    fun patchOutOfTurn(player: Int, action: Action.ChooseTwo): Outcome {
        patch(player, action)
        return finish()
    }

    fun answer(question: Question, action: Action): Outcome {
        val player = question.player
        val card = (action as? Action.Choose)?.card
        if (action is Action.ChooseTwo && question !is Question.DodgeShot) {
            patch(player, action)
            if (question is Question.SaveLife && state.players[player].lives > 0) {
                nextStep()
                afterLostLives(player, question.lost, question.by)
            }
            return finish()
        }
        nextStep() // Questions that are asked again put themselves back.
        when (question) {
            is Question.DrawFirst ->
                if (action is Action.DrawFrom) {
                    steal(player, action.target, loot = null)
                    draw(player, 1)
                } else if (card != null) {
                    state = state.copy(discard = state.discard - card)
                    change(player) { it.copy(hand = it.hand + card) }
                    tell(GameEvent.TookDiscard(player, card))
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
                tell(GameEvent.Discarded(player, listOf(card)))
            }
            is Question.PickFlip -> settleFlip(player, question.reason, card)
            is Question.DodgeShot -> when (action) {
                is Action.Choose -> answerWith(player, action.card)
                is Action.ChooseTwo -> {
                    answerWith(player, action.first)
                    answerWith(player, action.second)
                }
                else -> hurt(player, 1, question.by)
            }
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
                tell(GameEvent.TookFromMarket(player, card))
            }
            is Question.SaveLife ->
                if (card == null) {
                    putOut(player, question.by)
                } else {
                    answerWith(player, card)
                    gainLife(player)
                    if (state.players[player].lives < 1) addSteps(question) else afterLostLives(player, question.lost, question.by)
                }
        }
        return finish()
    }

    /** Goes through the agenda until somebody has to decide or the game is over. */
    private fun finish(): Outcome {
        while (state.winner == null) {
            val step = state.agenda.first()
            if (step.isBetweenCards) fillEmptyHand()
            if (step is Question && !isPointless(step)) break
            nextStep()
            when (step) {
                is Question.SaveLife -> putOut(step.player, step.by)
                is Question -> Unit
                else -> resolve(step)
            }
        }
        state.winner?.let {
            state = state.copy(agenda = emptyList())
            tell(GameEvent.GameWon(it))
        }
        val number = state.changeNumber + 1
        return Outcome(state.copy(questionNumber = number, changeNumber = number), events, states)
    }

    /** Only what everybody can see may decide this, never the cards in a hand. */
    private fun isPointless(question: Question): Boolean = when (question) {
        is Question.DiscardExtra -> state.players[question.player].run { hand.size <= lives }
        is Question.TakeFromMarket -> state.market.isEmpty()
        // With two players left a Cola gives nothing. Scrap Hattie can still trade cards, and everybody sees how many she has.
        is Question.SaveLife -> state.alive.size == 2 && !canPatchLastLife(question.player)
        else -> false
    }

    private fun canPatchLastLife(player: Int): Boolean =
        state.players[player].run { character == Character.SCRAP_HATTIE && hand.size >= 2 * (1 - lives) }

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
                val isHard = step.kind == CardKind.FIRE && state.players[step.by].character == Character.IRON_GRETA
                addSteps(Question.DodgeShot(step.player, step.by, step.kind, dodges = if (isHard) 2 else 1))
                // Each trough that helps takes one needed Dodge away.
                repeat(troughs) {
                    if ((state.agenda.first() as? Question.DodgeShot)?.player == step.player) flip(step.player, CardKind.WATER_TROUGH)
                }
            }
            is Question -> error("Questions are answered by players")
        }
    }

    private fun tell(event: GameEvent) {
        events += event
        states += state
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
        tell(GameEvent.TurnStarted(player))
    }

    private fun drawForTurn(player: Int) {
        when (state.players[player].character) {
            Character.DOC_MARIGOLD ->
                if (state.othersFrom(player).any { state.players[it].hand.isNotEmpty() }) {
                    addSteps(Question.DrawFirst(player))
                } else {
                    draw(player, 2)
                }
            Character.GRIT_CALLAHAN ->
                if (state.discard.isNotEmpty()) addSteps(Question.DrawFirst(player)) else draw(player, 2)
            Character.MADAME_VESPER -> {
                val cards = takeFromDeck(2)
                give(player, cards)
                val second = cards.getOrNull(1) ?: return
                tell(GameEvent.Revealed(player, second))
                if (second.isRed) draw(player, 1)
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
        if (state.players[player].has(CardKind.BOMB)) flip(player, CardKind.BOMB)
    }

    private fun settleBomb(player: Int, isGood: Boolean) {
        val bomb = state.players[player].table.first { it.kind == CardKind.BOMB }
        if (isGood) {
            val next = state.othersFrom(player).first()
            change(player) { it.copy(table = it.table - bomb) }
            change(next) { it.copy(table = it.table + bomb) }
            tell(GameEvent.BombPassed(player, next))
        } else {
            discardFromTable(player, bomb)
            hurt(player, BOMB_DAMAGE, by = null)
        }
    }

    private fun checkHandcuffs(player: Int) {
        if (state.players[player].has(CardKind.HANDCUFFS)) flip(player, CardKind.HANDCUFFS)
    }

    private fun settleHandcuffs(player: Int, isFree: Boolean) {
        discardFromTable(player, state.players[player].table.first { it.kind == CardKind.HANDCUFFS })
        if (!isFree) {
            state = state.copy(agenda = listOf(Step.NextTurn))
            tell(GameEvent.TurnLost(player))
        }
    }

    // Cards

    private fun play(player: Int, action: Action.Play) {
        val card = action.card
        val target = action.target
        if (card.kind.isEquipment) {
            change(player) { it.copy(hand = it.hand - card) }
            tell(GameEvent.Played(player, card, target))
            equip(target ?: player, card)
            return
        }
        discardFromHand(player, card)
        tell(GameEvent.Played(player, card, target))
        when (card.kind) {
            CardKind.FIRE, CardKind.DODGE -> {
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

    private fun equip(owner: Int, card: Card) {
        val oldWeapon = state.players[owner].weapon.takeIf { card.kind.isWeapon }
        if (oldWeapon != null) {
            discardFromTable(owner, oldWeapon)
            tell(GameEvent.Discarded(owner, listOf(oldWeapon)))
        }
        change(owner) { it.copy(table = it.table + card) }
    }

    private fun openMarket(player: Int) {
        val buyers = listOf(player) + state.othersFrom(player)
        val cards = takeFromDeck(buyers.size)
        state = state.copy(market = cards)
        tell(GameEvent.MarketOpened(cards))
        addSteps(buyers.map(Question::TakeFromMarket) + Step.CloseMarket)
    }

    private fun steal(player: Int, target: Int, loot: Card?) {
        val card = loot ?: randomFromHand(target)
        change(target) { it.copy(hand = it.hand - card, table = it.table - card) }
        change(player) { it.copy(hand = it.hand + card) }
        tell(GameEvent.Stolen(player, target, card, fromHand = loot == null))
    }

    private fun sabotage(target: Int, loot: Card?) {
        val card = loot ?: randomFromHand(target)
        if (loot == null) discardFromHand(target, card) else discardFromTable(target, card)
        tell(GameEvent.Discarded(target, listOf(card)))
    }

    private fun randomFromHand(player: Int): Card = state.players[player].hand.let { it[chance.pick(it.size)] }

    private fun answerWith(player: Int, card: Card) {
        discardFromHand(player, card)
        tell(GameEvent.Answered(player, card))
    }

    // Lives

    private fun gainLife(player: Int) {
        if (state.players[player].run { lives >= maxLives }) return
        change(player) { it.copy(lives = it.lives + 1) }
        tell(GameEvent.LifeGained(player))
    }

    private fun hurt(player: Int, count: Int, by: Int?) {
        change(player) { it.copy(lives = it.lives - count) }
        tell(GameEvent.LivesLost(player, count))
        if (state.players[player].lives < 1) addSteps(Question.SaveLife(player, by, count)) else afterLostLives(player, count, by)
    }

    /** Powers of those who have lost lives and stay in the game. */
    private fun afterLostLives(player: Int, count: Int, by: Int?) {
        when (state.players[player].character) {
            Character.OLD_EZRA -> draw(player, count)
            // Whoever is responsible may have left in the meantime, then the hand is empty.
            Character.THORN_AVERY -> repeat(count) {
                if (by != null && state.players[by].hand.isNotEmpty()) steal(player, by, loot = null)
            }
            else -> Unit
        }
    }

    /** Scrap Hattie gets 1 life for two cards. */
    private fun patch(player: Int, cards: Action.ChooseTwo) {
        discardFromHand(player, cards.first)
        discardFromHand(player, cards.second)
        tell(GameEvent.Patched(player, listOf(cards.first, cards.second)))
        gainLife(player)
    }

    private fun putOut(player: Int, by: Int?) {
        val role = state.players[player].role
        change(player) { it.copy(lives = 0, isOut = true) }
        tell(GameEvent.WentOut(player, role))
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
                tell(GameEvent.DeckShuffled)
            }
            add(state.deck.first())
            state = state.copy(deck = state.deck.drop(1))
        }
    }

    private fun draw(player: Int, count: Int) = give(player, takeFromDeck(count))

    /** [cards] come from the deck. */
    private fun give(player: Int, cards: List<Card>) {
        change(player) { it.copy(hand = it.hand + cards) }
        tell(GameEvent.Drew(player, cards.size, cards))
    }

    /** Two-Coin Tobias flips two cards. He picks one of them when it matters, the others see that too. */
    private fun flip(player: Int, reason: CardKind) {
        val isDouble = state.players[player].character == Character.TWO_COIN_TOBIAS
        val cards = takeFromDeck(if (isDouble) 2 else 1)
        state = state.copy(discard = state.discard + cards)
        if (cards.size == 2) tell(GameEvent.TurnedUp(player, cards))
        if (cards.size == 2 && reason.isHelpedBy(cards[0]) != reason.isHelpedBy(cards[1])) {
            addSteps(Question.PickFlip(player, reason, cards[0], cards[1]))
        } else {
            settleFlip(player, reason, cards.firstOrNull())
        }
    }

    private fun settleFlip(player: Int, reason: CardKind, card: Card?) {
        val isGood = reason.isHelpedBy(card)
        tell(GameEvent.Flipped(player, reason, card, isGood))
        when (reason) {
            CardKind.BOMB -> settleBomb(player, isGood)
            CardKind.HANDCUFFS -> settleHandcuffs(player, isGood)
            else -> if (isGood) {
                val shot = state.agenda.first() as Question.DodgeShot
                nextStep()
                if (shot.dodges > 1) addSteps(shot.copy(dodges = shot.dodges - 1))
            }
        }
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
        tell(GameEvent.Discarded(player, cards))
    }

    private fun collectEverything(player: Int, from: Int) {
        val cards = state.players[from].run { hand + table }
        if (cards.isEmpty()) return
        change(from) { it.copy(hand = emptyList(), table = emptyList()) }
        change(player) { it.copy(hand = it.hand + cards) }
        tell(GameEvent.Collected(player, from, cards.size, cards))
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

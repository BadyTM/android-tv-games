package en.hiddenbadge.remote

import en.hiddenbadge.rules.Action
import en.hiddenbadge.rules.GameEvent
import en.hiddenbadge.rules.PlayerView
import en.hiddenbadge.rules.PublicView
import en.hiddenbadge.rules.Question
import en.hiddenbadge.rules.face
import en.hiddenbadge.rules.isHelpedBy
import en.hiddenbadge.ui.GameSession
import en.hiddenbadge.ui.Menu

/**
 * What the phones show, as JSON. The texts are in the page. Everything is made from [PublicView] and
 * [PlayerView], never from the whole state of the game.
 */
object PhoneState {
    /** The same for everybody, so it must not contain anything secret. */
    fun encodePublic(session: GameSession): String {
        val table = session.publicView
        return when {
            session.menu == Menu.LOBBY || table == null -> json(
                "screen" to "LOBBY",
                "seats" to session.lobbySeats.map { seat ->
                    seat?.let { json("name" to it.name, "ready" to it.isReady) }?.let(::Raw)
                },
            )
            session.isMenuOpen -> json("screen" to "PAUSED", "names" to session.names)
            else -> json("screen" to "GAME", "names" to session.names, "table" to Raw(encodeTable(table)))
        }
    }

    /** What only the phone of one player gets, by its id. */
    fun encodePrivate(session: GameSession): Map<String, String> =
        session.privateViews.mapValues { (_, view) -> encodePrivate(view, session.newsFor(view.player)) }

    /** Cards have no identity here, the page names them by their place in the hand. */
    private fun encodePrivate(view: PlayerView, news: List<GameEvent>): String = json(
        "role" to view.role.name,
        "hand" to view.hand.map { it.kind.name },
        "refusals" to view.hand.map { view.refusals[it]?.name },
        "distances" to view.distances,
        "number" to view.number,
        "question" to view.question?.let { Raw(encodeQuestion(it, view)) },
        "actions" to view.actions.map { Raw(encodeAction(it, view)) },
        "news" to news.map { Raw(encodeNews(it, view.player)) },
    )

    private fun encodeQuestion(question: Question, view: PlayerView): String {
        val (type, by) = when (question) {
            is Question.DrawFirst -> "DRAW" to null
            is Question.PutBack -> "PUT_BACK" to null
            is Question.PickFlip -> "FLIP" to null
            is Question.PlayCards -> "PLAY" to null
            is Question.DiscardExtra -> "DISCARD" to null
            is Question.DodgeShot -> question.kind.name to question.by
            is Question.AnswerAmbush -> "AMBUSH" to question.by
            is Question.AnswerDuel -> "DUEL" to question.opponent
            is Question.TakeFromMarket -> "MARKET" to null
            is Question.SaveLife -> "SAVE" to null
        }
        val flip = question as? Question.PickFlip
        return json(
            "type" to type,
            "by" to by?.plus(1),
            "missing" to view.missingLives,
            "dodges" to (question as? Question.DodgeShot)?.dodges,
            "reason" to flip?.reason?.name,
            "flips" to flip?.run { listOf(first, second) }?.map { Raw(json("face" to it.face, "good" to flip.reason.isHelpedBy(it))) },
        )
    }

    /** The page sends back the place of an action in the list. One without a card and a target passes. */
    private fun encodeAction(action: Action, view: PlayerView): String {
        val card = when (action) {
            is Action.Play -> action.card
            is Action.Choose -> action.card
            is Action.ChooseTwo -> action.first
            is Action.DrawFrom, Action.Pass -> null
        }
        val place = view.hand.indexOf(card).takeIf { it >= 0 }
        val play = action as? Action.Play
        val target = play?.target ?: (action as? Action.DrawFrom)?.target
        return json(
            "card" to place,
            "take" to card?.kind?.name.takeIf { place == null },
            "target" to target?.plus(1),
            "loot" to play?.loot?.kind?.name,
            "second" to (action as? Action.ChooseTwo)?.let { view.hand.indexOf(it.second) },
        )
    }

    private fun encodeNews(event: GameEvent, player: Int): String = when (event) {
        is GameEvent.Drew -> json("type" to "DREW", "cards" to event.cards?.map { it.kind.name })
        is GameEvent.Stolen -> json(
            "type" to if (event.by == player) "TOOK" else "LOST",
            "who" to (if (event.by == player) event.from else event.by) + 1,
            "cards" to listOfNotNull(event.card?.kind?.name),
        )
        is GameEvent.Collected -> json(
            "type" to if (event.by == player) "TOOK" else "LOST",
            "who" to (if (event.by == player) event.from else event.by) + 1,
            "cards" to event.cards?.map { it.kind.name },
        )
        else -> error("Everybody knows about ${event::class}")
    }

    private fun encodeTable(table: PublicView): String = json(
        "players" to table.players.map {
            Raw(
                json(
                    "character" to it.character?.name,
                    "role" to it.role?.name,
                    "lives" to it.lives,
                    "maxLives" to it.maxLives,
                    "cards" to it.handCount,
                    "table" to it.table.map { card -> card.kind.name },
                    "out" to it.isOut,
                ),
            )
        },
        "current" to table.current + 1,
        "waitingFor" to table.waitingFor.map { it + 1 },
        "winner" to table.winner?.name,
        "winners" to table.winners.map { it + 1 },
    )

    /** Text that already is JSON. */
    private class Raw(val text: String)

    private fun json(vararg fields: Pair<String, Any?>): String =
        fields.joinToString(",", "{", "}") { (name, value) -> "\"$name\":${encode(value)}" }

    private fun encode(value: Any?): String = when (value) {
        null, is Int, is Boolean -> value.toString()
        is Raw -> value.text
        is String -> quote(value)
        is List<*> -> value.joinToString(",", "[", "]", transform = ::encode)
        else -> error("Cannot be sent to a phone: ${value::class}")
    }

    /** Everything unusual is escaped, which JSON allows for any character. */
    private fun quote(text: String): String = text.map {
        if (it in ' '..'~' && it != '"' && it != '\\') it.toString() else "\\u%04x".format(it.code)
    }.joinToString("", "\"", "\"")
}

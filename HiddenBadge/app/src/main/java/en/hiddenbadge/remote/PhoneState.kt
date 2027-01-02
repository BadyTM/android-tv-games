package en.hiddenbadge.remote

import en.hiddenbadge.rules.PlayerView
import en.hiddenbadge.rules.PublicView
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

    /** Only for the phone of that player. */
    fun encodePrivate(view: PlayerView): String = json(
        "role" to view.role.name,
        "hand" to view.hand.map { it.kind.name },
    )

    private fun encodeTable(table: PublicView): String = json(
        "players" to table.players.map {
            Raw(
                json(
                    "role" to it.role?.name,
                    "lives" to it.lives,
                    "maxLives" to it.maxLives,
                    "cards" to it.handCount,
                    "out" to it.isOut,
                ),
            )
        },
        "current" to table.current + 1,
        "waitingFor" to table.waitingFor.map { it + 1 },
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

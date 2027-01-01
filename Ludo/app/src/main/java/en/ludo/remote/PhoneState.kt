package en.ludo.remote

import en.ludo.rules.Seat
import en.ludo.rules.playerOf
import en.ludo.ui.GameSession
import en.ludo.ui.Menu
import en.ludo.ui.PieceColor

/** What the phones show, as JSON. The texts are in the page. */
object PhoneState {
    /** Number of the player on turn, from 1. After the end it is the winner. */
    fun playerOnTurn(session: GameSession): Int =
        ((session.winner ?: session.state.playerOf(session.state.current))?.ordinal ?: 0) + 1

    /**
     * @param isBusy true while the TV shows an animation. The result must not be seen on a phone first.
     * @param colorOf color of the pieces as 0xRRGGBB
     */
    fun encode(session: GameSession, isBusy: Boolean, colorOf: (PieceColor) -> Int): String {
        val screen = when {
            isBusy -> "BUSY"
            session.menu == Menu.END -> "WON"
            session.isMenuOpen -> "MENU"
            else -> session.prompt.name
        }
        // Without a running game, or while a new one is being set up, the phones already see the next one.
        val isNext = session.isNextGameShown
        val count = if (isNext) session.playerCount else session.state.playerCount
        val colors = if (isNext) session.chosenColors else session.gameColors
        val players = Seat.entries.filter { playerOf(it, count) != null }
            .joinToString(",") {
                val name = session.names[checkNotNull(playerOf(it, count)).ordinal]
                """{"name":${quote(name)},"color":"${hex(colorOf(colors[it.ordinal]))}"}"""
            }
        // Colors can be changed only in the menu.
        val palette = if (screen != "MENU") "" else PieceColor.entries
            .joinToString(",", ""","palette":{""", "}") { """"${it.name}":"${hex(colorOf(it))}"""" }
        val die = if (isBusy) 0 else session.shownRoll
        return """{"screen":"$screen","player":${playerOnTurn(session)},"die":$die,""" +
            """"choices":${session.moves.size},"players":[$players]$palette}"""
    }

    private fun hex(color: Int) = "#%06x".format(color and 0xFFFFFF)

    /** Names are the only free text. Everything unusual is escaped, which JSON allows for any character. */
    private fun quote(text: String): String = text.map {
        if (it in ' '..'~' && it != '"' && it != '\\') it.toString() else "\\u%04x".format(it.code)
    }.joinToString("", "\"", "\"")
}

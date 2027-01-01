package en.ludo.remote

import en.ludo.ui.GameSession
import en.ludo.ui.Menu

/** What the phone shows, as JSON. The texts are in the page. */
object PhoneState {
    /**
     * @param isBusy true while the TV shows an animation. The result must not be seen on the phone first.
     * @param color color of the player on turn, as 0xRRGGBB
     */
    fun encode(session: GameSession, isBusy: Boolean, color: Int): String {
        val winner = session.winner
        val screen = when {
            isBusy -> "BUSY"
            session.menu == Menu.END && winner != null -> "WON"
            session.isMenuOpen -> "MENU"
            else -> session.prompt.name
        }
        val player = (if (screen == "WON") winner else session.state.playerOf(session.state.current))?.ordinal ?: 0
        val hex = "%06x".format(color and 0xFFFFFF)
        val die = if (isBusy) 0 else session.shownRoll
        return """{"screen":"$screen","player":${player + 1},"color":"#$hex","die":$die,"choices":${session.moves.size}}"""
    }
}

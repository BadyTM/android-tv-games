package en.ludo.ui

/** Colors to choose from. No two players ever have the same one. */
enum class PieceColor {
    RED, ORANGE, YELLOW, GREEN, TEAL, BLUE, PURPLE, PINK, BLACK;

    companion object {
        /** Colors by seat until the players choose their own. */
        val DEFAULTS = listOf(RED, BLUE, YELLOW, GREEN, PURPLE, ORANGE)

        /**
         * Colors by seat from saved [names]. Seats that were not saved get some of the free
         * colors, anything unexpected gives the defaults.
         */
        fun decode(names: List<String>): List<PieceColor> {
            val saved = names.map { name -> entries.find { it.name == name } ?: return DEFAULTS }
            if (saved.distinct().size != saved.size) return DEFAULTS
            return (saved + DEFAULTS).distinct().take(DEFAULTS.size)
        }
    }
}

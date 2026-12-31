package en.ludo.ui

/** Colors to choose from. No two players ever have the same one. */
enum class PieceColor {
    RED, ORANGE, YELLOW, GREEN, TEAL, BLUE, PURPLE, PINK, BLACK;

    companion object {
        /** Colors by seat until the players choose their own. */
        val DEFAULTS = listOf(RED, BLUE, YELLOW, GREEN)
    }
}

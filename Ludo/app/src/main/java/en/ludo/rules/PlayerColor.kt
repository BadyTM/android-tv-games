package en.ludo.rules

enum class Player { ONE, TWO, THREE, FOUR }

/** The four colors in turn order, which is also their clockwise order on the track. */
enum class PlayerColor {
    RED, BLUE, YELLOW, GREEN;

    /** Index of this color's start field on the shared track. */
    val startField: Int get() = ordinal * (TRACK_SIZE / COLOR_COUNT)

    val opposite: PlayerColor get() = entries[(ordinal + COLOR_COUNT / 2) % COLOR_COUNT]

    val next: PlayerColor get() = entries[(ordinal + 1) % COLOR_COUNT]
}

package en.ludo.rules

enum class Player { ONE, TWO }

/** The four colors in turn order, which is also their clockwise order on the track. */
enum class PlayerColor(val player: Player) {
    RED(Player.ONE),
    BLUE(Player.TWO),
    YELLOW(Player.ONE),
    GREEN(Player.TWO);

    /** Index of this color's start field on the shared track. */
    val startField: Int get() = ordinal * (TRACK_SIZE / COLOR_COUNT)

    val next: PlayerColor get() = entries[(ordinal + 1) % COLOR_COUNT]
}

package en.ludo.rules

enum class Player { ONE, TWO, THREE, FOUR }

/**
 * The four places at the board in turn order, which is also their clockwise order on the track.
 * How a seat is colored is up to the UI.
 */
enum class Seat {
    A, B, C, D;

    /** Index of this seat's start field on the shared track. */
    val startField: Int get() = ordinal * (TRACK_SIZE / SEAT_COUNT)

    val next: Seat get() = entries[(ordinal + 1) % SEAT_COUNT]
}

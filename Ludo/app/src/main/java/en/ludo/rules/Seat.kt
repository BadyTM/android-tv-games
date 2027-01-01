package en.ludo.rules

enum class Player { ONE, TWO, THREE, FOUR, FIVE, SIX }

/**
 * The places at the board in turn order, which is also their clockwise order on the track.
 * A [Board] has only the first few of them. How a seat is colored is up to the UI.
 */
enum class Seat { A, B, C, D, E, F }

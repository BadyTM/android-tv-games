package en.hiddenbadge.rules

val PLAYER_COUNTS = 4..7

/** The Marshal and the Rangers win together, the others have a side of their own. */
enum class Side { LAW, BANDITS, DRIFTER }

enum class Role(val side: Side) {
    MARSHAL(Side.LAW),
    RANGER(Side.LAW),
    BANDIT(Side.BANDITS),
    DRIFTER(Side.DRIFTER);

    companion object {
        fun forPlayers(count: Int): List<Role> {
            require(count in PLAYER_COUNTS) { "Invalid number of players $count" }
            val rangers = listOf(0, 1, 1, 2)[count - PLAYER_COUNTS.first]
            val bandits = listOf(2, 2, 3, 3)[count - PLAYER_COUNTS.first]
            return listOf(MARSHAL) + List(rangers) { RANGER } + List(bandits) { BANDIT } + DRIFTER
        }
    }
}

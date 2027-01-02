package en.hiddenbadge.rules

enum class Suit { SPADES, HEARTS, DIAMONDS, CLUBS }

/** Reach of the Old Revolver, which everybody has when there is no weapon on the table. */
const val DEFAULT_REACH = 1

/**
 * What a card does is described in GAME_PLAN.md.
 *
 * @property isEquipment stays on the table in front of a player
 * @property reach how far a Fire card reaches with this weapon, null for everything else
 */
enum class CardKind(val isEquipment: Boolean = false, val reach: Int? = null) {
    FIRE,
    DODGE,
    COLA,
    CAMPFIRE_STEW,
    SUPPLY_CRATE,
    GOLD_SHIPMENT,
    MARKET_DAY,
    PICKPOCKET,
    SABOTAGE,
    CROSSFIRE,
    AMBUSH,
    DUEL,
    TWIN_PISTOLS(isEquipment = true, reach = 1),
    LONG_REVOLVER(isEquipment = true, reach = 2),
    SADDLE_RIFLE(isEquipment = true, reach = 3),
    HUNTING_RIFLE(isEquipment = true, reach = 4),
    BUFFALO_RIFLE(isEquipment = true, reach = 5),
    SKITTISH_HORSE(isEquipment = true),
    SPYGLASS(isEquipment = true),
    WATER_TROUGH(isEquipment = true),
    HANDCUFFS(isEquipment = true),
    BOMB(isEquipment = true);

    val isWeapon: Boolean get() = reach != null
}

/** No two cards are equal, so a card is its own identity. [value] is 2 to 14, where 14 is the ace. */
data class Card(val kind: CardKind, val suit: Suit, val value: Int) {
    val isHearts: Boolean get() = suit == Suit.HEARTS
    val isRed: Boolean get() = suit == Suit.HEARTS || suit == Suit.DIAMONDS
    val explodes: Boolean get() = suit == Suit.SPADES && value in 2..9
}

/** Such as 10♥. The selector after the suit keeps it from becoming a color picture. */
val Card.face: String
    get() {
        val name = when (value) {
            11 -> "J"
            12 -> "Q"
            13 -> "K"
            14 -> "A"
            else -> value.toString()
        }
        val sign = when (suit) {
            Suit.SPADES -> "♠"
            Suit.HEARTS -> "♥"
            Suit.DIAMONDS -> "♦"
            Suit.CLUBS -> "♣"
        }
        return "$name$sign\uFE0E"
    }

/** Whether a flip of [card] for this equipment is good for its owner. Null is no card left. */
fun CardKind.isHelpedBy(card: Card?): Boolean =
    if (this == CardKind.BOMB) card?.explodes != true else card?.isHearts == true

/** All 80 cards in the order of the table in GAME_PLAN.md. */
val ALL_CARDS: List<Card> = listOf(
    CardKind.FIRE to "S 2 3 4 7 8 9 10, H 2 3 7 8 9 10, D 2 3 7 8 9 10, C 2 3 7 8 9 10",
    CardKind.DODGE to "S 5 9 J, H 4 9 J, D 4 9 J, C 4 9 J",
    CardKind.COLA to "S Q, H 5 Q, D 5 Q, C 5",
    CardKind.CAMPFIRE_STEW to "C Q",
    CardKind.SUPPLY_CRATE to "S 10, H 10",
    CardKind.GOLD_SHIPMENT to "D 10",
    CardKind.MARKET_DAY to "S 6, C 10",
    CardKind.PICKPOCKET to "S K, H 6, D 6, C 6",
    CardKind.SABOTAGE to "S J, H K, D K, C K",
    CardKind.CROSSFIRE to "H J",
    CardKind.AMBUSH to "D J, C J",
    CardKind.DUEL to "S 7, H 7, D 7",
    CardKind.TWIN_PISTOLS to "S A, C 7",
    CardKind.LONG_REVOLVER to "H A, D A, C A",
    CardKind.SADDLE_RIFLE to "S Q",
    CardKind.HUNTING_RIFLE to "H Q",
    CardKind.BUFFALO_RIFLE to "D Q",
    CardKind.SKITTISH_HORSE to "S 8, C Q",
    CardKind.SPYGLASS to "H 8",
    CardKind.WATER_TROUGH to "D 8, C 8",
    CardKind.HANDCUFFS to "S 6, H 6, D 6",
    CardKind.BOMB to "C 6",
).flatMap { (kind, suits) -> suits.split(", ").flatMap { cardsOf(kind, it.split(" ")) } }

private fun cardsOf(kind: CardKind, words: List<String>): List<Card> {
    val suit = Suit.entries.first { it.name.startsWith(words.first()) }
    return words.drop(1).map { Card(kind, suit, valueOf(it)) }
}

private fun valueOf(word: String): Int = when (word) {
    "J" -> 11
    "Q" -> 12
    "K" -> 13
    "A" -> 14
    else -> word.toInt()
}

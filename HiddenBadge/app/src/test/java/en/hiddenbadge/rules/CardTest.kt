package en.hiddenbadge.rules

import org.junit.Assert.assertEquals
import org.junit.Test

class CardTest {
    @Test
    fun `there are 80 different cards with the planned counts`() {
        assertEquals(80, ALL_CARDS.size)
        assertEquals(80, ALL_CARDS.toSet().size)
        val counts = listOf(25, 12, 6, 1, 2, 1, 2, 4, 4, 1, 2, 3, 2, 3, 1, 1, 1, 2, 1, 2, 3, 1)
        assertEquals(CardKind.entries.zip(counts).toMap(), ALL_CARDS.groupingBy { it.kind }.eachCount())
    }

    @Test
    fun `suits are even and 12 cards explode`() {
        assertEquals(Suit.entries.associateWith { 20 }, ALL_CARDS.groupingBy { it.suit }.eachCount())
        assertEquals(20, ALL_CARDS.count { it.isHearts })
        assertEquals(12, ALL_CARDS.count { it.explodes })
    }

    @Test
    fun `only spades 2 to 9 explode`() {
        fun explodes(suit: Suit, value: Int) = Card(CardKind.FIRE, suit, value).explodes
        assertEquals((2..9).toList(), (2..14).filter { explodes(Suit.SPADES, it) })
        assertEquals(emptyList<Int>(), (2..14).filter { explodes(Suit.CLUBS, it) })
    }

    @Test
    fun `weapons have the planned reach`() {
        val reaches = CardKind.entries.filter { it.isWeapon }.map { it.reach }
        assertEquals(listOf(1, 2, 3, 4, 5), reaches)
    }
}

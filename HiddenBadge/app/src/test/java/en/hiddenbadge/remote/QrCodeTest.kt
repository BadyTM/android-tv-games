package en.hiddenbadge.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Reads the code back the way a scanner does, from the published layout. */
class QrCodeTest {
    private val size = QrCode.SIZE

    /** Finder squares, timing lines, alignment square and format bits. */
    private fun isReserved(x: Int, y: Int) =
        x < 9 && y < 9 || x >= size - 8 && y < 9 || x < 9 && y >= size - 8 ||
            x == 6 || y == 6 || x in 16..20 && y in 16..20

    private fun codewords(code: QrCode): List<Int> {
        val columns = listOf(24, 22, 20, 18, 16, 14, 12, 10, 8, 5, 3, 1)
        val bits = columns.flatMapIndexed { index, right ->
            val rows = if (index % 2 == 0) size - 1 downTo 0 else 0 until size
            rows.flatMap { y -> listOf(right to y, right - 1 to y) }
        }.filterNot { (x, y) -> isReserved(x, y) }
            .map { (x, y) -> if (code.isDark(x, y) != ((x + y) % 2 == 0)) 1 else 0 }
        assertEquals(359, bits.size)
        return bits.take(44 * 8).chunked(8) { it.joinToString("").toInt(2) }
    }

    @Test
    fun `text can be read back and the check bytes fit`() {
        // Powers of two in the field used by QR codes.
        val powers = generateSequence(1) { if (it < 128) it * 2 else it * 2 xor 0x11D }.take(255).toList()
        fun multiply(a: Int, b: Int) = if (a == 0 || b == 0) 0 else powers[(powers.indexOf(a) + powers.indexOf(b)) % 255]

        for (text in listOf("http://10.0.0.5:8080", "http://192.168.100.123:65535", "x".repeat(QrCode.MAX_LENGTH), "")) {
            val words = codewords(QrCode(text))
            for (root in 0 until 10) {
                val remainder: Int = words.fold(0) { sum, word -> multiply(sum, powers[root]) xor word }
                assertEquals(0, remainder)
            }
            val bits = words.joinToString("") { it.toString(2).padStart(8, '0') }
            assertEquals("0100", bits.take(4))
            val length = bits.substring(4, 12).toInt(2)
            val read = bits.drop(12).chunked(8).take(length).map { it.toInt(2).toChar() }.joinToString("")
            assertEquals(text, read)
        }
    }

    @Test
    fun `corner squares and format bits are where scanners look for them`() {
        val code = QrCode("http://10.0.0.5:8080")
        fun row(y: Int, xs: IntRange) = xs.joinToString("") { if (code.isDark(it, y)) "#" else "." }
        val finder = listOf("#######.", "#.....#.", "#.###.#.", "#.###.#.", "#.###.#.", "#.....#.", "#######.", "........")
        assertEquals(finder, (0..7).map { row(it, 0..7) })
        assertEquals(finder.map { it.reversed() }, (0..7).map { row(it, 17..24) })
        assertEquals(finder.reversed(), (17..24).map { row(it, 0..7) })
        // Level L with mask 0 is 111011111000100 in the table of the standard.
        assertEquals("###.##" + "#" + "##", row(8, 0..5) + row(8, 7..7) + row(8, 8..8) + if (code.isDark(8, 7)) "#" else ".")
        assertEquals("##...#..", row(8, 17..24))
    }

    @Test
    fun `too long text is refused`() {
        assertThrows(IllegalArgumentException::class.java) { QrCode("x".repeat(QrCode.MAX_LENGTH + 1)) }
    }
}

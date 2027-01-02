package en.hiddenbadge.remote

/**
 * QR code of a short text such as a local address: version 2 (25 x 25), error correction L,
 * bytes, mask 0. That is all the game needs, so there is no library.
 */
class QrCode(text: String) {
    private val dark = Array(SIZE) { BooleanArray(SIZE) }
    private val isFixed = Array(SIZE) { BooleanArray(SIZE) }

    fun isDark(x: Int, y: Int): Boolean = dark[y][x]

    init {
        val bytes = text.toByteArray()
        require(bytes.size <= MAX_LENGTH) { "Too long for a QR code: $text" }
        drawPatterns()
        val data = dataCodewords(bytes)
        drawCodewords(data + errorCorrection(data))
    }

    private fun setFixed(x: Int, y: Int, isDark: Boolean) {
        dark[y][x] = isDark
        isFixed[y][x] = true
    }

    private fun drawPatterns() {
        for (i in 0 until SIZE) {
            setFixed(6, i, i % 2 == 0)
            setFixed(i, 6, i % 2 == 0)
        }
        // Corner squares with their light border.
        for ((centerX, centerY) in listOf(3 to 3, SIZE - 4 to 3, 3 to SIZE - 4)) {
            for (dy in -4..4) for (dx in -4..4) {
                val x = centerX + dx
                val y = centerY + dy
                val ring = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                if (x in 0 until SIZE && y in 0 until SIZE) setFixed(x, y, ring != 2 && ring != 4)
            }
        }
        for (dy in -2..2) for (dx in -2..2) {
            setFixed(SIZE - 7 + dx, SIZE - 7 + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
        }
        // Level L and mask 0, already with their own error correction. Written twice.
        for (i in 0..14) {
            val isDark = FORMAT shr i and 1 == 1
            when {
                i < 6 -> setFixed(8, i, isDark)
                i < 8 -> setFixed(8, i + 1, isDark)
                i == 8 -> setFixed(7, 8, isDark)
                else -> setFixed(14 - i, 8, isDark)
            }
            if (i < 8) setFixed(SIZE - 1 - i, 8, isDark) else setFixed(8, SIZE - 15 + i, isDark)
        }
        setFixed(8, SIZE - 8, true)
    }

    /** Type, length and text, filled up to the full size. */
    private fun dataCodewords(bytes: ByteArray): IntArray {
        val bits = ArrayList<Int>(DATA_SIZE * 8)
        fun add(value: Int, length: Int) {
            for (i in length - 1 downTo 0) bits += value shr i and 1
        }
        add(0b0100, 4)
        add(bytes.size, 8)
        bytes.forEach { add(it.toInt() and 0xFF, 8) }
        add(0, 4)
        val used = bits.size / 8
        return IntArray(DATA_SIZE) { index ->
            if (index < used) bits.subList(index * 8, index * 8 + 8).fold(0) { value, bit -> value * 2 + bit }
            else if ((index - used) % 2 == 0) 0xEC else 0x11
        }
    }

    /** Reed-Solomon remainder of the data. */
    private fun errorCorrection(data: IntArray): IntArray {
        var generator = intArrayOf(1)
        var root = 1
        repeat(CORRECTION_SIZE) {
            val next = IntArray(generator.size + 1)
            generator.forEachIndexed { i, factor ->
                next[i] = next[i] xor factor
                next[i + 1] = next[i + 1] xor multiply(factor, root)
            }
            generator = next
            root = multiply(root, 2)
        }
        val rest = data.copyOf(data.size + CORRECTION_SIZE)
        for (i in data.indices) {
            val factor = rest[i]
            generator.forEachIndexed { j, value -> rest[i + j] = rest[i + j] xor multiply(value, factor) }
        }
        return rest.copyOfRange(data.size, rest.size)
    }

    /** In zigzag columns from the bottom right corner, with the mask applied. */
    private fun drawCodewords(codewords: IntArray) {
        var bit = 0
        var right = SIZE - 1
        var isUpward = true
        while (right > 0) {
            if (right == 6) right--
            for (step in 0 until SIZE) for (x in intArrayOf(right, right - 1)) {
                val y = if (isUpward) SIZE - 1 - step else step
                if (isFixed[y][x]) continue
                val isSet = bit < codewords.size * 8 && codewords[bit / 8] shr (7 - bit % 8) and 1 == 1
                dark[y][x] = isSet != ((x + y) % 2 == 0)
                bit++
            }
            isUpward = !isUpward
            right -= 2
        }
    }

    companion object {
        const val SIZE = 25
        const val MAX_LENGTH = 32
        private const val DATA_SIZE = 34
        private const val CORRECTION_SIZE = 10
        private const val FORMAT = 0b111011111000100

        private fun multiply(a: Int, b: Int): Int {
            var result = 0
            for (i in 7 downTo 0) {
                result = result shl 1 xor (result shr 7) * 0x11D
                if (b shr i and 1 == 1) result = result xor a
            }
            return result
        }
    }
}

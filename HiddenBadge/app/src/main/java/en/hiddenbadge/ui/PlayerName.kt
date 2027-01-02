package en.hiddenbadge.ui

/** Names typed by players. An empty one means that the game calls them Player 1 and so on. */
object PlayerName {
    const val MAX_LENGTH = 12

    /** Makes one short line of whatever was typed. */
    fun clean(text: String): String {
        val line = text.map { if (it.isWhitespace() || it.isISOControl()) ' ' else it }.joinToString("")
            .trim().replace(Regex(" +"), " ")
        // Counted in whole characters, so that an emoji is never cut in half.
        val length = line.codePointCount(0, line.length).coerceAtMost(MAX_LENGTH)
        return line.substring(0, line.offsetByCodePoints(0, length)).trim()
    }
}

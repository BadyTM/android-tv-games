package en.hiddenbadge.ui

/**
 * Shows things one after another. Knows only how long each one takes, the view knows what it looks like.
 * Times are in milliseconds.
 */
class GameAnimation<T>(private val timeOf: (T) -> Long, private val onStart: (T) -> Unit) {
    private val queue = ArrayDeque<T>()
    private var startedAt = 0L

    /** When many things wait, each one takes less. */
    private var speed = 1f

    var current: T? = null
        private set
    val isRunning: Boolean get() = current != null

    fun add(items: List<T>, now: Long) {
        queue += items
        speed = if (queue.size > MANY) FAST else 1f
        if (current == null) next(now)
    }

    /** Goes on when the current one is over. Returns whether something else is shown now. */
    fun update(now: Long): Boolean {
        val item = current ?: return false
        if (now - startedAt < timeOf(item) / speed) return false
        next(now)
        return true
    }

    /** How long until [update] has something to do. */
    fun timeLeft(now: Long): Long {
        val item = current ?: return 0
        return maxOf(0, startedAt + (timeOf(item) / speed).toLong() + 1 - now)
    }

    /** How far the movement at the beginning is, from 0 to 1. Slows down at the end. */
    fun movement(now: Long): Float {
        val part = ((now - startedAt) / MOVE_TIME).coerceIn(0f, 1f)
        return part * (2 - part)
    }

    fun skip() {
        queue.clear()
        current = null
    }

    private fun next(now: Long) {
        startedAt = now
        current = queue.removeFirstOrNull()
        if (queue.isEmpty()) speed = if (current == null) 1f else speed
        current?.let(onStart)
    }

    private companion object {
        const val MOVE_TIME = 400f
        const val MANY = 5
        const val FAST = 1.5f
    }
}

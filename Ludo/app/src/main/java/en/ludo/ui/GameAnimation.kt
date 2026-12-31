package en.ludo.ui

enum class Sound { ROLL, STEP, CAPTURE, HOME, WIN, NO_MOVE }

/**
 * Plays one [GameEvent] at a time: tells the view how far it is and when to make a sound.
 * Times are in milliseconds. Has no Android dependencies and allocates nothing while running.
 */
class GameAnimation(private val play: (Sound) -> Unit) {

    var event: GameEvent? = null
        private set
    val isRunning: Boolean get() = event != null

    private var startTime = 0L
    private var elapsed = 0L

    /** Steps of a move that are already finished. */
    var landedSteps = 0
        private set

    fun start(newEvent: GameEvent, now: Long) {
        event = newEvent
        startTime = now
        elapsed = 0
        landedSteps = 0
        if (newEvent is GameEvent.Rolled) play(Sound.ROLL)
    }

    fun update(now: Long) {
        elapsed = now - startTime
        when (val current = event) {
            null -> return
            is GameEvent.Rolled -> if (elapsed >= ROLL_TIME) end(current)
            is GameEvent.Moved -> {
                val landed = (elapsed / stepTime(current)).toInt().coerceAtMost(current.stepCount)
                if (landed > landedSteps) {
                    landedSteps = landed
                    play(if (landed == current.stepCount) landingSound(current) else Sound.STEP)
                }
                if (elapsed >= duration(current)) end(current)
            }
        }
    }

    /** Skips to the end, so an impatient player never waits. */
    fun finish() {
        val current = event ?: return
        if (current is GameEvent.Moved && landedSteps < current.stepCount) play(landingSound(current))
        end(current)
    }

    /** How much of the die roll is done, from 0 to 1. */
    val rollProgress: Float get() = (elapsed.toFloat() / ROLL_TIME).coerceIn(0f, 1f)

    /** Changes a few times during the roll. Used to pick the face that flickers by. */
    val rollFrame: Int get() = (elapsed / ROLL_FRAME_TIME).toInt()

    /** How much of the current step is done, from 0 to 1. */
    val stepProgress: Float
        get() {
            val current = event as? GameEvent.Moved ?: return 0f
            if (landedSteps == current.stepCount) return 0f
            val time = stepTime(current)
            return ((elapsed - landedSteps * time).toFloat() / time).coerceIn(0f, 1f)
        }

    /** How far the captured piece is on its way to the yard, from 0 to 1. */
    val captureProgress: Float
        get() {
            val current = event as? GameEvent.Moved ?: return 0f
            val walked = current.stepCount * stepTime(current)
            return ((elapsed - walked).toFloat() / CAPTURE_TIME).coerceIn(0f, 1f)
        }

    private fun end(finished: GameEvent) {
        event = null
        when (finished) {
            is GameEvent.Rolled -> if (!finished.isUsable) play(Sound.NO_MOVE)
            is GameEvent.Moved -> if (finished.isWin) play(Sound.WIN)
        }
    }

    private fun landingSound(moved: GameEvent.Moved): Sound = when {
        moved.captured != null -> Sound.CAPTURE
        moved.reachesHome -> Sound.HOME
        else -> Sound.STEP
    }

    private fun stepTime(moved: GameEvent.Moved): Long = if (moved.stepCount == 1) SINGLE_STEP_TIME else STEP_TIME

    private fun duration(moved: GameEvent.Moved): Long =
        moved.stepCount * stepTime(moved) + if (moved.captured != null) CAPTURE_TIME else 0

    companion object {
        const val ROLL_TIME = 420L
        const val STEP_TIME = 90L
        const val SINGLE_STEP_TIME = 200L
        const val CAPTURE_TIME = 260L
        private const val ROLL_FRAME_TIME = 70L
    }
}

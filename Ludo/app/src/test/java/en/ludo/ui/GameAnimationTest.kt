package en.ludo.ui

import en.ludo.rules.GameState
import en.ludo.rules.Move
import en.ludo.rules.PlayerColor
import en.ludo.rules.YARD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameAnimationTest {
    private val played = mutableListOf<Sound>()
    private val animation = GameAnimation { played += it }

    private fun moved(from: Int, to: Int, captures: Boolean = false, isWin: Boolean = false) = GameEvent.Moved(
        before = GameState(),
        move = Move(0, from, to),
        captured = if (captures) CapturedPiece(PlayerColor.BLUE, 0, 3) else null,
        isWin = isWin,
    )

    /** Runs at 60 fps from a non-zero clock and returns how long the animation took. */
    private fun run(event: GameEvent): Long {
        animation.start(event, 1000)
        var time = 0L
        while (animation.isRunning) {
            time += 16
            animation.update(1000 + time)
        }
        return time
    }

    @Test
    fun `roll makes a sound and an unusable one another`() {
        run(GameEvent.Rolled(6, isUsable = true))
        assertEquals(listOf(Sound.ROLL), played)
        played.clear()
        run(GameEvent.Rolled(2, isUsable = false))
        assertEquals(listOf(Sound.ROLL, Sound.NO_MOVE), played)
    }

    @Test
    fun `move sounds on every field and says how it ended`() {
        run(moved(5, 8))
        assertEquals(listOf(Sound.STEP, Sound.STEP, Sound.STEP), played)
        played.clear()
        run(moved(5, 7, captures = true))
        assertEquals(listOf(Sound.STEP, Sound.CAPTURE), played)
        played.clear()
        run(moved(39, 41, isWin = true))
        assertEquals(listOf(Sound.STEP, Sound.HOME, Sound.WIN), played)
        played.clear()
        run(moved(YARD, 0))
        assertEquals(listOf(Sound.STEP), played)
    }

    @Test
    fun `nothing takes longer than a second`() {
        assertTrue(run(GameEvent.Rolled(6, isUsable = true)) < 1000)
        assertTrue(run(moved(5, 11, captures = true)) < 1000)
    }

    @Test
    fun `progress follows the clock`() {
        animation.start(moved(5, 8, captures = true), 0)
        animation.update(GameAnimation.STEP_TIME * 3 / 2)
        assertEquals(1, animation.landedSteps)
        assertEquals(0.5f, animation.stepProgress, 0.01f)
        assertEquals(0f, animation.captureProgress, 0f)

        animation.update(GameAnimation.STEP_TIME * 3 + GameAnimation.CAPTURE_TIME / 2)
        assertEquals(3, animation.landedSteps)
        assertEquals(0f, animation.stepProgress, 0f)
        assertEquals(0.5f, animation.captureProgress, 0.01f)
    }

    @Test
    fun `finish skips to the final sounds`() {
        animation.start(moved(38, 42, isWin = true), 0)
        animation.finish()
        assertFalse(animation.isRunning)
        assertEquals(listOf(Sound.HOME, Sound.WIN), played)

        animation.finish()
        animation.update(5000)
        assertEquals(2, played.size)
    }
}

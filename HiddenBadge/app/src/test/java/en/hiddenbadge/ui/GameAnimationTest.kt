package en.hiddenbadge.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameAnimationTest {
    private val started = mutableListOf<String>()
    private val animation = GameAnimation<String>({ 1000 }) { started += it }

    @Test
    fun `things are shown one after another`() {
        animation.add(listOf("a", "b"), now = 0)
        assertEquals("a", animation.current)
        assertFalse(animation.update(999))
        assertTrue(animation.update(1000))
        assertEquals("b", animation.current)
        animation.add(listOf("c"), now = 1500)
        assertEquals("b", animation.current)
        assertTrue(animation.update(2000))
        assertTrue(animation.update(3000))
        assertNull(animation.current)
        assertFalse(animation.update(9000))
        assertEquals(listOf("a", "b", "c"), started)
    }

    @Test
    fun `waiting for the time left is enough to go on`() {
        for (count in listOf(1, 9)) {
            animation.add(List(count) { "x" }, now = 0)
            var now = 0L
            repeat(count) {
                now += animation.timeLeft(now)
                assertTrue(animation.update(now))
            }
            assertFalse(animation.isRunning)
        }
    }

    @Test
    fun `many things go faster`() {
        animation.add(List(9) { "x" }, now = 0)
        assertTrue(animation.update(700))
    }

    @Test
    fun `movement ends before the next thing`() {
        animation.add(listOf("a"), now = 100)
        assertEquals(0f, animation.movement(100), 0f)
        assertTrue(animation.movement(300) in 0.5f..0.99f)
        assertEquals(1f, animation.movement(600), 0f)
    }

    @Test
    fun `skipping forgets everything that waits`() {
        animation.add(listOf("a", "b"), now = 0)
        animation.skip()
        assertFalse(animation.isRunning)
        animation.add(listOf("c"), now = 10)
        assertEquals(listOf("a", "c"), started)
    }
}

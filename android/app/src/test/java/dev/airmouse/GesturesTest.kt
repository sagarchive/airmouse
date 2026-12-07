package dev.airmouse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturesTest {
    private val log = mutableListOf<String>()
    private val g = Gestures(object : PadOut {
        override fun move(dx: Int, dy: Int) { log += "move" }
        override fun scroll(wheel: Int, pan: Int) { log += "scroll $wheel $pan" }
        override fun button(bit: Int, down: Boolean) { log += "btn $bit ${if (down) "down" else "up"}" }
        override fun gesture(g: Gesture) { log += g.name }
    })
    private var t = 0L

    /** Fingers start at [from] and move by (dx, dy) in [steps] frames of 10 ms. */
    private fun swipe(from: List<Pair<Float, Float>>, dx: Float, dy: Float, steps: Int = 10, lift: Boolean = true) {
        g.update(from, t)
        for (s in 1..steps) { t += 10; g.update(from.map { (x, y) -> x + dx * s / steps to y + dy * s / steps }, t) }
        if (lift) { t += 5; g.update(emptyList(), t) }
    }
    private fun tap(vararg p: Pair<Float, Float>) { g.update(p.toList(), t); t += 60; g.update(emptyList(), t) }
    private fun clicks(bit: Int) = log.count { it == "btn $bit down" }

    @Test fun singleTapClicksAfterDelay() {
        tap(100f to 100f)
        assertEquals(0, clicks(Hid.LEFT))
        t += 300; g.tick(t)
        assertEquals(listOf("btn 1 down", "btn 1 up"), log)
        assertTrue(!g.needsTick)
    }

    @Test fun tapToClickOffIgnoresTaps() {
        g.tapClick = false
        tap(100f to 100f); tap(100f to 100f, 160f to 100f)
        t += 500; g.tick(t)
        assertEquals(0, clicks(Hid.LEFT)); assertEquals(0, clicks(Hid.RIGHT))
    }

    @Test fun scrollGainScalesScroll() {
        g.scrollGain = 2.0
        swipe(listOf(100f to 300f, 160f to 300f), 0f, -200f)
        val total = log.filter { it.startsWith("scroll") }.sumOf { it.split(" ")[1].toInt() }
        assertEquals(20, total) // 200 px at gain 2 = 20 wheel steps (1.0 gives 10)
    }

    @Test fun doubleTapIsDoubleClick() {
        tap(100f to 100f); t += 100; tap(100f to 100f)
        assertEquals(2, clicks(Hid.LEFT))
        t += 500; g.tick(t)
        assertEquals(2, clicks(Hid.LEFT))
    }

    @Test fun tapThenDragHoldsButton() {
        tap(100f to 100f); t += 100
        swipe(listOf(100f to 100f), 200f, 0f)
        assertEquals("btn 1 down", log.first())
        assertTrue("move" in log)
        assertEquals("btn 1 up", log.last())
        assertEquals(1, clicks(Hid.LEFT))
    }

    @Test fun oneFingerMovesWithoutClicking() {
        swipe(listOf(100f to 100f), 300f, 0f)
        t += 500; g.tick(t)
        assertTrue(log.all { it == "move" })
    }

    @Test fun twoAndThreeFingerTaps() {
        tap(100f to 100f, 200f to 100f)
        tap(100f to 100f, 200f to 100f, 300f to 100f)
        assertEquals(listOf("btn 2 down", "btn 2 up", "btn 4 down", "btn 4 up"), log)
    }

    @Test fun twoFingerScrollIsNaturalAndHasMomentum() {
        swipe(listOf(100f to 800f, 200f to 800f), 0f, -400f) // fingers up, fast
        val during = log.size
        assertTrue(log.all { it.startsWith("scroll ") && it.split(" ")[1].toInt() >= 0 })
        assertTrue(g.needsTick)
        repeat(200) { t += 16; g.tick(t) }
        assertTrue("momentum kept scrolling", log.size > during)
        assertTrue(!g.needsTick)
    }

    @Test fun slowScrollHasNoMomentum() {
        swipe(listOf(100f to 800f, 200f to 800f), 0f, -100f, steps = 50, lift = false)
        t += 200; g.update(emptyList(), t) // fingers rested before lifting
        assertTrue(!g.needsTick)
    }

    @Test fun pinchZooms() {
        swipe(listOf(400f to 500f, 500f to 500f), 0f, 0f, steps = 1, lift = false)
        // spread fingers apart symmetrically: centroid stays, span grows 300 px
        for (s in 1..10) { t += 10; g.update(listOf(400f - 15 * s to 500f, 500f + 15 * s to 500f), t) }
        t += 5; g.update(emptyList(), t)
        assertTrue(log.isNotEmpty() && log.all { it == "ZOOM_IN" })
    }

    @Test fun threeFingerSwipeFiresOnce() {
        swipe(listOf(100f to 500f, 200f to 500f, 300f to 500f), -500f, 0f)
        assertEquals(listOf("SWIPE_LEFT"), log)
    }

    @Test fun linuxAndWindowsShortcuts() {
        assertEquals((Hid.CTRL or Hid.ALT) to Hid.KEY_RIGHT, shortcut("Linux", Gesture.SWIPE_LEFT))
        assertEquals(Hid.GUI to Hid.KEY_D, shortcut("Linux", Gesture.SWIPE_DOWN))
        assertEquals((Hid.CTRL or Hid.GUI) to Hid.KEY_RIGHT, shortcut("Windows", Gesture.SWIPE_LEFT))
        assertEquals(Hid.GUI to Hid.KEY_TAB, shortcut("Windows", Gesture.SWIPE_UP))
    }

    @Test fun guessesOsFromName() {
        assertEquals("macOS", guessOs("Studio’s MacBook Air"))
        assertEquals("Windows", guessOs("DESKTOP-7Q2"))
        assertEquals("Linux", guessOs("thinkpad-arch"))
    }

    @Test fun macShortcutsMatchSystemDefaults() {
        assertEquals(Hid.CTRL to Hid.KEY_UP, shortcut("macOS", Gesture.SWIPE_UP))      // Mission Control
        assertEquals(Hid.CTRL to Hid.KEY_RIGHT, shortcut("macOS", Gesture.SWIPE_LEFT)) // next Space
        assertEquals(Hid.GUI to Hid.KEY_EQUAL, shortcut("macOS", Gesture.ZOOM_IN))
    }
}

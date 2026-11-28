package dev.airmouse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AirTapsTest {
    private val log = mutableListOf<String>()
    private val taps = AirTaps { bit, down -> log += "$bit ${if (down) "down" else "up"}" }
    private val one = listOf(500f to 900f)
    private val two = listOf(450f to 900f, 650f to 900f)

    @Test fun tapClicksLeft() {
        taps.update(one, 0); taps.update(emptyList(), 80)
        assertEquals(listOf("1 down", "1 up"), log)
    }

    @Test fun twoFingerTapClicksRight() {
        taps.update(two, 0); taps.update(emptyList(), 90)
        assertEquals(listOf("2 down", "2 up"), log)
    }

    @Test fun pressAndHoldDrags() {
        taps.update(one, 0)
        taps.tick(200); assertTrue(log.isEmpty())
        taps.tick(400); assertEquals(listOf("1 down"), log)
        taps.update(emptyList(), 2000)
        assertEquals(listOf("1 down", "1 up"), log)
    }

    @Test fun holdToMoveNeverPresses() {
        taps.holdDrag = false
        taps.update(one, 0); taps.tick(1000); taps.update(emptyList(), 1500)
        assertTrue(log.isEmpty())
        assertTrue(!taps.thumbDown)
    }

    @Test fun slidingThumbIsNotATap() {
        taps.update(one, 0); taps.update(listOf(600f to 900f), 50); taps.update(emptyList(), 100)
        assertTrue(log.isEmpty())
    }
}

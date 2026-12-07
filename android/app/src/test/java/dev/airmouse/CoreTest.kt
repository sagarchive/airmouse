package dev.airmouse

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class CoreTest {
    @Test fun keyboardLayoutsTypeTheRightKeys() {
        assertEquals(Hid.SHIFT to 0x1F, Hid.keyFor('@'))                       // US: Shift+2
        assertEquals(Hid.SHIFT to 0x34, Hid.keyFor('@', "uk", "Windows"))      // UK PC: Shift+'
        assertEquals(Hid.SHIFT to 0x1F, Hid.keyFor('@', "uk", "macOS"))        // Mac British: Shift+2
        assertEquals(Hid.ALT to 0x20, Hid.keyFor('#', "uk", "macOS"))          // Mac British: Option+3
        assertEquals(0 to 0x1D, Hid.keyFor('y', "de", "Windows"))             // QWERTZ: y on the Z key
        assertEquals(Hid.RALT to 0x14, Hid.keyFor('@', "de", "Windows"))       // AltGr+Q
        assertEquals(Hid.ALT to 0x0F, Hid.keyFor('@', "de", "macOS"))          // Option+L
        assertEquals(0 to 0x2F, Hid.keyFor('ü', "de", "Linux"))
        assertEquals(null, Hid.keyFor('ü'))                                    // not on a US keyboard
    }

    @Test fun descriptorCollectionsBalancedAndInputBitsMatchReport() {
        // Walk HID short items: sum Input bits, check collections close.
        val d = Hid.DESCRIPTOR
        var i = 0; var depth = 0; var size = 0; var count = 0; var id = 0
        val bits = mutableMapOf<Int, Int>()
        while (i < d.size) {
            val prefix = d[i].toInt() and 0xFF
            val len = intArrayOf(0, 1, 2, 4)[prefix and 3]
            var v = 0
            for (k in 0 until len) v = v or ((d[i + 1 + k].toInt() and 0xFF) shl (8 * k))
            when (prefix and 0xFC) {
                0xA0 -> depth++
                0xC0 -> depth--
                0x74 -> size = v
                0x94 -> count = v
                0x84 -> id = v
                0x80 -> bits[id] = (bits[id] ?: 0) + size * count
            }
            i += 1 + len
        }
        assertEquals(d.size, i)
        assertEquals(0, depth)
        assertEquals(mapOf(
            Hid.REPORT_ID to Hid.report(0, 0, 0).size * 8,
            Hid.KEYS_ID to Hid.keys(0).size * 8,
            Hid.BATTERY_ID to Hid.battery(50).size * 8,
            Hid.CONSUMER_ID to Hid.consumer(Hid.VOL_UP).size * 8,
        ), bits)
    }

    @Test fun reportIsLittleEndianSignedAndClamped() {
        assertArrayEquals(byteArrayOf(1, 0xFF.toByte(), 0xFF.toByte(), 0x00, 0x01, 0x81.toByte(), 5),
            Hid.report(Hid.LEFT, -1, 256, -500, 5))
        val r = Hid.report(0, 99999, -99999)
        assertEquals(32767, (r[1].toInt() and 0xFF) or (r[2].toInt() shl 8))
        assertEquals(-32767, (r[3].toInt() and 0xFF) or (r[4].toInt() shl 8))
    }

    @Test fun usLayoutKeys() {
        assertEquals(0 to 0x04, Hid.keyFor('a'))
        assertEquals(Hid.SHIFT to 0x1D, Hid.keyFor('Z'))
        assertEquals(0 to 0x27, Hid.keyFor('0'))
        assertEquals(Hid.SHIFT to 0x1F, Hid.keyFor('@'))
        assertEquals(0 to 0x31, Hid.keyFor('\\'))
        assertEquals(Hid.SHIFT to 0x34, Hid.keyFor('"'))
        assertEquals(0 to 0x38, Hid.keyFor('/'))
        assertEquals(Hid.SHIFT to 0x38, Hid.keyFor('?'))
        assertEquals(null, Hid.keyFor('é'))
        // every printable ASCII char has a key
        assertTrue((' '..'~').all { Hid.keyFor(it) != null })
    }

    @Test fun accumulatorLosesNothing() {
        val a = Accumulator(); var out = 0
        repeat(1000) { out += a.take(0.25) }
        assertEquals(250, out)
        repeat(1000) { out += a.take(-0.75) }
        assertEquals(-500, out)
    }

    @Test fun oneEuroKillsRestJitterButFollowsFastMotion() {
        val f = OneEuro(0.8, 0.5); val rnd = Random(1); val dt = 0.01
        f.filter(0.0, dt)
        var maxRest = 0.0
        repeat(500) { maxRest = maxOf(maxRest, abs(f.filter(rnd.nextDouble(-0.01, 0.01), dt))) }
        assertTrue("rest jitter $maxRest", maxRest < 0.005) // ±0.01 noise in, under half out
        var y = 0.0
        repeat(10) { y = f.filter(3.0, dt) } // 100 ms after a fast flick
        assertTrue("lag too high: $y", y > 2.0)
    }

    @Test fun airYawWorksFlatAndUpright() {
        val nanos = 1_000_000_000L
        for ((g, w) in listOf(floatArrayOf(0f, 0f, 9.8f) to floatArrayOf(0f, 0f, 1f),   // flat, turn left about Z
                              floatArrayOf(0f, 9.8f, 0f) to floatArrayOf(0f, 1f, 0f))) { // upright, turn left about Y
            val p = AirPointer(); p.gravity(g[0], g[1], g[2])
            var sx = 0; var sy = 0
            repeat(100) { val (dx, dy) = p.step(w[0], w[1], w[2], 0.01, 2 * nanos); sx += dx; sy += dy }
            assertTrue("left turn must move left: $sx", sx < -500)
            assertEquals(0, sy)
        }
    }

    @Test fun freezeSuppressesClickWobble() {
        val p = AirPointer(); p.freeze(0)
        val (dx, dy) = p.step(5f, 0f, 5f, 0.01, 100_000_000) // 100 ms < 150 ms freeze
        assertEquals(0 to 0, dx to dy)
    }

    @Test fun trackpadAccelFollowsSpeedNotEventRate() {
        // The same 40 ms swipe as 120 Hz batched events or 240 Hz unbuffered ones moves the cursor the same.
        fun swipe(stepMs: Double): Int { val p = TrackpadPointer(); var x = 0; val n = (40 / stepMs).toInt(); repeat(n) { x += p.step((400 / n).toFloat(), 0f, stepMs).first }; return x }
        assertTrue(abs(swipe(8.0) - swipe(4.0)) <= 2)
    }
}

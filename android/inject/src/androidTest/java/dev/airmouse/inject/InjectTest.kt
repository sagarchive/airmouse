package dev.airmouse.inject

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Injects real multi-pointer touchscreen events into the foreground app. */
class InjectTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private val cx = (args.getString("x") ?: "720").toFloat()
    private val cy = (args.getString("y") ?: "1700").toFloat()
    private val dist = (args.getString("dist") ?: "600").toFloat()

    /** Finger positions (x, y) for the given fraction of the movement. */
    private fun interface Layout {
        fun at(t: Float): List<Pair<Float, Float>>
    }

    private fun fingers(n: Int, dx: Float = 0f, dy: Float = 0f) = Layout { t ->
        List(n) { i -> Pair(cx + (i - (n - 1) / 2f) * SPACING + dx * t, cy + dy * t) }
    }

    private fun send(downTime: Long, action: Int, pts: List<Pair<Float, Float>>) {
        val props = Array(pts.size) { i ->
            PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER }
        }
        val coords = Array(pts.size) { i ->
            PointerCoords().apply { x = pts[i].first; y = pts[i].second; pressure = 1f; size = 0.05f }
        }
        val ev = MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(), action, pts.size, props, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        try {
            assertTrue("injectInputEvent rejected action $action", instrumentation.uiAutomation.injectInputEvent(ev, true))
        } finally {
            ev.recycle()
        }
    }

    /** One complete touch: down, move over [moveMs], hold [holdMs], up. */
    private fun touch(layout: Layout, pressMs: Long, moveMs: Long = 0, holdMs: Long = 0) {
        val downTime = SystemClock.uptimeMillis()
        val n = layout.at(0f).size
        for (i in 0 until n) {
            val action = if (i == 0) MotionEvent.ACTION_DOWN
            else MotionEvent.ACTION_POINTER_DOWN or (i shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            send(downTime, action, layout.at(0f).take(i + 1))
        }
        val frames = if (moveMs > 0) (moveMs / FRAME_MS).toInt() else 0
        for (f in 1..frames) {
            SystemClock.sleep(FRAME_MS)
            send(downTime, MotionEvent.ACTION_MOVE, layout.at(f.toFloat() / frames))
        }
        SystemClock.sleep(if (frames > 0) holdMs else pressMs)
        val end = layout.at(if (frames > 0) 1f else 0f)
        for (i in n - 1 downTo 1) {
            send(downTime, MotionEvent.ACTION_POINTER_UP or (i shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), end.take(i + 1))
        }
        send(downTime, MotionEvent.ACTION_UP, end.take(1))
    }

    private fun pinch(from: Float, to: Float) = Layout { t ->
        val half = (from + (to - from) * t) / 2f
        listOf(Pair(cx - half, cy), Pair(cx + half, cy))
    }

    private fun tap(n: Int) = touch(fingers(n), pressMs = 60)

    @Test
    fun inject() {
        when (val gesture = args.getString("gesture")) {
            "tap1" -> tap(1)
            "tap2" -> tap(2)
            "tap3" -> tap(3)
            "doubletap" -> { tap(1); SystemClock.sleep(120); tap(1) }
            "tapdrag" -> {
                tap(1); SystemClock.sleep(120)
                touch(fingers(1, dx = dist), 0, moveMs = 300)
            }
            "move_right" -> touch(fingers(1, dx = dist), 0, moveMs = 300)
            "move_down" -> touch(fingers(1, dy = dist), 0, moveMs = 300)
            "scroll_up" -> touch(fingers(2, dy = -dist), 0, moveMs = 500, holdMs = 150)
            "scroll_down" -> touch(fingers(2, dy = dist), 0, moveMs = 500, holdMs = 150)
            "fling_up" -> touch(fingers(2, dy = -dist), 0, moveMs = 120)
            "pinch_out" -> touch(pinch(200f, 200f + dist), 0, moveMs = 400)
            "pinch_in" -> touch(pinch(200f + dist, 200f), 0, moveMs = 400)
            "swipe3_left" -> touch(fingers(3, dx = -dist), 0, moveMs = 300)
            "swipe3_right" -> touch(fingers(3, dx = dist), 0, moveMs = 300)
            "swipe3_up" -> touch(fingers(3, dy = -dist), 0, moveMs = 300)
            "swipe3_down" -> touch(fingers(3, dy = dist), 0, moveMs = 300)
            "hold3" -> touch(fingers(3), pressMs = 2000)
            else -> fail("Missing or unknown gesture '$gesture'. Supported: $NAMES")
        }
    }

    private companion object {
        const val SPACING = 170f
        const val FRAME_MS = 12L
        const val NAMES = "tap1, tap2, tap3, doubletap, tapdrag, move_right, move_down, scroll_up, " +
            "scroll_down, fling_up, pinch_out, pinch_in, swipe3_left, swipe3_right, swipe3_up, " +
            "swipe3_down, hold3"
    }
}

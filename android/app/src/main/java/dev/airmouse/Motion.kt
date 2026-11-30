package dev.airmouse

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

/** 1€ filter (Casiez, Roussel, Vogel, CHI 2012): low jitter at rest, low lag when moving fast. */
class OneEuro(private val minCutoff: Double, private val beta: Double, private val dCutoff: Double = 1.0) {
    private var x = Double.NaN
    private var dx = 0.0

    private fun alpha(cutoff: Double, dt: Double): Double {
        val tau = 1.0 / (2 * PI * cutoff)
        return 1.0 / (1.0 + tau / dt)
    }

    fun filter(value: Double, dt: Double): Double {
        if (x.isNaN()) { x = value; return value }
        val d = (value - x) / dt
        dx += alpha(dCutoff, dt) * (d - dx)
        val cutoff = minCutoff + beta * abs(dx)
        x += alpha(cutoff, dt) * (value - x)
        return x
    }

    fun reset() { x = Double.NaN; dx = 0.0 }
}

/** Turns float deltas into integer HID counts without losing the fractional remainder. */
class Accumulator {
    private var rest = 0.0
    fun take(v: Double): Int {
        rest += v
        val whole = rest.toInt() // truncates toward zero, remainder keeps the sign
        rest -= whole
        return whole
    }
    fun reset() { rest = 0.0 }
}

/**
 * Gyro → cursor counts. Yaw is measured around gravity, so the cursor tracks the same
 * whether the phone is held flat or upright.
 */
class AirPointer(
    var gain: Double = 900.0,          // counts per radian; calibration knob
    minCutoff: Double = 0.8, beta: Double = 0.5, // 1€ knobs: lower minCutoff = less jitter, higher beta = less lag
) {
    private val fx = OneEuro(minCutoff, beta)
    private val fy = OneEuro(minCutoff, beta)
    private val ax = Accumulator()
    private val ay = Accumulator()
    private var g = doubleArrayOf(0.0, 0.0, 1.0)
    private var frozenUntilNs = 0L

    fun gravity(x: Float, y: Float, z: Float) {
        val n = sqrt((x * x + y * y + z * z).toDouble())
        if (n > 1e-3) g = doubleArrayOf(x / n, y / n, z / n)
    }

    /** Suppress motion briefly around a click so pressing doesn't drag the cursor. */
    fun freeze(nowNs: Long, ms: Long = 150) { frozenUntilNs = nowNs + ms * 1_000_000 }

    /** ω in rad/s (device frame), dt in seconds. Returns (dx, dy) counts. */
    fun step(wx: Float, wy: Float, wz: Float, dt: Double, nowNs: Long): Pair<Int, Int> {
        val yaw = wx * g[0] + wy * g[1] + wz * g[2]
        // Horizontal axis = device X with its gravity component removed.
        val gx = g[0]
        val hx = 1 - gx * gx; val hy = -gx * g[1]; val hz = -gx * g[2]
        val hn = sqrt(hx * hx + hy * hy + hz * hz)
        val pitch = if (hn > 1e-3) (wx * hx + wy * hy + wz * hz) / hn else wx.toDouble()

        val vx = fx.filter(-yaw, dt)
        val vy = fy.filter(-pitch, dt)
        if (nowNs < frozenUntilNs) return 0 to 0
        return ax.take(vx * gain * dt) to ay.take(vy * gain * dt)
    }

    fun reset() { fx.reset(); fy.reset(); ax.reset(); ay.reset() }
}

/** Finger delta (px) → counts, with mild acceleration like a laptop trackpad. */
class TrackpadPointer(var gain: Double = 1.2, var accel: Double = 0.015) {
    var boost = 1.0 // > 1 on a small pad (Keys screen) so crossing the pad still crosses the screen
    private val ax = Accumulator()
    private val ay = Accumulator()
    /** [dtMs] since the last sample: acceleration follows finger speed, not event rate, so it feels
     *  the same at 60 Hz batched or 240 Hz unbuffered touch. Speed is px per tuning frame. */
    fun step(dxPx: Float, dyPx: Float, dtMs: Double = FRAME_MS): Pair<Int, Int> {
        val speed = sqrt((dxPx * dxPx + dyPx * dyPx).toDouble()) * FRAME_MS / dtMs.coerceAtLeast(3.0)
        val k = gain * boost * (1 + accel * speed)
        return ax.take(dxPx * k) to ay.take(dyPx * k)
    }
    fun reset() { ax.reset(); ay.reset() }
}

private const val FRAME_MS = 8.3 // one 120 Hz frame: the S24 Ultra rate the accel was tuned at

package dev.airmouse

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max

enum class Gesture { SWIPE_LEFT, SWIPE_RIGHT, SWIPE_UP, SWIPE_DOWN, ZOOM_IN, ZOOM_OUT }

interface PadOut {
    fun move(dx: Int, dy: Int)
    fun scroll(wheel: Int, pan: Int)
    fun button(bit: Int, down: Boolean)
    fun gesture(g: Gesture)
}

/** OS shortcut (modifiers, key) for a gesture. A HID mouse has no gesture channel, so we send keys. */
fun shortcut(os: String, g: Gesture): Pair<Int, Int> = with(Hid) {
    when (os) {
        "macOS" -> when (g) { // Ctrl+arrows = Spaces / Mission Control / App Exposé; Cmd +/- = zoom
            Gesture.SWIPE_LEFT -> CTRL to KEY_RIGHT
            Gesture.SWIPE_RIGHT -> CTRL to KEY_LEFT
            Gesture.SWIPE_UP -> CTRL to KEY_UP
            Gesture.SWIPE_DOWN -> CTRL to KEY_DOWN
            Gesture.ZOOM_IN -> GUI to KEY_EQUAL
            Gesture.ZOOM_OUT -> GUI to KEY_MINUS
        }
        "Windows" -> when (g) { // Ctrl+Win+arrows = desktops, Win+Tab = Task View, Win+D = desktop
            Gesture.SWIPE_LEFT -> (CTRL or GUI) to KEY_RIGHT
            Gesture.SWIPE_RIGHT -> (CTRL or GUI) to KEY_LEFT
            Gesture.SWIPE_UP -> GUI to KEY_TAB
            Gesture.SWIPE_DOWN -> GUI to KEY_D
            Gesture.ZOOM_IN -> CTRL to KEY_EQUAL
            Gesture.ZOOM_OUT -> CTRL to KEY_MINUS
        }
        // GNOME/Ubuntu defaults: Ctrl+Alt+arrows = workspaces, Super = overview, Super+D = show desktop (Ubuntu).
        // KDE Plasma has no matching defaults; its users bind these keys themselves.
        else -> when (g) {
            Gesture.SWIPE_LEFT -> (CTRL or ALT) to KEY_RIGHT
            Gesture.SWIPE_RIGHT -> (CTRL or ALT) to KEY_LEFT
            Gesture.SWIPE_UP -> GUI to 0
            Gesture.SWIPE_DOWN -> GUI to KEY_D
            Gesture.ZOOM_IN -> CTRL to KEY_EQUAL
            Gesture.ZOOM_OUT -> CTRL to KEY_MINUS
        }
    }
}

/** Best first guess of a computer's OS from its Bluetooth name; the user can change it in Settings. */
fun guessOs(name: String): String {
    val n = name.lowercase()
    return when {
        listOf("mac", "imac", "macbook").any { it in n } -> "macOS"
        n.startsWith("desktop-") || n.startsWith("laptop-") || "windows" in n -> "Windows"
        listOf("linux", "ubuntu", "fedora", "arch", "debian", "thinkpad").any { it in n } -> "Linux"
        else -> "macOS"
    }
}

/**
 * Mac-trackpad-style gestures from raw finger positions (px) and time (ms).
 * Android-free so it runs in JVM tests. Call [update] on every touch event with the
 * fingers still down (empty list = all lifted), and [tick] every frame while [needsTick].
 */
class Gestures(private val out: PadOut, private val pointer: TrackpadPointer = TrackpadPointer()) {
    private enum class Mode { NONE, SCROLL, PINCH, DONE }

    private var mode = Mode.NONE
    private var n = 0
    private var maxN = 0
    private var t0 = 0L
    private var lastT = 0L
    private var cx = 0f
    private var cy = 0f
    private var span = 0f
    private var span0 = 0f
    private var travel = 0f
    private var sx = 0f
    private var sy = 0f
    private val wheel = Accumulator()
    private val pan = Accumulator()
    private var vx = 0.0 // scroll velocity, px/ms
    private var vy = 0.0
    private var momentum = false
    private var clickAt = -1L // a single tap clicks only after this deadline, so a 2nd tap can make it a drag
    private var dragArmed = false
    private var dragging = false

    var tapClick = true    // off: taps don't click; the LEFT / RIGHT buttons do
    var scrollGain = 1.0   // Settings > Scroll speed

    val needsTick get() = clickAt >= 0 || momentum

    fun update(pts: List<Pair<Float, Float>>, t: Long) {
        if (pts.isEmpty()) { if (n > 0) end(t); n = 0; return }
        val x = pts.map { it.first }.average().toFloat()
        val y = pts.map { it.second }.average().toFloat()
        val s = if (pts.size >= 2) hypot(pts[0].first - pts[1].first, pts[0].second - pts[1].second) else 0f
        if (n == 0) start(t)
        if (pts.size != n) { // finger count changed: re-anchor so the centroid jump isn't motion
            n = pts.size; maxN = max(maxN, n)
            cx = x; cy = y; span = s; span0 = s; sx = 0f; sy = 0f; lastT = t
            return
        }
        val dx = x - cx; val dy = y - cy
        val dt = (t - lastT).coerceAtLeast(1)
        cx = x; cy = y; lastT = t
        travel += hypot(dx, dy); sx += dx; sy += dy
        when (maxN) {
            1 -> point(dx, dy, dt)
            2 -> if (n == 2) two(dx, dy, s, dt)
            else -> if (n >= 3) three()
        }
    }

    fun tick(t: Long) {
        if (clickAt in 0..t) { click(Hid.LEFT); clickAt = -1 }
        if (!momentum) return
        val dt = (t - lastT).coerceAtLeast(1)
        lastT = t
        val k = exp(-dt / 325.0) // iOS-like deceleration time constant
        vx *= k; vy *= k
        emitScroll(vx * dt, vy * dt)
        if (hypot(vx, vy) < 0.02) momentum = false
    }

    private fun start(t: Long) {
        if (clickAt >= 0) { if (t < clickAt) dragArmed = true else click(Hid.LEFT); clickAt = -1 } else dragArmed = false
        momentum = false; mode = Mode.NONE
        t0 = t; lastT = t; travel = 0f; maxN = 0; vx = 0.0; vy = 0.0
        pointer.reset(); wheel.reset(); pan.reset()
    }

    private fun point(dx: Float, dy: Float, dt: Long) {
        if (dragArmed && !dragging && travel > 10) { dragging = true; out.button(Hid.LEFT, true) }
        val (mx, my) = pointer.step(dx, dy, dt.toDouble())
        if (mx != 0 || my != 0) out.move(mx, my)
    }

    private fun two(dx: Float, dy: Float, s: Float, dt: Long) {
        if (mode == Mode.NONE) {
            if (abs(s - span0) > 40) { mode = Mode.PINCH; span = s }
            else if (hypot(sx, sy) > 15) mode = Mode.SCROLL
        }
        when (mode) {
            Mode.PINCH -> if (abs(s - span) > 60) {
                out.gesture(if (s > span) Gesture.ZOOM_IN else Gesture.ZOOM_OUT); span = s
            }
            Mode.SCROLL -> {
                emitScroll(dx.toDouble(), dy.toDouble())
                vx = 0.6 * vx + 0.4 * dx / dt; vy = 0.6 * vy + 0.4 * dy / dt
            }
            else -> Unit
        }
    }

    private fun three() {
        if (mode == Mode.DONE || max(abs(sx), abs(sy)) < 120) return
        out.gesture(
            if (abs(sx) > abs(sy)) { if (sx < 0) Gesture.SWIPE_LEFT else Gesture.SWIPE_RIGHT }
            else { if (sy < 0) Gesture.SWIPE_UP else Gesture.SWIPE_DOWN },
        )
        mode = Mode.DONE // one shortcut per swipe
    }

    private fun end(t: Long) {
        val tap = mode == Mode.NONE && travel < 12 && t - t0 < 250 // a pinch barely moves the centroid
        when {
            dragging -> { out.button(Hid.LEFT, false); dragging = false }
            dragArmed -> { click(Hid.LEFT); if (tap) click(Hid.LEFT) } // the deferred tap, + 2nd tap = double-click
            tap && !tapClick -> Unit
            tap -> when (maxN) {
                1 -> clickAt = t + 250
                2 -> click(Hid.RIGHT)
                else -> click(Hid.MIDDLE)
            }
            mode == Mode.SCROLL && t - lastT < 50 && hypot(vx, vy) > 0.3 -> { momentum = true; lastT = t }
        }
        dragArmed = false
    }

    // Fingers move up → content moves up, like a Mac trackpad. macOS "natural scrolling" also applies to wheels.
    private fun emitScroll(dx: Double, dy: Double) {
        val w = wheel.take(-dy * scrollGain / 20); val p = pan.take(dx * scrollGain / 20)
        if (w != 0 || p != 0) out.scroll(w, p)
    }

    private fun click(bit: Int) { out.button(bit, true); out.button(bit, false) }
}

/**
 * Air-mode panel taps: tap = left click, two-finger tap = right click, press and hold = hold the left
 * button (drag by waving the phone). With [holdDrag] off (Hold to move), a resting thumb means "move",
 * so holding never presses the button. Call [tick] every frame while [needsTick].
 */
class AirTaps(private val button: (bit: Int, down: Boolean) -> Unit) {
    var holdDrag = true
    var thumbDown = false
        private set
    private var holding = false
    private var t0 = 0L
    private var maxN = 0
    private var n = 0
    private var travel = 0f
    private var lx = 0f
    private var ly = 0f

    val needsTick get() = thumbDown && holdDrag && !holding && maxN == 1

    fun update(pts: List<Pair<Float, Float>>, t: Long) {
        if (pts.isEmpty()) { if (thumbDown) end(t); return }
        val x = pts.map { it.first }.average().toFloat()
        val y = pts.map { it.second }.average().toFloat()
        if (!thumbDown) { thumbDown = true; t0 = t; maxN = 0; travel = 0f; n = 0 }
        if (pts.size != n) { n = pts.size; maxN = max(maxN, n); lx = x; ly = y; return } // re-anchor, no jump
        travel += hypot(x - lx, y - ly); lx = x; ly = y
    }

    fun tick(t: Long) {
        if (needsTick && travel < SLOP && t - t0 >= HOLD_MS) { holding = true; button(Hid.LEFT, true) }
    }

    private fun end(t: Long) {
        thumbDown = false
        when {
            holding -> { holding = false; button(Hid.LEFT, false) }
            travel < SLOP && t - t0 < TAP_MS -> {
                val bit = if (maxN >= 2) Hid.RIGHT else Hid.LEFT
                button(bit, true); button(bit, false)
            }
        }
    }

    private companion object {
        const val SLOP = 24f   // px a thumb may drift while the phone is waved
        const val TAP_MS = 250L
        const val HOLD_MS = 350L
    }
}

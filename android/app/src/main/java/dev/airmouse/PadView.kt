package dev.airmouse

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View

/**
 * The trackpad surface. It forwards every touch event to [UiActions.padTouch] untouched and only
 * draws: a 48dp square per finger, the reconnect overlay and the optional debug line.
 */
class PadView(ctx: Context, private val actions: UiActions) : View(ctx) {
    var palette: Palette = LIGHT
        set(v) { field = v; invalidate() }
    var retry = false
        set(v) { if (field != v) { field = v; invalidate() } }
    var debugText: String? = null
        set(v) { if (field != v) { field = v; invalidate() } }
    /** First-run help, drawn faintly in the middle until the first touch: a blank pad hides its gestures. */
    var hints: List<String> = emptyList()
        set(v) { if (field != v) { field = v; invalidate() } }
    private var touched = false

    private val d = ctx.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val xs = FloatArray(MAX_FINGERS)
    private val ys = FloatArray(MAX_FINGERS)
    private var fingers = 0

    init {
        contentDescription = "Trackpad. One finger moves, tap clicks, two fingers scroll."
    }

    // Edge swipes belong to the pad, except mid-edge, where Back still works (excludeEdgesButMiddle).
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        excludeEdgesButMiddle(w, h)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        // Deliver moves at the touch panel's rate (often 120–240 Hz), not once per display frame:
        // up to a frame less lag. The HID side coalesces so Bluetooth isn't flooded.
        if (e.actionMasked == MotionEvent.ACTION_DOWN && android.os.Build.VERSION.SDK_INT >= 30) requestUnbufferedDispatch(e)
        actions.padTouch(e)
        touched = true
        fingers = 0
        if (e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL) {
            val lifting = if (e.actionMasked == MotionEvent.ACTION_POINTER_UP) e.actionIndex else -1
            for (i in 0 until minOf(e.pointerCount, MAX_FINGERS)) {
                if (i == lifting) continue
                xs[fingers] = e.getX(i)
                ys[fingers] = e.getY(i)
                fingers++
            }
        }
        invalidate()
        return true
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val border = 2 * d
        paint.style = Paint.Style.FILL
        paint.color = palette.sf
        c.drawRect(0f, 0f, w, h, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = border
        paint.color = palette.rule
        c.drawRect(d, d, w - d, h - d, paint)

        paint.color = palette.acc // live touch points carry the accent
        val half = 24 * d
        for (i in 0 until fingers) c.drawRect(xs[i] - half + d, ys[i] - half + d, xs[i] + half - d, ys[i] + half - d, paint)

        paint.style = Paint.Style.FILL
        if (retry) {
            paint.color = (palette.bg and 0x00FFFFFF) or (158 shl 24) // 62% of bg
            c.drawRect(border, border, w - border, h - border, paint)
            // Centred on the pad, where the eye already is: what happened, then that it fixes itself.
            // Short pad (Keyboard tab on a small phone): the title alone, centred, rather than a clipped second line.
            if (h >= 88 * d) {
                text(c, "Reconnecting…", 20f, Typeface.SANS_SERIF, palette.ink, w / 2, h / 2 - 2 * d, Paint.Align.CENTER, 800)
                text(c, "Paused until the computer is back · retrying every 3 s", 13f, Typeface.SANS_SERIF, palette.mut, w / 2, h / 2 + 24 * d, Paint.Align.CENTER)
            } else {
                val sp = if (h >= 36 * d) 18f else 14f
                text(c, "Reconnecting…", sp, Typeface.SANS_SERIF, palette.ink, w / 2, h / 2 + sp * 0.45f * d, Paint.Align.CENTER, 800)
            }
        }
        if (!retry && !touched && fingers == 0 && h >= 200 * d) { // not on the Keyboard tab's mini pad
            val line = 22 * d
            var y = h / 2 - (hints.size - 1) * line / 2 + 4 * d
            for (s in hints) { text(c, s, 12f, Typeface.SANS_SERIF, palette.mut, w / 2, y, Paint.Align.CENTER); y += line }
        }
        debugText?.let { text(c, it, 12f, Typeface.MONOSPACE, palette.mut, border + 12 * d, h - border - 10 * d) }
    }

    private fun text(
        c: Canvas, s: String, sp: Float, family: Typeface, color: Int, x: Float, bottom: Float,
        align: Paint.Align = Paint.Align.LEFT, weight: Int = 600,
    ) {
        paint.typeface = Typeface.create(family, weight, false)
        paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
        paint.color = color
        paint.textAlign = align
        c.drawText(s, x, bottom - paint.descent(), paint)
        paint.textAlign = Paint.Align.LEFT
    }
}

private const val MAX_FINGERS = 10

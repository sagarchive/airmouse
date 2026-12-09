package dev.airmouse

import android.animation.ObjectAnimator
import android.animation.TimeInterpolator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Resolved design tokens (docs/design/modernist-tokens.css) for one theme. */
class Palette(
    val bg: Int, val sf: Int, val sf2: Int, val ink: Int, val mut: Int, val rule: Int,
    val acc: Int, val accP: Int, val accInk: Int, val onAcc: Int, val accT: Int,
)

private fun argb(v: Long) = v.toInt()

val LIGHT = Palette(
    argb(0xFFF3F2F2), argb(0xFFEAE9E9), argb(0xFFD7D3D3), argb(0xFF201E1D), argb(0xFF605D5D), argb(0x66201E1D),
    argb(0xFFEC3013), argb(0xFFAE1800), argb(0xFFAE1800), argb(0xFFFFFFFF), argb(0xFFFFE0D9),
)
// True black (OLED): black pixels are off, so it is darker and costs less battery than grey.
// Surfaces sit just above black so the pad edge still reads; rules are a 20% white hairline.
val DARK = Palette(
    argb(0xFF000000), argb(0xFF0A0A0A), argb(0xFF1C1B1B), argb(0xFFF8F4F4), argb(0xFF9B9797), argb(0x33F8F4F4),
    argb(0xFFFF563C), argb(0xFFFF9783), argb(0xFFFF9783), argb(0xFF000000), argb(0xFF3A120B),
)

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

/** dp for sizes, but MATCH / WRAP pass through. */
private fun Context.px(v: Int): Int = if (v < 0) v else dp(v)

/** Adds [v] with a size in dp (or MATCH / WRAP) and margins in dp; returns [v]. */
fun <T : View> LinearLayout.add(
    v: T, w: Int = MATCH, h: Int = WRAP, weight: Float = 0f,
    mt: Int = 0, mb: Int = 0, ms: Int = 0, me: Int = 0,
): T {
    addView(v, LinearLayout.LayoutParams(context.px(w), context.px(h), weight).apply {
        topMargin = context.dp(mt); bottomMargin = context.dp(mb); marginStart = context.dp(ms); marginEnd = context.dp(me)
    })
    return v
}

/** 2dp rule: across a vertical box, or full-height inside a horizontal one. */
fun LinearLayout.addRule(color: Int): View {
    val line = View(context).apply { setBackgroundColor(color) }
    return if (orientation == LinearLayout.VERTICAL) add(line, h = 2) else add(line, w = 2, h = MATCH)
}

/** Sets the text only when it changed, so frequent renders do not trigger layout. */
fun TextView.put(t: String) {
    if (text.toString() != t) text = t
}

/** Exposes selected / checked state to accessibility services. */
fun View.state(on: Boolean, yes: String = "Selected", no: String = "Not selected") {
    isSelected = on
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) stateDescription = if (on) yes else no
}

/** Hard-edged blink: full opacity for half a second, then 15% for half a second. Not started. */
fun blinker(v: View): ObjectAnimator = ObjectAnimator.ofFloat(v, View.ALPHA, 1f, 0.15f).apply {
    duration = 1000
    repeatCount = ObjectAnimator.INFINITE
    interpolator = TimeInterpolator { if (it < 0.5f) 0f else 1f }
    v.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) = cancel()
    })
}

/** Builders for the design's components, tinted with one [Palette]. */
class Kit(val ctx: Context, val p: Palette) {
    fun dp(v: Int) = ctx.dp(v)
    fun face(weight: Int): Typeface = Typeface.create(Typeface.SANS_SERIF, weight, false)

    fun shape(fill: Int, stroke: Int = 0): Drawable = GradientDrawable().apply {
        setColor(fill)
        if (stroke != 0) setStroke(dp(2), stroke)
    }

    /** Flat fill that switches to [pressed] while touched. A fill of 0 is transparent. */
    fun states(normal: Int, pressed: Int, stroke: Int = 0): Drawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), shape(pressed, stroke))
        addState(intArrayOf(), shape(normal, stroke))
    }

    fun box(vertical: Boolean = true, gravity: Int = Gravity.NO_GRAVITY) = LinearLayout(ctx).apply {
        orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        this.gravity = gravity
    }

    fun label(
        text: CharSequence, sp: Float, weight: Int = 400, color: Int = p.ink,
        em: Float = 0f, lh: Float = 0f, caps: Boolean = false,
    ): TextView = TextView(ctx).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        typeface = face(weight)
        setTextColor(color)
        letterSpacing = em
        isAllCaps = caps
        includeFontPadding = false
        if (lh > 0f) lineHeight = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp * lh, resources.displayMetrics).toInt()
    }

    fun icon(res: Int, color: Int = p.ink): ImageView = ImageView(ctx).apply {
        setImageResource(res)
        setColorFilter(color)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun primaryButton(text: String, iconRes: Int = 0, compact: Boolean = false, onClick: () -> Unit): View = box(false, Gravity.CENTER).apply {
        minimumHeight = dp(if (compact) 56 else 64) // compact = same size as secondaryButton, for stacked pairs
        setPadding(dp(20), 0, dp(20), 0)
        background = states(p.acc, p.accP)
        add(label(text, if (compact) 16f else 20f, 800, p.onAcc), w = WRAP)
        if (iconRes != 0) add(icon(iconRes, p.onAcc), w = 20, h = 20, ms = 12)
        setOnClickListener { onClick() }
    }

    fun secondaryButton(text: String, onClick: () -> Unit): View = box(false, Gravity.CENTER).apply {
        minimumHeight = dp(56)
        setPadding(dp(20), 0, dp(20), 0)
        background = states(0, p.sf, p.rule)
        add(label(text, 16f, 800), w = WRAP)
        setOnClickListener { onClick() }
    }

    /** Borderless 48dp icon target with the pressed fill from the design. */
    fun iconButton(res: Int, desc: String, onClick: () -> Unit): View = FrameLayout(ctx).apply {
        minimumWidth = dp(48); minimumHeight = dp(48)
        background = states(0, p.sf)
        contentDescription = desc
        addView(icon(res),FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        setOnClickListener { onClick() }
    }

    /** Borderless text action, e.g. "Done" and "Change". */
    fun textButton(text: String, sp: Float, hPad: Int, onClick: () -> Unit): View = label(text, sp, 800, p.accInk).apply {
        gravity = Gravity.CENTER
        setPadding(dp(hPad), 0, dp(hPad), 0)
        background = states(0, p.sf)
        setOnClickListener { onClick() }
    }

    fun badge(): TextView = label("PLANNED", 10f, 800, p.accInk, em = 0.1f).apply {
        setBackgroundColor(p.accT)
        setPadding(dp(6), dp(2), dp(6), dp(2))
    }

    /** Equal-width radio group inside a 2dp ink border. The setter takes the selected index. */
    fun segmented(desc: String, labels: List<String>, onPick: (Int) -> Unit): Pair<View, (Int) -> Unit> {
        val cells = labels.mapIndexed { i, l ->
            label(l, 15f, 800).apply {
                gravity = Gravity.CENTER
                setPadding(dp(8), 0, dp(8), 0)
                setOnClickListener { onPick(i) }
            }
        }
        val group = box(false).apply {
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = shape(0, p.ink)
            contentDescription = desc
        }
        cells.forEachIndexed { i, c ->
            if (i > 0) group.addRule(p.ink)
            group.add(c, w = 0, h = 48, weight = 1f)
        }
        return group to { sel ->
            cells.forEachIndexed { i, c ->
                c.setBackgroundColor(if (i == sel) p.ink else 0)
                c.setTextColor(if (i == sel) p.bg else p.ink)
                c.state(i == sel)
            }
        }
    }

    /** Settings surface: lifted grey on true black, white on the light grey page (grouped-list convention). */
    val card get() = if (p == DARK) p.sf2 else 0xFFFFFFFF.toInt()

    /**
     * Bottom sheet of choices: title, optional note, then one 56dp row per option with a square radio.
     * Picking closes it; tapping outside, Back, or flicking it down cancels. Sits within thumb reach at the bottom of the screen.
     */
    fun sheet(title: String, note: String?, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        val dialog = android.app.Dialog(ctx)
        val col = SheetBox(ctx) { dialog.dismiss() }.apply { setBackgroundColor(card) }
        col.add(label(title, 20f, 800).apply { setPadding(dp(24), dp(24), dp(24), 0) })
        note?.let { col.add(label(it, 14f, 400, p.mut, lh = 1.3f).apply { setPadding(dp(24), dp(4), dp(24), 0) }) }
        col.add(View(ctx), h = 8)
        labels.forEachIndexed { i, l ->
            val on = i == selected
            val row = col.add(box(false, Gravity.CENTER_VERTICAL).apply {
                setPadding(dp(24), 0, dp(24), 0)
                background = states(0, p.sf)
                contentDescription = l
                state(on)
                setOnClickListener {
                    performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    dialog.dismiss()
                    if (!on) onPick(i)
                }
            }, h = 56)
            row.add(label(l, 16f, if (on) 800 else 400), w = 0, weight = 1f)
            row.add(FrameLayout(ctx).apply { // square radio, the same language as the square switch knob
                background = shape(0, p.ink)
                if (on) addView(View(ctx).apply { setBackgroundColor(p.ink) }, FrameLayout.LayoutParams(dp(10), dp(10), Gravity.CENTER))
            }, w = 20, h = 20)
        }
        val base = dp(16)
        col.setPadding(0, 0, 0, base)
        col.setOnApplyWindowInsetsListener { v, ins -> // clear the gesture bar on edge-to-edge phones
            @Suppress("DEPRECATION") v.setPadding(0, 0, 0, base + ins.systemWindowInsetBottom); ins
        }
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.setContentView(col)
        dialog.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setDimAmount(0.5f)
            setWindowAnimations(android.R.style.Animation_InputMethod) // slides up from the bottom
        }
        dialog.show()
    }

    /** Title and value on top, a 0..100 slider below with Slower / Faster at its ends. The setter takes the value. */
    fun slider(title: String, onChange: (Int) -> Unit): Pair<View, (Int) -> Unit> {
        val col = box().apply { setPadding(dp(24), dp(16), dp(24), dp(12)) }
        val top = col.add(box(false, Gravity.CENTER_VERTICAL))
        top.add(label(title, 16f, 600), w = 0, weight = 1f) // same title style as the switch rows
        val value = top.add(label("", 15f, 800), w = WRAP)
        val bar = col.add(Slider(ctx, p) { v -> value.text = pct(v); onChange(v) }.apply { contentDescription = title }, h = 44, mt = 4)
        val ends = col.add(box(false))
        ends.add(label("Slower", 13f, 400, p.mut), w = 0, weight = 1f)
        ends.add(label("Faster", 13f, 400, p.mut).apply { gravity = Gravity.END }, w = 0, weight = 1f)
        return col to { v -> value.text = pct(v); bar.value = v }
    }

    private fun pct(v: Int) = if (v == 50) "50% · Default" else "$v%" // users can always find their way back

    /** Row with title, sub text and a switch. A [planned] row is badged and disabled. The setter takes the value. */
    fun switch(title: String, sub: String, planned: Boolean, onToggle: (Boolean) -> Unit): Pair<View, (Boolean) -> Unit> {
        val toggle = Toggle(ctx, p)
        val row = box(false, Gravity.CENTER_VERTICAL).apply {
            minimumHeight = dp(72)
            setPadding(dp(24), dp(16), dp(24), dp(16))
        }
        val text = row.add(box(), w = 0, weight = 1f)
        val head = text.add(box(false, Gravity.CENTER_VERTICAL))
        head.add(label(title, 16f, 600), w = WRAP)
        if (planned) head.add(badge(), w = WRAP, ms = 8)
        text.add(label(sub, 14f, 400, p.mut, lh = 1.3f), w = WRAP, mt = 4)
        row.add(toggle, w = 52, h = 32, ms = 12)
        if (planned) {
            toggle.alpha = 0.45f
            row.isEnabled = false
        } else {
            row.setOnClickListener { onToggle(!toggle.on) }
        }
        return row to { on -> toggle.on = on; row.state(on, "On", "Off") }
    }
}

/** 52 x 32dp square switch: 2dp ink border, 20dp knob that slides right when on. */
class Toggle(ctx: Context, private val p: Palette) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val paint = Paint()
    var on = false
        set(v) { field = v; invalidate() }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((52 * d).toInt(), (32 * d).toInt())

    override fun onDraw(c: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = if (on) p.ink else 0
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * d
        paint.color = p.ink
        c.drawRect(d, d, width - d, height - d, paint)
        paint.style = Paint.Style.FILL
        paint.color = if (on) p.bg else p.ink
        val left = (if (on) 26 else 6) * d
        c.drawRect(left, 6 * d, left + 20 * d, 26 * d, paint)
    }
}

/** Indeterminate 2dp bar: a 35%-wide accent block sliding across a rule-coloured track. */
class SlideBar(ctx: Context, private val p: Palette) : View(ctx) {
    private val paint = Paint()

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), context.dp(2))

    override fun onDraw(c: Canvas) {
        paint.color = p.rule
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        val bw = width * 0.35f
        val x = (-1f + 4f * (SystemClock.uptimeMillis() % 1400) / 1400f) * bw
        paint.color = p.acc
        c.drawRect(x, 0f, x + bw, height.toFloat(), paint)
        postInvalidateOnAnimation()
    }
}

/**
 * Keeps edge swipes on this view away from Android's Back gesture, except the middle third of the
 * left and right edges, so Back still works from mid-screen while swipes starting elsewhere on an
 * edge stay on the pad. Call after layout (onSizeChanged or a layout listener).
 */
fun View.excludeEdgesButMiddle(w: Int = width, h: Int = height) {
    if (Build.VERSION.SDK_INT < 29) return
    val edge = context.dp(BACK_EDGE_DP)
    val top = h / 3; val bottom = h - h / 3
    systemGestureExclusionRects = listOf(
        android.graphics.Rect(0, 0, w, top),
        android.graphics.Rect(0, bottom, w, h),
        android.graphics.Rect(edge, top, w - edge, bottom), // middle band, minus the two edge strips
    )
}

private const val BACK_EDGE_DP = 32 // a bit wider than the system's Back-gesture inset on most phones

/**
 * Drag-to-set 0..100 in 5% steps: filled track, square thumb, a tick at 50 (the tuned default).
 * It takes the touch only once the finger moves sideways, so the settings list still scrolls over it.
 */
class Slider(ctx: Context, private val p: Palette, private val onChange: (Int) -> Unit) : View(ctx) {
    var value = 50
        set(v) {
            val c = v.coerceIn(0, 100)
            if (field == c) return
            field = c; invalidate()
            if (Build.VERSION.SDK_INT >= 30) stateDescription = if (c == 50) "$c%, default" else "$c%"
        }
    private val d = ctx.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private val inset get() = 12 * d // half the thumb, so 0 and 100 sit at the ends

    init { isFocusable = true; if (Build.VERSION.SDK_INT >= 30) stateDescription = "50%, default" }

    override fun onDraw(c: Canvas) {
        val y = height / 2f
        // Track spans the full width so its ends line up with the text above and below; the thumb stays inside it.
        val w = width.toFloat()
        val x = inset + (w - 2 * inset) * value / 100f
        paint.color = p.rule; c.drawRect(0f, y - 2 * d, w, y + 2 * d, paint)
        paint.color = p.mut; val m = w / 2; c.drawRect(m - d, y - 9 * d, m + d, y + 9 * d, paint) // default (50%)
        paint.color = p.ink; c.drawRect(0f, y - 2 * d, x, y + 2 * d, paint)
        c.drawRect(x - 12 * d, y - 12 * d, x + 12 * d, y + 12 * d, paint)
    }

    private fun setFrom(px: Float) {
        val v = (((px - inset) / (width - 2 * inset) * 100f) / 5f).let { Math.round(it) * 5 }.coerceIn(0, 100)
        if (v == value) return
        value = v
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        onChange(v)
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility") // TalkBack adjusts it with scroll actions below
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; dragging = false }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (!dragging && kotlin.math.abs(e.x - downX) > slop && kotlin.math.abs(e.x - downX) > kotlin.math.abs(e.y - downY)) {
                    dragging = true; parent.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) setFrom(e.x)
            }
            android.view.MotionEvent.ACTION_UP -> { if (!dragging) setFrom(e.x); parent.requestDisallowInterceptTouchEvent(false) }
            android.view.MotionEvent.ACTION_CANCEL -> parent.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    override fun onInitializeAccessibilityNodeInfo(info: android.view.accessibility.AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = android.widget.SeekBar::class.java.name
        info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, args: android.os.Bundle?): Boolean {
        val step = when (action) {
            android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> 5
            android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -5
            else -> return super.performAccessibilityAction(action, args)
        }
        val v = (value + step).coerceIn(0, 100)
        if (v != value) { value = v; onChange(v) }
        return true
    }
}

/**
 * Bottom sheet body that follows a downward drag and is dismissed by a flick, even a short one, or by pulling it
 * past a third of its height; otherwise it springs back. A new touch during the spring grabs it again.
 */
class SheetBox(ctx: Context, private val dismiss: () -> Unit) : LinearLayout(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop
    private var downY = 0f
    private val ys = FloatArray(8) // recent raw positions: raw, because this view itself moves
    private val ts = LongArray(8)
    private var n = 0
    private var dragging = false

    init { orientation = VERTICAL }

    override fun onInterceptTouchEvent(e: android.view.MotionEvent): Boolean {
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> begin(e)
            android.view.MotionEvent.ACTION_MOVE -> if (!dragging && e.rawY - downY > slop) { dragging = true; parent.requestDisallowInterceptTouchEvent(true) }
        }
        return dragging
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility") // the rows stay clickable; Back and the scrim also close it
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> begin(e)
            android.view.MotionEvent.ACTION_MOVE -> {
                sample(e)
                if (e.rawY - downY > slop) dragging = true
                if (dragging) translationY = (e.rawY - downY - slop).coerceAtLeast(0f)
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                sample(e)
                if (dragging) {
                    if (e.actionMasked == android.view.MotionEvent.ACTION_UP && (velocity() > 450 * d || translationY > height / 3f))
                        animate().translationY(height.toFloat()).setDuration(140).withEndAction { dismiss() }.start()
                    else animate().translationY(0f).setDuration(180).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
                }
                dragging = false
            }
        }
        return true
    }

    private fun begin(e: android.view.MotionEvent) {
        animate().cancel() // interruptible: catching it mid-spring hands control back to the finger
        dragging = translationY > 0f
        downY = e.rawY - translationY - if (dragging) slop.toFloat() else 0f
        n = 0; sample(e)
    }

    private fun sample(e: android.view.MotionEvent) { ys[n % 8] = e.rawY; ts[n % 8] = e.eventTime; n++ }

    /** Downward px/s over the last 100 ms of the gesture: a flick is judged by how it ends, not how it started. */
    private fun velocity(): Float {
        val last = n - 1
        if (last < 1) return 0f
        var first = last
        while (first > 0 && last - first < 7 && ts[last % 8] - ts[(first - 1) % 8] <= 100) first--
        val dt = ts[last % 8] - ts[first % 8]
        return if (dt > 0) (ys[last % 8] - ys[first % 8]) / dt * 1000f else 0f
    }
}

package dev.airmouse

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/** Per-OS labels for the three-finger swipes: entries 0-3 are the actions, 4-7 the shortcuts they send. */
private class MediaKey(val icon: Int, val usage: Int, val label: String, val group: String)
private val MEDIA = listOf(
    MediaKey(R.drawable.ic_prev, Hid.PREV, "Previous track", "prev"),
    MediaKey(R.drawable.ic_play, Hid.PLAY_PAUSE, "Play or pause", "play"),
    MediaKey(R.drawable.ic_next, Hid.NEXT, "Next track", "next"),
    MediaKey(R.drawable.ic_mute, Hid.MUTE, "Mute", "mute"),
    MediaKey(R.drawable.ic_vol_down, Hid.VOL_DOWN, "Volume down", "vol"),
    MediaKey(R.drawable.ic_vol_up, Hid.VOL_UP, "Volume up", "vol"),
    MediaKey(R.drawable.ic_bright_down, Hid.BRIGHT_DOWN, "Brightness down", "bright"),
    MediaKey(R.drawable.ic_bright_up, Hid.BRIGHT_UP, "Brightness up", "bright"),
)
/** Settings picker: one icon per group, same order as the row. */
private val MEDIA_PICKER = listOf(
    "prev" to (R.drawable.ic_prev to "Previous track"), "play" to (R.drawable.ic_play to "Play or pause"),
    "next" to (R.drawable.ic_next to "Next track"), "mute" to (R.drawable.ic_mute to "Mute"),
    "vol" to (R.drawable.ic_vol_up to "Volume buttons"), "bright" to (R.drawable.ic_bright_up to "Brightness buttons"),
)

private const val COAST_START = 0.4f // dp/ms: a release faster than this keeps scrolling
private const val COAST_STOP = 0.03f  // dp/ms: momentum ends below this

private val PAD_HINTS = listOf("Tap · click", "Two fingers · scroll", "Two-finger tap · right click", "Three-finger swipe · switch desktops")
private val PAD_HINTS_NO_TAP = listOf("Tap to click is off · use Left and Right", "Two fingers · scroll", "Three-finger swipe · switch desktops")
private val SLIDES_LEGEND = listOf(
    "Point" to "hold and tilt to move the pointer",
    "Black" to "blanks the slide, press again to return",
    "Volume buttons" to "up next, down previous",
)
private val MEDIA_LEGEND = listOf(
    "Back · Forward" to "seek in most video players, hold to seek fast",
    "Volume buttons" to "computer volume",
)
private const val DIVIDER = "divider"
private val STRIP_MODES = listOf("tap", "left", "right", "off") // default first, then screen order
private val TALK_MINUTES = listOf(0, 5, 10, 15, 20, 30)
private val TALK_LABELS = listOf("Count up", "5 min", "10 min", "15 min", "20 min", "30 min")
private val STRIP_LABELS = listOf("On tap", "Left", "Right", "Off")
private val SCROLL_SPEEDS = listOf("slow", "normal", "fast")
private val SCROLL_SPEED_LABELS = listOf("Slow", "Normal", "Fast")
private val HAPTICS = listOf("off", "light", "strong")
private val HAPTIC_LABELS = listOf("Off", "Light", "Strong")
private val START_SCREENS = listOf("last", "pad", "air", "keys", "remote")
private val START_LABELS = listOf("Last used", "Trackpad", "Air mouse", "Keyboard", "Remote")
private val LAYOUTS = listOf("us", "uk", "de")
private val THEMES = listOf("system", "light", "dark")
private val THEME_LABELS = listOf("System", "Light", "Dark")

val HELP_SHORTCUTS: Map<String, List<String>> = mapOf(
    "macOS" to listOf("Next Space", "Previous Space", "Mission Control", "App Exposé", "⌃→", "⌃←", "⌃↑", "⌃↓"),
    "Windows" to listOf("Next desktop", "Previous desktop", "Task View", "Show desktop", "Ctrl Win →", "Ctrl Win ←", "Win Tab", "Win D"),
    "Linux" to listOf("Next workspace", "Previous workspace", "Overview", "Show desktop", "Ctrl Alt →", "Ctrl Alt ←", "Super", "Super D"),
)

private val OSES = listOf("macOS", "Windows", "Linux")

/** "%s" is this phone's Bluetooth name. */
private val PAIR_STEPS = mapOf(
    "macOS" to "System Settings → Bluetooth → %s → Connect",
    "Windows" to "Settings → Bluetooth & devices → Add device → Bluetooth → %s",
    // BlueZ only lets a paired *and trusted* HID device reconnect on its own.
    "Linux" to "Settings → Bluetooth → %s, then in a terminal: bluetoothctl trust <phone address>",
)

private class Notice(val kicker: String, val heading: String, val body: String, val primary: String, val secondary: String?)

private val NOTICES = mapOf(
    Screen.PERM to Notice(
        "Permission needed", "Allow Nearby devices to continue.",
        "AirMouse uses Bluetooth only to act as a mouse and keyboard. Android stopped asking, so turn it on in app settings.",
        "Open app settings", "Ask again",
    ),
    Screen.BT_OFF to Notice(
        "Bluetooth off", "Bluetooth is off.",
        "Turn it on and AirMouse reconnects to your last computer by itself.", "Turn on Bluetooth", null,
    ),
    Screen.UNSUPPORTED to Notice(
        "Not supported", "This phone can’t act as a mouse.",
        "Its Android build doesn’t include the Bluetooth HID device profile (needs Android 9+, and some makers remove it). Nothing on the computer can change this.",
        "Close AirMouse", null,
    ),
)

private class Tab(val screen: Screen, val label: String, val desc: String, val tool: String)

private val TABS = listOf(
    Tab(Screen.PAD, "Trackpad", "Trackpad mode", "pad"),
    Tab(Screen.AIR, "Air mouse", "Air mouse mode", "air"),
    Tab(Screen.KEYS, "Keyboard", "Keyboard", "keys"),
    Tab(Screen.REMOTE, "Remote", "Slides and media remote", "remote"),
)

private val MODS = listOf("shift", "ctrl", "alt", "meta")

// Keyboard grid, 6 equal columns laid out like a keyboard's edges: Esc above Tab on the left,
// Backspace above Enter on the right, modifiers and arrows between.
private val SHORTCUTS = listOf(
    Triple("undo", "Undo", "Undo"), Triple("cut", "Cut", "Cut"), Triple("copy", "Copy", "Copy"),
    Triple("paste", "Paste", "Paste"), Triple("all", "All", "Select all"), Triple("find", "Find", "Find"),
)
private val ROW2_KEYS = listOf(
    "tab" to "Tab", "←" to "Left arrow", "↑" to "Up arrow", "↓" to "Down arrow", "→" to "Right arrow", "⏎" to "Enter",
)

/** Arrow, backspace and enter keys are drawn: text glyphs come from different fonts and never match in size. */
private val KEY_ICONS = mapOf(
    "←" to R.drawable.ic_key_left, "↑" to R.drawable.ic_key_up, "↓" to R.drawable.ic_key_down, "→" to R.drawable.ic_key_right,
    "⌫" to R.drawable.ic_key_backspace, "⏎" to R.drawable.ic_key_enter,
)

/** One label style for every key on the Keyboard tab, so the rows read as one grid. */
private const val KEY_SP = 14f
private const val KEY_WEIGHT = 700
private val KEY_TEXT = mapOf("esc" to "Esc", "tab" to "Tab") // shown capitalised like Shift / Ctrl; the key names stay

/** Keys that repeat while held, like on a hardware keyboard. */
private val REPEAT_KEYS = setOf("⌫", "←", "→", "↑", "↓")

private val GESTURES = listOf(
    "One finger" to "Move pointer", "Tap" to "Click", "Double tap" to "Double click",
    "Tap, then touch and drag" to "Drag", "Two fingers" to "Scroll · keeps gliding",
    "Two-finger tap" to "Right click", "Three-finger tap" to "Middle click", "Pinch" to "Zoom",
)
private val SWIPES = listOf("Three fingers ←", "Three fingers →", "Three fingers ↑", "Three fingers ↓")

/** Modifier key face for the connected computer's OS: icon (or 0) + name, as printed on its keyboards. */
private fun modFace(name: String, os: String): Pair<Int, String> = when (name) {
    "shift" -> R.drawable.ic_key_shift to "Shift"
    "ctrl" -> 0 to "Ctrl"
    "alt" -> if (os == "macOS") R.drawable.ic_key_option to "Opt" else 0 to "Alt"
    else -> when (os) {
        "macOS" -> R.drawable.ic_key_cmd to "Cmd"
        "Windows" -> R.drawable.ic_key_win to "Win"
        else -> R.drawable.ic_key_super to "Super"
    }
}

/**
 * Builds one screen's view tree. Everything that depends on [UiState] is set by binders, which the
 * caller runs after the build and again on every render while the screen stays the same.
 * [pad] and [field] are shared instances: they are detached from the previous tree and reused.
 */
class Builder(
    private val k: Kit,
    private val a: UiActions,
    private val pad: PadView,
    private val field: EditText,
) {
    val binders = mutableListOf<(UiState) -> Unit>()
    var strip = "tap" // scroll strip placement, set before build (Ui rebuilds when it changes)
    var media: Set<String> = MEDIA_GROUPS_ALL // top-row groups shown, set before build
    var remoteTab = true // show the Remote tab, set before build
    var leftHanded = false // mirror the click buttons and the scroll strip, set before build
    private val p = k.p

    private fun bind(f: (UiState) -> Unit) { binders += f }
    private fun dp(v: Int) = k.dp(v)
    private fun TextView.centered() = apply { gravity = Gravity.CENTER_HORIZONTAL }
    private fun <T : View> T.adopt(): T { (parent as? ViewGroup)?.removeView(this); return this }
    private fun LinearLayout.spacer() = add(View(k.ctx), h = 0, weight = 1f)
    private fun LinearLayout.addRow(v: View) { add(v); addRule(p.rule) }

    fun build(screen: Screen): View = when (screen) {
        Screen.ONBOARD -> onboard()
        Screen.PERM, Screen.BT_OFF, Screen.UNSUPPORTED -> notice(NOTICES.getValue(screen))
        Screen.PAIR -> pair()
        Screen.COMPUTERS -> computers()
        Screen.PAD, Screen.AIR, Screen.KEYS, Screen.REMOTE -> inUse(screen)
        Screen.SETTINGS -> settings()
        Screen.HELP -> help()
    }

    private fun glyph(res: Int, tint: Int, fill: Int, stroke: Int) = FrameLayout(k.ctx).apply {
        background = k.shape(fill, stroke)
        addView(k.icon(res, tint), FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER))
    }

    private fun onboard(): View = k.box(gravity = Gravity.CENTER_HORIZONTAL).apply {
        setPadding(dp(24), dp(48), dp(24), dp(24))
        // The app icon tile: its own light ground keeps the black cursor visible in dark mode too.
        add(android.widget.ImageView(pad.context).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            setBackgroundColor(0xFFF3F2F2.toInt())
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            contentDescription = "AirMouse"
        }, w = 72, h = 72)
        add(k.label("AirMouse", 12f, 800, p.accInk, em = 0.14f, caps = true).centered(), mt = 24)
        add(k.label("Your phone,\nas a mouse.", 44f, 800, em = -0.025f, lh = 1f).centered(), mt = 12)
        add(
            k.label("Pairs as a standard Bluetooth mouse and keyboard. Nothing to install on the computer. No account, no internet.", 16f, 400, p.mut, lh = 1.5f)
                .centered().apply { maxWidth = dp(320) },
            w = WRAP, mt = 20,
        )
        spacer()
        addRule(p.rule)
        listOf("01" to "Allow Bluetooth access", "02" to "Pair from your computer", "03" to "Keep your eyes on the screen").forEach { (n, t) ->
            val row = k.box(false, Gravity.CENTER_VERTICAL).apply { setPadding(0, dp(16), 0, dp(16)) }
            row.add(k.label(n, 16f, 800, p.accInk), w = 48)
            row.add(k.label(t, 16f, 600), w = WRAP)
            addRow(row)
        }
        add(k.primaryButton("Allow Bluetooth access", R.drawable.ic_arrow_right) { a.nav("allow") }, mt = 24)
    }

    private fun notice(n: Notice): View = k.box(gravity = Gravity.CENTER_HORIZONTAL).apply {
        setPadding(dp(24), dp(48), dp(24), dp(24))
        add(glyph(R.drawable.ic_alert, p.accInk, p.accT, 0), w = 72, h = 72, mt = 72)
        add(k.label(n.kicker, 12f, 800, p.accInk, em = 0.14f, caps = true).centered(), mt = 24)
        add(k.label(n.heading, 34f, 800, em = -0.02f, lh = 1.08f).centered(), mt = 12)
        add(k.label(n.body, 16f, 400, p.mut, lh = 1.5f).centered().apply { maxWidth = dp(330) }, w = WRAP, mt = 16)
        spacer()
        n.secondary?.let { add(k.secondaryButton(it) { a.nav("noticeSecondary") }, mb = 12) }
        add(k.primaryButton(n.primary) { a.nav("noticePrimary") })
    }

    private fun osPicker(desc: String): View {
        val (view, select) = k.segmented(desc, OSES) { a.setOs(OSES[it]) }
        bind { select(OSES.indexOf(it.os)) }
        return view
    }

    private fun pair(): View = k.box().apply {
        val bar = add(k.box(false, Gravity.CENTER_VERTICAL).apply { setPadding(dp(4), 0, dp(4), 0) }, h = 56)
        bar.add(k.iconButton(R.drawable.ic_back, "Back") { a.nav("computers") }, w = 48, h = 48)
        val body = add(k.box().apply { setPadding(dp(24), dp(8), dp(24), 0) })
        val status = body.add(k.box(false, Gravity.CENTER))
        val square = status.add(View(k.ctx).apply { setBackgroundColor(p.acc) }, w = 10, h = 10, me = 8)
        blinker(square).start()
        val countdown = status.add(k.label("", 12f, 800, p.accInk, em = 0.14f), w = WRAP)
        body.add(k.label("Pair from your computer", 30f, 800, em = -0.015f, lh = 1.05f).centered(), mt = 14)
        val nameBox = body.add(k.box(), mt = 24)
        nameBox.addRule(p.ink)
        val inner = nameBox.add(k.box(gravity = Gravity.CENTER_HORIZONTAL).apply {
            setBackgroundColor(p.sf)
            setPadding(dp(20), dp(20), dp(20), dp(20))
        })
        inner.add(k.label("Choose this name in its Bluetooth list", 13f, 400, p.mut).centered())
        val phone = inner.add(k.label("", 28f, 800, em = -0.01f).centered(), mt = 4)
        body.add(osPicker("Computer type"), mt = 24)
        val steps = body.add(k.label("", 15f, 600, lh = 1.5f).centered(), mt = 16)
        spacer()
        val foot = add(k.box().apply { setPadding(dp(24), 0, dp(24), dp(24)) })
        foot.add(SlideBar(k.ctx, p), h = 2)
        foot.add(k.label("Waiting for your computer…", 14f, 400, p.mut).centered(), mt = 12, mb = 16)
        foot.add(k.secondaryButton("Stop pairing") { a.nav("stopPair") })
        bind { s ->
            countdown.put(String.format(Locale.ROOT, "DISCOVERABLE · %d:%02d", s.discoverableLeft / 60, s.discoverableLeft % 60))
            phone.put(s.phoneName)
            steps.put(PAIR_STEPS[s.os].orEmpty().replace("%s", s.phoneName))
        }
    }

    private fun computers(): View = k.box().apply {
        val head = add(k.box(gravity = Gravity.CENTER_HORIZONTAL).apply { setPadding(dp(24), dp(32), dp(24), dp(20)) })
        head.add(k.label("Computers", 28f, 800, em = -0.015f).centered())
        head.add(k.label("Paired with this phone. Phones and headphones are hidden.", 14f, 400, p.mut).centered(), mt = 6)
        addRule(p.ink)
        val list = k.box()
        add(ScrollView(k.ctx).apply { addView(list) }, h = 0, weight = 1f)
        val foot = add(k.box().apply { setPadding(dp(24), dp(12), dp(24), dp(24)) })
        foot.add(k.label("Reconnects to the last computer on launch.", 13f, 400, p.mut).centered(), mb = 12)
        foot.add(k.primaryButton("Pair a new computer", R.drawable.ic_plus) { a.nav("pair") })
        var shown: List<Computer>? = null
        bind { s ->
            if (s.computers != shown) {
                shown = s.computers
                list.removeAllViews()
                s.computers.forEach { list.addRow(computerRow(it)) }
            }
        }
    }

    private fun computerRow(c: Computer): View = k.box(false, Gravity.CENTER_VERTICAL).apply {
        minimumHeight = dp(80)
        setPadding(dp(24), 0, dp(16), 0)
        background = k.states(0, p.sf)
        contentDescription = "${c.name}, ${c.os}"
        val col = add(k.box(), w = 0, weight = 1f)
        col.add(k.label(c.os, 11f, 800, p.mut, em = 0.12f, caps = true), w = WRAP)
        col.add(k.label(c.name, 18f, 600), mt = 2)
        // Connecting: accent. Failed: full ink and bold, so it is seen. Otherwise a quiet note.
        col.add(k.label(c.status, 13f, if (c.connecting || c.failed) 600 else 400, when { c.connecting -> p.accInk; c.failed -> p.ink; else -> p.mut }), mt = 2)
        add(k.icon(R.drawable.ic_chevron_right), w = 20, h = 20, ms = 12)
        setOnClickListener { a.pick(c.address) }
    }

    // ---- in use: PAD, AIR, KEYS ----

    private var topRow: List<View> = emptyList() // the Keys tab's media row and its rule

    private fun inUse(screen: Screen): View = k.box().apply {
        // Same header on every tab. On Keys the mini pad gives way to it first (weight 1); on a short
        // screen with the phone keyboard up, the header steps aside too, so every key row stays visible.
        header()
        if (screen == Screen.KEYS) {
            val head = getChildAt(0)
            // While typing, the media row (least needed then) steps aside first so the mini pad stays usable;
            // the header follows only if the pad is still too short. Margins on the way back stop flicker.
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                val room = pad.height
                val mediaShown = topRow.firstOrNull()?.visibility == View.VISIBLE
                val (views, want) = when {
                    mediaShown && room < dp(120) -> topRow to View.GONE
                    head.visibility == View.VISIBLE && room < dp(48) -> listOf(head) to View.GONE
                    head.visibility == View.GONE && room > dp(48 + 56 + 16) -> listOf(head) to View.VISIBLE
                    topRow.isNotEmpty() && !mediaShown && room > dp(120 + 50 + 16) -> topRow to View.VISIBLE
                    else -> return@addOnLayoutChangeListener
                }
                post { views.forEach { it.visibility = want } }
            }
        }
        tabs(screen)
        when (screen) {
            Screen.AIR -> { mediaRow(screen); airPanel(); clickBar() } // same frame as the trackpad
            Screen.KEYS -> { topRow = mediaRow(screen); addView(pad.adopt(), LinearLayout.LayoutParams(MATCH, 0, 1f)); keyboardPanel() }
            Screen.REMOTE -> remotePanel() // it is the remote, so no top row
            // Full-size pad with a scroll strip on the right, edge to edge. The system bars are hidden here and
            // the pad area excludes itself from Back except mid-edge (Ui.applySystemBars, excludeEdgesButMiddle).
            else -> {
                mediaRow(screen)
                val area = add(k.box(false), h = 0, weight = 1f)
                area.withStrip { add(pad.adopt(), w = 0, h = MATCH, weight = 1f) }
                area.addOnLayoutChangeListener { v, l, t, r, b, _, _, _, _ -> v.excludeEdgesButMiddle(r - l, b - t) }
                clickBar()
            }
        }
        bind { s ->
            pad.retry = s.retrying
            pad.debugText = if (s.debug) s.debugText else null
            pad.hints = if (s.tapClick) PAD_HINTS else PAD_HINTS_NO_TAP
            pad.contentDescription = "Trackpad. One finger moves, " +
                (if (s.tapClick) "tap clicks, " else "tap to click is off, use the Left and Right buttons, ") + "two fingers scroll."
        }
    }

    private fun LinearLayout.header() {
        val bar = add(k.box(false, Gravity.CENTER_VERTICAL).apply { setPadding(dp(24), 0, dp(4), 0) }, h = 56)
        val dot = bar.add(View(k.ctx), w = 10, h = 10, me = 12)
        val blink = blinker(dot)
        val col = bar.add(k.box(), w = 0, weight = 1f)
        col.setOnClickListener { a.nav("computers") } // tapping the name also switches computers
        val name = col.add(k.label("", 16f, 600).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        val sub = col.add(k.label("", 12f), mt = 1)
        bar.add(k.iconButton(R.drawable.ic_laptop, "Switch computer") { a.nav("computers") }, w = 48, h = 48)
        bar.add(k.iconButton(R.drawable.ic_settings, "Settings") { a.nav("settings") }, w = 48, h = 48)
        bind { s ->
            name.put(s.computerName)
            dot.setBackgroundColor(p.acc) // red = live, the one accent on the screen; it blinks while reconnecting
            if (s.retrying) { if (!blink.isStarted) blink.start() } else { blink.cancel(); dot.alpha = 1f }
            sub.put(if (s.retrying) "Reconnecting · every 3 s" else "Connected · ${s.os}")
            sub.setTextColor(if (s.retrying) p.accInk else p.mut)
            sub.typeface = k.face(if (s.retrying) 600 else 400)
        }
    }

    private fun LinearLayout.tabs(screen: Screen) {
        addRule(p.rule)
        val row = add(k.box(false), h = 52)
        TABS.filter { remoteTab || it.screen != Screen.REMOTE }.forEachIndexed { i, t ->
            if (i > 0) row.addRule(p.rule)
            val on = t.screen == screen
            val cell = k.label(t.label, 15f, 800, if (on) p.bg else p.ink).apply {
                gravity = Gravity.CENTER
                setBackgroundColor(if (on) p.ink else 0)
                contentDescription = t.desc
                state(on)
                setOnClickListener { a.tool(t.tool) }
            }
            row.add(cell, w = 0, h = MATCH, weight = 1f)
        }
        addRule(p.rule)
    }

    /** LEFT | RIGHT, with the scroll-strip toggle between them in "On tap" mode, where a mouse has its wheel. */
    private fun LinearLayout.clickBar() {
        // Landscape is short: a 64dp click bar leaves the pad most of the height.
        val landscape = k.ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val bar = add(k.box(), h = if (landscape) 64 else 104)
        bar.addRule(p.rule)
        val row = bar.add(k.box(false), h = 0, weight = 1f)
        val left: LinearLayout.() -> Unit = { clickCell("LEFT", Hid.LEFT, "Left click. Hold and move on the pad to drag.") }
        val right: LinearLayout.() -> Unit = { clickCell("RIGHT", Hid.RIGHT, "Right click") }
        (if (leftHanded) right else left)(row) // left-handed: the buttons swap sides, like a left-handed mouse
        row.addRule(p.rule)
        if (strip == "tap") {
            // One slot wide, the strip's own width; LEFT and RIGHT stay mirror images either side.
            val wheel = row.add(k.iconButton(R.drawable.ic_scroll, "Show or hide scroll strip") { a.toggleStrip() }, w = 48, h = MATCH)
            wheel.background = k.states(p.sf, p.sf2)
            val icon = (wheel as ViewGroup).getChildAt(0) as android.widget.ImageView
            bind { icon.setColorFilter(if (it.stripOpen) p.acc else p.ink); wheel.state(it.stripOpen, "Shown", "Hidden") } // accent = on
            row.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
                val w = slot(r - l)
                if (wheel.layoutParams.width != w) post { wheel.layoutParams = wheel.layoutParams.apply { width = w }; wheel.requestLayout() }
            }
            row.addRule(p.rule)
        }
        (if (leftHanded) left else right)(row)
    }

    private fun LinearLayout.clickCell(title: String, bit: Int, desc: String) {
        val cell = k.label(title, 14f, 800, em = 0.1f).apply {
            gravity = Gravity.CENTER
            background = k.states(p.sf, p.sf2)
            contentDescription = desc
            // TalkBack and switch access "click" without touch events: send a full press + release.
            setOnClickListener { a.button(bit, true); a.button(bit, false) }
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { v.isPressed = true; a.button(bit, true) }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.isPressed = false; a.button(bit, false) }
                }
                true
            }
        }
        add(cell, w = 0, h = MATCH, weight = 1f)
    }

    private fun LinearLayout.airPanel() {
        val panel = DotGrid(k.ctx, p)
        val left = panel.add(k.box(gravity = Gravity.CENTER), w = 0, h = MATCH, weight = 1f)
        left.add(Reticle(k.ctx, p), w = 168, h = 168)
        val chip = left.add(k.box(false, Gravity.CENTER_VERTICAL).apply {
            setBackgroundColor(p.sf)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }, w = WRAP, mt = 28)
        val dot = View(k.ctx).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(p.acc) } }
        chip.add(dot, w = 6, h = 6, me = 10)
        val pct = chip.add(k.label("", 11f, 800, p.mut, em = 0.18f), w = WRAP)
        val legendBox = left.add(k.box(gravity = Gravity.CENTER_HORIZONTAL), w = WRAP, mt = 20)
        var builtClutch: Boolean? = null
        bind { s -> // the hints say what the panel does with the current settings, not the defaults
            if (s.clutch == builtClutch) return@bind
            builtClutch = s.clutch
            val lines = airLegend(s.clutch)
            legendBox.removeAllViews()
            legendBox.addView(legend(lines))
            left.contentDescription = "Air mouse panel. " + lines.joinToString(". ") { (g, r) -> "$g: $r" }
        }
        left.setOnTouchListener { _, e -> a.airTouch(e); true }
        // Full screen like the pad, strip outside the panel border; edge swipes belong to the panel except mid-edge (Back).
        val area = add(k.box(false), h = 0, weight = 1f)
        area.withStrip { add(panel, w = 0, h = MATCH, weight = 1f) }
        area.addOnLayoutChangeListener { v, l, t, r, b, _, _, _, _ -> v.excludeEdgesButMiddle(r - l, b - t) }
        bind { pct.put("AIR · ${it.airPct}%") }
    }

    /** Top row: the media / volume / brightness groups chosen in Settings, equal cells across the full width. */
    private fun LinearLayout.mediaRow(@Suppress("UNUSED_PARAMETER") screen: Screen): List<View> {
        val keys = MEDIA.filter { it.group in media }
        if (keys.isEmpty()) return emptyList()
        val row = add(k.box(false), h = 48)
        keys.forEachIndexed { i, m ->
            if (i > 0) row.addRule(p.rule)
            row.add(k.iconButton(m.icon, m.label) { a.media(m.usage) }, w = 0, h = MATCH, weight = 1f)
        }
        return listOf(row, addRule(p.rule))
    }

    /** One slot: an eighth of the width (a top-row key when all 8 show). The strip and the wheel button are this wide. */
    private fun slot(width: Int): Int {
        val rule = k.dp(2) // what addRule uses
        return Math.round((width - (MEDIA.size - 1) * rule) / MEDIA.size.toFloat())
    }

    /** Air hints for the current settings: Hold to move changes what holding does; the scroll line follows the strip. */
    private fun airLegend(clutch: Boolean) = listOfNotNull(
        "Tap" to "click",
        if (clutch) "Hold" to "move the pointer" else "Hold" to "drag",
        if (clutch) "Lift thumb" to "re-aim without moving" else null,
        "Two-finger tap" to "right click",
        when (strip) {
            "left", "right" -> "Side strip" to "scroll"
            "tap" -> "Scroll button" to "shows the scroll strip"
            else -> null
        },
    )

    /** One gesture per line: what you do on the left, what the computer does on the right. */
    private fun legend(lines: List<Pair<String, String>>): View = k.box(gravity = Gravity.CENTER_HORIZONTAL).apply {
        lines.forEach { (gesture, result) ->
            add(k.label("$gesture · $result", 11f, 600, p.mut, em = 0.06f).centered(), w = WRAP, mt = 4)
        }
    }

    /** Main surface plus the scroll strip where Settings puts it: right, left, right on tap, or none. */
    private fun LinearLayout.withStrip(main: LinearLayout.() -> Unit) {
        if (strip == "off") return main()
        val onLeft = (strip == "left") != leftHanded // left-handed mirrors the strip to the other edge
        val s = if (onLeft) add(wheelStrip(left = true), w = 48, h = MATCH) else null
        main()
        val strip = s ?: add(wheelStrip(left = false), w = 48, h = MATCH)
        if (this@Builder.strip == "tap") bind { strip.visibility = if (it.stripOpen) View.VISIBLE else View.GONE }
        // Always one slot plus its 2dp rule, however many top-row keys show, so the pad keeps its size.
        addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
            val want = slot(r - l) + context.dp(2)
            if (strip.layoutParams.width != want) post { strip.layoutParams = strip.layoutParams.apply { width = want }; strip.requestLayout() }
        }
    }

    private fun wheelStrip(left: Boolean): View {
        val strip = k.box(false)
        strip.contentDescription = "Scroll wheel. Drag up or down."
        if (!left) strip.addRule(p.rule) // the rule faces the pad
        val col = strip.add(k.box(gravity = Gravity.CENTER_HORIZONTAL).apply {
            setBackgroundColor(p.sf)
            setPadding(0, dp(16), 0, dp(16))
        }, w = 0, h = MATCH, weight = 1f)
        if (left) strip.addRule(p.rule)
        col.add(k.icon(R.drawable.ic_chevron_up), w = 16, h = 16)
        col.add(Dashes(k.ctx, p), w = 16, h = 0, weight = 1f, mt = 12, mb = 12)
        col.add(k.icon(R.drawable.ic_chevron_down), w = 16, h = 16)
        val density = k.ctx.resources.displayMetrics.density
        var lastY = 0f
        var lastT = 0L
        var vel = 0f // finger speed, px/ms, smoothed
        // Momentum after a flick: same 325 ms decay as two-finger scrolling (Gestures.tick).
        val coast = object : Runnable {
            var t = 0L
            override fun run() {
                if (!strip.isAttachedToWindow) return
                val now = SystemClock.uptimeMillis()
                val dt = (now - t).coerceAtLeast(1); t = now
                vel *= kotlin.math.exp(-dt / 325f)
                a.wheel(vel * dt)
                if (kotlin.math.abs(vel) / density > COAST_STOP) strip.postOnAnimation(this)
            }
        }
        strip.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { strip.removeCallbacks(coast); lastY = e.y; lastT = e.eventTime; vel = 0f }
                MotionEvent.ACTION_MOVE -> {
                    val dy = e.y - lastY
                    val dt = (e.eventTime - lastT).coerceAtLeast(1)
                    vel = 0.6f * vel + 0.4f * dy / dt
                    // Faster drags scroll further: 1× when slow, up to 3× on a quick swipe.
                    val boost = 1f + 0.5f * (kotlin.math.abs(vel) / density).coerceAtMost(4f)
                    a.wheel(dy * boost)
                    lastY = e.y; lastT = e.eventTime
                }
                MotionEvent.ACTION_UP -> if (kotlin.math.abs(vel) / density > COAST_START) {
                    vel *= 1f + 0.5f * (kotlin.math.abs(vel) / density).coerceAtMost(4f)
                    coast.t = SystemClock.uptimeMillis(); strip.postOnAnimation(coast)
                }
            }
            true
        }
        return strip
    }

    // ---- Remote tab ----

    private fun LinearLayout.remotePanel() {
        val (pick, select) = k.segmented("Remote mode", listOf("Slides", "Media")) { a.setRemoteMode(if (it == 0) "slides" else "media") }
        // Edge to edge like the tab row above it: no outer border, rule-coloured dividers.
        (pick as LinearLayout).apply {
            background = null
            setPadding(0, 0, 0, 0)
            for (i in 0 until childCount) getChildAt(i).let { if (it !is TextView) it.setBackgroundColor(p.rule) }
        }
        add(pick)
        addRule(p.rule)
        val slides = add(k.box(), h = 0, weight = 1f)
        val media = add(k.box(), h = 0, weight = 1f)
        slides.slidesPanel()
        media.mediaPanel()
        bind { s ->
            select(if (s.remoteMode == "media") 1 else 0)
            slides.visibility = if (s.remoteMode == "media") View.GONE else View.VISIBLE
            media.visibility = if (s.remoteMode == "media") View.VISIBLE else View.GONE
        }
    }

    private fun LinearLayout.slidesPanel() {
        val timer = add(k.box(gravity = Gravity.CENTER).apply {
            background = k.states(0, p.sf)
            contentDescription = "Talk timer. Tap to start, pause or resume. Hold to stop."
            setOnClickListener { a.timerTap() }
            setOnLongClickListener { a.timerStop(); true }
        }, h = 96)
        val time = timer.add(k.label("", 40f, 800).apply { gravity = Gravity.CENTER }, w = MATCH)
        val hint = timer.add(k.label("", 12f, 600, p.mut, em = 0.12f).apply { gravity = Gravity.CENTER }, w = MATCH, mt = 4)
        addRule(p.rule)
        add(remoteCell(R.drawable.ic_next, "Next", 26f, "Next slide") { a.slide("next") }, h = 0, weight = 1f)
        addRule(p.rule)
        val row = add(k.box(false), h = 96)
        row.add(remoteCell(R.drawable.ic_prev, "Previous", 15f, "Previous slide") { a.slide("prev") }, w = 0, h = MATCH, weight = 1f)
        row.addRule(p.rule)
        val point = row.add(remoteCell(R.drawable.ic_pointer, "Point", 15f, "Hold to move the pointer by tilting the phone") {}, w = 0, h = MATCH, weight = 1f)
        point.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { a.point(true); v.isPressed = true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { a.point(false); v.isPressed = false; if (e.actionMasked == MotionEvent.ACTION_UP) v.performClick() }
            }
            true
        }
        row.addRule(p.rule)
        row.add(remoteCell(R.drawable.ic_screen_off, "Black", 15f, "Black screen") { a.slide("black") }, w = 0, h = MATCH, weight = 1f)
        addRule(p.rule)
        add(legend(SLIDES_LEGEND).apply { setPadding(0, dp(10), 0, dp(14)) }) // same style as the Air mode legend
        bind { s ->
            val idle = s.timer.isEmpty()
            time.put(if (idle) "%02d:00".format(s.talkMinutes) else s.timer)
            // Ready reads as ready (ink), not disabled; only a paused clock is muted. Overtime = the accent.
            time.setTextColor(when { s.timerPaused -> p.mut; s.overtime -> p.acc; else -> p.ink })
            hint.put(when {
                idle && s.talkMinutes > 0 -> "${s.talkMinutes} MIN COUNTDOWN · TAP TO START OR PRESS NEXT"
                idle -> "TAP TO START · OR PRESS NEXT"
                s.timerPaused -> "PAUSED · TAP TO RESUME · HOLD TO STOP"
                s.overtime -> "OVER TIME · TAP TO PAUSE · HOLD TO STOP"
                else -> "TAP TO PAUSE · HOLD TO STOP"
            })
            // Point held = active: the accent fills it, like every other "on" state.
            point.setBackgroundColor(if (s.pointing) p.acc else 0)
            (point as ViewGroup).forEachTinted(if (s.pointing) p.onAcc else p.ink)
        }
    }

    private fun LinearLayout.mediaPanel() {
        add(remoteCell(R.drawable.ic_play, "Play / pause", 26f, "Play or pause") { a.media(Hid.PLAY_PAUSE) }, h = 0, weight = 1f)
        listOf(
            listOf(Triple(R.drawable.ic_back, "Back", { a.key("←") }), Triple(R.drawable.ic_arrow_right, "Forward", { a.key("→") })),
            listOf(Triple(R.drawable.ic_prev, "Previous", { a.media(Hid.PREV) }), Triple(R.drawable.ic_next, "Next", { a.media(Hid.NEXT) })),
            listOf(Triple(R.drawable.ic_vol_down, "Quieter", { a.media(Hid.VOL_DOWN) }), Triple(R.drawable.ic_mute, "Mute", { a.media(Hid.MUTE) }),
                Triple(R.drawable.ic_vol_up, "Louder", { a.media(Hid.VOL_UP) })),
        ).forEach { cells ->
            addRule(p.rule)
            val row = add(k.box(false), h = 96)
            cells.forEachIndexed { i, (icon, label, go) ->
                if (i > 0) row.addRule(p.rule)
                val cell = row.add(remoteCell(icon, label, 15f, label) { go() }, w = 0, h = MATCH, weight = 1f)
                if (label == "Back" || label == "Forward") cell.repeatWhileHeld(go) // hold = fast seek
            }
        }
        addRule(p.rule)
        add(legend(MEDIA_LEGEND).apply { setPadding(0, dp(10), 0, dp(14)) })
    }

    /**
     * Hold to repeat, speeding up like a held keyboard key: one press now, then after 350 ms every 160 ms,
     * shrinking to 45 ms. Taps still send exactly one press; TalkBack activation goes through onClick.
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility") // touch is handled here; onClick stays for TalkBack
    private fun View.repeatWhileHeld(action: () -> Unit) {
        var gap = 160L
        val again = object : Runnable {
            override fun run() { action(); gap = (gap * 0.85).toLong().coerceAtLeast(45L); postDelayed(this, gap) }
        }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.isPressed = true; action(); gap = 160L; postDelayed(again, 350L) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { v.isPressed = false; removeCallbacks(again) }
            }
            true
        }
    }

    /** Remote button: icon over a label, centred; pressed fill like every other key. */
    private fun remoteCell(icon: Int, label: String, sp: Float, desc: String, onClick: () -> Unit): View =
        k.box(gravity = Gravity.CENTER).apply {
            background = k.states(0, p.sf)
            contentDescription = desc
            val big = sp > 20f
            add(k.icon(icon), w = if (big) 40 else 24, h = if (big) 40 else 24)
            add(k.label(label, sp, 800), w = WRAP, mt = if (big) 14 else 8)
            setOnClickListener { onClick() }
        }

    private fun ViewGroup.forEachTinted(color: Int) {
        for (i in 0 until childCount) when (val c = getChildAt(i)) {
            is android.widget.ImageView -> c.setColorFilter(color)
            is TextView -> c.setTextColor(color)
        }
    }

    /** Field, then a 2 × 6 grid: modifiers + esc/tab, arrows + ⌫/⏎. Even rows, no spare space. */
    private fun LinearLayout.keyboardPanel() {
        val panel = add(k.box())
        panel.addRule(p.rule)
        // The field row is part of the grid: the field spans columns 1-5, the clipboard button is column 6,
        // right above Backspace and Enter. The field's 8dp start margin stands in for the 4 rules of
        // columns 1-5, so weights 5:1 land exactly on the column lines below.
        val fieldRow = panel.add(k.box(false), h = 56)
        fieldRow.add(field.adopt(), w = 0, h = MATCH, weight = 5f, ms = 8)
        val clipRule = fieldRow.addRule(p.rule)
        val clip = fieldRow.add(android.widget.FrameLayout(k.ctx).apply {
            background = k.states(0, p.sf)
            contentDescription = "Type phone clipboard on the computer"
            addView(k.icon(R.drawable.ic_clipboard), android.widget.FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            setOnClickListener { a.typeClipboard() }
        }, w = 0, h = MATCH, weight = 1f) // Settings → Clipboard button
        bind { val v = if (it.clipButton) View.VISIBLE else View.GONE; clip.visibility = v; clipRule.visibility = v }
        panel.addRule(p.rule)
        val row1 = panel.add(k.box(false), h = 48)
        row1.keyCell("esc", "Escape") // left edge, above Tab
        // Each modifier key: [icon][5dp][word], centred as one unit both ways. Ctrl/Alt have no icon.
        class ModCell(val box: LinearLayout, val icon: android.widget.ImageView, val word: TextView)
        val cells = MODS.map { name ->
            row1.addRule(p.rule)
            val box = row1.add(k.box(false, Gravity.CENTER).apply { setOnClickListener { a.mod(name) } }, w = 0, h = MATCH, weight = 1f)
            val icon = box.add(k.icon(R.drawable.ic_key_shift), w = 16, h = 16, me = 5)
            val word = box.add(k.label("", KEY_SP, KEY_WEIGHT).apply { includeFontPadding = false }, w = WRAP)
            ModCell(box, icon, word)
        }
        row1.addRule(p.rule); row1.keyCell("⌫", "Backspace") // right edge, above Enter
        panel.addRule(p.rule)
        val row2 = panel.add(k.box(false), h = 48)
        ROW2_KEYS.forEachIndexed { i, (label, desc) -> if (i > 0) row2.addRule(p.rule); row2.keyCell(label, desc) }
        // Shortcut row (Settings → Shortcut keys): same 6-column grid as the rows above.
        val shortRule = panel.addRule(p.rule)
        val row3 = panel.add(k.box(false), h = 48)
        SHORTCUTS.forEachIndexed { i, (name, label, desc) ->
            if (i > 0) row3.addRule(p.rule)
            row3.add(k.label(label, KEY_SP, KEY_WEIGHT).apply {
                gravity = Gravity.CENTER
                background = k.states(0, p.sf)
                contentDescription = desc
                setOnClickListener { a.shortcut(name) }
            }, w = 0, h = MATCH, weight = 1f)
        }
        bind { val v = if (it.shortcuts) View.VISIBLE else View.GONE; row3.visibility = v; shortRule.visibility = v }
        bind { s ->
            field.hint = "Type on ${s.computerName.ifEmpty { "your computer" }}"
            MODS.forEachIndexed { i, name ->
                val on = name in s.heldMods
                val cell = cells[i]
                val (icon, label) = modFace(name, s.os)
                val fg = if (on) p.onAcc else p.ink
                cell.box.setBackgroundColor(if (on) p.acc else 0) // held = active: the accent marks it
                cell.word.put(label)
                cell.word.setTextColor(fg)
                cell.icon.visibility = if (icon == 0) View.GONE else View.VISIBLE
                if (icon != 0) { cell.icon.setImageResource(icon); cell.icon.setColorFilter(fg) }
                cell.box.contentDescription = "$label modifier, sticky"
                cell.box.state(on, "Held", "Not held")
            }
        }
    }

    private fun LinearLayout.keyCell(label: String, desc: String) {
        val icon = KEY_ICONS[label]
        val cell = if (icon != null) android.widget.FrameLayout(k.ctx).apply {
            addView(k.icon(icon), android.widget.FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        } else k.label(KEY_TEXT[label] ?: label, KEY_SP, KEY_WEIGHT).apply { gravity = Gravity.CENTER }
        cell.background = k.states(0, p.sf)
        cell.contentDescription = desc
        cell.setOnClickListener { a.key(label) } // TalkBack; touch below
        if (label in REPEAT_KEYS) cell.repeatWhileHeld { a.key(label) } // hold = repeat, like a real keyboard
        add(cell, w = 0, h = MATCH, weight = 1f)
    }

    // ---- settings and help ----

    private fun LinearLayout.topBar(title: String): LinearLayout {
        val bar = add(k.box(false, Gravity.CENTER_VERTICAL).apply { setPadding(dp(4), 0, dp(4), 0) }, h = 56)
        bar.add(k.iconButton(R.drawable.ic_back, "Back") { a.nav("back") }, w = 48, h = 48)
        bar.add(k.label(title, 20f, 800), w = WRAP, ms = 4)
        addRule(p.ink)
        return bar
    }

    // Settings anatomy, the grouped list used by iOS, Pixel, Things and Telegram settings:
    // a quiet header (32 above, 8 below, so it belongs to the band it names), one full-width surface band per
    // section, edge to edge like the rest of the app, rows padded 24 and split by hairlines inset to the text,
    // no lines between bands (space does that).
    // Inside a row: title 16sp, description 14sp under it (read before you choose), then the control.
    private val card get() = k.card

    private fun LinearLayout.group(title: String?, rows: LinearLayout.() -> Unit) {
        title?.let { add(k.label(it.uppercase(), 12f, 800, p.accInk, em = 0.12f), w = WRAP, ms = 24, mt = 32, mb = 8) }
        val c = add(k.box().apply { setBackgroundColor(card) }, mt = if (title == null) 16 else 0)
        c.rows()
        if (c.childCount > 0 && c.getChildAt(c.childCount - 1).tag == DIVIDER) c.removeViewAt(c.childCount - 1)
    }

    private fun LinearLayout.cardRow(v: View) {
        add(v)
        add(View(context).apply { setBackgroundColor(p.rule); tag = DIVIDER }, h = 1, ms = 24)
    }

    private fun desc(text: String) = k.label(text, 14f, 400, p.mut, lh = 1.3f)

    /**
     * Compact picker (iOS / Pixel settings style): title and note on the left, the current value and a chevron on
     * the right; tapping opens a sheet of choices. Keeps the list short; inline buttons stay only for settings
     * people change often. Returns the setter for the selected index.
     */
    private fun LinearLayout.choiceRow(title: String, note: String?, labels: List<String>, onPick: (Int) -> Unit): (Int) -> Unit {
        var sel = 0
        val row = k.box(false, Gravity.CENTER_VERTICAL).apply {
            minimumHeight = dp(64)
            setPadding(dp(24), dp(16), dp(20), dp(16))
            background = k.states(0, p.sf)
            setOnClickListener { k.sheet(title, note, labels, sel, onPick) }
        }
        val text = row.add(k.box(), w = 0, weight = 1f)
        text.add(k.label(title, 16f, 600), w = WRAP)
        note?.let { text.add(desc(it), w = WRAP, mt = 4) }
        val value = row.add(k.label("", 15f, 400, p.mut), w = WRAP, ms = 16)
        row.add(k.icon(R.drawable.ic_chevron_right, p.mut), w = 20, h = 20, ms = 4)
        cardRow(row)
        return { i -> sel = i; value.put(labels[i]); row.contentDescription = "$title, ${labels[i]}" }
    }

    private fun LinearLayout.section(title: String, control: View, note: String? = null) {
        val s = k.box().apply { setPadding(dp(24), dp(16), dp(24), dp(16)) }
        s.add(k.label(title, 16f, 600), w = WRAP)
        note?.let { s.add(desc(it), w = WRAP, mt = 4) }
        s.add(control, mt = 12)
        cardRow(s)
    }

    /** Multi-select twin of the segmented control: same border, height and selected fill, icons instead of words. */
    private fun mediaPicker(): View {
        val group = k.box(false).apply {
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = k.shape(0, p.ink)
            contentDescription = "Top row buttons"
        }
        MEDIA_PICKER.forEachIndexed { i, (key, iconDesc) ->
            if (i > 0) group.addRule(p.mut) // grey: visible between two shown (ink) cells and two hidden (bg) cells alike
            val cell = group.add(android.widget.FrameLayout(k.ctx).apply {
                contentDescription = iconDesc.second
                setOnClickListener { a.toggleMediaKey(key) }
            }, w = 0, h = 48, weight = 1f)
            val icon = k.icon(iconDesc.first)
            cell.addView(icon, android.widget.FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            bind { s ->
                val on = key in s.mediaKeys
                cell.setBackgroundColor(if (on) p.ink else 0)
                icon.setColorFilter(if (on) p.bg else p.ink)
                cell.state(on, "Shown", "Hidden")
            }
        }
        return group
    }

    private fun LinearLayout.toggleRow(
        title: String, sub: String, planned: Boolean = false,
        onToggle: (Boolean) -> Unit = {}, value: (UiState) -> Boolean,
    ) {
        val (row, set) = k.switch(title, sub, planned, onToggle)
        cardRow(row)
        bind { set(value(it)) }
    }

    private fun settings(): View = k.box().apply {
        topBar("Settings")
        val list = k.box()
        add(ScrollView(k.ctx).apply { addView(list) }, h = 0, weight = 1f)

        val current = k.box(false, Gravity.CENTER_VERTICAL).apply {
            minimumHeight = dp(72)
            setPadding(dp(24), dp(12), dp(12), dp(12))
        }
        val info = current.add(k.box(), w = 0, weight = 1f)
        val name = info.add(k.label("", 16f, 600), w = WRAP)
        val link = info.add(k.label("", 14f, 400, p.mut), w = WRAP, mt = 4)
        current.add(k.textButton("Change", 15f, 12) { a.nav("computers") }, w = WRAP, h = 48)
        val (layout, selectLayout) = k.segmented("Keyboard layout", LAYOUTS.map { LAYOUT_NAMES.getValue(it) }) { a.setOption("layout", LAYOUTS[it]) }
        val (scroll, selectScroll) = k.segmented("Scroll direction", listOf("Natural", "Traditional")) { a.setNatural(it == 0) }

        // Ordered by how often people reach for them: this computer, then how the pointer and scrolling
        // feel, then layout, then set-once preferences, then rarely touched connection and debug options.
        list.group("This computer") {
            cardRow(current)
            section("Operating system", osPicker("Operating system"), "Picks the right shortcuts for gestures and keys")
            section("Keyboard layout", layout, "Match the computer so symbols type correctly")
        }
        list.group("Pointer") {
            listOf("Pad speed" to "pad", "Air speed" to "air").forEach { (title, which) ->
                val (row, set) = k.slider(title) { a.setSpeed(which, it) }
                cardRow(row)
                bind { set(if (which == "air") it.airPct else it.padPct) }
            }
            toggleRow("Tap to click", "Trackpad: a tap clicks. Off: only the Left and Right buttons click", onToggle = { a.setFlag("tapClick", it) }) { it.tapClick }
            toggleRow("Hold to move", "Air mode: the pointer moves only while your thumb rests on the panel", onToggle = a::setClutch) { it.clutch }
        }
        list.group("Scrolling") {
            section("Direction", scroll)
            val selectSpeed = choiceRow("Speed", "Two-finger scroll and the scroll strip", SCROLL_SPEED_LABELS) { a.setOption("scrollSpeed", SCROLL_SPEEDS[it]) }
            val selectStrip = choiceRow("Scroll strip", "On tap: the button between Left and Right shows and hides it", STRIP_LABELS) { a.setStrip(STRIP_MODES[it]) }
            bind { s -> selectSpeed(SCROLL_SPEEDS.indexOf(s.scrollSpeed).coerceAtLeast(0)); selectStrip(STRIP_MODES.indexOf(s.strip).coerceAtLeast(0)) }
        }
        list.group("Layout") {
            section("Top row buttons", mediaPicker(), "Tap to show or hide each button")
            toggleRow("Left-handed", "Swaps Left and Right and moves the scroll strip to the other side", onToggle = { a.setFlag("leftHanded", it) }) { it.leftHanded }
            toggleRow("Hide home bar", "Trackpad and Air use the whole screen. Swipe up twice to go Home", onToggle = { a.setFlag("fullScreen", it) }) { it.fullScreen }
            val selectStart = choiceRow("Start screen", "Where AirMouse opens", START_LABELS) { a.setOption("startScreen", START_SCREENS[it]) }
            bind { s -> selectStart(START_SCREENS.indexOf(s.startScreen).coerceAtLeast(0)) }
        }
        list.group("Keyboard and Remote") {
            toggleRow("Shortcut keys", "Keyboard tab: undo, cut, copy, paste, select all, find", onToggle = a::setShortcuts) { it.shortcuts }
            toggleRow("Clipboard button", "Keyboard tab: type what you copied on the phone", onToggle = { a.setFlag("clipButton", it) }) { it.clipButton }
            toggleRow("Remote tab", "Slides clicker and media remote", onToggle = { a.setFlag("remoteTab", it) }) { it.remoteTab }
            val selectTalk = choiceRow("Talk timer", "Slides remote. Vibrates at 2 minutes left and at time up", TALK_LABELS) { a.setTalkMinutes(TALK_MINUTES[it]) }
            bind { s -> selectTalk(TALK_MINUTES.indexOf(s.talkMinutes).coerceAtLeast(0)) }
        }
        list.group("Feel and display") {
            val selectHaptic = choiceRow("Haptics", "A tick on every click", HAPTIC_LABELS) { a.setOption("haptic", HAPTICS[it]) }
            val selectTheme = choiceRow("Theme", null, THEME_LABELS) { a.setOption("theme", THEMES[it]) }
            bind { s -> selectHaptic(HAPTICS.indexOf(s.haptic).coerceAtLeast(0)); selectTheme(THEMES.indexOf(s.theme).coerceAtLeast(0)) }
            toggleRow("Keep screen on", "While a computer is connected", onToggle = a::setKeepAwake) { it.keepAwake }
        }
        list.group("Connection") {
            toggleRow("Reconnect in background", "Keeps trying every 10 s after the computer sleeps or walks away", onToggle = { a.setFlag("bgReconnect", it) }) { it.bgReconnect }
            toggleRow("Settings per computer", "Speeds, scrolling, keyboard layout and top row are kept separately for each computer", onToggle = { a.setFlag("perComputer", it) }) { it.perComputer }
        }
        list.group("Help") {
            val guide = k.box(false, Gravity.CENTER_VERTICAL).apply {
                minimumHeight = dp(56)
                setPadding(dp(24), dp(16), dp(20), dp(16))
                background = k.states(0, p.sf)
                setOnClickListener { a.nav("help") }
            }
            guide.add(k.label("Gesture guide", 16f, 600), w = 0, weight = 1f)
            guide.add(k.icon(R.drawable.ic_chevron_right, p.mut), w = 20, h = 20)
            cardRow(guide)
            toggleRow("Show touch debug", "Finger count and last gesture on the pad", onToggle = a::setDebug) { it.debug }
        }
        list.add(k.label("AirMouse ${runCatching { k.ctx.packageManager.getPackageInfo(k.ctx.packageName, 0).versionName }.getOrNull() ?: ""} · works offline · no account", 13f, 400, p.mut).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(32), dp(24), dp(40)) })

        bind { s ->
            name.put(s.computerName)
            link.put(if (s.retrying) "Reconnecting" else "Connected")
            selectScroll(if (s.natural) 0 else 1)
            selectLayout(LAYOUTS.indexOf(s.layout).coerceAtLeast(0))
        }
    }

    private fun help(): View = k.box().apply {
        val bar = topBar("Gestures")
        val os = bar.add(k.label("", 13f, 600, p.mut).apply { gravity = Gravity.END }, w = 0, weight = 1f)
        os.setPadding(0, 0, dp(20), 0)
        val list = k.box()
        add(ScrollView(k.ctx).apply { addView(list) }, h = 0, weight = 1f)
        val rows = GESTURES.associate { (g, r) -> g to list.helpRow(g, r).first }
        val swipes = SWIPES.map { list.helpRow(it, "", "") }
        list.helpRow("Air mode · turn wrist", "Move pointer")
        val airHold = list.helpRow("Air mode · hold", "").first
        bind { s ->
            os.put(s.os)
            val off = !s.tapClick // Settings > Tap to click off: taps do nothing, the buttons click
            rows["Tap"]?.put(if (off) "Nothing · Tap to click is off" else "Click")
            rows["Double tap"]?.put(if (off) "Press Left twice" else "Double click")
            rows["Tap, then touch and drag"]?.put(if (off) "Hold Left and move" else "Drag")
            rows["Two-finger tap"]?.put(if (off) "Nothing · press Right" else "Right click")
            rows["Three-finger tap"]?.put(if (off) "Nothing" else "Middle click")
            airHold.put(if (s.clutch) "Move pointer · Hold to move is on" else "Drag")
            val labels = HELP_SHORTCUTS[s.os].orEmpty()
            swipes.forEachIndexed { i, (action, keys) ->
                action.put(labels.getOrElse(i) { "" })
                keys.put(labels.getOrElse(i + 4) { "" })
            }
        }
    }

    /** [keys] null hides the second line; "" keeps it for rows filled in by a binder. */
    private fun LinearLayout.helpRow(gesture: String, result: String, keys: String? = null): Pair<TextView, TextView> {
        val row = k.box(false).apply { setPadding(dp(24), dp(12), dp(24), dp(12)) }
        row.add(k.label(gesture, 15f, 600, lh = 1.3f), w = 0, weight = 1f, me = 12)
        val right = row.add(k.box(gravity = Gravity.END), w = 0, weight = 1f)
        val action = right.add(k.label(result, 14f, 400, lh = 1.3f).apply { gravity = Gravity.END })
        val shortcut = right.add(k.label(keys.orEmpty(), 12f, 400, p.mut).apply {
            gravity = Gravity.END
            visibility = if (keys == null) View.GONE else View.VISIBLE
        })
        addRow(row)
        return action to shortcut
    }
}

/** Air panel surface: sf fill, a 16dp grid of 1dp rule-coloured dots centred on the panel, 2dp rule border. */
private class DotGrid(ctx: Context, private val p: Palette) : LinearLayout(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        setWillNotDraw(false)
        setPadding(ctx.dp(2), ctx.dp(2), ctx.dp(2), ctx.dp(2))
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        paint.style = Paint.Style.FILL
        paint.color = p.sf
        c.drawRect(0f, 0f, w, h, paint)
        paint.color = p.rule
        val step = 16 * d
        var y = (h / 2) % step
        while (y < h) {
            var x = (w / 2) % step
            while (x < w) { c.drawCircle(x, y, d, paint); x += step }
            y += step
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * d
        c.drawRect(d, d, w - d, h - d, paint)
    }
}

/** Opacity of the design's masks at position [t] (0..1): 0 at both ends, 1 once [edge] away from them. */
private fun fade(t: Float, edge: Float = 0.35f) = (minOf(t, 1f - t, edge) / edge).coerceAtLeast(0f)

/** Dotted crosshair with the accent dot and its 8dp, 18% ring at the centre. */
private class Reticle(ctx: Context, private val p: Palette) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        paint.color = p.ink
        for (i in -7..7) {
            val off = i * 12 * d
            paint.alpha = (255 * fade((cx + off) / width)).toInt()
            c.drawCircle(cx + off, cy, 1.6f * d, paint)
            paint.alpha = (255 * fade((cy + off) / height)).toInt()
            c.drawCircle(cx, cy + off, 1.6f * d, paint)
        }
        paint.color = p.acc
        paint.alpha = 46
        c.drawCircle(cx, cy, 17 * d, paint)
        paint.alpha = 255
        c.drawCircle(cx, cy, 9 * d, paint)
    }
}

/** Vertical dashed track of the scroll strip: 2dp dashes every 10dp, faded at both ends. */
private class Dashes(ctx: Context, private val p: Palette) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val paint = Paint()

    override fun onDraw(c: Canvas) {
        paint.color = p.ink
        var y = 0f
        while (y < height) {
            paint.alpha = (255 * fade(y / height, 0.2f)).toInt()
            c.drawRect(0f, y, width.toFloat(), y + 2 * d, paint)
            y += 10 * d
        }
    }
}

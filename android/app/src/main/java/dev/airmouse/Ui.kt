package dev.airmouse

import android.app.Activity
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout

/**
 * The whole UI, drawn from [UiState] and reporting through [UiActions].
 * The view tree is rebuilt only when the screen or theme changes; every other render runs the
 * binders registered while building, which update text, selection and visibility in place.
 */
private val SCROLLABLE = setOf(Screen.ONBOARD, Screen.PERM, Screen.BT_OFF, Screen.UNSUPPORTED, Screen.PAIR)

class Ui(private val activity: Activity, private val actions: UiActions) {
    val root = FrameLayout(activity)

    private val pad = PadView(activity, actions)
    private val field = EditText(activity)
    private val keyboard = activity.getSystemService(InputMethodManager::class.java)

    private var last = UiState()
    private var builtScreen: Screen? = null
    private var builtDark = false
    private var builtOrientation = 0
    private var builtStrip = ""
    private var builtMedia: Set<String> = emptySet()
    private var builtRemoteTab = true
    private var binders: List<(UiState) -> Unit> = emptyList()

    private var sent = "" // text the computer has already received from the field
    private var at = 0    // where the computer's caret sits inside `sent`

    // The on-screen special keys also act on the field, so the field keeps matching the computer.
    private val keys = object : UiActions by actions {
        override fun key(name: String) {
            when (name) {
                // Caret at the start of the field (or the field empty): the character to delete is on the
                // computer only, so send Backspace straight through; the field's text after the caret is unchanged.
                "⌫" -> if (at == 0) actions.key(name) else {
                    field.setSelection(at)
                    field.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                    field.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
                }
                "←" -> { actions.key(name); if (at > 0) field.setSelection(--at) else clearField() }
                "→" -> { actions.key(name); if (at < sent.length) field.setSelection(++at) else clearField() }
                else -> { actions.key(name); clearField() } // ↑ ↓ esc tab ⏎: the computer's caret is somewhere the field can't show
            }
        }

        // Cut, Paste, Undo… change the computer's text in ways the field can't follow: start the field fresh.
        override fun shortcut(name: String) { actions.shortcut(name); clearField() }
        override fun typeClipboard() { actions.typeClipboard(); clearField() }
    }
    private var silent = false

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.window.setDecorFitsSystemWindows(false)
        root.setOnApplyWindowInsetsListener { _, insets -> applyInsets(insets); insets }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = applySystemBars()
            override fun onViewDetachedFromWindow(v: View) = Unit
        })
        initField()
    }

    fun render(s: UiState) {
        val orientation = activity.resources.configuration.orientation
        // Strip and top-row options only change the in-use screens; rebuilding Settings would lose its scroll position.
        val layoutChanged = (s.strip != builtStrip || s.mediaKeys != builtMedia || s.remoteTab != builtRemoteTab) && s.screen in IN_USE_SCREENS
        val rebuild = s.screen != builtScreen || s.dark != builtDark || orientation != builtOrientation || layoutChanged
        builtOrientation = orientation
        last = s
        if (rebuild) rebuild(s)
        binders.forEach { it(s) }
    }

    /** Trackpad size as √(width × height) in dp (0 before layout): one number for any shape or rotation. */
    fun padSizeDp(): Float = kotlin.math.sqrt(pad.width.toFloat() * pad.height) / activity.resources.displayMetrics.density

    /** A firmer tick than a click: a swipe or pinch shortcut was sent. */
    fun confirm() {
        if (!last.haptics) return
        root.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
    }

    /** Haptic tick for a click, only while the last rendered state has haptics on. */
    fun tick() {
        when (last.haptic) {
            "off" -> Unit
            "strong" -> if (Build.VERSION.SDK_INT >= 29) activity.getSystemService(android.os.Vibrator::class.java)
                ?.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_HEAVY_CLICK))
                else root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            else -> root.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    /** Eyes-off link feedback: two long pulses when the computer is lost, one short when it's back. */
    @Suppress("DEPRECATION")
    fun buzz(lost: Boolean) {
        if (!last.haptics) return
        val v = activity.getSystemService(android.os.Vibrator::class.java) ?: return
        val pattern = if (lost) longArrayOf(0, 160, 120, 160) else longArrayOf(0, 40)
        v.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
    }

    /** "Close AirMouse?" in the app's own style: centred text, full-width stacked buttons. */
    fun confirmClose(connected: Boolean, onMinimise: () -> Unit, onClose: () -> Unit): android.app.Dialog {
        val kit = Kit(activity, if (last.dark) DARK else LIGHT)
        val dialog = android.app.Dialog(activity)
        val card = kit.box(gravity = android.view.Gravity.CENTER_HORIZONTAL).apply {
            background = kit.shape(kit.p.bg, kit.p.rule)
            setPadding(kit.dp(24), kit.dp(28), kit.dp(24), kit.dp(12))
        }
        card.add(kit.label("Close AirMouse?", 22f, 800).apply { gravity = android.view.Gravity.CENTER }, w = MATCH)
        val msg = if (connected) "Minimise keeps your computer connected.\nClose disconnects it." else "Minimise keeps AirMouse ready in the background."
        card.add(kit.label(msg, 14f, 400, kit.p.mut, lh = 1.4f).apply { gravity = android.view.Gravity.CENTER }, w = MATCH, mt = 10)
        card.add(kit.primaryButton("Minimise", compact = true) { dialog.dismiss(); onMinimise() }, w = MATCH, mt = 24)
        card.add(kit.secondaryButton("Close AirMouse") { dialog.dismiss(); onClose() }, w = MATCH, mt = 12)
        card.add(kit.textButton("Cancel", 16f, 16) { dialog.dismiss() }, w = MATCH, h = 48, mt = 4)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.setContentView(FrameLayout(activity).apply {
            setPadding(kit.dp(20), 0, kit.dp(20), 0)
            addView(card, FrameLayout.LayoutParams(MATCH, FrameLayout.LayoutParams.WRAP_CONTENT))
        })
        dialog.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
        return dialog
    }

    private fun rebuild(s: UiState) {
        val leavingKeys = builtScreen == Screen.KEYS
        val kit = Kit(activity, if (s.dark) DARK else LIGHT)
        pad.palette = kit.p
        styleField(kit)
        val builder = Builder(kit, keys, pad, field).also { it.strip = s.strip; it.media = s.mediaKeys; it.remoteTab = s.remoteTab; it.leftHanded = s.leftHanded }
        builtStrip = s.strip; builtMedia = s.mediaKeys; builtRemoteTab = s.remoteTab
        var content = builder.build(s.screen) // detaches pad and field from the old tree
        // Fixed-layout screens scroll on short or old phones instead of clipping their buttons.
        if (s.screen in SCROLLABLE) content = android.widget.ScrollView(activity).apply {
            isFillViewport = true
            addView(content, FrameLayout.LayoutParams(MATCH, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        // Same screen rebuilt (theme switch, rotation): keep the list where the user was, don't jump to the top.
        val keepY = if (s.screen == builtScreen) root.firstScroll()?.scrollY ?: 0 else 0
        root.removeAllViews()
        root.setBackgroundColor(kit.p.bg)
        root.addView(content, MATCH, MATCH)
        if (keepY > 0) content.firstScroll()?.let { sv -> sv.post { sv.scrollTo(0, keepY) } }
        binders = builder.binders
        builtScreen = s.screen
        builtDark = s.dark
        applySystemBars()
        if (s.screen == Screen.KEYS) {
            field.requestFocus()
            field.post { keyboard.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT) }
        } else if (leavingKeys) {
            keyboard.hideSoftInputFromWindow(root.windowToken, 0)
            field.clearFocus()
            clearField()
        }
    }

    private fun initField() {
        field.apply {
            hint = "Type on your computer"
            maxLines = 1
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = android.view.Gravity.CENTER_VERTICAL
            contentDescription = "Text sent to computer"
            // Plain text: a password type makes Samsung's keyboard add a "Passwords" bar. If the keyboard
            // still autocorrects, planEdit sends the correction too, so the computer matches the field.
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO // no "Passwords" bar for the visible-password type
            // Only characters the computer can receive (its layout, Settings) may enter the field, so field == computer text.
            filters = arrayOf(android.text.InputFilter { src, start, end, _, _, _ ->
                val ok = { c: Char -> Hid.keyFor(c, last.layout, last.os) != null }
                val kept = src.subSequence(start, end).filter(ok)
                if (kept.length == end - start) null else kept.also { notSent(src.subSequence(start, end).first { !ok(it) }) }
            })
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable) = onFieldChanged(s.toString())
            })
            setOnKeyListener { _, code, event ->
                when {
                    event.action != KeyEvent.ACTION_DOWN -> false
                    code == KeyEvent.KEYCODE_DEL && text.isEmpty() -> { actions.key("⌫"); true }
                    code == KeyEvent.KEYCODE_ENTER -> { actions.key("⏎"); clearField(); true }
                    else -> false
                }
            }
            setOnEditorActionListener { _, _, _ -> actions.key("⏎"); clearField(); true }
        }
    }

    private var notSentAt = 0L

    /** Says why a character didn't appear, at most every 3 s, instead of a permanent "US layout" in the hint. */
    private fun notSent(c: Char) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - notSentAt < 3000) return
        notSentAt = now
        android.widget.Toast.makeText(activity, "\"$c\" isn't on the ${LAYOUT_NAMES[last.layout] ?: "US"} keyboard, so it can't be sent", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun styleField(kit: Kit) = field.apply {
        background = null // a cell of the keyboard grid: the rules around it are its frame
        setPadding(kit.dp(8), 0, kit.dp(16), 0) // + its 8dp margin = 16dp, like the key labels' inset
        setTextColor(kit.p.ink)
        setHintTextColor(kit.p.mut)
        highlightColor = kit.p.accT
        typeface = kit.face(400)
    }

    /** Sends only what changed since the last call: backspaces for the removed tail, then the new text. */
    private fun onFieldChanged(now: String) {
        if (silent) return
        val (plan, caret) = planEdit(sent, now, at, field.selectionEnd)
        repeat(kotlin.math.abs(plan.arrows)) { actions.key(if (plan.arrows > 0) "→" else "←") }
        if (plan.erase > 0) actions.erased(plan.erase)
        if (plan.type.isNotEmpty()) actions.typed(plan.type)
        sent = now
        at = caret
        if (now.length > MAX_TEXT) clearField() // after sending, so nothing is lost
    }

    private fun clearField() {
        silent = true
        field.text.clear()
        silent = false
        sent = ""
        at = 0
    }

    /** Trackpad screen hides status + nav bars (swipe from an edge shows them briefly). Hidden bars also
     *  lift Android's 200dp cap on Back-gesture exclusion, so the whole pad edge can be excluded. */
    @Suppress("DEPRECATION")
    private fun immersive(on: Boolean) {
        val window = activity.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val c = window.insetsController ?: return
            if (on) {
                c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c.hide(WindowInsets.Type.systemBars())
            } else c.show(WindowInsets.Type.systemBars())
        } else {
            val bits = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_FULLSCREEN
            val f = window.decorView.systemUiVisibility
            window.decorView.systemUiVisibility = if (on) f or bits else f and bits.inv()
        }
    }

    @Suppress("DEPRECATION")
    private fun applyInsets(insets: WindowInsets) {
        // Pads run edge to edge and exclude themselves from the Back gesture, so only bars, cutout and IME pad the root.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            root.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
        } else {
            root.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
        }
    }

    @Suppress("DEPRECATION")
    private fun applySystemBars() {
        val window = activity.window
        immersive(last.fullScreen && (last.screen == Screen.PAD || last.screen == Screen.AIR))
        val bg = (if (last.dark) DARK else LIGHT).bg
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (last.dark) 0 else light, light)
        } else {
            val light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            val flags = window.decorView.systemUiVisibility
            window.decorView.systemUiVisibility = if (last.dark) flags and light.inv() else flags or light
        }
    }
}

private const val MAX_TEXT = 80
private val IN_USE_SCREENS = setOf(Screen.PAD, Screen.AIR, Screen.KEYS, Screen.REMOTE)

private fun View.firstScroll(): android.widget.ScrollView? = when (this) {
    is android.widget.ScrollView -> this
    is android.view.ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).firstScroll() }
    else -> null
}

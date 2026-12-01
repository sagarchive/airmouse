package dev.airmouse

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import kotlin.math.pow

/** State machine + Bluetooth + sensors. Screens live in Ui; this class only feeds them [UiState]. */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
class MainActivity : Activity(), SensorEventListener, UiActions {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: SharedPreferences
    private lateinit var sensors: SensorManager
    private lateinit var ui: Ui
    private var s = UiState()

    private val air = AirPointer()
    private val trackpad = TrackpadPointer()
    private val stripWheel = Accumulator()
    private val airTaps = AirTaps { bit, down -> button(bit, down) }
    private val gestures = Gestures(object : PadOut {
        override fun move(dx: Int, dy: Int) = send(buttons, dx, dy)
        override fun scroll(wheel: Int, pan: Int) = this@MainActivity.scroll(wheel, pan)
        override fun button(bit: Int, down: Boolean) = this@MainActivity.button(bit, down)
        override fun gesture(g: Gesture) {
            val (m, k) = shortcut(s.os, g); sendKeys(m, k)
            lastGesture = g.name; showDebug()
            ui.confirm() // eyes-off: the swipe or pinch was recognised
        }
    }, trackpad)

    private var adapter: BluetoothAdapter? = null
    private var hid: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var registered = false
    private var proxyPending = false
    private var connecting: String? = null   // address we are trying to reach from the Computers list
    private var pendingOs: String? = null    // OS picked on the Pair screen, saved once that computer connects
    private var buttons = 0
    private var inUse = Screen.AIR           // PAD or AIR: where KEYS / SETTINGS / back return to (Air by default)
    private var fingers = 0
    private var lastGesture = "—"
    private var batteryPct = -1

    // Sticky broadcast: delivers the current level at once, then every change.
    private val batteryState = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
            if (level < 0 || scale <= 0) return
            val pct = level * 100 / scale
            if (pct != batteryPct) { batteryPct = pct; sendBattery() }
        }
    }

    private fun sendBattery() {
        val target = host ?: return
        if (batteryPct >= 0) hid?.sendReport(target, Hid.BATTERY_ID, Hid.battery(batteryPct))
    }

    private val gyro by lazy { sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE) }
    private val gravity by lazy { sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) }
    private var sensing = false
    private var resumed = false
    private var lastGyroNs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prefs = getSharedPreferences("airmouse", MODE_PRIVATE)
        sensors = getSystemService(SensorManager::class.java)
        inUse = if (gyro == null || prefs.getString("mode", "air") == "pad") Screen.PAD else Screen.AIR
        air.gain = prefs.getFloat("airGainV2", AIR_MAX.toFloat()).toDouble() // default: fastest; users turn it down
        trackpad.gain = prefs.getFloat("padGainV2", PAD_DEFAULT.toFloat()).toDouble()
        s = s.copy(
            dark = isDark(resources.configuration),
            natural = prefs.getBoolean("natural", true),
            haptics = prefs.getBoolean("haptics", true),
            debug = prefs.getBoolean("debug", false),
            clutch = prefs.getBoolean("clutch", false),
        )
        ui = Ui(this, this)
        setContentView(ui.root)
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(btState, filter, RECEIVER_NOT_EXPORTED) else registerReceiver(btState, filter)
        registerReceiver(batteryState, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
        }
        if (intent?.getStringExtra(EXTRA_MODE) == "air" && gyro != null) inUse = Screen.AIR
        if (hasPerms()) start() else go(if (prefs.getBoolean("askedPerms", false)) Screen.PERM else Screen.ONBOARD)
    }

    // ---- Setup: permission → Bluetooth on → HID registration ----

    private fun hasPerms() = Build.VERSION.SDK_INT < 31 || PERMS.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun askPerms() {
        prefs.edit().putBoolean("askedPerms", true).apply()
        if (Build.VERSION.SDK_INT >= 31) requestPermissions(PERMS, REQ_PERMS)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode != REQ_PERMS) return // the notification request needs no follow-up
        if (hasPerms()) start() else go(Screen.PERM)
    }

    private fun start() {
        val bt = getSystemService(BluetoothManager::class.java).adapter ?: return go(Screen.UNSUPPORTED)
        adapter = bt
        if (!bt.isEnabled) return go(Screen.BT_OFF)
        if (hid == null && !proxyPending) {
            proxyPending = true
            if (!bt.getProfileProxy(this, proxyListener, BluetoothProfile.HID_DEVICE)) { proxyPending = false; return go(Screen.UNSUPPORTED) }
        }
        if (s.screen in SETUP) go(if (savedHost() != null) inUse else Screen.COMPUTERS) else refresh()
    }

    private val btState = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                BluetoothAdapter.STATE_OFF -> { host = null; hid = null; registered = false; proxyPending = false; go(Screen.BT_OFF) }
                BluetoothAdapter.STATE_ON -> if (s.screen == Screen.BT_OFF) start()
            }
        }
    }

    private val proxyListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            hid = proxy as BluetoothHidDevice; proxyPending = false
            register()
        }

        // Bluetooth stack restarted: our registration is gone, so get a fresh proxy.
        override fun onServiceDisconnected(profile: Int) {
            hid = null; host = null; registered = false; refresh(); updateSensors()
            handler.postDelayed({ if (adapter?.isEnabled == true) start() }, 1000)
        }
    }

    // Android's HID service unregisters the app whenever it leaves the foreground, so this runs
    // again on every return (onResume), not only once at startup.
    private fun register(attempt: Int = 0) {
        val device = hid ?: return
        if (registered) return
        val sdp = BluetoothHidDeviceAppSdpSettings("AirMouse", "Phone air mouse", "AirMouse", BluetoothHidDevice.SUBCLASS1_COMBO, Hid.DESCRIPTOR)
        if (device.registerApp(sdp, null, null, mainExecutor, hidCallback)) return
        // Refused: usually our own earlier registration is still held ("another app is registered").
        // Release it and retry; only repeated refusals mean the phone really lacks the HID profile.
        if (attempt >= REGISTER_RETRIES) return go(Screen.UNSUPPORTED)
        Log.w(TAG, "registerApp refused, retry ${attempt + 1}")
        device.unregisterApp()
        handler.postDelayed({ register(attempt + 1) }, 600L)
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            this@MainActivity.registered = registered
            Log.i(TAG, "app registered=$registered plugged=${pluggedDevice?.address}")
            if (!registered) { host = null; buttons = 0; KeepAlive.stop(this@MainActivity); refresh(); updateSensors() }
            if (registered) {
                (pluggedDevice ?: savedHost())?.let { hid?.connect(it) }
                handler.removeCallbacks(reconnect); handler.postDelayed(reconnect, 3000)
            }
        }

        // The computer may ask for the battery level instead of waiting for a report.
        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            if (id.toInt() == Hid.BATTERY_ID && batteryPct >= 0) hid?.replyReport(device, type, id, Hid.battery(batteryPct))
            else hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            Log.i(TAG, "link ${device.address} state=$state")
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (host == null && s.retrying) ui.buzz(lost = false) // back after a drop
                    host = device; connecting = null
                    keepAlive(device)
                    sendBattery()
                    prefs.edit().putString("host", device.address).apply()
                    pendingOs?.let { prefs.edit().putString("os:${device.address}", it).apply(); pendingOs = null }
                    handler.removeCallbacks(countdown)
                    if (s.screen in SETUP || s.screen == Screen.PAIR || s.screen == Screen.COMPUTERS) return go(inUse)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (device.address == connecting) connecting = null
                    if (device == host) { host = null; buttons = 0; ui.buzz(lost = true) }
                    handler.removeCallbacks(reconnect); handler.postDelayed(reconnect, 3000)
                }
            }
            refresh()
            updateSensors() // the gyro runs only while a computer is connected
        }
    }

    /** Keeps the link up while AirMouse is in the background or the screen is off (see [KeepAlive]). */
    @SuppressLint("MissingPermission") // BLUETOOTH_CONNECT is granted before any computer can connect
    private fun keepAlive(device: BluetoothDevice) {
        KeepAlive.start(this, runCatching { device.name }.getOrNull())
        // Android 13+: without this the service still runs, but its notification (with Disconnect) is hidden.
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("askedNotif", false)) {
            prefs.edit().putBoolean("askedNotif", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
    }

    private fun savedHost() = prefs.getString("host", null)?.let { a -> adapter?.bondedDevices?.firstOrNull { it.address == a } }

    // Retries every 3 s while the app is open and the last computer is away.
    private val reconnect = object : Runnable {
        override fun run() {
            if (host != null || !resumed || !registered) return
            savedHost()?.let { Log.i(TAG, "retry connect ${it.address} -> ${hid?.connect(it)}") }
            handler.postDelayed(this, 3000)
        }
    }

    private val countdown = object : Runnable {
        override fun run() {
            if (s.screen != Screen.PAIR) return
            if (s.discoverableLeft <= 1) { pendingOs = null; return go(Screen.COMPUTERS) }
            s = s.copy(discoverableLeft = s.discoverableLeft - 1); refresh()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQ_DISCOVER) return
        if (resultCode <= 0) { pendingOs = null; return go(Screen.COMPUTERS) } // user said no
        s = s.copy(discoverableLeft = resultCode)       // granted duration in seconds
        handler.removeCallbacks(countdown); handler.postDelayed(countdown, 1000)
        refresh()
    }

    // ---- Rendering ----

    private fun go(screen: Screen) {
        // Air mode points with the phone's top edge, so it stays portrait; the rest follows the user's rotation.
        requestedOrientation = if (screen == Screen.AIR) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        s = s.copy(screen = screen)
        refresh()
        updateSensors()
    }

    private fun currentAddress() = host?.address ?: prefs.getString("host", null)

    private fun osFor(address: String?, name: String) = address?.let { prefs.getString("os:$it", null) } ?: guessOs(name)

    private fun refresh() {
        val saved = prefs.getString("host", null)
        val name = host?.name ?: savedHost()?.name ?: ""
        val computers = adapter?.bondedDevices.orEmpty()
            .filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.COMPUTER }
            .map { d ->
                val n = d.name ?: d.address
                val status = when {
                    d.address == connecting -> "Connecting…"
                    d == host -> "Connected"
                    d.address == saved -> "Last used · connects automatically"
                    else -> "Paired"
                }
                Computer(d.address, n, osFor(d.address, n), status, d.address == connecting)
            }
        s = s.copy(
            computerName = name,
            os = if (s.screen == Screen.PAIR) pendingOs ?: "macOS" else osFor(currentAddress(), name),
            retrying = host == null && saved != null,
            computers = computers,
            phoneName = adapter?.name ?: "this phone",
            airPct = (air.gain / AIR_MAX * 100).toInt(),
            padPct = (trackpad.gain / PAD_DEFAULT * 100).toInt(),
        )
        ui.render(s)
    }

    private fun showDebug() {
        if (!s.debug) return
        val text = "$fingers finger${if (fingers == 1) "" else "s"} · last $lastGesture"
        if (text != s.debugText) { s = s.copy(debugText = text); ui.render(s) }
    }

    private fun isDark(c: Configuration) = c.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    // configChanges="uiMode" keeps the activity (and the HID link) alive across a dark-mode switch.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        s = s.copy(dark = isDark(newConfig)); refresh()
    }

    // ---- UiActions ----

    override fun nav(to: String) {
        when (to) {
            "allow", "noticeSecondary" -> askPerms()
            "noticePrimary" -> when (s.screen) {
                Screen.PERM -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                Screen.BT_OFF -> startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                else -> finish()
            }
            "settings" -> go(Screen.SETTINGS)
            "keys" -> go(Screen.KEYS)
            "closeKeys" -> go(inUse)
            "back" -> back()
            "computers" -> go(Screen.COMPUTERS)
            "help" -> go(Screen.HELP)
            "pair" -> {
                pendingOs = null
                s = s.copy(discoverableLeft = DISCOVERABLE_S)
                go(Screen.PAIR)
                startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, DISCOVERABLE_S), REQ_DISCOVER)
            }
            "stopPair" -> { pendingOs = null; handler.removeCallbacks(countdown); go(Screen.COMPUTERS) } // Android has no public "stop discoverable"
        }
    }

    // Targeting Android 16 turns on predictive back, which never calls onBackPressed(); the
    // OnBackInvokedCallback registered in onCreate handles API 33+, onBackPressed covers older phones.
    @SuppressLint("GestureBackNavigation") // API 33+ never reaches this: the OnBackInvokedCallback in onCreate handles back
    override fun onBackPressed() = back()

    // Back: any inner screen returns to Trackpad / Air mouse; from there it asks before closing.
    private fun back() {
        when (s.screen) {
            Screen.KEYS, Screen.SETTINGS, Screen.HELP -> go(inUse)
            Screen.PAIR -> nav("stopPair")
            Screen.COMPUTERS -> if (savedHost() != null) go(inUse) else finish()
            Screen.PAD, Screen.AIR -> confirmClose()
            else -> finish() // setup screens: nothing to go back to
        }
    }

    private var closeDialog: android.app.Dialog? = null

    private fun confirmClose() {
        if (closeDialog?.isShowing == true) return
        closeDialog = ui.confirmClose(host != null, onMinimise = { moveTaskToBack(true) }, onClose = { finish() })
    }

    // Phone volume buttons change the computer's volume while AirMouse is open and connected.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val usage = VOLUME_KEYS[keyCode]
        if (usage == null || host == null) return super.onKeyDown(keyCode, event)
        media(usage)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (keyCode in VOLUME_KEYS && host != null) true else super.onKeyUp(keyCode, event)

    override fun pick(address: String) {
        val device = adapter?.bondedDevices?.firstOrNull { it.address == address } ?: return
        if (device == host) return go(inUse) // already connected: just go back to using it
        host?.let { hid?.disconnect(it) }
        prefs.edit().putString("host", address).apply() // retries now target this computer
        connecting = if (hid?.connect(device) == true) address else null // no callback follows a refused call
        refresh()
    }

    override fun setOs(os: String) {
        if (s.screen == Screen.PAIR) pendingOs = os
        else currentAddress()?.let { prefs.edit().putString("os:$it", os).apply() }
        refresh()
    }

    override fun setNatural(v: Boolean) { prefs.edit().putBoolean("natural", v).apply(); s = s.copy(natural = v); refresh() }
    override fun setHaptics(v: Boolean) { prefs.edit().putBoolean("haptics", v).apply(); s = s.copy(haptics = v); refresh() }
    override fun setClutch(v: Boolean) { prefs.edit().putBoolean("clutch", v).apply(); s = s.copy(clutch = v); refresh() }

    override fun airTouch(e: MotionEvent) {
        if (s.screen != Screen.AIR) return
        val wasDown = airTaps.thumbDown
        airTaps.holdDrag = !s.clutch // with Hold to move, a resting thumb means "move", not "drag"
        airTaps.update(points(e).map { (x, y) -> x * px to y * px }, e.eventTime)
        if (airTaps.thumbDown && !wasDown && s.clutch) air.reset() // no jump from motion made while the thumb was up
        // Schedule once: a held finger still streams MOVE events faster than 50 ms, so
        // cancelling and re-posting on every event would keep the hold timer from ever firing.
        if (airTaps.needsTick && !airTicking) { airTicking = true; handler.postDelayed(airTicker, 50) }
    }

    private var airTicking = false
    private val airTicker = object : Runnable {
        override fun run() {
            airTaps.tick(SystemClock.uptimeMillis())
            airTicking = airTaps.needsTick
            if (airTicking) handler.postDelayed(this, 50)
        }
    }

    override fun setDebug(v: Boolean) { prefs.edit().putBoolean("debug", v).apply(); s = s.copy(debug = v); refresh(); showDebug() }

    // ×1.25 per step, remembered across launches.
    override fun speed(which: String, dir: Int) {
        val f = 1.25.pow(dir)
        if (which == "air") { air.gain = (air.gain * f).coerceIn(150.0, AIR_MAX); prefs.edit().putFloat("airGainV2", air.gain.toFloat()).apply() }
        else { trackpad.gain = (trackpad.gain * f).coerceIn(0.4, 12.0); prefs.edit().putFloat("padGainV2", trackpad.gain.toFloat()).apply() }
        refresh()
    }

    override fun tool(which: String) {
        when (which) {
            "pad" -> { inUse = Screen.PAD; prefs.edit().putString("mode", "pad").apply(); go(Screen.PAD) }
            "air" -> if (gyro != null) { inUse = Screen.AIR; prefs.edit().putString("mode", "air").apply(); go(Screen.AIR) }
            "keys" -> go(Screen.KEYS)
        }
    }

    // Trackpad: gesture logic lives in Gestures.kt; this only feeds it finger positions.
    override fun padTouch(e: MotionEvent) {
        if (s.screen != Screen.PAD && s.screen != Screen.KEYS) return
        val pts = points(e).map { (x, y) -> x * px to y * px }
        val size = ui.padSizeDp()
        if (size > 0) trackpad.boost = (FULL_PAD_DP / size).toDouble().coerceIn(1.0, 3.0)
        // A batched MOVE carries the samples since the last event: feed each so acceleration sees true speed.
        if (e.actionMasked == MotionEvent.ACTION_MOVE) for (h in 0 until e.historySize) {
            gestures.update((0 until e.pointerCount).map { e.getHistoricalX(it, h) * px to e.getHistoricalY(it, h) * px }, e.getHistoricalEventTime(h))
        }
        gestures.update(pts, e.eventTime)
        fingers = pts.size; showDebug()
        handler.removeCallbacks(ticker)
        if (gestures.needsTick) handler.postDelayed(ticker, 16)
    }

    // Gesture thresholds and speeds were tuned on a 3.5x (560 dpi) screen. Scaling touch pixels to
    // that density makes a tap, swipe or pinch the same finger distance on every phone.
    private val px by lazy { REF_DENSITY / resources.displayMetrics.density }

    /** Fingers still down after this event (a lifting finger is already gone). */
    private fun points(e: MotionEvent): List<Pair<Float, Float>> {
        val lifted = when (e.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return emptyList()
            MotionEvent.ACTION_POINTER_UP -> e.actionIndex
            else -> -1
        }
        return (0 until e.pointerCount).filter { it != lifted }.map { e.getX(it) to e.getY(it) }
    }

    private val ticker = object : Runnable {
        override fun run() {
            gestures.tick(SystemClock.uptimeMillis())
            if (gestures.needsTick) handler.postDelayed(this, 16)
        }
    }

    override fun button(bit: Int, down: Boolean) {
        if (s.screen == Screen.AIR) air.freeze(SystemClock.elapsedRealtimeNanos())
        buttons = if (down) buttons or bit else buttons and bit.inv()
        send(buttons, 0, 0)
        if (down) ui.tick()
    }

    override fun wheel(dyPx: Float) {
        val w = stripWheel.take(-dyPx * px / 20.0)
        if (w != 0) scroll(w, 0)
    }

    override fun key(name: String) { KEYS[name]?.let { sendKeys(takeMods(), it) } }

    override fun mod(name: String) {
        s = s.copy(heldMods = if (name in s.heldMods) s.heldMods - name else s.heldMods + name); refresh()
    }

    override fun typed(text: String) {
        text.forEach { c -> Hid.keyFor(c)?.let { (m, k) -> sendKeys(m or takeMods(), k) } }
    }

    override fun erased(count: Int) = repeat(count) { sendKeys(takeMods(), Hid.KEY_BACKSPACE) }

    /** Sticky modifiers apply to the next key only, like a phone keyboard's shift. */
    private fun takeMods(): Int {
        if (s.heldMods.isEmpty()) return 0
        val bits = s.heldMods.sumOf { MOD_BITS.getValue(it) }
        s = s.copy(heldMods = emptySet()); refresh()
        return bits
    }

    // ---- HID output ----

    // Bluetooth HID carries roughly one report per ~7.5–11 ms link slot; sending faster queues or drops
    // reports (lost motion). Pure moves closer than MOVE_GAP_NS are summed and sent as one, so nothing is lost.
    private var pendX = 0
    private var pendY = 0
    private var lastSentNs = 0L
    private var flushQueued = false
    private val flush = Runnable { flushQueued = false; if (pendX != 0 || pendY != 0) send(buttons, 0, 0) }

    private fun send(buttons: Int, dx: Int, dy: Int, wheel: Int = 0, pan: Int = 0) {
        val target = host ?: run { pendX = 0; pendY = 0; return }
        pendX += dx; pendY += dy
        val now = System.nanoTime()
        val moveOnly = wheel == 0 && pan == 0 && buttons == sentButtons
        if (moveOnly && now - lastSentNs < MOVE_GAP_NS) {
            if (!flushQueued) { flushQueued = true; handler.postDelayed(flush, (MOVE_GAP_NS - (now - lastSentNs)) / 1_000_000 + 1) }
            return
        }
        hid?.sendReport(target, Hid.REPORT_ID, Hid.report(buttons, pendX, pendY, wheel, pan))
        pendX = 0; pendY = 0; lastSentNs = now; sentButtons = buttons
    }
    private var sentButtons = 0

    // Gestures emit wheel values that read as natural on macOS, which flips wheel input when its
    // (default-on) natural scrolling is set. Windows/Linux don't flip, so natural needs the inverse there.
    private fun scroll(wheel: Int, pan: Int) {
        val k = if ((s.os == "macOS") != s.natural) -1 else 1
        send(buttons, 0, 0, wheel * k, pan * k)
    }

    override fun media(usage: Int) {
        val target = host ?: return
        hid?.sendReport(target, Hid.CONSUMER_ID, Hid.consumer(usage))
        hid?.sendReport(target, Hid.CONSUMER_ID, Hid.consumer(0))
        ui.tick()
    }

    private fun sendKeys(mods: Int, key: Int) {
        val target = host ?: return
        hid?.sendReport(target, Hid.KEYS_ID, Hid.keys(mods, key))
        hid?.sendReport(target, Hid.KEYS_ID, Hid.keys(0))
    }

    // ---- Air mode sensors: only while connected, on the Air screen, and visible ----

    private fun updateSensors() {
        val want = host != null && s.screen == Screen.AIR && resumed
        if (want == sensing) return
        sensing = want
        if (want) {
            sensors.registerListener(this, gyro, 10_000)
            gravity?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        } else {
            sensors.unregisterListener(this)
            lastGyroNs = 0L
            air.reset()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        if (event.sensor.type == Sensor.TYPE_GRAVITY) { air.gravity(v[0], v[1], v[2]); return }
        val last = lastGyroNs
        lastGyroNs = event.timestamp
        if (last == 0L) return
        val dt = (event.timestamp - last) * 1e-9
        if (dt > 0.1) { air.reset(); return }
        val (dx, dy) = air.step(v[0], v[1], v[2], dt, event.timestamp)
        if (s.clutch && !airTaps.thumbDown) return // Hold to move: re-aim freely while the thumb is up
        if (dx != 0 || dy != 0) send(buttons, dx, dy)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    // ---- Lifecycle ----

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getStringExtra(EXTRA_MODE) == "air" && s.screen in IN_USE) tool("air")
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (s.screen == Screen.PERM && hasPerms()) start()
        register()
        handler.removeCallbacks(reconnect); handler.post(reconnect)
        updateSensors()
        if (adapter != null) refresh()
    }

    override fun onPause() {
        resumed = false
        updateSensors()
        super.onPause()
    }

    override fun onDestroy() {
        closeDialog?.dismiss()
        KeepAlive.stop(this)
        unregisterReceiver(btState)
        unregisterReceiver(batteryState)
        sensors.unregisterListener(this)
        handler.removeCallbacksAndMessages(null)
        hid?.let {
            it.unregisterApp()
            adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, it)
        }
        super.onDestroy()
    }

    private companion object {
        const val TAG = "AirMouse"
        const val REF_DENSITY = 3.5f   // display scale the gesture numbers were tuned on (S24 Ultra, 560 dpi)
        const val FULL_PAD_DP = 464f   // √(width × height) of the full portrait trackpad on that phone
        const val EXTRA_MODE = "mode"
        const val MOVE_GAP_NS = 8_000_000L // ≤125 move reports/s: about what a Bluetooth HID link carries
        const val PAD_DEFAULT = 2.4    // trackpad gain shown as 100% (2x the first tuning; users asked for faster)
        val IN_USE = setOf(Screen.PAD, Screen.AIR, Screen.KEYS)
        val VOLUME_KEYS = mapOf(KeyEvent.KEYCODE_VOLUME_UP to Hid.VOL_UP, KeyEvent.KEYCODE_VOLUME_DOWN to Hid.VOL_DOWN)
        const val REGISTER_RETRIES = 3
        const val REQ_PERMS = 1
        const val REQ_NOTIF = 2
        const val REQ_DISCOVER = 3
        const val DISCOVERABLE_S = 120
        const val AIR_MAX = 9000.0 // counts per radian
        val PERMS = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        val SETUP = setOf(Screen.ONBOARD, Screen.PERM, Screen.BT_OFF, Screen.UNSUPPORTED)
        val MOD_BITS = mapOf("ctrl" to Hid.CTRL, "shift" to Hid.SHIFT, "alt" to Hid.ALT, "meta" to Hid.GUI)
        val KEYS = mapOf(
            "esc" to Hid.KEY_ESC, "tab" to Hid.KEY_TAB, "←" to Hid.KEY_LEFT, "↑" to Hid.KEY_UP,
            "↓" to Hid.KEY_DOWN, "→" to Hid.KEY_RIGHT, "⌫" to Hid.KEY_BACKSPACE, "⏎" to Hid.KEY_ENTER,
        )
    }
}

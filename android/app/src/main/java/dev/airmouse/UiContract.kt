package dev.airmouse

import android.view.MotionEvent

/**
 * Contract between the app logic (MainActivity) and the screens (Ui).
 * Design source: docs/design/AirMouseScreen.dc.html + modernist-tokens.css.
 * MainActivity owns all state and Bluetooth; Ui only draws [UiState] and reports [UiActions].
 */
enum class Screen { ONBOARD, PERM, BT_OFF, UNSUPPORTED, PAIR, COMPUTERS, PAD, AIR, KEYS, SETTINGS, HELP }

data class Computer(
    val address: String,
    val name: String,
    val os: String,          // "macOS" | "Windows" | "Linux"
    val status: String,      // "Last used · connects automatically" | "Paired" | "Connecting…"
    val connecting: Boolean,
)

data class UiState(
    val screen: Screen = Screen.ONBOARD,
    val dark: Boolean = false,
    val computerName: String = "",      // current / last computer
    val os: String = "macOS",           // shortcut set for the current computer
    val retrying: Boolean = false,      // link lost, auto-retrying every 3 s (shows on PAD / AIR / KEYS)
    val computers: List<Computer> = emptyList(),
    val phoneName: String = "",         // this phone's Bluetooth name, shown on PAIR
    val discoverableLeft: Int = 0,      // seconds of discoverability left, PAIR countdown "1:54"
    val airPct: Int = 100,
    val padPct: Int = 100,
    val natural: Boolean = true,        // scroll direction
    val haptics: Boolean = true,
    val debug: Boolean = false,         // finger count + last gesture overlay on the pad
    val clutch: Boolean = false,        // Air mode: pointer moves only while a thumb rests on the air panel
    val debugText: String = "",         // e.g. "3 fingers · last SWIPE_UP"
    val heldMods: Set<String> = emptySet(), // sticky modifiers: "shift", "ctrl", "alt", "meta"
)

interface UiActions {
    /** allow, settings, keys, closeKeys, back, computers, help, pair, stopPair, noticePrimary, noticeSecondary */
    fun nav(to: String)
    fun pick(address: String)
    fun setOs(os: String)
    fun setNatural(v: Boolean)
    fun setHaptics(v: Boolean)
    fun setDebug(v: Boolean)
    fun setClutch(v: Boolean)
    fun airTouch(e: MotionEvent)       // every touch on the air panel: taps click, hold drags, thumb = clutch
    fun speed(which: String, dir: Int) // which = "air" | "pad", dir = -1 | +1
    fun tool(which: String)            // tab row: "pad" | "air" | "keys"
    fun padTouch(e: MotionEvent)       // every touch event on the trackpad surface, untouched
    fun button(bit: Int, down: Boolean) // click bar: Hid.LEFT / Hid.RIGHT, press and release
    fun wheel(dyPx: Float)             // air-mode scroll strip drag, px since last call (down = positive)
    fun media(usage: Int)              // consumer key (Hid.PLAY_PAUSE, Hid.VOL_UP, Hid.BRIGHT_UP, …): press and release
    fun key(name: String)              // "esc" "tab" "←" "↑" "↓" "→" "⌫" "⏎"
    fun mod(name: String)              // toggle a sticky modifier
    fun typed(text: String)            // characters added in the text field
    fun erased(count: Int)             // characters removed from the text field
}

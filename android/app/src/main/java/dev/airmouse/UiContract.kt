package dev.airmouse

import android.view.MotionEvent

/**
 * Contract between the app logic (MainActivity) and the screens (Ui).
 * Design source: docs/design/AirMouseScreen.dc.html + modernist-tokens.css.
 * MainActivity owns all state and Bluetooth; Ui only draws [UiState] and reports [UiActions].
 */
/** Top-row button groups, in row order. Volume and brightness are − / + pairs. */
/** Computer keyboard layouts AirMouse can type for (Settings > Computer keyboard layout). */
val LAYOUT_NAMES = linkedMapOf("us" to "US", "uk" to "UK", "de" to "German")
val MEDIA_GROUPS_ALL = linkedSetOf("prev", "play", "next", "mute", "vol", "bright")

enum class Screen { ONBOARD, PERM, BT_OFF, UNSUPPORTED, PAIR, COMPUTERS, PAD, AIR, KEYS, REMOTE, SETTINGS, HELP }

data class Computer(
    val address: String,
    val name: String,
    val os: String,          // "macOS" | "Windows" | "Linux"
    val status: String,      // "Last used · connects automatically" | "Paired" | "Connecting…" | the failure hint
    val connecting: Boolean,
    val failed: Boolean = false, // the last attempt from this list did not connect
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
    val airPct: Int = 50,
    val padPct: Int = 50,
    val natural: Boolean = true,        // scroll direction
    val haptics: Boolean = true,
    val debug: Boolean = false,         // finger count + last gesture overlay on the pad
    val clutch: Boolean = false,        // Air mode: pointer moves only while a thumb rests on the air panel
    val strip: String = "tap",          // scroll strip on Trackpad + Air: "right" | "left" | "tap" (wheel button between Left and Right shows it) | "off"
    val stripOpen: Boolean = false,     // "tap" mode: strip currently shown
    val shortcuts: Boolean = true,      // Keyboard tab: undo / cut / copy / paste / select all / find row
    val keepAwake: Boolean = true,      // keep the phone screen on while a computer is connected
    val mediaKeys: Set<String> = MEDIA_GROUPS_ALL, // top-row buttons shown: "prev" "play" "next" "mute" "vol" "bright"
    // Settings switches for the optional features (MainActivity.FLAGS holds the defaults)
    val clipButton: Boolean = true,     // Keyboard tab: type the phone's clipboard
    val remoteTab: Boolean = true,      // Remote tab: slides clicker + media remote
    val perComputer: Boolean = true,    // speeds, scroll, strip and top row remembered per computer
    val bgReconnect: Boolean = true,    // keep retrying in the background after the computer drops
    val tapClick: Boolean = true,       // trackpad taps click
    val leftHanded: Boolean = false,    // LEFT / RIGHT buttons and the scroll strip mirrored
    val scrollSpeed: String = "normal", // "slow" | "normal" | "fast", per computer
    val haptic: String = "light",       // "off" | "light" | "strong"; haptics = haptic != "off"
    val startScreen: String = "last",   // "last" | "pad" | "air" | "keys" | "remote"
    val layout: String = "us",          // computer's keyboard layout: "us" | "uk" | "de", per computer
    val theme: String = "system",       // "system" | "light" | "dark"
    val fullScreen: Boolean = false,    // Trackpad + Air hide the system bars. Off: the home swipe stays the phone's, never a click
    val remoteMode: String = "slides",  // Remote tab: "slides" | "media"
    val timer: String = "",             // Remote slides: talk time shown ("12:34", "+00:42" overtime), "" = not started
    val talkMinutes: Int = 0,           // talk timer length: 0 = count up, else countdown minutes
    val overtime: Boolean = false,      // countdown passed zero
    val timerPaused: Boolean = false,   // talk timer paused (tap resumes)
    val pointing: Boolean = false,      // Remote slides: Point held, gyro moves the pointer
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
    fun setStrip(mode: String)         // "right" | "left" | "tap" | "off"
    fun toggleStrip()                  // "tap" mode: show / hide the strip
    fun setShortcuts(v: Boolean)
    fun setKeepAwake(v: Boolean)
    fun toggleMediaKey(group: String)  // show / hide a top-row button group
    fun setFlag(key: String, v: Boolean) // "clipButton" | "remoteTab" | "perComputer" | "bgReconnect" | "fullScreen" | "tapClick" | "leftHanded"
    fun setOption(key: String, value: String) // "scrollSpeed" | "haptic" | "startScreen" | "layout" | "theme"
    fun typeClipboard()                // type the phone's clipboard on the computer (US layout characters)
    fun setRemoteMode(mode: String)    // "slides" | "media"
    fun slide(cmd: String)             // "next" | "prev" | "black"; next also starts the talk timer
    fun timerTap()                     // talk timer: start, pause, resume
    fun timerStop()                    // talk timer: stop and reset (hold)
    fun setTalkMinutes(m: Int)         // 0 = count up, else countdown length
    fun point(down: Boolean)           // Remote slides: hold to move the pointer with the gyro
    fun shortcut(name: String)         // "undo" "cut" "copy" "paste" "all" "find": ⌘ on macOS, Ctrl elsewhere
    fun airTouch(e: MotionEvent)       // every touch on the air panel: taps click, hold drags, thumb = clutch
    fun setSpeed(which: String, pct: Int) // which = "air" | "pad", pct 0..100 (50 = default)
    fun tool(which: String)            // tab row: "pad" | "air" | "keys"
    fun padTouch(e: MotionEvent)       // every touch event on the trackpad surface, untouched
    fun button(bit: Int, down: Boolean) // click bar: Hid.LEFT / Hid.RIGHT, press and release
    fun wheel(dyPx: Float)             // scroll strip drag, px since last call (down = positive)
    fun media(usage: Int)              // consumer key (Hid.PLAY_PAUSE, Hid.VOL_UP, Hid.BRIGHT_UP, …): press and release
    fun key(name: String)              // "esc" "tab" "←" "↑" "↓" "→" "⌫" "⏎"
    fun mod(name: String)              // toggle a sticky modifier
    fun typed(text: String)            // characters added in the text field
    fun erased(count: Int)             // characters removed from the text field
}

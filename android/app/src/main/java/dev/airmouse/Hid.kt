package dev.airmouse

/**
 * The entire "protocol": a standard HID mouse (USB HID 1.11 + HID Usage Tables).
 * Every desktop OS ships a driver for this, so there is no receiver app.
 */
object Hid {
    const val REPORT_ID = 1
    const val KEYS_ID = 2
    const val BATTERY_ID = 3
    const val CONSUMER_ID = 4

    // Consumer page usages (HID Usage Tables, page 0x0C).
    const val PREV = 0xB6; const val PLAY_PAUSE = 0xCD; const val NEXT = 0xB5
    const val MUTE = 0xE2; const val VOL_DOWN = 0xEA; const val VOL_UP = 0xE9
    const val BRIGHT_DOWN = 0x70; const val BRIGHT_UP = 0x6F

    /** 2-byte consumer report: the pressed usage, or 0 for released. */
    fun consumer(usage: Int) = byteArrayOf(usage.toByte(), (usage shr 8).toByte())

    fun battery(pct: Int) = byteArrayOf(pct.coerceIn(0, 100).toByte())

    // Modifier bits and key usages (HID Usage Tables, Keyboard page 0x07).
    const val CTRL = 0x01; const val ALT = 0x04; const val GUI = 0x08 // GUI = Cmd / Win / Super
    const val KEY_D = 0x07; const val KEY_TAB = 0x2B; const val KEY_MINUS = 0x2D; const val KEY_EQUAL = 0x2E
    const val KEY_RIGHT = 0x4F; const val KEY_LEFT = 0x50; const val KEY_DOWN = 0x51; const val KEY_UP = 0x52

    const val SHIFT = 0x02
    const val KEY_ENTER = 0x28; const val KEY_ESC = 0x29; const val KEY_BACKSPACE = 0x2A

    private const val SYMBOLS = "-=[]\\;'`,./" // usages 0x2D..0x38 minus 0x32 (non-US #)
    private const val SHIFTED = "_+{}|:\"~<>?"
    private val SYMBOL_KEYS = intArrayOf(0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38)

    const val RALT = 0x40 // AltGr on Windows/Linux layouts

    /**
     * (modifiers, key) that types [c] with the computer's [layout] ("us" | "uk" | "de") set to it,
     * or null if it has no key. Mac layouts reach a few symbols through Option instead of AltGr.
     */
    fun keyFor(c: Char, layout: String = "us", os: String = "macOS"): Pair<Int, Int>? = when (layout) {
        "uk" -> if (os == "macOS") UK_MAC[c] ?: us(c) else UK_WIN[c] ?: us(c)
        "de" -> de(c, os == "macOS")
        else -> us(c)
    }

    // Only the keys that differ from US; everything else falls through to us().
    private val UK_MAC = mapOf('@' to (SHIFT to 0x1F), '£' to (SHIFT to 0x20), '#' to (ALT to 0x20))
    private val UK_WIN = mapOf(
        '"' to (SHIFT to 0x1F), '@' to (SHIFT to 0x34), '£' to (SHIFT to 0x20), '#' to (0 to 0x32),
        '~' to (SHIFT to 0x32), '\\' to (0 to 0x64), '|' to (SHIFT to 0x64), '¬' to (SHIFT to 0x35), '€' to (RALT to 0x21),
    )
    private val DE = mapOf(
        '!' to (SHIFT to 0x1E), '"' to (SHIFT to 0x1F), '§' to (SHIFT to 0x20), '$' to (SHIFT to 0x21),
        '%' to (SHIFT to 0x22), '&' to (SHIFT to 0x23), '/' to (SHIFT to 0x24), '(' to (SHIFT to 0x25),
        ')' to (SHIFT to 0x26), '=' to (SHIFT to 0x27), 'ß' to (0 to 0x2D), '?' to (SHIFT to 0x2D),
        '+' to (0 to 0x30), '*' to (SHIFT to 0x30), '#' to (0 to 0x32), '\'' to (SHIFT to 0x32),
        'ü' to (0 to 0x2F), 'Ü' to (SHIFT to 0x2F), 'ö' to (0 to 0x33), 'Ö' to (SHIFT to 0x33),
        'ä' to (0 to 0x34), 'Ä' to (SHIFT to 0x34), ',' to (0 to 0x36), ';' to (SHIFT to 0x36),
        '.' to (0 to 0x37), ':' to (SHIFT to 0x37), '-' to (0 to 0x38), '_' to (SHIFT to 0x38),
        '<' to (0 to 0x64), '>' to (SHIFT to 0x64), '°' to (SHIFT to 0x35),
    )
    private val DE_WIN = mapOf(
        '@' to (RALT to 0x14), '€' to (RALT to 0x08), '{' to (RALT to 0x24), '[' to (RALT to 0x25),
        ']' to (RALT to 0x26), '}' to (RALT to 0x27), '\\' to (RALT to 0x2D), '~' to (RALT to 0x30), '|' to (RALT to 0x64),
    )
    private val DE_MAC = mapOf(
        '@' to (ALT to 0x0F), '€' to (ALT to 0x08), '[' to (ALT to 0x22), ']' to (ALT to 0x23),
        '|' to (ALT to 0x24), '{' to (ALT to 0x25), '}' to (ALT to 0x26), '\\' to ((SHIFT or ALT) to 0x24),
    )

    // German QWERTZ: Y and Z trade places; symbols live elsewhere (dead keys like ^ ´ ` are left out).
    private fun de(c: Char, mac: Boolean): Pair<Int, Int>? = when (c) {
        'y' -> 0 to 0x1D; 'z' -> 0 to 0x1C; 'Y' -> SHIFT to 0x1D; 'Z' -> SHIFT to 0x1C
        in 'a'..'z', in 'A'..'Z', in '0'..'9', ' ', '\n', '\t' -> us(c)
        else -> DE[c] ?: (if (mac) DE_MAC[c] else DE_WIN[c])
    }

    /** US-layout (modifiers, key) for a typed character, or null if it has no key. */
    private fun us(c: Char): Pair<Int, Int>? = when (c) {
        in 'a'..'z' -> 0 to 0x04 + (c - 'a')
        in 'A'..'Z' -> SHIFT to 0x04 + (c - 'A')
        in '1'..'9' -> 0 to 0x1E + (c - '1')
        '0' -> 0 to 0x27
        '\n' -> 0 to KEY_ENTER
        '\t' -> 0 to KEY_TAB
        ' ' -> 0 to 0x2C
        else -> "!@#$%^&*()".indexOf(c).takeIf { it >= 0 }?.let { SHIFT to 0x1E + it }
            ?: SYMBOLS.indexOf(c).takeIf { it >= 0 }?.let { 0 to SYMBOL_KEYS[it] }
            ?: SHIFTED.indexOf(c).takeIf { it >= 0 }?.let { SHIFT to SYMBOL_KEYS[it] }
    }

    /** 8-byte keyboard report body: modifiers, reserved, up to 6 keys. key 0 = none. */
    fun keys(mods: Int, key: Int = 0) = byteArrayOf(mods.toByte(), 0, key.toByte(), 0, 0, 0, 0, 0)

    val DESCRIPTOR = byteArrayOf(
        0x05, 0x01,                   // Usage Page (Generic Desktop)
        0x09, 0x02,                   // Usage (Mouse)
        0xA1.toByte(), 0x01,          // Collection (Application)
        0x85.toByte(), REPORT_ID.toByte(), //   Report ID
        0x09, 0x01,                   //   Usage (Pointer)
        0xA1.toByte(), 0x00,          //   Collection (Physical)
        0x05, 0x09,                   //     Usage Page (Button)
        0x19, 0x01, 0x29, 0x03,       //     Usage Min 1, Max 3
        0x15, 0x00, 0x25, 0x01,       //     Logical Min 0, Max 1
        0x95.toByte(), 0x03, 0x75, 0x01, // Report Count 3, Size 1
        0x81.toByte(), 0x02,          //     Input (Data,Var,Abs)
        0x95.toByte(), 0x01, 0x75, 0x05, // Count 1, Size 5 (padding)
        0x81.toByte(), 0x03,          //     Input (Const)
        0x05, 0x01,                   //     Usage Page (Generic Desktop)
        0x09, 0x30, 0x09, 0x31,       //     Usage X, Y
        0x16, 0x01, 0x80.toByte(),    //     Logical Min -32767
        0x26, 0xFF.toByte(), 0x7F,    //     Logical Max 32767
        0x75, 0x10, 0x95.toByte(), 0x02, // Size 16, Count 2
        0x81.toByte(), 0x06,          //     Input (Data,Var,Rel)
        0x09, 0x38,                   //     Usage (Wheel)
        0x15, 0x81.toByte(), 0x25, 0x7F, //  Logical -127..127
        0x75, 0x08, 0x95.toByte(), 0x01,
        0x81.toByte(), 0x06,          //     Input (Data,Var,Rel)
        0x05, 0x0C,                   //     Usage Page (Consumer)
        0x0A, 0x38, 0x02,             //     Usage (AC Pan) = horizontal scroll
        0x15, 0x81.toByte(), 0x25, 0x7F,
        0x75, 0x08, 0x95.toByte(), 0x01,
        0x81.toByte(), 0x06,          //     Input (Data,Var,Rel)
        0xC0.toByte(),                //   End Collection
        // Phone battery, inside the mouse collection like real mice report it (Linux shows it).
        0x85.toByte(), BATTERY_ID.toByte(), // Report ID
        0x05, 0x06,                   //   Usage Page (Generic Device Controls)
        0x09, 0x20,                   //   Usage (Battery Strength)
        0x15, 0x00, 0x25, 0x64,       //   Logical 0..100 (%)
        0x75, 0x08, 0x95.toByte(), 0x01,
        0x81.toByte(), 0x02,          //   Input (Data,Var,Abs)
        0xC0.toByte(),                // End Collection

        // Keyboard, only used to send OS gesture shortcuts (Spaces, Mission Control, zoom).
        0x05, 0x01, 0x09, 0x06,       // Usage Page (Generic Desktop), Usage (Keyboard)
        0xA1.toByte(), 0x01,          // Collection (Application)
        0x85.toByte(), KEYS_ID.toByte(), // Report ID
        0x05, 0x07,                   //   Usage Page (Keyboard)
        0x19, 0xE0.toByte(), 0x29, 0xE7.toByte(), // Usage LeftCtrl..RightGUI
        0x15, 0x00, 0x25, 0x01,
        0x75, 0x01, 0x95.toByte(), 0x08,
        0x81.toByte(), 0x02,          //   Input (Data,Var,Abs): modifier bits
        0x95.toByte(), 0x01, 0x75, 0x08,
        0x81.toByte(), 0x03,          //   Input (Const): reserved byte
        0x95.toByte(), 0x06, 0x75, 0x08,
        0x15, 0x00, 0x25, 0x65,
        0x19, 0x00, 0x29, 0x65,
        0x81.toByte(), 0x00,          //   Input (Data,Array): 6 key slots
        0xC0.toByte(),                // End Collection

        // Consumer control: media, volume and brightness keys (one 16-bit usage at a time).
        0x05, 0x0C, 0x09, 0x01,       // Usage Page (Consumer), Usage (Consumer Control)
        0xA1.toByte(), 0x01,          // Collection (Application)
        0x85.toByte(), CONSUMER_ID.toByte(), // Report ID
        0x15, 0x00, 0x26, 0xFF.toByte(), 0x03, // Logical 0..0x3FF
        0x19, 0x00, 0x2A, 0xFF.toByte(), 0x03, // Usage 0..0x3FF
        0x75, 0x10, 0x95.toByte(), 0x01, // 16 bits x 1
        0x81.toByte(), 0x00,          //   Input (Data,Array)
        0xC0.toByte(),                // End Collection
    )

    const val LEFT = 1
    const val RIGHT = 2
    const val MIDDLE = 4

    /** 7-byte input report body (Android's sendReport prepends the report ID). */
    fun report(buttons: Int, dx: Int, dy: Int, wheel: Int = 0, pan: Int = 0): ByteArray {
        val x = dx.coerceIn(-32767, 32767)
        val y = dy.coerceIn(-32767, 32767)
        return byteArrayOf(
            (buttons and 0x07).toByte(),
            x.toByte(), (x shr 8).toByte(),
            y.toByte(), (y shr 8).toByte(),
            wheel.coerceIn(-127, 127).toByte(),
            pan.coerceIn(-127, 127).toByte(),
        )
    }
}

/** Keys to send so the computer's text changes from `old` to `new`. */
data class KeyPlan(val arrows: Int, val erase: Int, val type: String) // arrows: + right, - left

/**
 * Plans one text-field edit for the computer. `cursor` is where the computer's caret sits in `old`;
 * `newSel` is the field's caret after the edit. Bounding the shared prefix by both carets places the
 * edit where it really happened, even inside runs of repeated letters ("hel|lo" + "l").
 * Returns the plan and the computer's caret afterwards.
 */
fun planEdit(old: String, new: String, cursor: Int, newSel: Int): Pair<KeyPlan, Int> {
    val pre = minOf(old.commonPrefixWith(new).length, cursor, newSel).coerceAtLeast(0)
    var suf = 0
    while (suf < old.length - pre && suf < new.length - pre && old[old.length - 1 - suf] == new[new.length - 1 - suf]) suf++
    val end = old.length - suf
    val inserted = new.substring(pre, new.length - suf)
    return KeyPlan(end - cursor, end - pre, inserted) to pre + inserted.length
}


# Development

Build, test, verification and internals for AirMouse. User-facing docs live in [README.md](../README.md).

## Build

You need JDK 17+ and the Android SDK with platform 36 (Android Studio installs both). Put the SDK path in `android/local.properties`, for example:

```
sdk.dir=/Users/you/Library/Android/sdk
```

```sh
cd android
./gradlew test              # JVM unit tests (HID descriptor, motion, gestures, text sync)
./gradlew assembleRelease   # app/build/outputs/apk/release/AirMouse-*-release.apk
adb install -r app/build/outputs/apk/release/AirMouse-*-release.apk
```

A release keystore goes in `android/keystore.properties` (git-ignored). Without it, `assembleRelease` falls back to the debug key, so the APK is still installable.

## How it works

- [Hid.kt](android/app/src/main/java/dev/airmouse/Hid.kt) defines the report format every OS parses: 3 buttons, 16-bit relative X/Y, a wheel and AC Pan (horizontal scroll).
- [Motion.kt](android/app/src/main/java/dev/airmouse/Motion.kt) turns sensor and finger input into cursor movement:
  - Yaw is measured around gravity (`TYPE_GRAVITY`), so pointing feels the same whether the phone is held flat or upright.
  - A [1€ filter](https://doi.org/10.1145/2207676.2207682) (Casiez et al., CHI 2012) removes jitter while the phone is still and keeps lag low during fast moves.
  - Sub-count accumulators make sure slow motion is never rounded away.
- The gyroscope runs at 100 Hz, and only while the app is connected, in air mode and in the foreground.

Calibration settings: `AirPointer(gain, minCutoff, beta)` and `TrackpadPointer(gain, accel)`. Every gyroscope differs a little, so adjust them for your phone.

## Verification

These checks use external tools rather than this project's own code. Record results in the table at the end of this section.

1. **Unit tests**: `./gradlew test`.
2. **The OS accepts the device as a mouse:**
   - Linux: `sudo btmon` during pairing should show the SDP HID record. `sudo evtest` lists the "AirMouse" device and prints `REL_X`/`REL_Y` events when you move it. (`sudo` is needed for raw HCI and input access.)
   - macOS: System Settings → Bluetooth shows AirMouse with a mouse icon. `ioreg -rc IOHIDDevice | rg -i airmouse` lists the device.
   - Windows: Device Manager → Mice and other pointing devices → "HID-compliant mouse".
   - Descriptor check (any OS): install `hid-tools` in a venv (`python -m venv .venv && .venv/bin/pip install hid-tools`), then decode the bytes from `Hid.DESCRIPTOR` with `hid-decode`.
3. **Pointing quality**: open [tools/fitts.html](tools/fitts.html) in a desktop browser. Run it once with AirMouse and once with the laptop trackpad, then compare throughput in bits/s (ISO 9241-411).

### Full macOS run

`tools/e2e_mac.sh` injects every trackpad gesture on the phone and checks what macOS receives with a listen-only event tap (`tools/maclog.py`). Clicks land in a fresh TextEdit window and the run aborts if another app comes to the front.

### Multi-finger injection

Run the first command once, then the second for each gesture. Gesture names are listed in `inject/src/androidTest/java/dev/airmouse/inject/InjectTest.kt`.

```sh
./gradlew :inject:installDebug :inject:installDebugAndroidTest
adb shell am instrument -w -e gesture swipe3_up dev.airmouse.inject.test/androidx.test.runner.AndroidJUnitRunner
```

`adb input` can only send one finger, and SELinux blocks writing to `/dev/input` on Samsung phones. The `:inject` module instead injects real multi-pointer touches through `UiAutomation`, and instruments itself so the AirMouse process keeps running.

### Verification results

| OS | Pairs | Recognised as mouse | Cursor + clicks | Scroll | Reconnects | Fitts TP (bits/s) |
|---|---|---|---|---|---|---|
| macOS 27, MacBook Air (Apple N1), S24 Ultra / Android 17 | yes | yes, mouse + keyboard (`ioreg` usages 2 and 6) | yes: `tools/e2e_mac.sh` 14/14 (move, tap, double tap, tap-drag, right/middle click, pinch, 4 three-finger swipes) + typing, backspace, sticky Shift, edge swipe without Back; air mode: untested (needs a hand) | yes, natural/traditional flips sign, momentum | yes | |
| Windows | yes | yes | yes (hand-tested by the owner: "working fine") | not recorded | not recorded | |
| Linux (BlueZ) | untested | untested | untested | untested | untested | |

## Windows and Linux notes

- **Linux (BlueZ):** pair from Settings → Bluetooth, then mark the phone trusted so it can reconnect by itself: `bluetoothctl devices` to find its address, then `bluetoothctl trust <address>`. BlueZ refuses HID connections from devices that aren't paired (`ClassicBondedOnly=true` in `/etc/bluetooth/input.conf`).
- **Windows:** pair from Settings → Bluetooth & devices → Add device → Bluetooth. Hand-tested working. If reconnecting ever fails, remove the device in Windows and pair again.

## Known limits

- Requires Android 9+. Some phone makers ship Bluetooth stacks with HID Device mode turned off; on those phones the app says so and stops. Samsung One UI includes it.
- If the computer already paired with the phone as a phone (for audio or tethering), it may keep that profile. Remove the pairing on both sides and pair again from the app.
- Android's HID service unregisters any app less important than "visible" (`HidDeviceService`: `importance > IMPORTANCE_VISIBLE`). While a computer is connected, `KeepAlive` runs a `connectedDevice` foreground service, which ranks above that cutoff, so the link survives app switches and screen-off. It stops when the activity is destroyed, the registration ends, or the user taps Disconnect in its notification.
- Typing uses the US layout. Characters outside it (é, emoji) are not sent.
- Android can't end discoverable mode early, so **Stop pairing** only leaves the screen; the phone stays visible until the timer runs out.
- Phone battery is reported as a standard HID battery report. Linux shows it; whether macOS and Windows display it for a Classic Bluetooth device is untested. Adding it changed the device description, so computers paired before this version must forget the phone and pair again once.

## Linux kernel check

`tools/linux_uhid_test.py` creates the phone's exact HID device through Linux's `uhid` on the Bluetooth bus, sends mouse, scroll, keyboard, media, brightness and battery reports, and reads what the kernel produces (evdev + `/sys/class/power_supply`). Last run, Linux 6.8 (Ubuntu 24.04, `hid_generic`): every expected event and the battery level came through.


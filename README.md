# AirMouse

Turns an Android phone into a Bluetooth mouse, trackpad and keyboard: wave the phone (gyroscope), use the screen as a trackpad, or type.

The phone registers as a **standard Bluetooth HID mouse** through Android's `BluetoothHidDevice` API (Android 9+). macOS, Windows and Linux already include drivers for this, so the computer needs no app, no Accessibility permission and no kernel driver. Nothing is installed on the computer, and the app never uses the network.

## Install

1. Build the APK (see below) or download it from Releases, then install it on the phone.
2. Open AirMouse and tap **Allow Bluetooth access**.
3. Tap **Pair a new computer**, pick the computer's OS, then on the computer open Bluetooth settings and connect to the phone's name shown on screen.
4. From then on the app reconnects to the last computer by itself, retrying every 3 s while it is open. Other paired computers are listed under **Computers**.
5. Use the tabs: **Trackpad**, **Air mouse**, **Keyboard**. Every tab has a media row on top: previous, play/pause, next, mute, volume −/+, brightness −/+ (standard consumer keys, understood by macOS, Windows and Linux; brightness works on built-in laptop screens).

| Mode | Gesture | Result |
|---|---|---|
| Air | point the top edge at the screen and turn | cursor moves |
| Air | LEFT / RIGHT buttons | click (the cursor holds still for 150 ms around each press) |
| Air | drag the strip on the right edge | scroll |
| Air | Hold to move on (Settings) | pointer moves only while your thumb rests on the panel; lift to re-aim |
| Keyboard | type in the field | each key is sent as you type (US layout); esc, tab, arrows, ⌫, ⏎ keys |
| Keyboard | tap Shift / Ctrl / Opt (Alt) / Cmd (Win, Super), then a key | modifier applies to the next key only |
| Trackpad | one finger drag / tap / double tap | move / click / double click |
| Trackpad | tap, then touch again and drag | drag (button held) |
| Trackpad | two finger drag (flick for momentum) / tap | scroll / right click |
| Trackpad | three finger tap | middle click |
| Trackpad | pinch | zoom (Cmd +/- on macOS, Ctrl +/- elsewhere) |
| Trackpad | three finger swipe left/right | next/previous Space (Windows: virtual desktop, GNOME: workspace) |
| Trackpad | three finger swipe up / down | Mission Control / App Exposé (Windows: Task View / desktop, GNOME: overview) |

The phone appears as a standard mouse plus keyboard. Operating systems accept multitouch gestures only from their own trackpad drivers, so pinch and swipes are sent as each OS's keyboard shortcut:

| Gesture | macOS | Windows 11 | Linux (GNOME / Ubuntu) |
|---|---|---|---|
| 3 fingers ← / → | Ctrl+→ / Ctrl+← | Ctrl+Win+→ / ← | Ctrl+Alt+→ / ← |
| 3 fingers ↑ | Ctrl+↑ (Mission Control) | Win+Tab | Super |
| 3 fingers ↓ | Ctrl+↓ (App Exposé) | Win+D | Super+D (Ubuntu) |
| Pinch | Cmd + / − | Ctrl + / − | Ctrl + / − |

Pick the OS under **Settings → Shortcuts for**; it is remembered per computer. KDE Plasma has no matching defaults, so bind these keys there yourself.

Settings also has air and pad speed (air starts at maximum), natural or traditional scrolling, haptic ticks (plus two long pulses when the computer is lost and one short when it is back), Hold to move, and a touch debug overlay. The app follows the system light/dark theme; dark is true black.

Also:
- **Quick Settings tile:** add "AirMouse" to the notification-shade tiles; one tap opens it in Air mode.
- **Landscape:** the trackpad and Keys screens rotate with the phone (Air mode stays portrait, since you point with the top edge). Pointer speed adapts to the pad's size, so the small Keys pad and the wide landscape pad still cross the whole screen.
- **Gesture confirmation:** a firm haptic when a swipe or pinch shortcut is sent, so you know it registered without looking.
- **Phone battery on the computer:** the phone reports its battery level as a standard HID battery report. Linux shows it; whether macOS and Windows display it for a Classic Bluetooth device is untested. Adding it changed the device description, so computers paired before this version must forget the phone and pair again once.

## Build

You need JDK 17+ and the Android SDK with platform 36 (Android Studio installs both). The SDK path goes in `android/local.properties`, for example `sdk.dir=/Users/you/Library/Android/sdk`.

```sh
cd android
./gradlew test              # JVM unit tests for the HID descriptor and the motion math
./gradlew assembleRelease   # app/build/outputs/apk/release/app-release.apk (signed with the debug key)
adb install -r app/build/outputs/apk/release/app-release.apk
```

## How it works

- [Hid.kt](android/app/src/main/java/dev/airmouse/Hid.kt) defines the report format that every OS parses: 3 buttons, 16-bit relative X/Y, a wheel and AC Pan (horizontal scroll).
- [Motion.kt](android/app/src/main/java/dev/airmouse/Motion.kt) turns sensor and finger input into cursor movement:
  - Yaw is measured around gravity (`TYPE_GRAVITY`), so pointing feels the same whether the phone is held flat or upright.
  - A 1€ filter (Casiez et al., CHI 2012) removes jitter while the phone is still and keeps lag low during fast moves.
  - Sub-count accumulators make sure slow motion is never rounded away.
- The gyroscope runs at 100 Hz, and only while the app is connected, in air mode and in the foreground.

The calibration settings are `AirPointer(gain, minCutoff, beta)` and `TrackpadPointer(gain, accel)`. Every gyroscope differs a little, so adjust them for your phone.

## Verification

These checks use external tools rather than this project's own code. Record the results in the table.

1. **Unit tests**: run `./gradlew test`.
2. **The OS accepts the device as a mouse:**
   - Linux: `sudo btmon` during pairing should show the SDP HID record. `sudo evtest` should list the "AirMouse" device and print `REL_X`/`REL_Y` events when you move it. `sudo` is needed for raw HCI and input access.
   - macOS: System Settings → Bluetooth shows AirMouse with a mouse icon. `ioreg -rc IOHIDDevice | rg -i airmouse` lists the device.
   - Windows: Device Manager → Mice and other pointing devices → "HID-compliant mouse".
   - Descriptor check, any OS: install `hid-tools` in a venv (`python -m venv .venv && .venv/bin/pip install hid-tools`), then decode the bytes from `Hid.DESCRIPTOR` with `hid-decode`.
3. **Pointing quality**: open [tools/fitts.html](tools/fitts.html) in a desktop browser. Run it once with AirMouse and once with the laptop trackpad, then compare throughput in bits/s (ISO 9241-411).

### Full macOS run

`tools/e2e_mac.sh` injects every trackpad gesture on the phone and checks what macOS receives with a listen-only event tap (`tools/maclog.py`). Clicks land in a fresh TextEdit window and the run aborts if another app comes to the front.

### Multi-finger injection

Run the first command once, then the second for each gesture. Gesture names are listed in `inject/src/androidTest/java/dev/airmouse/inject/InjectTest.kt`.

```
./gradlew :inject:installDebug :inject:installDebugAndroidTest
adb shell am instrument -w -e gesture swipe3_up dev.airmouse.inject.test/androidx.test.runner.AndroidJUnitRunner
```

adb `input` can only send one finger, and SELinux blocks writing to `/dev/input` on Samsung phones. The `:inject` module instead injects real multi-pointer touches through `UiAutomation`, and it instruments itself so the AirMouse process keeps running.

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
- Android unregisters a Bluetooth HID app whenever it leaves the foreground, so the link drops while AirMouse is in the background; it re-registers and reconnects (well under a second on macOS) when you return. Keeping it alive with the screen off would need a foreground service.
- Typing uses the US layout. Characters outside it (é, emoji) are not sent.
- Android can't end discoverable mode early, so **Stop pairing** only leaves the screen; the phone stays visible until the timer runs out.

Copyright (C) 2026 AirMouse contributors. Free, no ads, no accounts: see [PRIVACY.md](PRIVACY.md). Contributions: [CONTRIBUTING.md](CONTRIBUTING.md).

License: GPL-3.0-or-later. AirMouse is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. See [LICENSE](LICENSE).

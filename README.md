<p align="center"><img src="docs/icon.svg" width="128" alt="AirMouse icon"></p>

# AirMouse: phone as air mouse, trackpad and keyboard

Turn your Android phone into a Bluetooth mouse, trackpad and keyboard — wave it (gyro air mouse), use the screen as a trackpad, or type. Works with macOS, Windows and Linux with **nothing installed on the computer**. Free, open source, no ads. Also known as gyro mouse, hover mouse, motion mouse, remote mouse, wireless trackpad, presentation remote or Bluetooth keyboard for PC.

[![License: GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)](LICENSE)
[![Release v1.0.8](https://img.shields.io/badge/release-v1.0.8-blue)](https://github.com/sagarchive/airmouse/releases/latest)
[![Android 9+](https://img.shields.io/badge/Android-9%2B-6ED18C?logo=android)](https://developer.android.com/about/versions/pie)

## Demo

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/img/demo.gif" width="180" alt="AirMouse demo: air mouse, trackpad, keyboard, computers, settings"></td>
    <td align="center"><img src="docs/img/air.png" width="180" alt="Air mouse screen"></td>
    <td align="center"><img src="docs/img/trackpad.png" width="180" alt="Trackpad screen"></td>
    <td align="center"><img src="docs/img/keyboard.png" width="180" alt="Keyboard screen"></td>
  </tr>
  <tr>
    <td align="center"><b>Demo</b></td>
    <td align="center"><b>Air mouse</b></td>
    <td align="center"><b>Trackpad</b></td>
    <td align="center"><b>Keyboard</b></td>
  </tr>
</table>
</div>

## Download

[![Download APK](https://img.shields.io/badge/download-APK-blue)](https://github.com/sagarchive/airmouse/releases/latest/download/AirMouse.apk)

**Direct download (always the latest version):** https://github.com/sagarchive/airmouse/releases/latest/download/AirMouse.apk

**Google Play (closed test):** join [testers-community](https://groups.google.com/g/testers-community), then [become a tester](https://play.google.com/apps/testing/dev.airmouse) and [install from Play](https://play.google.com/store/apps/details?id=dev.airmouse). Play and GitHub builds are signed differently, so uninstall one before installing the other.

Install the APK on your Android phone (Android 9+). AirMouse pairs over Bluetooth like a normal mouse — nothing installs on your computer and the app never uses the network.

Sideloading manually? `adb install -r app/build/outputs/apk/release/AirMouse-*-release.apk` (see [build instructions](docs/DEVELOPMENT.md#build)).

## Features

- **Air mouse** — wave the phone; the gyroscope moves the cursor (1€ jitter filter, sub-pixel accumulators for smooth slow moves)
- **Trackpad** — one finger move/click/drag, two fingers scroll & right-click, three fingers for spaces & Mission Control, pinch to zoom
- **Scroll strip** — right, left, shown on tap from a wheel button between Left and Right, or off; flicks keep coasting
- **Keyboard** — type with Shift / Ctrl / Alt / Cmd modifiers; arrows and Backspace repeat when held; Undo, Cut, Copy, Paste, Select all, Find row; **type the phone's clipboard** on the computer
- **Remote** — *Slides*: big Next, Previous, hold-to-point with the gyro, black screen, talk timer with countdown alerts, phone volume buttons as the clicker. *Media*: play/pause, hold-to-seek, tracks, volume
- **Top row** — choose which media, volume and brightness keys show; the phone's own volume buttons change the computer's volume
- **Stays connected** — switching apps or locking the phone keeps the link; reconnects by itself in the background after the computer sleeps
- **Per computer** — speeds, scroll and top row remembered for each paired computer
- **Quick Settings tile** — one tap opens Air mode from the notification shade
- **Everything optional** — each extra has a switch in Settings
- **No computer software** — standard Bluetooth HID mouse + keyboard; no Accessibility permission, no kernel driver, no computer-side app
- **Private** — no network, no accounts, no analytics; settings stay on your phone

## Quick start

1. **Install** the [latest APK](https://github.com/sagarchive/airmouse/releases/latest/download/AirMouse.apk) on your phone.
2. **Pair** — open AirMouse → Allow Bluetooth → **Pair a new computer** → pick your computer's OS.
3. **Connect** — on your computer, open Bluetooth settings and connect to your phone. From then on it reconnects by itself.

Then switch between **Trackpad**, **Air mouse** and **Keyboard** tabs.

## Compatibility

| Computer | Status | Notes |
|---|---|---|
| macOS | ✅ | Pairs from System Settings; reconnects automatically |
| Windows | ✅ | Pair via Settings → Bluetooth & devices → Add device |
| Linux | ✅ kernel-verified (Linux 6.8: mouse, scroll, keys, media, brightness, battery) · ⚠️ not yet tested on a real Bluetooth desktop | Pair, then trust the phone: `bluetoothctl trust <address>` |

Needs Android 9+. Some manufacturers disable Bluetooth HID Device mode — Samsung One UI includes it.

## FAQ / troubleshooting

**Phone isn't discovered or won't connect?**
Remove any old pairing of the same name (phone/audio profile) on both sides, then pair again from the app.

**Samsung phones: reconnect fails?**
One UI supports HID Device mode. Forget the device on both sides and pair again.

**Cursor only moves while the app is open?**
Android unregisters Bluetooth HID apps in the background; AirMouse re-registers and reconnects (well under a second on macOS) when you return.

**Special characters (é, emoji) not sent?**
Typing uses the US layout only.

**Does it stay connected when I switch apps or lock the phone?**
Yes. While a computer is connected, AirMouse shows a "connected" notification; tap **Disconnect** there to end the link.

## Contributing & license

AirMouse is feature-frozen at v1.0: bug fixes and device-compatibility reports come first — open an issue before starting a new feature. One change per PR, with a test when it touches logic. See [CONTRIBUTING.md](CONTRIBUTING.md).

Build, test and verification details live in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

License: GPL-3.0-or-later — see [LICENSE](LICENSE). Privacy: no network, no accounts, no tracking — see [PRIVACY.md](PRIVACY.md).

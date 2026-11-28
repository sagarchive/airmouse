# Contributing

AirMouse is feature-frozen at v1.0: bug fixes, reliability and device-compatibility reports come first. Open an issue before starting a new feature.

## Build and test
```sh
cd android
./gradlew test            # unit tests (HID descriptor, motion, gestures, text sync)
./gradlew assembleRelease # APK in app/build/outputs/apk/release/
```
macOS end-to-end gesture check: see "Verification" in the README (`tools/e2e_mac.sh`).

## Pull requests
- One change per PR, with a test when it touches logic.
- Say which phone, Android version and computer OS you tested on.
- Changing `Hid.DESCRIPTOR` forces every user to re-pair; explain why it is worth it.
- By contributing you agree your work is licensed under GPL-3.0-or-later.

#!/usr/bin/env bash
# End-to-end test, phone → Bluetooth → macOS, with what the Mac receives as the oracle.
# Needs: phone on USB (adb), AirMouse connected to this Mac on the Trackpad tab,
# a venv with pyobjc-framework-Quartz (see tools/maclog.py), and the :inject module installed:
#   (cd android && ./gradlew :inject:installDebug :inject:installDebugAndroidTest)
# Clicks land in a fresh TextEdit window; the run aborts if any other app comes to the front.
# Don't type on the Mac while it runs: the logger sees key events during each gesture window.
set -euo pipefail
PY=${PY:-.venv/bin/python}
LOG=$(mktemp -d)/ev.jsonl
pass=0; fail=0

front() { osascript -e 'tell application "System Events" to get name of first process whose frontmost is true'; }
guard() { [ "$(front)" = "TextEdit" ] || { echo "ABORT: front app is $(front), not TextEdit"; exit 1; }; }
center() {  # park the cursor in the middle of the TextEdit window
  osascript -l JavaScript -e 'const b=Application("TextEdit").windows[0].bounds(); ObjC.import("CoreGraphics"); $.CGWarpMouseCursorPosition({x:b.x+b.width/2, y:b.y+b.height/2}); ""' >/dev/null
}
inject() { adb shell am instrument -w -e gesture "$1" dev.airmouse.inject.test/androidx.test.runner.AndroidJUnitRunner >/dev/null; }

# check NAME GESTURE JQ_EXPR — run a gesture, record 1.2 s of Mac events, expect the jq expression true.
check() {
  guard; center
  "$PY" tools/maclog.py > "$LOG" 2>/dev/null & local pid=$!
  sleep 0.4; inject "$2"; sleep 1.2
  kill $pid 2>/dev/null; wait $pid 2>/dev/null || true
  local summary; summary=$(jq -sc '[.[] | .e] | group_by(.) | map({(.[0]): length}) | add // {}' "$LOG")
  if jq -se "$3" "$LOG" >/dev/null; then echo "PASS $1  $summary"; pass=$((pass+1))
  else echo "FAIL $1  $summary"; fail=$((fail+1)); fi
  rm -f "$LOG"
}
key() { echo "map(select(.e==\"key\" and .code==$1 and (.mods|index(\"$2\")))) | length > 0"; }

osascript -e 'tell application "TextEdit" to activate' -e 'tell application "TextEdit" to make new document' >/dev/null
sleep 1

check "one finger moves"      move_right  '(map(select(.e=="move")) | length > 5) and (map(select(.e=="move") | .x) | last - first > 50)'
check "tap = left click"      tap1        'map(select(.e=="down1")) | length == 1'
check "double tap"            doubletap   'map(select(.e=="down1")) | length == 2'
check "tap-and-drag"          tapdrag     '(map(select(.e=="drag")) | length > 0) and (map(select(.e=="up1")) | length >= 1)'
check "two-finger tap = right" tap2       'map(select(.e=="down2")) | length == 1'
osascript -e 'tell application "System Events" to key code 53' # close the context menu (Esc)
check "three-finger tap = middle" tap3    'map(select(.e=="down3")) | length == 1'
check "two-finger scroll"     scroll_up   'map(select(.e=="scroll")) | length > 0'
check "fling keeps gliding"   fling_up    'map(select(.e=="scroll")) | length > 5'
check "pinch out = Cmd+="     pinch_out   "$(key 24 cmd)"
check "pinch in = Cmd+-"      pinch_in    "$(key 27 cmd)"
check "3 up = Ctrl+Up"        swipe3_up   "$(key 126 ctrl)";   inject swipe3_up;   sleep 1  # close Mission Control
check "3 down = Ctrl+Down"    swipe3_down "$(key 125 ctrl)";   inject swipe3_down; sleep 1  # close App Exposé
check "3 left = Ctrl+Right"   swipe3_left "$(key 124 ctrl)";   inject swipe3_right; sleep 1  # back to this Space
check "3 right = Ctrl+Left"   swipe3_right "$(key 123 ctrl)";  inject swipe3_left;  sleep 1  # and back again

echo "passed $pass, failed $fail"
[ $fail -eq 0 ]

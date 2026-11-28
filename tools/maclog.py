#!/usr/bin/env python3
"""Log what macOS actually receives (mouse, buttons, scroll, keys) as JSON lines.

Listen-only Quartz event tap, so it never alters input. Keyboard events need
Input Monitoring permission for the terminal running this; mouse events do not.

  python3 -m venv .venv && .venv/bin/pip install pyobjc-framework-Quartz
  .venv/bin/python tools/maclog.py > events.jsonl
"""
import json, sys, time
import Quartz as Q

KINDS = {
    Q.kCGEventMouseMoved: "move", Q.kCGEventLeftMouseDragged: "drag",
    Q.kCGEventLeftMouseDown: "down1", Q.kCGEventLeftMouseUp: "up1",
    Q.kCGEventRightMouseDown: "down2", Q.kCGEventRightMouseUp: "up2",
    Q.kCGEventOtherMouseDown: "down3", Q.kCGEventOtherMouseUp: "up3",
    Q.kCGEventScrollWheel: "scroll", Q.kCGEventKeyDown: "key", Q.kCGEventFlagsChanged: "flags",
}
MODS = {"ctrl": Q.kCGEventFlagMaskControl, "shift": Q.kCGEventFlagMaskShift,
        "alt": Q.kCGEventFlagMaskAlternate, "cmd": Q.kCGEventFlagMaskCommand}


def on_event(proxy, etype, ev, _):
    kind = KINDS.get(etype)
    if kind is None:
        return ev
    rec = {"t": round(time.time(), 3), "e": kind}
    g = Q.CGEventGetIntegerValueField
    if kind in ("move", "drag"):
        loc = Q.CGEventGetLocation(ev)  # delta fields can read 0 for Bluetooth HID; position is reliable
        rec["x"], rec["y"] = round(loc.x), round(loc.y)
    elif kind == "scroll":
        rec["v"], rec["h"] = g(ev, Q.kCGScrollWheelEventDeltaAxis1), g(ev, Q.kCGScrollWheelEventDeltaAxis2)
    elif kind in ("key", "flags"):
        rec["code"] = g(ev, Q.kCGKeyboardEventKeycode)
        flags = Q.CGEventGetFlags(ev)
        rec["mods"] = [m for m, bit in MODS.items() if flags & bit]
    elif kind.startswith(("down", "up")):
        rec["clicks"] = g(ev, Q.kCGMouseEventClickState)
    print(json.dumps(rec), flush=True)
    return ev


mask = 0
for t in KINDS:
    mask |= Q.CGEventMaskBit(t)
tap = Q.CGEventTapCreate(Q.kCGSessionEventTap, Q.kCGHeadInsertEventTap, Q.kCGEventTapOptionListenOnly, mask, on_event, None)
if tap is None:
    sys.exit("could not create event tap (permission?)")
Q.CFRunLoopAddSource(Q.CFRunLoopGetCurrent(), Q.CFMachPortCreateRunLoopSource(None, tap, 0), Q.kCFRunLoopCommonModes)
Q.CGEventTapEnable(tap, True)
Q.CFRunLoopRun()

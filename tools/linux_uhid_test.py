#!/usr/bin/env python3
"""Linux kernel check of the AirMouse HID descriptor via uhid (Bluetooth bus).

Run as root on Linux with hid-tools (pip install hid-tools) and the uhid module loaded.
Expects the descriptor bytes in /t/desc.bin. See docs/DEVELOPMENT.md.
"""
import os, re, struct, time, glob, select
from hidtools.uhid import UHIDDevice

rdesc = list(open("/t/desc.bin", "rb").read())
dev = UHIDDevice()
dev.name = "AirMouse test"; dev.info = (0x05, 0x1234, 0x5678)  # 0x05 = BUS_BLUETOOTH
dev.rdesc = rdesc; dev.phys = "airmouse-test"
dev.create_kernel_device()
for _ in range(50): dev.dispatch(0.05)
time.sleep(1)

blocks = open("/proc/bus/input/devices").read().strip().split("\n\n")
mine = [b for b in blocks if "AirMouse test" in b]
print(f"input devices created: {len(mine)}")
def bits(b, key):
    m = re.search(rf"B: {key}=([0-9a-f ]+)", b)
    if not m: return set()
    words = m.group(1).split()[::-1]; out = set()
    for i, w in enumerate(words):
        v = int(w, 16)
        for j in range(64):
            if v >> j & 1: out.add(i * 64 + j)
    return out
rel, key = set(), set(); nodes = []
for b in mine:
    rel |= bits(b, "REL"); key |= bits(b, "KEY")
    nodes += re.findall(r"event\d+", b)
need_rel = {"REL_X": 0, "REL_Y": 1, "REL_HWHEEL(AC Pan)": 6, "REL_WHEEL": 8}
need_key = {"BTN_LEFT": 272, "BTN_RIGHT": 273, "BTN_MIDDLE": 274, "KEY_A": 30, "KEY_LEFTMETA(Super/Cmd/Win)": 125,
            "KEY_MUTE": 113, "KEY_VOLUMEDOWN": 114, "KEY_VOLUMEUP": 115, "KEY_NEXTSONG": 163, "KEY_PLAYPAUSE": 164,
            "KEY_PREVIOUSSONG": 165, "KEY_BRIGHTNESSDOWN": 224, "KEY_BRIGHTNESSUP": 225}
for n, c in need_rel.items(): print(("OK  " if c in rel else "MISS"), n)
for n, c in need_key.items(): print(("OK  " if c in key else "MISS"), n)

fds = [os.open(f"/dev/input/{n}", os.O_RDONLY | os.O_NONBLOCK) for n in nodes]
def events(send):
    for f in fds:
        try:
            while os.read(f, 4096): pass
        except BlockingIOError: pass
    send(); time.sleep(0.3); out = []
    for f in fds:
        try:
            data = os.read(f, 4096)
            for i in range(0, len(data), 24):
                _, _, t, c, v = struct.unpack("qqHHi", data[i:i+24])
                if t in (1, 2): out.append((t, c, v))
        except BlockingIOError: pass
    return out
send = lambda r: dev.call_input_event(r)
print("move dx=100 dy=-50 ->", events(lambda: send([1, 0, 100, 0, 0xCE, 0xFF, 0, 0])))
print("wheel +2, pan -1  ->", events(lambda: send([1, 0, 0, 0, 0, 0, 2, 0xFF])))
print("left button down  ->", events(lambda: send([1, 1, 0, 0, 0, 0, 0, 0])))
print("key 'a' (0x04)    ->", events(lambda: (send([2, 0, 0, 4, 0, 0, 0, 0, 0]), send([2, 0, 0, 0, 0, 0, 0, 0, 0]))))
print("Cmd/Super (GUI)   ->", events(lambda: (send([2, 0x08, 0, 0, 0, 0, 0, 0, 0]), send([2, 0, 0, 0, 0, 0, 0, 0, 0]))))
print("volume up 0xE9    ->", events(lambda: (send([4, 0xE9, 0x00]), send([4, 0, 0]))))
print("brightness up 0x6F->", events(lambda: (send([4, 0x6F, 0x00]), send([4, 0, 0]))))
print("play/pause 0xCD   ->", events(lambda: (send([4, 0xCD, 0x00]), send([4, 0, 0]))))
send([3, 77]); time.sleep(0.5)
bats = glob.glob("/sys/class/power_supply/hid-*battery*")
print("battery nodes:", [os.path.basename(b) for b in bats],
      [open(b + "/capacity").read().strip() + "%" for b in bats if os.path.exists(b + "/capacity")])
dev.destroy()

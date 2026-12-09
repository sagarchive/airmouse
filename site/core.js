/* AirMouse web playground: logic ported from the Android app (Hid.kt, Gestures.kt, MainActivity.kt).
   No DOM in here, so it can be tested on its own. */
(function (root) {
  'use strict';

  // ---- speed: 50% is the tuned default; 0% is 4x slower, 100% is 4x faster, on a log scale ----
  const SPEED_RANGE = 4, PAD_DEFAULT = 2.4, AIR_DEFAULT = 9000;
  const gainOf = (pct, def) => def * Math.pow(SPEED_RANGE, (pct - 50) / 50);
  const pctOf = (gain, def) => Math.max(0, Math.min(100, Math.round(50 + 50 * Math.log(gain / def) / Math.log(SPEED_RANGE))));

  // ---- HID keys ----
  const CTRL = 1, SHIFT = 2, ALT = 4, GUI = 8, RALT = 0x40;
  const K = { ENTER: 0x28, ESC: 0x29, BACKSPACE: 0x2A, TAB: 0x2B, SPACE: 0x2C, MINUS: 0x2D, EQUAL: 0x2E, D: 0x07,
    RIGHT: 0x4F, LEFT: 0x50, DOWN: 0x51, UP: 0x52 };
  const SYMBOLS = "-=[]\\;'`,./", SHIFTED = '_+{}|:"~<>?';
  const SYMBOL_KEYS = [0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38];

  function us(c) {
    if (c >= 'a' && c <= 'z') return [0, 0x04 + (c.charCodeAt(0) - 97)];
    if (c >= 'A' && c <= 'Z') return [SHIFT, 0x04 + (c.charCodeAt(0) - 65)];
    if (c >= '1' && c <= '9') return [0, 0x1E + (c.charCodeAt(0) - 49)];
    if (c === '0') return [0, 0x27];
    if (c === '\n') return [0, K.ENTER];
    if (c === '\t') return [0, K.TAB];
    if (c === ' ') return [0, K.SPACE];
    let i = '!@#$%^&*()'.indexOf(c);
    if (i >= 0) return [SHIFT, 0x1E + i];
    i = SYMBOLS.indexOf(c); if (i >= 0) return [0, SYMBOL_KEYS[i]];
    i = SHIFTED.indexOf(c); if (i >= 0) return [SHIFT, SYMBOL_KEYS[i]];
    return null;
  }
  const UK_MAC = { '@': [SHIFT, 0x1F], '£': [SHIFT, 0x20], '#': [ALT, 0x20] };
  const UK_WIN = { '"': [SHIFT, 0x1F], '@': [SHIFT, 0x34], '£': [SHIFT, 0x20], '#': [0, 0x32], '~': [SHIFT, 0x32],
    '\\': [0, 0x64], '|': [SHIFT, 0x64], '¬': [SHIFT, 0x35], '€': [RALT, 0x21] };
  const DE = { '!': [SHIFT, 0x1E], '"': [SHIFT, 0x1F], '§': [SHIFT, 0x20], '$': [SHIFT, 0x21], '%': [SHIFT, 0x22],
    '&': [SHIFT, 0x23], '/': [SHIFT, 0x24], '(': [SHIFT, 0x25], ')': [SHIFT, 0x26], '=': [SHIFT, 0x27],
    'ß': [0, 0x2D], '?': [SHIFT, 0x2D], '+': [0, 0x30], '*': [SHIFT, 0x30], '#': [0, 0x32], "'": [SHIFT, 0x32],
    'ü': [0, 0x2F], 'Ü': [SHIFT, 0x2F], 'ö': [0, 0x33], 'Ö': [SHIFT, 0x33], 'ä': [0, 0x34], 'Ä': [SHIFT, 0x34],
    ',': [0, 0x36], ';': [SHIFT, 0x36], '.': [0, 0x37], ':': [SHIFT, 0x37], '-': [0, 0x38], '_': [SHIFT, 0x38],
    '<': [0, 0x64], '>': [SHIFT, 0x64], '°': [SHIFT, 0x35] };
  const DE_WIN = { '@': [RALT, 0x14], '€': [RALT, 0x08], '{': [RALT, 0x24], '[': [RALT, 0x25], ']': [RALT, 0x26],
    '}': [RALT, 0x27], '\\': [RALT, 0x2D], '~': [RALT, 0x30], '|': [RALT, 0x64] };
  const DE_MAC = { '@': [ALT, 0x0F], '€': [ALT, 0x08], '[': [ALT, 0x22], ']': [ALT, 0x23], '|': [ALT, 0x24],
    '{': [ALT, 0x25], '}': [ALT, 0x26], '\\': [SHIFT | ALT, 0x24] };

  function de(c, mac) {
    switch (c) {
      case 'y': return [0, 0x1D]; case 'z': return [0, 0x1C]; case 'Y': return [SHIFT, 0x1D]; case 'Z': return [SHIFT, 0x1C];
    }
    if (/^[a-zA-Z0-9 \n\t]$/.test(c)) return us(c);
    return DE[c] || (mac ? DE_MAC[c] : DE_WIN[c]) || null;
  }
  /** (modifiers, key) that types c with the computer's layout ("us" | "uk" | "de") set on the phone, or null. */
  function keyFor(c, layout, os) {
    layout = layout || 'us'; os = os || 'macOS';
    if (layout === 'uk') return (os === 'macOS' ? UK_MAC[c] : UK_WIN[c]) || us(c);
    if (layout === 'de') return de(c, os === 'macOS');
    return us(c);
  }

  // What a computer whose keyboard is set to `layout` types for a (mods, key) report: the inverse of keyFor.
  const EXTRA = '£€§äöüßÄÖÜ°¬';
  const CANDIDATES = (() => { const a = []; for (let i = 32; i < 127; i++) a.push(String.fromCharCode(i)); return a.concat(['\n', '\t'], EXTRA.split('')); })();
  const decodeCache = {};
  const isExplicit = (c, layout, os) => layout === 'uk' ? !!((os === 'macOS' ? UK_MAC : UK_WIN)[c])
    : layout === 'de' ? (!/^[a-xA-X0-9 \n\t]$/.test(c)) : false;
  function decoder(layout, os) {
    const id = layout + '/' + os;
    if (decodeCache[id]) return decodeCache[id];
    const map = new Map();
    for (const pass of [true, false]) for (const c of CANDIDATES) {
      const r = keyFor(c, layout, os); if (!r || isExplicit(c, layout, os) !== pass) continue;
      const k = r[0] + ':' + r[1]; if (!map.has(k)) map.set(k, c);
    }
    return (decodeCache[id] = map);
  }
  const charFromKeys = (mods, key, layout, os) => decoder(layout, os).get(mods + ':' + key) || null;

  // ---- editing shortcuts and gestures sent as keys ----
  const SHORTCUT_LETTERS = { undo: 'z', cut: 'x', copy: 'c', paste: 'v', all: 'a', find: 'f' };
  const shortcutKeys = (name, os) => [os === 'macOS' ? GUI : CTRL, us(SHORTCUT_LETTERS[name])[1]];
  const GESTURE_KEYS = {
    macOS: { left: [CTRL, K.RIGHT], right: [CTRL, K.LEFT], up: [CTRL, K.UP], down: [CTRL, K.DOWN], zoomIn: [GUI, K.EQUAL], zoomOut: [GUI, K.MINUS] },
    Windows: { left: [CTRL | GUI, K.RIGHT], right: [CTRL | GUI, K.LEFT], up: [GUI, K.TAB], down: [GUI, K.D], zoomIn: [CTRL, K.EQUAL], zoomOut: [CTRL, K.MINUS] },
    Linux: { left: [CTRL | ALT, K.RIGHT], right: [CTRL | ALT, K.LEFT], up: [GUI, 0], down: [GUI, K.D], zoomIn: [CTRL, K.EQUAL], zoomOut: [CTRL, K.MINUS] },
  };
  const gestureKeys = (os, g) => (GESTURE_KEYS[os] || GESTURE_KEYS.Linux)[g];
  const HELP_SHORTCUTS = {
    macOS: ['Next Space', 'Previous Space', 'Mission Control', 'App Exposé', '⌃→', '⌃←', '⌃↑', '⌃↓'],
    Windows: ['Next desktop', 'Previous desktop', 'Task View', 'Show desktop', 'Ctrl Win →', 'Ctrl Win ←', 'Win Tab', 'Win D'],
    Linux: ['Next workspace', 'Previous workspace', 'Overview', 'Show desktop', 'Ctrl Alt →', 'Ctrl Alt ←', 'Super', 'Super D'],
  };
  const PAIR_STEPS = {
    macOS: 'System Settings → Bluetooth → %s → Connect',
    Windows: 'Settings → Bluetooth & devices → Add device → Bluetooth → %s',
    Linux: 'Settings → Bluetooth → %s, then in a terminal: bluetoothctl trust <phone address>',
  };
  const modFace = (name, os) => name === 'shift' ? 'Shift' : name === 'ctrl' ? 'Ctrl' : name === 'alt' ? (os === 'macOS' ? 'Opt' : 'Alt') : (os === 'macOS' ? 'Cmd' : os === 'Windows' ? 'Win' : 'Super');
  const MOD_BITS = { shift: SHIFT, ctrl: CTRL, alt: ALT, meta: GUI };

  // ---- hints that follow the settings ----
  const padHints = tap => tap
    ? ['Tap · click', 'Two fingers · scroll', 'Two-finger tap · right click', 'Three-finger swipe · switch desktops']
    : ['Tap to click is off · use Left and Right', 'Two fingers · scroll', 'Three-finger swipe · switch desktops'];
  const airLegend = (clutch, strip) => [
    ['Tap', 'click'],
    clutch ? ['Hold', 'move the pointer'] : ['Hold', 'drag'],
    clutch ? ['Lift thumb', 're-aim without moving'] : null,
    ['Two-finger tap', 'right click'],
    strip === 'left' || strip === 'right' ? ['Side strip', 'scroll'] : strip === 'tap' ? ['Scroll button', 'shows the scroll strip'] : null,
  ].filter(Boolean);
  const SLIDES_LEGEND = [['Point', 'hold and tilt to move the pointer'], ['Black', 'blanks the slide, press again to return'], ['Volume buttons', 'up next, down previous']];
  const MEDIA_LEGEND = [['Back · Forward', 'seek in most video players, hold to seek fast'], ['Volume buttons', 'computer volume']];
  const GESTURES = [['One finger', 'Move pointer'], ['Tap', 'Click'], ['Double tap', 'Double click'], ['Tap, then touch and drag', 'Drag'],
    ['Two fingers', 'Scroll · keeps gliding'], ['Two-finger tap', 'Right click'], ['Three-finger tap', 'Middle click'], ['Pinch', 'Zoom']];
  const gestureResult = (g, tapClick) => {
    if (tapClick) return Object.fromEntries(GESTURES)[g];
    return { 'Tap': 'Nothing · Tap to click is off', 'Double tap': 'Press Left twice', 'Tap, then touch and drag': 'Hold Left and move',
      'Two-finger tap': 'Nothing · press Right', 'Three-finger tap': 'Nothing' }[g] || Object.fromEntries(GESTURES)[g];
  };

  const mmss = s => String(Math.floor(s / 60)).padStart(2, '0') + ':' + String(s % 60).padStart(2, '0');
  /** The talk timer's text and overtime flag after `sec` seconds (talkMinutes 0 counts up). */
  function timerText(talkMinutes, sec) {
    const left = talkMinutes * 60 - sec, over = talkMinutes > 0 && left < 0;
    return { text: (over ? '+' : '') + mmss(talkMinutes === 0 ? sec : over ? -left : left), over };
  }

  // ---- defaults, as in MainActivity.onCreate and loadProfile ----
  const MEDIA_GROUPS = ['prev', 'play', 'next', 'mute', 'vol', 'bright'];
  const defaults = () => ({
    theme: 'system', haptic: 'light', startScreen: 'last', tapClick: true, leftHanded: false, debug: false, clutch: false,
    shortcuts: true, keepAwake: true, clipButton: true, remoteTab: true, perComputer: true, bgReconnect: true, fullScreen: false,
    remoteMode: 'slides', talkMinutes: 0,
    padPct: 50, airPct: 50, natural: true, strip: 'tap', mediaKeys: MEDIA_GROUPS.slice(), scrollSpeed: 'normal', layout: 'us',
  });
  const PROFILE_KEYS = ['padPct', 'airPct', 'natural', 'strip', 'mediaKeys', 'scrollSpeed', 'layout'];
  const SCROLL_GAIN = { slow: 0.5, normal: 1, fast: 2 };

  // ---- trackpad gestures from finger positions (px) and time (ms): a port of Gestures.kt ----
  class Accumulator { constructor() { this.rest = 0; } take(v) { this.rest += v; const w = Math.trunc(this.rest); this.rest -= w; return w; } reset() { this.rest = 0; } }

  class Gestures {
    constructor(out) {
      this.out = out; this.mode = 'NONE'; this.n = 0; this.maxN = 0; this.t0 = 0; this.lastT = 0; this.cx = 0; this.cy = 0;
      this.span = 0; this.span0 = 0; this.travel = 0; this.sx = 0; this.sy = 0; this.wheel = new Accumulator(); this.pan = new Accumulator();
      this.vx = 0; this.vy = 0; this.momentum = false; this.clickAt = -1; this.dragArmed = false; this.dragging = false;
      this.tapClick = true; this.scrollGain = 1; this.gain = PAD_DEFAULT; this.px = new Accumulator(); this.py = new Accumulator();
    }
    get needsTick() { return this.clickAt >= 0 || this.momentum; }
    update(pts, t) {
      if (!pts.length) { if (this.n > 0) this._end(t); this.n = 0; return; }
      const x = pts.reduce((a, p) => a + p[0], 0) / pts.length, y = pts.reduce((a, p) => a + p[1], 0) / pts.length;
      const s = pts.length >= 2 ? Math.hypot(pts[0][0] - pts[1][0], pts[0][1] - pts[1][1]) : 0;
      if (this.n === 0) this._start(t);
      if (pts.length !== this.n) {
        this.n = pts.length; this.maxN = Math.max(this.maxN, this.n);
        this.cx = x; this.cy = y; this.span = s; this.span0 = s; this.sx = 0; this.sy = 0; this.lastT = t; return;
      }
      const dx = x - this.cx, dy = y - this.cy, dt = Math.max(1, t - this.lastT);
      this.cx = x; this.cy = y; this.lastT = t;
      this.travel += Math.hypot(dx, dy); this.sx += dx; this.sy += dy;
      if (this.maxN === 1) this._point(dx, dy);
      else if (this.maxN === 2) { if (this.n === 2) this._two(dx, dy, s, dt); }
      else if (this.n >= 3) this._three();
    }
    tick(t) {
      if (this.clickAt >= 0 && this.clickAt <= t) { this._click('left'); this.clickAt = -1; }
      if (!this.momentum) return;
      const dt = Math.max(1, t - this.lastT); this.lastT = t;
      const k = Math.exp(-dt / 325); this.vx *= k; this.vy *= k;
      this._emitScroll(this.vx * dt, this.vy * dt);
      if (Math.hypot(this.vx, this.vy) < 0.02) this.momentum = false;
    }
    _start(t) {
      if (this.clickAt >= 0) { if (t < this.clickAt) this.dragArmed = true; else this._click('left'); this.clickAt = -1; } else this.dragArmed = false;
      this.momentum = false; this.mode = 'NONE'; this.t0 = t; this.lastT = t; this.travel = 0; this.maxN = 0; this.vx = 0; this.vy = 0;
      this.px.reset(); this.py.reset(); this.wheel.reset(); this.pan.reset();
    }
    _point(dx, dy) {
      if (this.dragArmed && !this.dragging && this.travel > 10) { this.dragging = true; this.out.button('left', true); }
      const mx = this.px.take(dx * this.gain), my = this.py.take(dy * this.gain);
      if (mx || my) this.out.move(mx, my);
    }
    _two(dx, dy, s, dt) {
      if (this.mode === 'NONE') {
        if (Math.abs(s - this.span0) > 40) { this.mode = 'PINCH'; this.span = s; }
        else if (Math.hypot(this.sx, this.sy) > 15) this.mode = 'SCROLL';
      }
      if (this.mode === 'PINCH') {
        if (Math.abs(s - this.span) > 60) { this.out.gesture(s > this.span ? 'zoomIn' : 'zoomOut'); this.span = s; }
      } else if (this.mode === 'SCROLL') {
        this._emitScroll(dx, dy); this.vx = 0.6 * this.vx + 0.4 * dx / dt; this.vy = 0.6 * this.vy + 0.4 * dy / dt;
      }
    }
    _three() {
      if (this.mode === 'DONE' || Math.max(Math.abs(this.sx), Math.abs(this.sy)) < 120) return;
      this.out.gesture(Math.abs(this.sx) > Math.abs(this.sy) ? (this.sx < 0 ? 'left' : 'right') : (this.sy < 0 ? 'up' : 'down'));
      this.mode = 'DONE';
    }
    _end(t) {
      const tap = this.mode === 'NONE' && this.travel < 12 && t - this.t0 < 250;
      if (this.dragging) { this.out.button('left', false); this.dragging = false; }
      else if (this.dragArmed) { this._click('left'); if (tap) this._click('left'); }
      else if (tap && !this.tapClick) { /* taps do nothing; the buttons click */ }
      else if (tap) { if (this.maxN === 1) this.clickAt = t + 250; else if (this.maxN === 2) this._click('right'); else this._click('middle'); }
      else if (this.mode === 'SCROLL' && t - this.lastT < 50 && Math.hypot(this.vx, this.vy) > 0.3) { this.momentum = true; this.lastT = t; }
      this.dragArmed = false;
    }
    _emitScroll(dx, dy) {
      const w = this.wheel.take(-dy * this.scrollGain / 20), p = this.pan.take(dx * this.scrollGain / 20);
      if (w || p) this.out.scroll(w, p);
    }
    _click(b) { this.out.button(b, true); this.out.button(b, false); }
  }

  /** Air-mode thumb panel: tap = click, two-finger tap = right click, hold = hold the left button (a port of AirTaps). */
  class AirTaps {
    constructor(button) {
      this.button = button; this.holdDrag = true; this.thumbDown = false; this.holding = false;
      this.t0 = 0; this.maxN = 0; this.n = 0; this.travel = 0; this.lx = 0; this.ly = 0;
    }
    get needsTick() { return this.thumbDown && this.holdDrag && !this.holding && this.maxN === 1; }
    update(pts, t) {
      if (!pts.length) { if (this.thumbDown) this._end(t); return; }
      const x = pts.reduce((a, p) => a + p[0], 0) / pts.length, y = pts.reduce((a, p) => a + p[1], 0) / pts.length;
      if (!this.thumbDown) { this.thumbDown = true; this.t0 = t; this.maxN = 0; this.travel = 0; this.n = 0; }
      if (pts.length !== this.n) { this.n = pts.length; this.maxN = Math.max(this.maxN, this.n); this.lx = x; this.ly = y; return; }
      this.travel += Math.hypot(x - this.lx, y - this.ly); this.lx = x; this.ly = y;
    }
    tick(t) { if (this.needsTick && this.travel < 24 && t - this.t0 >= 350) { this.holding = true; this.button('left', true); } }
    _end(t) {
      this.thumbDown = false;
      if (this.holding) { this.holding = false; this.button('left', false); }
      else if (this.travel < 24 && t - this.t0 < 250) { const b = this.maxN >= 2 ? 'right' : 'left'; this.button(b, true); this.button(b, false); }
    }
  }

  const api = { SPEED_RANGE, PAD_DEFAULT, AIR_DEFAULT, gainOf, pctOf, CTRL, SHIFT, ALT, GUI, RALT, K, us, keyFor, charFromKeys,
    SHORTCUT_LETTERS, shortcutKeys, gestureKeys, HELP_SHORTCUTS, PAIR_STEPS, modFace, MOD_BITS, padHints, airLegend, SLIDES_LEGEND,
    MEDIA_LEGEND, GESTURES, gestureResult, mmss, timerText, MEDIA_GROUPS, defaults, PROFILE_KEYS, SCROLL_GAIN, Gestures, AirTaps, Accumulator };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.AM = api;
})(typeof window !== 'undefined' ? window : globalThis);

/* The AirMouse phone: state and behaviour ported from MainActivity.kt / Ui.kt. Screens are built in phone-screens.js. */
(function () {
  'use strict';
  const A = window.AM, ICONS = window.AM_ICONS;
  // The visitor drives the phone with a mouse over a small pad, so the demo ships with the speed sliders raised (72%, about 1.8x):
  // a sweep across about half the pad or half the air space crosses the whole computer screen, like a mouse in the browser.
  const DEMO_SPEED = { padPct: 72, airPct: 72 };
  const REPEAT = new Set(['⌫', '←', '→', '↑', '↓']);
  const KEYCODES = { esc: A.K.ESC, tab: A.K.TAB, '←': A.K.LEFT, '→': A.K.RIGHT, '↑': A.K.UP, '↓': A.K.DOWN, '⌫': A.K.BACKSPACE, '⏎': A.K.ENTER };
  const USAGE = { PREV: 0xB6, PLAY_PAUSE: 0xCD, NEXT: 0xB5, MUTE: 0xE2, VOL_DOWN: 0xEA, VOL_UP: 0xE9, BRIGHT_DOWN: 0x70, BRIGHT_UP: 0x6F };
  const MEDIA = [['prev', 'prev', USAGE.PREV, 'Previous track'], ['play', 'play', USAGE.PLAY_PAUSE, 'Play or pause'], ['next', 'next', USAGE.NEXT, 'Next track'],
    ['mute', 'mute', USAGE.MUTE, 'Mute'], ['vol_down', 'vol', USAGE.VOL_DOWN, 'Volume down'], ['vol_up', 'vol', USAGE.VOL_UP, 'Volume up'],
    ['bright_down', 'bright', USAGE.BRIGHT_DOWN, 'Brightness down'], ['bright_up', 'bright', USAGE.BRIGHT_UP, 'Brightness up']];

  const el = (tag, cls, attrs, ...kids) => {
    const e = document.createElement(tag); if (cls) e.className = cls;
    if (attrs) for (const k in attrs) { if (k === 'style') e.style.cssText = attrs[k]; else if (k === 'text') e.textContent = attrs[k]; else if (k === 'html') e.innerHTML = attrs[k]; else if (k.startsWith('on')) e.addEventListener(k.slice(2), attrs[k]); else if (attrs[k] !== false && attrs[k] != null) e.setAttribute(k, attrs[k] === true ? '' : attrs[k]); }
    for (const c of kids.flat()) if (c != null && c !== false) e.append(c.nodeType ? c : document.createTextNode(c));
    return e;
  };
  const ico = (name, cls) => { const i = ICONS[name]; return '<svg class="' + (cls || '') + '" viewBox="' + i.vb + '" fill="none" aria-hidden="true">' + i.body + '</svg>'; };

  class Phone {
    constructor(host, io) {
      this.host = host; this.io = io; this.scale = 1;
      this.g = Object.assign(A.defaults(), DEMO_SPEED); this.s = Object.assign({}, this.g); this.profiles = {};
      this.screen = 'pad'; this.inUse = 'pad'; this.binders = []; this.rootScroll = {};
      this.computers = [
        { id: 'mac', name: 'MacBook Air', os: 'macOS', fails: false },
        { id: 'pc', name: 'DESKTOP-4F2K9', os: 'Windows', fails: false },
        { id: 'tv', name: 'ubuntu-htpc', os: 'Linux', fails: false },
        { id: 'old', name: 'Old iMac', os: 'macOS', fails: true },
      ];
      this.host_ = 'mac'; this.saved = 'mac'; this.connecting = null; this.failed = null; this.awake = true;
      this.phoneName = 'Pixel 8'; this.os = 'macOS'; this.stripOpen = false; this.heldMods = new Set(); this.remoteMode = 'slides';
      this.pointing = false; this.thumbDown = false; this.sent = ''; this.lastGesture = 'none'; this.fingersShown = 0;
      this.talkStart = 0; this.pausedAt = 0; this.timer = ''; this.over = false; this.alerts = 0; this.discoverable = 120; this.pendingOs = null;
      this.fingers = 1; this.perm = true; this.bt = true; this.unsupportedPhone = false; // virtual fingers for a mouse
      this.timers = {};
      this._build();
      this.loadProfile(); this.render();
      this._clock();
    }

    // ---- shell ----
    _build() {
      this.el = el('div', 'am-phone');
      this.status = el('div', 'am-status', { onclick: () => this.shade() }, el('span', '', { text: '9:41' }), el('i', '', {}, el('span', '', { text: '5G' }), el('span', 'bat')));
      this.rootEl = el('div', 'am-root');
      this.navbar = el('div', 'am-nav');
      this.layer = el('div', 'am-layerhost');
      this.el.append(this.rootEl, this.status, this.navbar, this.layer);
      this.host.append(this.el);
      this.mq = matchMedia('(prefers-color-scheme: dark)'); this.mq.addEventListener('change', () => this.refreshTheme());
    }
    _ripple(pad, e, r) {   // a ring leaves the point of a tap: the click is felt before the computer answers
      const d = document.createElement('i'); d.className = 'am-rip'; d.style.cssText = 'left:' + (e.clientX - r.left) / this.scale + 'px;top:' + (e.clientY - r.top) / this.scale + 'px'; pad.append(d);
      const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
      const a = d.animate(calm ? [{ opacity: .9 }, { opacity: 0 }] : [{ transform: 'scale(.4)', opacity: .9 }, { transform: 'scale(2.4)', opacity: 0 }], { duration: calm ? 160 : 420, easing: 'cubic-bezier(.2,.8,.2,1)' });
      a.onfinish = () => d.remove();
    }
    _clock() { setInterval(() => { const d = new Date(); this.status.firstChild.textContent = d.getHours() + ':' + String(d.getMinutes()).padStart(2, '0'); }, 20000); const d = new Date(); this.status.firstChild.textContent = d.getHours() + ':' + String(d.getMinutes()).padStart(2, '0'); }
    get dark() { return this.s.theme === 'dark' || (this.s.theme === 'system' && this.mq.matches); }
    refreshTheme() { this.el.classList.toggle('dark', this.dark); }
    get hostComp() { return this.computers.find(c => c.id === this.host_); }
    get savedComp() { return this.computers.find(c => c.id === this.saved); }
    get retrying() { return !this.host_ && !!this.saved; }
    get computerName() { const c = this.hostComp || this.savedComp; return c ? c.name : ''; }
    get currentOs() { return this.screen === 'pair' ? (this.pendingOs || 'macOS') : ((this.hostComp || this.savedComp || {}).os || 'macOS'); }
    get connected() { return !!this.host_; }
    get strip() { return this.s.strip; }
    get fullBars() { return this.s.fullScreen && (this.screen === 'pad' || this.screen === 'air'); }

    go(screen) {
      if (screen !== 'remote' && this.pointing) { this.pointing = false; this.io.pointing && this.io.pointing(false); }
      this.screen = screen; if (screen === 'pad' || screen === 'air' || screen === 'keys' || screen === 'remote') this.inUse = screen === 'keys' || screen === 'remote' ? this.inUse : screen;
      if (screen !== 'air') this.thumbDown = false;
      this.render(); this.io.screen && this.io.screen(screen);
    }
    _startTarget() { const st = this.s.startScreen; return st === 'keys' ? 'keys' : st === 'remote' ? (this.s.remoteTab ? 'remote' : this.inUse) : this.inUse; }

    render() {
      this.refreshTheme(); this.os = this.currentOs;
      this.rootEl.classList.toggle('cutout', false);
      this.el.classList.toggle('bars-hidden', this.fullBars);
      const old = this.rootEl.querySelector('.am-scroll'); if (old) this.rootScroll[this.screen] = old.scrollTop;
      this.binders = []; this.rootEl.replaceChildren();
      const v = this.build(this.screen); this.rootEl.append(v);
      const sc = this.rootEl.querySelector('.am-scroll'); if (sc && this.rootScroll[this.screen]) sc.scrollTop = this.rootScroll[this.screen];
      this.update();
      this.rootEl.dataset.screen = this.screen;
    }
    update() { this.binders.forEach(b => b()); }
    bind(f) { this.binders.push(f); f(); }

    // ---- settings ----
    get(k) { const c = this.hostComp || this.savedComp; const p = c && this.g.perComputer ? this.profiles[c.id] : null; return p && k in p ? p[k] : this.g[k]; }
    loadProfile() { A.PROFILE_KEYS.forEach(k => { this.s[k] = this.get(k); }); }
    set(k, v) {
      if (A.PROFILE_KEYS.includes(k)) {
        const c = this.hostComp || this.savedComp;
        if (c && this.g.perComputer) (this.profiles[c.id] = this.profiles[c.id] || {})[k] = v; else this.g[k] = v;
      } else this.g[k] = v;
      this.s[k] = v;
    }
    setFlag(k, v) { this.set(k, v); if (k === 'perComputer') { this.g.perComputer = v; this.loadProfile(); } if (k === 'fullScreen') this.el.classList.toggle('bars-hidden', this.fullBars); this.update(); this.io.settings && this.io.settings(k, v); }
    setOption(k, v) { this.set(k, v); if (k === 'theme') this.refreshTheme(); if (k === 'haptic') this.tick(true); this.update(); this.io.settings && this.io.settings(k, v); }
    setSpeed(which, pct) { this.set(which === 'air' ? 'airPct' : 'padPct', pct); }
    setStrip(m) { this.set('strip', m); this.stripOpen = false; }
    toggleMediaKey(group) { const m = new Set(this.s.mediaKeys); m.has(group) ? m.delete(group) : m.add(group); this.set('mediaKeys', A.MEDIA_GROUPS.filter(x => m.has(x))); this.update(); }
    setOs(os) { if (this.screen === 'pair') this.pendingOs = os; else { const c = this.hostComp || this.savedComp; if (c) c.os = os; } this.os = this.currentOs; this.update(); this.io.settings && this.io.settings('os', os); }
    setNatural(v) { this.set('natural', v); this.update(); }
    setRemoteMode(m) { this.remoteMode = m; this.pointing = false; this.io.pointing && this.io.pointing(false); this.io.remote && this.io.remote(m); this.render(); }
    setTalkMinutes(m) { this.set('talkMinutes', m); this.talkStart = 0; this.pausedAt = 0; this.alerts = 0; this.timer = ''; this.over = false; clearInterval(this.timers.talk); this.update(); }

    // ---- feedback ----
    tick(always) {
      const h = this.s.haptic; if (h === 'off' && !always) return; if (h === 'off') return;
      this.el.animate([{ transform: 'translateX(0)' }, { transform: 'translateX(-1px)' }, { transform: 'translateX(0)' }], { duration: h === 'strong' ? 90 : 50 });
      if (navigator.vibrate) navigator.vibrate(h === 'strong' ? 25 : 10);
    }
    confirm() { if (this.s.haptic === 'off') return; this.el.classList.remove('am-buzz'); void this.el.offsetWidth; this.el.classList.add('am-buzz'); if (navigator.vibrate) navigator.vibrate(30); }
    buzz(lost) { if (this.s.haptic === 'off') return; this.el.classList.remove('am-buzz'); void this.el.offsetWidth; this.el.classList.add('am-buzz'); if (navigator.vibrate) navigator.vibrate(lost ? [160, 120, 160] : 40); }
    toast(msg) { if (this._toast) this._toast.remove(); this._toast = el('div', 'am-toast', { text: msg, role: 'status' }); this.el.append(this._toast); clearTimeout(this.timers.toast); this.timers.toast = setTimeout(() => this._toast && this._toast.remove(), 2200); }

    // ---- connection ----
    pick(id) {
      const c = this.computers.find(x => x.id === id); if (!c) return;
      if (this.host_ === id) return this.go(this.inUse);
      this.host_ = null; this.saved = id; this.failed = null; this.connecting = id; this.loadProfile(); this.update(); this.render(); this.io.connection && this.io.connection(null);
      clearTimeout(this.timers.conn);
      this.timers.conn = setTimeout(() => {
        this.connecting = null;
        if (c.fails || !this.awake) { this.failed = id; this.render(); return; }
        this._connected(c);
      }, 1300);
    }
    _connected(c) {
      const wasRetry = this.retrying && this.saved === c.id && this.screen !== 'computers' && this.screen !== 'pair';
      this.host_ = c.id; this.saved = c.id; this.failed = null; this.connecting = null; this.loadProfile();
      if (wasRetry) this.buzz(false); else this.confirm();
      this.io.connection && this.io.connection(c);
      if (['computers', 'pair', 'onboard'].includes(this.screen)) return this.go(this._startTarget());
      this.render();
    }
    disconnect() { if (!this.host_) return; this.host_ = null; this.buzz(true); this.io.connection && this.io.connection(null); this.render(); this._retryLoop(); }
    setAwake(on) {
      this.awake = on;
      if (!on && this.host_) { this.host_ = null; this.buzz(true); this.io.connection && this.io.connection(null); this.render(); }
      if (on) this._retryLoop(); else clearTimeout(this.timers.retry);
    }
    _retryLoop() {
      clearTimeout(this.timers.retry);
      if (!this.retrying || !this.awake) return;
      this.timers.retry = setTimeout(() => { const c = this.savedComp; if (this.retrying && this.awake && c && !c.fails) this._connected(c); else this._retryLoop(); }, 3000);
    }
    pairNew() {
      const os = this.pendingOs || 'macOS';
      const n = this.computers.filter(c => c.id.startsWith('new')).length + 1;
      const c = { id: 'new' + n, name: os === 'macOS' ? 'My MacBook' : os === 'Windows' ? 'LAPTOP-8H3Q2' : 'my-linux-pc', os, fails: false };
      this.computers.push(c); clearInterval(this.timers.disc); this.pendingOs = null; this.saved = c.id; this.host_ = null; this._connected(c);
    }
    startPair() {
      this.pendingOs = null; this.discoverable = 120; clearInterval(this.timers.disc);
      this.timers.disc = setInterval(() => { this.discoverable = Math.max(0, this.discoverable - 1); this.update(); }, 1000); this.go('pair');
    }

    // ---- navigation (the app's Back) ----
    back() {
      switch (this.screen) {
        case 'keys': case 'remote': case 'settings': case 'help': return this.go(this.inUse);
        case 'pair': return this.nav('stopPair');
        case 'computers': return this.saved ? this.go(this.inUse) : null;
        case 'pad': case 'air': return this.confirmClose();
        default: return null;
      }
    }
    // ---- first run: the Android permission and Bluetooth dialogs, as in the real flow ----
    sysDialog(title, body, allow, deny, onAllow, onDeny) {
      const layer = el('div', 'am-layer center'); const d = el('div', 'am-sys', { role: 'alertdialog', 'aria-label': title });
      d.append(el('h4', '', { text: title }), el('p', '', { text: body }));
      const row = el('div', 'btns'); const no = el('button', '', { text: deny, onclick: () => { layer.remove(); onDeny && onDeny(); } }), yes = el('button', 'yes', { text: allow, onclick: () => { layer.remove(); onAllow && onAllow(); } });
      row.append(no, yes); d.append(row); layer.append(d); this.el.append(layer);
    }
    askPerm() {
      this.sysDialog('Allow AirMouse to find, connect to and determine the relative position of nearby devices?', '', 'Allow', 'Don’t allow', () => { this.perm = true; this.afterPerm(); }, () => { this.perm = false; this.go('perm'); });
    }
    afterPerm() {
      if (this.unsupportedPhone) return this.go('unsupported');
      if (!this.bt) return this.go('btoff');
      if (this.computers.length) return this.go(this.saved ? this.inUse : 'computers');
      this.startPair();
    }
    setBluetooth(on) {
      this.bt = on;
      if (!on) { if (this.host_) { this.host_ = null; this.io.connection && this.io.connection(null); } if (this.perm) this.go('btoff'); else this.render(); }
      else { if (this.screen === 'btoff') this.afterPerm(); this._retryLoop(); }
    }
    noticeAction(key, which) {
      if (key === 'perm') { if (which === 'secondary') return this.askPerm(); return this.sysDialog('App info › Permissions', 'Nearby devices: Not allowed', 'Allow', 'Cancel', () => { this.perm = true; this.afterPerm(); }); }
      if (key === 'btoff') return this.sysDialog('Allow AirMouse to turn on Bluetooth?', '', 'Allow', 'Deny', () => this.setBluetooth(true));
      if (key === 'unsupported') return this.closeApp();
    }
    reset(oldPhone) {
      this.g = Object.assign(A.defaults(), DEMO_SPEED); this.s = Object.assign({}, this.g); this.profiles = {}; this.computers = []; this.host_ = null; this.saved = null; this.connecting = null; this.failed = null; this.awake = true;
      this.pendingOs = null; this.heldMods.clear(); this.perm = false; this.bt = true; this.unsupportedPhone = !!oldPhone; this.padTouched = false; this.sent = ''; this.remoteMode = 'slides'; this.inUse = 'pad';
      this.talkStart = 0; this.pausedAt = 0; this.timer = ''; this.over = false; clearInterval(this.timers.talk); clearInterval(this.timers.disc); this.el.querySelectorAll('.am-layer,.am-shade,.am-home,.am-toast').forEach(n => n.remove());
      this.io.connection && this.io.connection(null); this.go('onboard');
    }
    nav(to) {
      if (to === 'settings') this.go('settings'); else if (to === 'computers') this.go('computers'); else if (to === 'help') this.go('help');
      else if (to === 'pair') this.startPair(); else if (to === 'stopPair') { this.pendingOs = null; clearInterval(this.timers.disc); this.go('computers'); }
      else if (to === 'allow') this.askPerm();
    }
    tool(t) { if (t === 'keys') { this.go('keys'); } else if (t === 'remote') this.go('remote'); else this.go(t); }

    // ---- sending ----
    sendKeys(mods, key, meta) { if (!this.connected) return; this.io.keys && this.io.keys(mods, key, meta); }
    takeMods() { let m = 0; this.heldMods.forEach(n => { m |= A.MOD_BITS[n]; }); const had = this.heldMods.size > 0; this.heldMods.clear(); if (had) this.update(); return m; }
    toggleMod(n) { this.heldMods.has(n) ? this.heldMods.delete(n) : this.heldMods.add(n); this.update(); }
    keyFor(c) { return A.keyFor(c, this.s.layout, this.os); }
    key(name) { const code = KEYCODES[name]; if (code == null) return; this.sendKeys(this.takeMods(), code); this.tick(); }
    typeChar(c) {
      const r = this.keyFor(c);
      if (!r) { this.notSent(c); return false; }
      this.sendKeys(r[0] | this.takeMods(), r[1], { typed: c }); return true;
    }
    notSent(c) { const now = Date.now(); if (now - (this._ns || 0) < 3000) return; this._ns = now; this.toast('"' + c + '" isn\'t on the ' + ({ us: 'US', uk: 'UK', de: 'German' }[this.s.layout]) + ' keyboard, so it can\'t be sent'); }
    shortcut(name) { const [m, k] = A.shortcutKeys(name, this.os); this.sendKeys(m | this.takeMods(), k); this.tick(); this.clearField(); }
    media(usage) { if (!this.connected) return; this.io.media && this.io.media(usage); this.tick(); }
    button(b, down) { if (!this.connected) return; this.io.button && this.io.button(b, down); if (down && (b === 'left' || b === 'right' || b === 'middle')) this.tick(); }
    scrollOut(w, p) { if (!this.connected) return; const k = (this.os === 'macOS') !== this.s.natural ? -1 : 1; this.io.scroll && this.io.scroll(w * k, p * k); }
    async typeClipboard() {
      const r = this.io.clipboard ? await this.io.clipboard() : ''; const text = String(typeof r === 'string' ? r : (r && r.text) || '').slice(0, 5000), sample = !!(r && r.sample);
      if (!text) return this.toast('Nothing to type: the clipboard is empty');
      let skipped = 0; const chars = [...text].filter(c => { if (this.keyFor(c)) return true; skipped++; return false; });
      this.toast('Typing ' + chars.length + ' characters' + (skipped > 0 ? ' · ' + skipped + ' not on a US keyboard skipped' : '') + (sample ? ' · sample text, copy something to type your own' : ''));
      let i = 0; clearInterval(this.timers.type);
      this.timers.type = setInterval(() => { if (i >= chars.length) return clearInterval(this.timers.type); this.typeChar(chars[i++]); }, 12);
      this.clearField();
    }
    clearField() { this.sent = ''; if (this.fieldEl) this.fieldEl.value = ''; }

    // ---- remote: slides and timer ----
    slide(cmd) {
      if (cmd === 'next') { this.key('→'); if (!this.talkStart) this.timerTap(); }
      else if (cmd === 'prev') this.key('←');
      else if (cmd === 'black') { const r = this.keyFor('b'); if (r) this.sendKeys(r[0], r[1]); this.tick(); }
    }
    timerTap() {
      const now = Date.now();
      if (!this.talkStart) { this.talkStart = now; this.alerts = 0; }
      else if (!this.pausedAt) { this.pausedAt = now; clearInterval(this.timers.talk); }
      else { this.talkStart += now - this.pausedAt; this.pausedAt = 0; }
      if (!this.pausedAt) { clearInterval(this.timers.talk); this._talkTick(); this.timers.talk = setInterval(() => this._talkTick(), 250); }
      this.update();
    }
    _talkTick() {
      if (!this.talkStart) return;
      const sec = Math.floor((Date.now() - this.talkStart) / 1000), t = A.timerText(this.s.talkMinutes, sec);
      const left = this.s.talkMinutes * 60 - sec;
      if (this.s.talkMinutes > 0) {
        if (this.alerts < 1 && left <= 120) { this.alerts = 1; this.buzz(true); this.toast('2 minutes left'); }
        if (this.alerts < 2 && left <= 0) { this.alerts = 2; this.buzz(true); this.toast('Time up'); }
      }
      this.timer = t.text; this.over = t.over; this.update();
    }
    timerStop() { this.talkStart = 0; this.pausedAt = 0; this.alerts = 0; clearInterval(this.timers.talk); this.timer = ''; this.over = false; this.confirm(); this.update(); }
    point(down) { if (this.pointing === down) return; this.pointing = down; this.io.pointing && this.io.pointing(down); this.update(); }
    volume(up) { if (!this.connected) return; if (this.screen === 'remote' && this.remoteMode === 'slides') this.slide(up ? 'next' : 'prev'); else this.media(up ? USAGE.VOL_UP : USAGE.VOL_DOWN); }

    // ---- air mouse: radians of wrist movement in, HID counts out ----
    airActive() { return this.connected && ((this.screen === 'air' && (!this.s.clutch || this.thumbDown)) || (this.screen === 'remote' && this.remoteMode === 'slides' && this.pointing)); }
    airWave(dYaw, dPitch) {
      if (!this.airActive()) return false;
      const gain = A.gainOf(this.s.airPct, A.AIR_DEFAULT), mx = this._ax = (this._ax || 0) + dYaw * gain, my = this._ay = (this._ay || 0) + dPitch * gain;
      const ix = Math.trunc(mx), iy = Math.trunc(my); this._ax -= ix; this._ay -= iy;
      if (ix || iy) this.io.move && this.io.move(ix, iy);
      return true;
    }
    thumb(down) { if (this.screen !== 'air') return; this.thumbDown = down; this.update(); }

    // ---- trackpad input (mouse hover and real touch) ----
    // Demo calibration: at the 50% default, sweeping the full width of the pad crosses the whole 1440-wide desktop, like a laptop trackpad. The Speed slider still scales it 4x either way.
    padGain(pad) { return (1440 / Math.max(80, pad.offsetWidth)) * Math.pow(A.SPEED_RANGE, (this.s.padPct - 50) / 50); }
    attachPad(pad, mini) {
      const gest = new A.Gestures({
        move: (x, y) => { if (this.connected) this.io.move && this.io.move(x, y); },
        scroll: (w, p) => this.scrollOut(w, p),
        button: (b, d) => this.button(b, d),
        gesture: g => { const [m, k] = A.gestureKeys(this.os, g); this.sendKeys(m, k); this.lastGesture = ({ left: 'SWIPE_LEFT', right: 'SWIPE_RIGHT', up: 'SWIPE_UP', down: 'SWIPE_DOWN', zoomIn: 'ZOOM_IN', zoomOut: 'ZOOM_OUT' })[g]; this.confirm(); this.update(); },
      });
      const sync = () => { gest.tapClick = this.s.tapClick; gest.scrollGain = A.SCROLL_GAIN[this.s.scrollSpeed]; gest.gain = this.padGain(pad); };
      const touch = new Map(), box = () => pad.getBoundingClientRect();
      let loop = 0;
      const frame = () => { loop = 0; gest.tick(performance.now()); if (gest.needsTick) loop = requestAnimationFrame(frame); };
      const kick = () => { if (!loop && gest.needsTick) loop = requestAnimationFrame(frame); };
      const toPts = () => { const r = box(); return [...touch.values()].map(p => [(p.x - r.left) / this.scale, (p.y - r.top) / this.scale]); };
      const draw = () => { pad.querySelectorAll('.finger').forEach(f => f.remove()); const r = box(); touch.forEach(p => pad.append(el('div', 'finger', { style: 'left:' + (p.x - r.left) / this.scale + 'px;top:' + (p.y - r.top) / this.scale + 'px' }))); };
      const markTouched = () => { if (!this.padTouched) { this.padTouched = true; pad.querySelectorAll('.hint').forEach(h => h.remove()); } };
      // mouse state
      let last = null, down = null, lastTapUp = 0, armed = false, dragging = false, virt = null, spread = 50, wheelAcc = 0, zoomAcc = 0;
      const dpx = (e) => last ? [(e.clientX - last.x) / this.scale, (e.clientY - last.y) / this.scale] : [0, 0];
      const acc = new A.Accumulator(), accY = new A.Accumulator(), wAcc = new A.Accumulator(), pAcc = new A.Accumulator();
      const moveCounts = (dx, dy) => { const g = this.padGain(pad); const mx = acc.take(dx * g), my = accY.take(dy * g); if (mx || my) this.connected && this.io.move && this.io.move(mx, my); };

      pad.addEventListener('contextmenu', e => e.preventDefault());
      pad.addEventListener('pointerenter', e => { if (e.pointerType !== 'mouse') return; last = { x: e.clientX, y: e.clientY }; pad.classList.add('hover'); this.hoverFirst && this.hoverFirst(); });
      pad.addEventListener('pointerleave', e => { if (e.pointerType !== 'mouse') return; pad.classList.remove('hover'); last = null; if (dragging) { this.button('left', false); dragging = false; } if (virt) { gest.update([], performance.now()); virt = null; } down = null; });
      pad.addEventListener('pointerdown', e => {
        sync();
        if (e.pointerType === 'mouse') {
          markTouched(); (() => { try { pad.setPointerCapture(e.pointerId); } catch (_) { } })(); last = { x: e.clientX, y: e.clientY }; spread = 50;
          if (e.button === 2) { if (this.s.tapClick) { this.button('right', true); this.button('right', false); } return; }
          if (e.button === 1) { e.preventDefault(); if (this.s.tapClick) { this.button('middle', true); this.button('middle', false); } return; }
          if (this.fingers > 1) { virt = this.fingers; const r = box(), cx = (e.clientX - r.left) / this.scale, cy = (e.clientY - r.top) / this.scale; virt = { n: this.fingers, cx, cy }; gest.update(this._virt(virt, spread), performance.now()); this._showVirt(pad, virt, spread); kick(); return; }
          down = { t: performance.now(), x: e.clientX, y: e.clientY, moved: 0 }; armed = this.s.tapClick && performance.now() - lastTapUp < 300; dragging = false;
        } else { e.preventDefault(); markTouched(); (() => { try { pad.setPointerCapture(e.pointerId); } catch (_) { } })(); touch.set(e.pointerId, { x: e.clientX, y: e.clientY }); gest.update(toPts(), performance.now()); draw(); kick(); }
      });
      pad.addEventListener('pointermove', e => {
        if (e.pointerType === 'mouse') {
          if (!last) last = { x: e.clientX, y: e.clientY };
          const [dx, dy] = dpx(e); last = { x: e.clientX, y: e.clientY };
          if (virt) { if (e.altKey) spread = Math.max(20, Math.min(300, spread + dx * 2)); else { virt.cx += dx; virt.cy += dy; } gest.update(this._virt(virt, spread), performance.now()); this._showVirt(pad, virt, spread); kick(); return; }
          if (down) { down.moved += Math.abs(dx) + Math.abs(dy); if (armed && !dragging && down.moved > 10) { dragging = true; this.button('left', true); } }
          markTouched(); moveCounts(dx, dy);
          const r = box(); const ring = pad.querySelector('.cursor-ring'); if (ring) ring.style.cssText = 'left:' + (e.clientX - r.left) / this.scale + 'px;top:' + (e.clientY - r.top) / this.scale + 'px';
        } else if (touch.has(e.pointerId)) { touch.set(e.pointerId, { x: e.clientX, y: e.clientY }); gest.update(toPts(), performance.now()); draw(); kick(); }
      });
      const up = e => {
        if (e.pointerType === 'mouse') {
          if (virt) { gest.update([], performance.now()); virt = null; pad.querySelectorAll('.finger').forEach(f => f.remove()); kick(); return; }
          if (!down) return;
          if (dragging) { this.button('left', false); dragging = false; }
          else if (down.moved < 12 && performance.now() - down.t < 300 && this.s.tapClick) { this.button('left', true); this.button('left', false); lastTapUp = performance.now(); this._ripple(pad, e, box()); }
          else if (down.moved < 12 && performance.now() - down.t < 300) { this.toast('Tap to click is off. Use Left and Right'); }
          down = null; armed = false;
        } else if (touch.has(e.pointerId)) {
          // a lifted finger is still part of the gesture until the last one goes
          touch.delete(e.pointerId); gest.update(toPts(), performance.now()); draw(); kick();
        }
      };
      pad.addEventListener('pointerup', up); pad.addEventListener('pointercancel', e => { touch.delete(e.pointerId); gest.update(toPts(), performance.now()); draw(); down = null; virt = null; });
      pad.addEventListener('wheel', e => {
        sync();
        const dy = e.deltaMode === 1 ? e.deltaY * 16 : e.deltaY, dx = e.deltaMode === 1 ? e.deltaX * 16 : e.deltaX;
        if (e.ctrlKey || e.metaKey) { // pinch: only when the computer has something to zoom, otherwise the browser keeps its own zoom
          if (this.io.canZoom && !this.io.canZoom()) return; e.preventDefault(); markTouched();
          zoomAcc += dy; if (Math.abs(zoomAcc) > 40) { const g = zoomAcc < 0 ? 'zoomIn' : 'zoomOut'; zoomAcc = 0; const [m, k] = A.gestureKeys(this.os, g); this.sendKeys(m, k); this.confirm(); this.lastGesture = g === 'zoomIn' ? 'ZOOM_IN' : 'ZOOM_OUT'; this.update(); } return;
        }
        // scroll: only when the computer can use it, so the page itself keeps scrolling under the pointer
        const k = (this.os === 'macOS') !== this.s.natural ? -1 : 1;
        if (this.io.canScroll && !this.io.canScroll(Math.sign(dy) * k)) return;
        e.preventDefault(); markTouched();
        const gain = A.SCROLL_GAIN[this.s.scrollSpeed];
        const w = wAcc.take(dy * gain / 20 * 1.4), p = pAcc.take(-dx * gain / 20 * 1.4);
        if (w || p) this.scrollOut(w, p);
      }, { passive: false });
      // keyboard: arrows move the pointer, Enter or Space taps (the trackpad is reachable without a mouse)
      pad.addEventListener('keydown', e => {
        const d = { ArrowLeft: [-60, 0], ArrowRight: [60, 0], ArrowUp: [0, -60], ArrowDown: [0, 60] }[e.key];
        if (d) { e.preventDefault(); markTouched(); if (this.connected && this.io.move) this.io.move(d[0], d[1]); }
        else if ((e.key === 'Enter' || e.key === ' ') && !e.repeat) { e.preventDefault(); markTouched(); this.button('left', true); this.button('left', false); }
      });
      this.padGest = gest; return gest;
    }
    _virt(v, spread) { const pts = []; const n = v.n; for (let i = 0; i < n; i++) pts.push([v.cx + (i - (n - 1) / 2) * (n === 2 ? spread : 44), v.cy]); return pts; }
    _showVirt(pad, v, spread) { pad.querySelectorAll('.finger').forEach(f => f.remove()); this._virt(v, spread).forEach(p => pad.append(el('div', 'finger', { style: 'left:' + p[0] + 'px;top:' + p[1] + 'px' }))); }
  }

  // Phones get the full-screen app. Tablets and laptops get the side-by-side demo, which also works with fingers.
  window.AM.isMobile = () => matchMedia('(max-width: 700px)').matches || (matchMedia('(pointer: coarse)').matches && matchMedia('(max-height: 520px)').matches);
  window.AM.Phone = Phone; window.AM.PhoneUtil = { el, ico, MEDIA, USAGE, REPEAT, KEYCODES };
})();

/* The computer in the demo: a small desktop that reacts to the mouse and key reports the phone sends. */
(function () {
  'use strict';
  const A = window.AM, { el, ico } = A.PhoneUtil;
  const W = 1440, H = 900;
  const SLIDES = [['AirMouse', 'Your phone, as a mouse.'], ['No ads. No account.', 'Free and open source.'], ['Nothing on the computer', 'It pairs as ordinary Bluetooth hardware.'], ['Open source', 'GPL-3.0. Read the code on GitHub.'], ['No internet permission', 'It cannot send anything off your phone.'], ['Thank you', 'Press Black to blank the screen.']];
  const TRACKS = [['Night Drive', 214], ['Slow Light', 187], ['Paper Planes', 241], ['Glass Rain', 198]];
  const PAGE = ['Using a phone as a mouse', 'AirMouse pairs with your computer over Bluetooth, the way any wireless mouse does. The computer sees standard hardware, so there is nothing to install on it.',
    'Move one finger on the pad and the pointer follows. Tap to click, tap twice to double click, or tap and then drag to move things around.',
    'Two fingers scroll, and the page keeps gliding after you let go. Pinch to zoom, or swipe with three fingers to switch desktops.',
    'Air mode turns the phone into a gyro mouse. Turn your wrist and the pointer moves; rest your thumb on the panel to click or drag.',
    'The keyboard tab sends real key presses. Choose the layout the computer uses so that symbols land where they should.',
    'The remote tab clicks through slides from across the room, with a pointer, a black screen and a talk timer, and doubles as a media remote.',
    'Everything is optional. Each extra has a switch in Settings, and the settings are kept separately for each computer you pair.',
    'There are no ads, no account and no tracking. The app has no network permission, so it cannot send anything off your phone.',
    'The source code is on GitHub under the GPL-3.0 licence. Build it yourself, or report a problem with the phone model and Android version.'];
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));

  class Scene {
    constructor(host, onEvent) {
      this.host = host; this.emit = onEvent || (() => { }); this.os = 'macOS'; this.layout = 'us'; this.cx = 720; this.cy = 450; this.scale = 0.5;
      this.space = 0; this.mc = false; this.showDesk = false; this.focus_ = 'notes'; this.sleeping = false; this.connected = true; this.battery = 84;
      this.notes = { text: '', caret: 0, sel: null, clip: '', undo: [], find: null };
      this.slide = 0; this.black = false; this.pointing = false; this.pageZoom = 1; this.player = { playing: false, t: 0, track: 0, vol: 50, muted: false }; this.bright = 100;
      this.down = null; this.lastClick = { t: 0, x: 0, y: 0 }; this.drag = null; this.menu = null;
      this._build(); this.setOS('macOS'); this._tick = setInterval(() => this._step(), 200);
      new ResizeObserver(() => this.resize()).observe(host); this.resize(); this._render();
    }
    _build() {
      this.wrap = el('div', 'sc-wrap'); this.desk = el('div', 'sc-desk', { style: 'width:' + W + 'px;height:' + H + 'px' }); this.wrap.append(this.desk); this.host.append(this.wrap);
      this.bar = el('div', 'sc-bar'); this.dock = el('div', 'sc-dock'); this.wins = el('div', 'sc-wins');
      this.spaceTag = el('div', 'sc-spacetag'); this.mcEl = el('div', 'sc-mc'); this.osd = el('div', 'sc-osd'); this.dim = el('div', 'sc-dim'); this.sleepEl = el('div', 'sc-sleep', { html: '<div>Computer asleep<small>Wake it with the button above the screen</small></div>' });
      this.curEl = el('div', 'sc-cur'); this.curEl.innerHTML = '<svg width="38" height="38" viewBox="0 0 22 22"><path d="M3 2l15 7-6.5 2L9 18z" fill="#f8f4f4" stroke="#000" stroke-width="1.6" stroke-linejoin="round"/></svg>';
      this.sig = el('i', 'sc-sig'); this.wrap.append(this.sig);
      this.laser = el('div', 'sc-laser'); this.menuEl = el('div', 'sc-menu'); this.menuEl.style.display = 'none';
      // windows
      this.nWin = this._win('notes', 'Notes'); this.sWin = this._win('slides', 'Slides'); this.pWin = this._win('page', 'Reader'); this.mWin = this._win('player', 'Player');
      this.noteBody = el('div', 'notes-body'); this.noteTxt = el('div', 'txt'); this.noteFind = el('div', 'find'); this.noteBody.append(this.noteTxt); this.nWin.body.append(this.noteBody, this.noteFind);
      this.stage = el('div', 'slide'); this.sCount = el('div', 'slide-count'); const nav = el('div', 'slide-nav', {}, el('button', 'vbtn', { 'data-act': 'slide-prev', text: '◀' }), this.sCount, el('button', 'vbtn', { 'data-act': 'slide-next', text: '▶' }));
      this.blackEl = el('div', 'slide-black'); this.sWin.body.append(this.stage, nav, this.blackEl);
      this.pageBody = el('div', 'page-body'); this.pageIn = el('div', 'page-in'); this.pageBody.append(this.pageIn);
      this.chip = el('div', 'dragchip', { 'data-drag': '1', text: 'Drag me' }); this.pWin.body.append(this.pageBody, this.chip);
      PAGE.forEach((p, i) => this.pageIn.append(i === 0 ? el('h3', '', { text: p }) : el('p', '', { text: p })));
      this.pageIn.insertBefore(el('div', 'pic'), this.pageIn.children[3]);
      this.viz = el('div', 'viz'); for (let i = 0; i < 18; i++) this.viz.append(el('i', '', { style: '--d:' + (0.5 + (i * 37 % 10) / 14) + 's;--h:' + (30 + (i * 53 % 60)) + '%' }));
      this.pTitle = el('div', 'ptitle'); this.pBar = el('div', 'pbar', { html: '<i></i>' }); this.pTime = el('div', 'ptime'); this.pVol = el('div', 'pvol', { html: '<i></i>' });
      const ctl = el('div', 'pctl', {}, el('button', 'vbtn', { 'data-act': 'prev', html: ico('prev') }), el('button', 'vbtn big', { 'data-act': 'play', html: ico('play') }), el('button', 'vbtn', { 'data-act': 'next', html: ico('next') }), el('button', 'vbtn', { 'data-act': 'mute', html: ico('mute') }), this.pVol);
      const info = el('div', 'pinfo', {}, this.pTitle, this.pBar, this.pTime); this.mWin.body.append(el('div', 'pl', {}, this.viz, info, ctl));
      this.wins.append(this.nWin.el, this.sWin.el, this.pWin.el, this.mWin.el);
      this.deskArea = el('div', 'sc-area'); this.deskArea.append(this.wins);
      this.desk.append(this.deskArea, this.bar, this.dock, this.mcEl, this.spaceTag, this.dim, this.osd, this.sleepEl, this.laser, this.menuEl, this.curEl);
      this.hint = el('div', 'sc-nophone', { text: 'No phone connected' }); this.desk.append(this.hint);
    }
    _win(id, title) {
      const e = el('div', 'sc-win', { 'data-win': id }); const bar = el('div', 'wbar', { html: '<i class="sq"></i><span>' + title + '</span>' }); const body = el('div', 'wbody');
      e.append(bar, body); return { el: e, body };
    }
    resize() { const w = this.host.clientWidth || 720; this.scale = w / W; this.wrap.style.height = (H * this.scale) + 'px'; this.desk.style.transform = 'scale(' + this.scale + ')'; }

    // ---- setup ----
    setOS(os) { this.os = os; this.desk.dataset.os = os; this._bar(); this._render(); }
    setLayout(l) { this.layout = l; }
    setConnected(on) { this.connected = on; this.hint.style.display = on ? 'none' : ''; this._bar(); }
    setBattery(p) { this.battery = p; this._bar(); }
    _bar() {
      const os = this.os, ph = this.connected ? 'PHONE ' + this.battery + '%' : 'NO PHONE', t = new Date(), clock = t.getHours() + ':' + String(t.getMinutes()).padStart(2, '0');
      if (os === 'macOS') { this.bar.innerHTML = '<span class="l"><b>FINDER</b><span>FILE</span><span>EDIT</span><span>VIEW</span><span>WINDOW</span></span><span class="r"><span>' + ph + '</span><span>' + clock + '</span></span>'; this.dock.innerHTML = ''; }
      else if (os === 'Windows') { this.bar.innerHTML = ''; this.dock.innerHTML = '<span class="start"></span><i></i><i></i><i></i><span class="tray">' + ph + ' &nbsp; ' + clock + '</span>'; }
      else { this.bar.innerHTML = '<span class="l"><b>ACTIVITIES</b></span><span class="c">' + clock + '</span><span class="r"><span>' + ph + '</span></span>'; this.dock.innerHTML = ''; }
    }
    _toast(text, sub, bar) { this.emit('osd', text + (sub ? '. ' + sub : '')); this.osd.innerHTML = '<b>' + text + '</b>' + (sub ? '<small>' + sub + '</small>' : '') + (bar != null ? '<div class="ob"><i style="width:' + bar + '%"></i></div>' : ''); this.osd.classList.add('on'); clearTimeout(this._ot); this._ot = setTimeout(() => this.osd.classList.remove('on'), 1400); }

    // ---- state -> view ----
    _render() {
      this.desk.classList.toggle('desk-shown', this.showDesk); this.desk.dataset.space = this.space;
      this.deskArea.style.display = this.space === 0 ? '' : 'none';
      ['notes', 'slides', 'page', 'player'].forEach(id => this.wins.querySelector('[data-win="' + id + '"]').classList.toggle('focus', this.focus_ === id));
      this.stage.innerHTML = '<h4>' + SLIDES[this.slide][0] + '</h4><p>' + SLIDES[this.slide][1] + '</p>'; this.sCount.textContent = (this.slide + 1) + ' / ' + SLIDES.length; this.blackEl.style.display = this.black ? '' : 'none';
      this.pageIn.style.setProperty('--z', this.pageZoom);
      this._notes(); this._player(); this._cursor();
      this.dim.style.opacity = String(clamp((100 - this.bright) / 100 * 0.75, 0, .75)); this.sleepEl.style.display = this.sleeping ? '' : 'none'; this.desk.classList.toggle('asleep', this.sleeping);
      this.mcEl.style.display = this.mc ? '' : 'none';
    }
    _notes() {
      const n = this.notes; this.noteBody.classList.toggle('empty', !n.text);
      const t = n.text, c = n.caret, caret = '<i class="caret' + (this.focus_ === 'notes' ? '' : ' off') + '"></i>';
      const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
      let html;
      if (n.sel) { const [a, b] = n.sel; html = esc(t.slice(0, a)) + '<mark>' + esc(t.slice(a, b)) + '</mark>' + esc(t.slice(b)); }
      else html = esc(t.slice(0, c)) + caret + esc(t.slice(c));
      if (n.find && n.find.q) { const q = n.find.q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'); html = html.replace(new RegExp('(' + q + ')', 'gi'), '<u>$1</u>'); }
      this.noteTxt.innerHTML = html || caret; this.noteBody.dataset.ph = 'Type from the phone’s Keyboard tab…';
      this.noteFind.style.display = n.find ? '' : 'none'; if (n.find) this.noteFind.textContent = 'Find: ' + (n.find.q || '') + (this.focus_ === 'notes' ? '▏' : '');
    }
    _player() {
      const p = this.player, tr = TRACKS[p.track]; this.mWin.el.classList.toggle('playing', p.playing);
      this.pTitle.innerHTML = '<small>' + (p.playing ? 'Now playing' : 'Paused') + '</small>' + tr[0];
      this.pBar.firstChild.style.width = (p.t / tr[1] * 100) + '%'; const f = s => Math.floor(s / 60) + ':' + String(Math.floor(s % 60)).padStart(2, '0'); this.pTime.textContent = f(p.t) + ' / ' + f(tr[1]);
      this.pVol.firstChild.style.width = (p.muted ? 0 : p.vol) + '%'; this.mWin.body.querySelector('[data-act="play"]').innerHTML = ico(p.playing ? 'screen_off' : 'play');
    }
    _cursor() {
      this.curEl.style.display = this.sleeping ? 'none' : ''; this.curEl.style.transform = 'translate(' + this.cx + 'px,' + this.cy + 'px)';
      this.laser.style.display = this.pointing && !this.sleeping ? '' : 'none'; this.laser.style.transform = 'translate(' + this.cx + 'px,' + this.cy + 'px)';
    }
    _step() { if (document.hidden) return; const p = this.player; if (p.playing && !this.sleeping) { p.t += 0.2; if (p.t >= TRACKS[p.track][1]) { p.track = (p.track + 1) % TRACKS.length; p.t = 0; } this._player(); } if (this._bar && (this._barT = (this._barT || 0) + 1) % 150 === 0) this._bar(); }

    // accent = a signal from the phone: the edge facing the phone flashes on every packet, a square leaves each click
    _signal() { if (matchMedia('(prefers-reduced-motion: reduce)').matches) return; if (this._sa) this._sa.cancel(); this._sa = this.sig.animate([{ opacity: 1 }, { opacity: 0 }], { duration: 320, easing: 'ease-out' }); }
    _mark() {
      if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
      const m = el('i', 'sc-mark'); m.style.left = this.cx + 'px'; m.style.top = this.cy + 'px'; this.desk.append(m);
      m.animate([{ transform: 'scale(.3)', opacity: 1 }, { transform: 'scale(1.7)', opacity: 0 }], { duration: 460, easing: 'cubic-bezier(.2,.8,.2,1)' }).onfinish = () => m.remove();
    }
    // ---- mouse from the phone ----
    move(dx, dy) {
      if (this.sleeping) return; this.cx = clamp(this.cx + dx * (W / 1440), 0, W - 2); this.cy = clamp(this.cy + dy * (W / 1440), 0, H - 2); this._cursor();
      if (this.drag) { this.drag.el.style.transform = 'translate(' + (this.drag.ox + this.cx - this.drag.sx) + 'px,' + (this.drag.oy + this.cy - this.drag.sy) + 'px)'; }
      this._hover(); this._signal(); this.emit('move');
    }
    // Our own hit test: elementsFromPoint ignores anything scrolled off the visible page.
    _under() {
      const r = this.desk.getBoundingClientRect(), s = this.scale, x = r.left + this.cx * s + 1, y = r.top + this.cy * s + 1;
      const skip = e => e.closest('.sc-cur,.sc-laser,.sc-dim,.sc-osd,.sc-spacetag,.sc-nophone,.sc-sleep,.sc-bar,.sc-dock');
      const pool = this.menu ? this.menuEl.querySelectorAll('*') : this.mc ? this.mcEl.querySelectorAll('*') : this.desk.querySelectorAll('.sc-win, .sc-win *');
      const list = [];
      pool.forEach(e => { if (skip(e)) return; const b = e.getBoundingClientRect(); if (b.width && b.height && x >= b.left && x <= b.right && y >= b.top && y <= b.bottom) list.push(e); });
      if (this.mc && !this.menu) list.push(this.mcEl);
      list.reverse(); return { list, x, y };
    }
    _hover() { const prev = this.desk.querySelector('.vhover'); const t = this._under().list.find(e => e.closest('[data-act],[data-drag],.sc-menu button,[data-space]')); const tgt = t && t.closest('[data-act],[data-drag],.sc-menu button,[data-space]'); if (prev !== tgt) { prev && prev.classList.remove('vhover'); tgt && tgt.classList.add('vhover'); } }
    _winAt() { const e = this._under().list.find(x => x.closest('.sc-win')); return e ? e.closest('.sc-win').dataset.win : null; }
    button(b, down) {
      if (this.sleeping) return;
      if (b === 'right') { if (down) this._context(); return; }
      if (b === 'middle') { if (down) { this._toast('Middle click', 'Opens links in a new tab, closes tabs'); this.emit('middle'); } return; }
      if (down) {
        this._mark(); this._signal();
        if (this.menu) { const hit = this._under().list.find(e => e.closest && e.closest('.sc-menu button')); this._menuHide(); if (hit) { this._toast(hit.closest('button').textContent); } return; }
        const hit = this._under().list[0]; const win = this._winAt(); if (win) { this.focus_ = win; this.emit('focus', win); }
        const act = hit && hit.closest('[data-act]'); const dr = hit && hit.closest('[data-drag]'); const sp = hit && hit.closest('[data-space]');
        this.down = { t: performance.now(), act, x: this.cx, y: this.cy };
        if (dr) { this.drag = { el: dr, sx: this.cx, sy: this.cy, ox: (dr._ox || 0), oy: (dr._oy || 0) }; dr.classList.add('lift'); this.emit('dragstart'); }
        if (sp) { this.space = +sp.dataset.space; this.mc = false; this._toast('Desktop ' + (this.space + 1)); this.emit('space'); }
        const now = performance.now(), dbl = now - this.lastClick.t < 380 && Math.hypot(this.lastClick.x - this.cx, this.lastClick.y - this.cy) < 20; this.lastClick = { t: now, x: this.cx, y: this.cy };
        if (win === 'notes' && hit && hit.closest('.notes-body')) { this._placeCaret(hit); if (dbl) this._selectWord(); }
        else if (dbl && win) { this._toast('Double click'); this.emit('dblclick'); }
        this._render();
      } else {
        if (this.drag) { const d = this.drag; d.el._ox = d.ox + this.cx - d.sx; d.el._oy = d.oy + this.cy - d.sy; d.el.classList.remove('lift'); this.drag = null; this.emit('drag'); }
        const act = this.down && this.down.act; this.down = null;
        if (act) { const now = this._under().list.find(e => e.closest && e.closest('[data-act]')); if (now && now.closest('[data-act]') === act) this._act(act.dataset.act); }
        this.emit('click');
      }
    }
    _placeCaret(hit) {
      const n = this.notes, r = this.desk.getBoundingClientRect(), x = r.left + this.cx * this.scale + 1, y = r.top + this.cy * this.scale + 1; let off = n.text.length;
      const range = document.caretRangeFromPoint ? document.caretRangeFromPoint(x, y) : null;
      if (range && this.noteTxt.contains(range.startContainer)) { const caret = this.noteTxt.querySelector('.caret'); const kids = [...this.noteTxt.childNodes]; let acc = 0; for (const k of kids) { if (k === range.startContainer) { off = acc + range.startOffset; break; } acc += k.nodeType === 3 ? k.textContent.length : (k.classList && k.classList.contains('caret') ? 0 : k.textContent.length); } }
      n.sel = null; n.caret = clamp(off, 0, n.text.length);
    }
    _selectWord() { const n = this.notes, t = n.text; let a = n.caret, b = n.caret; while (a > 0 && /\S/.test(t[a - 1])) a--; while (b < t.length && /\S/.test(t[b])) b++; if (b > a) { n.sel = [a, b]; n.caret = b; } }
    _act(a) {
      if (a === 'slide-next') this._slide(1); else if (a === 'slide-prev') this._slide(-1);
      else if (a === 'play') this._media(0xCD); else if (a === 'next') this._media(0xB5); else if (a === 'prev') this._media(0xB6); else if (a === 'mute') this._media(0xE2);
      this._render();
    }
    _context() { const items = this.os === 'macOS' ? ['Copy', 'Paste', 'Select All', 'Services'] : ['Copy', 'Paste', 'Select all', 'Properties']; this.menu = true; this.menuEl.innerHTML = items.map(i => '<button>' + i + '</button>').join(''); this.menuEl.style.cssText = 'display:block;left:' + (this.cx + 4) + 'px;top:' + (this.cy + 4) + 'px'; this.emit('rightclick'); }
    _menuHide() { this.menu = null; this.menuEl.style.display = 'none'; }
    // Would a wheel report of w scroll something under the cursor? If not, the page should get the wheel.
    canScroll(w) {
      if (this.sleeping || !w) return false; const win = this._winAt(), d = w * (this.os === 'macOS' ? 1 : -1);
      const e = win === 'page' ? this.pageBody : win === 'notes' ? this.noteBody : null; if (!e) return false;
      return d > 0 ? e.scrollTop < e.scrollHeight - e.clientHeight - 1 : e.scrollTop > 0;
    }
    canZoom() { return !this.sleeping && this._winAt() === 'page'; }
    scroll(w, p) {
      if (this.sleeping || !w) return; const win = this._winAt(), natural = this.os === 'macOS', dir = natural ? 1 : -1; const px = w * dir * 70;
      if (win === 'page') { this.pageBody.scrollTop += px; this.emit('scroll'); } else if (win === 'notes') { this.noteBody.scrollTop += px; this.emit('scroll'); }
      else if (win === 'player') { this._volume(-(w * dir) * 0 + 0); } else if (win === 'slides') { /* a wheel does nothing on a slide */ }
      else if (win == null && this.mc) { /* overview */ }
      this._hover();
    }

    // ---- keys from the phone ----
    keys(mods, key, meta) {
      if (this.sleeping) return; const os = this.os, g = k => A.gestureKeys(os, k);
      const is = (arr) => arr[0] === mods && arr[1] === key;
      if (key !== 0 || os === 'Linux') {
        if (is(g('left'))) return this._space(1); if (is(g('right'))) return this._space(-1); if (is(g('up'))) return this._overview(); if (is(g('down'))) return this._showDesktop();
        if (is(g('zoomIn'))) return this._zoom(1); if (is(g('zoomOut'))) return this._zoom(-1);
      }
      const cmd = os === 'macOS' ? A.GUI : A.CTRL;
      if ((mods & cmd) === cmd && !(mods & ~cmd & ~A.SHIFT)) { const ch = A.charFromKeys(0, key, 'us', 'macOS'); if (ch && 'zxcvaf'.includes(ch) && this._edit(ch)) return; }
      const f = this.focus_;
      if (key === A.K.ESC) { if (this.mc) { this.mc = false; } else if (this.notes.find) this.notes.find = null; else if (this.black) this.black = false; this._render(); return; }
      if (f === 'slides') { if (key === A.K.RIGHT || key === A.K.DOWN || key === A.K.SPACE) this._slide(1); else if (key === A.K.LEFT || key === A.K.UP) this._slide(-1); else { const ch = A.charFromKeys(mods, key, this.layout, os); if (ch === 'b' || ch === '.') { this.black = !this.black; this.emit('black'); } } this._render(); return; }
      if (f === 'player') { if (key === A.K.RIGHT) this._seek(5); else if (key === A.K.LEFT) this._seek(-5); else if (key === A.K.SPACE) this._media(0xCD); this._render(); return; }
      if (f === 'page') { const d = key === A.K.DOWN ? 1 : key === A.K.UP ? -1 : 0; if (d) this.pageBody.scrollTop += d * 90; this._render(); return; }
      this._typeIn(mods, key, meta);
    }
    _typeIn(mods, key, meta) {
      const n = this.notes, K = A.K; if (n.find) return this._typeFind(mods, key);
      const snap = () => n.undo.push([n.text, n.caret]); if (n.undo.length > 60) n.undo.shift();
      if (key === K.BACKSPACE) { snap(); if (n.sel) { n.text = n.text.slice(0, n.sel[0]) + n.text.slice(n.sel[1]); n.caret = n.sel[0]; n.sel = null; } else if (n.caret > 0) { n.text = n.text.slice(0, n.caret - 1) + n.text.slice(n.caret); n.caret--; } }
      else if (key === K.LEFT) { n.caret = n.sel ? n.sel[0] : Math.max(0, n.caret - 1); n.sel = null; } else if (key === K.RIGHT) { n.caret = n.sel ? n.sel[1] : Math.min(n.text.length, n.caret + 1); n.sel = null; }
      else if (key === K.UP || key === K.DOWN) { n.sel = null; const lines = n.text.split('\n'); let acc = 0, li = 0; for (; li < lines.length; li++) { if (n.caret <= acc + lines[li].length) break; acc += lines[li].length + 1; } const col = n.caret - acc, to = li + (key === K.UP ? -1 : 1); if (to >= 0 && to < lines.length) { let s = 0; for (let i = 0; i < to; i++) s += lines[i].length + 1; n.caret = s + Math.min(col, lines[to].length); } }
      else if (key === K.ENTER) { snap(); this._insert('\n'); } else if (key === K.TAB) { snap(); this._insert('  '); }
      else {
        const ch = A.charFromKeys(mods, key, this.layout, this.os);
        if (ch && ch !== '\n' && ch !== '\t') { snap(); this._insert(ch); this.emit('type'); }
        if (meta && meta.typed && ch !== meta.typed) this._mismatch(meta.typed, ch); // the phone and the computer disagree about the keyboard
      }
      this._render(); this.noteBody.scrollTop = this.noteBody.scrollHeight;
    }
    _mismatch(sent, got) {
      this._toast('Layout ≠ layout', 'phone sent “' + sent + '” · ' + (got ? 'computer typed “' + got + '”' : 'this keyboard has no such key'));
      const w = this.wins.querySelector('[data-win="notes"]'); w.classList.remove('mismatch'); void w.offsetWidth; w.classList.add('mismatch'); this.emit('layoutmismatch');
    }
    _insert(s) { const n = this.notes; if (n.sel) { n.text = n.text.slice(0, n.sel[0]) + n.text.slice(n.sel[1]); n.caret = n.sel[0]; n.sel = null; } n.text = n.text.slice(0, n.caret) + s + n.text.slice(n.caret); n.caret += s.length; }
    _typeFind(mods, key) { const f = this.notes.find; if (key === A.K.BACKSPACE) f.q = f.q.slice(0, -1); else if (key === A.K.ENTER) this.notes.find = null; else { const ch = A.charFromKeys(mods, key, this.layout, this.os); if (ch && ch.length === 1) f.q += ch; } this._render(); }
    _edit(ch) {
      const n = this.notes; if (this.focus_ !== 'notes' && ch !== 'a') { if (ch === 'f') { this.focus_ = 'notes'; } else return false; }
      if (ch === 'z') { const u = n.undo.pop(); if (u) { n.text = u[0]; n.caret = u[1]; n.sel = null; } this._toast('Undo'); }
      else if (ch === 'a') { if (n.text) { n.sel = [0, n.text.length]; n.caret = n.text.length; } this._toast('Select all'); }
      else if (ch === 'c') { if (n.sel) { n.clip = n.text.slice(...n.sel); this._toast('Copied'); } }
      else if (ch === 'x') { if (n.sel) { n.undo.push([n.text, n.caret]); n.clip = n.text.slice(...n.sel); n.text = n.text.slice(0, n.sel[0]) + n.text.slice(n.sel[1]); n.caret = n.sel[0]; n.sel = null; this._toast('Cut'); } }
      else if (ch === 'v') { if (n.clip) { n.undo.push([n.text, n.caret]); this._insert(n.clip); this._toast('Pasted'); } }
      else if (ch === 'f') { n.find = { q: '' }; this._toast('Find'); }
      this.emit('shortcut'); this._render(); return true;
    }
    _slide(d) { this.slide = clamp(this.slide + d, 0, SLIDES.length - 1); this.black = false; this.emit('slide'); }
    _space(d) { this.space = (this.space + d + 3) % 3; this.mc = false; const l = A.HELP_SHORTCUTS[this.os]; this._toast('Desktop ' + (this.space + 1), d > 0 ? l[0] : l[1]); this.emit('space'); this._render(); }
    _overview() { this.mc = !this.mc; this.showDesk = false; this.mcEl.innerHTML = [0, 1, 2].map(i => '<div class="mcd' + (i === this.space ? ' cur' : '') + '" data-space="' + i + '"><span>Desktop ' + (i + 1) + '</span></div>').join(''); this.emit('overview'); this._render(); }
    _showDesktop() { this.showDesk = !this.showDesk; this.mc = false; this.emit('showdesk'); this._render(); }
    _zoom(d) { this.pageZoom = clamp(+(this.pageZoom + d * 0.15).toFixed(2), 0.7, 1.9); this._toast('Zoom ' + Math.round(this.pageZoom * 100) + '%'); this.emit('zoom'); this._render(); }

    // ---- media keys ----
    media(u) { if (this.sleeping) return; this._media(u); this._render(); }
    _media(u) {
      const p = this.player;
      if (u === 0xCD) { p.playing = !p.playing; this._toast(p.playing ? 'Play' : 'Pause'); } else if (u === 0xB5) { p.track = (p.track + 1) % TRACKS.length; p.t = 0; this._toast('Next track', TRACKS[p.track][0]); }
      else if (u === 0xB6) { if (p.t > 3) p.t = 0; else p.track = (p.track + TRACKS.length - 1) % TRACKS.length; this._toast('Previous track', TRACKS[p.track][0]); }
      else if (u === 0xE2) { p.muted = !p.muted; this._toast(p.muted ? 'Muted' : 'Volume ' + p.vol + '%', '', p.muted ? 0 : p.vol); }
      else if (u === 0xE9 || u === 0xEA) this._volume(u === 0xE9 ? 6 : -6);
      else if (u === 0x6F || u === 0x70) { this.bright = clamp(this.bright + (u === 0x6F ? 6 : -6), 10, 100); this._toast('Brightness ' + this.bright + '%', '', this.bright); this.emit('brightness'); }
      this.emit('media');
    }
    _volume(d) { if (!d) return; const p = this.player; p.muted = false; p.vol = clamp(p.vol + d, 0, 100); this._toast('Volume ' + p.vol + '%', '', p.vol); this._player(); this.emit('volume'); }
    _seek(s) { const p = this.player; p.t = clamp(p.t + s, 0, TRACKS[p.track][1] - 1); this._toast((s > 0 ? 'Forward ' : 'Back ') + Math.abs(s) + ' s'); this.emit('seek'); }

    // ---- misc ----
    setPointing(on) { this.pointing = on; this._cursor(); }
    sleep(on) { this.sleeping = on; this._render(); }
    focus(id) { this.focus_ = id; this._render(); }
  }
  A.Scene = Scene;
})();

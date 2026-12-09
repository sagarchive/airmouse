/* Screens of the AirMouse phone, a port of Screens.kt with the same dp values, labels and order. */
(function () {
  'use strict';
  const A = window.AM, P = A.Phone.prototype, { el, ico, MEDIA, USAGE, REPEAT } = A.PhoneUtil;
  const OSES = ['macOS', 'Windows', 'Linux'], LAYOUTS = ['us', 'uk', 'de'], LAYOUT_NAMES = { us: 'US', uk: 'UK', de: 'German' };
  const STRIP_MODES = ['tap', 'left', 'right', 'off'], STRIP_LABELS = ['On tap', 'Left', 'Right', 'Off'];
  const SCROLL_SPEEDS = ['slow', 'normal', 'fast'], SCROLL_SPEED_LABELS = ['Slow', 'Normal', 'Fast'];
  const HAPTICS = ['off', 'light', 'strong'], HAPTIC_LABELS = ['Off', 'Light', 'Strong'];
  const START_SCREENS = ['last', 'pad', 'air', 'keys', 'remote'], START_LABELS = ['Last used', 'Trackpad', 'Air mouse', 'Keyboard', 'Remote'];
  const TALK_MINUTES = [0, 5, 10, 15, 20, 30], TALK_LABELS = ['Count up', '5 min', '10 min', '15 min', '20 min', '30 min'];
  const THEMES = ['system', 'light', 'dark'], THEME_LABELS = ['System', 'Light', 'Dark'];
  const TABS = [['pad', 'Trackpad', 'Trackpad mode', 'pad'], ['air', 'Air mouse', 'Air mouse mode', 'air'], ['keys', 'Keyboard', 'Keyboard', 'keys'], ['remote', 'Remote', 'Slides and media remote', 'remote']];
  const MEDIA_PICKER = [['prev', 'prev', 'Previous track'], ['play', 'play', 'Play or pause'], ['next', 'next', 'Next track'], ['mute', 'mute', 'Mute'], ['vol', 'vol_up', 'Volume buttons'], ['bright', 'bright_up', 'Brightness buttons']];
  const SHORTCUTS = [['undo', 'Undo'], ['cut', 'Cut'], ['copy', 'Copy'], ['paste', 'Paste'], ['all', 'All'], ['find', 'Find']];
  const ROW2 = [['tab', 'Tab'], ['←', 'Left arrow'], ['↑', 'Up arrow'], ['↓', 'Down arrow'], ['→', 'Right arrow'], ['⏎', 'Enter']];
  const KEY_ICONS = { '←': 'key_left', '↑': 'key_up', '↓': 'key_down', '→': 'key_right', '⌫': 'key_backspace', '⏎': 'key_enter' };
  const KEY_TEXT = { esc: 'Esc', tab: 'Tab' };
  const NOTICES = {
    perm: ['Permission needed', 'Allow Nearby devices to continue.', 'AirMouse uses Bluetooth only to act as a mouse and keyboard. Android stopped asking, so turn it on in app settings.', 'Open app settings', 'Ask again'],
    btoff: ['Bluetooth off', 'Bluetooth is off.', 'Turn it on and AirMouse reconnects to your last computer by itself.', 'Turn on Bluetooth', null],
    unsupported: ['Not supported', 'This phone can’t act as a mouse.', 'Its Android build doesn’t include the Bluetooth HID device profile (needs Android 9+, and some makers remove it). Nothing on the computer can change this.', 'Close AirMouse', null],
  };

  // text: sp size, weight and the Kit.label options (em = letter spacing in em, lh = line height multiplier)
  const L = (text, sp, w, o) => { o = o || {}; const e = el('div', 't ' + (o.cls || ''), { text: text });
    let st = 'font-size:' + sp + 'px;font-weight:' + (w || 400) + ';';
    if (o.color) st += 'color:' + o.color + ';'; if (o.em) st += 'letter-spacing:' + o.em + 'em;'; if (o.lh) st += 'line-height:' + (sp * o.lh) + 'px;';
    if (o.caps) st += 'text-transform:uppercase;'; if (o.center) st += 'text-align:center;'; if (o.mt) st += 'margin-top:' + o.mt + 'px;'; if (o.mb) st += 'margin-bottom:' + o.mb + 'px;';
    if (o.max) st += 'max-width:' + o.max + 'px;'; e.style.cssText = st; return e; };
  const rule = () => el('div', 'rule-h'), ruleV = () => el('div', 'rule-v');
  const svgEl = (name, cls) => { const w = document.createElement('span'); w.innerHTML = ico(name, cls); return w.firstChild; };
  const ibtn = (icon, desc, fn, cls) => { const b = el('button', 'ibtn pressable ' + (cls || ''), { 'aria-label': desc, onclick: fn }); b.innerHTML = ico(icon); return b; };
  const btn = (kind, text, fn, icon) => { const b = el('button', 'am-btn ' + kind, { onclick: fn }); b.append(el('span', '', { text })); if (icon) b.insertAdjacentHTML('beforeend', ico(icon)); return b; };
  const press = (node, down, up) => { // pointer press and release, plus Enter / Space for the keyboard
    node.addEventListener('pointerdown', e => { if (e.button) return; (() => { try { node.setPointerCapture(e.pointerId); } catch (_) { } })(); node.classList.add('pressed'); down(e); });
    const end = e => { if (!node.classList.contains('pressed')) return; node.classList.remove('pressed'); up(e); };
    node.addEventListener('pointerup', end); node.addEventListener('pointercancel', end);
    node.addEventListener('keydown', e => { if ((e.key === 'Enter' || e.key === ' ') && !e.repeat) { e.preventDefault(); down(e); setTimeout(() => up(e), 60); } });
  };
  const repeatWhileHeld = (node, action) => {
    let t = 0, gap = 160;
    const again = () => { action(); gap = Math.max(45, Math.floor(gap * 0.85)); t = setTimeout(again, gap); };
    node.addEventListener('pointerdown', e => { if (e.button) return; (() => { try { node.setPointerCapture(e.pointerId); } catch (_) { } })(); node.classList.add('pressed'); action(); gap = 160; t = setTimeout(again, 350); });
    const end = () => { node.classList.remove('pressed'); clearTimeout(t); };
    node.addEventListener('pointerup', end); node.addEventListener('pointercancel', end);
    node.addEventListener('keydown', e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); action(); } });
  };
  const cssVar = (ph, n) => getComputedStyle(ph.el).getPropertyValue(n).trim();

  // ---- build dispatcher ----
  P.build = function (screen) {
    switch (screen) {
      case 'onboard': return this.onboard();
      case 'perm': case 'btoff': case 'unsupported': return this.notice(screen);
      case 'pair': return this.pairScreen();
      case 'computers': return this.computersScreen();
      case 'settings': return this.settingsScreen();
      case 'help': return this.helpScreen();
      default: return this.inUseScreen(screen);
    }
  };
  // A scrollable list. The wheel is handled here as well as natively, so lists scroll inside the tilted 3D phone too;
// at the end of a list the wheel goes on to scroll the page.
const scroller = (child, fill) => {
  const s = el('div', 'am-scroll' + (fill ? ' fill' : ''), { tabindex: 0 }); s.append(child);
  s.addEventListener('wheel', e => {
    if (e.ctrlKey || e.metaKey) return; const dy = (e.deltaMode === 1 ? e.deltaY * 18 : e.deltaMode === 2 ? e.deltaY * s.clientHeight : e.deltaY) / (parseFloat(getComputedStyle(s).zoom) || 1);
    const max = s.scrollHeight - s.clientHeight; if (max <= 0) return;
    const next = Math.max(0, Math.min(max, s.scrollTop + dy)); if (next === s.scrollTop) return; // at an end: let the page have it
    s.scrollTop = next; e.preventDefault();
  }, { passive: false });
  return s;
};

  P.onboard = function () {
    const v = el('div', 'v hctr', { style: 'padding:48px 24px 24px' });
    const tile = el('div', 'am-icon-tile'); tile.innerHTML = ico('launcher_foreground'); v.append(tile);
    v.append(L('AirMouse', 12, 800, { em: .14, caps: true, color: 'var(--accInk)', mt: 24, center: true }));
    v.append(L('Your phone,\nas a mouse.', 44, 800, { em: -.025, lh: 1, mt: 12, center: true }));
    v.append(L('Pairs as a standard Bluetooth mouse and keyboard. Nothing to install on the computer. No account, no internet.', 16, 400, { color: 'var(--mut)', lh: 1.5, mt: 20, center: true, max: 320 }));
    v.append(el('div', 'fl'));
    const rows = el('div', 'v', { style: 'align-self:stretch' }); rows.append(rule());
    [['01', 'Allow Bluetooth access'], ['02', 'Pair from your computer'], ['03', 'Keep your eyes on the screen']].forEach(([n, t]) => {
      rows.append(el('div', 'am-rowline', {}, L(n, 16, 800, { color: 'var(--accInk)', cls: '' }), el('span', '', { style: 'width:0' })));
      const r = rows.lastChild; r.firstChild.style.width = '48px'; r.append(L(t, 16, 600)); rows.append(rule());
    });
    v.append(rows); const b = btn('primary', 'Allow Bluetooth access', () => this.nav('allow'), 'arrow_right'); b.style.cssText = 'align-self:stretch;margin-top:24px'; v.append(b);
    return scroller(v, true);
  };

  P.notice = function (key) {
    const n = NOTICES[key]; const v = el('div', 'v hctr', { style: 'padding:48px 24px 24px' });
    const g = el('div', 'am-glyph', { style: 'margin-top:72px' }); g.innerHTML = ico('alert'); v.append(g);
    v.append(L(n[0], 12, 800, { em: .14, caps: true, color: 'var(--accInk)', mt: 24, center: true }));
    v.append(L(n[1], 34, 800, { em: -.02, lh: 1.08, mt: 12, center: true }));
    v.append(L(n[2], 16, 400, { color: 'var(--mut)', lh: 1.5, mt: 16, center: true, max: 330 }));
    v.append(el('div', 'fl'));
    if (n[4]) { const s = btn('secondary', n[4], () => this.noticeAction(key, 'secondary')); s.style.cssText = 'align-self:stretch;margin-bottom:12px'; v.append(s); }
    const p = btn('primary', n[3], () => this.noticeAction(key, 'primary')); p.style.cssText = 'align-self:stretch'; v.append(p);
    return scroller(v, true);
  };

  P.segmented = function (desc, labels, onPick, get, style) {
    const g = el('div', 'am-seg boxed', { role: 'radiogroup', 'aria-label': desc }); const cells = [];
    labels.forEach((l, i) => { if (i) g.append(ruleV()); const c = el('button', 'cell', { role: 'radio', text: l, onclick: () => { onPick(i); this.update(); } }); cells.push(c); g.append(c); });
    this.bind(() => { const s = get(); cells.forEach((c, i) => { c.classList.toggle('on', i === s); c.setAttribute('aria-checked', i === s); }); });
    return g;
  };
  P.osPicker = function (desc) { return this.segmented(desc, OSES, i => this.setOs(OSES[i]), () => OSES.indexOf(this.currentOs)); };

  P.pairScreen = function () {
    const v = el('div', 'v', { style: 'min-height:100%' });
    const bar = el('div', 'hz hctr', { style: 'height:56px;padding:0 4px;flex:none' }, ibtn('back', 'Back', () => this.nav('stopPair'))); v.append(bar);
    const body = el('div', 'v', { style: 'padding:8px 24px 0' }); const status = el('div', 'hz ctr');
    const sq = el('div', 'amblink-sq', { style: 'width:10px;height:10px;margin-right:8px;background:var(--acc);animation:amblink 1s steps(1,end) infinite' }); const cd = L('', 12, 800, { em: .14, color: 'var(--accInk)' });
    status.append(sq, cd); body.append(status);
    body.append(L('Pair from your computer', 30, 800, { em: -.015, lh: 1.05, mt: 14, center: true }));
    const nameBox = el('div', 'v', { style: 'margin-top:24px' }); nameBox.append(el('div', 'rule-h rule-ink'));
    const inner = el('div', 'v hctr', { style: 'background:var(--sf);padding:20px' }); inner.append(L('Choose this name in its Bluetooth list', 13, 400, { color: 'var(--mut)', center: true }));
    const ph = L('', 28, 800, { em: -.01, mt: 4, center: true }); inner.append(ph); nameBox.append(inner); body.append(nameBox);
    const op = this.osPicker('Computer type'); op.style.marginTop = '24px'; body.append(op);
    const steps = L('', 15, 600, { lh: 1.5, mt: 16, center: true }); body.append(steps);
    const wrap = el('div', 'v', { style: 'flex:1 1 auto' }); wrap.append(body, el('div', 'fl'));
    const foot = el('div', 'v', { style: 'padding:0 24px 24px' }); foot.append(el('div', 'am-slidebar'), L('Waiting for your computer…', 14, 400, { color: 'var(--mut)', mt: 12, mb: 16, center: true }), btn('secondary', 'Stop pairing', () => this.nav('stopPair')));
    wrap.append(foot); v.append(wrap);
    this.bind(() => { const s = this.discoverable; cd.textContent = 'DISCOVERABLE · ' + Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); ph.textContent = this.phoneName; steps.textContent = A.PAIR_STEPS[this.currentOs].replace('%s', this.phoneName); });
    return scroller(v, true);
  };

  P.computersScreen = function () {
    const v = el('div', 'v', { style: 'height:100%' });
    const head = el('div', 'v hctr', { style: 'padding:32px 24px 20px;flex:none' }); head.append(L('Computers', 28, 800, { em: -.015, center: true }), L('Paired with this phone. Phones and headphones are hidden.', 14, 400, { color: 'var(--mut)', mt: 6, center: true }));
    v.append(head, el('div', 'rule-h rule-ink'));
    const list = el('div', 'v'); v.append(scroller(list));
    const foot = el('div', 'v', { style: 'padding:12px 24px 24px;flex:none' }); foot.append(L('Reconnects to the last computer on launch.', 13, 400, { color: 'var(--mut)', mb: 12, center: true }), btn('primary', 'Pair a new computer', () => this.nav('pair'), 'plus'));
    v.append(foot);
    this.bind(() => {
      list.replaceChildren();
      this.computers.forEach(c => {
        const st = c.id === this.connecting ? ['Connecting…', 'connecting'] : c.id === this.failed ? ['Could not connect. Check it is on, awake and nearby', 'failed'] : c.id === this.host_ ? ['Connected', ''] : c.id === this.saved ? ['Last used · connects automatically', ''] : ['Paired', ''];
        const row = el('button', 'am-comp pressable', { 'aria-label': c.name + ', ' + c.os, onclick: () => this.pick(c.id) });
        const col = el('div', 'col'); col.append(el('div', 'os', { text: c.os }), el('div', 'nm', { text: c.name }), el('div', 'st ' + st[1], { text: st[0] })); row.append(col); row.insertAdjacentHTML('beforeend', ico('chevron_right'));
        list.append(row, rule());
      });
    });
    return v;
  };

  // ---- in use: header, tabs, then the tab's body ----
  P.header = function () {
    const bar = el('div', 'am-header'); const dot = el('div', 'dot'); const col = el('div', 'col', { onclick: () => this.nav('computers') });
    const name = el('div', 'name'), sub = el('div', 'sub'); col.append(name, sub);
    bar.append(dot, col, ibtn('laptop', 'Switch computer', () => this.nav('computers')), ibtn('settings', 'Settings', () => this.nav('settings')));
    this.bind(() => { name.textContent = this.computerName; dot.classList.toggle('blink', this.retrying); sub.className = 'sub' + (this.retrying ? ' retry' : ''); sub.textContent = this.retrying ? 'Reconnecting · every 3 s' : 'Connected · ' + this.os; });
    return bar;
  };
  P.tabsRow = function (screen) {
    const row = el('div', 'am-tabs', { role: 'tablist' }); let i = 0;
    TABS.filter(t => this.s.remoteTab || t[0] !== 'remote').forEach(t => { if (i++) row.append(ruleV()); const on = t[0] === screen; row.append(el('button', on ? 'on' : '', { role: 'tab', 'aria-selected': on, 'aria-label': t[2], text: t[1], onclick: () => this.tool(t[3]) })); });
    return [rule(), row, rule()];
  };
  P.mediaRow = function () {
    const keys = MEDIA.filter(m => this.s.mediaKeys.includes(m[1])); if (!keys.length) return [];
    const row = el('div', 'am-media'); keys.forEach((m, i) => { if (i) row.append(ruleV()); const b = ibtn(m[0], m[3], () => this.media(m[2])); b.classList.add('fl'); row.append(b); });
    return [row, rule()];
  };
  P.inUseScreen = function (screen) {
    const v = el('div', 'v', { style: 'height:100%' });
    const head = this.header(); v.append(head, ...this.tabsRow(screen));
    this.topRow = [];
    if (screen === 'air') { v.append(...this.mediaRow(), this.airArea(), this.clickBar()); }
    else if (screen === 'keys') {
      this.topRow = this.mediaRow(); v.append(...this.topRow);
      const pad = this.padEl(true); pad.style.cssText += ';flex:1 1 0;min-height:0'; v.append(pad, this.keyboardPanel(), this.softKeyboard());
      const fit = () => {
        const room = pad.clientHeight, shown = this.topRow[0] && this.topRow[0].style.display !== 'none', hs = head.style.display !== 'none';
        let want = null;
        if (shown && room < 120) want = [this.topRow, 'none']; else if (hs && room < 48) want = [[head], 'none'];
        else if (!hs && room > 48 + 56 + 16) want = [[head], ''] ; else if (this.topRow.length && !shown && room > 120 + 50 + 16) want = [this.topRow, ''];
        if (want) want[0].forEach(x => { x.style.display = want[1]; });
      };
      new ResizeObserver(() => requestAnimationFrame(fit)).observe(pad);
    }
    else if (screen === 'remote') v.append(this.remotePanel());
    else { v.append(...this.mediaRow()); const area = el('div', 'am-pad-area'); this.withStrip(area, this.padEl(false)); v.append(area, this.clickBar()); }
    return v;
  };

  // pad: the trackpad surface
  P.padEl = function (mini) {
    const pad = el('div', 'am-pad', { role: 'application', tabindex: 0, 'aria-label': 'Trackpad. Move the mouse over it to move the cursor, or use the arrow keys. Enter taps. One finger moves, tap clicks, two fingers scroll.' });
    pad.append(el('div', 'cursor-ring'));
    if (!mini) {
      const hints = el('div', 'hints'); pad.append(hints);
      const draw = () => { hints.replaceChildren(); if (this.padTouched || this.retrying) return; const lines = A.padHints(this.s.tapClick); lines.forEach((t, i) => hints.append(el('div', 'hint', { text: t, style: 'top:calc(50% + ' + (-(lines.length - 1) * 11 - 10 + i * 22) + 'px)' }))); };
      this.bind(draw); this.hoverFirst = () => { if (!this.padTouched) { this.padTouched = true; draw(); } };
    }
    const retry = el('div', 'retry'); retry.innerHTML = '<div><b>Reconnecting…</b><span>Paused until the computer is back · retrying every 3 s</span></div>'; pad.append(retry);
    const dbg = el('div', 'debug'); pad.append(dbg);
    this.bind(() => { retry.style.display = this.retrying ? '' : 'none'; if (mini) retry.querySelector('span').style.display = 'none'; dbg.style.display = this.s.debug ? '' : 'none'; dbg.textContent = this.fingersShown + ' finger' + (this.fingersShown === 1 ? '' : 's') + ' · last ' + this.lastGesture; });
    this.attachPad(pad, mini); this.pad = pad; return pad;
  };
  P.withStrip = function (area, main) {
    const strip = this.s.strip; if (strip === 'off') { area.append(main); return; }
    const onLeft = (strip === 'left') !== this.s.leftHanded;
    const st = el('div', 'am-strip', { role: 'slider', 'aria-label': 'Scroll wheel. Drag up or down.', tabindex: 0, style: 'width:52px' });
    const col = el('div', 'col'); col.insertAdjacentHTML('beforeend', ico('chevron_up'));
    const dashes = el('div', 'dashes'); const cv = el('canvas'); dashes.append(cv); col.append(dashes); col.insertAdjacentHTML('beforeend', ico('chevron_down'));
    onLeft ? st.append(col, el('div', 'rule')) : st.append(el('div', 'rule'), col);
    const paintDashes = () => { const w = dashes.clientWidth || 16, h = dashes.clientHeight; if (!h) return; const d = devicePixelRatio || 1; cv.width = w * d; cv.height = h * d; const c = cv.getContext('2d'); c.scale(d, d); c.fillStyle = cssVar(this, '--ink'); for (let y = 0; y < h; y += 10) { const t = y / h, f = Math.max(0, Math.min(t, 1 - t, .2) / .2); c.globalAlpha = f; c.fillRect(0, y, w, 2); } };
    onLeft ? area.append(st, main) : area.append(main, st);
    new ResizeObserver(paintDashes).observe(dashes); this.bind(() => { if (strip === 'tap') st.classList.toggle('hidden', !this.stripOpen); requestAnimationFrame(paintDashes); });
    let ly = null; const acc = new A.Accumulator();
    st.addEventListener('pointerdown', e => { (() => { try { st.setPointerCapture(e.pointerId); } catch (_) { } })(); ly = e.clientY; });
    st.addEventListener('pointermove', e => { if (ly == null) return; const dy = (e.clientY - ly) / this.scale; ly = e.clientY; const w = acc.take(-dy / 20 * A.SCROLL_GAIN[this.s.scrollSpeed] * -1); if (w) this.scrollOut(w, 0); });
    st.addEventListener('pointerup', () => { ly = null; }); st.addEventListener('pointercancel', () => { ly = null; });
    st.addEventListener('wheel', e => { const k = (this.os === 'macOS') !== this.s.natural ? -1 : 1; if (this.io.canScroll && !this.io.canScroll(Math.sign(e.deltaY) * k)) return; e.preventDefault(); const w = acc.take(e.deltaY / 20 * A.SCROLL_GAIN[this.s.scrollSpeed] * 1.4); if (w) this.scrollOut(w, 0); }, { passive: false });
  };
  P.clickBar = function () {
    const bar = el('div', 'am-clickbar'); bar.append(rule()); const row = el('div', 'row'); bar.append(row);
    const cell = (label, name, desc) => { const c = el('button', 'cell', { 'aria-label': desc, text: label }); press(c, () => this.button(name, true), () => this.button(name, false)); return c; };
    const left = cell('LEFT', 'left', 'Left click. Hold and move on the pad to drag.'), right = cell('RIGHT', 'right', 'Right click');
    row.append(this.s.leftHanded ? right : left, ruleV());
    if (this.s.strip === 'tap') { const w = el('button', 'wheel pressable on-sf2', { 'aria-label': 'Show or hide scroll strip', style: 'width:50px', onclick: () => { this.stripOpen = !this.stripOpen; this.update(); } }); w.innerHTML = ico('scroll'); row.append(w, ruleV()); this.bind(() => { w.classList.toggle('on', this.stripOpen); w.setAttribute('aria-pressed', this.stripOpen); }); }
    row.append(this.s.leftHanded ? left : right); return bar;
  };

  // air panel
  P.airArea = function () {
    const area = el('div', 'am-pad-area'); const panel = el('div', 'am-air', { role: 'application', 'aria-label': 'Air mouse panel' });
    const ret = el('div', 'ret'); const cv = el('canvas', '', { width: 336, height: 336 }); ret.append(cv);
    const c = cv.getContext('2d'); c.scale(2, 2);
    this.bind(() => { c.clearRect(0, 0, 168, 168); const fade = (t, e) => Math.max(0, Math.min(t, 1 - t, e) / e); c.fillStyle = cssVar(this, '--ink'); for (let i = -7; i <= 7; i++) { const off = i * 12; c.globalAlpha = fade((84 + off) / 168, .35); c.beginPath(); c.arc(84 + off, 84, 1.6, 0, 7); c.fill(); c.globalAlpha = fade((84 + off) / 168, .35); c.beginPath(); c.arc(84, 84 + off, 1.6, 0, 7); c.fill(); } c.fillStyle = cssVar(this, '--acc'); c.globalAlpha = .18; c.beginPath(); c.arc(84, 84, 17, 0, 7); c.fill(); c.globalAlpha = 1; c.beginPath(); c.arc(84, 84, 9, 0, 7); c.fill(); });
    const chip = el('div', 'chip'); const pct = el('span'); chip.append(el('i'), pct);
    const legend = el('div', 'legend'); panel.append(ret, chip, legend);
    this.bind(() => { pct.textContent = 'AIR · ' + this.s.airPct + '%'; const lines = A.airLegend(this.s.clutch, this.s.strip); legend.replaceChildren(...lines.map(l => el('div', '', { text: l[0] + ' · ' + l[1] }))); panel.classList.toggle('held', this.thumbDown); });
    // thumb: tap = click, two fingers = right click, hold = hold the left button (or move, with Hold to move)
    const air = new A.AirTaps((b, d) => this.button(b, d)); const pts = new Map(); let loop = 0;
    const frame = () => { loop = 0; air.tick(performance.now()); if (air.needsTick) loop = requestAnimationFrame(frame); };
    const upd = () => { air.holdDrag = !this.s.clutch; const r = panel.getBoundingClientRect(); const was = air.thumbDown; air.update([...pts.values()].map(p => [(p.x - r.left) / this.scale, (p.y - r.top) / this.scale]), performance.now()); if (air.thumbDown !== this.thumbDown) { this.thumbDown = air.thumbDown; if (this.thumbDown && this.s.clutch) { this._ax = 0; this._ay = 0; } this.update(); } if (!loop && air.needsTick) loop = requestAnimationFrame(frame); };
    panel.addEventListener('pointerdown', e => { (() => { try { panel.setPointerCapture(e.pointerId); } catch (_) { } })(); if (e.pointerType === 'mouse' && e.button === 2) { pts.set(1, { x: e.clientX, y: e.clientY }); pts.set(2, { x: e.clientX + 30, y: e.clientY }); upd(); return; } pts.set(e.pointerId, { x: e.clientX, y: e.clientY }); upd(); });
    panel.addEventListener('pointermove', e => { if (pts.has(e.pointerId)) { pts.set(e.pointerId, { x: e.clientX, y: e.clientY }); upd(); } });
    const end = e => { if (e.pointerType === 'mouse' && e.button === 2) { pts.clear(); upd(); return; } pts.delete(e.pointerId); upd(); };
    panel.addEventListener('pointerup', end); panel.addEventListener('pointercancel', end); panel.addEventListener('contextmenu', e => e.preventDefault());
    this.airPanel = panel; this.withStrip(area, panel); return area;
  };

  // keyboard tab
  P.keyboardPanel = function () {
    const panel = el('div', 'am-kb'); panel.append(rule());
    const fr = el('div', 'fieldrow'); const field = el('div', 'field'); const input = el('input', '', { type: 'text', inputmode: 'none', autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false', 'aria-label': 'Text sent to computer', maxlength: 80 });
    field.append(input); fr.append(field); this.fieldEl = input;
    const clipRule = ruleV(); const clip = el('button', 'clip pressable', { 'aria-label': 'Type phone clipboard on the computer', onclick: () => this.typeClipboard() }); clip.innerHTML = ico('clipboard'); fr.append(clipRule, clip); panel.append(fr, rule());
    input.addEventListener('keydown', e => {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      if (e.key.length === 1) { e.preventDefault(); this.fieldType(e.key); }
      else if (e.key === 'Backspace') { e.preventDefault(); this.fieldBackspace(); }
      else if (e.key === 'Enter') { e.preventDefault(); this.key('⏎'); this.clearField(); }
      else if (['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown', 'Escape', 'Tab'].includes(e.key)) { e.preventDefault(); this.key({ ArrowLeft: '←', ArrowRight: '→', ArrowUp: '↑', ArrowDown: '↓', Escape: 'esc', Tab: 'tab' }[e.key]); }
    });
    // row 1: esc, four modifiers, backspace
    const row1 = el('div', 'krow'); row1.append(this.keyCell('esc', 'Escape'));
    const mods = ['shift', 'ctrl', 'alt', 'meta'].map(n => { row1.append(ruleV()); const b = el('button', 'k mod pressable', { 'aria-label': A.modFace(n, this.os) + ' modifier, sticky', onclick: () => this.toggleMod(n) }); row1.append(b); return [n, b]; });
    row1.append(ruleV(), this.keyCell('⌫', 'Backspace')); panel.append(row1, rule());
    const row2 = el('div', 'krow'); ROW2.forEach((k, i) => { if (i) row2.append(ruleV()); row2.append(this.keyCell(k[0], k[1])); }); panel.append(row2);
    const shortRule = rule(); const row3 = el('div', 'krow'); SHORTCUTS.forEach((s, i) => { if (i) row3.append(ruleV()); row3.append(el('button', 'k pressable', { 'aria-label': s[1], text: s[1], onclick: () => this.shortcut(s[0]) })); }); panel.append(shortRule, row3);
    this.bind(() => {
      input.placeholder = 'Type on ' + (this.computerName || 'your computer'); clip.style.display = clipRule.style.display = this.s.clipButton ? '' : 'none';
      row3.style.display = shortRule.style.display = this.s.shortcuts ? '' : 'none';
      mods.forEach(([n, b]) => { const on = this.heldMods.has(n); const ic = { shift: 'key_shift', alt: this.os === 'macOS' ? 'key_option' : null, meta: this.os === 'macOS' ? 'key_cmd' : this.os === 'Windows' ? 'key_win' : 'key_super' }[n]; b.classList.toggle('held', on); b.innerHTML = (ic ? ico(ic) : '') + '<span>' + A.modFace(n, this.os) + '</span>'; b.setAttribute('aria-pressed', on); });
    });
    return panel;
  };
  P.keyCell = function (name, desc) {
    const b = el('button', 'k pressable', { 'aria-label': desc }); if (KEY_ICONS[name]) b.innerHTML = ico(KEY_ICONS[name]); else b.textContent = KEY_TEXT[name] || name;
    const act = () => { if (name === '⌫') this.fieldBackspace(); else if (name === '←' || name === '→') { this.key(name); } else { this.key(name); if (name !== '↑' && name !== '↓') {} this.clearField(); } };
    if (REPEAT.has(name)) repeatWhileHeld(b, () => { if (name === '⌫') this.fieldBackspace(); else this.key(name); }); else b.addEventListener('click', act);
    return b;
  };
  P.fieldType = function (c) { if (this.sent.length >= 80) this.clearField(); if (this.typeChar(c)) { this.sent += c; if (this.fieldEl) this.fieldEl.value = this.sent; this.tick(); } };
  P.fieldBackspace = function () { if (!this.sent.length) { this.key('⌫'); return; } this.sent = this.sent.slice(0, -1); if (this.fieldEl) this.fieldEl.value = this.sent; this.key('⌫'); };
  P.softKeyboard = function () {
    const kb = el('div', 'am-soft', { 'aria-hidden': 'true' }); let shift = false, sym = false;
    const draw = () => {
      kb.replaceChildren(); const strip = el('div', 'strip'); ['“' + (this.computerName ? '' : '') + '”', '', ''].length; kb.append();
      const L1 = sym ? '1234567890' : 'qwertyuiop', L2 = sym ? '@#$%&-+()/' : 'asdfghjkl', L3 = sym ? '*"\':;!?' : 'zxcvbnm';
      const cap = c => (shift && !sym ? c.toUpperCase() : c);
      const mk = (c) => { const b = el('div', 'sk', { text: cap(c) }); b.addEventListener('pointerdown', e => { e.preventDefault(); this.fieldType(cap(c)); if (shift && !sym) { shift = false; draw(); } }); return b; };
      kb.append(el('div', 'r', {}, ...L1.split('').map(mk)), el('div', 'r', {}, ...L2.split('').map(mk)));
      const r3 = el('div', 'r'); const sh = el('div', 'sk wide', { text: sym ? '=\\<' : '⇧' }); sh.addEventListener('pointerdown', e => { e.preventDefault(); shift = !shift; draw(); }); r3.append(sh, ...L3.split('').map(mk));
      const bs = el('div', 'sk wide', { text: '⌫' }); repeatWhileHeld(bs, () => this.fieldBackspace()); r3.append(bs); kb.append(r3);
      const r4 = el('div', 'r'); const mode = el('div', 'sk wide', { text: sym ? 'ABC' : '?123' }); mode.addEventListener('pointerdown', e => { e.preventDefault(); sym = !sym; draw(); });
      const sp = el('div', 'sk space', { text: this.computerName ? 'English' : '' }); sp.addEventListener('pointerdown', e => { e.preventDefault(); this.fieldType(' '); });
      const ent = el('div', 'sk wide', { text: '⏎' }); ent.addEventListener('pointerdown', e => { e.preventDefault(); this.key('⏎'); this.clearField(); });
      const dot = mk(','); const dot2 = mk('.'); r4.append(mode, dot, sp, dot2, ent); kb.append(r4);
    };
    draw(); return kb;
  };

  // remote tab
  P.remotePanel = function () {
    const v = el('div', 'v', { style: 'flex:1 1 0;min-height:0' });
    const seg = el('div', 'am-seg plain', { role: 'radiogroup', 'aria-label': 'Remote mode' }); const cells = ['Slides', 'Media'].map((t, i) => el('button', 'cell', { role: 'radio', text: t, onclick: () => this.setRemoteMode(i ? 'media' : 'slides') }));
    seg.append(cells[0], ruleV(), cells[1]); v.append(seg, rule());
    cells.forEach((c, i) => { const on = (this.remoteMode === 'media') === !!i; c.classList.toggle('on', on); c.setAttribute('aria-checked', on); });
    const rc = (icon, label, big, desc, fn) => { const b = el('button', 'am-rcell pressable' + (big ? ' big' : ''), { 'aria-label': desc, style: 'flex:1 1 0' }); b.innerHTML = ico(icon) + '<b>' + label + '</b>'; if (fn) b.addEventListener('click', fn); return b; };
    if (this.remoteMode === 'media') {
      const m = el('div', 'v', { style: 'flex:1 1 0;min-height:0' }); m.append(rc('play', 'Play / pause', true, 'Play or pause', () => this.media(USAGE.PLAY_PAUSE)));
      [[['back', 'Back', () => this.key('←'), true], ['arrow_right', 'Forward', () => this.key('→'), true]], [['prev', 'Previous', () => this.media(USAGE.PREV)], ['next', 'Next', () => this.media(USAGE.NEXT)]], [['vol_down', 'Quieter', () => this.media(USAGE.VOL_DOWN)], ['mute', 'Mute', () => this.media(USAGE.MUTE)], ['vol_up', 'Louder', () => this.media(USAGE.VOL_UP)]]].forEach(cells2 => {
        m.append(rule()); const r = el('div', 'am-rrow'); cells2.forEach((c, i) => { if (i) r.append(ruleV()); const b = rc(c[0], c[1], false, c[1]); if (c[3]) repeatWhileHeld(b, c[2]); else b.addEventListener('click', c[2]); r.append(b); }); m.append(r);
      });
      m.append(rule(), el('div', 'am-legend', {}, ...A.MEDIA_LEGEND.map(l => el('div', '', { text: l[0] + ' · ' + l[1] })))); v.append(m); return v;
    }
    const s = el('div', 'v', { style: 'flex:1 1 0;min-height:0' }); const timer = el('button', 'am-timer', { 'aria-label': 'Talk timer. Tap to start, pause or resume. Hold to stop.' }); const time = el('div', 'time'), hint = el('div', 'hint'); timer.append(time, hint);
    let lp = 0, held = false; timer.addEventListener('pointerdown', () => { held = false; lp = setTimeout(() => { held = true; this.timerStop(); }, 600); }); timer.addEventListener('pointerup', () => { clearTimeout(lp); if (!held) this.timerTap(); }); timer.addEventListener('pointerleave', () => clearTimeout(lp));
    s.append(timer, rule(), rc('next', 'Next', true, 'Next slide', () => this.slide('next')), rule());
    const row = el('div', 'am-rrow'); const point = rc('pointer', 'Point', false, 'Hold to move the pointer by tilting the phone');
    point.addEventListener('pointerdown', e => { (() => { try { point.setPointerCapture(e.pointerId); } catch (_) { } })(); this.point(true); }); point.addEventListener('pointerup', () => this.point(false)); point.addEventListener('pointercancel', () => this.point(false));
    row.append(rc('prev', 'Previous', false, 'Previous slide', () => this.slide('prev')), ruleV(), point, ruleV(), rc('screen_off', 'Black', false, 'Black screen', () => this.slide('black'))); s.append(row, rule(), el('div', 'am-legend', {}, ...A.SLIDES_LEGEND.map(l => el('div', '', { text: l[0] + ' · ' + l[1] })))); v.append(s);
    this.bind(() => {
      const idle = !this.timer, m = this.s.talkMinutes; time.textContent = idle ? String(m).padStart(2, '0') + ':00' : this.timer; time.className = 'time' + (this.pausedAt ? ' paused' : this.over ? ' over' : '');
      hint.textContent = idle && m > 0 ? m + ' MIN COUNTDOWN · TAP TO START OR PRESS NEXT' : idle ? 'TAP TO START · OR PRESS NEXT' : this.pausedAt ? 'PAUSED · TAP TO RESUME · HOLD TO STOP' : this.over ? 'OVER TIME · TAP TO PAUSE · HOLD TO STOP' : 'TAP TO PAUSE · HOLD TO STOP';
      point.classList.toggle('active', this.pointing);
    });
    return v;
  };

  // ---- settings ----
  P.topBar = function (title, extra) { const b = el('div', 'am-topbar', {}, ibtn('back', 'Back', () => this.back()), el('div', 'ttl', { text: title })); if (extra) b.append(extra); return [b, el('div', 'rule-h rule-ink')]; };
  P.group = function (list, title, rows, first) {
    if (title) list.append(el('div', 'am-grp', { text: title })); const card = el('div', 'am-card' + (!title && first ? ' first' : '')); rows(card);
    if (card.lastChild && card.lastChild.classList.contains('am-div')) card.lastChild.remove(); list.append(card);
  };
  const div = () => el('div', 'am-div');
  P.cardRow = function (card, v) { card.append(v, div()); };
  P.toggleRow = function (card, title, sub, key, set) {
    const tg = el('div', 'am-toggle'); const row = el('button', 'am-row sw pressable', { role: 'switch' }); const tx = el('div', 'tx'); tx.append(el('div', 'ti', { text: title }), el('div', 'ds', { text: sub })); row.append(tx, tg);
    row.addEventListener('click', () => { set(!this.s[key]); this.update(); });
    this.bind(() => { const on = !!this.s[key]; tg.classList.toggle('on', on); row.setAttribute('aria-checked', on); }); this.cardRow(card, row);
  };
  P.choiceRow = function (card, title, note, labels, get, onPick) {
    const val = el('span', 'val'); const row = el('button', 'am-row choice pressable', { onclick: () => this.sheet(title, note, labels, get(), i => { onPick(i); this.update(); }) });
    const tx = el('div', 'tx'); tx.append(el('div', 'ti', { text: title })); if (note) tx.append(el('div', 'ds', { text: note })); row.append(tx, val); row.insertAdjacentHTML('beforeend', ico('chevron_right'));
    this.bind(() => { val.textContent = labels[get()]; row.setAttribute('aria-label', title + ', ' + labels[get()]); }); this.cardRow(card, row);
  };
  P.section = function (card, title, control, note) { const s = el('div', 'am-sec'); s.append(el('div', 'ti', { text: title })); if (note) s.append(el('div', 'ds', { text: note })); control.classList.add('ctl'); s.append(control); this.cardRow(card, s); };
  P.slider = function (card, title, key, which) {
    const s = el('div', 'am-slider'); const top = el('div', 'top'); const vl = el('div', 'vl'); top.append(el('div', 'ti', { text: title }), vl);
    const bar = el('div', 'bar', { role: 'slider', tabindex: 0, 'aria-label': title, 'aria-valuemin': 0, 'aria-valuemax': 100 }); const cv = el('canvas'); bar.append(cv);
    const ends = el('div', 'ends', {}, el('span', '', { text: 'Slower' }), el('span', '', { text: 'Faster' })); s.append(top, bar, ends);
    const draw = () => { const w = bar.clientWidth, h = bar.clientHeight; if (!w) return; const d = devicePixelRatio || 1; cv.width = w * d; cv.height = h * d; const c = cv.getContext('2d'); c.scale(d, d); const v = this.s[key], inset = 12, x = inset + (w - 2 * inset) * v / 100, y = h / 2; c.fillStyle = cssVar(this, '--rule'); c.fillRect(0, y - 2, w, 4); c.fillStyle = cssVar(this, '--mut'); c.fillRect(w / 2 - 1, y - 9, 2, 18); c.fillStyle = cssVar(this, '--ink'); c.fillRect(0, y - 2, x, 4); c.fillRect(x - 12, y - 12, 24, 24); };
    this.bind(() => { vl.textContent = this.s[key] === 50 ? '50% · Default' : this.s[key] + '%'; bar.setAttribute('aria-valuenow', this.s[key]); bar.setAttribute('aria-valuetext', this.s[key] === 50 ? '50%, default' : this.s[key] + '%'); requestAnimationFrame(draw); });
    const setFrom = x => { const r = bar.getBoundingClientRect(), w = r.width / this.scale, px = (x - r.left) / this.scale, v = Math.max(0, Math.min(100, Math.round((((px - 12) / (w - 24)) * 100) / 5) * 5)); if (v === this.s[key]) return; this.setSpeed(which, v); this.tick(); this.update(); };
    let sx = 0, sy = 0, drag = false;
    bar.addEventListener('pointerdown', e => { sx = e.clientX; sy = e.clientY; drag = false; (() => { try { bar.setPointerCapture(e.pointerId); } catch (_) { } })(); if (e.pointerType === 'mouse') { drag = true; setFrom(e.clientX); } });
    bar.addEventListener('pointermove', e => { if (!bar.hasPointerCapture(e.pointerId)) return; if (!drag && Math.abs(e.clientX - sx) > 8 && Math.abs(e.clientX - sx) > Math.abs(e.clientY - sy)) drag = true; if (drag) setFrom(e.clientX); });
    bar.addEventListener('pointerup', e => { if (!drag) setFrom(e.clientX); drag = false; });
    bar.addEventListener('keydown', e => { const st = e.key === 'ArrowRight' || e.key === 'ArrowUp' ? 5 : e.key === 'ArrowLeft' || e.key === 'ArrowDown' ? -5 : 0; if (st) { e.preventDefault(); this.setSpeed(which, Math.max(0, Math.min(100, this.s[key] + st))); this.update(); } });
    new ResizeObserver(draw).observe(bar); this.cardRow(card, s);
  };
  P.mediaPicker = function () {
    const g = el('div', 'am-mpick', { role: 'group', 'aria-label': 'Top row buttons' }); const cells = [];
    MEDIA_PICKER.forEach((m, i) => { if (i) g.append(ruleV()); const c = el('button', 'cell', { 'aria-label': m[2], onclick: () => this.toggleMediaKey(m[0]) }); c.innerHTML = ico(m[1]); cells.push([m[0], c]); g.append(c); });
    this.bind(() => cells.forEach(([k, c]) => { const on = this.s.mediaKeys.includes(k); c.classList.toggle('on', on); c.setAttribute('aria-pressed', on); }));
    return g;
  };
  P.settingsScreen = function () {
    const v = el('div', 'v', { style: 'height:100%' }); v.append(...this.topBar('Settings')); const list = el('div', 'v'); v.append(scroller(list));
    const cur = el('div', 'am-row cur'); const tx = el('div', 'tx'); const nm = el('div', 'ti'), lk = el('div', 'ds'); tx.append(nm, lk); cur.append(tx, el('button', 'chg pressable', { text: 'Change', onclick: () => this.nav('computers') }));
    this.bind(() => { nm.textContent = this.computerName; lk.textContent = this.retrying ? 'Reconnecting' : 'Connected'; });
    const nat = this.segmented('Scroll direction', ['Natural', 'Traditional'], i => this.setNatural(i === 0), () => (this.s.natural ? 0 : 1));
    const lay = this.segmented('Keyboard layout', LAYOUTS.map(l => LAYOUT_NAMES[l]), i => this.setOption('layout', LAYOUTS[i]), () => LAYOUTS.indexOf(this.s.layout));
    this.group(list, 'This computer', c => { this.cardRow(c, cur); this.section(c, 'Operating system', this.osPicker('Operating system'), 'Picks the right shortcuts for gestures and keys'); this.section(c, 'Keyboard layout', lay, 'Match the computer so symbols type correctly'); });
    this.group(list, 'Pointer', c => { this.slider(c, 'Pad speed', 'padPct', 'pad'); this.slider(c, 'Air speed', 'airPct', 'air');
      this.toggleRow(c, 'Tap to click', 'Trackpad: a tap clicks. Off: only the Left and Right buttons click', 'tapClick', x => this.setFlag('tapClick', x));
      this.toggleRow(c, 'Hold to move', 'Air mode: the pointer moves only while your thumb rests on the panel', 'clutch', x => this.setFlag('clutch', x)); });
    this.group(list, 'Scrolling', c => { this.section(c, 'Direction', nat);
      this.choiceRow(c, 'Speed', 'Two-finger scroll and the scroll strip', SCROLL_SPEED_LABELS, () => Math.max(0, SCROLL_SPEEDS.indexOf(this.s.scrollSpeed)), i => this.setOption('scrollSpeed', SCROLL_SPEEDS[i]));
      this.choiceRow(c, 'Scroll strip', 'On tap: the button between Left and Right shows and hides it', STRIP_LABELS, () => Math.max(0, STRIP_MODES.indexOf(this.s.strip)), i => this.setStrip(STRIP_MODES[i])); });
    this.group(list, 'Layout', c => { this.section(c, 'Top row buttons', this.mediaPicker(), 'Tap to show or hide each button');
      this.toggleRow(c, 'Left-handed', 'Swaps Left and Right and moves the scroll strip to the other side', 'leftHanded', x => this.setFlag('leftHanded', x));
      this.toggleRow(c, 'Hide home bar', 'Trackpad and Air use the whole screen. Swipe up twice to go Home', 'fullScreen', x => this.setFlag('fullScreen', x));
      this.choiceRow(c, 'Start screen', 'Where AirMouse opens', START_LABELS, () => Math.max(0, START_SCREENS.indexOf(this.s.startScreen)), i => this.setOption('startScreen', START_SCREENS[i])); });
    this.group(list, 'Keyboard and Remote', c => {
      this.toggleRow(c, 'Shortcut keys', 'Keyboard tab: undo, cut, copy, paste, select all, find', 'shortcuts', x => this.setFlag('shortcuts', x));
      this.toggleRow(c, 'Clipboard button', 'Keyboard tab: type what you copied on the phone', 'clipButton', x => this.setFlag('clipButton', x));
      this.toggleRow(c, 'Remote tab', 'Slides clicker and media remote', 'remoteTab', x => this.setFlag('remoteTab', x));
      this.choiceRow(c, 'Talk timer', 'Slides remote. Vibrates at 2 minutes left and at time up', TALK_LABELS, () => Math.max(0, TALK_MINUTES.indexOf(this.s.talkMinutes)), i => this.setTalkMinutes(TALK_MINUTES[i])); });
    this.group(list, 'Feel and display', c => {
      this.choiceRow(c, 'Haptics', 'A tick on every click', HAPTIC_LABELS, () => Math.max(0, HAPTICS.indexOf(this.s.haptic)), i => this.setOption('haptic', HAPTICS[i]));
      this.choiceRow(c, 'Theme', null, THEME_LABELS, () => Math.max(0, THEMES.indexOf(this.s.theme)), i => this.setOption('theme', THEMES[i]));
      this.toggleRow(c, 'Keep screen on', 'While a computer is connected', 'keepAwake', x => this.setFlag('keepAwake', x)); });
    this.group(list, 'Connection', c => {
      this.toggleRow(c, 'Reconnect in background', 'Keeps trying every 10 s after the computer sleeps or walks away', 'bgReconnect', x => this.setFlag('bgReconnect', x));
      this.toggleRow(c, 'Settings per computer', 'Speeds, scrolling, keyboard layout and top row are kept separately for each computer', 'perComputer', x => this.setFlag('perComputer', x)); });
    this.group(list, 'Help', c => {
      const g = el('button', 'am-row pressable', { style: 'min-height:56px;padding:16px 20px 16px 24px', onclick: () => this.nav('help') }); g.append(el('div', 'ti', { text: 'Gesture guide', style: 'flex:1 1 0;font-size:16px;font-weight:600' })); g.insertAdjacentHTML('beforeend', ico('chevron_right')); g.lastChild.style.cssText = 'width:20px;height:20px'; this.cardRow(c, g);
      this.toggleRow(c, 'Show touch debug', 'Finger count and last gesture on the pad', 'debug', x => this.setFlag('debug', x)); });
    list.append(el('div', 'am-foot', { text: 'AirMouse 1.0.9 · works offline · no account' }));
    return v;
  };

  P.helpScreen = function () {
    const v = el('div', 'v', { style: 'height:100%' }); const osl = el('div', '', { style: 'flex:1 1 0;text-align:right;font-size:13px;font-weight:600;color:var(--mut);padding-right:20px' });
    v.append(...this.topBar('Gestures', osl)); const list = el('div', 'v'); v.append(scroller(list));
    const row = (g, r, k) => { const res = el('div', 'r'); const text = document.createTextNode(r); res.append(text); let small = null; if (k != null) { small = el('small'); res.append(small); } list.append(el('div', 'am-help', {}, el('div', 'g', { text: g }), res), rule()); return { set: (a, b) => { text.textContent = a; if (small) small.textContent = b || ''; } }; };
    const rows = A.GESTURES.map(([g]) => [g, row(g, '')]); const swipes = [0, 1, 2, 3].map(i => row('Three fingers ' + '←→↑↓'[i], '', ''));
    const wrist = row('Air mode · turn wrist', 'Move pointer'), hold = row('Air mode · hold', '');
    this.bind(() => { osl.textContent = this.os; rows.forEach(([g, r]) => r.set(A.gestureResult(g, this.s.tapClick))); const labels = A.HELP_SHORTCUTS[this.os] || []; swipes.forEach((r, i) => r.set(labels[i] || '', labels[i + 4] || '')); hold.set(this.s.clutch ? 'Move pointer · Hold to move is on' : 'Drag'); });
    return v;
  };

  // ---- sheet, dialog, shade, home ----
  P.sheet = function (title, note, labels, selected, onPick) {
    const close = () => layer.remove(); const layer = el('div', 'am-layer', { onclick: e => { if (e.target === layer) close(); } });
    const sheet = el('div', 'am-sheet', { role: 'dialog', 'aria-label': title }); sheet.append(el('h4', '', { text: title })); if (note) sheet.append(el('div', 'note', { text: note })); sheet.append(el('div', 'sp'));
    labels.forEach((l, i) => { const on = i === selected; const o = el('button', 'opt pressable' + (on ? ' on' : ''), { role: 'radio', 'aria-checked': on, onclick: () => { this.tick(); close(); if (!on) onPick(i); } }, el('span', '', { text: l }), el('i')); sheet.append(o); });
    layer.append(sheet); this.el.append(layer);
    // flick or pull down to close, like the app's SheetBox
    let y0 = 0, dy = 0, drag = false, hist = []; const sl = 4;
    sheet.addEventListener('pointerdown', e => { y0 = e.clientY; dy = 0; drag = false; hist = [[e.clientY, performance.now()]]; sheet.style.animation = 'none'; sheet.style.transition = 'none'; });
    sheet.addEventListener('pointermove', e => { if (!hist.length) return; hist.push([e.clientY, performance.now()]); if (!drag && e.clientY - y0 > sl) { drag = true; (() => { try { sheet.setPointerCapture(e.pointerId); } catch (_) { } })(); } if (drag) { dy = Math.max(0, e.clientY - y0 - sl); sheet.style.transform = 'translateY(' + dy + 'px)'; } });
    sheet.addEventListener('pointerup', e => {
      if (!drag) { hist = []; return; } hist.push([e.clientY, performance.now()]);
      const now = performance.now(), recent = hist.filter(h => now - h[1] <= 100), v = recent.length > 1 ? (recent[recent.length - 1][0] - recent[0][0]) / Math.max(1, recent[recent.length - 1][1] - recent[0][1]) * 1000 : 0;
      sheet.style.transition = 'transform .16s ease-out'; hist = [];
      if ((v / this.scale > 450 && dy > 0) || dy / this.scale > sheet.offsetHeight / 3) { sheet.style.transform = 'translateY(100%)'; setTimeout(close, 140); } else sheet.style.transform = '';
    });
  };
  P.confirmClose = function () {
    if (this.el.querySelector('.am-dialog')) return; const layer = el('div', 'am-layer center'); const d = el('div', 'am-dialog', { role: 'alertdialog', 'aria-label': 'Close AirMouse?' });
    d.append(el('h4', '', { text: 'Close AirMouse?' }), el('p', '', { text: this.connected ? 'Minimise keeps your computer connected.\nClose disconnects it.' : 'Minimise keeps AirMouse ready in the background.' }));
    const mini = btn('primary compact', 'Minimise', () => { layer.remove(); this.home(true); }); mini.style.cssText = 'align-self:stretch;margin-top:24px';
    const cl = btn('secondary', 'Close AirMouse', () => { layer.remove(); this.closeApp(); }); cl.style.cssText = 'align-self:stretch;margin-top:12px';
    const ca = btn('text', 'Cancel', () => layer.remove()); ca.style.cssText = 'align-self:stretch;margin-top:4px';
    d.append(mini, cl, ca); layer.append(d); this.el.append(layer);
  };
  P.closeApp = function () { this.disconnect(); this.saved = this.saved; this.home(false); };
  P.home = function (minimised) {
    const h = el('div', 'am-home'); h.append(el('p', '', { text: minimised ? 'AirMouse is minimised and still connected. Tap the icon to come back.' : 'AirMouse is closed. Tap the icon to open it again.' }));
    const app = el('button', 'app', { 'aria-label': 'Open AirMouse', onclick: () => { h.remove(); if (!minimised) this._retryLoop(); } }); const ic = el('div', 'ic'); ic.innerHTML = ico('launcher_foreground'); app.append(ic, el('div', '', { text: 'AirMouse' })); h.append(app); this.el.append(h);
  };
  P.shade = function () {
    if (this.el.querySelector('.am-shade')) return; const s = el('div', 'am-shade', { onclick: e => { if (e.target === s) s.remove(); } });
    const tileRow = el('div', 'hz', { style: 'gap:18px' }); const t = el('button', '', { style: 'text-align:center', onclick: () => { s.remove(); this.go('air'); } }); const tile = el('div', 'tile'); tile.innerHTML = ico('pointer'); t.append(tile, el('div', 'tilelbl', { text: 'AirMouse' })); tileRow.append(t);
    const bt = el('button', '', { style: 'text-align:center', 'aria-pressed': this.bt, onclick: () => { this.setBluetooth(!this.bt); s.remove(); } }); const btt = el('div', 'tile' + (this.bt ? ' on' : '')); btt.innerHTML = '<svg viewBox="0 0 24 24" fill="none"><path d="M7 7l10 10-5 5V2l5 5L7 17" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>'; bt.append(btt, el('div', 'tilelbl', { text: this.bt ? 'Bluetooth on' : 'Bluetooth off' })); tileRow.append(bt); s.append(tileRow);
    if (this.connected) { const n = el('div', 'note'); n.append(el('div', 'h', { text: 'AirMouse · now' }), el('div', 'b', { text: 'Connected to ' + this.computerName }), el('button', 'a', { text: 'Disconnect', onclick: () => { this.disconnect(); s.remove(); } })); s.append(n); }
    this.el.append(s);
  };
})();

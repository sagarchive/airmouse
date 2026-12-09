/* The playground: a computer, the real AirMouse screens on a phone, and a 3D space for the air mouse. */
(function () {
  'use strict';
  const A = window.AM, { el } = A.PhoneUtil;
  const root = document.getElementById('pg-root'); if (!root || A.isMobile()) return;
  const REDUCE = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const DEG = Math.PI / 180, clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const SCREENS = [['Welcome', 'onboard'], ['Pair', 'pair'], ['Computers', 'computers'], ['Trackpad', 'pad'], ['Air mouse', 'air'], ['Keyboard', 'keys'], ['Slides', 'slides'], ['Media', 'media'], ['Settings', 'settings'], ['Gestures', 'help'], ['Permission', 'perm'], ['Bluetooth off', 'btoff'], ['Not supported', 'unsupported']];
  const TASKS = [['move', 'Move the cursor'], ['click', 'Click'], ['scroll', 'Scroll the reader'], ['layout', 'Type with the wrong layout'], ['space', 'Switch desktop'], ['slide', 'Change a slide'], ['media', 'Play music'], ['air', 'Wave the air mouse'], ['setting', 'Change a setting']];

  // ---- layout ----
  root.innerHTML = '' +
    '<div class="pg-grid">' +
    ' <div class="pg-left">' +
    '  <div class="pg-scenebar"><span class="pg-who"><i></i><b id="pgName">MacBook Air</b><small id="pgOs">macOS</small></span>' +
    '   <span class="pg-seg pg-kb" role="radiogroup" aria-label="Keyboard layout of this computer"><small>Keyboard</small><button type="button" class="on" data-v="us" role="radio" aria-checked="true">US</button><button type="button" data-v="uk" role="radio" aria-checked="false">UK</button><button type="button" data-v="de" role="radio" aria-checked="false">German</button></span>' +
    '   <button class="pg-mini" id="pgSleep" type="button" title="Put the computer to sleep and wake it from the phone">Sleep</button></div>' +
    '  <div id="pgScene"></div>' +
    '  <p class="pg-break">Break it. Try to do these.</p><ul class="pg-tasks" id="pgTasks" aria-label="Things to try"></ul><button type="button" class="pg-join" id="pgJoin" data-beta hidden>You broke it. Now join the beta</button>' +
    '  <div class="sr-only" aria-live="polite" id="pgLive"></div>' +
    '  <p class="pg-how"><b>On a computer:</b> move your mouse over the phone’s pad and the cursor follows. Click to tap, wheel to scroll, Ctrl + wheel to pinch, right-click for a two-finger tap. <b>On a phone:</b> use real fingers.</p>' +
    ' </div>' +
    ' <div class="pg-right">' +
    '  <div class="pg-air" id="pgAir" tabindex="0" role="application" aria-label="Air mouse space. Arrow keys aim, Space is the thumb."><div class="pg-floor" aria-hidden="true"></div><div class="pg-3d" id="pg3d"><div class="pg-bezel" id="pgBezel"><div id="pgPhone"></div><button class="pg-vol up" id="pgVolUp" type="button" aria-label="Phone volume up"></button><button class="pg-vol dn" id="pgVolDn" type="button" aria-label="Phone volume down"></button></div><i class="e l"></i><i class="e r"></i><i class="e t"></i><i class="e b"></i><i class="e bk"></i></div>' +
    '   <div class="pg-pulse" id="pgPulse">Move your mouse over the trackpad</div><div class="pg-axes" id="pgAxes" aria-hidden="true">Air mouse · wave your mouse here</div></div>' +
    '  <div class="pg-devbar"><button class="pg-mini" id="pgBack" type="button">◁ Back</button>' +
    '   <span class="pg-seg pg-fing" role="radiogroup" aria-label="Fingers a mouse click simulates"><small>Fingers</small><button type="button" class="on" data-v="1" role="radio" aria-checked="true">1</button><button type="button" data-v="2" role="radio" aria-checked="false">2</button><button type="button" data-v="3" role="radio" aria-checked="false">3</button></span>' +
    '   <button class="pg-mini" id="pgGyro" type="button" hidden>Use my phone’s gyro</button></div>' +
    '  <details class="pg-more"><summary>First launch and phone model</summary><div class="pg-first"><button class="pg-mini" id="pgStart" type="button" title="Run the app’s first launch again, as a new user">Start over</button><span class="pg-seg pg-model" role="radiogroup" aria-label="Phone model"><small>Phone</small><button type="button" class="on" data-v="ok" role="radio" aria-checked="true">Pixel 8</button><button type="button" data-v="old" role="radio" aria-checked="false">Old phone</button></span></div></details>' +
    ' </div>' +
    '</div>';

  // ---- parts ----
  const scene = new A.Scene(document.getElementById('pgScene'), (ev, arg) => { if (ev === 'osd') { const l = document.getElementById('pgLive'); if (l) l.textContent = arg; return; } task(ev); });
  // the phone's clipboard is the visitor's own clipboard when the browser allows reading it
  const SAMPLE = 'Hello from my phone.';
  const realClipboard = async () => { try { if (navigator.clipboard && navigator.clipboard.readText) { const t = await navigator.clipboard.readText(); if (t) return { text: t, sample: false }; } } catch (_) { } return { text: SAMPLE, sample: true }; };
  const io = {
    move: (x, y) => scene.move(x, y), button: (b, d) => scene.button(b, d), scroll: (w, p) => scene.scroll(w, p),
    keys: (m, k, meta) => scene.keys(m, k, meta), media: u => scene.media(u), canScroll: w => scene.canScroll(w), canZoom: () => scene.canZoom(), clipboard: realClipboard, pointing: on => scene.setPointing(on),
    connection: c => { scene.setConnected(!!c); if (c) { scene.setOS(c.os); scene.setBattery(84); nameEl.textContent = c.name; osEl.textContent = c.os; } },
    screen: s => { phoneScreen(s); },
    settings: (k, v) => { if (k === 'os') { scene.setOS(v); osEl.textContent = v; } if (k !== 'os') task('setting'); },
    remote: m => scene.focus(m === 'media' ? 'player' : 'slides'),
  };
  const phone = new A.Phone(document.getElementById('pgPhone'), io); window.AMPhone = phone; window.AMScene = scene;
  const nameEl = document.getElementById('pgName'), osEl = document.getElementById('pgOs');
  nameEl.textContent = phone.hostComp.name; osEl.textContent = phone.hostComp.os;
  scene.setOS(phone.hostComp.os); scene.focus('notes');
  const phoneScreen = s => { if (s === 'remote') scene.focus(phone.remoteMode === 'media' ? 'player' : 'slides'); else if (s === 'keys') scene.focus('notes'); if (s === 'settings') task('opensettings'); document.getElementById('pgPulse').classList.toggle('gone', s !== 'pad' && s !== 'air' ? true : pulseGone); };
  let pulseGone = false;

  // ---- tasks ----
  const done = new Set(), list = document.getElementById('pgTasks'), typed = { n: 0 };
  TASKS.forEach(([id, label]) => list.append(el('li', '', { 'data-id': id, text: label })));
  const bump = () => { const n = done.size; list.dataset.done = n; };
  function task(ev) {
    let id = ev === 'layoutmismatch' ? 'layout' : ev; if (ev === 'media' && scene.player && !scene.player.playing) return;
    if (ev === 'opensettings') return; if (!TASKS.some(t => t[0] === id) || done.has(id)) return;
    done.add(id); const li = list.querySelector('[data-id="' + id + '"]'); if (li) li.classList.add('done'); bump(); if (done.size >= 5) { const j = document.getElementById('pgJoin'); if (j && j.hidden) { const r = li ? li.getBoundingClientRect() : null, jr = list.getBoundingClientRect(); j.style.setProperty('--ox', r ? Math.round(r.left + r.width / 2 - jr.left) + 'px' : '0px'); j.hidden = false; j.classList.add('grow'); } }
  }
  window.AMTask = task;

  // ---- scene bar ----
  // segmented controls: one click handler, value in data-v
  const seg = (sel, fn) => {
    const g = root.querySelector(sel), bs = () => [...g.querySelectorAll('button')];
    const place = () => { const on = g.querySelector('.on'); if (!on || !on.offsetWidth) return; g.style.setProperty('--x', on.offsetLeft + 'px'); g.style.setProperty('--w', on.offsetWidth); requestAnimationFrame(() => g.classList.add('ready')); };
    new ResizeObserver(place).observe(g); place();
    const pick = b => { bs().forEach(x => { const on = x === b; x.classList.toggle('on', on); x.setAttribute('aria-checked', on); x.tabIndex = on ? 0 : -1; }); place(); fn(b.dataset.v); };
    bs().forEach(x => { x.tabIndex = x.classList.contains('on') ? 0 : -1; });
    g.addEventListener('click', e => { const b = e.target.closest('button'); if (b) pick(b); });
    g.addEventListener('keydown', e => {   // radio group: arrows move and select, Home/End jump
      const all = bs(), i = all.indexOf(document.activeElement); if (i < 0) return;
      const to = { ArrowRight: i + 1, ArrowDown: i + 1, ArrowLeft: i - 1, ArrowUp: i - 1, Home: 0, End: all.length - 1 }[e.key]; if (to === undefined) return;
      e.preventDefault(); const b = all[(to + all.length) % all.length]; b.focus(); pick(b);
    });
    return g;
  };
  seg('.pg-kb', v => scene.setLayout(v));
  const sleepBtn = document.getElementById('pgSleep'); let asleep = false;
  sleepBtn.addEventListener('click', () => { asleep = !asleep; scene.sleep(asleep); phone.setAwake(!asleep); sleepBtn.textContent = asleep ? 'Wake' : 'Sleep'; });
  // fingers
  seg('.pg-fing', v => { phone.fingers = +v; });
  document.getElementById('pgBack').addEventListener('click', () => phone.back());
  document.getElementById('pgVolUp').addEventListener('click', () => phone.volume(true)); document.getElementById('pgVolDn').addEventListener('click', () => phone.volume(false));

  // jump from the feature cards on the page into a screen of the app
  const go = key => {
    if (key === 'slides' || key === 'media') { phone.remoteMode = key; phone.go('remote'); scene.focus(key === 'media' ? 'player' : 'slides'); }
    else phone.go(key);
  };
  window.AMGo = go;
  // the app's own first run: Welcome, the Android permission dialog, Bluetooth, pairing
  let old = false; seg('.pg-model', v => { old = v === 'old'; document.getElementById('pgStart').click(); });
  document.getElementById('pgStart').addEventListener('click', () => { phone.reset(old); done.clear(); list.querySelectorAll('li').forEach(li => li.classList.remove('done')); bump(); scene.setConnected(false); });
  // pair: the phone only waits, so a helper stands in for the computer
  const helper = el('button', 'pg-mini pg-pairhelper', { type: 'button', text: 'Demo: pretend my computer pairs now', hidden: true, onclick: () => phone.pairNew() }); document.querySelector('.pg-grid').after(helper);
  const origRender = phone.render.bind(phone); phone.render = function () { origRender(); helper.hidden = phone.screen !== 'pair'; };

  // ---- scaling the phone to its column ----
  const air = document.getElementById('pgAir'), d3 = document.getElementById('pg3d'), bezel = document.getElementById('pgBezel');
  const BEZ_W = 412 + 28, BEZ_H = 892 + 28;
  const fit = () => {
    const wide = innerWidth > 1020, grid = root.querySelector('.pg-grid');
    const sH = clamp((innerHeight - 110) / (BEZ_H + 56), 0.78, 1), s = wide ? sH : Math.min(clamp((innerHeight - 160) / (BEZ_H + 56), 0.6, 0.82), (air.clientWidth - 8) / BEZ_W);
    if (wide) grid.style.setProperty('--pgw', Math.round(BEZ_W * s + 44) + 'px'); else grid.style.removeProperty('--pgw');
    phone.scale = s; d3.style.width = BEZ_W + 'px'; d3.style.height = BEZ_H + 'px'; d3.style.top = (28 - BEZ_H * (1 - s) / 2) + 'px';
    air.style.height = (BEZ_H * s + 56) + 'px'; scene.resize(); render3d();
  };

  // ---- the 3D space ----
  let yaw = 0, pitch = 0, vy = 0, vp = 0, tilt = { y: 0, p: 0 }, raf = 0, lastMove = 0;
  const axes = document.getElementById('pgAxes');
  const band = (v, L) => L * Math.tanh(v / L);   // rubber band: the tilt resists as it nears its limit
  let lastT = 0;
  const render3d = now => {
    raf = 0; const t = now || performance.now(), dt = lastT ? Math.min((t - lastT) / 1000, 1 / 30) : 1 / 60; lastT = t;
    const k = 1 - Math.exp(-dt * 17), damp = Math.exp(-dt * 12);
    tilt.y += (band(vy * 3, 32) - tilt.y) * k; tilt.p += (band(vp * 3, 26) - tilt.p) * k; vy *= damp; vp *= damp;
    d3.style.transform = 'translate(-50%, 0) scale(' + (phone.scale) + ')' + (REDUCE ? '' : ' rotateY(' + tilt.y.toFixed(2) + 'deg) rotateX(' + (-tilt.p).toFixed(2) + 'deg)');
    if (Math.abs(vy) > 0.05 || Math.abs(vp) > 0.05 || Math.abs(tilt.y) > 0.05 || Math.abs(tilt.p) > 0.05) raf = requestAnimationFrame(render3d); else lastT = 0;
  };
  new ResizeObserver(fit).observe(air); addEventListener('resize', fit); fit();
  const wave = (dYawDeg, dPitchDeg) => {
    const ok = phone.airWave(dYawDeg * DEG, dPitchDeg * DEG);
    if (ok) { vy += dYawDeg * 0.6; vp += dPitchDeg * 0.6; yaw += dYawDeg; pitch += dPitchDeg; axes.textContent = 'yaw ' + (dYawDeg >= 0 ? '+' : '') + dYawDeg.toFixed(1) + '°   pitch ' + (dPitchDeg >= 0 ? '+' : '') + dPitchDeg.toFixed(1) + '°'; task('air'); if (!raf) raf = requestAnimationFrame(render3d); }
    return ok;
  };
  // the mouse over the air space is the wrist: at the 50% default, sweeping the whole air space crosses the whole desktop
  let lp = null;
  const inAir = e => { const t = e.target; if (!t.closest) return false; if (t.closest('.am-air')) return true; if (t.closest('.am-phone')) return false; return !!t.closest('#pgAir'); };
  air.addEventListener('pointermove', e => {
    if (e.pointerType === 'touch' && !inAir(e)) return;
    if (lp && lp.id === e.pointerId && (inAir(e) || e.target.closest('.am-air') || e.buttons)) { const dx = (e.clientX - lp.x), dy = (e.clientY - lp.y), k = (1440 / A.AIR_DEFAULT) / DEG / Math.max(200, air.clientWidth); wave(dx * k, -dy * k); }
    lp = { id: e.pointerId, x: e.clientX, y: e.clientY };
  });
  air.addEventListener('pointerleave', () => { lp = null; });
  // keyboard: arrows aim the air mouse, Space is the thumb
  addEventListener('keydown', e => {
    if (/input|textarea|select/i.test((document.activeElement || {}).tagName || '')) return;
    if (e.key === ' ' && phone.screen === 'air' && air.matches(':hover, :focus')) { e.preventDefault(); phone.thumb(true); }
    else if (phone.screen === 'air' && air.matches(':hover, :focus') && e.key.startsWith('Arrow')) { e.preventDefault(); wave(({ ArrowLeft: -2, ArrowRight: 2 }[e.key] || 0), ({ ArrowUp: 2, ArrowDown: -2 }[e.key] || 0)); }
    else if (['1', '2', '3'].includes(e.key) && phone.screen === 'pad' && root.querySelector('.am-pad.hover')) fing.querySelector('[data-n="' + e.key + '"]').click();
  });
  addEventListener('keyup', e => { if (e.key === ' ' && phone.thumbDown && phone.screen === 'air') phone.thumb(false); });
  // a real gyroscope, if this device has one
  const gyroBtn = document.getElementById('pgGyro');
  if ('DeviceOrientationEvent' in window && matchMedia('(pointer: coarse)').matches) {
    gyroBtn.hidden = false; let on = false, last = null;
    const handler = e => { if (e.alpha == null) return; if (last) { let da = e.alpha - last.a; if (da > 180) da -= 360; if (da < -180) da += 360; const db = e.beta - last.b; wave(-da, -db); } last = { a: e.alpha, b: e.beta }; };
    gyroBtn.addEventListener('click', async () => {
      if (on) { removeEventListener('deviceorientation', handler); on = false; gyroBtn.textContent = 'Use my phone’s gyro'; return; }
      try { if (typeof DeviceOrientationEvent.requestPermission === 'function') { const r = await DeviceOrientationEvent.requestPermission(); if (r !== 'granted') return; } } catch (_) { return; }
      last = null; addEventListener('deviceorientation', handler); on = true; gyroBtn.textContent = 'Stop using my gyro'; phone.go('air');
    });
    window.AMGyroHandler = handler;
  }
  // first hover hides the hint
  const pulse = document.getElementById('pgPulse'); root.addEventListener('pointerover', e => { if (e.pointerType === 'mouse' && e.target.closest && e.target.closest('.am-pad') && !pulseGone) { pulseGone = true; pulse.classList.add('gone'); } });
  root.addEventListener('pointerdown', e => { if (e.pointerType !== 'mouse' && !pulseGone) { pulseGone = true; pulse.classList.add('gone'); } });
  window.AMDebug = { wave, io, phone, scene };
})();

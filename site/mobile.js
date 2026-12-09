/* Phone visitors: a short tour on the computer, then the real screen becomes the app (no phone inside a phone). */
(function () {
  'use strict';
  const A = window.AM; if (!A.isMobile || !A.isMobile()) return;
  const root = document.getElementById('pg-root'); if (!root) return;
  const DEG = Math.PI / 180, reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const APK = 'https://github.com/sagarchive/airmouse/releases/latest/download/AirMouse.apk';
  const iOS = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  const el = A.PhoneUtil.el;
  document.documentElement.classList.add('is-mobile');

  // plain words first
  const title = document.getElementById('demo-title'), lede = document.querySelector('.demo-lede'), eyebrow = document.querySelector('.demo-hero .eyebrow');
  if (eyebrow) eyebrow.textContent = 'Free · open source · Android';
  if (title) title.textContent = 'Use your phone as a mouse for your computer.';
  if (lede) lede.textContent = 'Nothing to install on the computer. It pairs over Bluetooth like any wireless mouse. Needs a phone with Android 9 or later.';

  root.dataset.built = 'mobile';
  root.innerHTML = '' +
    '<div class="mb">' +
    ' <div class="mb-scene" id="mbScene" aria-label="A practice computer"></div>' +
    ' <div class="mb-cap" role="status"><span id="mbCap">Watch what it does</span><button type="button" id="mbSkip">Skip</button></div>' +
    ' <div class="mb-cta"><button type="button" class="mb-btn tryit" id="mbTry">Try it yourself</button>' + (iOS ? '<button type="button" class="mb-btn dl" id="mbShare">Send to an Android friend</button>' : '<button type="button" class="mb-btn dl" data-beta>Join the beta on Android</button>') + '</div>' +
    ' <div class="mb-chips" role="group" aria-label="Start with"><small>Start with</small><button type="button" data-s="pad">Trackpad</button><button type="button" data-s="slides">Slide remote</button><button type="button" data-s="keys">Keyboard</button><button type="button" data-s="air">Air mouse</button></div>' +
    (iOS ? ' <p class="mb-note">AirMouse is an Android app, so it can’t be installed on this iPhone. Try the practice computer here, then send the page to someone with an Android phone.</p>' : '') +
    ' <p class="mb-proof"><a href="https://github.com/sagarchive/airmouse">Open source · GPL-3.0</a> · <a href="https://github.com/sagarchive/airmouse/blob/main/android/app/src/main/AndroidManifest.xml">No internet permission: check the manifest</a></p>' +
    ' <p class="mb-sim">The computer above is a practice one inside this page. The real app pairs with your own over Bluetooth.</p>' +
    '</div>';

  // ---- the tour: only the computer, driven by the same events the phone would send ----
  const scene = new A.Scene(document.getElementById('mbScene'));
  const cap = document.getElementById('mbCap'), skip = document.getElementById('mbSkip'), tryBtn = document.getElementById('mbTry');
  let token = 0;
  const sleep = ms => new Promise(r => setTimeout(r, ms));
  const centre = (sel) => { const e = scene.desk.querySelector(sel), d = scene.desk.getBoundingClientRect(), r = e.getBoundingClientRect(); return [(r.left + r.width / 2 - d.left) / scene.scale, (r.top + r.height / 2 - d.top) / scene.scale]; };
  async function glide(sel, my) {
    const [tx, ty] = centre(sel), n = 22; for (let i = n; i > 0; i--) { if (my !== token) return false; scene.move((tx - scene.cx) / i, (ty - scene.cy) / i); await sleep(22); } return true;
  }
  const say = t => { cap.textContent = t; };
  async function tour() {
    const my = ++token; scene.resize();
    scene.sleep(false); scene.cx = 300; scene.cy = 760; scene._cursor();
    const ok = () => my === token; const type = (text) => { for (const c of text) { const r = A.keyFor(c, 'us', 'macOS'); if (r) scene.keys(r[0], r[1]); } };
    say('Move a finger on the phone. The cursor follows.'); if (!await glide('[data-act="slide-next"]', my)) return; await sleep(500); if (!ok()) return;
    say('Tap to click.'); scene.button('left', true); scene.button('left', false); await sleep(900); if (!ok()) return;
    say('Two fingers scroll.'); if (!await glide('.page-body', my)) return; for (let i = 0; i < 9 && ok(); i++) { scene.scroll(1, 0); await sleep(150); } await sleep(300); if (!ok()) return;
    say('Type from the Keyboard tab.'); if (!await glide('.notes-body', my)) return; scene.button('left', true); scene.button('left', false); for (const c of 'Hello from my phone') { if (!ok()) return; type(c); await sleep(70); } await sleep(500); if (!ok()) return;
    say('Run slides from across the room.'); if (!await glide('.slide', my)) return; scene.button('left', true); scene.button('left', false); for (let i = 0; i < 2 && ok(); i++) { await sleep(800); scene.keys(0, A.K.RIGHT); } await sleep(700); if (!ok()) return;
    say('Play, skip and change the volume.'); scene.media(0xCD); await sleep(800); scene.media(0xE9); await sleep(800); if (!ok()) return;
    say('Your turn.'); tryBtn.classList.add('nudge'); skip.hidden = true;
  }
  skip.addEventListener('click', () => { token++; say('Your turn.'); skip.hidden = true; tryBtn.classList.add('nudge'); });
  if (!reduce) { const o = new IntersectionObserver(es => { if (es[0].isIntersecting) { o.disconnect(); setTimeout(tour, 700); } }, { threshold: .5 }); o.observe(document.getElementById('mbScene')); } else { skip.hidden = true; say('Your turn.'); }

  // ---- the full-screen app ----
  let full = null, popping = false;
  function openFull(start) {
    token++; if (full) return full.go(start);
    const ov = el('div', 'mb-full', { role: 'dialog', 'aria-label': 'AirMouse demo' });
    ov.innerHTML = '<div class="mb-bar"><button type="button" class="mb-x" aria-label="Close the demo">✕</button><button type="button" class="mb-gyro" hidden>Gyro</button><button type="button" class="mb-get" data-beta>Join the beta</button></div><div class="mb-fscene" id="mbFScene"></div><p class="mb-tag">Practice computer · simulation</p><div class="mb-fphone" id="mbFPhone"></div>';
    document.body.append(ov); document.documentElement.classList.add('mb-lock');
    const fscene = new A.Scene(ov.querySelector('#mbFScene'));
    const io = {
      move: (x, y) => fscene.move(x, y), button: (b, d) => fscene.button(b, d), scroll: (w, p) => fscene.scroll(w, p), keys: (m, k, meta) => fscene.keys(m, k, meta), media: u => fscene.media(u),
      canScroll: w => fscene.canScroll(w), canZoom: () => fscene.canZoom(), clipboard: async () => { try { const t = await navigator.clipboard.readText(); if (t) return { text: t, sample: false }; } catch (_) { } return { text: 'Hello from my phone.', sample: true }; }, pointing: on => fscene.setPointing(on),
      connection: c => { fscene.setConnected(!!c); if (c) fscene.setOS(c.os); }, remote: m => fscene.focus(m === 'media' ? 'player' : 'slides'),
      screen: s => { if (s === 'remote') fscene.focus(phone.remoteMode === 'media' ? 'player' : 'slides'); else if (s === 'keys') fscene.focus('notes'); },
      settings: (k, v) => { if (k === 'os') fscene.setOS(v); },
    };
    const phone = new A.Phone(ov.querySelector('#mbFPhone'), io); phone.el.classList.add('am-full'); phone.scale = 1; phone.padTouched = false;
    fscene.setOS(phone.hostComp.os);
    const go = key => { if (key === 'slides' || key === 'media') { phone.remoteMode = key; phone.go('remote'); fscene.focus(key === 'media' ? 'player' : 'slides'); } else phone.go(key); };
    // air: a real gyroscope if there is one; otherwise dragging on the panel stands in for the wrist
    const gy = ov.querySelector('.mb-gyro'); let gyroOn = false, last = null;
    const handler = e => { if (e.alpha == null) return; if (last) { let da = e.alpha - last.a; if (da > 180) da -= 360; if (da < -180) da += 360; phone.airWave(-da * DEG, -(e.beta - last.b) * DEG); } last = { a: e.alpha, b: e.beta }; };
    if ('DeviceOrientationEvent' in window) { gy.hidden = false; gy.addEventListener('click', async () => { if (gyroOn) { removeEventListener('deviceorientation', handler); gyroOn = false; gy.textContent = 'Gyro'; return; } try { if (typeof DeviceOrientationEvent.requestPermission === 'function' && (await DeviceOrientationEvent.requestPermission()) !== 'granted') return; } catch (_) { return; } last = null; addEventListener('deviceorientation', handler); gyroOn = true; gy.textContent = 'Gyro on'; phone.go('air'); }); }
    ov.addEventListener('pointermove', e => { if (e.pointerType === 'mouse' || gyroOn || phone.screen !== 'air') return; const p = e.target.closest && e.target.closest('.am-air'); if (!p || !(e.buttons || e.pointerType === 'touch')) return; const k = (1440 / A.AIR_DEFAULT) / DEG / Math.max(200, p.clientWidth); phone.airWave((e.movementX || 0) * k, -(e.movementY || 0) * k); });
    const close = () => { token++; document.documentElement.classList.remove('mb-lock'); ov.remove(); removeEventListener('deviceorientation', handler); full = null; if (!popping && history.state && history.state.mb) { popping = true; history.back(); } };
    ov.querySelector('.mb-x').addEventListener('click', close); addEventListener('keydown', function esc(e) { if (e.key === 'Escape' && full) { close(); removeEventListener('keydown', esc); } });
    history.pushState({ mb: 1 }, ''); const pop = () => { popping = true; if (full) close(); popping = false; removeEventListener('popstate', pop); }; addEventListener('popstate', pop);
    full = { go, close }; go(start);
    // phones: tell them what to do first
    phone.toast('Drag on the grey pad. The arrow on the computer follows.');
    return full;
  }
  tryBtn.addEventListener('click', () => openFull('pad'));
  root.querySelectorAll('.mb-chips button').forEach(b => b.addEventListener('click', () => openFull(b.dataset.s)));
  const share = document.getElementById('mbShare');
  if (share) share.addEventListener('click', async () => { const data = { title: 'AirMouse', text: 'Your phone as a mouse, trackpad and keyboard. Free, open source, Android.', url: location.href.split('#')[0] }; try { if (navigator.share) await navigator.share(data); else { await navigator.clipboard.writeText(data.url); share.textContent = 'Link copied'; } } catch (_) { } });
  window.AMMobile = { openFull, tour };
})();

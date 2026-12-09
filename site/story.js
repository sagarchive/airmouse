// The opening story. A tall track with a sticky stage; scroll position drives a red cursor, rings, a wire and a red takeover.
// Only transform and opacity are written. With reduced motion the page stays a plain stack of four screens.
(() => {
  const story = document.getElementById('top'), pill = document.querySelector('.pill'), demo = document.getElementById('demo');
  if (!story) return;
  const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;

  // The pill steps out of the way: over the demo, over the red takeover, at the foot of the page (the Get buttons are right there),
  // and while reading back down the page so it never covers text. It returns the moment you scroll up.
  let inDemo = false, inRed = false, inEnd = false, demoPast = false, down = false, lastY = scrollY;
  const sync = () => { if (!pill) return; const off = inDemo || inRed || inEnd || (demoPast && down); pill.classList.toggle('off', off); pill.inert = off; };
  if (pill && demo) new IntersectionObserver(es => es.forEach(e => { inDemo = e.isIntersecting && e.intersectionRatio > 0.25; demoPast = !e.isIntersecting && e.boundingClientRect.bottom <= 0; sync(); }), { threshold: [0, .25, .5] }).observe(demo);
  const endEls = [document.getElementById('get'), document.querySelector('.foot')].filter(Boolean), endIn = new Set();
  if (pill && endEls.length) { const eo = new IntersectionObserver(es => { es.forEach(e => e.isIntersecting ? endIn.add(e.target) : endIn.delete(e.target)); inEnd = endIn.size > 0; sync(); }); endEls.forEach(e => eo.observe(e)); }
  addEventListener('scroll', () => { const y = scrollY, dy = y - lastY; if (Math.abs(dy) > 6) { down = dy > 0; lastY = y; sync(); } }, { passive: true });
  if (calm) return;

  story.classList.add('story-on');
  const $ = s => story.querySelector(s), stage = $('.stage'), cur = $('.cur'), wire = $('.wirewrap'), wl = $('.wl'), slab = $('.slab'), cue = $('.cue'), inkBox = $('.inkclip'), ink = $('.inkclip .cur'), cta = $('.story-cta');
  const rings = [...story.querySelectorAll('.rings i')], nA = $('.nd-a'), nB = $('.nd-b');
  // each beat: start, end, length of its enter and of its exit, in story time (0 to 4, one unit per screen)
  const WINDOWS = [[0, 1, 0, .2], [1, 2, .25, .2], [2, 3, .25, .2], [3.35, 4.2, .3, 0]];
  const beats = [...story.querySelectorAll('.beat')].map((el, i) => ({ el, lines: [...el.querySelectorAll('.bl > span')], s: WINDOWS[i][0], e: WINDOWS[i][1], inL: WINDOWS[i][2], outL: WINDOWS[i][3] }));
  const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v)), sm = v => v * v * (3 - 2 * v), out = v => 1 - Math.pow(1 - v, 3), inn = v => v * v * v;

  let W = 0, H = 0, V = 0, wx0 = 0, wx1 = 0, ax = 0, bx = 0, wy = 0, gx = .5, gy = .5, gs = .08;
  const measure = () => {
    W = stage.clientWidth; H = stage.clientHeight; V = Math.min(W, H);
    cur.style.width = cur.style.height = ink.style.width = ink.style.height = V + 'px'; rings.forEach(r => { r.style.width = r.style.height = V + 'px'; });
    const a = nA.getBoundingClientRect(), b = nB.getBoundingClientRect(), s = stage.getBoundingClientRect();
    ax = a.left - s.left + a.width / 2; bx = b.left - s.left + b.width / 2; wx0 = a.right - s.left; wx1 = b.left - s.left; wy = H / 2;
    wl.style.left = wx0 + 'px'; wl.style.width = Math.max(0, wx1 - wx0) + 'px';
    // where the cursor ends up: on the Join button, at the size of a real pointer
    const c = cta.getBoundingClientRect(); gx = (c.left - s.left + c.width * .93) / W; gy = (c.top - s.top + c.height * .6) / H; gs = 34 / V;
  };

  // cursor tip: [t, x, y, scale, rotation], x and y as fractions of the stage; the wire legs are filled in by measure()
  const keys = () => [
    [0, .50, .06, 1.25, -10], [.6, .50, .06, 1.25, -10],
    [1.2, .66, .40, .45, 0], [1.7, .66, .40, .45, 0],
    [2.2, ax / W, .68, .16, 0], [3.0, bx / W, .68, .16, 0], [3.4, bx / W, .68, .16, 0],
    [4, gx, gy, gs, 0]];
  const pose = t => {
    const K = keys();
    for (let i = 0; i < K.length - 1; i++) {
      const a = K[i], b = K[i + 1];
      if (t <= b[0]) { const u = sm(clamp((t - a[0]) / (b[0] - a[0] || 1))); return [0, 1, 2, 3, 4].map(j => j ? a[j] + (b[j] - a[j]) * u : 0).slice(1); }
    }
    return K[K.length - 1].slice(1);
  };

  const draw = t => {
    const [fx, fy, sc, rot] = pose(t), x = fx * W, y = fy * H;
    const tf = 'translate(' + (x - .136 * V) + 'px,' + (y - .091 * V) + 'px) scale(' + sc + ') rotate(' + rot + 'deg)';
    cur.style.transform = tf; ink.style.transform = tf;
    // rings leave the cursor like repeated clicks
    const env = clamp((t - .95) / .25) * clamp((2.05 - t) / .25);
    rings.forEach((r, i) => { const ph = (t * 1.1 + i * .25) % 1, s = .05 + ph * 1.1; r.style.opacity = (env * (1 - ph) * .9).toFixed(3); r.style.transform = 'translate(' + (x - V / 2) + 'px,' + (y - V / 2) + 'px) scale(' + s.toFixed(3) + ')'; });
    // the wire: the cursor rides it from the phone to the computer
    wire.style.opacity = (clamp((t - 1.85) / .2) * clamp((3.25 - t) / .2)).toFixed(3);
    wl.style.transform = 'scaleX(' + clamp((t - 2.0) / 1.0).toFixed(3) + ')';
    // the red takeover
    const up = 1 - sm(clamp((t - 3.05) / .55));
    slab.style.transform = 'translateY(' + (up * 101).toFixed(2) + '%)';
    // a second, ink-coloured cursor shows only where the red has covered the page, so the pointer inverts as the slab rises past it
    inkBox.style.clipPath = 'inset(' + (up * 1.01 * H).toFixed(1) + 'px 0 0 0)';
    cta.classList.toggle('aim', t > 3.97);
    if (cue) cue.style.opacity = clamp(1 - t * 14);
    beats.forEach(b => {
      const inP = b.inL ? clamp((t - b.s) / b.inL) : 1, outP = b.outL ? clamp((t - (b.e - b.outL)) / b.outL) : 0;
      b.el.style.opacity = (inP * (1 - outP)).toFixed(3);
      b.lines.forEach((l, i) => { const e = out(clamp((inP * 1.3 - i * .18))), x2 = inn(clamp(outP * 1.3 - i * .12)); l.style.transform = 'translateY(' + ((1 - e) * 110 - x2 * 110).toFixed(2) + '%)'; });
      if (b.el.classList.contains('b4')) b.el.inert = t < 3.35;   // its buttons are only reachable once it is on screen
    });
  };

  let raf = 0, lastT = -1;
  const frame = () => {
    raf = 0; const r = story.getBoundingClientRect(), len = r.height - innerHeight;
    const t = clamp(-r.top / len) * 4;
    const red = r.bottom > innerHeight * .5 && t > 3.3; if (red !== inRed) { inRed = red; sync(); }   // the red takeover has its own Join button
    if (t === lastT) return; lastT = t; draw(t);
  };
  const kick = () => { if (!raf) raf = requestAnimationFrame(frame); };
  addEventListener('scroll', kick, { passive: true });
  addEventListener('resize', () => { measure(); lastT = -1; kick(); });
  (document.fonts ? document.fonts.ready : Promise.resolve()).then(() => { measure(); lastT = -1; kick(); });
  measure(); draw(0); lastT = 0;
})();

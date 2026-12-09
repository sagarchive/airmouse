(() => {
  const root = document.documentElement;
  const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
  root.classList.add('js');

  // reveal on scroll, staggered by --i (40 ms each). The demo at the top is never hidden.
  const rv = document.querySelectorAll('main .kicker, main .fine, main .btns, .steps li, .jobs article, .nots li, .spec tr, .get-title');
  rv.forEach(e => e.classList.add('rv'));
  const io = new IntersectionObserver(es => es.forEach(e => { if (e.isIntersecting) { e.target.classList.add('in'); io.unobserve(e.target); } }), { threshold: .12 });
  rv.forEach(e => io.observe(e));
  if (/[?&]reveal\b/.test(location.search)) rv.forEach(e => e.classList.add('in')); // for print and screenshots

  // headlines slide up line by line out of a mask. Lines are measured, so they are rebuilt when the width changes.
  const revealAll = /[?&]reveal\b/.test(location.search), mobile = !!document.querySelector('.is-mobile');
  const lineIO = new IntersectionObserver(es => es.forEach(e => { if (e.isIntersecting) { e.target.querySelectorAll('.ln').forEach(l => l.classList.add('on')); e.target.dataset.on = '1'; lineIO.unobserve(e.target); } }), { threshold: .2 });
  const split = (el, gap) => {
    const text = el.dataset.text || el.textContent.trim(); el.dataset.text = text; el.setAttribute('aria-label', text);
    el.innerHTML = text.split(/\s+/).map(w => '<span class="w">' + w + '</span>').join(' ');
    const lines = []; let top = null;
    el.querySelectorAll('.w').forEach(w => { if (w.offsetTop !== top) { lines.push([]); top = w.offsetTop; } lines[lines.length - 1].push(w.textContent); });
    el.innerHTML = lines.map((l, i) => '<span class="ln" aria-hidden="true"><span style="--i:' + i + '">' + l.join(' ') + '</span></span>').join('');
    el.style.setProperty('--gap', gap + 'ms');
  };
  const maskEls = reduce ? [] : [...document.querySelectorAll('.demo-title, main .h2')].filter(e => !(mobile && e.classList.contains('demo-title')));
  const gapOf = e => e.classList.contains('demo-title') ? 90 : 70;
  const build = () => maskEls.forEach(e => {
    const was = e.dataset.on === '1'; e.classList.add('nt'); split(e, gapOf(e));
    if (was || revealAll) e.querySelectorAll('.ln').forEach(l => l.classList.add('on')); else if (e.classList.contains('demo-title')) lineIO.observe(e);
    requestAnimationFrame(() => requestAnimationFrame(() => e.classList.remove('nt')));
  });
  if (maskEls.length) {
    (document.fonts ? document.fonts.ready : Promise.resolve()).then(() => { build(); maskEls.forEach(e => { if (!e.classList.contains('demo-title') && !revealAll) lineIO.observe(e); }); });
    let lastW = innerWidth, t; addEventListener('resize', () => { clearTimeout(t); t = setTimeout(() => { if (innerWidth !== lastW) { lastW = innerWidth; build(); } }, 200); });
  }

  // numbers that roll: <span data-odo="3,600">
  document.querySelectorAll('[data-odo]').forEach(e => {
    const v = e.dataset.odo; e.setAttribute('aria-label', v); let k = 0;
    e.classList.add('odo'); e.innerHTML = [...v].map(c => /\d/.test(c) ? '<span class="col" aria-hidden="true" style="--d:' + c + ';--k:' + (k++) + '"><span class="wheel">' + '0123456789'.replace(/\d/g, d => '<b>' + d + '</b>') + '</span></span>' : '<span aria-hidden="true">' + c + '</span>').join('');
  });

  // the feature cards jump into the demo
  document.querySelectorAll('[data-try]').forEach(b => b.addEventListener('click', () => {
    document.getElementById('demo').scrollIntoView({ behavior: reduce ? 'auto' : 'smooth', block: 'start' });
    if (window.AMGo) window.AMGo(b.dataset.try);
  }));

  document.querySelectorAll('.jobs article').forEach(a => a.addEventListener('click', e => { if (!e.target.closest('button')) a.querySelector('[data-try]').click(); }));

  // ---- the beta dialog ----
  const dlg = document.getElementById('betaDialog'); if (!dlg) return;
  const KEY = 'am-beta-steps';
  const read = () => { try { return JSON.parse(sessionStorage.getItem(KEY) || '[]'); } catch (_) { return []; } };
  const write = a => { try { sessionStorage.setItem(KEY, JSON.stringify(a)); } catch (_) { } };
  const paint = () => { const d = read(); dlg.querySelectorAll('.bd-steps li').forEach(li => li.classList.toggle('done', d.includes(li.dataset.step))); };
  let opener = null;
  const open = btn => {
    opener = btn; const r = btn.getBoundingClientRect(); // grow from the button that was pressed
    const box = dlg.getBoundingClientRect(); dlg.style.setProperty('--ox', Math.round(r.left + r.width / 2 - box.left) + 'px'); dlg.style.setProperty('--oy', Math.round(r.top + r.height / 2 - box.top) + 'px');
    paint();
    if (dlg.showModal) { dlg.showModal(); const b2 = dlg.getBoundingClientRect(); dlg.style.setProperty('--ox', Math.round(r.left + r.width / 2 - b2.left) + 'px'); dlg.style.setProperty('--oy', Math.round(r.top + r.height / 2 - b2.top) + 'px'); }
    else { dlg.setAttribute('open', ''); }
  };
  const close = () => {
    if (!dlg.open) return; if (reduce) { dlg.close(); opener && opener.focus(); return; }
    dlg.classList.add('closing'); setTimeout(() => { dlg.classList.remove('closing'); dlg.close(); opener && opener.focus(); }, 170);
  };
  document.querySelectorAll('[data-beta]').forEach(b => b.addEventListener('click', () => open(b)));
  dlg.querySelector('[data-close]').addEventListener('click', close);
  dlg.addEventListener('click', e => { if (e.target === dlg) close(); }); // the backdrop
  dlg.addEventListener('cancel', e => { e.preventDefault(); close(); }); // Escape
  dlg.querySelectorAll('[data-done]').forEach(b => b.addEventListener('click', () => { const d = read(), s = b.dataset.done; const next = d.includes(s) ? d.filter(x => x !== s) : d.concat(s); write(next); paint(); }));
  const link = document.getElementById('bdLink'), copy = document.getElementById('bdCopy');
  copy.addEventListener('click', async () => { try { await navigator.clipboard.writeText(link.value); } catch (_) { link.select(); document.execCommand && document.execCommand('copy'); } copy.textContent = 'Copied'; setTimeout(() => { copy.textContent = 'Copy'; }, 1600); });
  document.getElementById('bdShare').addEventListener('click', async () => { const data = { title: 'AirMouse', text: 'Your phone as a mouse, trackpad and keyboard. Free, open source, Android.', url: location.href.split('#')[0] }; try { if (navigator.share) await navigator.share(data); else { await navigator.clipboard.writeText(data.url); document.getElementById('bdShare').textContent = 'Link copied'; } } catch (_) { } });
  if (location.hash === '#beta-steps') setTimeout(() => open(document.querySelector('[data-beta]')), 300);
})();

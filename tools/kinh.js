/* ---------- kính lỏng: nền có dải sáng, mỗi tấm kính bẻ cong nền ở mép ---------- */
const KINH = (() => {
  const NS = 'http://www.w3.org/2000/svg', root = document.documentElement;
  const svg = document.createElementNS(NS, 'svg'); svg.setAttribute('width', 0); svg.setAttribute('height', 0); svg.style.cssText = 'position:absolute;width:0;height:0'; svg.setAttribute('aria-hidden', 'true');
  const SEL = '.card,.bento,.stats,.search,.seg,.chip,.cap,.sheet,.glass,.bar>button,.hbtn,.keys button:not(.p),.addr,.grid,.pbar,.edit input,.dialglass,.orbs b';
  let light = false, tripped = 0, maps = new Map(), made = new Map(), seq = 0;
  try { tripped = +localStorage.getItem('kinhcham') || 0; light = tripped >= 3; } catch {}
  const can = !light && CSS.supports('backdrop-filter', 'url(#a) blur(1px)');

  /* Nền: màu trời và ba dải sáng uốn lượn, dựng một lần thành ảnh */
  const C = { dark: ['#050B0C', '#0A1716', '#04080B', '15,154,108', '30,94,154', '11,107,107'], light: ['#DDF3EA', '#EEF3F8', '#E9F2F3', '147,226,194', '180,210,246', '166,230,220'] };
  function scene(dark) {
    const w = innerWidth || 393, h = innerHeight || 851, s = Math.min(1, 460 / w), cv = document.createElement('canvas'); cv.width = Math.round(w * s); cv.height = Math.round(h * s);
    const g = cv.getContext('2d'), c = C[dark ? 'dark' : 'light'], k = Math.max(cv.width / 390, cv.height / 844);
    const sky = g.createLinearGradient(0, 0, cv.width * .25, cv.height); sky.addColorStop(0, c[0]); sky.addColorStop(.5, c[1]); sky.addColorStop(1, c[2]); g.fillStyle = sky; g.fillRect(0, 0, cv.width, cv.height);
    for (const [x, y, r, col, a] of [[.05, .02, .62, c[3], dark ? .34 : .42], [1.04, .4, .6, c[4], dark ? .22 : .40], [.1, 1.02, .6, c[5], dark ? .18 : .34]]) { const q = g.createRadialGradient(x * cv.width, y * cv.height, 0, x * cv.width, y * cv.height, r * cv.height); q.addColorStop(0, `rgba(${col},${a})`); q.addColorStop(1, `rgba(${col},0)`); g.fillStyle = q; g.fillRect(0, 0, cv.width, cv.height); }
    g.translate((cv.width - 390 * k) / 2, (cv.height - 844 * k) / 2); g.scale(k, k); g.lineCap = 'round';
    const path = p => { const [x0, y0, x1, y1, x2, y2, x3, y3, x4, y4, x5, y5] = p; g.beginPath(); g.moveTo(x0, y0); g.bezierCurveTo(x1, y1, x2, y2, x3, y3); g.bezierCurveTo(2 * x3 - x2, 2 * y3 - y2, x4, y4, x5, y5); };
    const band = (p, wd, a, b, o) => { const q = g.createLinearGradient(-60, 100, 430, 620); q.addColorStop(0, `rgba(${a},${o})`); q.addColorStop(.5, `rgba(${b},${o})`); q.addColorStop(1, `rgba(${a},${o * .12})`); g.strokeStyle = q; g.lineWidth = wd; path(p); g.stroke(); };
    const edge = (p, dy, o) => { g.save(); g.translate(0, dy); g.strokeStyle = `rgba(255,255,255,${o})`; g.lineWidth = 1.3; path(p); g.stroke(); g.restore(); };
    const A = [-70, 220, 60, 90, 140, 390, 270, 270, 440, 120, 470, 180], B = [-80, 610, 40, 490, 180, 770, 300, 630, 450, 530, 480, 590], D = [300, -70, 220, 90, 390, 230, 300, 400, 170, 670, 270, 900], o = dark ? [.55, .42, .34] : [.62, .50, .40];
    band(D, 120, c[5], c[3], o[2]); band(A, 92, c[3], c[4], o[0]); edge(A, -46, dark ? .24 : .6); edge(A, 46, dark ? .11 : .34); band(B, 110, c[4], c[5], o[1]); edge(B, -55, dark ? .22 : .6); edge(B, 55, dark ? .09 : .34);
    root.style.setProperty('--scene', `url(${cv.toDataURL('image/jpeg', .9)})`);
  }

  /* Bản đồ độ lệch của một tấm kính bo góc: chỉ dải ở mép bị bẻ cong */
  function map(w, h, r, band) {
    const key = [w, h, r, band].join(); let u = maps.get(key); if (u) return u;
    const s = .5, W = Math.max(2, Math.round(w * s)), H = Math.max(2, Math.round(h * s)), cv = document.createElement('canvas'); cv.width = W; cv.height = H;
    const g = cv.getContext('2d'), im = g.createImageData(W, H), d = im.data;
    for (let j = 0; j < H; j++) for (let i = 0; i < W; i++) {
      const px = (i + .5) / s - w / 2, py = (j + .5) / s - h / 2, qx = Math.abs(px) - w / 2 + r, qy = Math.abs(py) - h / 2 + r, ox = Math.max(qx, 0), oy = Math.max(qy, 0), depth = r - Math.hypot(ox, oy) - Math.min(Math.max(qx, qy), 0);
      let a = 0, nx = 0, ny = 0;
      if (depth < band) { if (qx > 0 && qy > 0) { const l = Math.hypot(qx, qy) || 1; nx = Math.sign(px) * qx / l; ny = Math.sign(py) * qy / l; } else if (qx > qy) nx = Math.sign(px); else ny = Math.sign(py); const t = Math.min(1, Math.max(0, 1 - depth / band)); a = 1 - Math.sqrt(1 - t * t); }
      const o = (j * W + i) * 4; d[o] = 128 - nx * a * 127; d[o + 1] = 128 - ny * a * 127; d[o + 2] = 128; d[o + 3] = 255;
    }
    g.putImageData(im, 0, 0); u = cv.toDataURL(); if (maps.size > 60) maps.delete(maps.keys().next().value); maps.set(key, u); return u;
  }
  function filter(w, h, r, e0) {
    const key = [w, h, r, e0 && e0.closest('.dock') ? 1 : e0 && e0.matches('.dialglass') ? 2 : 0].join(); let f = made.get(key); if (f) return f.id;
    const m = Math.min(w, h), big = m > 90, dk = e0 && e0.closest('.dock'), band = big ? Math.min(30, m * .28) : m * .46, amt = big ? 46 : Math.min(34, m * .56), id = 'k' + (++seq);
    const ch = (q, mx, sc) => `<feDisplacementMap in="b" in2="m" scale="${sc}" xChannelSelector="R" yChannelSelector="G" result="d${q}"/><feColorMatrix in="d${q}" values="${mx}" result="c${q}"/>`;
    const e = document.createElementNS(NS, 'filter'); e.id = id;
    for (const [a, v] of [['x', 0], ['y', 0], ['width', w], ['height', h], ['filterUnits', 'userSpaceOnUse'], ['color-interpolation-filters', 'sRGB']]) e.setAttribute(a, v);
const head = `<feGaussianBlur in="SourceGraphic" stdDeviation="${dk ? 6.5 : big ? 2.6 : 1.8}" result="b"/><feImage href="${map(w, h, r, band)}" x="0" y="0" width="${w}" height="${h}" preserveAspectRatio="none" result="m"/>`;
    // Chỉ dock và mặt tròn ở trang chính tách màu ở mép; các tấm khác bẻ cong một lượt cho nhẹ máy
    const rich = dk || (e0 && e0.matches('.dialglass'));
    e.innerHTML = head + (rich ? ch('r', '1 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 0 1 0', amt * 2.24) + ch('g', '0 0 0 0 0 0 1 0 0 0 0 0 0 0 0 0 0 0 1 0', amt * 2) + ch('b', '0 0 0 0 0 0 0 0 0 0 0 0 1 0 0 0 0 0 1 0', amt * 1.76) + '<feBlend in="cr" in2="cg" mode="screen" result="x"/><feBlend in="x" in2="cb" mode="screen"/>'
      : `<feDisplacementMap in="b" in2="m" scale="${amt * 2}" xChannelSelector="R" yChannelSelector="G"/>`);
    svg.appendChild(e); made.set(key, { id, e });
    if (made.size > 70) { const [k0, v0] = made.entries().next().value; v0.e.remove(); made.delete(k0); }
    return id;
  }

  const seen = new WeakMap();
  const dress = e => {
    const w = e.offsetWidth, h = e.offsetHeight; if (w < 8 || h < 8) return;
    const key = w + 'x' + h; if (seen.get(e) === key) return; seen.set(e, key);
    // Danh sách dài hơn màn hình thì chỉ làm mờ, không bẻ cong, để cuộn vẫn nhẹ
    if (h > innerHeight * 1.15) { e.style.setProperty('--bf', 'none'); return; }
    const r = Math.min(parseFloat(getComputedStyle(e).borderTopLeftRadius) || 0, w / 2, h / 2);
    e.style.setProperty('--bf', `url(#${filter(w, h, Math.round(r), e)}) saturate(1.34) brightness(var(--kb,1.05))`);
  };
  const ro = can && new ResizeObserver(l => l.forEach(x => dress(x.target)));
  // Kính nằm trong bảng không cần bẻ cong nữa, bảng đã là một tấm kính
  const watch = e => { if (!e.parentElement || !e.parentElement.closest('.sheet')) ro.observe(e); };
  const scan = n => { if (n.nodeType !== 1) return; if (n.matches(SEL)) watch(n); n.querySelectorAll(SEL).forEach(watch); };
  addEventListener('DOMContentLoaded', () => {
    document.body.appendChild(svg);
    if (!can) { root.classList.add('nhe'); return; }
    scan(document.body); new MutationObserver(l => l.forEach(m => m.addedNodes.forEach(scan))).observe(document.body, { childList: true, subtree: true });
  });
  /* Máy vẽ không kịp thì chuyển sang kính nhẹ cho lần mở này; ba lần mở liên tiếp đều chậm thì giữ luôn kính nhẹ */
  let n = 0, sum = 0, run = 0, done = false;
  const note = v => { done = true; try { localStorage.setItem('kinhcham', v); } catch {} };
  function probe() {
    if (!can || done || run) return; run = 1; let t0 = 0, left = 26, near = [];
    const f = t => {
      if (t0) { const d = Math.min(t - t0, 250); n++; sum += d; near.push(d); if (near.length > 8) near.shift(); } t0 = t;
      const slow = near.length === 8 && near.reduce((a, b) => a + b) / 8 > 90;
      if (slow || (n >= 60 && sum / n > 26)) { root.classList.add('nhe'); note(tripped + 1); return; }
      if (n >= 120) { if (sum / n < 20) note(0); done = true; return; }
      if (--left) requestAnimationFrame(f); else run = 0;
    };
    requestAnimationFrame(f);
  }
  addEventListener('scroll', probe, true); addEventListener('pointerdown', probe, true);
  let dark = null; addEventListener('resize', () => { if (dark !== null) scene(dark); });
  return { theme(d) { dark = d; scene(d); } };
})();

'use strict';
const $ = id => document.getElementById(id);
const esc = s => String(s == null ? '' : s).replace(/[&<>"'`]/g, c => '&#' + c.charCodeAt(0) + ';');
const num = n => Number(n || 0).toLocaleString('vi-VN');
const two = n => String(n).padStart(2, '0');
const clock = (t, s) => { const d = new Date(t); return two(d.getHours()) + ':' + two(d.getMinutes()) + (s ? ':' + two(d.getSeconds()) : ''); };
const GO = '<svg class="go" viewBox="0 0 24 24"><path d="m9 5 7 7-7 7"/></svg>';
const X = '<svg viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18"/></svg>';
const WARN = '<svg viewBox="0 0 24 24"><path d="M12 8v5M12 16.500v.01"/><circle cx="12" cy="12" r="9"/></svg>';
const STOP = '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="m6 6 12 12"/></svg>';
const TICK = '<svg viewBox="0 0 24 24"><path d="m5 12.500 4.500 4.500L19 7.500"/></svg>';

const I = (d, k) => `<span class="oi ${k || ''}"><svg viewBox="0 0 24 24">${d}</svg></span>`;
const IC = {
  app: '<rect x="4.500" y="4.500" width="15" height="15" rx="4"/><path d="M9 10v.01M15 10v.01M9 14.500h6"/>', clock: '<circle cx="12" cy="12" r="8.500"/><path d="M12 7.500V12l3 2"/>', edit: '<path d="M4.500 19.500 5.500 15 16 4.500a2 2 0 0 1 3 3L8.500 18.500z"/>', power: '<path d="M12 4v8"/><path d="M7.200 7.200a6.800 6.800 0 1 0 9.600 0"/>',
  web: '<circle cx="12" cy="12" r="8.500"/><path d="M3.500 12h17M12 3.500c2.600 2.500 3.700 5.300 3.700 8.500s-1.100 6-3.700 8.500c-2.600-2.500-3.700-5.300-3.700-8.500s1.100-6 3.700-8.500z"/>',
  fix: '<path d="M14.800 5.200a4.300 4.300 0 0 0-4.900 5.700l-5.300 5.300a2.300 2.300 0 0 0 3.200 3.200l5.300-5.300a4.300 4.300 0 0 0 5.700-4.900l-2.600 2.600-2.900-.700-.700-2.900z"/>',
  ads: '<circle cx="12" cy="12" r="8.500"/><path d="m6 6 12 12"/>',
  safe: '<path d="M12 3.400 5 6v5.600c0 4.200 2.900 7.500 7 9 4.100-1.500 7-4.800 7-9V6z"/><path d="m9 12 2.200 2.200L15.200 10"/>',
  family: '<circle cx="9" cy="8.500" r="3"/><circle cx="16.500" cy="10" r="2.300"/><path d="M3.800 19c.5-3.400 2.500-5.200 5.200-5.200s4.700 1.800 5.200 5.200M15.600 14.600c2.500-.2 4.200 1.300 4.700 4.100"/>',
  rules: '<path d="M4.500 7h9M4.500 12h6M4.500 17h7"/><path d="m14.500 15.500 2.200 2.200 4-4.400"/>',
  score: '<path d="M4.500 16a7.900 7.900 0 1 1 15 0"/><path d="m12 15 3.600-4.600"/><circle cx="12" cy="15.500" r="1.300"/>',
  dns: '<rect x="4" y="5" width="16" height="6" rx="2"/><rect x="4" y="13" width="16" height="6" rx="2"/><path d="M7.500 8v.01M7.500 16v.01"/>',
  moon: '<path d="M19.500 14.200A8 8 0 0 1 9.800 4.500a8 8 0 1 0 9.700 9.700z"/>',
  data: '<path d="M5 19V11M10 19V5M15 19v-6M20 19V8"/>',
  help: '<circle cx="12" cy="12" r="8.500"/><path d="M9.700 9.500a2.400 2.400 0 1 1 3.500 2.200c-.8.4-1.200.9-1.200 1.800M12 16.500v.01"/>',
  up: '<path d="M19.500 12a7.500 7.500 0 1 1-2.300-5.400"/><path d="M19.800 4v4h-4"/>',
  run: '<path d="M13 3.500 5.500 13.500H12l-1 7 7.500-10H12z"/>',
  filter: '<path d="M4 5h16l-6 7.500V19l-4-2v-4.500z"/>'
};
const tile = (act, attr, icon, kind, name, sub, big) => `<button class="row ic" data-act="${act}" ${attr}>${I(icon, kind)}<span class="t"><b>${name}</b><small>${sub}</small></span>${big ? `<span class="v big">${big}</span>` : ''}${GO}</button>`;
/* Thanh chọn có giọt kính trượt, cùng chất với dock. */
const segMem = {};
const seg = (key, act, items, cur, attr) => { const i = Math.max(0, items.findIndex(x => x[0] === cur)); return `<div class="seg" data-seg="${key}" data-i="${i}" style="--n:${items.length};--i:${segMem[key] === undefined ? i : segMem[key]}">${items.map(x => `<button data-act="${act}" ${attr(x[0])} aria-pressed="${x[0] === cur}">${x[1]}</button>`).join('')}</div>`; };
function lenses(root) { root.querySelectorAll('[data-seg]').forEach(e => { const k = e.dataset.seg, i = +e.dataset.i; if (segMem[k] !== undefined && segMem[k] !== i) { e.getBoundingClientRect(); requestAnimationFrame(() => e.style.setProperty('--i', i)); } segMem[k] = i; }); }

/* ---------- cầu nối ---------- */
let seq = 0;
const waits = new Map();
window.__cb = (id, r) => { const w = waits.get(id); waits.delete(id); if (w) w(r); };
const send = (m, a) => new Promise(ok => { const id = ++seq; waits.set(id, ok); Native.call(id, m, JSON.stringify(a || {})); });
/* Việc cần mã PIN: hỏi mã rồi làm lại. Bấm Thôi thì dừng hẳn và vẽ lại trạng thái thật. */
const ask = async (m, a) => {
  const r = await send(m, a);
  if (!r || !r.locked) return r;
  if (await pinAsk('Nhập mã PIN', 'Cần mã để thay đổi bộ lọc', p => send('unlock', { pin: p }))) return ask(m, a);
  resync(); return new Promise(() => {});
};
function resync() { refresh(); if (page === 'services') A.services(); if (page === 'fix') A.fix(); }

/* ---------- bàn phím mã PIN ---------- */
let pinDone = null, pinCheck = null, pinV = '', pinBusy = false;
function pinAsk(title, text, check) {
  pinV = ''; pinCheck = check;
  put($('pin'), `<h3>${title}</h3><p id="pinmsg">${text}</p><div class="dots" id="dots">${'<i></i>'.repeat(4)}</div><div class="keys">${[1, 2, 3, 4, 5, 6, 7, 8, 9].map(n => `<button data-act="key" data-n="${n}">${n}</button>`).join('')}<button class="p" data-act="pincancel">Thôi</button><button data-act="key" data-n="0">0</button><button class="p" data-act="key" data-n="x" aria-label="Xoá">Xoá</button></div>`);
  $('pin').__h = null; $('pin').classList.add('on');
  return new Promise(ok => { pinDone = ok; });
}
function pinEnd(v) { $('pin').classList.remove('on'); const d = pinDone; pinDone = null; if (d) d(v); }
async function pinKey(n) {
  if (pinBusy) return; tick();
  pinV = n === 'x' ? pinV.slice(0, -1) : (pinV + n).slice(0, 4);
  const dots = () => [...$('dots').children].forEach((e, i) => e.classList.toggle('f', i < pinV.length)); dots();
  if (pinV.length < 4) return;
  pinBusy = true; const v = pinV, r = await pinCheck(v); pinBusy = false;
  if (r && r.error) { $('pinmsg').textContent = r.error; $('pinmsg').className = 'bad'; pinV = ''; dots(); } else if (!r || !r.again) pinEnd(v);
}
async function pinNew() {
  const a = await pinAsk('Đặt mã PIN', 'Chọn 4 chữ số', async () => null); if (!a) return false;
  const b = await pinAsk('Nhập lại mã', 'Gõ lại đúng 4 chữ số vừa chọn', async v => v === a ? null : { error: 'Không khớp, gõ lại nhé' });
  return b ? a : false;
}
const tick = () => Native.tick();
const put = (el, html) => { if (el.__h !== html) { el.__h = html; el.innerHTML = html; lenses(el); } };
let toastT;
function toast(s) { const t = $('toast'); t.textContent = s; t.classList.add('on'); clearTimeout(toastT); toastT = setTimeout(() => t.classList.remove('on'), 2400); }

window.__insets = (t, b) => { const s = document.documentElement.style; s.setProperty('--top', Math.round(t) + 'px'); s.setProperty('--bot', Math.round(b) + 'px'); };
window.__theme = d => { document.documentElement.dataset.dark = d ? 1 : 0; KINH.theme(!!d); ring.paint(); };
let visible = true;
window.__visible = v => { visible = v; if (v) { poll(); ring.wake(); loadUpd(); } };

/* ---------- vòng sóng: ồn khi tắt, phẳng khi bật ---------- */
const ring = (() => {
  const N = 84, cv = $('ring'), g = cv.getContext('2d');
  const h = new Float32Array(N), hot = new Float32Array(N), seed = Float32Array.from({ length: N }, () => Math.random() * 100);
  const still = matchMedia('(prefers-reduced-motion:reduce)').matches;
  let level = 1, goal = 1, raf = 0, last = 0;
  const css = n => getComputedStyle(document.documentElement).getPropertyValue(n).trim();
  let col = {};
  function colors() { col = { calm: rgb(css('--calm')), noise: rgb(css('--noise')), sub: rgb(css('--ring')) }; }
  const rgb = x => { x = x.replace('#', ''); if (x.length === 3) x = x.replace(/./g, '$&$&'); return [0, 2, 4].map(i => parseInt(x.substr(i, 2), 16)); };
  const mix = (a, b, t) => 'rgb(' + a.map((v, i) => Math.round(v + (b[i] - v) * t)) + ')';
  function draw(t) {
    const w = cv.clientWidth, d = Math.min(3, devicePixelRatio || 1);
    if (!w) return;
    if (cv.width !== Math.round(w * d)) cv.width = cv.height = Math.round(w * d);
    g.setTransform(d, 0, 0, d, 0, 0);
    g.clearRect(0, 0, w, w);
    const c = w / 2, base = w * .385, amp = w * .108;
    g.lineCap = 'round';
    g.lineWidth = Math.max(2.5, w * .0125);
    for (let i = 0; i < N; i++) {
      const a = i / N * Math.PI * 2 - Math.PI / 2, s = seed[i];
      const n = .5 + .5 * Math.sin(t * .0031 + s) * Math.sin(t * .0019 + s * 1.7) + .28 * Math.sin(t * .0067 + s * 3);
      const lull = .40 + .13 * Math.sin(a * 5 + 1) + .11 * Math.sin(a * 9 - .6) + .10 * Math.sin(s);
      const v = Math.max(0, Math.min(1, n)) * level + lull * (1 - level) + h[i] * .6;
      const len = 1.5 + v * amp, x = Math.cos(a), y = Math.sin(a);
      g.strokeStyle = level > .02 ? mix(col.calm, col.noise, Math.max(level * .92, hot[i])) : hot[i] > .02 ? mix(col.calm, col.noise, hot[i]) : mix(col.calm, col.calm, 0);
      g.beginPath(); g.moveTo(c + x * (base - len * .45), c + y * (base - len * .45)); g.lineTo(c + x * (base + len), c + y * (base + len)); g.stroke();
    }
  }
  function frame(t) {
    raf = 0;
    // Bảng hoặc trang khác đang che thì vòng đứng yên; 30 khung mỗi giây là đủ, không vẽ theo nhịp 120 Hz
    if (sheetOn || page || !visible || tab !== 'home') return;
    if (t - last < 28 && t > last) { raf = requestAnimationFrame(frame); return; }
    const dt = Math.min(50, t - last || 16); last = t;
    level += (goal - level) * (1 - Math.exp(-dt / 260));
    if (Math.abs(goal - level) < .004) level = goal;
    let busy = level > 0;
    const k = Math.exp(-dt / 210);
    for (let i = 0; i < N; i++) { h[i] *= k; hot[i] *= k; if (h[i] < .004) h[i] = hot[i] = 0; else busy = true; }
    draw(t);
    if (busy && !still) raf = requestAnimationFrame(frame);
  }
  const wake = () => { if (!raf) { last = performance.now() - 30; raf = requestAnimationFrame(frame); } };
  return {
    set(on) { const v = on ? 0 : 1; if (v !== goal) { goal = v; if (still) level = v; wake(); } },
    jump(on) { goal = level = on ? 0 : 1; },
    hit(n) { if (still) return; for (let j = 0; j < Math.min(5, n); j++) { const c = Math.random() * N | 0; for (let k = -3; k <= 3; k++) { const i = (c + k + N) % N, v = Math.exp(-k * k / 2.4) * (.75 + Math.random() * .35); if (v > h[i]) { h[i] = v; hot[i] = Math.min(1, v * 1.25); } } } wake(); },
    paint() { colors(); wake(); draw(performance.now()); }, wake
  };
})();

/* ---------- trang chủ ---------- */
let S = null, tab = 'home', range = 'day', picked = -1, shown = 0;
/* Số lớn viết gọn để ba ô luôn vừa một hàng */
const short = n => n < 10000 ? num(n) : n < 1e6 ? Math.round(n / 1000) + 'K' : (n / 1e6).toFixed(1).replace('.', ',') + 'Tr';
const isPaused = () => S.on && S.paused > 0;

function countTo(n) {
  const el = $('count');
  if (n === shown && el.textContent) return;
  const from = n > shown && n - shown < 400 && shown ? shown : n; shown = n;
  const t0 = performance.now(), step = t => {
    const p = Math.min(1, (t - t0) / 500), v = Math.round(from + (n - from) * p);
    if (shown !== n) return;
    el.textContent = num(v); el.classList.toggle('l', v >= 100000);
    if (p < 1 && from !== n) requestAnimationFrame(step);
  };
  step(t0);
}

function home() {
  const p = isPaused(), on = S.on && !p;
  ring.set(on);
  countTo(S.blocked);
  $('countlabel').textContent = S.blocked ? 'lượt bị chặn hôm nay' : 'chưa chặn lượt nào hôm nay';
  $('status').textContent = S.starting ? 'Đang bật' : p ? 'Tạm dừng' : on ? 'Đang chặn' : 'Đang tắt';
  $('dial').setAttribute('aria-label', S.on ? 'Tắt chặn quảng cáo' : 'Bật chặn quảng cáo');
  let sub;
  if (p) { const s = Math.ceil(S.paused / 1000); sub = 'Tự chặn lại sau ' + (s >= 60 ? Math.floor(s / 60) + ' phút ' + two(s % 60) + ' giây' : s + ' giây'); }
  else if (on) sub = 'Quảng cáo và trình theo dõi bị chặn cả máy';
  else sub = S.starting ? '' : 'Quảng cáo và trình theo dõi đang đi qua tự do';
  $('substatus').textContent = sub;
  put($('acts'), S.starting ? '' : p ? '<button class="btn main" data-act="resume">Chặn lại ngay</button>'
    : on ? [[5, '5 phút'], [30, '30 phút'], [60, '1 giờ']].map((x, i) => `<button class="chip" data-act="pause" data-m="${x[0]}" aria-label="Tạm dừng ${x[1]}">${i ? '' : '<svg viewBox="0 0 24 24"><path d="M9 6v12M15 6v12"/></svg>'}${x[1]}</button>`).join('')
    : '<button class="btn main" data-act="toggle"><svg viewBox="0 0 24 24"><path d="M12 4v8"/><path d="M7.200 7.200a6.800 6.800 0 1 0 9.600 0"/></svg>Bật chặn quảng cáo</button>');
  const orb = $('orb'); orb.dataset.on = S.starting ? 'wait' : p ? 'pause' : on ? '1' : '0'; orb.setAttribute('aria-label', S.on ? 'Tắt chặn quảng cáo' : 'Bật chặn quảng cáo');

  let n = '';
  if (S.error) n += notice(esc(S.error), S.error.includes('VPN') ? 'vpn' : '', 'Mở cài đặt VPN');
  if (S.pdns) n += notice('Máy đang dùng DNS riêng tư (' + esc(S.pdns) + ') nên quảng cáo đi vòng qua Lặng. Vào Cài đặt máy, tìm "DNS riêng tư" và chọn Tắt.', 'network', 'Mở cài đặt mạng');
  if (S.on && S.dnsError) n += notice('Máy chủ DNS không trả lời. Kiểm tra mạng, hoặc chọn máy chủ khác trong tab Cài đặt.', '', '');
  put($('notices'), n);
  const T = S.ht.reduce((x, y) => x + y, 0), pct = T ? Math.round(S.hb.reduce((x, y) => x + y, 0) / T * 100) : 0;
  put($('webcard'), `<div class="stats"><button data-act="gochart"><b>${pct}%</b><small>bị chặn</small></button><div><b>${short(T)}</b><small>truy vấn</small></div>${S.ms ? `<button data-act="godns"><b>${S.ms} ms</b><small>tra DNS</small></button>` : `<button data-act="gofilters"><b>${short(S.rules)}</b><small>tên miền</small></button>`}</div>
  <div class="bento">${tile('browser', '', IC.web, '', 'Duyệt web không quảng cáo', S.webTotal ? 'Đã chặn ' + num(S.webTotal) + ' lượt trong trang' : 'YouTube bản web, báo, phim, truyện')}${S.on ? tile('fix', '', IC.fix, '', 'Ứng dụng nào đang lỗi?', 'Tìm tên miền vừa bị chặn nhầm') : ''}</div>`);
  chart();
  const top = S.top || [], max = top.length ? top[0].n : 1;
  put($('topbox'), top.length ? '<h2>Bị chặn nhiều nhất hôm nay</h2><div class="card" style="padding:8px 0">' + top.map(x =>
    `<button class="rank" style="--w:${(x.n / max).toFixed(3)}" data-act="domain" data-d="${esc(x.d)}"><span>${esc(x.d)}</span><b>${num(x.n)}</b></button>`).join('') + '</div>' : '');
}
const notice = (t, open, label) => `<div class="notice">${WARN}<div><p>${t}</p>${open ? `<button data-act="open" data-w="${open}">${label}</button>` : ''}</div></div>`;

function chart() {
  const day = range === 'day';
  const data = day ? S.ht.map((t, i) => ({ t, b: S.hb[i], n: i + ' đến ' + (i + 1) + ' giờ' }))
    : S.week.map(w => { const [, m, d] = w.d.split('-'); return { t: w.t, b: w.b, n: 'Ngày ' + +d + '/' + +m, s: +d + '/' + +m }; });
  const T = data.reduce((s, x) => s + x.t, 0), B = data.reduce((s, x) => s + x.b, 0), max = Math.max(1, ...data.map(x => x.t));
  const title = !T ? 'Biểu đồ sẽ hiện khi có lưu lượng' : B ? Math.round(B / T * 100) + '% truy vấn là quảng cáo hoặc theo dõi' : 'Chưa gặp quảng cáo nào';
  const s = picked >= 0 ? data[picked] : null;
  const H = 110;
  put($('chart'), `<div class="cardtop"><p>${title}</p>${seg('range', 'range', [['day', 'Hôm nay'], ['week', '7 ngày']], range, k => `data-r="${k}"`)}</div>` + (!T ? '' : `<div class="bars ${day ? '' : 'wk'}">` + data.map((x, i) => {
    let hb = Math.round(x.b / max * H), ha = Math.round((x.t - x.b) / max * H);
    if (x.b && hb < 3) hb = 3; if (x.t - x.b && ha < 3) ha = 3;
    if (ha && hb) ha = Math.max(2, Math.min(ha, H - hb - 2));
    return `<button data-act="bar" data-i="${i}" class="${i === picked ? 'sel' : ''}" aria-label="${x.n}: ${num(x.b)} bị chặn, ${num(x.t - x.b)} cho qua"><i style="height:${ha}px"></i><i class="${ha ? '' : 'solo'}" style="height:${hb}px"></i></button>`;
  }).join('') + `</div><div class="axis ${day ? '' : 'wk'}">` + (day ? ['0h', '6h', '12h', '18h', '24h'] : data.map(x => x.s)).map(x => `<span>${x}</span>`).join('') + `</div>
  <div class="key">` + (s ? `<span class="b">${num(s.b)} bị chặn</span><span>${num(s.t - s.b)} cho qua</span><div>${s.n}</div>` : `<span class="b">${num(B)} bị chặn</span><span>${num(T - B)} cho qua</span>`) + '</div>'));
}

/* ---------- nhật ký ---------- */
let L = [], logv = -1, lf = 'all';
const WHY = { 0: 'Cho qua', 1: 'Bạn cho phép', 2: 'Bạn chặn', 3: 'Bộ lọc', 4: 'Ứng dụng bị chặn', 5: 'Nguỵ trang', 6: 'Tìm kiếm an toàn', 7: 'Cho qua khi tạm dừng', 8: 'Đường vòng DNS', 9: 'Máy chủ quảng cáo', 10: 'Trang giả mạo' };
const isB = c => (c >= 2 && c <= 5) || c > 7;
const why = r => r.f ? 'Máy chủ DNS không trả lời' : r.c === 3 ? 'Bộ lọc ' + r.s : r.c === 4 ? 'Đang chặn ' + r.s : r.c === 5 ? 'Nguỵ trang cho ' + r.s : r.c === 10 ? 'Giả mạo ' + r.s : WHY[r.c];
const low = s => s.charAt(0).toLowerCase() + s.slice(1);
function logTab() {
  put($('logseg'), seg('log', 'lf', [['all', 'Tất cả'], ['b', 'Bị chặn'], ['p', 'Cho qua']], lf, k => `data-f="${k}"`));
  const q = $('q').value.trim().toLowerCase();
  const rows = L.map((r, i) => [r, i]).filter(([r]) => (lf === 'all' || (lf === 'b') === isB(r.c)) && (!q || r.n.includes(q) || (r.al || '').toLowerCase().includes(q)));
  if (!rows.length) {
    const m = q ? ['Không thấy kết quả', 'Nhật ký giữ 400 lượt gần nhất kể từ khi bật.'] : L.length ? ['Không có mục nào ở đây', 'Chọn Tất cả để xem đủ nhật ký.']
      : S && S.on ? ['Chưa có truy vấn nào', 'Mở một trang web hoặc ứng dụng, tên miền sẽ hiện ở đây.'] : ['Nhật ký đang trống', 'Bật chặn quảng cáo ở tab Chặn để bắt đầu ghi.'];
    put($('loglist'), `<div class="empty"><b>${m[0]}</b>${m[1]}</div>`); return;
  }
  const cell = r => `<button class="row ic" data-act="logrow" data-t="${r.t}" data-n="${esc(r.n)}"><span class="mark ${isB(r.c) ? 'b' : r.c === 1 ? 'a' : ''}">${isB(r.c) ? STOP : TICK}</span><span class="t"><b>${esc(r.n)}</b><small>${esc((r.al ? r.al + ' · ' : isB(r.c) ? why(r) + ' · ' : '') + clock(r.t, 1))}${r.k > 1 ? ' · ' + r.k + ' lần' : ''}</small></span><span class="v ${isB(r.c) ? 'no' : 'yes'}">${isB(r.c) ? 'Chặn' : 'Qua'}</span></button>`;
  const by = []; rows.slice(0, 200).forEach(([r]) => { const h = new Date(r.t).getHours(), g = by[by.length - 1]; if (g && g.h === h) g.l.push(r); else by.push({ h, l: [r] }); });
  put($('loglist'), by.map(g => `<h2 class="hour"><span>${g.h} giờ</span><span>${g.l.filter(r => isB(r.c)).length} bị chặn</span></h2><div class="card">${g.l.map(cell).join('')}</div>`).join(''));
}
/* Thanh việc ở đáy bảng: đóng, việc chính, và một nút phụ */
const COPY = '<rect x="9" y="9" width="11" height="11" rx="2.500"/><path d="M15 9V6.500A2.500 2.500 0 0 0 12.500 4h-6A2.500 2.500 0 0 0 4 6.500v6A2.500 2.500 0 0 0 6.500 15H9"/>';
const sheetBar = (btn, extra) => `<div class="acts2"><div class="pill"><button data-act="closesheet" aria-label="Đóng">${X}</button>${btn}</div>${extra || ''}</div>`;
function domainSheet(d, r) {
  const b = r ? isB(r.c) : true, line = (ic, t, s) => `<div class="row ic">${I(ic)}<span class="t"><b>${t}</b><small>${s}</small></span></div>`;
  const go = r && r.c === 1 ? `<button class="btn main" data-act="unrule" data-k="allow" data-d="${esc(d)}">Thôi cho phép</button>` : b ? `<button class="btn main" data-act="rule" data-k="allow" data-d="${esc(d)}">${TICK}Cho phép</button>` : `<button class="btn bad" data-act="rule" data-k="deny" data-d="${esc(d)}">${STOP}Chặn</button>`;
  sheet(`<h3>${esc(d)}</h3>` + (r ? `<p>${b ? 'Đã chặn' : 'Đã cho qua'} lúc ${clock(r.t, 1)}</p><div class="card">${r.al ? line(IC.app, esc(r.al), 'Ứng dụng gọi tới') : ''}${line(IC.filter, esc(why(r)), b ? 'Lý do bị chặn' : 'Kết quả')}${line(IC.clock, (r.k > 1 ? r.k + ' lần' : 'Một lần') + (r.ms ? ', trả lời sau ' + r.ms + ' ms' : ''), 'Loại truy vấn ' + esc(r.q))}</div>` : '<p>Đang bị chặn. Nếu một trang hoặc ứng dụng chạy sai vì tên miền này, hãy cho phép nó.</p>')
    + sheetBar(go, `<button class="round" data-act="copy" data-d="${esc(d)}" aria-label="Sao chép tên miền"><svg viewBox="0 0 24 24">${COPY}</svg></button>`));
}

/* ---------- bộ lọc ---------- */
let F = [], R = { allow: [], deny: [] }, V = [], verdict = '';
const when = t => { if (!t) return ''; const m = Math.round((Date.now() - t) / 60000); return m < 1 ? 'vừa cập nhật' : m < 60 ? 'cập nhật ' + m + ' phút trước' : m < 1440 ? 'cập nhật ' + Math.round(m / 60) + ' giờ trước' : 'cập nhật ' + Math.round(m / 1440) + ' ngày trước'; };
const swrow = (act, id, on, name, sub, extra) => `<button class="row" role="switch" aria-checked="${!!on}" data-act="${act}" data-id="${esc(id)}"><span class="t"><b>${name}</b>${sub ? `<small>${sub}</small>` : ''}${extra || ''}</span><span class="sw"></span></button>`;
/* Hàng vừa mở trang con khi chạm chữ, vừa bật tắt khi chạm công tắc */
const swrow2 = (act, id, on, icon, name, sub, page) => `<div class="row ic">${I(icon)}<button class="t" data-act="openset" data-k="${page}"><b>${name}</b><small>${sub}</small></button><button role="switch" aria-checked="${!!on}" aria-label="${name}" data-act="${act}" data-id="${id}"><span class="sw" style="display:block"></span></button></div>`;
const listrow = f => {
  const st = f.busy ? 'Đang tải' : f.err ? '' : f.on ? [f.n ? num(f.n) + (f.group === 'web' ? ' luật' : ' tên miền') : '', when(f.t)].filter(Boolean).join(', ') : '';
  const extra = (st ? `<small>${st}</small>` : '') + (f.err && f.on && !f.busy ? `<small class="err">${esc(f.err)}</small>` : '');
  const act = f.group === 'custom' ? 'custom' : 'list';
  return act === 'custom' ? `<div class="row"><button class="t" data-act="custom" data-id="${esc(f.id)}"><b>${esc(f.name)}</b><small>${esc(f.desc)}</small>${extra}</button><button role="switch" aria-checked="${f.on}" aria-label="${esc(f.name)}" data-act="list" data-id="${esc(f.id)}"><span class="sw" style="display:block"></span></button></div>`
    : swrow('list', f.id, f.on, esc(f.name), esc(f.desc), extra);
};
const gOn = k => F.filter(f => f.group === k && f.on).length, gAll = k => F.filter(f => f.group === k).length;
const gErr = k => F.some(f => f.group === k && f.on && f.err && !f.busy);
const gSub = k => gErr(k) ? '<em>Có danh sách chưa tải được</em>' : 'Đang bật ' + gOn(k) + '/' + gAll(k);
const gCard = k => `<div class="card">${F.filter(f => f.group === k).map(listrow).join('')}</div>`;
const svcSub = () => { const son = V.filter(v => v.mode).map(v => v.name + (v.mode === 1 ? ' theo giờ' : '')); return son.length ? esc(son.join(', ')) : 'TikTok, YouTube, Facebook và các trang khác'; };
/* Mỗi ô trên lưới mở một trang; trang đang mở tự vẽ lại khi dữ liệu đổi. */
const PAGES = {
  ads: ['Quảng cáo và theo dõi', () => gCard('ads')],
  safe: ['An toàn', () => gCard('safe')],
  web: ['Trong trình duyệt Lặng', () => gCard('web') + `<div class="card"><button class="row" data-act="hidden"><span class="t"><b>Phần tử và trang bạn đã chọn</b><small>Phần đã ẩn, trang đã tắt chặn</small></span>${GO}</button></div>`],
  family: ['Gia đình', () => `<div class="card"><button class="row" data-act="services"><span class="t"><b>Chặn ứng dụng và trang</b><small>${svcSub()}</small></span>${GO}</button></div>` + gCard('family')],
  rules: ['Luật của bạn', () => `<div class="bento">${tile('rulepage', 'data-k="allow"', IC.safe, '', 'Luôn cho phép', 'tên miền', num(R.allow.length))}${tile('rulepage', 'data-k="deny"', IC.ads, 'n', 'Luôn chặn', 'tên miền', num(R.deny.length))}</div><h2>Danh sách của bạn</h2><div class="card">${F.filter(f => f.group === 'custom').map(listrow).join('')}<button class="row" data-act="addlist"><span class="t"><b>Thêm danh sách từ đường dẫn</b></span>${GO}</button></div>`]
};
function openSet(k) { openPage(k, PAGES[k][0], PAGES[k][1]()); }
function repaint() { if (PAGES[page]) { put($('pagebody'), PAGES[page][1]()); pbar(); } }
function filterTab() {
  const busy = F.some(f => f.busy), lv = S ? S.level : 'strong';
  put($('filtercap'), `<button class="hbtn" data-act="update" ${busy ? 'disabled' : ''} aria-label="${busy ? 'Đang cập nhật bộ lọc' : 'Cập nhật bộ lọc'}">${busy ? '<span class="spin"></span>' : `<svg viewBox="0 0 24 24">${IC.up}</svg>`}</button>`);
  $('filtersub').textContent = num(S ? S.rules : 0) + ' tên miền ' + (S && S.on ? 'đang bị chặn' : 'trong bộ lọc');
  put($('filterbody'), `${seg('level', 'level', [['balanced', 'Cân bằng'], ['strong', 'Mạnh'], ['max', 'Tối đa']], lv, k => `data-k="${k}"`)}<p class="hint" style="padding:10px 14px 12px">${{ balanced: 'Nhẹ nhất, hợp với máy ít bộ nhớ hoặc khi có ứng dụng chạy sai.', strong: 'Bao phủ rộng mà vẫn an toàn cho ngân hàng, mua sắm và mạng xã hội.', max: 'Chặn gắt nhất, kèm theo dõi của hãng máy và khung làm phiền trong trang. Đôi khi phải cho phép lại vài trang.', custom: 'Bạn đang dùng bộ lọc tự chọn. Chọn một mức để đặt lại.' }[lv]}</p>
  <div class="bento">${tile('openset', 'data-k="ads"', IC.ads, 'n', 'Quảng cáo', gSub('ads'))}${tile('openset', 'data-k="safe"', IC.safe, '', 'An toàn', gSub('safe'))}${tile('openset', 'data-k="web"', IC.web, 'b', 'Trình duyệt Lặng', gSub('web'))}${tile('openset', 'data-k="family"', IC.family, 'y', 'Gia đình', gSub('family'))}
  <button class="row ic" data-act="openset" data-k="rules">${I(IC.rules)}<span class="t"><b>Luật của bạn</b><small>${R.allow.length} cho phép, ${R.deny.length} chặn${gAll('custom') ? ', ' + gAll('custom') + ' danh sách' : ''}</small></span>${GO}</button>
  <button class="row ic" data-act="score">${I(IC.score, 'b')}<span class="t"><b>Kiểm tra độ mạnh</b><small>Thử với các máy chủ quảng cáo phổ biến</small></span>${GO}</button></div>
  <h2>Kiểm tra một tên miền</h2><div class="card"><form class="inline" data-form="check"><input id="chk" placeholder="vd: quangcao.vn" autocomplete="off" autocapitalize="off" spellcheck="false" inputmode="url" aria-label="Tên miền"><button class="btn soft">Kiểm tra</button></form><div class="verdict" id="verdict" hidden></div></div>`);
  repaint();
}
async function loadFilters() { [F, R, V] = await Promise.all([ask('lists'), ask('rules'), ask('services')]); if (!document.activeElement || document.activeElement.id !== 'chk') filterTab(); }

/* ---------- cài đặt ---------- */
let C = null, ping = {};
const DNS = [['cloudflare', 'Cloudflare', 'Nhanh, chú trọng riêng tư'], ['google', 'Google', 'Phổ biến và ổn định'], ['adguard', 'AdGuard', 'Máy chủ cũng tự lọc quảng cáo'], ['quad9', 'Quad9', 'Chặn thêm trang độc hại'], ['nextdns', 'NextDNS', ''], ['custom', 'Máy chủ khác', '']];
const T = (k, n, x) => swrow('flag', k, C[k], n, x);
let U = null, upMsg = null;
const DNAME = k => (DNS.find(d => d[0] === k) || ['', '?'])[1];
Object.assign(PAGES, {
  dns: ['Máy chủ DNS', () => '<div class="card">' + DNS.map(([k, n, s]) => {
    const v = C.dnsValue[k], on = C.dns === k, sub = k === 'nextdns' ? (v ? 'Cấu hình ' + esc(v) : 'Dùng cấu hình NextDNS của bạn') : k === 'custom' ? (v ? esc(v) : 'Nhập địa chỉ HTTPS, TLS hoặc IP') : s;
    const p = ping[k], ms = p === undefined ? '' : p === 0 ? '<span class="spin"></span>' : p > 0 ? p + ' ms' : 'không nối được';
    return `<button class="row ic" role="radio" aria-checked="${on}" data-act="dns" data-k="${k}">${on ? `<span class="oi">${TICK}</span>` : I(k === 'custom' ? IC.edit : IC.web)}<span class="t"><b>${n}</b><small>${sub}</small></span><span class="v ${on ? 'yes' : ''}">${ms || (on ? 'Đang dùng' : '')}</span></button>`;
  }).join('') + `</div><div class="card">${T('dnsauto', 'Tự đổi khi chậm', C.dnsSwapAt && C.dnsauto ? 'Đã tự đổi sang ' + DNAME(C.dns) + ' lúc ' + clock(C.dnsSwapAt) : 'Chậm hoặc mất kết nối thì chuyển sang máy nhanh nhất')}</div>
  <p class="hint">Truy vấn không phải quảng cáo được mã hoá và gửi tới máy chủ này${S && S.on && S.dnsVia ? ', đang dùng ' + esc(S.dnsVia) : ''}.</p>`],
  loc: ['Lọc', () => `<div class="card"><button class="row" data-act="apps"><span class="t"><b>Ứng dụng không lọc</b><small>Dành cho ứng dụng chạy sai khi bị lọc</small></span><span class="v">${C.excluded || ''}</span>${GO}</button>${T('bypass', 'Bịt đường vòng DNS', 'Ứng dụng tự gọi DNS của Google, Cloudflare cũng phải qua bộ lọc')}${T('cname', 'Chặn tên miền nguỵ trang', 'Phát hiện trình theo dõi núp dưới tên trang bạn đang mở')}${T('safesearch', 'Tìm kiếm an toàn', 'Google, Bing và DuckDuckGo ẩn kết quả người lớn')}${T('safeyoutube', 'YouTube hạn chế', 'Ẩn video và bình luận không hợp với trẻ em')}</div>`],
  baove: ['Bảo vệ', () => `<div class="card">${T('lookalike', 'Phát hiện trang giả mạo', 'Nhận ra tên miền nhái ngân hàng, ví điện tử, cơ quan nhà nước')}${T('cleanlinks', 'Xoá mã theo dõi trong liên kết', 'Bỏ fbclid, utm và đi thẳng tới trang đích trong trình duyệt')}<button class="row" data-act="${C.pin ? 'pinoff' : 'pinset'}"><span class="t"><b>${C.pin ? 'Bỏ mã PIN' : 'Đặt mã PIN'}</b><small>${C.pin ? 'Đang khoá: tắt chặn hay đổi bộ lọc phải nhập mã' : 'Ngăn người khác tắt chặn hoặc đổi bộ lọc'}</small></span>${GO}</button>${C.pin ? `<button class="row" data-act="pinset"><span class="t"><b>Đổi mã PIN</b></span>${GO}</button>` : ''}</div>`],
  nen: ['Chạy nền', () => `<div class="card">${T('autostart', 'Bật cùng máy', 'Tự chặn lại sau khi khởi động điện thoại')}${T('autoupdate', 'Tự cập nhật bộ lọc', 'Mỗi ngày một lần')}<button class="row" data-act="${C.battery ? 'none' : 'open'}" data-w="battery"><span class="t"><b>Không giới hạn pin</b><small>${C.battery ? 'Đã cho phép, máy sẽ không tự tắt Lặng' : 'Cho phép để máy không tự tắt Lặng'}</small></span>${C.battery ? '<span class="v">Đã bật</span>' : GO}</button><button class="row" data-act="open" data-w="app"><span class="t"><b>Quyền tự khởi chạy</b><small>ColorOS cần bật thêm mục này để Lặng tự chạy lại</small></span>${GO}</button></div>`],
  dulieu: ['Dữ liệu', () => `<div class="card"><div class="row"><span class="t"><b>Tổng đã chặn</b><small>Từ ${S ? new Date(S.since).toLocaleDateString('vi-VN') : ''}</small></span><span class="v">${num(S && S.allBlocked)}</span></div><button class="row" data-act="clear"><span class="t"><b style="color:var(--noise)">Xoá thống kê và nhật ký</b></span></button></div>`],
  trogiup: ['Trợ giúp', () => `<div class="card"><button class="row" data-act="diag"><span class="t"><b>Thông tin chẩn đoán</b><small>Sao chép để gửi khi app chạy sai</small></span>${GO}</button></div>
  <h2>Giới hạn cần biết</h2><div class="card pad" style="font-size:15px;color:var(--sub)">Ở các ứng dụng khác, Lặng chặn theo tên miền. Quảng cáo phát từ cùng máy chủ với nội dung, như trong ứng dụng YouTube hay bài được tài trợ trên Facebook, vẫn hiện. Muốn xem YouTube không quảng cáo, hãy mở bằng Duyệt web ở tab Chặn. Nhật ký chỉ nằm trong bộ nhớ máy và mất khi app đóng.</div><p class="hint">Bộ lọc từ hostsVN, StevenBlack, AdGuard, ABPVN, HaGeZi, uBlock Origin và Phishing Army.</p>`],
  capnhat: ['Tự cập nhật', () => !U ? '' : `<div class="card up"><div class="upver">${I(IC.up, U.can ? '' : 'n')}<div><b>Lặng ${esc(U.ver)}</b><small id="upst">${esc(upMsg ? upMsg.t : U.status)}</small></div></div>${upMsg && upMsg.st === 3 ? `<div class="meter"><i style="width:${upMsg.p}%"></i></div>` : ''}${U.can ? `<button class="btn main" data-act="upnow" ${upMsg && [1, 3, 4, 5].includes(upMsg.st) ? 'disabled' : ''}>Cập nhật ngay</button>` : '<button class="btn main" data-act="upperm">Cho phép cài bản mới</button>'}</div>
    <div class="card">${swrow('upset', 'on', U.on, 'Tự cập nhật trong nền', 'Tự tải và tự cài lúc bạn không dùng máy. Cài đặt, luật và thống kê giữ nguyên.')}</div>${U.can ? '' : '<p class="hint">Android cần bạn bật “Cho phép cài ứng dụng từ nguồn này” một lần. Sau đó Lặng tự lên bản mới, không hỏi lại.</p>'}${U.notes ? `<h2>Có gì mới</h2><div class="card pad" style="white-space:pre-line">${esc(U.notes)}</div>` : ''}`]
});
function setTab() {
  if (!C) return;
  const nOn = ['bypass', 'cname', 'safesearch', 'safeyoutube'].filter(k => C[k]).length;
  put($('setbody'), `<div class="bento">${U && U.can ? swrow2('upset', 'on', U.on, IC.up, 'Tự cập nhật', esc(U.status), 'capnhat') : tile('openset', 'data-k="capnhat"', IC.up, 'n', 'Tự cập nhật', U ? esc(U.status) : '')}</div>
  <div class="bento">${tile('openset', 'data-k="dns"', IC.dns, '', 'Máy chủ DNS', DNAME(C.dns) + (S && S.on && S.dnsVia ? ', ' + esc(S.dnsVia) : ''))}${tile('openset', 'data-k="loc"', IC.filter, '', 'Lọc', nOn + '/4 mục đang bật' + (C.excluded ? ', ' + C.excluded + ' ứng dụng không lọc' : ''))}
  ${tile('openset', 'data-k="baove"', IC.safe, '', 'Bảo vệ', C.pin ? 'Đang khoá bằng mã PIN' : 'Trang giả mạo, mã PIN')}${tile('openset', 'data-k="nen"', IC.run, '', 'Chạy nền', C.battery ? 'Đã sẵn sàng' : 'Nên bật không giới hạn pin')}
  ${tile('openset', 'data-k="dulieu"', IC.data, '', 'Dữ liệu', 'Đã chặn ' + num(S && S.allBlocked) + ' lượt từ trước tới nay')}${tile('openset', 'data-k="trogiup"', IC.help, '', 'Trợ giúp', 'Chẩn đoán, giới hạn')}</div>
  <h2>Nền</h2>${seg('theme', 'theme', [['auto', 'Theo máy'], ['light', 'Sáng'], ['dark', 'Tối']], C.theme, k => `data-k="${k}"`)}`);
  repaint();
}
window.__upd = (st, p, t) => { upMsg = { st, p, t }; if (page === 'capnhat') repaint(); if (st === 2 || st === 6 || st === 7) loadUpd().then(() => { setTimeout(() => { upMsg = null; loadUpd(); }, 6000); }); };
async function loadUpd() { U = await ask('upd'); if (tab === 'settings') setTab(); return U; }
async function loadSettings() { [C, U] = await Promise.all([ask('settings'), ask('upd')]); setTab(); }
async function pingAll() {
  const keys = DNS.map(d => d[0]).filter(k => (k !== 'nextdns' && k !== 'custom') || C.dnsValue[k]);
  keys.forEach(k => ping[k] = 0); setTab();
  for (const k of keys) { const r = await ask('dnsTest', { kind: k }); ping[k] = r && r.ms ? r.ms : -1; setTab(); }
}

/* ---------- trang con ---------- */
let page = null, parent = null, sheetOn = false;
const PBAR = { dns: ['ping', 'Đo tốc độ', () => Object.values(ping).includes(0)], score: ['score', 'Kiểm tra lại'] };
function pbar() { const b = PBAR[page], e = $('pbar'); e.hidden = !b; if (b) put(e, `<button data-act="back" aria-label="Quay lại"><svg viewBox="0 0 24 24"><path d="m15 5-7 7 7 7"/></svg></button><button class="btn" data-act="${b[0]}" ${b[2] && b[2]() ? 'disabled' : ''}><svg viewBox="0 0 24 24">${IC.score}</svg>${b[1]}</button>`); }
function openPage(name, title, html, up) { page = name; setTimeout(pbar); parent = up || null; $('pagetitle').textContent = title; $('pagebody').__h = null; put($('pagebody'), html); $('page').scrollTop = 0; $('page').classList.add('on'); }
function closePage() { if (page === 'apps') ask('applyExcluded').then(loadSettings); if (parent) { const k = parent; openSet(k); refresh(); return; } page = null; $('page').classList.remove('on'); ring.wake(); refresh(); }
function sheet(html) { sheetOn = true; $('sheet').__h = null; put($('sheet'), html); $('sheet').classList.add('on'); $('scrim').classList.add('on'); }
function closeSheet() { sheetOn = false; if (document.activeElement) document.activeElement.blur(); $('sheet').classList.remove('on'); $('scrim').classList.remove('on'); ring.wake(); }
window.__back = () => { if (pinDone) { pinEnd(false); return true; } if (sheetOn) { closeSheet(); return true; } if (page) { closePage(); return true; } if (tab !== 'home') { go('home'); return true; } return false; };

function rulePage(k) {
  const a = R[k];
  const html = `<div class="card"><form class="inline" data-form="rule" data-k="${k}"><input id="ruleinput" placeholder="vd: ${k === 'allow' ? 'tenmien.vn' : 'quangcao.vn'}" autocomplete="off" autocapitalize="off" spellcheck="false" inputmode="url" aria-label="Tên miền"><button class="btn main">Thêm</button></form></div><p class="msg" id="rulemsg"></p>`
    + (a.length ? '<div class="card">' + a.map(d => `<div class="row"><span class="t"><b>${esc(d)}</b></span><button class="x" data-act="delrule" data-k="${k}" data-d="${esc(d)}" aria-label="Xoá ${esc(d)}">${X}</button></div>`).join('') + '</div>'
      : `<div class="empty">${k === 'allow' ? 'Thêm tên miền ở đây khi một trang hoặc ứng dụng chạy sai vì bị chặn nhầm.' : 'Thêm tên miền bạn muốn chặn, các tên miền con cũng bị chặn theo.'}</div>`);
  openPage('rule', k === 'allow' ? 'Luôn cho phép' : 'Luôn chặn', html, 'rules');
}
let Q = { from: 1260, to: 360, days: 127, now: false };
const hm = m => two(Math.floor(m / 60)) + ':' + two(m % 60);
const servicesHtml = () => '<div class="card">' + V.map(v => `<div class="row svc"><span class="t"><b>${esc(v.name)}</b></span>${seg('s' + v.id, 'service', [[0, 'Tắt'], [1, 'Theo giờ'], [2, 'Luôn chặn']], v.mode, k => `data-id="${esc(v.id)}" data-m="${k}"`)}</div>`).join('') + `</div>
  <h2>Khung giờ chặn</h2><div class="card"><div class="times"><label><span>Từ</span><input type="time" id="tf" value="${hm(Q.from)}"></label><label><span>Đến</span><input type="time" id="tt" value="${hm(Q.to)}"></label></div><div class="days">${['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'].map((d, i) => `<button data-act="day" data-i="${i}" aria-pressed="${!!(Q.days >> i & 1)}">${d}</button>`).join('')}</div></div>
  <p class="hint">${Q.from > Q.to ? 'Khung giờ kéo qua nửa đêm, tính theo ngày bắt đầu. ' : Q.from === Q.to ? 'Hai giờ giống nhau nghĩa là chặn cả ngày. ' : ''}${Q.now ? 'Đang trong giờ chặn. ' : ''}Ứng dụng đang mở có thể cần đóng hẳn rồi mở lại mới thấy tác dụng. ${C && C.pin ? '' : 'Muốn trẻ không tự tắt được, hãy đặt mã PIN trong Cài đặt.'}</p>`;
const saveTimes = async () => { put($('pagebody'), servicesHtml()); Q = await ask('schedule', { from: Q.from, to: Q.to, days: Q.days }); if (page === 'services') put($('pagebody'), servicesHtml()); };
const LISTED = c => c === 3 || c === 5 || c === 9;

let apps = [], io;
async function appsPage() {
  openPage('apps', 'Ứng dụng không lọc', '<div class="empty"><span class="spin" style="display:inline-block"></span></div>', 'loc');
  apps = await ask('apps');
  if (page !== 'apps') return;
  put($('pagebody'), `<label class="search" style="margin-bottom:12px"><svg viewBox="0 0 24 24"><circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/></svg><input id="appq" type="search" placeholder="Tìm ứng dụng" autocomplete="off"></label><div id="applist"></div>`);
  appList();
}
function appList() {
  const q = ($('appq').value || '').trim().toLowerCase();
  const l = apps.filter(a => !q || a.name.toLowerCase().includes(q)).sort((a, b) => b.was - a.was || 0);
  $('applist').innerHTML = l.length ? '<div class="card">' + l.map(a => `<button class="row ic" role="switch" aria-checked="${a.off}" data-act="app" data-p="${esc(a.pkg)}"><span class="mark" data-icon="${esc(a.pkg)}" style="background:none;border-radius:8px"></span><span class="t"><b>${esc(a.name)}</b></span><span class="sw"></span></button>`).join('') + '</div>' : '<div class="empty"><b>Không thấy ứng dụng</b>Thử tên ngắn hơn.</div>';
  if (io) io.disconnect();
  io = new IntersectionObserver(es => es.forEach(async e => {
    if (!e.isIntersecting) return; io.unobserve(e.target);
    const a = apps.find(x => x.pkg === e.target.dataset.icon); if (!a) return;
    if (a.icon === undefined) a.icon = await ask('icon', { pkg: a.pkg });
    if (a.icon) { const i = new Image(30, 30); i.alt = ''; i.src = a.icon; e.target.replaceChildren(i); }
  }), { rootMargin: '200px' });
  document.querySelectorAll('[data-icon]').forEach(x => io.observe(x));
}

/* ---------- thao tác ---------- */
const A = {
  async toggle() {
    tick();
    if (S.starting) return;
    const on = !S.on;
    await ask('toggle', { on });
    if (!on) { S.on = false; S.paused = 0; home(); }
    setTimeout(poll, 250); setTimeout(poll, 700);
  },
  openset(d) { tick(); openSet(d.k); }, gofilters() { pick('filters'); }, async godns() { tick(); await loadSettings(); openSet('dns'); }, gochart() { $('chart').scrollIntoView({ behavior: 'smooth', block: 'center' }); },
  async upset() { tick(); U.on = !U.on; repaint(); await ask('updSet', { on: U.on }); loadUpd(); },
  async upnow() { tick(); upMsg = { st: 1, p: 0, t: 'Đang kiểm tra…' }; repaint(); await ask('updNow'); },
  async upperm() { tick(); closeSheet(); await ask('updPerm'); },
  async uplater() { closeSheet(); await ask('updAsked'); },
  async pause(d) { tick(); closeSheet(); await ask('pause', { min: +d.m }); poll(); },
  async resume() { tick(); await ask('pause', { min: 0 }); poll(); },
  range(d) { range = d.r; picked = -1; chart(); },
  bar(d) { picked = picked === +d.i ? -1 : +d.i; chart(); },
  domain(d) { domainSheet(d.d, null); },
  lf(d) { lf = d.f; logTab(); },
  logrow(d) { const r = L.find(x => x.t === +d.t && x.n === d.n); if (r) domainSheet(r.n, r); },
  async rule(d) { tick(); const r = await ask('addRule', { kind: d.k, domain: d.d }); closeSheet(); toast(r && r.error ? r.error : d.k === 'allow' ? 'Đã cho phép ' + d.d : 'Đã chặn ' + d.d); },
  async unrule(d) {
    R = await ask('rules');
    let x = d.d; // luật có thể đặt ở miền cha
    while (!R[d.k].includes(x) && x.includes('.')) x = x.slice(x.indexOf('.') + 1);
    await ask('removeRule', { kind: d.k, domain: x }); closeSheet(); toast('Đã bỏ ' + x);
  },
  async copy(d) { await ask('copy', { text: d.d }); closeSheet(); toast('Đã sao chép'); },
  async list(d) { tick(); const f = F.find(x => x.id === d.id); f.on = !f.on; if (f.on && !f.ready) f.busy = true; filterTab(); await ask('setList', { id: d.id, on: f.on }); setTimeout(refresh, 400); },
  async update() { tick(); F.forEach(f => { if (f.on) f.busy = true; }); filterTab(); await ask('update'); setTimeout(refresh, 500); },
  custom(d) { const f = F.find(x => x.id === d.id); sheet(`<h3>${esc(f.name)}</h3><p style="overflow-wrap:anywhere">${esc(f.desc)}</p><div class="stack"><button class="btn bad" data-act="dellist" data-id="${esc(f.id)}">Xoá danh sách</button></div>`); },
  async dellist(d) { await ask('removeList', { id: d.id }); closeSheet(); loadFilters(); toast('Đã xoá danh sách'); },
  addlist() { sheet('<h3>Thêm danh sách</h3><p>Nhận định dạng hosts, danh sách tên miền hoặc cú pháp AdBlock.</p><form data-form="addlist"><label class="field"><span>Đường dẫn</span><input id="lurl" placeholder="https://" inputmode="url" autocomplete="off" autocapitalize="off" spellcheck="false"></label><label class="field"><span>Tên hiển thị, có thể để trống</span><input id="lname" autocomplete="off"></label><p class="msg" id="lmsg"></p><div class="stack" style="margin-top:8px"><button class="btn main">Thêm danh sách</button></div></form>'); },
  rulepage(d) { rulePage(d.k); },
  async delrule(d) { await ask('removeRule', { kind: d.k, domain: d.d }); R = await ask('rules'); rulePage(d.k); },
  async level(d) { tick(); S.level = d.k; filterTab(); await ask('level', { level: d.k }); setTimeout(refresh, 500); },
  browser() { tick(); ask('browser'); },
  async score() {
    openPage('score', 'Kiểm tra độ mạnh', '<div class="empty"><span class="spin" style="display:inline-block"></span></div>');
    const g = await ask('score'); if (page !== 'score') return;
    if (g.error) { put($('pagebody'), `<div class="empty">${esc(g.error)}</div>`); return; }
    const all = g.reduce((s, x) => s + x.all, 0), hit = g.reduce((s, x) => s + x.hit, 0), miss = g.flatMap(x => x.miss);
    put($('pagebody'), `<div class="score"><b>${hit}</b><span>/${all} máy chủ bị chặn</span><p>Kết quả tính từ bộ lọc đang bật trên máy này. ${hit < all * .9 ? 'Hãy cập nhật bộ lọc hoặc chọn mức chặn cao hơn.' : ''}</p></div><div class="card">` + g.map(x => `<div class="row"><span class="t"><b>${esc(x.name)}</b><div class="meter"><i style="width:${x.hit / x.all * 100}%"></i></div></span><span class="v">${x.hit}/${x.all}</span></div>`).join('') + '</div>'
      + (miss.length ? '<h2>Còn cho qua</h2><div class="card">' + miss.map(d => `<div class="row"><span class="t"><b style="font-weight:400">${esc(d)}</b></span><button class="btn bad" style="flex:none;min-height:40px;padding:0 18px" data-act="rulemiss" data-d="${esc(d)}">Chặn</button></div>`).join('') + '</div><p class="hint">Vài máy chủ ở đây còn dùng để mở liên kết tải ứng dụng hoặc hoàn tiền, nên bộ lọc không chặn sẵn.</p>' : ''));
  },
  async rulemiss(d) { tick(); await ask('addRule', { kind: 'deny', domain: d.d }); setTimeout(() => A.score(), 500); },
  async hidden() {
    const [h, s] = await Promise.all([ask('hidden'), ask('sites')]), row = (t, sub, act, k, v) => `<div class="row"><span class="t"><b>${esc(t)}</b>${sub ? `<small>${esc(sub)}</small>` : ''}</span><button class="x" data-act="${act}" data-${k}="${esc(v)}" aria-label="Bỏ ${esc(t)}">${X}</button></div>`;
    openPage('hidden', 'Đã chọn trong trang', (s.length ? '<h2 style="padding-top:0">Trang đã tắt chặn</h2><div class="card">' + s.map(x => row(x, '', 'filtersite', 's', x)).join('') + '</div>' : '') + (h.length ? '<h2>Phần đã ẩn</h2><div class="card">' + h.map(x => { const i = x.indexOf('##'); return row(x.slice(0, i), x.slice(i + 2), 'unhide', 'r', x); }).join('') + '</div>' : '') + (!s.length && !h.length ? '<div class="empty"><b>Chưa có gì ở đây</b>Trong trình duyệt, chạm vào hình khiên để tắt chặn cho một trang hoặc ẩn một phần của trang.</div>' : ''), 'web');
  },
  async unhide(d) { await ask('unhide', { rule: d.r }); A.hidden(); }, async filtersite(d) { await ask('filterSite', { site: d.s }); A.hidden(); },
  async diag() { const r = await ask('diag'); openPage('diag', 'Thông tin chẩn đoán', `<button class="btn main" style="width:100%;margin-bottom:12px" data-act="copydiag">Sao chép</button><div class="card diag" id="diagtext">${esc(r.text)}</div>`, 'trogiup'); },
  async copydiag() { await ask('copy', { text: $('diagtext').textContent }); toast('Đã sao chép'); },
  async services() { [V, Q, C] = await Promise.all([ask('services'), ask('times'), ask('settings')]); openPage('services', 'Chặn ứng dụng và trang', servicesHtml(), 'family'); },
  async service(d) { tick(); V.find(x => x.id === d.id).mode = +d.m; put($('pagebody'), servicesHtml()); await ask('setService', { id: d.id, mode: +d.m }); },
  day(d) { tick(); const n = Q.days ^ 1 << +d.i; if (!n) { toast('Chọn ít nhất một ngày'); return; } Q.days = n; saveTimes(); },
  key(d) { pinKey(d.n); }, pincancel() { pinEnd(false); },
  async pinset() { const had = C.pin; if (had && !await pinAsk('Nhập mã PIN hiện tại', 'Cần mã cũ để đổi mã mới', p => send('unlock', { pin: p }))) return; const p = await pinNew(); if (!p) return; await ask('setPin', { pin: p }); loadSettings(); toast(had ? 'Đã đổi mã PIN' : 'Đã đặt mã PIN. Quên mã thì phải gỡ app cài lại'); },
  async pinoff() { await ask('clearPin'); loadSettings(); toast('Đã bỏ mã PIN'); },
  async fix() {
    const l = await ask('fix', { min: 3 }), n = x => x.by.length, sus = x => LISTED(x.c) && n(x) <= 1;
    l.sort((a, b) => (sus(b) - sus(a)) || n(a) - n(b) || b.t - a.t);
    openPage('fix', 'Ứng dụng nào đang lỗi?', `<p class="hint" style="padding:0 6px 14px">Mở ứng dụng bị lỗi, thử lại đúng thao tác đó, rồi quay về đây và bấm Xem lại. Danh sách gồm những gì bị chặn trong 3 phút qua, nghi ngờ nhất ở trên cùng.</p><button class="btn soft" style="width:100%;margin-bottom:12px" data-act="fix">Xem lại</button>`
      + (l.length ? '<div class="card">' + l.slice(0, 60).map(x => `<div class="row"><span class="t"><b>${esc(x.d)}</b><small>${x.al ? esc(x.al) + ', ' : ''}${clock(x.t, 1)}${x.k > 1 ? ', ' + x.k + ' lần' : ''}</small><span class="tag ${sus(x) ? 'sus' : x.c === 10 ? 'bad' : ''}">${!LISTED(x.c) ? esc(why({ c: x.c, s: x.s })) : sus(x) ? 'Chỉ ' + esc(x.by[0] || x.s || 'một bộ lọc') + ' chặn, dễ là nhầm' : n(x) + ' bộ lọc cùng chặn'}</span></span>${x.c === 10 ? '' : `<button class="btn soft" style="flex:none;min-height:42px;padding:0 16px;font-size:15px" data-act="fixallow" data-d="${esc(x.d)}">Cho phép</button>`}</div>`).join('') + '</div>' : '<div class="empty"><b>Không có gì bị chặn trong 3 phút qua</b>Nếu ứng dụng vẫn lỗi thì nguyên nhân có lẽ không phải do Lặng. Thử Tạm dừng 5 phút để chắc chắn.</div>'));
  },
  async fixallow(d, el) { tick(); await ask('addRule', { kind: 'allow', domain: d.d }); el.textContent = 'Đã cho phép'; el.disabled = true; toast('Mở lại ứng dụng để thử'); },
  async flag(d) { tick(); C[d.id] = !C[d.id]; setTab(); await ask('set', { key: d.id, value: C[d.id] }); },
  async theme(d) { C.theme = d.k; setTab(); await ask('set', { key: 'theme', value: d.k }); },
  async dns(d) {
    tick();
    if (d.k === 'nextdns' || d.k === 'custom') {
      const nx = d.k === 'nextdns';
      sheet(`<h3>${nx ? 'NextDNS' : 'Máy chủ khác'}</h3><p>${nx ? 'Dán đường dẫn my.nextdns.io của bạn hoặc nhập mã 6 ký tự. Bộ lọc và nhật ký trên NextDNS sẽ chạy cùng với Lặng.' : 'Ví dụ https://tenmien/dns-query, dns.tenmien.com hoặc 8.8.8.8. Địa chỉ IP thì truy vấn không được mã hoá.'}</p><form data-form="dns" data-k="${d.k}"><label class="field"><span>${nx ? 'Mã hoặc đường dẫn' : 'Địa chỉ'}</span><input id="dnsv" value="${esc(C.dnsValue[d.k])}" autocomplete="off" autocapitalize="off" spellcheck="false" inputmode="url"></label><p class="msg" id="dnsmsg"></p><div class="stack" style="margin-top:8px"><button class="btn main">Dùng máy chủ này</button></div></form>`);
      return;
    }
    C.dns = d.k; setTab(); await ask('dns', { kind: d.k });
  },
  ping() { tick(); pingAll(); },
  apps: appsPage,
  async app(d, el) { tick(); const a = apps.find(x => x.pkg === d.p); a.off = !a.off; el.setAttribute('aria-checked', a.off); await ask('exclude', { pkg: a.pkg, on: a.off }); },
  clear() { sheet('<h3>Xoá thống kê và nhật ký?</h3><p>Các con số trở về 0. Bộ lọc và luật của bạn vẫn giữ nguyên.</p><div class="stack"><button class="btn bad" data-act="doclear">Xoá</button><button class="btn" data-act="closesheet">Giữ lại</button></div>'); },
  async doclear() { await ask('clearStats'); closeSheet(); shown = 0; await poll(); setTab(); toast('Đã xoá'); },
  open(d) { ask('open', { what: d.w }); },
  back() { closePage(); }, closesheet() { closeSheet(); }, none() {}
};
document.addEventListener('click', e => {
  const t = e.target.closest('[data-tab]'); if (t) { if (e.detail === 0 || !dock.handled(e)) pick(t.dataset.tab); return; }
  const b = e.target.closest('[data-act]'); if (b && !b.disabled) A[b.dataset.act](b.dataset, b);
});
document.addEventListener('submit', async e => {
  e.preventDefault(); const f = e.target.dataset;
  if (f.form === 'check') {
    const r = await ask('check', { domain: $('chk').value }), v = $('verdict'); v.hidden = false;
    v.innerHTML = r.error ? esc(r.error) : isB(r.code) ? `<b class="no">Bị chặn.</b> ${esc(r.domain)}: ${esc(why({ c: r.code, s: r.source }))}.` : `<b class="yes">Được cho qua.</b> ${esc(r.domain)} không nằm trong bộ lọc nào đang bật.`;
    if (!r.error && r.code === 1) v.innerHTML = `<b class="yes">Được cho qua.</b> Bạn đã cho phép ${esc(r.domain)}.`;
    $('chk').blur();
  } else if (f.form === 'rule') {
    const r = await ask('addRule', { kind: f.k, domain: $('ruleinput').value });
    if (r && r.error) { $('rulemsg').textContent = r.error; return; }
    R = await ask('rules'); rulePage(f.k);
  } else if (f.form === 'addlist') {
    const r = await ask('addList', { url: $('lurl').value, name: $('lname').value });
    if (r && r.error) { $('lmsg').textContent = r.error; return; }
    closeSheet(); loadFilters();
  } else if (f.form === 'dns') {
    const r = await ask('dns', { kind: f.k, value: $('dnsv').value });
    if (r && r.error) { $('dnsmsg').textContent = r.error; return; }
    closeSheet(); loadSettings(); toast('Đã đổi máy chủ DNS');
  }
});
document.addEventListener('change', e => { if (e.target.id !== 'tf' && e.target.id !== 'tt') return; const m = /^(\d\d):(\d\d)/.exec(e.target.value); if (!m) { put($('pagebody'), ''); saveTimes(); return; } Q[e.target.id === 'tf' ? 'from' : 'to'] = +m[1] * 60 + +m[2]; saveTimes(); });
/* Thông báo hoặc nút cài đặt nhanh mở app tới thẳng một việc */
window.__intent = w => { if (w === 'fix') A.fix(); else if (w === 'stop') { go('home'); if (S.on) A.toggle(); } else if (w === 'pause') { go('home'); A.pause({ m: 5 }); } else if (w === 'log') go('log'); };
document.addEventListener('input', e => { if (e.target.id === 'q') logTab(); if (e.target.id === 'appq') appList(); });

const TABS = ['home', 'log', 'filters', 'settings'];
const pick = t => { if (t !== tab) { tick(); go(t); } else $(t).scrollTo({ top: 0, behavior: 'smooth' }); };
/* Dock kính lỏng: giọt kính nở ra khi chạm, kéo theo ngón tay, chữ chỉ đổi màu ở phần nằm trong giọt. */
const dock = (() => {
  const el = $('dock'), drop = $('drop'), base = $('base'), lit = $('lit'), N = TABS.length, EDGE = 7, GAP = 3.5;
  const still = matchMedia('(prefers-reduced-motion:reduce)');
  const sp = (k, z) => ({ v: 0, t: 0, s: 0, k, z });
  const x = sp(620, .86), p = sp(620, 1), gx = sp(300, .62), gy = sp(300, .56), all = [x, p, gx, gy];
  const step = (a, dt) => { for (let n = Math.ceil(dt / .004), h = dt / n; n--;) { a.s += (a.k * (a.t - a.v) - 2 * a.z * Math.sqrt(a.k) * a.s) * h; a.v += a.s * h; } };
  let sq = 0, touch = false, drag = false, sx = 0, over = 0, last = 0, raf = 0, W = 0, H = 0, taken = 0;
  const cell = () => (W - 2 * EDGE) / N;
  const grow = on => { p.t = gx.t = gy.t = on && !still.matches ? 1 : 0; };
  function draw() {
    const c = cell(), P = Math.max(0, Math.min(1, p.v)), k = 1 + 13 / W * Math.max(0, gx.v);
    const w = (c + 2 * (EDGE - GAP) + 22 * gx.v) / (1 - sq), h = (H - 2 * GAP + 15 * gy.v) * (1 - sq * .5), l = EDGE + c * (x.v + .5) - w / 2, t = (H - h) / 2, r = Math.min(w, h) / 2;
    el.style.transform = P > .001 || k !== 1 ? `scale(${k.toFixed(4)})` : 'none';
    drop.style.cssText = `width:${w.toFixed(2)}px;height:${h.toFixed(2)}px;transform:translate(${l.toFixed(2)}px,${t.toFixed(2)}px);--p:${P.toFixed(3)}`;
    const path = `M${(l + r).toFixed(1)} ${t.toFixed(1)}h${(w - 2 * r).toFixed(1)}a${r.toFixed(1)} ${r.toFixed(1)} 0 0 1 0 ${(2 * r).toFixed(1)}h${(2 * r - w).toFixed(1)}a${r.toFixed(1)} ${r.toFixed(1)} 0 0 1 0 ${(-2 * r).toFixed(1)}z`;
    lit.style.clipPath = `path("${path}")`;
    base.style.clipPath = `path(evenodd,"M-20 -20H${W + 20}V${H + 20}H-20Z${path}")`;
  }
  function frame(now) {
    raf = 0;
    const dt = last ? Math.min(.034, Math.max(.001, (now - last) / 1000)) : .008; last = now;
    if (!touch && Math.abs(x.v - x.t) < .12) grow(false);
    all.forEach(a => step(a, dt));
    sq += (Math.max(-.34, Math.min(.18, x.s * .055)) - sq) * (1 - Math.exp(-dt * 22));
    if (all.every(a => Math.abs(a.v - a.t) < .001 && Math.abs(a.s) < .02) && Math.abs(sq) < .002) { all.forEach(a => { a.v = a.t; a.s = 0; }); sq = 0; last = 0; draw(); } else { draw(); kick(); }
  }
  const kick = () => { if (!raf) raf = requestAnimationFrame(frame); };
  function size() { const w = el.offsetWidth, h = el.offsetHeight; if (!w || (w === W && h === H)) return; W = w; H = h; draw(); }
  const at = e => Math.max(0, Math.min(N - 1, (e.clientX - el.getBoundingClientRect().left - EDGE) / cell() - .5));
  el.addEventListener('pointerdown', e => {
    if (!e.isPrimary || e.button) return;
    try { el.setPointerCapture(e.pointerId); } catch {}
    touch = true; drag = false; sx = e.clientX; over = Math.round(at(e)); x.t = over; grow(true); kick();
  });
  el.addEventListener('pointermove', e => {
    if (!touch) return; if (!drag && Math.abs(e.clientX - sx) > 8) drag = true;
    if (drag) { x.t = at(e); const o = Math.round(x.t); if (o !== over) { over = o; tick(); } kick(); }
  });
  el.addEventListener('pointerup', e => { if (!touch) return; touch = false; const i = Math.round(at(e)); x.t = i; taken = performance.now(); kick(); if (!drag || TABS[i] !== tab) pick(TABS[i]); });
  el.addEventListener('pointercancel', () => { touch = false; x.t = TABS.indexOf(tab); kick(); });
  addEventListener('resize', size);
  return {
    to(i) { size(); if (x.t === i && !touch && x.v === i) return; if (!W || still.matches || !last && document.hidden) { x.v = x.t = i; draw(); return; } if (x.t !== i) grow(true); x.t = i; kick(); },
    handled: () => performance.now() - taken < 400, size
  };
})();

function go(t) {
  tab = t;
  const names = TABS;
  names.forEach((n, i) => { $(n).classList.toggle('on', n === t); if (n === t) dock.to(i); });
  document.querySelectorAll('[data-tab]').forEach(b => b.setAttribute('aria-selected', b.dataset.tab === t));
  if (t === 'home') { home(); ring.wake(); }
  if (t === 'log') { logv = -1; logTab(); }
  if (t === 'settings') setTab();
  refresh();
}
function refresh() { if (tab === 'filters') loadFilters(); if (tab === 'settings') loadSettings(); poll(); }

let polling = false;
async function poll() {
  if (polling) return; polling = true;
  try {
    const n = await ask('state'), old = S; S = n;
    if (old && S.on && !isPaused() && S.blocked > old.blocked && tab === 'home') ring.hit(S.blocked - old.blocked);
    if (tab === 'home') home();
    if (tab === 'log' && S.logv !== logv) { logv = S.logv; L = await ask('log'); logTab(); }
    if (tab === 'filters' && (S.updating || F.some(f => f.busy) || !old || old.rules !== S.rules)) loadFilters();
    if (tab === 'settings' && (!old || old.dnsVia !== S.dnsVia)) setTab();
  } finally { polling = false; }
}
setInterval(() => { if (visible && !document.hidden) poll(); }, 1000);

const B0 = JSON.parse(Native.boot());
__insets(B0.top, B0.bottom);
S = B0.state;
ring.jump(S.on && !isPaused());
__theme(B0.dark);
go('home');
if (B0.ask) __intent(B0.ask);
loadUpd().then(u => { if (u && u.ask && !B0.ask) sheet(`<h3>Để Lặng tự lên bản mới</h3><p>Chỉ cần làm một lần. Sau đó ứng dụng tự tải và tự cài.</p><div class="card steps"><div><i>1</i>Chạm Mở cài đặt</div><div><i>2</i>Bật “Cho phép từ nguồn này”</div></div>` + sheetBar('<button class="btn main" data-act="upperm">Mở cài đặt</button>')); });

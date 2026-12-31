'use strict';
const $ = i => document.getElementById(i);
const esc = s => String(s == null ? '' : s).replace(/[&<>"'`]/g, c => '&#' + c.charCodeAt(0) + ';');
const num = n => Number(n || 0).toLocaleString('vi-VN');
const run = (c, a) => Native.run(c, a === undefined ? '' : String(a));
const put = (e, h) => { if (e.__h !== h) { e.__h = h; e.innerHTML = h; } };
const I = d => `<svg viewBox="0 0 24 24">${d}</svg>`;
const RELOAD = I('<path d="M19 12a7 7 0 1 1-2.100-5L19 9M19 4.500V9h-4.500"/>'), STOP = I('<path d="M6 6l12 12M18 6 6 18"/>'), X = STOP;
const CLOCK = I('<circle cx="12" cy="12" r="8"/><path d="M12 7.500V12l3 2"/>'), STAR = I('<path d="m12 4 2.400 5 5.500.700-4 3.800 1 5.500-4.900-2.700L7.100 19l1-5.500-4-3.800 5.500-.700z"/>'), FIND = I('<circle cx="11" cy="11" r="6.500"/><path d="m20 20-4.300-4.300"/>');
const SITES = [['YouTube', 'https://m.youtube.com/'], ['Google', 'https://www.google.com/'], ['VnExpress', 'https://vnexpress.net/'], ['Zing MP3', 'https://zingmp3.vn/'], ['Tuổi Trẻ', 'https://tuoitre.vn/'], ['Facebook', 'https://m.facebook.com/'], ['Shopee', 'https://shopee.vn/'], ['24h', 'https://www.24h.com.vn/']];
let S = null, mode = '', isHome = false, noteT = 0;

window.__insets = (t, b) => { const s = document.documentElement.style; s.setProperty('--top', Math.round(t) + 'px'); s.setProperty('--bot', Math.round(b) + 'px'); };
window.__theme = d => { document.documentElement.dataset.dark = d ? 1 : 0; };
/* Khi không có bảng nào mở, thanh chỉ cao bằng một dòng để trang web nhận mọi cú chạm */
function size() { run('size', mode || isHome ? -1 : noteT ? 126 : 58); }
window.__home = v => { if (v === isHome) return; isHome = v; $('home').hidden = !v; if (v) home(); size(); };
window.__state = s => { S = s; draw(); };
window.__note = (text, act) => {
  clearTimeout(noteT); const n = $('note');
  put(n, `<span>${esc(text)}</span>` + (act ? '<button data-act="accept">Mở</button>' : '')); n.__h = null;
  noteT = setTimeout(() => endNote(true), act ? 6000 : 2600); size(); requestAnimationFrame(() => n.classList.add('on'));
};
function endNote(drop) { clearTimeout(noteT); noteT = 0; $('note').classList.remove('on'); if (drop) run('refuse'); setTimeout(() => { if (!noteT) size(); }, 260); }
window.__link = (url, title, src) => {
  if (!url && !src) return;
  const r = (a, v, t) => `<button class="row" data-act="${a}" data-v="${esc(v)}"><span class="t"><b>${t}</b></span></button>`;
  sheet(`<h3>${esc(title || (url || src).slice(0, 90))}</h3><p>${esc((url || src).slice(0, 140))}</p>` + (url ? r('newlink', url, 'Mở trong tab mới') + r('copyv', url, 'Sao chép liên kết') + r('sharev', url, 'Chia sẻ liên kết') : '') + (src && src.startsWith('http') ? r('savev', src, 'Tải ảnh') : ''));
};
window.__back = () => { if (mode === 'edit') { A.endedit(); return true; } if (mode) { closeSheet(); return true; } return false; };

function draw() {
  if (!S) return;
  const h = $('host'), e = !S.url;
  h.textContent = e ? 'Tìm hoặc nhập địa chỉ' : S.host.replace(/^www\./, ''); h.classList.toggle('empty', e);
  $('shield').classList.toggle('off', S.off); $('shield').setAttribute('aria-label', S.off ? 'Đang tắt chặn ở trang này' : S.blocked + ' lượt bị chặn');
  $('n').textContent = S.off ? 'Tắt' : S.blocked ? num(S.blocked) : '';
  const busy = !e && S.progress < 100; put($('re'), e ? '' : busy ? STOP : RELOAD); $('re').dataset.act = busy ? 'stop' : 'reload'; $('re').hidden = e;
  $('prog').style.width = busy ? Math.max(6, S.progress) + '%' : '100%'; $('prog').style.opacity = busy ? 1 : 0;
  $('tc').textContent = S.tabs.length;
  if (isHome) home();
  if (mode === 'shield') shield(); if (mode === 'tabs') tabs();
}
const letter = s => esc((s || '?').trim().charAt(0).toUpperCase());
function home() {
  if (!S) return;
  const m = S.marks.slice(0, 8), r = S.recent.slice(0, 5);
  put($('home'), `<h1>Duyệt web</h1><p>${!S.rules ? 'Đang nạp bộ lọc trang.' : S.updating ? 'Đang tải thêm bộ lọc trang.' : S.webTotal ? 'Đã chặn ' + num(S.webTotal) + ' quảng cáo và trình theo dõi trong trang.' : 'Quảng cáo, cửa sổ bật lên và trình theo dõi trong trang đều bị chặn.'}</p>
  <div class="grid">${SITES.map(x => `<button data-act="go" data-v="${x[1]}"><b>${letter(x[0])}</b><span>${x[0]}</span></button>`).join('')}</div>`
    + (m.length ? '<h2>Dấu trang</h2><div class="card">' + m.map(x => `<div class="row"><button class="t" data-act="go" data-v="${esc(x.u)}"><b>${esc(x.t)}</b><small>${esc(x.u.replace(/^https?:\/\//, ''))}</small></button><button class="x" data-act="unmark" data-v="${esc(x.u)}" aria-label="Xoá dấu trang">${X}</button></div>`).join('') + '</div>' : '')
    + (r.length ? '<h2>Mở gần đây</h2><div class="card">' + r.map(x => `<button class="row" data-act="go" data-v="${esc(x.u)}"><span class="t"><b>${esc(x.t || x.u)}</b><small>${esc(x.u.replace(/^https?:\/\//, ''))}</small></span></button>`).join('') + '</div>' : ''));
}
function sheet(h, m) { mode = m || 'sheet'; const s = $('sheet'); put(s, h); s.scrollTop = 0; size(); requestAnimationFrame(() => { s.classList.add('on'); $('scrim').classList.add('on'); }); }
function closeSheet() { $('sheet').classList.remove('on'); $('scrim').classList.remove('on'); mode = ''; setTimeout(() => { if (!mode) size(); }, 330); }
function shield() {
  if (!S.url) return closeSheet();
  sheet(`<h3>${esc(S.host.replace(/^www\./, ''))}</h3><div class="big"><b>${num(S.blocked)}</b><span>lượt bị chặn ở trang này</span></div>
  <button class="row" role="switch" aria-checked="${!S.off}" data-act="site"><span class="t"><b>Chặn trên trang này</b><small>${S.off ? 'Đang tắt, quảng cáo sẽ hiện' : 'Tắt nếu trang chạy sai'}</small></span><span class="sw"></span></button>
  <button class="row" data-act="pick"><span class="t"><b>Ẩn một phần của trang</b><small>Chạm vào quảng cáo còn sót để ẩn vĩnh viễn</small></span></button>`
    + S.hosts.map(x => `<div class="row"><span class="t"><b style="font-weight:400">${esc(x.h)}</b></span><span class="v">${num(x.n)}</span></div>`).join(''), 'shield');
}
function tabs() {
  sheet(`<h3>${S.tabs.length} tab</h3>` + S.tabs.map(t => `<div class="row"><button class="t" data-act="select" data-v="${t.id}"><b${t.cur ? ' style="color:var(--calm)"' : ''}>${esc(t.title || (t.host ? t.host : 'Tab mới'))}</b><small>${t.host ? esc(t.host) + (t.n ? ', chặn ' + num(t.n) : '') : 'Trang bắt đầu'}</small></button><button class="x" data-act="close" data-v="${t.id}" aria-label="Đóng tab">${X}</button></div>`).join('') + '<button class="btn" data-act="new">Mở tab mới</button>', 'tabs');
}
function suggest() {
  const q = $('url').value.trim().toLowerCase(), seen = new Set(), l = [];
  if (!q || (S && q === S.url.toLowerCase())) { if (S) S.recent.slice(0, 6).forEach(x => l.push([CLOCK, x])); }
  else if (S) for (const [ic, a] of [[STAR, S.marks], [CLOCK, S.recent]]) a.forEach(x => { if (l.length < 6 && !seen.has(x.u) && (x.u.toLowerCase().includes(q) || (x.t || '').toLowerCase().includes(q))) { seen.add(x.u); l.push([ic, x]); } });
  put($('sug'), l.length || q ? '<div class="card">' + l.reverse().map(([ic, x]) => `<button class="row" data-act="go" data-v="${esc(x.u)}">${ic}<span class="t"><b>${esc(x.t || x.u)}</b><small>${esc(x.u.replace(/^https?:\/\//, ''))}</small></span></button>`).join('') + (q && !/^https?:/.test(q) ? `<button class="row" data-act="go" data-v="${esc($('url').value)}">${FIND}<span class="t"><b>${esc($('url').value)}</b></span></button>` : '') + '</div>' : '');
}
const A = {
  menu() {
    const w = !!S.url, saved = S.marks.some(x => x.u === S.url), r = (a, t, s) => `<button class="row" data-act="${a}"><span class="t"><b>${t}</b>${s ? `<small>${s}</small>` : ''}</span></button>`;
    sheet(`<div class="icons"><button data-act="fwd" ${S.fwd ? '' : 'disabled'}>${I('<path d="M5 12h14M13 6l6 6-6 6"/>')}Tiến</button><button data-act="${saved ? 'unmarkcur' : 'mark'}" ${w ? '' : 'disabled'}>${STAR}${saved ? 'Bỏ dấu' : 'Lưu dấu'}</button><button data-act="share" ${w ? '' : 'disabled'}>${I('<path d="M12 15V4M8 7.500 12 4l4 3.500M5 13v6h14v-6"/>')}Chia sẻ</button><button data-act="new">${I('<path d="M12 5v14M5 12h14"/>')}Tab mới</button></div>`
      + (w ? `<button class="row" role="switch" aria-checked="${S.desktop}" data-act="desktop"><span class="t"><b>Trang cho máy tính</b></span><span class="sw"></span></button>` + r('pick', 'Ẩn một phần của trang') : '') + r('app', 'Bộ lọc và cài đặt', 'Mở màn hình chính của Lặng') + r('default', 'Đặt làm trình duyệt mặc định', 'Liên kết từ ứng dụng khác sẽ mở không quảng cáo') + r('askclear', 'Xoá dữ liệu duyệt web'));
  },
  askclear() { sheet('<h3>Xoá dữ liệu duyệt web?</h3><p>Lịch sử, cookie và bộ nhớ đệm sẽ mất, các trang sẽ đăng xuất. Dấu trang vẫn giữ.</p><button class="btn" data-act="clear" style="background:var(--noise);color:#fff">Xoá</button>'); },
  shield() { S.url ? shield() : A.edit(); }, tabs,
  edit() { mode = 'edit'; $('edit').hidden = false; size(); const u = $('url'); u.value = S ? S.url : ''; suggest(); u.focus(); u.select(); run('keyboard'); },
  endedit() { $('url').blur(); $('edit').hidden = true; mode = ''; size(); },
  go(v) { if (mode === 'edit') { $('url').blur(); $('edit').hidden = true; mode = ''; } if (v.trim()) run('go', v); size(); },
  reload() { run('reload'); }, stop() { run('stop'); },
  site() { const on = S.off; S.off = !on; shield(); run('tick'); run('site', on ? 'on' : 'off'); },
  pick() { closeSheet(); setTimeout(() => run('pick'), 340); },
  select(v) { closeSheet(); run('select', v); }, close(v) { S.tabs = S.tabs.filter(t => String(t.id) !== v); run('close', v); if (!S.tabs.length) closeSheet(); else tabs(); },
  new() { closeSheet(); run('new'); }, fwd() { closeSheet(); run('fwd'); }, mark() { closeSheet(); run('mark'); }, unmarkcur() { closeSheet(); run('unmark', S.url); }, unmark(v) { S.marks = S.marks.filter(x => x.u !== v); home(); run('unmark', v); },
  share() { closeSheet(); run('share'); }, desktop() { closeSheet(); run('desktop'); }, app() { closeSheet(); run('app'); }, default() { closeSheet(); run('default'); }, clear() { closeSheet(); run('clear'); },
  newlink(v) { closeSheet(); run('newlink', v); }, copyv(v) { closeSheet(); run('copy', v); }, sharev(v) { closeSheet(); run('share', v); }, savev(v) { closeSheet(); run('save', v); },
  accept() { endNote(false); run('accept'); }, closesheet() { closeSheet(); }
};
document.addEventListener('click', e => { const b = e.target.closest('[data-act]'); if (b && !b.disabled) A[b.dataset.act](b.dataset.v); });
$('form').addEventListener('submit', e => { e.preventDefault(); A.go($('url').value); });
$('url').addEventListener('input', suggest);
const B = JSON.parse(Native.boot()); __insets(B.top, B.bottom); __theme(B.dark); size(); __home(B.home);

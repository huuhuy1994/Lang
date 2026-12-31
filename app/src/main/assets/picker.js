/* Chọn phần tử để ẩn. __N__ là mã bí mật để app nhận đúng kết quả. */
(() => {
if (document.getElementById('lang-picker')) return;
const host = document.createElement('div'); host.id = 'lang-picker'; host.style.cssText = 'all:initial;position:fixed;inset:0;z-index:2147483647';
const r = host.attachShadow({ mode: 'closed' });
r.innerHTML = '<style>*{box-sizing:border-box;font:500 16px/1.4 sans-serif}#b{position:fixed;border:3px solid #D9462F;background:rgba(217,70,47,.18);border-radius:8px;pointer-events:none;display:none}#p{position:fixed;left:8px;right:8px;bottom:8px;background:#fff;color:#0E1B17;border-radius:24px;padding:18px;box-shadow:0 8px 40px rgba(0,0,0,.35)}#p.up{bottom:auto;top:8px}#t{margin:0 4px 14px}#t small{display:block;color:#5C6A65;font-size:14px;font-weight:400}div.r{display:flex;gap:8px}button{flex:1;min-height:48px;border:0;border-radius:24px;background:#ECF1EF;color:#0E1B17}button.m{background:#D9462F;color:#fff}button:disabled{opacity:.4}@media(prefers-color-scheme:dark){#p{background:#171B19;color:#EDF3F0}button{background:#2A312E;color:#EDF3F0}#t small{color:#94A29C}}</style><div id=b></div><div id=p><p id=t>Chạm vào phần muốn ẩn</p><div class=r><button id=x>Thôi</button><button id=w disabled>Rộng hơn</button><button id=o class=m disabled>Ẩn</button></div></div>';
const $ = i => r.getElementById(i); let cur = null;
const q = s => CSS.escape(s), stable = s => s && !/\d{4,}|^[a-z]{0,2}[0-9a-f]{6,}$/i.test(s) && s.length < 60;
function selector(e) {
  const one = n => {
    if (n.id && stable(n.id) && document.querySelectorAll('#' + q(n.id)).length === 1) return '#' + q(n.id);
    const c = [...n.classList].filter(stable).slice(0, 3).map(x => '.' + q(x)).join('');
    if (c) return n.localName + c;
    const s = n.getAttribute('src') || n.getAttribute('href'); if (s && /^(img|iframe|a)$/.test(n.localName)) { try { const h = new URL(s, location.href).hostname; if (h !== location.hostname) return n.localName + '[' + (n.hasAttribute('src') ? 'src' : 'href') + '*="' + h + '"]'; } catch (x) { /* đường dẫn lạ */ } }
    return n.localName + ':nth-of-type(' + ([...n.parentElement.children].filter(x => x.localName === n.localName).indexOf(n) + 1) + ')';
  };
  let s = one(e), n = e;
  while (s[0] !== '#' && document.querySelectorAll(s).length > 1 && n.parentElement && n.parentElement !== document.body && s.split('>').length < 5) { n = n.parentElement; s = one(n) + ' > ' + s; if (/:nth-of-type/.test(s) === false) break; }
  return s;
}
function show(e) {
  cur = e; const b = $('b'), c = e.getBoundingClientRect(); b.style.cssText = `display:block;left:${c.left}px;top:${c.top}px;width:${c.width}px;height:${c.height}px`;
  $('p').className = c.top > innerHeight * .55 ? 'up' : ''; const n = document.querySelectorAll(selector(e)).length;
  $('t').innerHTML = 'Ẩn phần được khoanh đỏ?<small>' + (n > 1 ? 'Ẩn luôn ' + n + ' phần giống vậy trên trang này' : 'Áp dụng cho mọi lần mở trang này') + '</small>'; $('o').disabled = false; $('w').disabled = !e.parentElement || e.parentElement === document.body;
}
const end = s => { console.log('__N__' + JSON.stringify(s)); host.remove(); };
host.addEventListener('click', e => {
  const t = r.elementFromPoint(e.clientX, e.clientY); if (t && $('p').contains(t)) return;
  host.style.pointerEvents = 'none'; const u = document.elementFromPoint(e.clientX, e.clientY); host.style.pointerEvents = '';
  if (u && u !== document.body && u !== document.documentElement) show(u);
});
$('x').onclick = () => end(null); $('w').onclick = () => show(cur.parentElement); $('o').onclick = () => { const s = selector(cur); document.querySelectorAll(s).forEach(e => e.style.setProperty('display', 'none', 'important')); end(s); };
document.documentElement.appendChild(host);
})();

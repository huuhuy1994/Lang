/* Chạy trong mọi trang của trình duyệt Lặng, trước mã của trang. __BR__ và __G__ được app thay lúc nạp. */
(() => {
'use strict';
const BR = '__BR__', G = __G__;
const br = window[BR];
if (!br || document[BR]) return;
Object.defineProperty(document, BR, { value: 1 });
try { delete window[BR]; } catch (e) { /* trang vẫn chạy bình thường */ }
const top = window.top === window;
let cfg;
try {
  let u = location.href;
  if (!/^https?:/.test(u)) u = (location.ancestorOrigins && location.ancestorOrigins[0]) || 'about:blank';
  cfg = JSON.parse(br.c(u));
} catch (e) { return; }
if (!cfg || cfg.off) return;

/* ---------- tiện ích ---------- */
const W = window, D = document, RA = Reflect.apply;
const magic = Math.random().toString(36).slice(2);
const abort = () => { throw new ReferenceError(magic); };
W.addEventListener('error', e => { if (e.message && e.message.includes(magic)) { e.stopImmediatePropagation(); e.preventDefault(); } }, true);
const esc = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
const re = s => {
  if (s === undefined || s === '' || s === '*') return /^/;
  const m = /^\/(.+)\/([a-z]*)$/.exec(s);
  try { return m ? new RegExp(m[1], m[2].replace('g', '')) : new RegExp(esc(s)); } catch (e) { return /^\b$/; }
};
/* "!mẫu" nghĩa là khớp khi KHÔNG chứa mẫu */
const test = s => { const no = s && s[0] === '!', r = re(no ? s.slice(1) : s); return x => r.test(x) !== !!no; };
const str = f => { try { return typeof f === 'function' ? Function.prototype.toString.call(f) : String(f); } catch (e) { return ''; } };
const wrap = (o, k, h) => { try { if (typeof o[k] === 'function') o[k] = new Proxy(o[k], { apply: h }); } catch (e) { /* thuộc tính bị khoá */ } };
const ready = f => D.readyState === 'loading' ? D.addEventListener('DOMContentLoaded', f, { once: true }) : f();
let watchers = [], mo;
function watch(f) {
  watchers.push(f);
  if (mo) return;
  let t = 0;
  mo = new MutationObserver(() => { if (!t) t = setTimeout(() => { t = 0; watchers.forEach(w => { try { w(); } catch (e) { /* bỏ qua */ } }); }, 120); });
  const go = () => mo.observe(D, { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'src', 'id'] });
  D.documentElement ? go() : ready(go);
}
/* Gắn bẫy vào chuỗi thuộc tính a.b.c, kể cả khi a chưa tồn tại */
function trap(obj, chain, leaf) {
  const i = chain.indexOf('.');
  if (i < 0) { leaf(obj, chain); return; }
  const k = chain.slice(0, i), rest = chain.slice(i + 1);
  const isObj = v => v !== null && (typeof v === 'object' || typeof v === 'function');
  let cur; try { cur = obj[k]; } catch (e) { return; }
  if (isObj(cur)) { trap(cur, rest, leaf); if (Object.getOwnPropertyDescriptor(obj, k) === undefined) return; }
  const d = Object.getOwnPropertyDescriptor(obj, k);
  if (d && !d.configurable) return;
  try {
    Object.defineProperty(obj, k, {
      configurable: true, enumerable: true,
      get() { return d && d.get ? d.get.call(this) : cur; },
      set(v) { if (d && d.set) d.set.call(this, v); cur = v; if (isObj(v)) trap(v, rest, leaf); }
    });
  } catch (e) { /* đối tượng bị khoá */ }
}
const noop = () => {};
function constant(v) {
  switch (v) {
    case 'undefined': return undefined; case 'null': return null; case 'true': return true; case 'false': return false;
    case '': case "''": case 'emptyStr': return ''; case '[]': case 'emptyArr': return []; case '{}': case 'emptyObj': return {};
    case 'noopFunc': return noop; case 'trueFunc': return () => true; case 'falseFunc': return () => false;
    case 'throwFunc': return () => { throw ''; }; case 'noopCallbackFunc': return () => noop;
    case 'noopPromiseResolve': return () => Promise.resolve(new Response()); case 'noopPromiseReject': return () => Promise.reject();
    case 'yes': case 'no': case 'on': case 'off': return v;
  }
  const n = Number(v); return v !== '' && !isNaN(n) && Math.abs(n) <= 32767 ? n : abortConst;
}
const abortConst = {};

/* Đi theo đường dẫn JSON: a.b, a.[].b (mọi phần tử), a.[-].b (xoá cả phần tử nếu có b), a.*.b */
function walk(o, parts, i, del) {
  if (o === null || typeof o !== 'object') return false;
  const k = parts[i], last = i === parts.length - 1;
  if (k === '[]' || k === '*' || k === '{}') {
    let hit = false;
    for (const x of Object.keys(o)) hit = (last ? (del && delete o[x], true) : walk(o[x], parts, i + 1, del)) || hit;
    return hit;
  }
  if (k === '[-]' || k === '{-}') {
    let hit = false;
    if (Array.isArray(o)) { for (let n = o.length - 1; n >= 0; n--) if (last || walk(o[n], parts, i + 1, false)) { hit = true; if (del) o.splice(n, 1); } }
    else for (const x of Object.keys(o)) if (last || walk(o[x], parts, i + 1, false)) { hit = true; if (del) delete o[x]; }
    return hit;
  }
  if (!Object.prototype.hasOwnProperty.call(o, k)) return false;
  if (last) { if (del) delete o[k]; return true; }
  return walk(o[k], parts, i + 1, del);
}
function pruner(paths, needs) {
  const split = s => (s || '').split(/\s+/).filter(x => x && x[0] !== '$').map(x => x.split('.'));
  const P = split(paths), N = split(needs);
  return o => {
    if (o === null || typeof o !== 'object' || !P.length) return o;
    try { if (N.every(n => walk(o, n, 0, false))) for (const p of P) walk(o, p, 0, true); } catch (e) { /* dữ liệu lạ */ }
    return o;
  };
}
/*JEDIT*/
/* Sửa dữ liệu JSON theo đường dẫn: "..nodes.*[?.qc]" xoá, "[?.a=="X"].b+={"c":1}" thêm, ".a=false" đặt lại */
function jedit(q) {
  q = q.replace(/^v\d:/, '').trim();
  let i = 0;
  const lit = () => { const c = q[i]; let j = i + 1; while (j < q.length && q[j] !== c) j += q[j] === '\\' ? 2 : 1; const v = q.slice(i, j + 1); i = j + 1; return v; };
  const name = () => { const m = /^[\w$-]+/.exec(q.slice(i)); if (!m) throw 0; i += m[0].length; return m[0]; };
  function path(end) {
    const steps = []; if (q[i] === '$' || q[i] === '@') i++;
    while (i < q.length && !end.includes(q[i])) {
      if (q[i] === '.') {
        const deep = q[i + 1] === '.'; i += deep ? 2 : 1;
        if (q[i] === '*') { i++; steps.push({ all: 1, deep }); } else if (q[i] === '/') { const r = lit(); steps.push({ re: new RegExp(r.slice(1, -1)), deep }); } else if (q[i] === '[') steps.push({ self: 1, deep }); else steps.push({ k: name(), deep });
      } else if (q[i] === '[') {
        i++;
        if (q[i] === '?') {
          i++; let no = false; if (q[i] === '!') { no = true; i++; }
          const p = path(']=!^$*<>'), o = /^(==|!=|\^=|\$=|\*=|<=|>=|<|>|=(?=\/))/.exec(q.slice(i)); let op = '', v;
          if (o) { op = o[0]; i += op.length; if (q[i] === '/') { const r = lit(); v = new RegExp(r.slice(1, -1)); } else if (q[i] === '"' || q[i] === "'") { const r = lit(); v = r.slice(1, -1).replace(/\\(.)/g, '$1'); } else { const m = /^[^\]]+/.exec(q.slice(i)); i += m[0].length; v = JSON.parse(m[0]); } }
          if (q[i++] !== ']') throw 0; steps.push({ p, op, v, no });
        } else if (q[i] === '*') { i += 2; steps.push({ all: 1 }); } else if (q[i] === '"' || q[i] === "'") { const r = lit(); i++; steps.push({ k: r.slice(1, -1) }); } else { const m = /^-?\d+/.exec(q.slice(i)); if (!m) throw 0; i += m[0].length + 1; steps.push({ n: +m[0] }); }
      } else throw 0;
    }
    return steps;
  }
  const steps = path('+=');
  let act = null; const rest = q.slice(i);
  if (rest.startsWith('+=')) { const v = JSON.parse(rest.slice(2)); act = (p, k) => { if (p[k] && typeof p[k] === 'object') Object.assign(p[k], v); }; }
  else if (rest.startsWith('=repl(')) { const v = JSON.parse(rest.slice(6, -1)), m = /^\/(.+)\/([a-z]*)$/.exec(v.regex), r = m ? new RegExp(m[1], m[2]) : new RegExp(v.regex); act = (p, k) => { if (typeof p[k] === 'string') p[k] = p[k].replace(r, v.replacement); }; }
  else if (rest.startsWith('=')) { const v = JSON.parse(rest.slice(1)); act = (p, k) => { p[k] = v; }; }
  else if (rest) throw 0;
  const isObj = v => v !== null && typeof v === 'object';
  const cmp = (a, op, v) => op === '==' ? a === v : op === '!=' ? a !== v : op === '^=' ? String(a).startsWith(v) : op === '$=' ? String(a).endsWith(v) : op === '*=' ? String(a).includes(v) : op === '=' ? v.test(String(a)) : op === '<' ? a < v : op === '>' ? a > v : op === '<=' ? a <= v : a >= v;
  function find(ss, start) {
    let cur = start;
    for (const t of ss) {
      const out = [];
      if (t.p) { for (const c of cur) { const r = isObj(c[0][c[1]]) ? find(t.p, [c]) : []; if ((t.op ? r.some(x => cmp(x[0][x[1]], t.op, t.v)) : r.length > 0) !== t.no) out.push(c); } cur = out; continue; }
      const step = o => { if (!isObj(o)) return; if (t.all) for (const k of Object.keys(o)) out.push([o, Array.isArray(o) ? +k : k]); else if (t.re) { for (const k of Object.keys(o)) if (t.re.test(k)) out.push([o, k]); } else if (t.n !== undefined) { const n = t.n < 0 ? o.length + t.n : t.n; if (n in o) out.push([o, n]); } else if (Object.prototype.hasOwnProperty.call(o, t.k)) out.push([o, t.k]); };
      for (const c of cur) {
        if (!t.deep) { step(c[0][c[1]]); continue; }
        const st = [c]; let left = 200000;
        while (st.length && left-- > 0) { const [p, k] = st.pop(), o = p[k]; if (t.self) out.push([p, k]); else step(o); if (isObj(o)) for (const x of Object.keys(o)) if (isObj(o[x])) st.push([o, Array.isArray(o) ? +x : x]); }
      }
      cur = out; if (!cur.length) break;
    }
    return cur;
  }
  return o => {
    if (!isObj(o)) return o;
    const box = { r: o }; let hits; try { hits = find(steps, [[box, 'r']]); } catch (e) { return o; }
    if (act) hits.forEach(([p, k]) => act(p, k));
    else hits.sort((a, b) => typeof a[1] === 'number' && typeof b[1] === 'number' ? b[1] - a[1] : 0).forEach(([p, k]) => { if (p === box) return; if (Array.isArray(p)) p.splice(k, 1); else delete p[k]; });
    return box.r;
  };
}
/*HẾT JEDIT*/
/* điều kiện "url method:POST" cho fetch và XHR */
function request(cond) {
  const c = (cond || '').split(/\s+/).filter(Boolean).map(x => { const m = /^(url|method|mode|body|destination|credentials):(.+)$/.exec(x); return m ? [m[1], test(m[2])] : ['url', test(x)]; });
  return r => c.every(([k, t]) => t(String(r[k] === undefined ? '' : r[k])));
}
const info = (a) => { const r = a[0], o = a[1] || {}; return r && typeof r === 'object' && typeof r.url === 'string' ? { url: r.url, method: o.method || r.method, mode: r.mode, body: o.body } : { url: String(r), method: o.method || 'GET', mode: o.mode, body: o.body }; };
const body = b => b === 'emptyArr' ? '[]' : b === 'emptyObj' ? '{}' : b === 'true' ? 'true' : /^length:|^war:/.test(b || '') || b === 'emptyStr' ? '' : b || '';

/* ---------- các đoạn vá trang ---------- */
const reqEdit = [], pruners = [], fetchPrune = [], fetchBlock = [], xhrBlock = [], xhrPrune = [], textPrune = [];
function timer(name, needle, delay, on) {
  const t = test(needle), d = delay === undefined || delay === '' ? null : delay[0] === '!' ? x => x !== +delay.slice(1) : x => x === +delay;
  wrap(W, name, (f, th, a) => { if (t(str(a[0])) && (!d || d(+a[1] || 0))) on(a); return RA(f, th, a); });
}
const adjust = name => (needle, delay, boost) => {
  const t = test(needle), d = delay === '*' ? null : +delay || 1000; let b = +boost; b = isNaN(b) ? .05 : Math.min(50, Math.max(.001, b));
  wrap(W, name, (f, th, a) => { if ((!d || +a[1] === d) && t(str(a[0]))) a[1] = +a[1] * b; return RA(f, th, a); });
};
const each = (sel, f) => { const run = () => { try { D.querySelectorAll(sel).forEach(f); } catch (e) { /* bộ chọn lạ */ } }; ready(run); watch(run); };
const store = s => (k, v) => { const c = constant(v); try { if (v === '$remove$') s().removeItem(k); else if (c !== abortConst) s().setItem(k, typeof c === 'object' ? JSON.stringify(c) : String(c)); } catch (e) { /* bị chặn lưu trữ */ } };
const F = {
  'set-constant'(chain, v) {
    const c = constant(v); if (c === abortConst || !chain) return;
    trap(W, chain, (o, k) => {
      const d = Object.getOwnPropertyDescriptor(o, k); if (d && !d.configurable) return;
      try { Object.defineProperty(o, k, { configurable: true, enumerable: !!d && d.enumerable, get: () => c, set: noop }); } catch (e) { /* khoá */ }
    });
  },
  'abort-on-property-read'(chain) { trap(W, chain, (o, k) => { try { Object.defineProperty(o, k, { configurable: true, get: abort, set: noop }); } catch (e) { /* khoá */ } }); },
  'abort-on-property-write'(chain) { trap(W, chain, (o, k) => { try { const v = o[k]; Object.defineProperty(o, k, { configurable: true, get: () => v, set: abort }); } catch (e) { /* khoá */ } }); },
  'abort-current-script'(chain, needle, ctx) {
    const t = test(needle), c = ctx ? test(ctx) : null, self = D.currentScript;
    const check = () => {
      const s = D.currentScript; if (!s || s === self || !(s instanceof HTMLScriptElement)) return;
      if (c && !c(s.src)) return;
      let x = s.textContent; if (!x && /^data:/.test(s.src)) { try { x = /;base64,/.test(s.src) ? atob(s.src.split(',')[1]) : decodeURIComponent(s.src.split(',').slice(1).join(',')); } catch (e) { x = ''; } }
      if (t(x) && (x || c)) abort();
    };
    trap(W, chain, (o, k) => {
      const d = Object.getOwnPropertyDescriptor(o, k); if (d && !d.configurable) return;
      let v; try { v = o[k]; } catch (e) { return; }
      try { Object.defineProperty(o, k, { configurable: true, enumerable: true, get() { check(); return d && d.get ? d.get.call(this) : v; }, set(n) { check(); if (d && d.set) d.set.call(this, n); v = n; } }); } catch (e) { /* khoá */ }
    });
  },
  'abort-on-stack-trace'(chain, needle) {
    const t = test(needle);
    trap(W, chain, (o, k) => { let v = o[k]; const chk = () => { if (t(new Error().stack || '')) abort(); }; try { Object.defineProperty(o, k, { configurable: true, get() { chk(); return v; }, set(n) { chk(); v = n; } }); } catch (e) { /* khoá */ } });
  },
  'prevent-settimeout'(n, d) { timer('setTimeout', n, d, a => { a[0] = noop; }); },
  'prevent-setinterval'(n, d) { timer('setInterval', n, d, a => { a[0] = noop; }); },
  'prevent-requestanimationframe'(n) { timer('requestAnimationFrame', n, undefined, a => { a[0] = noop; }); },
  'adjust-settimeout': adjust('setTimeout'), 'adjust-setinterval': adjust('setInterval'),
  'addeventlistener-defuser'(type, n) { const a = test(type), b = test(n); wrap(EventTarget.prototype, 'addEventListener', (f, th, x) => { if (a(String(x[0])) && b(str(x[1] && x[1].handleEvent ? x[1].handleEvent : x[1]))) return; return RA(f, th, x); }); },
  'prevent-eval-if'(n) { const t = test(n); wrap(W, 'eval', (f, th, a) => t(String(a[0])) ? undefined : RA(f, th, a)); },
  'prevent-window-open'(n, d) {
    let p = n; if (p === '1' || p === '0') p = d || ''; const t = test(p);
    wrap(W, 'open', (f, th, a) => { if (!t(String(a[0] || ''))) return RA(f, th, a); return { closed: false, close: noop, focus: noop, blur: noop, postMessage: noop, location: {}, document: { write: noop, close: noop }, opener: null }; });
  },
  'prevent-fetch'(c, b) { fetchBlock.push([request(c), body(b)]); },
  'prevent-xhr'(c, b) { xhrBlock.push([request(c), body(b)]); },
  'json-prune'(p, n) { if (p) pruners.push(pruner(p, n)); },
  'json-prune-fetch-response'(p, n, k, v) { fetchPrune.push([request(k === 'propsToMatch' ? v : ''), pruner(p, n)]); },
  'json-prune-xhr-response'(p, n, k, v) { xhrPrune.push([request(k === 'propsToMatch' ? v : ''), pruner(p, n)]); },
  'm3u-prune'(p, u) { const m = /^\/(.+)\/([a-z]*)$/.exec(p || ''); if (m) try { textPrune.push([request(u), new RegExp(m[1], m[2])]); } catch (e) { /* mẫu lạ */ } },
  'remove-attr'(a, sel) { const l = a.split(/\s*\|\s*/); each(sel || l.map(x => '[' + x + ']').join(','), e => l.forEach(x => e.hasAttribute(x) && e.removeAttribute(x))); },
  'remove-class'(c, sel) { const l = c.split(/\s*\|\s*/); each(sel || l.map(x => '.' + x).join(','), e => l.forEach(x => e.classList.contains(x) && e.classList.remove(x))); },
  'set-attr'(sel, a, v) { each(sel, e => { const x = (v || '').replace(/^\[(.+)\]$/, (m, k) => e.getAttribute(k) || ''); if (e.getAttribute(a) !== x) e.setAttribute(a, x); }); },
  'remove-node-text'(node, needle) {
    const t = test(needle), n = node.toLowerCase(), seen = new WeakSet();
    const run = r => { const go = e => { if (seen.has(e)) return; if (n === '#text' ? e.nodeType === 3 : e.nodeName.toLowerCase() === n) { if (n === 'script' && !e.textContent) return; seen.add(e); if (t(e.textContent)) e.textContent = ''; } }; go(r); if (r.querySelectorAll && n !== '#text') r.querySelectorAll(n).forEach(go); };
    new MutationObserver(l => l.forEach(m => m.addedNodes.forEach(run))).observe(D, { childList: true, subtree: true }); run(D);
  },
  'set-cookie'(k, v, p) { if (/^(true|false|yes|no|y|n|ok|on|off|accept|accepted|reject|rejected|allow|allowed|deny|denied|dismiss|dismissed|hide|hidden|essential|necessary|required|checked|unchecked|closed|disabled|enabled|none|\d{1,5}|)$/i.test(v || '')) D.cookie = encodeURIComponent(k) + '=' + v + '; path=' + (p === '' || p === undefined ? '/' : p) + '; max-age=31536000'; },
  'set-cookie-reload'(k, v, p) { if (D.cookie.split('; ').includes(k + '=' + v)) return; F['set-cookie'](k, v, p); if (D.cookie.split('; ').includes(k + '=' + v)) location.reload(); },
  'remove-cookie'(n) { const t = test(n), run = () => D.cookie.split(';').forEach(c => { const k = c.split('=')[0].trim(); if (k && t(k)) ['', '; domain=' + location.hostname, '; domain=.' + location.hostname.split('.').slice(-2).join('.')].forEach(d => { D.cookie = k + '=; max-age=0; path=/' + d; }); }); run(); W.addEventListener('beforeunload', run); },
  'set-local-storage-item': store(() => localStorage), 'set-session-storage-item': store(() => sessionStorage),
  'href-sanitizer'(sel, src) { each(sel, a => { let v = !src || src === 'text' ? a.textContent.trim() : src[0] === '[' ? a.getAttribute(src.slice(1, -1)) : src[0] === '?' ? new URL(a.href).searchParams.get(src.slice(1)) : ''; if (v && /^https?:\/\//.test(v) && a.getAttribute('href') !== v) a.setAttribute('href', v); }); },
  'close-window'(p) { if (!p || re(p).test(location.pathname + location.search)) W.close(); },
  'disable-newtab-links'() { D.addEventListener('click', e => { const a = e.target.closest && e.target.closest('a[target]'); if (a && /blank|new/i.test(a.target)) a.target = '_self'; }, true); },
  'prevent-refresh'() { const run = () => D.querySelectorAll('meta[http-equiv="refresh" i]').forEach(() => W.stop()); ready(run); },
  'nofab'() { const f = function () {}; f.prototype.check = f.prototype.emitEvent = f.prototype.setOption = f.prototype.onDetected = noop; f.prototype.onNotDetected = function (g) { g(); return this; }; f.prototype.on = function (d, g) { if (!d) g(); return this; }; const i = new f(); ['FuckAdBlock', 'BlockAdBlock', 'SniffAdBlock'].forEach(k => { try { W[k] = f; } catch (e) { /* khoá */ } }); ['fuckAdBlock', 'blockAdBlock', 'sniffAdBlock'].forEach(k => { try { W[k] = i; } catch (e) { /* khoá */ } }); },
  'google-ima'() { ima(); },
  'json-edit'(q, k, v) { const f = jedit(q), t = k === 'matches' ? test(v) : null; pruners.push(t ? (o, raw) => raw === undefined || t(raw) ? f(o) : o : f); },
  'json-edit-fetch-response'(q, k, v) { fetchPrune.push([request(k === 'propsToMatch' ? v : k), jedit(q)]); },
  'json-edit-xhr-response'(q, k, v) { xhrPrune.push([request(k === 'propsToMatch' ? v : k), jedit(q)]); },
  'json-edit-fetch-request'(q, k, v) { reqEdit.push([request(k === 'propsToMatch' ? v : k), jedit(q)]); },
  'edit-inbound-object'(chain, pos, q) { const f = jedit(q); trapFn(chain, a => { const n = +pos; if (a[n] && typeof a[n] === 'object') f(a[n]); }); },
  'edit-object-on-setter'(chain, q) { const f = jedit(q); let cur = W[chain]; const d = Object.getOwnPropertyDescriptor(W, chain); if (chain.includes('.') || (d && !d.configurable)) return; Object.defineProperty(W, chain, { configurable: true, enumerable: true, get: () => d && d.get ? d.get.call(W) : cur, set(v) { f(v); if (d && d.set) d.set.call(W, v); cur = v; } }); },
  'replace-fetch-response'(p, r, c) { swapText(p, r, c, 1); }, 'replace-xhr-response'(p, r, c) { swapText(p, r, c, 2); },
  'prevent-dom-bypass'() { frames(); },
  'popads-dummy'() { ['PopAds', 'popns'].forEach(k => { try { Object.defineProperty(W, k, { value: {}, writable: false }); } catch (e) { /* khoá */ } }); },
  'lang-youtube'() { youtube(); }
};
function trapFn(chain, on) { const p = chain.split('.'), k = p.pop(); let o = W; for (const x of p) { o = o && o[x]; } if (o) wrap(o, k, (f, th, a) => { try { on(a); } catch (e) { /* dữ liệu lạ */ } return RA(f, th, a); }); }
function swapText(p, r, c, way) { const m = /^\/(.+)\/([a-z]*)$/s.exec(p || ''); if (!p) return; textPrune.push([request(c), m ? new RegExp(m[1], m[2]) : new RegExp(esc(p), 'g'), r || '', way]); }

/* Trang có thể tạo khung ẩn để lấy hàm nguyên gốc của trình duyệt rồi gọi vòng qua bộ lọc: đưa hàm đã lọc vào cả khung đó */
let framesOn = false, framePatched = 0;
function frames() {
  if (framesOn) return; framesOn = true;
  const fix = w => {
    try {
      if (!w || w === W || w.JSON.parse === W.JSON.parse) return;
      w.JSON.parse = W.JSON.parse; w.JSON.stringify = W.JSON.stringify; w.fetch = new Proxy(W.fetch, { apply: (f, t, a) => RA(f, W, a) }); w.XMLHttpRequest = W.XMLHttpRequest;
      for (const k of ['json', 'text']) w.Response.prototype[k] = W.Response.prototype[k];
      framePatched++;
    } catch (e) { /* khung khác nguồn */ }
  };
  const P = HTMLIFrameElement.prototype, win = Object.getOwnPropertyDescriptor(P, 'contentWindow'), doc = Object.getOwnPropertyDescriptor(P, 'contentDocument');
  Object.defineProperty(P, 'contentWindow', { ...win, get() { const w = win.get.call(this); fix(w); return w; } });
  Object.defineProperty(P, 'contentDocument', { ...doc, get() { const d = doc.get.call(this); if (d) fix(d.defaultView); return d; } });
  const scan = n => { try { if (n && n.nodeType === 1) { if (n.localName === 'iframe') fix(win.get.call(n)); else if (n.firstElementChild) n.querySelectorAll('iframe').forEach(x => fix(win.get.call(x))); } } catch (e) { /* bỏ qua */ } };
  for (const k of ['appendChild', 'insertBefore', 'replaceChild']) wrap(Node.prototype, k, (f, th, a) => { const n = a[0], many = n && n.nodeType === 11 ? [...n.childNodes] : null, r = RA(f, th, a); if (many) many.forEach(scan); else scan(n); return r; });
  for (const k of ['append', 'prepend', 'replaceChildren', 'after', 'before']) wrap(Element.prototype, k, (f, th, a) => { const r = RA(f, th, a); a.forEach(scan); return r; });
}

/* ---------- YouTube ----------
   Lớp 1: xin máy chủ bản không quảng cáo. Lớp 2: đổi tên các mục quảng cáo trong mọi dữ liệu nhận về.
   Lớp 3: quảng cáo vẫn phát thì che, tắt tiếng, tua hết, bấm bỏ qua, cuối cùng nạp lại video. */
function youtube() {
  const Y = { n: 0, ask: 0, cut: {}, api: {}, ad: 0, how: {}, left: '' };
  let noteT = 0; const add = (o, k) => { o[k] = (o[k] || 0) + 1; if (!noteT) noteT = setTimeout(() => { noteT = 0; Y.fr = framePatched; try { br.d(JSON.stringify(Y)); } catch (e) { /* bản app cũ */ } }, 1500); };
  const KEY = /(\\*)"(adPlacements|adSlots|playerAds|adBreakHeartbeatParams)\1"(\s*:)/g;
  const has = s => s.includes('adPlacements') || s.includes('adSlots') || s.includes('playerAds');
  const swap = (s, w) => { if (typeof s !== 'string' || !has(s)) return s; const r = s.replace(KEY, '$1"no_$2$1"$3'); if (r !== s) add(Y.cut, w); return r; };
  const NAMES = ['adPlacements', 'adSlots', 'playerAds', 'adBreakHeartbeatParams'];
  const deep = (o, w) => { if (!o || typeof o !== 'object') return o; const st = [o], seen = new Set(); let left = 60000, hit = false; while (st.length && left-- > 0) { const x = st.pop(); if (seen.has(x)) continue; seen.add(x); for (const k of NAMES) if (k in x) { try { delete x[k]; hit = true; } catch (e) { /* khoá */ } } for (const k of Object.keys(x)) { const v = x[k]; if (v && typeof v === 'object') st.push(v); } } if (hit) add(Y.cut, w); return o; };

  const parse = JSON.parse;
  wrap(JSON, 'parse', (f, th, a) => { a[0] = swap(a[0], 'parse'); return RA(f, th, a); });
  wrap(JSON, 'stringify', (f, th, a) => {
    const o = a[0];
    try {
      const c = o && typeof o === 'object' && o.context && o.context.client;
      if (c) {
        const P = c.clientName === 'MWEB' && o.playerRequest && o.playerRequest.playbackContext && o.playerRequest.playbackContext.contentPlaybackContext ? o.playerRequest
          : c.clientName === 'WEB' && o.attestationRequest && o.playbackContext && o.playbackContext.contentPlaybackContext && !o.params ? o : null;
        Y.c = c.clientName; if (P) { P.params = 'eAFgAQ'; Y.ask++; add(Y.how, 'ask'); }
      }
    } catch (e) { /* đối tượng lạ */ }
    return RA(f, th, a);
  });
  const text = Response.prototype.text;
  wrap(Response.prototype, 'text', (f, th, a) => RA(f, th, a).then(s => swap(s, 'text')));
  Response.prototype.json = new Proxy(Response.prototype.json, { apply: (f, th) => RA(text, th, []).then(s => parse(swap(s, 'json'))) });
  const API = /\/youtubei\/v1\/([\w/]+)/;
  wrap(W, 'fetch', (f, th, a) => {
    let u = ''; try { u = info(a).url; } catch (e) { /* lạ */ } const m = API.exec(u), p = RA(f, th, a);
    if (m && !/log_event|guide|att\//.test(m[1])) add(Y.api, m[1]);
    if (!(m && /^(player|get_watch|next|resolve_url|reel|browse)/.test(m[1])) && !/\/(watch|playlist)\?/.test(u)) return p;
    return p.then(x => !x.ok || !x.body ? x : RA(text, x.clone(), []).then(s => { const n = swap(s, 'fetch'); if (n === s) return x; const y = new Response(n, { status: x.status, statusText: x.statusText, headers: x.headers }); Object.defineProperty(y, 'url', { value: x.url }); return y; }).catch(() => x));
  });
  const X = XMLHttpRequest.prototype, memo = new WeakMap();
  for (const k of ['response', 'responseText']) { const d = Object.getOwnPropertyDescriptor(X, k); Object.defineProperty(X, k, { ...d, get() { const v = d.get.call(this); if (this.readyState !== 4 || !v) return v; if (typeof v === 'object') return this.responseType === 'json' ? deep(v, 'xhr') : v; const c = memo.get(this); if (c && c[0] === v) return c[1]; const r = swap(v, 'xhr'); memo.set(this, [v, r]); return r; } }); }
  for (const k of ['ytInitialPlayerResponse', 'ytInitialData', 'ytplayer']) {
    const d = Object.getOwnPropertyDescriptor(W, k); if (d && !d.configurable) continue; let cur = d && !d.get ? d.value : undefined;
    Object.defineProperty(W, k, { configurable: true, enumerable: true, get: () => d && d.get ? d.get.call(W) : cur, set(v) { if (typeof v === 'object') deep(v, 'html'); if (d && d.set) d.set.call(W, v); cur = v; } });
  }
  frames();

  /* lớp 3 */
  const id = () => { const m = /[?&]v=([\w-]{11})/.exec(location.search) || /\/(?:shorts|embed|live)\/([\w-]{11})/.exec(location.pathname); return m && m[1]; };
  let ad = null; const reloads = new Map();
  const state = p => { try { if (p.classList.contains('ad-showing') || p.classList.contains('ad-interrupting')) return 'lớp'; if (p.getAdState && p.getAdState() === 1) return 'api'; if (p.getPresentingPlayerType && p.getPresentingPlayerType() === 2) return 'loại'; } catch (e) { /* trình phát chưa sẵn sàng */ } return ''; };
  const SKIP = '.ytp-skip-ad-button,.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-ad-skip-button-slot button,.ytp-ad-skip-button-container button,button[class*="skip-ad"],button[class*="ad-skip"]';
  function cover(p, on) {
    let c = p.querySelector('.lang-cover');
    if (on && !c) { c = D.createElement('div'); c.className = 'lang-cover'; c.textContent = 'Lặng đang bỏ qua quảng cáo'; c.style.cssText = 'position:absolute;inset:0;z-index:9999;background:#000;color:#fff;font:500 16px/1.4 sans-serif;display:flex;align-items:center;justify-content:center;pointer-events:none;text-align:center;padding:16px'; p.appendChild(c); } else if (!on && c) c.remove();
  }
  setInterval(() => {
    const p = D.querySelector('#movie_player,.html5-video-player'); if (!p) return;
    const s = state(p), v = p.querySelector('video'), now = performance.now();
    if (!s) {
      if (ad) { cover(p, false); if (v) { v.muted = ad.muted; v.playbackRate = ad.rate; } Y.ms = Math.round(now - ad.t); add(Y.how, 'xong'); ad = null; }
      return;
    }
    if (!ad) { ad = { t: now, muted: v ? v.muted : false, rate: v ? v.playbackRate : 1, tap: 0, id: id() }; Y.ad++; try { const r = p.getPlayerResponse && p.getPlayerResponse(); Y.left = r ? Object.keys(r).filter(k => /^ad|playerAds|ssap/i.test(k)).join(' ') + (r.playerConfig ? ' ' + Object.keys(r.playerConfig).filter(k => /ssap|^ad/i.test(k)).join(' ') : '') : '?'; } catch (e) { Y.left = '!'; } add(Y.how, 'thấy:' + s); }
    cover(p, true);
    const b = [...p.querySelectorAll(SKIP)].find(x => x.offsetWidth && x.offsetHeight);
    if (b) { b.click(); if (now - ad.tap > 900) { ad.tap = now; const r = b.getBoundingClientRect(); setTimeout(() => { if (!ad || !b.isConnected) return; try { br.t((r.left + r.width / 2) / innerWidth, (r.top + r.height / 2) / innerHeight); add(Y.how, 'chạm'); } catch (e) { /* bản app cũ */ } }, 250); } }
    if (v) { v.muted = true; try { v.playbackRate = 16; } catch (e) { /* giới hạn tốc độ */ } if (isFinite(v.duration) && v.duration > 0 && v.currentTime < v.duration - .2) { v.currentTime = v.duration - .05; if (!ad.seek) { ad.seek = 1; add(Y.how, 'tua'); } } if (v.paused) { const q = v.play(); if (q) q.catch(noop); } }
    if (now - ad.t > 3500 && !ad.re && ad.id && (reloads.get(ad.id) || 0) < 2 && typeof p.loadVideoById === 'function') { ad.re = 1; reloads.set(ad.id, (reloads.get(ad.id) || 0) + 1); add(Y.how, 'nạp lại'); try { p.loadVideoById(ad.id); } catch (e) { /* bỏ qua */ } }
  }, 150);
}
const alias = {
  set: 'set-constant', aopr: 'abort-on-property-read', aopw: 'abort-on-property-write', acs: 'abort-current-script', acis: 'abort-current-script', 'abort-current-inline-script': 'abort-current-script',
  aost: 'abort-on-stack-trace', nostif: 'prevent-settimeout', 'no-settimeout-if': 'prevent-settimeout', 'settimeout-defuser': 'prevent-settimeout', nosiif: 'prevent-setinterval', 'no-setinterval-if': 'prevent-setinterval',
  'setinterval-defuser': 'prevent-setinterval', norafif: 'prevent-requestanimationframe', 'no-requestanimationframe-if': 'prevent-requestanimationframe', 'nano-stb': 'adjust-settimeout', 'nano-settimeout-booster': 'adjust-settimeout',
  'nano-sib': 'adjust-setinterval', 'nano-setinterval-booster': 'adjust-setinterval', aeld: 'addeventlistener-defuser', 'prevent-addeventlistener': 'addeventlistener-defuser', 'noeval-if': 'prevent-eval-if', noeval: 'prevent-eval-if',
  nowoif: 'prevent-window-open', 'no-window-open-if': 'prevent-window-open', 'window.open-defuser': 'prevent-window-open', 'no-fetch-if': 'prevent-fetch', 'no-xhr-if': 'prevent-xhr', ra: 'remove-attr', rc: 'remove-class', rmnt: 'remove-node-text',
  'cookie-remover': 'remove-cookie', bab: 'nofab', nobab: 'nofab', 'fuckadblock.js-3.2.0': 'nofab', 'window-close-if': 'close-window', 'refresh-defuser': 'prevent-refresh', 'trusted-rpfr': 'replace-fetch-response', rpfr: 'replace-fetch-response', 'popads.net': 'popads-dummy'
};

/* Bộ thay thế tối giản cho thư viện quảng cáo video của Google: báo lỗi quảng cáo để trình phát vào phim ngay */
/*IMA*/
function ima() {
  if (W.google && W.google.ima && W.google.ima.VERSION) return;
  class Target { constructor() { this.h = new Map(); } addEventListener(t, f, o, c) { [].concat(t).forEach(x => { if (!this.h.has(x)) this.h.set(x, []); this.h.get(x).push(c ? f.bind(c) : f); }); } removeEventListener(t) { this.h.delete(t); } emit(e) { (this.h.get(e.type) || []).slice().forEach(f => { try { f(e); } catch (x) { console.error(x); } }); } }
  const E = l => Object.fromEntries(l.split(' ').map(k => [k, k.toLowerCase().replace(/_(.)/g, (m, c) => c.toUpperCase())]));
  class AdError { constructor() { this.type = 'adLoadError'; } getErrorCode() { return 1009; } getVastErrorCode() { return 303; } getMessage() { return 'No ads'; } getInnerError() { return null; } getType() { return this.type; } toString() { return 'AdError 1009: No ads'; } }
  AdError.ErrorCode = {}; AdError.Type = { AD_LOAD: 'adLoadError', AD_PLAY: 'adPlayError' };
  class AdErrorEvent { constructor() { this.type = 'adError'; } getError() { return new AdError(); } getUserRequestContext() { return {}; } }
  AdErrorEvent.Type = { AD_ERROR: 'adError' };
  class AdsLoader extends Target { getSettings() { return new Settings(); } contentComplete() {} destroy() {} getVersion() { return '3'; } requestAds() { setTimeout(() => this.emit(new AdErrorEvent()), 0); } }
  class Settings {} ['AutoPlayAdBreaks', 'Locale', 'NumRedirects', 'PlayerType', 'PlayerVersion', 'PpId', 'SessionId', 'VpaidMode', 'VpaidAllowed', 'CompanionBackfill', 'DisableCustomPlaybackForIOS10Plus', 'Cookiesenabled', 'FeatureFlags'].forEach(k => { Settings.prototype['set' + k] = noop; Settings.prototype['get' + k] = () => null; Settings.prototype['is' + k] = () => false; });
  Settings.CompanionBackfillMode = {}; Settings.VpaidMode = { DISABLED: 0, ENABLED: 1, INSECURE: 2 };
  class Any { setAdWillAutoPlay() {} setAdWillPlayMuted() {} setContinuousPlayback() {} initialize() {} destroy() {} }
  const g = {
    VERSION: '3.600.0', AdDisplayContainer: Any, AdsRequest: Any, AdsRenderingSettings: Any, AdsLoader, AdError, AdErrorEvent, ImaSdkSettings: Settings, settings: new Settings(), CompanionAdSelectionSettings: Any,
    AdEvent: { Type: E('AD_BREAK_READY AD_BUFFERING AD_CAN_PLAY AD_METADATA AD_PROGRESS ALL_ADS_COMPLETED CLICK COMPLETE CONTENT_PAUSE_REQUESTED CONTENT_RESUME_REQUESTED DURATION_CHANGE FIRST_QUARTILE IMPRESSION INTERACTION LINEAR_CHANGED LOADED LOG MIDPOINT PAUSED RESUMED SKIPPABLE_STATE_CHANGED SKIPPED STARTED THIRD_QUARTILE USER_CLOSE VIDEO_CLICKED VIDEO_ICON_CLICKED VOLUME_CHANGED VOLUME_MUTED') },
    AdsManagerLoadedEvent: { Type: { ADS_MANAGER_LOADED: 'adsManagerLoaded' } }, ViewMode: { FULLSCREEN: 'fullscreen', NORMAL: 'normal' }, UiElements: { AD_ATTRIBUTION: 'adAttribution', COUNTDOWN: 'countdown' }, OmidAccessMode: {}, OmidVerificationVendor: {}
  };
  W.google = W.google || {}; W.google.ima = g;
}
/*HẾT IMA*/

for (const s of cfg.s) { const m = s[0].toLowerCase().replace(/\.js$/, ''), n = alias[m] || m.replace(/^trusted-/, '').replace(/^jsonl-/, 'json-'), f = F[alias[n] || n]; if (f) try { f(...s.slice(1)); } catch (e) { /* luật sai không được làm hỏng trang */ } }

/* Một tài liệu JSON, hoặc nhiều tài liệu mỗi dòng một cái; không đổi gì thì trả lại nguyên văn */
function lines(s, P) {
  const one = t => { const o = JSON.parse(t), a = JSON.stringify(o); P.forEach(p => p[1](o)); const b = JSON.stringify(o); return a === b ? t : b; };
  try { return one(s); } catch (e) { if (!/\}\s*\n\s*\{/.test(s)) return s; return s.split('\n').map(t => { try { return t.trim() ? one(t) : t; } catch (x) { return t; } }).join('\n'); }
}

/* Các móc chung, chỉ cài khi có luật dùng đến */
if (pruners.length) {
  const clean = (o, raw) => { for (const p of pruners) p(o, raw); return o; };
  wrap(JSON, 'parse', (f, th, a) => clean(RA(f, th, a), a[0]));
  wrap(Response.prototype, 'json', (f, th, a) => RA(f, th, a).then(o => clean(o)));
}
if (fetchBlock.length || fetchPrune.length || textPrune.length || reqEdit.length) wrap(W, 'fetch', (f, th, a) => {
  let r; try { r = info(a); } catch (e) { return RA(f, th, a); }
  for (const [t, b] of fetchBlock) if (t(r)) { const x = new Response(b, { status: 200 }); try { Object.defineProperty(x, 'url', { value: r.url }); } catch (e) { /* khoá */ } return Promise.resolve(x); }
  if (typeof r.body === 'string') for (const [t, e] of reqEdit) if (t(r)) try { const o = JSON.parse(r.body); e(o); a[1] = { ...a[1], body: JSON.stringify(o) }; } catch (e2) { /* không phải JSON */ }
  const P = fetchPrune.filter(x => x[0](r)), T = textPrune.filter(x => x[0](r) && x[3] !== 2), p = RA(f, th, a);
  if (!P.length && !T.length) return p;
  return p.then(x => x.clone().text().then(s => {
    let n = s; if (P.length) n = lines(s, P);
    T.forEach(y => { n = n.replace(y[1], y[2] || ''); });
    if (n === s) return x; const y = new Response(n, { status: x.status, statusText: x.statusText, headers: x.headers }); Object.defineProperty(y, 'url', { value: x.url }); return y;
  }).catch(() => x));
});
if (xhrBlock.length || xhrPrune.length || textPrune.length) {
  const X = XMLHttpRequest.prototype, meta = new WeakMap();
  wrap(X, 'open', (f, th, a) => { meta.set(th, { method: String(a[0]), url: String(a[1]) }); return RA(f, th, a); });
  wrap(X, 'send', (f, th, a) => {
    const m = meta.get(th); if (!m) return RA(f, th, a); m.body = a[0];
    for (const [t, b] of xhrBlock) if (t(m)) {
      const def = (k, v) => Object.defineProperty(th, k, { configurable: true, value: v });
      setTimeout(() => { def('readyState', 4); def('status', 200); def('statusText', 'OK'); def('responseURL', m.url); def('responseText', b); def('response', th.responseType === 'json' ? (b ? JSON.parse(b) : null) : b); ['readystatechange', 'load', 'loadend'].forEach(e => th.dispatchEvent(new ProgressEvent(e))); }, 1);
      return;
    }
    const P = xhrPrune.filter(x => x[0](m)), T = textPrune.filter(x => x[0](m) && x[3] !== 1);
    if (P.length || T.length) for (const k of ['response', 'responseText']) {
      const d = Object.getOwnPropertyDescriptor(X, k); let last, out;
      Object.defineProperty(th, k, { configurable: true, get() {
        const v = d.get.call(th); if (th.readyState !== 4 || v === last) return v === last && out !== undefined ? out : v; last = v; out = v;
        if (v && typeof v === 'object' && !(v instanceof ArrayBuffer) && !(v instanceof Blob)) P.forEach(x => x[1](v));
        else if (typeof v === 'string') { if (P.length) out = lines(v, P); T.forEach(x => { out = out.replace(x[1], x[2] || ''); }); }
        return out;
      } });
    }
    return RA(f, th, a);
  });
}

/* Ghi lại liên kết người dùng thật sự bấm, để phân biệt với cửa sổ quảng cáo bật theo cú bấm */
W.addEventListener('click', e => { if (!e.isTrusted) return; const a = e.composedPath().find(x => x.nodeName === 'A' && x.href); if (a) { const r = a.getBoundingClientRect(); if (r.width * r.height < innerWidth * innerHeight * .6) br.k(a.href); } }, true);

/* ---------- ẩn phần tử ---------- */
const HIDE = '{display:none!important}';
const styles = [], procs = [];
for (const p of cfg.p) { const m = /^(.*?):style\((.+)\)$/.exec(p); if (m && !PROC(m[1])) styles.push(m[1] + '{' + m[2].replace(/!\s+important/g, '!important') + '}'); else procs.push(p); }
function PROC(s) { return /:(has-text|upward|matches-|remove|min-text-length|xpath|watch-attr|others)/.test(s); }
const off = new Set(cfg.x);
let css = cfg.c.map(s => s + HIDE).join('\n') + '\n' + styles.join('\n');
if (cfg.g) css += '\n' + (off.size ? G.filter(s => !off.has(s)) : G).map(s => s + HIDE).join('\n');
let sheet;
function dress() {
  try {
    if (!sheet) { sheet = new CSSStyleSheet(); sheet.replaceSync(css); }
    if (!D.adoptedStyleSheets.includes(sheet)) D.adoptedStyleSheets = [...D.adoptedStyleSheets, sheet];
  } catch (e) {
    const put = () => { if (!D.getElementById(magic)) { const s = D.createElement('style'); s.id = magic; s.textContent = css; (D.head || D.documentElement).appendChild(s); } };
    D.documentElement ? put() : ready(put);
  }
}
dress(); ready(dress);

/* Bộ chọn mở rộng: .muc:has-text(Quảng cáo):upward(2) */
const OPS = ['has-text', 'upward', 'matches-css', 'matches-css-before', 'matches-css-after', 'matches-path', 'matches-attr', 'min-text-length', 'xpath', 'others', 'remove', 'remove-attr', 'remove-class', 'style', 'watch-attr', 'has', 'if', 'if-not', 'not', 'is'];
function compile(s) {
  const steps = []; let i = 0, from = 0;
  const flush = e => { const c = s.slice(from, e); if (c.trim()) steps.push(['css', c]); };
  while (i < s.length) {
    const c = s[i];
    if (c === '\\') { i += 2; continue; }
    if (c === '"' || c === "'") { const e = s.indexOf(c, i + 1); i = e < 0 ? s.length : e + 1; continue; }
    if (c === '[') { const e = s.indexOf(']', i); i = e < 0 ? s.length : e + 1; continue; }
    const m = c === ':' && /^:([a-z-]+)\(/.exec(s.slice(i, i + 24));
    if (m) {
      let j = i + m[0].length, d = 1, q = '', rx = s[j] === '/' && /has-text|matches|path/.test(m[1]);
      if (rx) { const e = s.slice(j + 1).search(/[^\\]\/[a-z]*\)/); if (e >= 0) { j += e + 2; while (s[j] !== ')') j++; d = 0; j++; } }
      while (j < s.length && d) { const x = s[j]; if (x === '\\') j++; else if (q) { if (x === q) q = ''; } else if ((x === '"' || x === "'") && m[1] !== 'has-text') q = x; else if (x === '(') d++; else if (x === ')') d--; j++; }
      const arg = s.slice(i + m[0].length, j - 1);
      if (OPS.includes(m[1]) && (!['has', 'not', 'is'].includes(m[1]) || PROC(arg))) { flush(i); steps.push([m[1], m[1] === 'has' || m[1] === 'if' || m[1] === 'if-not' || m[1] === 'not' ? compile(arg) : arg]); from = j; }
      i = j; continue;
    }
    i++;
  }
  flush(s.length); return steps;
}
const cssTest = (n, arg, pseudo) => { const k = arg.indexOf(':'); return re(arg.slice(k + 1).trim()).test(getComputedStyle(n, pseudo).getPropertyValue(arg.slice(0, k).trim())); };
function select(steps, root) {
  let nodes = [root], first = true;
  for (const [op, arg] of steps) {
    let next = [];
    if (op === 'css') {
      const c = arg.trim(), rel = /^[>+~]/.test(c) || /^\s/.test(arg);
      if (first) next = root === D ? [...D.querySelectorAll(c)] : [...root.querySelectorAll(':scope ' + c)];
      else if (rel) nodes.forEach(n => next.push(...(/^[+~]/.test(c) ? [...(n.parentElement || D).querySelectorAll(c.replace(/^[+~]\s*/, ''))].filter(x => x !== n && x.parentElement === n.parentElement && (c[0] === '~' ? n.compareDocumentPosition(x) & 4 : n.nextElementSibling === x)) : n.querySelectorAll(':scope ' + c))));
      else next = nodes.filter(n => n.matches && n.matches(c));
    } else if (op === 'has-text') { const t = re(arg.replace(/^"(.*)"$/, '$1')); next = nodes.filter(n => t.test(n.textContent)); }
    else if (op === 'has' || op === 'if') next = nodes.filter(n => select(arg, n).length);
    else if (op === 'if-not' || op === 'not') next = nodes.filter(n => !select(arg, n).length);
    else if (op === 'upward') { const k = +arg; nodes.forEach(n => { let p = n; if (k) for (let j = 0; j < k && p; j++) p = p.parentElement; else p = n.parentElement && n.parentElement.closest(arg); if (p && p !== D.documentElement) next.push(p); }); }
    else if (op === 'matches-css') next = nodes.filter(n => cssTest(n, arg)); else if (op === 'matches-css-before') next = nodes.filter(n => cssTest(n, arg, '::before')); else if (op === 'matches-css-after') next = nodes.filter(n => cssTest(n, arg, '::after'));
    else if (op === 'matches-path') { if (re(arg).test(location.pathname + location.search)) next = nodes; if (first && next.length) { nodes = [root]; continue; } }
    else if (op === 'matches-attr') { const m = /^"?([^"=]+)"?(?:="?(.*?)"?)?$/.exec(arg); if (m) { const a = re(m[1]), v = m[2] === undefined ? null : re(m[2]); next = nodes.filter(n => n.attributes && [...n.attributes].some(x => a.test(x.name) && (!v || v.test(x.value)))); } }
    else if (op === 'min-text-length') next = nodes.filter(n => n.textContent.length >= +arg);
    else if (op === 'xpath') nodes.forEach(n => { const r = D.evaluate(arg, n, null, 6, null); for (let j = 0; j < r.snapshotLength; j++) if (r.snapshotItem(j).nodeType === 1) next.push(r.snapshotItem(j)); });
    else if (op === 'watch-attr') next = nodes;
    else return [];
    nodes = [...new Set(next)]; first = false;
    if (!nodes.length) return nodes;
  }
  return nodes;
}
const tasks = procs.map(p => { try { const s = compile(p), l = s[s.length - 1]; const act = l && /^(remove|remove-attr|remove-class|style)$/.test(l[0]) ? s.pop() : null; return s.length ? [s, act] : null; } catch (e) { return null; } }).filter(Boolean);
if (tasks.length) {
  const run = () => tasks.forEach(([s, act]) => { let l; try { l = select(s, D); } catch (e) { return; }
    l.forEach(n => { if (n === D || !n.style) return;
      if (!act) n.style.setProperty('display', 'none', 'important'); else if (act[0] === 'remove') n.remove();
      else if (act[0] === 'remove-attr') [...n.attributes].forEach(a => re(act[1]).test(a.name) && n.removeAttribute(a.name)); else if (act[0] === 'remove-class') [...n.classList].forEach(c => re(act[1]).test(c) && n.classList.remove(c));
      else act[1].split(';').forEach(d => { const k = d.indexOf(':'); if (k > 0) n.style.setProperty(d.slice(0, k).trim(), d.slice(k + 1).replace(/!\s*important/, '').trim(), 'important'); }); }); });
  ready(run); watch(run);
}

/* Khung quảng cáo bị chặn để lại ô trống: thu gọn luôn */
const seen = new WeakSet();
const collapse = () => D.querySelectorAll('iframe[src]').forEach(f => { if (seen.has(f)) return; seen.add(f); const u = f.src; if (/^https?:/.test(u) && !u.startsWith(location.origin + '/') && br.f(u)) f.style.setProperty('display', 'none', 'important'); });
ready(collapse); watch(() => { dress(); collapse(); });
})();

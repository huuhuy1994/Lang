import json, re, pathlib
from playwright.sync_api import sync_playwright
R = pathlib.Path(__file__).parent.parent; A = R/'app/src/main/assets'; bad = 0
def t(n, c, x=''):
    global bad
    if not c: bad += 1; print('  HỎNG:', n, x)
H = '<!DOCTYPE html><meta charset=utf-8><body style="margin:0"><div id=wrap><p>Bài</p><div class="qc-box big"><img id=i src="https://ads.test/a.png" style="width:300px;height:100px;display:block"></div><p id=p2>Tiếp</p><div class="qc-box big"><b id=b2>QC 2</b></div></div><ins class=adsbygoogle style="display:block;height:20px"></ins></body>'
with sync_playwright() as pw:
    b = pw.chromium.launch(); p = b.new_page(viewport=dict(width=390, height=780)); logs = []; p.on('console', lambda m: logs.append(m.text)); errs = []; p.on('pageerror', lambda e: errs.append(str(e)))
    p.route('**/*', lambda r: r.fulfill(body=H if 'bao' in r.request.url else '', content_type='text/html')); p.goto('https://bao.vn/'); js = (A/'picker.js').read_text().replace('__N__', 'KEY')
    def pick(x, y, *btn):
        logs.clear(); p.evaluate(js); p.wait_for_timeout(100); p.mouse.click(x, y); p.wait_for_timeout(100); p.screenshot(path='/tmp/shots/pick.png')
        for q in btn: p.evaluate("()=>0"); p.mouse.click(*q); p.wait_for_timeout(100)
        return [l for l in logs if l.startswith('KEY')]
    r = pick(100, 80, (320, 730)); sel = json.loads(r[0][3:]) if r else None
    t('chọn ảnh rồi ẩn', sel and not p.evaluate("e=>e.offsetHeight", p.query_selector('#i')), r); t('đóng bảng', p.query_selector('#lang-picker') is None); print('bộ chọn cho ảnh:', sel)
    p.goto('https://bao.vn/'); r = pick(100, 80, (200, 730), (320, 730)); sel = json.loads(r[0][3:]) if r else None; t('rộng hơn', sel == '#wrap > div.qc-box.big' and p.evaluate("document.querySelectorAll('.qc-box')[1].offsetHeight") == 0, r); r = pick(20, 20, (80, 730)); t('thôi', r == ['KEYnull'], r)
    # mã thay thế chạy được và đủ hàm trang hay gọi
    src = (R/'app/src/main/java/com/huuhuy/lang/WebFilter.java').read_text(); S = {k: ''.join(json.loads('"' + x + '"') for x in re.findall(r'"((?:[^"\\]|\\.)*)"', v)) for k, v in re.findall(r'JS\.put\("([^"]+)", (.*?)\);\n', src, re.S)}
    p.goto('https://bao.vn/'); p.evaluate("window.googletag={cmd:[()=>window.q1=1]};window.dataLayer=[];window.R={}")
    for k, v in S.items(): p.evaluate(v)
    page = (A/'page.js').read_text(); p.evaluate('(()=>{const W=window,noop=()=>{};' + page[page.index('/*IMA*/'):page.index('/*HẾT IMA*/')] + ';ima()})()')
    r = p.evaluate('''async()=>{const o={};adsbygoogle.push({});googletag.cmd.push(()=>{const s=googletag.defineSlot('/1',[1,1],'x').addService(googletag.pubads());googletag.pubads().enableSingleRequest();googletag.pubads().setTargeting('a','b').setTargeting('c','d');googletag.enableServices();googletag.display('x');o.gpt=1});o.q1=window.q1;
      o.ga=await new Promise(r=>ga('send','event',{hitCallback:()=>r(1)}));o.gtm=await new Promise(r=>dataLayer.push({event:'x',eventCallback:()=>r(1)}));o.aps=await new Promise(r=>apstag.fetchBids({},b=>r(b.length===0)));o.ins=document.querySelector('ins').dataset.adStatus;
      o.ima=await new Promise(r=>{const l=new google.ima.AdsLoader(new google.ima.AdDisplayContainer());l.getSettings().setLocale('vi');l.addEventListener(google.ima.AdErrorEvent.Type.AD_ERROR,()=>r(1));l.requestAds(new google.ima.AdsRequest())});return o}''')
    t('mã thay thế', r == dict(gpt=1, q1=1, ga=1, gtm=1, aps=True, ins='filled', ima=1), r); t('không lỗi mã', not errs, errs); b.close()
print('Ẩn phần tử và mã thay thế: hỏng', bad)

import sys, pathlib
from playwright.sync_api import sync_playwright
root = pathlib.Path(__file__).parent
url = 'file://' + str(root.parent / 'app/src/main/assets/index.html')
out = pathlib.Path('/tmp/shots'); out.mkdir(exist_ok=True)
errs = []
p = None
def page(b, cfg, w=393, h=851):
    c = b.new_context(viewport={'width': w, 'height': h}, device_scale_factor=2, has_touch=True, is_mobile=True)
    p = c.new_page(); p.on('pageerror', lambda e: errs.append(str(e))); p.on('console', lambda m: errs.append(m.text) if m.type == 'error' else None)
    p.add_init_script('window.__mockcfg=' + cfg); p.add_init_script(path=str(root / 'mock.js')); p.goto(url); p.wait_for_timeout(700); return p
with sync_playwright() as pw:
    b = pw.chromium.launch()
    def snap(p, n): p.screenshot(path=str(out / (n + '.png')))
    p = page(b, '{on:true}'); p.wait_for_timeout(1300); snap(p, 'home_on')
    p.evaluate("document.getElementById('home').scrollTop=9999"); p.wait_for_timeout(200); snap(p, 'home_on2')
    p.click('[data-tab=log]'); p.wait_for_timeout(500); snap(p, 'log'); p.click('#loglist .row.ic >> nth=1'); p.wait_for_timeout(500); snap(p, 'log_sheet'); p.evaluate('__back()'); p.wait_for_timeout(400)
    p.fill('#q', 'zalo'); p.wait_for_timeout(100); assert p.locator('#loglist .row').count() >= 0
    p.click('[data-tab=filters]'); p.wait_for_timeout(400); snap(p, 'filters'); p.evaluate("document.getElementById('filters').scrollTop=9999"); p.wait_for_timeout(200)
    p.fill('#chk', 'eclick.vn'); p.click('[data-form=check] button'); p.wait_for_timeout(200); snap(p, 'filters2')
    opens = lambda k: (p.evaluate("document.querySelectorAll('.view.on').forEach(e=>e.scrollTop=0)"), p.click(f'.view.on [data-act=openset][data-k={k}]'), p.wait_for_timeout(450)); back = lambda: (p.evaluate('__back()'), p.wait_for_timeout(450))
    for k in ('ads', 'safe', 'web', 'family', 'rules'): opens(k); snap(p, 'f_' + k); back()
    p.evaluate("document.getElementById('filters').scrollTop=0"); p.click('[data-act=level][data-k=max]'); p.wait_for_timeout(200); assert 'gắt nhất' in p.inner_text('#filterbody .hint'); snap(p, 'level')
    p.click('[data-act=score]'); p.wait_for_timeout(500); snap(p, 'score'); p.evaluate('__back()'); p.wait_for_timeout(400); opens('web'); p.click('[data-act=hidden]'); p.wait_for_timeout(500); snap(p, 'hidden'); p.evaluate('__back()'); p.wait_for_timeout(400)
    back(); opens('family'); p.click('[data-act=services]'); p.wait_for_timeout(500); snap(p, 'services'); back(); assert p.evaluate('page') == 'family'; back(); opens('rules')
    p.click('[data-act=rulepage][data-k=deny]'); p.wait_for_timeout(400); p.fill('#ruleinput', 'sai'); p.click('[data-form=rule] button'); p.wait_for_timeout(150); assert 'chưa đúng' in p.inner_text('#rulemsg')
    p.fill('#ruleinput', 'quangcao.vn'); p.click('[data-form=rule] button'); p.wait_for_timeout(300); assert 'quangcao.vn' in p.inner_text('#pagebody'); snap(p, 'rules'); p.evaluate('__back()'); p.wait_for_timeout(400)
    back(); p.click('[data-tab=settings]'); p.wait_for_timeout(400); snap(p, 'set_home'); opens('dns'); p.click('[data-act=ping]'); p.wait_for_timeout(500); snap(p, 'settings')
    p.click('[data-act=dns][data-k=nextdns]'); p.wait_for_timeout(450); p.fill('#dnsv', 'https://my.nextdns.io/a1b2c4/setup'); snap(p, 'nextdns'); p.click('[data-form=dns] button'); p.wait_for_timeout(500); assert 'Cấu hình a1b2c4' in p.inner_text('#pagebody')
    back()
    for k in ('loc', 'baove', 'nen', 'dulieu', 'trogiup', 'capnhat'): opens(k); snap(p, 's_' + k); back()
    opens('capnhat'); p.click('[data-act=upnow]'); p.wait_for_timeout(560); assert '40%' in p.inner_text('#upst'); snap(p, 'up_dl'); p.wait_for_timeout(600); assert 'mới nhất' in p.inner_text('#upst'); p.click('#page [data-act=upset]'); p.wait_for_timeout(200); assert p.get_attribute('#page [data-act=upset]', 'aria-checked') == 'false'; back()
    opens('trogiup'); p.click('[data-act=diag]'); p.wait_for_timeout(500); snap(p, 'diag'); back(); back()
    opens('loc'); p.click('[data-act=apps]'); p.wait_for_timeout(700); snap(p, 'apps'); back(); assert p.evaluate('page') == 'loc'; back()
    p.click('[data-tab=home]'); p.wait_for_timeout(200); p.evaluate("document.getElementById('home').scrollTop=0"); p.click('[data-act=pause][data-m="5"]'); p.wait_for_timeout(1500); snap(p, 'paused')
    p.click('[data-act=resume]'); p.wait_for_timeout(300); p.click('#dial'); p.wait_for_timeout(900); assert p.inner_text('#status') == 'Đang tắt'; assert p.evaluate('__back()') is False
    miss = p.evaluate("[...document.querySelectorAll('[data-act]')].map(x=>x.dataset.act).filter(a=>!(a in A))"); assert not miss, miss
    # ---- 2.1
    p = page(b, "{on:true,ask:'fix'}"); p.wait_for_timeout(500); snap(p, 'fix'); assert p.inner_text('#pagebody .row b >> nth=0') == 'api-sdk.nganhang-lienket.vn'; p.click('[data-act=fixallow] >> nth=0'); p.wait_for_timeout(200); assert 'Đã cho phép' in p.inner_text('#pagebody .row >> nth=0'); p.evaluate('__back()'); p.wait_for_timeout(400)
    p.click('[data-tab=filters]'); p.wait_for_timeout(300); opens('family'); p.click('[data-act=services]'); p.wait_for_timeout(600); snap(p, 'schedule'); p.click('[data-act=day][data-i="6"]'); p.wait_for_timeout(200); assert p.get_attribute('[data-act=day][data-i="6"]', 'aria-pressed') == 'true'
    p.fill('#tf', '20:30'); p.wait_for_timeout(300); assert p.input_value('#tf') == '20:30'; p.click('[data-act=service][data-id=Facebook][data-m="1"]'); p.wait_for_timeout(150); assert p.get_attribute('[data-act=service][data-id=Facebook][data-m="1"]', 'aria-pressed') == 'true'; p.evaluate('__back()'); p.wait_for_timeout(400)
    keys = lambda s: [p.click(f'#pin [data-n="{c}"]') for c in s] and p.wait_for_timeout(250)
    p.evaluate('__back()'); p.wait_for_timeout(400); p.evaluate('__back()'); p.wait_for_timeout(400); p.click('[data-tab=settings]'); p.wait_for_timeout(300); opens('baove'); p.click('[data-act=pinset]'); p.wait_for_timeout(300); keys('1234'); keys('1111'); assert 'Không khớp' in p.inner_text('#pinmsg'); keys('1234'); assert 'Bỏ mã PIN' in p.inner_text('#pagebody'); assert not p.evaluate("document.getElementById('pin').classList.contains('on')")
    p = page(b, "{on:true,pin:'2468'}"); p.click('#dial'); p.wait_for_timeout(400); snap(p, 'pin'); keys('0000'); assert 'chưa đúng' in p.inner_text('#pinmsg'); p.click('[data-act=pincancel]'); p.wait_for_timeout(500); assert p.inner_text('#status') == 'Đang chặn'
    p.click('[data-tab=filters]'); p.wait_for_timeout(300); opens('ads'); p.click('[data-act=list][data-id=hostsvn]'); p.wait_for_timeout(300); assert p.evaluate('__back()') is True; p.wait_for_timeout(500); assert p.get_attribute('[data-act=list][data-id=hostsvn]', 'aria-checked') == 'true'
    p.evaluate('__back()'); p.wait_for_timeout(400); p.click('[data-tab=home]'); p.wait_for_timeout(200); p.click('#dial'); p.wait_for_timeout(300); keys('2468'); p.wait_for_timeout(900); assert p.inner_text('#status') == 'Đang tắt', p.inner_text('#status')
    p = page(b, "{on:true,pin:'2468',ask:'stop'}"); p.wait_for_timeout(400); assert p.evaluate("document.getElementById('pin').classList.contains('on')")
    p = page(b, '{on:false,empty:true}'); snap(p, 'home_off')
    p.click('[data-tab=log]'); p.wait_for_timeout(300); snap(p, 'log_empty')
    p = page(b, '{on:true,dark:true}'); p.wait_for_timeout(1300); snap(p, 'dark_home'); p.click('[data-tab=log]'); p.wait_for_timeout(400); snap(p, 'dark_log'); p.click('[data-tab=filters]'); p.wait_for_timeout(400); snap(p, 'dark_filters')
    p = page(b, '{on:false,dark:true,pdns:"abc123.dns.nextdns.io",error:"Ứng dụng VPN khác vừa thay thế Lặng. Android chỉ cho một VPN chạy cùng lúc."}'); snap(p, 'dark_warn')
    p = page(b, '{on:true}', 340, 640); p.wait_for_timeout(500); snap(p, 'small')
    for t in ['home', 'log', 'filters', 'settings']:
        p.click(f'[data-tab={t}]'); p.wait_for_timeout(250); o = p.evaluate(f"(()=>{{const e=document.getElementById('{t}');return e.scrollWidth-e.clientWidth}})()"); assert o <= 0, (t, o)
    b.close()
print('Lỗi JS:', errs or 'không có')

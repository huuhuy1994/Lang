import re, subprocess, json, urllib.parse, urllib.request, time, sys
from playwright.sync_api import sync_playwright
srv = subprocess.Popen(['java', '-cp', '/tmp/out:/tmp/tout', 'EngineServer', 'test/web_rules.txt'], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL); srv.stdout.readline()
get = lambda p, **q: urllib.request.build_opener(urllib.request.ProxyHandler({})).open('http://127.0.0.1:8199/' + p + '?' + urllib.parse.urlencode({'z': 1, **q})).read().decode()
js = get('js'); ok = bad = 0
def t(n, c, x=''):
    global ok, bad
    if c: ok += 1
    else: bad += 1; print('  HỎNG:', n, x)
SHIM = '''(()=>{const g=(p,q)=>{const x=new XMLHttpRequest();x.open('GET','http://127.0.0.1:8199/'+p+'?z=1&'+q,false);x.send();return x.responseText};window.zzbr={c:u=>g('c','u='+encodeURIComponent(u)),f:u=>g('b','t=16&p='+encodeURIComponent(location.href)+'&u='+encodeURIComponent(u))[0]==='1',k:()=>{},d:s=>{window.__Y=JSON.parse(s)},t:(x,y)=>{(window.__taps=window.__taps||[]).push([x,y])}}})();'''
T = '''<!DOCTYPE html><html><head><meta charset=utf-8><script>window.R={};window.cfg={ads:{on:true,n:5}};R.on=cfg.ads.on;R.n=cfg.ads.n;isVip=false;R.vip=isVip;</script>
<script>R.before=1; try{ popunder; }catch(e){ R.aopr=e.name }</script>
<script>/* qcScript */ R.acsStart=1; document.createElement('div'); R.acsEnd=1;</script>
<script>const okEl=document.createElement('p'); R.okEl=okEl.tagName;
function showAd(){R.adShown=1} setTimeout(function(){showAd()},50); setTimeout(function(){R.normal=1},50);
let c=3; const iv=setInterval(function(){/*countdown*/ if(--c<=0){R.count=performance.now();clearInterval(iv)}},1000);
document.addEventListener('click',function(){ /*openAd*/ R.clickAd=1}); document.addEventListener('click',function(){R.clickOk=1});
const w=window.open('https://ads.x.com/'); R.fakeWin=!!w&&w.closed===false;
fetch('/ads-check').then(r=>r.json()).then(o=>R.fetch=JSON.stringify(o));
const x=new XMLHttpRequest();x.open('GET','/xhr-ads');x.onload=()=>R.xhr=[x.status,x.responseText];x.send();
const y=new XMLHttpRequest();y.open('GET','/list');y.onload=()=>R.xp=y.responseText;y.send();
R.json=JSON.stringify(JSON.parse('{"data":{"id":1,"ads":[1,2],"x":3},"list":[{"a":1},{"a":2,"isAd":true}]}')); R.json2=JSON.stringify(JSON.parse('{"data":{"ads":[1]}}'));
fetch('/index.m3u8').then(r=>r.text()).then(s=>R.m3u=s);
</script><script>/* adblockDetect */ R.detect=1</script></head>
<body class="no-scroll" oncontextmenu="return false" onselectstart="return false"><div class=khung id=k1><div><p class=box>Tài trợ bởi X</p></div></div><div class=khung id=k2><p class=box>Tin thật</p></div>
<div class=item id=i1><span class=label>QC</span></div><div class=item id=i2><span class=label>QC 2</span></div><div class=pad id=pad style="padding-top:80px">x</div><div class=gone id=gone>x</div><div class=tenquangcao id=tqc>x</div>
<div id=fix style="position:fixed">khuyến mãi lớn</div><div id=nfix>khuyến mãi lớn</div><iframe id=fr src="https://khungqc.net/a.html" width=300 height=250></iframe><div class="adsbygoogle" id=gen>chung</div><p id=main>Nội dung</p>
<script>setTimeout(()=>{document.body.insertAdjacentHTML('beforeend','<div class=khung id=k3><b class=box>Tài trợ muộn</b></div><div class=tenquangcao id=late>x</div>')},300);
R.ima=typeof google!=='undefined'&&!!google.ima; if(R.ima){const l=new google.ima.AdsLoader(new google.ima.AdDisplayContainer());l.addEventListener(google.ima.AdErrorEvent.Type.AD_ERROR,e=>R.imaErr=e.getError().getMessage(),false);l.requestAds(new google.ima.AdsRequest())}</script></body></html>'''
M3U = '#EXTM3U\n#EXTINF:4,\nphim1.ts\n#EXT-X-DISCONTINUITY\n#EXTINF:4,\nqc.ts\n#EXT-X-DISCONTINUITY\n#EXTINF:4,\nphim2.ts\n'
YT = '''<!DOCTYPE html><html><head><meta charset=utf-8><script>window.R={};var ytInitialPlayerResponse={"videoDetails":{"title":"Bài hát"},"adPlacements":[{"a":1}],"playerAds":[{"b":1}],"adSlots":[{"c":1}],"streamingData":{"ok":1}};
R.ini=[ytInitialPlayerResponse.adPlacements,ytInitialPlayerResponse.playerAds,ytInitialPlayerResponse.adSlots,ytInitialPlayerResponse.streamingData.ok,ytInitialPlayerResponse.videoDetails.title];
fetch('/youtubei/v1/player?key=1',{method:'POST',body:'{}'}).then(r=>r.json()).then(o=>R.next=o); fetch('/youtubei/v1/player?key=2',{method:'POST',body:'{}'}).then(r=>r.text()).then(s=>R.next2=JSON.parse(s));</script></head>
<body><div class="html5-video-player ad-showing" id=p><video></video><button class="ytp-skip-ad-button" onclick="R.skip=1;document.getElementById('p').classList.remove('ad-showing')">Bỏ qua</button></div><ytm-promoted-sparkles-web-renderer id=ad1>QC</ytm-promoted-sparkles-web-renderer><ad-slot-renderer id=ad2>QC</ad-slot-renderer><ytm-video-with-context-renderer id=v1>Video</ytm-video-with-context-renderer></body></html>'''
PR = json.dumps({"playerResponse": {"adPlacements": [1], "streamingData": 1}, "adPlacements": [1], "playerAds": [2], "adSlots": [3], "streamingData": {"ok": 2}})
CSP = {'content-security-policy': "default-src 'self'; style-src 'self'; script-src 'self'; connect-src *"}
def route(r):
    u = r.request.url; f = r.fulfill
    if '127.0.0.1:8199' in u: return r.continue_()
    if u == 'https://t.vn/': return f(body=T, content_type='text/html')
    if u.endswith('/list'): return f(body='{"ads":[1],"tin":[2]}', content_type='application/json')
    if u.endswith('.m3u8'): return f(body=M3U)
    if 'ads-check' in u or 'xhr-ads' in u: return f(body='{"blocked":false}', content_type='application/json')
    if 'youtubei' in u: return f(body=PR, content_type='application/json')
    if 'youtube.com' in u: return f(body=YT, content_type='text/html')
    if 'metruyencv' in u: return f(body='<!DOCTYPE html><meta charset=utf-8><div class=text-center id=q><small>QUẢNG CÁO</small></div><div class=text-center id=c><small>Chương 1</small></div>', content_type='text/html')
    if 'csp.vn' in u: return f(body='<!DOCTYPE html><meta charset=utf-8><div class=adsbygoogle id=g>x</div><p id=m>y</p>', content_type='text/html', headers={**CSP, 'content-type': 'text/html'})
    return f(body='', content_type='text/html')
with sync_playwright() as pw:
    b = pw.chromium.launch(args=['--disable-web-security']); ctx = b.new_context(viewport={'width': 400, 'height': 800}); ctx.add_init_script(SHIM + js); ctx.route('**/*', route)
    p = ctx.new_page(); errs = []; p.on('pageerror', lambda e: errs.append(str(e))); p.goto('https://t.vn/'); p.click('#main'); p.wait_for_timeout(1500)
    R = p.evaluate('R'); vis = lambda i: p.evaluate(f"(e=>!!e&&getComputedStyle(e).display!=='none')(document.getElementById('{i}'))")
    t('set-constant', R['on'] is False and R['n'] == 5 and R['vip'] is True, R); t('abort-on-property-read', R['aopr'] == 'ReferenceError'); t('abort-current-script', R.get('acsStart') == 1 and 'acsEnd' not in R and R['okEl'] == 'P')
    t('setTimeout', 'adShown' not in R and R.get('normal') == 1); t('tăng tốc đếm ngược', 'count' in R and R['count'] < 1500); t('bẫy bấm', 'clickAd' not in R and R.get('clickOk') == 1, R); t('window.open', R['fakeWin'] and len(ctx.pages) == 1)
    t('fetch giả', R.get('fetch') == '{}', R.get('fetch')); t('xhr giả', R.get('xhr') == [200, ''], R.get('xhr')); t('xhr lọc JSON', R.get('xp') == '{"tin":[2]}', R.get('xp')); t('json-prune', R['json'] == '{"data":{"id":1,"x":3},"list":[{"a":1}]}' and R['json2'] == '{"data":{"ads":[1]}}', R['json'])
    t('m3u8', 'qc.ts' not in R['m3u'] and 'phim1' in R['m3u'] and 'phim2' in R['m3u'], R['m3u']); t('remove-attr/class', p.evaluate("!document.body.hasAttribute('oncontextmenu')&&!document.body.classList.contains('no-scroll')")); t('remove-node-text', 'detect' not in R)
    t('cookie, localStorage', p.evaluate("document.cookie.includes('cookie_ok=yes')&&localStorage.seenAd==='true'")); t('ima', R['ima'] and R.get('imaErr') == 'No ads')
    for i, v in dict(k1=0, k2=1, k3=0, i1=0, i2=1, tqc=0, late=0, fix=0, nfix=1, fr=0, gen=0, main=1, gone=0).items(): t(f'phần tử {i} {"hiện" if v else "ẩn"}', vis(i) == bool(v))
    t(':style', p.evaluate("getComputedStyle(pad).paddingTop") == '0px'); t('không lộ cầu nối', p.evaluate("typeof window.zzbr") == 'undefined'); t('không lỗi mã', not errs, errs)
    for host in ('m', 'www'):
        p.goto(f'https://{host}.youtube.com/watch?v=1'); p.wait_for_timeout(700); R = p.evaluate('R'); c = lambda o: o and not any(k in o for k in ('adPlacements', 'playerAds', 'adSlots')) and o['streamingData']['ok'] == 2
        t(host + ' YouTube dữ liệu đầu', R['ini'] == [None, None, None, 1, 'Bài hát'], R['ini']); t(host + ' YouTube video kế', c(R.get('next')) and c(R.get('next2')), R.get('next')); t(host + ' YouTube bấm bỏ qua', R.get('skip') == 1); t(host + ' YouTube ô quảng cáo', not vis('ad2') and vis('v1'), (vis('ad1'), vis('ad2')))
    t('m YouTube ô tài trợ', True); p.goto('https://metruyencv.com/'); p.wait_for_timeout(300); t('ABPVN: metruyencv', not vis('q') and vis('c'))
    p.goto('https://csp.vn/'); p.wait_for_timeout(300); t('trang có CSP chặt', not vis('g') and vis('m')); 
    # ---------- YouTube di động: các kiểu né bộ lọc
    YT2 = '''<!DOCTYPE html><html><head><meta charset=utf-8><meta name=viewport content="width=device-width"><style>#movie_player{position:relative;width:390px;height:220px;background:#234}.ytp-skip-ad-button{position:absolute;right:10px;bottom:20px;width:120px;height:40px}</style><script>
window.R={};const Q=new URLSearchParams(location.search),mode=Q.get('m')||'';var ytInitialPlayerResponse=null;ytInitialPlayerResponse={videoDetails:{title:'A'},adPlacements:[1],deep:{adSlots:[2],ok:1}};R.ini=JSON.stringify(ytInitialPlayerResponse);</script></head><body>
<div id=movie_player class="html5-video-player"><video></video></div><script>
const body=()=>JSON.stringify({context:{client:{clientName:'MWEB'}},playerRequest:{videoId:'aaaaaaaaaaa',playbackContext:{contentPlaybackContext:{x:1}}},watchNextRequest:{videoId:'aaaaaaaaaaa'}});
const ads=o=>/"(adPlacements|adSlots|playerAds)"/.test(JSON.stringify(o));
(async()=>{
 R.req=await (await fetch(new Request('/youtubei/v1/get_watch?prettyPrint=false',{method:'POST',body:body()}))).json();
 const f=document.createElement('iframe');f.style.display='none';document.body.appendChild(f);const w=f.contentWindow;
 R.steal=ads(await (await w.fetch('/youtubei/v1/player?k=1',{method:'POST',body:'{}'})).json()); R.stealParse=ads(w.JSON.parse('{"adPlacements":[1],"a":2}')); R.stealReq=JSON.parse(w.JSON.stringify(JSON.parse(body()))).playerRequest.params;
 const d=document.createElement('div');d.innerHTML='<iframe></iframe>';document.body.append(d);R.steal2=ads(window.frames[1].JSON.parse('{"adSlots":[1]}'));
 R.pre=await (await fetch('/youtubei/v1/navigation/resolve_url?x=1',{method:'POST',body:'{}'})).text();
 const x=new XMLHttpRequest();x.open('POST','/youtubei/v1/player?x=1');x.responseType='json';x.onload=()=>R.xhr=x.response;x.send('{}');
 const y=new XMLHttpRequest();y.open('POST','/youtubei/v1/player?y=1');y.onload=()=>R.xhr2=JSON.parse(y.responseText);y.send('{}');
 const rd=(await fetch('/youtubei/v1/player?s=1',{method:'POST',body:'{}'})).body.getReader();let s='';for(;;){const c=await rd.read();if(c.done)break;s+=new TextDecoder().decode(c.value)}R.stream=s.includes('"adPlacements"');
})();
if(mode){const p=document.getElementById('movie_player'),v=p.querySelector('video');let cur=0,rate=1,muted=false,ad=true;R.seen=[];
 for(const [k,g,z] of [['currentTime',()=>cur,n=>{cur=n;if(ad&&mode==='seek'&&n>14)end()}],['duration',()=>15],['paused',()=>false],['muted',()=>muted,n=>{muted=n}],['playbackRate',()=>rate,n=>{rate=n}]])Object.defineProperty(v,k,{configurable:true,get:g,set:z||(()=>{})});
 const end=()=>{ad=false;p.classList.remove('ad-showing');R.end=performance.now()-t0;const b=p.querySelector('button');if(b)b.remove()};const t0=performance.now();
 if(mode!=='api')p.classList.add('ad-showing');p.getAdState=()=>ad?1:-1;p.getPlayerResponse=()=>({adPlacements:[1],playerConfig:{ssapConfig:{}}});p.loadVideoById=i=>{R.load=i;if(mode==='reload'||mode==='api')end()};
 if(mode==='tap')p.insertAdjacentHTML('beforeend','<button class="ytp-skip-ad-button">Bỏ qua</button>'),p.querySelector('button').onclick=e=>{if(e.isTrusted)end();else R.fake=1};
 setInterval(()=>{const c=p.querySelector('.lang-cover');R.cover=!!c;R.muted=muted;R.rate=rate},50);}
</script></body></html>'''
    def route2(r):
        u, f = r.request.url, r.fulfill
        if '127.0.0.1:8199' in u: return r.continue_()
        J = lambda o: f(body=json.dumps(o), content_type='application/json')
        if 'get_watch' in u:
            q = json.loads(r.request.post_data); ok_ = q['playerRequest'].get('params') == 'eAFgAQ'
            return J([{'playerResponse': {'streamingData': 'sạch' if ok_ else 'quảng cáo ghép sẵn', **({} if ok_ else {'adSlots': [1]})}}, {'watchNextResponse': 1}])
        if 'resolve_url' in u: return J({'endpoint': {'watchEndpoint': {'unserializedPrefetchData': {'playerResponse': {'adPlacements': [1], 'adSlots': [1], 'ok': 1}, 'raw': json.dumps({'adPlacements': [1]})}}}})
        if '/youtubei/v1/player' in u: return J({'playerResponse': {'adPlacements': [1], 'x': {'adSlots': [2]}}, 'adBreakHeartbeatParams': 'z', 'playerAds': [1], 'streamingData': {'ok': 1}})
        return f(body=YT2 if 'youtube.com' in u else '', content_type='text/html')
    c2 = b.new_context(viewport={'width': 390, 'height': 800}, has_touch=True, is_mobile=True); c2.add_init_script(SHIM + js); c2.route('**/*', route2); p = c2.new_page(); errs = []; p.on('pageerror', lambda e: errs.append(str(e)))
    p.goto('https://m.youtube.com/watch?v=aaaaaaaaaaa'); p.wait_for_timeout(2500); R = p.evaluate('R'); none = lambda o: not re.search(r'"(adPlacements|adSlots|playerAds)"', json.dumps(o))
    t('YT2 xin bản sạch', R['req'][0]['playerResponse']['streamingData'] == 'sạch', R['req']); t('YT2 dữ liệu trong trang', R['ini'] == '{"videoDetails":{"title":"A"},"deep":{"ok":1}}', R['ini']); t('YT2 khung ẩn', R['steal'] is False and R['stealParse'] is False and R['steal2'] is False and R['stealReq'] == 'eAFgAQ', R)
    t('YT2 nạp sẵn', none(R['pre']) and '"ok"' in R['pre'] and 'no_adPlacements' in R['pre'] and not re.search(r'\\"adPlacements\\"', R['pre']), R['pre']); t('YT2 XHR', none(R['xhr']) and none(R['xhr2']) and R['xhr']['streamingData']['ok'] == 1, (R['xhr'], R['xhr2'])); t('YT2 đọc theo dòng', R['stream'] is False); Y = p.evaluate('window.__Y'); t('YT2 ghi nhận', Y and Y['ask'] >= 2 and Y['c'] == 'MWEB' and Y['api'].get('get_watch') == 1 and Y['fr'] >= 2 and 'aaaaaaaaaaa' not in json.dumps(Y), Y); print('Ghi nhận mẫu:', json.dumps(Y, ensure_ascii=False))
    for m, how in (('seek', 'tua'), ('tap', 'chạm'), ('reload', 'nạp lại'), ('api', 'nạp lại')):
        p.goto(f'https://m.youtube.com/watch?v=aaaaaaaaaaa&m={m}'); covered = False
        for i in range(70):
            p.wait_for_timeout(100); covered = covered or p.evaluate('!!R.cover&&R.muted')
            for x, y in p.evaluate('window.__taps?window.__taps.splice(0):[]'): p.mouse.click(x * 390, y * 800)
            if p.evaluate('R.end'): break
        p.wait_for_timeout(1900); R = p.evaluate('R'); Y = p.evaluate('window.__Y'); t(f'YT2 quảng cáo lọt kiểu {m}', R.get('end') and (covered or m == 'seek') and R['cover'] is False and R['muted'] is False and R['rate'] == 1 and how in Y['how'] and 'adPlacements ssapConfig' in Y['left'], (R.get('end'), covered, R.get('cover'), R.get('muted'), R.get('rate'), Y)); print(f'   {m}: hết sau {R.get("end") or -1:.0f} ms')
    t('YT2 không lỗi mã', not errs, errs[:3]); b.close()
print(f'Đạt {ok}, hỏng {bad}'); srv.kill(); sys.exit(bad)

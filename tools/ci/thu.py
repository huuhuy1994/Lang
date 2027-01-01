from drv import *
PKG="com.huuhuy.lang"
L=["Chặn","Nhật ký","Bộ lọc","Cài đặt"]
def dockpts():
    h=size()[1]; ns=nodes(); pts={}
    for l in L:
        c=[n for n in ns if (n.get("text")==l or n.get("content-desc")==l) and box(n)[1]>h*.8]
        if c: pts[l]=center(c[-1])
    return pts
try:
    quiet(); say(adb("install","-r","-g","/tmp/out/app.apk",timeout=300)); say(sh("dumpsys package com.google.android.webview | grep versionName | head -1"))
    sh(f"appops set {PKG} ACTIVATE_VPN allow"); w,h=size()
    sh("cmd uimode night yes"); d=int(re.findall(r"(\d+)",sh("wm density"))[-1])/160; y=int(h-(24+8+31)*d)
    sh(f"am start -n {PKG}/.MainActivity"); time.sleep(75); tap("Đóng",exact=True,need=False)
    for mode,tag in (("yes","toi"),("no","sang")):
        sh(f"cmd uimode night {mode}"); sh(f"am force-stop {PKG}"); time.sleep(2); sh("logcat -b crash -c")
        sh(f"am start -a android.intent.action.VIEW -d https://example.com -n {PKG}/.BrowserActivity"); time.sleep(15); shot(f"{tag}_1")
        for k,(n,x) in enumerate((("trinhdon",43),("khien",95),("tab",w/d-43),("go",w/d*.5))):
            sh(f"input tap {int(x*d)} {y}"); shot(f"{tag}_{n}_a",2.5); shot(f"{tag}_{n}_b",5)
            if n=="go": sh("input text vnexpress"); shot(f"{tag}_go_c",3); sh("input keyevent 4"); time.sleep(1)
            sh("input keyevent 4"); time.sleep(3)
        crash("web "+tag)
except Exception: bad(traceback.format_exc())
finish()

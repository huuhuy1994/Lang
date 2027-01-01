from drv import *
PKG="com.huuhuy.lang"
def labels(): return [(n.get("text") or n.get("content-desc")) for n in nodes()]
try:
    say(adb("install","-r","-g","/tmp/out/app.apk",timeout=300)); say(sh("dumpsys package com.google.android.webview | grep versionName | head -1"))
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    L=["Chặn","Nhật ký","Bộ lọc","Cài đặt"]
    for mode,tag in (("yes","toi"),("no","sang")):
        sh(f"cmd uimode night {mode}"); time.sleep(1); sh(f"am force-stop {PKG}"); sh("logcat -b crash -c")
        sh(f"am start -n {PKG}/.MainActivity"); time.sleep(18 if tag=="toi" else 9); crash("mở "+tag); shot(f"{tag}_1_chan")
        w,h=size(); ns=nodes(); pts=[]
        for l in L:
            c=[n for n in ns if (n.get("text")==l or n.get("content-desc")==l) and box(n)[1]>h*.8]; 
            if c: pts.append(center(c[-1]))
        say("dock", pts)
        if len(pts)<4: bad("không đọc được dock"); y=int(h*.935); pts=[(int(w*(.16+.227*i)),y) for i in range(4)]
        y=pts[0][1]
        for i,l in enumerate(L[1:],1): sh(f"input tap {pts[i][0]} {y}"); shot(f"{tag}_{i+1}",1.5)
        scroll(700); crop=(.84,1.0); shot(f"{tag}_dock_a",.4,crop)
        sh(f"input motionevent DOWN {pts[3][0]} {y}"); shot(f"{tag}_dock_b",.6,crop)
        m=(pts[2][0]+pts[3][0])//2
        for i in range(1,6): sh(f"input motionevent MOVE {pts[3][0]+(m-pts[3][0])*i//5} {y}")
        shot(f"{tag}_dock_c",.6,crop); sh(f"input motionevent MOVE {pts[0][0]} {y}"); sh(f"input motionevent UP {pts[0][0]} {y}"); shot(f"{tag}_dock_d",1.5)
        t=" ".join(x for x in labels() if x); say("sau khi kéo về mục đầu:", "ĐẠT" if "Duyệt web" in t else "KHÔNG RÕ "+t[:200])
        crash("dock")
    tap("Duyệt web không quảng cáo",wait=5); shot("w_trinhduyet"); crash("trình duyệt")
except Exception: bad(traceback.format_exc())
finish()

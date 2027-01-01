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
    for mode,tag in (("yes","toi"),("no","sang")):
        sh(f"cmd uimode night {mode}"); time.sleep(1); sh(f"am force-stop {PKG}"); sh("logcat -b crash -c")
        sh(f"am start -n {PKG}/.MainActivity"); time.sleep(16 if tag=="toi" else 9); crash("mở "+tag); shot(f"{tag}_0")
        if not tap("Đóng",exact=True,need=False): sh(f"input tap {int(w*.14)} {int(h*.911)}"); time.sleep(1)
        shot(f"{tag}_1_tat",1.2)
        time.sleep(3); pts=dockpts(); say("dock",pts)
        if len(pts)<4: bad("không đọc được dock"); d=int(re.findall(r"(\d+)",sh("wm density"))[-1])/160; pts={l:(int((14+(w/d-104)*(.125+.25*i))*d),int(h-(24+10+33)*d)) for i,l in enumerate(L)}
        go=lambda l: sh(f"input tap {pts[l][0]} {pts[l][1]}")
        if not tap("Bật chặn quảng cáo",need=False): sh(f"input tap {w//2} {int(h*.575)}")
        time.sleep(9); shot(f"{tag}_2_bat"); idle_frames(PKG,"trang chủ đang chặn")
        t=" ".join((n.get("text") or "")+" "+(n.get("content-desc") or "") for n in nodes()); say("trạng thái:", "Đang chặn" in t)
        sh("for d in vnexpress.net doubleclick.net googleads.g.doubleclick.net zalo.me app-measurement.com shopee.vn pagead2.googlesyndication.com; do ping -c1 -W1 $d; done"); time.sleep(3); shot(f"{tag}_2b_sau")
        d=int(re.findall(r"(\d+)",sh("wm density"))[-1])/160
        scroll(800); shot(f"{tag}_3_cuon",2); scroll(-900); time.sleep(1)
        go("Nhật ký"); shot(f"{tag}_4_nhatky",5)
        sh(f"input tap {w//2} {int(h*.36)}"); shot(f"{tag}_5_chitiet",4); sh("input keyevent 4"); time.sleep(2)
        go("Bộ lọc"); shot(f"{tag}_6_boloc",5); sh(f"input tap {w//2} {int(h*.31)}"); shot(f"{tag}_7_quangcao",4); sh("input keyevent 4"); time.sleep(2)
        go("Cài đặt"); shot(f"{tag}_8_caidat",5); sh(f"input tap {w//2} {int(h*.275)}"); shot(f"{tag}_9_dns",4)
        tap("Tự đổi khi chậm",need=False,wait=2); tap("Đo tốc độ",need=False); time.sleep(10); shot(f"{tag}_9b_do"); sh("input keyevent 4"); time.sleep(2)
        crash("trang "+tag); sh("input keyevent 3"); time.sleep(2)
        sh(f"am start -n {PKG}/.BrowserActivity"); time.sleep(12); shot(f"{tag}_a_duyet"); crash("trình duyệt")
        y=int(h-(24+8+31)*d); menu=lambda: (sh(f"input tap {int(43*d)} {y}"), time.sleep(4))
        menu(); shot(f"{tag}_b_trinhdon"); sh("input keyevent 4"); time.sleep(3)
        sh(f"am start -a android.intent.action.VIEW -d https://vnexpress.net -n {PKG}/.BrowserActivity"); time.sleep(22); shot(f"{tag}_c_trang"); menu(); shot(f"{tag}_d_trinhdon2"); sh("input keyevent 4"); time.sleep(3); sh(f"input tap {int(95*d)} {y}"); time.sleep(4); shot(f"{tag}_d3_khien"); sh("input keyevent 4"); time.sleep(3)
        sh(f"input tap {int(w-43*d)} {y}"); time.sleep(4); shot(f"{tag}_e_tab"); sh("input keyevent 4"); time.sleep(2)
        sh(f"input tap {int(w*.45)} {y}"); time.sleep(4); shot(f"{tag}_f_go"); sh("input keyevent 4"); time.sleep(1); crash("web "+tag)
    say("logcat dns:", sh("logcat -d -s Lang:* | tail -5"))
except Exception: bad(traceback.format_exc())
finish()

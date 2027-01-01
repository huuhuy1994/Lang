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
        pts=dockpts(); say("dock",pts)
        if len(pts)<4: bad("không đọc được dock"); d=int(re.findall(r"(\d+)",sh("wm density"))[-1])/160; pts={l:(int((14+(w/d-104)*(.125+.25*i))*d),int(h-(24+10+33)*d)) for i,l in enumerate(L)}
        go=lambda l: sh(f"input tap {pts[l][0]} {pts[l][1]}")
        if not tap("Bật chặn quảng cáo",need=False): sh(f"input tap {w//2} {int(h*.575)}")
        time.sleep(7); shot(f"{tag}_2_bat"); idle_frames(PKG,"trang chủ đang chặn")
        t=" ".join((n.get("text") or "")+" "+(n.get("content-desc") or "") for n in nodes()); say("trạng thái:", "Đang chặn" in t)
        sh("for d in vnexpress.net doubleclick.net googleads.g.doubleclick.net zalo.me app-measurement.com shopee.vn pagead2.googlesyndication.com; do ping -c1 -W1 $d; done"); time.sleep(3); shot(f"{tag}_2b_sau")
        scroll(800); shot(f"{tag}_3_cuon")
        go("Nhật ký"); shot(f"{tag}_4_nhatky",1.8); 
        c=[n for n in nodes() if (n.get("text") or "").strip() in ("Qua","Chặn") and h*.2<box(n)[1]<h*.8]
        if c: x,y=center(c[0]); sh(f"input tap {x-300} {y}"); shot(f"{tag}_5_chitiet",1.5); tap("Đóng",exact=True,need=False)
        go("Bộ lọc"); shot(f"{tag}_6_boloc",1.8); tap("Quảng cáo",need=False); shot(f"{tag}_7_quangcao",1.3); sh("input keyevent 4"); time.sleep(1)
        go("Cài đặt"); shot(f"{tag}_8_caidat",1.8); tap("Máy chủ DNS",need=False); tap("Tự đổi khi chậm",need=False); tap("Đo tốc độ",need=False); time.sleep(8); shot(f"{tag}_9_dns"); sh("input keyevent 4"); time.sleep(1)
        crash("trang "+tag); go("Chặn"); time.sleep(1); scroll(-900)
        tap("Duyệt web",wait=5); shot(f"{tag}_a_duyet"); crash("trình duyệt")
        tap("Trình đơn",wait=1.6,need=False); shot(f"{tag}_b_trinhdon"); sh("input keyevent 4"); time.sleep(1)
        tap("VnExpress",wait=14,need=False); shot(f"{tag}_c_trang"); tap("Trình đơn",wait=1.8,need=False); shot(f"{tag}_d_trinhdon2"); sh("input keyevent 4"); time.sleep(1)
        tap("Các tab",wait=1.8,need=False); shot(f"{tag}_e_tab"); sh("input keyevent 4"); time.sleep(1); crash("web "+tag)
    say("logcat dns:", sh("logcat -d -s Lang:* | tail -5"))
except Exception: bad(traceback.format_exc())
finish()

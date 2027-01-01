import os, subprocess
from drv import *
PKG="com.huuhuy.lang"; APK=os.environ["APK"]; TAG=os.environ["TAG"]
def cpu():
    p=sh("top -b -n 2 -d 2 -o PID,%CPU,ARGS | grep -E 'lang|surfaceflinger|composer' | tail -5"); return " | ".join(x.strip()[:60] for x in p.splitlines())
def frames(t):
    g=sh(f"dumpsys gfxinfo {PKG}"); say(t, "; ".join(l.strip() for l in g.splitlines() if re.search(r"Total frames|Janky frames:|50th percentile:|90th percentile:",l))[:220]); sh(f"dumpsys gfxinfo {PKG} reset")
try:
    sh("wm size 720x1600"); sh("wm density 280"); time.sleep(3)
    say(TAG, adb("install","-r","-g",APK,timeout=300).strip()); say(sh("dumpsys package com.google.android.webview | grep versionName | head -1"))
    W,H=720,1600; X=[115+int(163.5*i) for i in range(4)]; Y=1487
    for mode,tag in (("yes","toi"),("no","sang")):
        sh(f"cmd uimode night {mode}"); time.sleep(2); sh(f"am force-stop {PKG}"); sh("logcat -b crash -c")
        sh(f"am start -n {PKG}/.MainActivity"); time.sleep(14); sh(f"dumpsys gfxinfo {PKG} reset"); shot(f"{TAG}_{tag}_1_chan"); say("cpu yên:", cpu())
        for i,n in ((1,"nhatky"),(2,"boloc"),(3,"caidat")): sh(f"input tap {X[i]} {Y}"); shot(f"{TAG}_{tag}_{i+1}_{n}",2)
        frames("chuyển mục:")
        sh("input swipe 360 1000 360 500 500"); sh("input swipe 360 1000 360 500 500"); time.sleep(1); frames("cuộn:"); shot(f"{TAG}_{tag}_dock_a",.3,(.84,1.0))
        sh(f"input motionevent DOWN {X[3]} {Y}"); shot(f"{TAG}_{tag}_dock_b",.8,(.84,1.0)); m=(X[2]+X[3])//2
        for i in range(1,6): sh(f"input motionevent MOVE {X[3]+(m-X[3])*i//5} {Y}")
        shot(f"{TAG}_{tag}_dock_c",.8,(.84,1.0))
        for i in range(1,8): sh(f"input motionevent MOVE {m+(X[0]-m)*i//7} {Y}")
        sh(f"input motionevent UP {X[0]} {Y}"); shot(f"{TAG}_{tag}_dock_d",2); frames("kéo dock:"); crash(tag)
    sh("input tap 360 1150"); shot(f"{TAG}_w_trinhduyet",6); crash("trình duyệt")
    say("máy ảo còn sống:", "CÓ" if "720x1600" in sh("wm size") else "KHÔNG")
except Exception: bad(traceback.format_exc())
say(TAG,"PROBLEMS:",problems or "không có")

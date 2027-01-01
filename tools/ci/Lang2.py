from drv import *
PKG="com.huuhuy.lang"
try:
    quiet(); say(adb("install","-r","-g","/tmp/out/cu.apk",timeout=300)); sh(f"appops set {PKG} ACTIVATE_VPN allow"); w,h=size(); d=int(re.findall(r"(\d+)",sh("wm density"))[-1])/160
    for mode,tag in (("yes","toi"),("no","sang")):
        sh(f"cmd uimode night {mode}"); time.sleep(1); sh(f"am force-stop {PKG}"); sh("logcat -b crash -c"); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(16 if tag=="toi" else 9); shot(f"{tag}_0")
        tap("Để sau",need=False); tap("Để lúc khác",need=False); sh(f"input tap {w//2} {int(h*.03)}"); shot(f"{tag}_1_chan",1.5)
        y=int(h-(24+10+31)*d)
        for i in range(1,4): x=int((16+ (w/d-16-88)*(.125+.25*i))*d); sh(f"input tap {x} {y}"); shot(f"{tag}_{i+1}",2)
        x=int((16+(w/d-16-88)*.125)*d); sh(f"input tap {x} {y}"); time.sleep(1); sh(f"input tap {int(w-47*d)} {y}"); shot(f"{tag}_5_bat",6); scroll(800); shot(f"{tag}_6_cuon",1); crash(tag); sh(f"input tap {int(w-47*d)} {y}"); time.sleep(3)
except Exception: bad(traceback.format_exc())
finish()

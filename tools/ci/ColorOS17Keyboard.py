from drv import *
PKG="com.example.coloros17ime"
try:
    quiet(); say(adb("install","-r","-g","/tmp/out/app.apk",timeout=300)); time.sleep(8); ime=f"{PKG}/.ColorOS17IME"
    for mode,tag in (("no","s"),("yes","t")):
        sh(f"cmd uimode night {mode}"); time.sleep(1); sh(f"am force-stop {PKG}"); say(sh(f"ime enable {ime}"),sh(f"ime set {ime}")); sh(f"am start -n {PKG}/.ui.settings.SettingsActivity"); time.sleep(8); tap("Để sau",need=False)
        n=next((x for x in nodes() if x.get("class","").endswith("EditText")),None)
        if n is None: scroll(700); n=next((x for x in nodes() if x.get("class","").endswith("EditText")),None)
        x,y=center(n); sh(f"input tap {x} {y}"); time.sleep(4); w,h=size(); C=(.45,1); shot(f"{tag}_0_phim",crop=C)
        for k,px in (("emoji",.25),("clip",.34),("dich",.428),("ai",.52),("noi",.609),("sua",.70)):
            sh(f"input tap {int(w*px)} {int(h*.616)}"); time.sleep(2.2); shot(f"{tag}_{k}",crop=C); crash(k)
            sh("input keyevent 4"); time.sleep(1); sh(f"input tap {x} {y}"); time.sleep(2.5)
        sh(f"input tap {int(w*.09)} {int(h*.945)}"); time.sleep(1.5); shot(f"{tag}_sohieu",crop=C); sh("input keyevent 4"); time.sleep(1)
except Exception: bad(traceback.format_exc())
finish()

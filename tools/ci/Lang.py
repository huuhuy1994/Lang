from drv import *
PKG="com.huuhuy.lang"
def back(): sh("input keyevent 4"); time.sleep(1.5)
try:
    quiet(); say(adb("install","-r","-g","/tmp/out/app.apk",timeout=300)); w,h=size()
    for mode,tag in (("no","s"),("yes","t")):
        sh(f"cmd uimode night {mode}"); time.sleep(1); sh(f"am force-stop {PKG}"); sh(f"su 0 am start -n {PKG}/.BrowserActivity"); time.sleep(14); shot(f"{tag}_0_nha")
        y=int(h*.955)
        for k,px in (("trinhdon",.07),("tab",.93),("khien",.19)): sh(f"input tap {int(w*px)} {y}"); time.sleep(2); shot(f"{tag}_1_{k}"); sh(f"input tap {w//2} {int(h*.1)}"); time.sleep(1.2)
        sh(f"input tap {w//2} {y}"); time.sleep(2); shot(f"{tag}_2_nhap"); sh("input text example.com"); sh("input keyevent 66"); time.sleep(8); shot(f"{tag}_3_trang")
        sh(f"input tap {int(w*.07)} {y}"); time.sleep(2); shot(f"{tag}_4_trinhdon_trang"); crash("duyệt web"); back()
except Exception: bad(traceback.format_exc())
finish()

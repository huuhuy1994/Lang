from drv import *
PKG="com.huuhuy.lang"
try:
    quiet(); w,h=size(); d=int(re.findall(r"(\d+)",sh("wm density"))[-1])/160
    sh("cmd uimode night yes")
    for v in range(7):
        sh(f"pm uninstall {PKG}"); say(v, adb("install","-r","-g",f"/tmp/v{v}.apk",timeout=300).strip()); y=int(h-(24+8+31)*d) if v else int(h-(24+6+23)*d)
        sh(f"am start -a android.intent.action.VIEW -d https://example.com -n {PKG}/.BrowserActivity"); time.sleep(14)
        m=f"input tap {int(43*d) if v else int(33*d)} {y}"
        sh(m); time.sleep(5); shot(f"v{v}_1"); shot(f"v{v}_2",5); sh("input keyevent 4"); time.sleep(3)
        sh(f"input tap {int(w-43*d)} {y}"); time.sleep(5); shot(f"v{v}_3tab"); sh("input keyevent 4"); time.sleep(3)
        sh(f"input tap {int(95*d)} {y}"); time.sleep(5); shot(f"v{v}_4khien"); sh("input keyevent 4"); time.sleep(3); sh(m); time.sleep(6); shot(f"v{v}_5")
        say("ANR:", sh("ls /data/anr 2>&1 | tail -3"))
except Exception: bad(traceback.format_exc())
finish()

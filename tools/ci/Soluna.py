from drv import *
PKG="com.soluna.weather"
def ens():
    if PKG not in sh("dumpsys activity activities | grep -m1 topResumed"): sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(6)
def back(): sh("input keyevent 4"); time.sleep(1.8); ens()
def lich(v): ens(); tap("Lịch",True,wait=3); tap(v,True,wait=2.5)
def sec(n,f):
    try: f(); crash(n)
    except Exception as e: bad(n+repr(e)[:120])
def a(): tap("Hà Nội",wait=3); shot("01_diadiem"); back()
def b(): lich("Tờ lịch"); shot("03_tolich"); scroll(1000); shot("03_tolich2")
def c(): lich("Tháng"); shot("04_thang"); scroll(900); shot("04_thang2")
def d(): lich("Sự kiện"); shot("05_sukien"); scroll(800); shot("05_sukien2")
def e(): lich("Tờ lịch"); tap("Đổi ngày",wait=2.5); shot("06_doingay"); back()
def f(): lich("Tờ lịch"); tap("Thêm sự kiện",True,wait=2.5); shot("07_themsukien"); scroll(700); shot("07_themsukien2"); tap(":00",need=False,wait=2); shot("08_gio"); back(); back()
def g(): ens(); tap("Widget",True,wait=3); shot("09_widget"); scroll(1000); shot("09_widget2")
def h():
    ens(); tap("Thời tiết",True,wait=3)
    for i in range(5): scroll(1000); shot(f"10_thoitiet{i}",.8)
try:
    quiet(); say(adb("install","-r","-g","/tmp/out/app.apk",timeout=300)); adb("emu","geo","fix","105.75","20.97")
    sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(18); shot("00_hoi"); tap("Để sau",need=False); time.sleep(2)
    for n,x in (("địa điểm",a),("tờ lịch",b),("tháng",c),("sự kiện",d),("đổi ngày",e),("thêm",f),("widget",g),("thời tiết",h)): sec(n,x)
except Exception: bad(traceback.format_exc())
finish()

from drv import *
PKG="com.soluna.weather"
def back(): sh("input keyevent 4"); time.sleep(1.5)
try:
    quiet(); say(adb("install","-r","-g","/tmp/out/app.apk",timeout=300)); adb("emu","geo","fix","105.75","20.97")
    sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(16); shot("00_hoi"); tap("Để sau",need=False); time.sleep(2)
    w,h=size(); sh(f"input tap {w*18//100} {h*9//100}"); time.sleep(2.5); shot("01_diadiem"); crash("địa điểm"); back()
    for i in range(6): scroll(1100); shot(f"02_thoitiet{i}",.6)
    tap("Lịch",True,wait=3); shot("03_tolich"); scroll(1000); shot("03_tolich2"); scroll(-1500)
    tap("Tháng",True,wait=2.5); shot("04_thang"); scroll(900); shot("04_thang2"); scroll(-1500)
    tap("Sự kiện",True,wait=2.5); shot("05_sukien"); scroll(-1500)
    tap("Đổi ngày",wait=2.5); shot("06_doingay"); back()
    tap("Thêm sự kiện",True,wait=2.5); shot("07_themsukien"); tap("Giờ",need=False,wait=2); shot("08_gio"); back(); back()
    tap("Widget",True,wait=3); shot("09_widget"); scroll(1000); shot("09_widget2"); crash("widget")
except Exception: bad(traceback.format_exc())
finish()

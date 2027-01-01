from drv import *
PKG="com.example.coloros17icon.obsidian"; A="com.example.coloros17icon.ui."
def back(): sh("input keyevent 4"); time.sleep(1.5)
def mo(): sh(f"am start -n {PKG}/{A}MainActivity"); time.sleep(6)
try:
    quiet(); say(adb("install","-r","-g","/tmp/out/app.apk",timeout=300))
    for mode,tag in (("no","s"),("yes","t")):
        sh(f"cmd uimode night {mode}"); time.sleep(1); sh(f"am force-stop {PKG}"); mo(); time.sleep(4); shot(f"{tag}_00_hoi"); tap("Để sau",True,need=False)
        w,h=size(); sh(f"input tap {w*16//100} {h*60//100}"); time.sleep(2); shot(f"{tag}_01_icon"); back(); mo()
        tap("Áp dụng gói icon",True,wait=2.5); shot(f"{tag}_02_apdung"); back(); mo()
        tap("Ứng dụng",True,wait=3); shot(f"{tag}_03_ungdung"); sh(f"input tap {w*16//100} {h*50//100}"); time.sleep(2); shot(f"{tag}_04_chonapp"); back(); mo()
        tap("Studio",True,wait=2); tap("Tinh chỉnh",True,wait=2); shot(f"{tag}_05_tinhchinh"); scroll(600); shot(f"{tag}_05_tinhchinh2"); tap("Từng app",True,wait=2); shot(f"{tag}_06_tungapp"); tap("Lưu",True,wait=2); shot(f"{tag}_07_luu")
        tap("Lưu kiểu hiện tại",need=False,wait=2); shot(f"{tag}_08_hoithoai"); back(); mo()
        tap("Tiện ích",True,wait=2); shot(f"{tag}_09_tienich")
        sh(f"su 0 am start -n {PKG}/{A}IconPickerActivity"); time.sleep(5); shot(f"{tag}_10_bochon"); crash("bộ chọn"); back()
        sh(f"su 0 am start -n {PKG}/{A}GlassWidgetConfigActivity --ei appWidgetId 7"); time.sleep(5); shot(f"{tag}_11_widget"); crash("widget"); back()
except Exception: bad(traceback.format_exc())
finish()

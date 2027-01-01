from drv import *
PKG="com.example.coloros17dialer"
def ensure():
    if PKG not in sh("dumpsys activity activities | grep -m1 topResumed"): sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(5)
def back(): sh("input keyevent 4"); time.sleep(1); ensure()
try:
    quiet()
    say(adb("install","-r","-g","/tmp/out/app.apk",timeout=300))
    for p in "READ_CONTACTS WRITE_CONTACTS READ_CALL_LOG WRITE_CALL_LOG READ_PHONE_STATE CALL_PHONE POST_NOTIFICATIONS READ_PHONE_NUMBERS SEND_SMS RECORD_AUDIO ANSWER_PHONE_CALLS".split(): sh(f"pm grant {PKG} android.permission.{p}")
    names=["An Nguyễn","Bình Trần","Chi Lê","Dũng Phạm","Giang Hoàng","Hà Vũ","Khánh Đỗ","Lan Bùi","Minh Đặng","Nga Ngô","Phúc Dương","Quân Lý","Sơn Hồ","Trang Mai","Uyên Tạ","Việt Phan"]
    now=int(time.time()*1000)
    for i,n in enumerate(names):
        num=f"09{12345670+i*1371}"
        sh("content insert --uri content://com.android.contacts/raw_contacts --bind account_type:s: --bind account_name:s:")
        rid=re.findall(r"_id=(\d+)",sh("content query --uri content://com.android.contacts/raw_contacts --projection _id"))[-1]
        sh(f"content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:{rid} --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'{n}'")
        sh(f"content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:{rid} --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:{num}")
        sh(f"content insert --uri content://call_log/calls --bind number:s:{num} --bind date:l:{now-i*5400000} --bind type:i:{1+i%3} --bind duration:i:{35*i} --bind new:i:0")
    sh(f"cmd role add-role-holder android.app.role.DIALER {PKG}")
    for mode,tag in (("yes","toi"),("no","sang")):
        sh(f"cmd uimode night {mode}"); time.sleep(1)
        sh(f"am force-stop {PKG}"); sh("logcat -b crash -c")
        xml=f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="onboarding_v1_shown" value="true" /><string name="glass_theme_mode">{"light" if tag=="sang" else "smoked_slate"}</string></map>'
        open("/tmp/p.xml","w").write(xml); adb("push","/tmp/p.xml","/data/local/tmp/p.xml"); sh("chmod 644 /data/local/tmp/p.xml")
        say(sh(f"su 0 sh -c 'cd /data/data/{PKG} && mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/coloros17_dialer_prefs.xml && chown -R $(stat -c %u:%g .) shared_prefs && restorecon -R shared_prefs'"))
        sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(6 if tag=="toi" else 4)
        crash("mở "+tag)
        adb("emu","gsm","call","0912348412"); time.sleep(6); sh("input keyevent 5"); time.sleep(4)
        tap("Đang gọi",wait=3,need=False); shot(f"{tag}_goi_0")
        tap("Bàn phím",True,wait=2); shot(f"{tag}_goi_1_banphim")
        for k in "1029#": tap(k,True,wait=0.5)
        shot(f"{tag}_goi_2_dago")
        for k in "190012345678901234567890": tap(k,True,wait=0.1)
        shot(f"{tag}_goi_3_dai")
        for n in nodes():
            t=n.get("text") or n.get("content-desc")
            if t: say(tag,repr(t),n.get("bounds"))
        tap("Ẩn bàn phím",True,wait=1.5); shot(f"{tag}_goi_4_an"); crash("bàn phím trong cuộc gọi")
        adb("emu","gsm","cancel","0912348412"); time.sleep(4); back()
except Exception: bad(traceback.format_exc())
finish()

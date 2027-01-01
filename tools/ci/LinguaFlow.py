from drv import *
PKG="com.linguaflow.app"; D=f"/data/data/{PKG}"; U="com.linguaflow.app.ui."
def prefs(**kv):
    sh(f"am force-stop {PKG}")
    for x in sh(f"su 0 ls {D}/shared_prefs").split():
        if not x.endswith(".xml"): continue
        t=adb("shell",f"su 0 cat {D}/shared_prefs/{x}"); n=t
        for k,v in kv.items(): n=re.sub(rf'(&quot;{k}&quot;:)[a-z0-9]+',rf'\g<1>{v}',n)
        if n!=t: open("/tmp/p.xml","w").write(n); adb("push","/tmp/p.xml","/data/local/tmp/p.xml"); sh("chmod 644 /data/local/tmp/p.xml"); sh(f"su 0 sh -c 'cat /data/local/tmp/p.xml > {D}/shared_prefs/{x}'")
S="lesson.LessonActivity exercise.ExerciseActivity srs.FlashcardSrsActivity kids.NumberExplorerActivity kids.ColorPaletteActivity kids.BubblePopActivity kids.TopicMapActivity kids.InteractiveMiniLabActivity kids.SingAlongActivity kids.PictureDictionaryActivity kids.TreasureHuntActivity kids.StickerSceneActivity kids.LinguaSaysActivity kids.LuckyWheelActivity kids.MemoryFlipActivity kids.StickerWardrobeActivity kids.LetterTracingActivity kids.CvcBlendingActivity kids.AiTalkActivity kids.AudioBathActivity kids.SplitBattleActivity kids.PlacementTestActivity parent.DictionaryActivity parent.WorldCatalogActivity parent.ParentToolsActivity parent.CertificatePreviewActivity".split()
try:
    quiet(); say(adb("install","-r","-g","/tmp/out/app.apk",timeout=300)); sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(18); shot("00_chao")
    for mode,tag,L in ((1,"s",S),(2,"t",S[:3]+S[8:10]+S[14:15]+S[18:19]+S[22:26])):
        prefs(onboardingDone="true",themeMode=mode,bedtimeLockEnabled="false"); sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1"); time.sleep(10); tap("Để sau",need=False)
        for a in L:
            sh(f"su 0 am start -n {PKG}/{U}{a}"); time.sleep(5); shot(f"{tag}_{a.split('.')[1].replace('Activity','')}"); crash(a); sh("input keyevent 4"); time.sleep(1)
except Exception: bad(traceback.format_exc())
finish()

import os, subprocess, re, time
from drv import *
PKG="com.huuhuy.lang"; TAG=os.environ["TAG"]
def host(): 
    o=subprocess.run("ps -eo rss,pcpu,args | grep qemu-system | grep -v grep | sort -n | tail -1",shell=True,capture_output=True,text=True).stdout.split(); return f"{int(o[0])//1024}MB" if o else "CHET"
def mem():
    m=sh(f"dumpsys meminfo {PKG}",timeout=30); f=lambda k:(re.search(k+r"\s+(\d+)",m) or [0,0])[1]; return f"app pss {int(f('TOTAL PSS:'))//1024}MB gl {int(f('GL mtrack'))//1024}MB egl {int(f('EGL mtrack'))//1024}MB"
def alive(): return "720x1600" in sh("wm size",timeout=20)
sh("wm size 720x1600"); sh("wm density 280"); time.sleep(3); adb("install","-r","-g","/tmp/out/app.apk",timeout=300)
sh("cmd uimode night yes"); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(16)
X=[115+int(163.5*i) for i in range(4)]; Y=1487
def rep(t):
    g=sh(f"dumpsys gfxinfo {PKG}"); q=re.findall(r"(?:Total frames rendered|50th percentile|90th percentile): (\S+)",g)[:3]; sh(f"dumpsys gfxinfo {PKG} reset"); print(f"KQ {TAG:10s} {t:14s} t={time.time()-T0:4.0f}s khung/50/90={q} {mem()} qemu={host()} song={alive()}",flush=True)
rep("dau")
for r in range(4):
    for k in range(10): sh(f"input tap {X[(k+1)%4]} {Y}",timeout=20); time.sleep(.5)
    rep(f"chuyen {r}")
    if not alive(): break
    for k in range(4): sh(f"input swipe {X[k%2*3]} {Y} {X[3-k%2*3]} {Y} 1200",timeout=20)
    rep(f"keo {r}")
    sh(f"input swipe {X[1]} {Y} {X[1]} {Y} 4000",timeout=20); rep(f"giu {r}")
    if not alive(): break

import glob
if alive():
    sh("am force-stop "+PKG)

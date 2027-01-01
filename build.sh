#!/bin/bash
# Build APK không cần Android Studio hay Gradle.
# Cần (Ubuntu/Debian): apt install openjdk-21-jdk aapt apksigner zipalign dalvik-exchange libandroid-23-java android-framework-res
set -euo pipefail
cd "$(dirname "$0")"
SDK=${SDK:-/usr/lib/android-sdk/platforms/android-23/android.jar}
RES=${RES:-/usr/share/android-framework-res/framework-res.apk}
CODE=${CODE:-100}; NAME=${NAME:-3.0}
KEY=${KEY:-signing/lang.p12}; PASS=${PASS:-$(cat signing/password.txt)}
B=build; M=app/src/main
rm -rf $B; mkdir -p $B/stub $B/cls $B/gen $M/assets
python3 - <<'P'
css=open('tools/kinh.css').read(); js=open('tools/kinh.js').read()
for name,page in (('index','ui'),('browser','browser')):
    h=open(f'tools/{name}.src.html').read(); j=open(f'tools/{page}.js').read()
    open(f'app/src/main/assets/{name}.html','w').write(h.replace('/*KINHCSS*/',css).replace('/*KINHJS*/',js).replace('/*APPJS*/',j))
P
J="javac -nowarn -encoding UTF-8 -source 8 -target 8 -Xlint:-options"
$J -bootclasspath $SDK -d $B/stub $(find stubs -name '*.java')
aapt2 compile --dir $M/res -o $B/res.zip
aapt2 link -o $B/raw.apk -I $RES --manifest $M/AndroidManifest.xml -A $M/assets --java $B/gen \
  --min-sdk-version 26 --target-sdk-version 35 --version-code $CODE --version-name $NAME $B/res.zip
python3 tools/fgs_type.py $B/raw.apk $B/base.apk
$J -bootclasspath $B/stub:$SDK -d $B/cls $(find $M/java $B/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=$B/classes.dex $B/cls
(cd $B && zip -q -X base.apk classes.dex)
zipalign -p -f 4 $B/base.apk $B/aligned.apk
apksigner sign --ks $KEY --ks-type PKCS12 --ks-pass pass:$PASS --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --out $B/Lang-$NAME.apk $B/aligned.apk
apksigner verify --min-sdk-version 26 $B/Lang-$NAME.apk && ls -l $B/Lang-$NAME.apk

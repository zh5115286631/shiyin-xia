#!/usr/bin/env bash
set -e

SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
BT=$(ls -d "$SDK"/build-tools/* | tail -1)
JAR=$(ls -d "$SDK"/platforms/android-* | tail -1)/android.jar
echo "build-tools: $BT"
echo "android.jar: $JAR"

rm -rf build res assets
mkdir -p build/gen build/dex res/mipmap-xxhdpi assets

cp index.html assets/index.html
cp folder-setting.js assets/folder-setting.js

python3 - <<'PY'
import re, base64
s = open('assets/index.html', encoding='utf-8').read()
m = re.search(r'data:image/png;base64,([A-Za-z0-9+/=]+)', s)
open('res/mipmap-xxhdpi/ic_launcher.png', 'wb').write(base64.b64decode(m.group(1)))
print('icon extracted')
PY

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" \
  --manifest AndroidManifest.xml -A assets --java build/gen \
  --min-sdk-version 21 --target-sdk-version 33 build/res.zip

find src build/gen -name '*.java' > build/sources.txt
javac -source 8 -target 8 -bootclasspath "$JAR" -d build/classes @build/sources.txt 2>&1 | grep -v 'bootstrap class path' || true

"$BT/d8" --lib "$JAR" --min-api 21 --output build/dex $(find build/classes -name '*.class')

cd build
cp base.apk app.apk
zip -q -j app.apk dex/classes.dex
"$BT/zipalign" -f 4 app.apk app-a.apk
keytool -genkeypair -keystore ks.jks -storepass duwo123456 -keypass duwo123456 \
  -alias duwo -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=DUWO,O=DUWO,C=CN" >/dev/null 2>&1
"$BT/apksigner" sign --ks ks.jks --ks-pass pass:duwo123456 --key-pass pass:duwo123456 \
  --out shiyin-xia.apk app-a.apk
ls -lh shiyin-xia.apk

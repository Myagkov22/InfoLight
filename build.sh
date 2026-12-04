#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/gen build/classes build/dex

aapt package -f -m -0 arsc -J build/gen -M AndroidManifest.xml -S res -I "$SDK" -F build/res.apk
javac -source 8 -target 8 -encoding UTF-8 -Xlint:-options -bootclasspath "$SDK" \
  -d build/classes $(find src build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=23 --output=build/dex/classes.dex build/classes
cp build/res.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
zipalign -f -p 4 build/unsigned.apk build/aligned.apk

# Підпис: ключ і пароль беруться зі змінних середовища (у GitHub — із Secrets).
KS="${KS_FILE:-release.jks}"
if [ -z "${KS_PASS:-}" ] || [ ! -f "$KS" ]; then
  echo "Немає ключа підпису — створюю тимчасовий (такий APK не стане поверх встановленого!)"
  KS=build/debug.jks; KS_PASS=debugpass
  keytool -genkeypair -keystore "$KS" -alias krivbas -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KS_PASS" -keypass "$KS_PASS" -dname "CN=Debug, C=UA" >/dev/null 2>&1
fi
export KS_PASS
apksigner sign --ks "$KS" --ks-pass env:KS_PASS --key-pass env:KS_PASS \
  --ks-key-alias krivbas --out build/InfoLight.apk build/aligned.apk
apksigner verify --print-certs build/InfoLight.apk | head -2
ls -la build/InfoLight.apk

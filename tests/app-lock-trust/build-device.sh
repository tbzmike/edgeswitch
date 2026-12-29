#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_JAR:?Set ANDROID_JAR}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS}"
apk=${TRUST_APP_TO_RESIGN:-build/unsigned.apk}
[[ -f "$apk" && -d build/java ]]
d=$(mktemp -d)
trap 'rm -rf "$d"' EXIT
keytool -genkeypair -storetype PKCS12 -keystore "$d/test.p12" -storepass android -alias test -dname "CN=EdgeSwitch isolated trust fixtures" -keyalg RSA -keysize 2048 -validity 30 >/dev/null
sign(){ "$BUILD_TOOLS/apksigner" sign --ks "$d/test.p12" --ks-pass pass:android --out "$2" "$1";"$BUILD_TOOLS/apksigner" verify "$2"; }
sign "$apk" build/emulator-trust-app.apk
mkdir -p "$d/classes" "$d/dex"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest tests/app-lock-trust/AndroidManifest.xml -o "$d/resources.apk"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -classpath "$ANDROID_JAR:build/java" -d "$d/classes" tests/app-lock-trust/AppLockTrustDeviceTest.java
mapfile -t classes < <(find "$d/classes" -name '*.class' | sort)
"$BUILD_TOOLS/d8" --min-api 30 --lib "$ANDROID_JAR" --output "$d/dex" "${classes[@]}"
python3 - "$d" <<'PY'
from pathlib import Path
from sys import argv
from zipfile import ZipFile
d=Path(argv[1])
with ZipFile(d/'resources.apk','a') as z:
    for f in (d/'dex').glob('classes*.dex'):z.write(f,f.name)
PY
"$BUILD_TOOLS/zipalign" -f 4 "$d/resources.apk" "$d/aligned.apk"
sign "$d/aligned.apk" build/emulator-trust-test.apk

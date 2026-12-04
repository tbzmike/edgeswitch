#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_JAR:?Set the Android API 36 android.jar}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS to Android SDK Build Tools}"
if [[ -z "${SIGNING_KEYSTORE:-}" && ! -f build/unsigned.apk ]]; then
    echo "Build an unsigned EdgeSwitch target first." >&2
    exit 1
fi
dest=${1:-build/icon-pack-device}
mkdir -p "$dest"
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
keytool -genkeypair -storetype PKCS12 -keystore "$temp/device.p12" -storepass android \
    -alias test -dname "CN=EdgeSwitch disposable icon pack emulator test" -keyalg RSA -keysize 2048 -validity 30 >/dev/null
sign() {
    "$BUILD_TOOLS/apksigner" sign --ks "$temp/device.p12" --ks-pass pass:android --out "$2" "$1"
    "$BUILD_TOOLS/apksigner" verify "$2"
}
if [[ -z "${SIGNING_KEYSTORE:-}" ]]; then sign build/unsigned.apk "$dest/edgeswitch-test.apk"; fi
"$BUILD_TOOLS/aapt2" compile --dir tests/icon-pack/fixture/res -o "$temp/fixture-res.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest tests/icon-pack/fixture/AndroidManifest.xml \
    -o "$temp/fixture.apk" "$temp/fixture-res.zip"
"$BUILD_TOOLS/zipalign" -f 4 "$temp/fixture.apk" "$temp/fixture-aligned.apk"
sign "$temp/fixture-aligned.apk" "$dest/fixture.apk"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest tests/icon-pack/AndroidManifest.xml -o "$temp/test.apk"
mkdir -p "$temp/classes" "$temp/dex"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options \
    -classpath "$ANDROID_JAR" -d "$temp/classes" tests/icon-pack/IconPackDeviceTest.java
mapfile -t input < <(find "$temp/classes" -name '*.class' | sort)
"$BUILD_TOOLS/d8" --min-api 28 --lib "$ANDROID_JAR" --output "$temp/dex" "${input[@]}"
python3 - "$temp" <<'PY'
from pathlib import Path
from sys import argv
from zipfile import ZipFile
directory = Path(argv[1])
with ZipFile(directory / 'test.apk', 'a') as archive:
    for dex in (directory / 'dex').glob('classes*.dex'):
        archive.write(dex, dex.name)
PY
"$BUILD_TOOLS/zipalign" -f 4 "$temp/test.apk" "$temp/test-aligned.apk"
if [[ -n "${SIGNING_KEYSTORE:-}" ]]; then
    : "${SIGNING_PASSWORD_FILE:?Set SIGNING_PASSWORD_FILE to the local secret file}"
    "$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "${SIGNING_ALIAS:-edgeswitch}" \
      --ks-pass "file:$SIGNING_PASSWORD_FILE" --out "$dest/test.apk" "$temp/test-aligned.apk"
    "$BUILD_TOOLS/apksigner" verify "$dest/test.apk"
else
    sign "$temp/test-aligned.apk" "$dest/test.apk"
fi

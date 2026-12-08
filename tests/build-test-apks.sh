#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set the Android API 36 android.jar as for build.sh}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS as for build.sh}"
[[ -f build/unsigned.apk && -d build/java ]] || { echo 'Build EdgeSwitch first.' >&2; exit 1; }
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
keytool -genkeypair -storetype PKCS12 -keystore "$temp/test.p12" -storepass android \
    -alias test -dname "CN=EdgeSwitch emulator tests" -keyalg RSA -keysize 2048 -validity 30 >/dev/null

sign() {
    "$BUILD_TOOLS/apksigner" sign --ks "$temp/test.p12" --ks-pass pass:android --out "$2" "$1"
    "$BUILD_TOOLS/apksigner" verify "$2"
}

build_test() {
    local manifest=$1 classpath=$2 destination=$3
    shift 3
    rm -rf "$temp/classes" "$temp/dex"
    mkdir -p "$temp/classes" "$temp/dex"
    "$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$manifest" -o "$temp/resources.apk"
    java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options \
        -classpath "$classpath" -d "$temp/classes" "$@"
    mapfile -t classes < <(find "$temp/classes" -name '*.class' | sort)
    "$BUILD_TOOLS/d8" --min-api 35 --lib "$ANDROID_JAR" --output "$temp/dex" "${classes[@]}"
    python3 - "$temp" <<'PY'
from pathlib import Path
from sys import argv
from zipfile import ZipFile

directory = Path(argv[1])
with ZipFile(directory / 'resources.apk', 'a') as archive:
    for dex in (directory / 'dex').glob('classes*.dex'):
        archive.write(dex, dex.name)
PY
    "$BUILD_TOOLS/zipalign" -f 4 "$temp/resources.apk" "$temp/aligned.apk"
    sign "$temp/aligned.apk" "$destination"
}

sign build/unsigned.apk build/emulator-app.apk
build_test tests/fixture/src/main/AndroidManifest.xml "$ANDROID_JAR" build/emulator-fixture.apk \
    tests/fixture/src/main/java/za/co/edgeswitch/testfixture/*.java
if [[ "${TEST_WINDOW_ENGINE:-0}" == 1 ]]; then
    build_test tests/window-engine/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-window-test.apk \
        tests/window-engine/WindowEngineInstrumentation.java
fi

if [[ "${TEST_FILE_HANDLER:-0}" == 1 ]]; then
    build_test tests/file-handler/src/main/AndroidManifest.xml "$ANDROID_JAR" build/emulator-file-handler.apk \
        tests/file-handler/src/main/java/za/co/edgeswitch/filehandler/*.java
fi

if [[ "${TEST_DRAG_FREEZE:-0}" == 1 ]]; then
    build_test tests/auto-freeze/fixture/AndroidManifest.xml "$ANDROID_JAR" build/emulator-drag-fixture.apk \
        tests/auto-freeze/fixture/StubActivity.java
fi

if [[ "${TEST_FREEZE_COUNTDOWN:-0}" == 1 ]]; then
    build_test tests/auto-freeze/countdown/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-countdown.apk \
        tests/auto-freeze/countdown/CountdownInstrumentation.java
fi

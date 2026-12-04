#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_JAR:?}" "${BUILD_TOOLS:?}" "${ECJ_JAR:?}" "${SIGNING_KEYSTORE:?}" "${SIGNING_PASSWORD_FILE:?}"
output="${1:?Output APK path is required}"
testdir=$(cd "$(dirname "$0")" && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir -p "$out/classes" "$out/dex"
java -jar "$ECJ_JAR" -source 8 -target 8 -nowarn -classpath "$ANDROID_JAR" -d "$out/classes" "$testdir/UpdaterTest.java"
"$BUILD_TOOLS/d8" --lib "$ANDROID_JAR" --min-api 28 --output "$out/dex" $(find "$out/classes" -name '*.class')
"$BUILD_TOOLS/aapt" package -f -M "$testdir/AndroidManifest.xml" -I "$ANDROID_JAR" -F "$out/raw.apk"
(cd "$out/dex" && "$BUILD_TOOLS/aapt" add "$out/raw.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 "$out/raw.apk" "$out/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-pass "file:$SIGNING_PASSWORD_FILE" --out "$output" "$out/aligned.apk"

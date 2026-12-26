#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${BUILD_TOOLS:?}"
: "${ANDROID_JAR:?}"
: "${SIGNING_KEYSTORE:?Use the same key as the emulator app}"
: "${SIGNING_PASSWORD_FILE:?}"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest tests/screen-ai-cloud/AndroidManifest.xml -o "$tmp/res.apk"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -classpath "$ANDROID_JAR:build/java" \
  -d "$tmp/classes" tests/screen-ai-cloud/CloudMockTest.java
mapfile -t classes < <(find "$tmp/classes" -name '*.class' | sort)
"$BUILD_TOOLS/d8" --min-api 28 --lib "$ANDROID_JAR" --classpath build/java --output "$tmp/dex" "${classes[@]}"
python3 - "$tmp" <<'PYBUILD'
from pathlib import Path
from sys import argv
from zipfile import ZipFile
p=Path(argv[1])
with ZipFile(p/'res.apk','a') as z:z.write(p/'dex/classes.dex','classes.dex')
PYBUILD
"$BUILD_TOOLS/zipalign" -f 4 "$tmp/res.apk" "$tmp/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "${SIGNING_ALIAS:-edgeswitch}" \
  --ks-pass "file:$SIGNING_PASSWORD_FILE" --out build/screen-ai-cloud-mock-test.apk "$tmp/aligned.apk"

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${BUILD_TOOLS:?}"
: "${ANDROID_JAR:?}"
: "${SIGNING_KEYSTORE:?Use the same key as the installed app for instrumentation}"
: "${SIGNING_PASSWORD_FILE:?}"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest tests/qa018/Test.xml -o "$tmp/resources.apk"
if [[ -n "${ECJ_JAR:-}" ]]; then
 java -jar "$ECJ_JAR" -source 8 -target 8 -nowarn -classpath "$ANDROID_JAR:build/java" -d "$tmp/classes" tests/landscape/LandscapeTest.java tests/contact-index/ContactIndexDeviceTest.java
else
 javac -source 8 -target 8 -Xlint:-options -classpath "$ANDROID_JAR:build/java" -d "$tmp/classes" tests/landscape/LandscapeTest.java tests/contact-index/ContactIndexDeviceTest.java
fi
mapfile -t classes < <(find "$tmp/classes" -name '*.class' | sort)
"$BUILD_TOOLS/d8" --min-api 28 --lib "$ANDROID_JAR" --classpath build/java --output "$tmp/dex" "${classes[@]}"
python3 - "$tmp" <<'PY'
from pathlib import Path
from sys import argv
from zipfile import ZipFile
p=Path(argv[1])
with ZipFile(p/'resources.apk','a') as z:
 z.write(p/'dex/classes.dex','classes.dex')
PY
"$BUILD_TOOLS/zipalign" -f 4 "$tmp/resources.apk" "$tmp/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "${SIGNING_ALIAS:-edgeswitch}" \
 --ks-pass "file:$SIGNING_PASSWORD_FILE" --out build/quiet-qa.apk "$tmp/aligned.apk"

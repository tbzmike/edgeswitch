#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_JAR:?Set Android API 36 jar}"
: "${BUILD_TOOLS:?Set Android SDK Build Tools directory}"
root="$(cd "$(dirname "$0")/fixture" && pwd)"
dest="${1:-build/edgeswitch-widget-fixture.apk}"
mkdir -p "$(dirname "$dest")"
temp=$(mktemp -d); trap 'rm -rf "$temp"' EXIT
mkdir -p "$temp"/{classes,dex,java}
"$BUILD_TOOLS/aapt2" compile --dir "$root/res" -o "$temp/res.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$root/AndroidManifest.xml" \
 --java "$temp/java" -o "$temp/unzip.apk" "$temp/res.zip"
mapfile -t sources < <(find "$root/java" "$temp/java" -name '*.java' | sort)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options \
 -classpath "$ANDROID_JAR" -d "$temp/classes" "${sources[@]}"
mapfile -t classes < <(find "$temp/classes" -name '*.class' | sort)
"$BUILD_TOOLS/d8" --min-api 28 --lib "$ANDROID_JAR" --output "$temp/dex" "${classes[@]}"
python3 - "$temp" <<'PY'
from pathlib import Path
import sys, zipfile
root=Path(sys.argv[1])
with zipfile.ZipFile(root/'unzip.apk','a',compression=zipfile.ZIP_STORED) as z:
    z.write(root/'dex/classes.dex','classes.dex')
PY
"$BUILD_TOOLS/zipalign" -p 4 "$temp/unzip.apk" "$temp/aligned.apk"
keytool -genkeypair -storetype PKCS12 -keystore "$temp/test.p12" -storepass android \
 -alias test -dname "CN=EdgeSwitch widget test" -keyalg RSA -keysize 2048 -validity 2 >/dev/null 2>&1
"$BUILD_TOOLS/apksigner" sign --ks "$temp/test.p12" --ks-pass pass:android --out "$dest" "$temp/aligned.apk"
"$BUILD_TOOLS/apksigner" verify "$dest"

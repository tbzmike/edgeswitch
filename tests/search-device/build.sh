#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_JAR:?}" "${BUILD_TOOLS:?}"
test -f build/unsigned.apk
test -d build/java
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
if [[ -z ${SIGNING_KEYSTORE:-} ]]; then
  keytool -genkeypair -storetype PKCS12 -keystore "$tmp/test.p12" -storepass android -alias edgeswitch -dname 'CN=EdgeSwitch emulator tests' -keyalg RSA -keysize 2048 -validity 30 >/dev/null
  printf '%s\n' android >"$tmp/password"
  SIGNING_KEYSTORE="$tmp/test.p12" SIGNING_PASSWORD_FILE="$tmp/password"
  "$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-pass "file:$SIGNING_PASSWORD_FILE" --out build/search-device-app.apk build/unsigned.apk
fi
build_one() {
 local target=$1 manifest=$2 classpath=$3; shift 3
 rm -rf "$tmp/classes" "$tmp/dex"
 mkdir "$tmp/classes" "$tmp/dex"
 local extra=()
 if [[ "$target" == search-device-fixture ]]; then
   "$BUILD_TOOLS/aapt2" compile --dir tests/search-device/fixture-res -o "$tmp/res.zip"
   extra+=("$tmp/res.zip")
 fi
 "$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$manifest" -o "$tmp/unsigned.apk" "${extra[@]}"
 java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -classpath "$classpath" -d "$tmp/classes" "$@"
 mapfile -t classes < <(find "$tmp/classes" -name '*.class' | sort)
 "$BUILD_TOOLS/d8" --min-api 28 --lib "$ANDROID_JAR" --output "$tmp/dex" "${classes[@]}"
 python3 - "$tmp" <<'PY'
import sys
from pathlib import Path
from zipfile import ZipFile
p=Path(sys.argv[1])
with ZipFile(p/'unsigned.apk','a') as f:
 for d in (p/'dex').glob('classes*.dex'): f.write(d,d.name)
PY
 "$BUILD_TOOLS/zipalign" -f 4 "$tmp/unsigned.apk" "$tmp/aligned.apk"
 "$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "${SIGNING_ALIAS:-edgeswitch}" \
   --ks-pass "file:$SIGNING_PASSWORD_FILE" --out "build/$target.apk" "$tmp/aligned.apk"
}
build_one search-device-fixture tests/search-device/fixture.xml "$ANDROID_JAR" tests/search-device/{EntryActivity,PublicActivity,PrivateActivity}.java
build_one search-device-test tests/search-device/instrumentation.xml "$ANDROID_JAR:build/java" tests/search-device/ExtendedSearchInstrumentation.java

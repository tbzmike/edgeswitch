#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${BUILD_TOOLS:?}" "${ANDROID_JAR:?}" "${ECJ_JAR:?}" "${SIGNING_KEYSTORE:?}" "${SIGNING_PASSWORD_FILE:?}"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
dir=tests/pin-recovery
package_apk() {
 local output=$1
 (cd "$tmp/dex"; zip -q ../resources.apk classes.dex)
 "$BUILD_TOOLS/zipalign" -f 4 "$tmp/resources.apk" "$tmp/aligned.apk"
 "$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "${SIGNING_ALIAS:-edgeswitch}" \
   --ks-pass "file:$SIGNING_PASSWORD_FILE" --out "$output" "$tmp/aligned.apk"
}
mkdir -p "$tmp/classes" "$tmp/dex"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$dir/Test.xml" -o "$tmp/resources.apk"
java -jar "$ECJ_JAR" -source 8 -target 8 -nowarn -classpath "$ANDROID_JAR:build/java" -d "$tmp/classes" "$dir/PinRecoveryTest.java"
"$BUILD_TOOLS/d8" --min-api 28 --lib "$ANDROID_JAR" --classpath build/java --output "$tmp/dex" $(find "$tmp/classes" -name '*.class')
package_apk build/pin-recovery-test.apk
rm -rf "$tmp/classes" "$tmp/dex"; mkdir -p "$tmp/classes" "$tmp/dex"
"$BUILD_TOOLS/aapt2" compile --dir "$dir/res" -o "$tmp/fixture-res.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$dir/Fixture.xml" "$tmp/fixture-res.zip" -o "$tmp/resources.apk"
java -jar "$ECJ_JAR" -source 8 -target 8 -nowarn -classpath "$ANDROID_JAR" -d "$tmp/classes" "$dir/Publisher.java" "$dir/Downloads.java" "$dir/PrivateTarget.java"
"$BUILD_TOOLS/d8" --min-api 28 --lib "$ANDROID_JAR" --output "$tmp/dex" $(find "$tmp/classes" -name '*.class')
package_apk build/pin-recovery-fixture.apk

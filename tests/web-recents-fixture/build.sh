#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" build
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest tests/web-recents-fixture/AndroidManifest.xml -o "$tmp/app.apk"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -classpath "$ANDROID_JAR" -d "$tmp/classes" tests/web-recents-fixture/*.java
"$BUILD_TOOLS/d8" --min-api 28 --lib "$ANDROID_JAR" --output "$tmp" $(find "$tmp/classes" -name '*.class')
(cd "$tmp"; zip -q app.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 "$tmp/app.apk" "$tmp/aligned.apk"
keytool -genkeypair -storetype PKCS12 -keystore "$tmp/fixture.p12" -storepass android -alias test -dname 'CN=EdgeSwitch test' -keyalg RSA -keysize 2048 -validity 30 >/dev/null 2>&1
"$BUILD_TOOLS/apksigner" sign --ks "$tmp/fixture.p12" --ks-pass pass:android --out build/web-recents-fixture.apk "$tmp/aligned.apk"

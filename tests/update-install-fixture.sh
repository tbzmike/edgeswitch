#!/usr/bin/env bash
# This standalone older-version fixture is ONLY signed with a disposable test key.
# The real production source, signing pin, release candidate and published APK are untouched.
set -euo pipefail
cd "$(dirname "$0")/.."
root="$PWD"
candidate=$(realpath "${1:?candidate APK}")
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
keytool -genkeypair -storetype PKCS12 -keystore "$temp/fixture.p12" -storepass android -alias fixture -dname "CN=EdgeSwitch disposable updater fixture" -keyalg RSA -keysize 2048 -validity 3 >/dev/null
cert=$(keytool -list -v -keystore "$temp/fixture.p12" -storepass android | awk '/SHA256:/{print tolower($2);exit}' | tr -d :)
[[ "$cert" =~ ^[a-f0-9]{64}$ ]]
cp -a src third-party build.sh RELEASES.md "$temp/"
mkdir -p "$temp/docs"
cp -a docs/public-release-history.md "$temp/docs/"
sed -i 's/versionCode="197" android:versionName="1.0.83"/versionCode="196" android:versionName="1.0.82"/' "$temp/src/main/AndroidManifest.xml"
sed -i "s/1daca23323cd7a83a58d17fba36f0ce47beb0f957ba47d0c0d7a13b15076a227/$cert/" "$temp/src/main/java/za/co/edgeswitch/sidebar/UpdateInstaller.java"
# Build independent test copy using the already verified dependencies.
(cd "$temp"; SHIZUKU_AAR_DIR="$root/build/shizuku" DHIZUKU_AAR_FILE="$root/build/dhizuku/dhizuku.aar" ZXING_CORE_JAR="$root/build/core-3.5.3.jar" ORT_AAR_FILE="$root/build/onnxruntime/ort.aar" bash build.sh)
"$BUILD_TOOLS/apksigner" sign --ks "$temp/fixture.p12" --ks-pass pass:android --out build/emulator-update-baseline.apk "$temp/build/unsigned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$temp/fixture.p12" --ks-pass pass:android --out build/emulator-update-target.apk "$candidate"
mkdir -p "$temp/classes" "$temp/dex"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -classpath "$ANDROID_JAR" -d "$temp/classes" tests/release-updater/InstallTest.java
"$BUILD_TOOLS/d8" --min-api 28 --lib "$ANDROID_JAR" --output "$temp/dex" $(find "$temp/classes" -name '*.class')
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest tests/release-updater/InstallManifest.xml -o "$temp/test.apk"
(cd "$temp/dex"; "$BUILD_TOOLS/aapt" add "$temp/test.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 "$temp/test.apk" "$temp/test-aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$temp/fixture.p12" --ks-pass pass:android --out build/emulator-update-installer-test.apk "$temp/test-aligned.apk"
for apk in build/emulator-update-{baseline,target,installer-test}.apk; do "$BUILD_TOOLS/apksigner" verify --print-certs "$apk" | grep -F "$cert"; done

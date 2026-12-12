#!/bin/bash
set -euo pipefail
: "${ANDROID_JAR:?Specify an Android 36 SDK jar}"
: "${BUILD_TOOLS:?Specify an Android 36 build tools directory}"
: "${XPOSED_API_JAR:?Specify the standalone Xposed compile-only API 82 jar}"
rm -rf build
mkdir -p build/classes build/dex
"$BUILD_TOOLS/aapt2" compile --dir res -o build/res.zip
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets build/res.zip -o build/base.apk
if [ -n "${ECJ_JAR:-}" ]; then
  java -jar "$ECJ_JAR" -8 -proc:none -cp "$ANDROID_JAR:$XPOSED_API_JAR" -d build/classes $(find src -name '*.java')
else
  java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -cp "$ANDROID_JAR:$XPOSED_API_JAR" -d build/classes $(find src -name '*.java')
fi
(cd build/classes && zip -q -r ../module-classes.jar .)
"$BUILD_TOOLS/d8" --lib "$ANDROID_JAR" --classpath "$XPOSED_API_JAR" --min-api 36 --output build/dex build/module-classes.jar
cp build/base.apk build/unsigned-raw.apk
(cd build/dex && zip -q ../unsigned-raw.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 build/unsigned-raw.apk build/EdgeSwitch-Pixel-Swipe-Bridge-unsigned.apk

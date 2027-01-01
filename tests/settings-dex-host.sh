#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?}"
: "${BUILD_TOOLS:?}"
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
mkdir "$out/fixture" "$out/dex" "$out/host"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -d "$out/fixture" tests/settings-dex/Fixture.java
mapfile -t classes < <(find "$out/fixture" -name '*.class')
"$BUILD_TOOLS/d8" --release --min-api 28 --lib "$ANDROID_JAR" --output "$out/dex" "${classes[@]}"
(cd "$out/dex" && zip -q "$out/fixture.apk" classes.dex)
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out/host" \
    src/main/java/za/co/edgeswitch/sidebar/SettingsDexXml.java tests/settings-dex/SettingsDexXmlTest.java
java -cp "$out/host" za.co.edgeswitch.sidebar.SettingsDexXmlTest "$out/fixture.apk"

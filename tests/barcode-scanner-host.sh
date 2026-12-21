#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=src/main/java/za/co/edgeswitch/sidebar
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
jar="$temp/core-3.5.3.jar"
if [[ -n "${ZXING_CORE_JAR:-}" ]]; then cp "$ZXING_CORE_JAR" "$jar"
else curl -fsSL --retry 4 --retry-max-time 90 --connect-timeout 10 --max-time 25 \
    https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar -o "$jar"; fi
(cd "$temp" && sha256sum --strict --check "$OLDPWD/third-party/zxing/3.5.3.sha256")
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$jar" -d "$temp" \
    "$root"/{ScanDecoder,ScanHistoryPolicy,RouteInput,SharedWebLinks}.java tests/barcode-scanner/ScanDecoderTest.java
java -cp "$jar:$temp" za.co.edgeswitch.sidebar.ScanDecoderTest

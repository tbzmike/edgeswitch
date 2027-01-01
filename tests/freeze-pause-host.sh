#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set ANDROID_JAR to the Android API 36 android.jar}"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$ANDROID_JAR" -d "$out" \
    src/main/java/za/co/edgeswitch/sidebar/FreezePause.java tests/freeze-pause/PolicyTest.java
java -cp "$out:$ANDROID_JAR" za.co.edgeswitch.sidebar.PolicyTest

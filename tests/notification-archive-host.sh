#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set ANDROID_JAR for the Android 36 API}"
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options \
    -classpath "$ANDROID_JAR" -d "$out" \
    "$p"/NotificationArchive{Policy,Wire,Import}.java tests/NotificationArchive{Policy,Wire}Test.java
for name in Policy Wire; do
    java -cp "$out:$ANDROID_JAR" "za.co.edgeswitch.sidebar.NotificationArchive${name}Test"
done

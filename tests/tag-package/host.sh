#!/usr/bin/env bash
# Run after build.sh. Reuses the compiled app classes and a tiny ComponentName test stub.
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${ANDROID_JAR:?Set Android API 36 android.jar as in build.sh}"
classes=${TAG_APP_CLASSES:-build/java}
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
classpath="$ANDROID_JAR:$classes"
files=("$src/TagSettingsActivity.java" tests/host/android/content/ComponentName.java tests/tag-package/TagPackageTest.java)
if [[ -n "${ECJ_JAR:-}" ]]; then
    java -jar "$ECJ_JAR" -8 -nowarn -cp "$classpath" -d "$out" "${files[@]}"
else
    javac -source 8 -target 8 -cp "$classpath" -d "$out" "${files[@]}"
fi
java -cp "$out:$classes:$ANDROID_JAR" za.co.edgeswitch.sidebar.TagPackageTest

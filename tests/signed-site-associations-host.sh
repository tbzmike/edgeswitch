#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?}"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$ANDROID_JAR" -d "$tmp" \
 src/main/java/za/co/edgeswitch/sidebar/SignedSiteAssociations.java tests/SignedSiteAssociationsTest.java
java -cp "$tmp:$ANDROID_JAR" za.co.edgeswitch.sidebar.SignedSiteAssociationsTest

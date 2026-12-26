#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -d "$tmp" \
    "$src/ScreenAiPrivacy.java" "$src/ScreenAiCloudPolicy.java" "$src/ScreenAiCloudConfig.java" \
    "$src/ScreenAiCloudMedia.java" tests/screen-ai-cloud/CloudPolicyTest.java
java -cp "$tmp" za.co.edgeswitch.sidebar.CloudPolicyTest

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$temp" \
    src/main/java/za/co/edgeswitch/sidebar/IconPackMapping.java tests/icon-pack/IconPackMappingTest.java
java -ea -cp "$temp" za.co.edgeswitch.sidebar.IconPackMappingTest

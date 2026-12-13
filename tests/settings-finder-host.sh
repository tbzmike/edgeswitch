#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
d=$(mktemp -d)
trap 'rm -rf "$d"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$d" src/main/java/za/co/edgeswitch/sidebar/SettingsMatch.java tests/SettingsMatchTest.java
java -cp "$d" za.co.edgeswitch.sidebar.SettingsMatchTest

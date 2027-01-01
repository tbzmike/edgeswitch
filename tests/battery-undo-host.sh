#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" "$src"/{BatteryOptimizationPolicy,BatteryUndoJournal}.java tests/BatteryUndoJournalTest.java
java -cp "$out" za.co.edgeswitch.sidebar.BatteryUndoJournalTest

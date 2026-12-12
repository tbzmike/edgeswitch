#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
src=src/za/co/edgeswitch/pixelsearch
java -m jdk.compiler/com.sun.tools.javac.Main -d "$classes" \
  "$src"/{DrawerTransition,HandoffWait,SplitRequestGate,TapGate}.java tests/*.java
for test in DrawerTransitionTest HandoffWaitTest SplitRequestGateTest TapGateTest; do
  java -cp "$classes" "za.co.edgeswitch.pixelsearch.$test"
done

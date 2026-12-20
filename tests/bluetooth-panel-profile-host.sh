#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" \
  src/main/java/za/co/edgeswitch/sidebar/{BluetoothRulePolicy,BluetoothPanelProfilePolicy}.java \
  tests/BluetoothPanelProfilePolicyTest.java
java -cp "$tmp" za.co.edgeswitch.sidebar.BluetoothPanelProfilePolicyTest

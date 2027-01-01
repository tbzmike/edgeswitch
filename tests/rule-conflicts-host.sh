#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=src/main/java/za/co/edgeswitch/sidebar
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" "$root"/{RuleConflictPolicy,AutoFreezePolicy,BluetoothRulePolicy}.java tests/RuleConflictPolicyTest.java
java -cp "$tmp" za.co.edgeswitch.sidebar.RuleConflictPolicyTest

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" src/main/java/za/co/edgeswitch/sidebar/BatteryOptimizationPolicy.java tests/BatteryOptimizationPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.BatteryOptimizationPolicyTest

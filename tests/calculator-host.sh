#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d "$tmp" \
  src/main/java/za/co/edgeswitch/sidebar/Calculator.java src/main/java/za/co/edgeswitch/sidebar/CalculatorHistoryPolicy.java tests/CalculatorTest.java
java -cp "$tmp" za.co.edgeswitch.sidebar.CalculatorTest

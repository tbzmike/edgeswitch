#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
javac -d "$tmp" src/main/java/za/co/edgeswitch/sidebar/AppLockControlPolicy.java tests/AppLockControlPolicyTest.java
java -cp "$tmp" za.co.edgeswitch.sidebar.AppLockControlPolicyTest

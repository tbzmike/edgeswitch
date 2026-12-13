#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
pkg=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" "$pkg"/{SearchRank,SavedWebMatch,RecentLimit,AppOrder}.java tests/{SavedWebMatchTest,RecentLimitTest}.java
for test in SavedWebMatchTest RecentLimitTest;do java -cp "$tmp" "za.co.edgeswitch.sidebar.$test";done

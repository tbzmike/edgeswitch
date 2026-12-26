#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$work" "$src"/{SemanticWork,SemanticVectorIndex,SemanticBatchCommit}.java tests/SemanticRefreshHostTest.java
java -cp "$work" za.co.edgeswitch.sidebar.SemanticRefreshHostTest

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" "$p"/{AppFeaturePolicy,SearchRank}.java tests/app-feature-search/AppFeaturePolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.AppFeaturePolicyTest
java -m jdk.compiler/com.sun.tools.javac.Main -classpath "$out" -d "$out" "$p/AppFeatureSearch.java" \
  $(find tests/app-feature-search/fixture -name '*.java' | sort) tests/app-feature-search/AppFeatureDiscoveryTest.java
java -cp "$out" za.co.edgeswitch.sidebar.AppFeatureDiscoveryTest

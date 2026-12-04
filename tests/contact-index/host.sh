#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$work" "$src"/{SearchRank,ContactSearchPolicy,ContactIndexMatch}.java tests/contact-index/ContactIndexMatchTest.java
java -cp "$work" za.co.edgeswitch.sidebar.ContactIndexMatchTest

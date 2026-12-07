#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" \
    "$p"/Backup{Archive,Document}.java $(find tests/backup/host -name '*.java')
java -cp "$out" za.co.edgeswitch.sidebar.BackupArchiveHostTest

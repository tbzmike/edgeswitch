#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" \
    "$p"/NotificationArchive{Wire,Root}.java $(find tests/notification-archive-fixture -name '*.java')
root=za.co.edgeswitch.sidebar.NotificationArchiveRoot
java -cp "$out" "$root" | java -cp "$out" za.co.edgeswitch.sidebar.ArchiveRootOutput
for block in archive.fake.uid=2000 archive.fake.profile=10 archive.fake.deny=true; do
    if java "-D$block" -cp "$out" "$root" > "$out/rejected.bin"; then
        echo "Unexpected success: $block" >&2; exit 1
    fi
    test ! -s "$out/rejected.bin"
done
echo 'Root helper fixture: owner row imported, other profile filtered, non-root/other active user/API refusal returned no data.'

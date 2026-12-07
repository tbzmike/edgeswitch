#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" \
 "$p"/NotificationArchive{Schedule,Interval}.java $(find tests/notification-archive-schedule-fixture -name '*.java')
java -cp "$out" za.co.edgeswitch.sidebar.NotificationArchiveScheduleTest
python - <<'PY'
from pathlib import Path
s=Path('src/main/java/za/co/edgeswitch/sidebar/SidebarService.java').read_text()
assert 'bar.addView(archive,archiveSize)' in s and 'if(frame==panel)showArchive(null)' in s
assert 'archiveViewer=new NotificationArchiveView(windowContext,true,state,' in s
assert 'switchMode(Bundle state)' in s and 'NotificationArchiveActivity.panelTaskIntent(SidebarService.this,state)' in s
m=Path('src/main/AndroidManifest.xml').read_text()
assert 'android:name=".NotificationArchiveActivity" android:exported="false"' in m
print('Archive route: title bar opens the floating archive; fullscreen stays non-exported.')
PY

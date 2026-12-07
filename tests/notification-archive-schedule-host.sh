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
assert 'bar.addView(archive,archiveSize)' in s and 'archive.setOnClickListener(v->openNotificationArchive(frame))' in s
assert 'if(panel!=owner||splitFirst!=null)return;' in s
assert 'startActivity(NotificationArchiveActivity.panelTaskIntent(this));' in s
m=Path('src/main/AndroidManifest.xml').read_text()
assert 'android:name=".NotificationArchiveActivity" android:exported="false"' in m
print('Archive panel route: common sidebar title bar links to non-exported archive activity.')
PY

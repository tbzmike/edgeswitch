#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" \
    "$p"/NotificationArchive{Match,PowerPolicy}.java tests/NotificationArchiveInteractionTest.java
java -cp "$out" za.co.edgeswitch.sidebar.NotificationArchiveInteractionTest
python - <<'PY'
from pathlib import Path
p=Path('src/main/java/za/co/edgeswitch/sidebar')
a=(p/'NotificationArchiveActivity.java').read_text()
assert 'title=selectable(17)' in a and 'body=selectable(15)' in a and 'raw=selectable(16)' in a
assert 'adapter.notifyDataSetChanged()' in a and 'text.setSpan(new BackgroundColorSpan' in a
t=(p/'ArchiveSelectableText.java').read_text()
assert 'setTextIsSelectable(true)' in t and 'android.content.extra.IS_SENSITIVE' in t
s=(p/'SidebarService.java').read_text()
assert 'registerLocal(archivePowerReceiver,new IntentFilter(Intent.ACTION_POWER_CONNECTED))' in s
assert 'NotificationArchiveStore.readOnPower(app)' in s and 'EXTRA_PLUGGED' in s
assert 'showArchiveTimestamp(panel.archiveTimestamp)' in s and 'DateFormat.getDateTimeInstance(' in s
m=Path('src/main/AndroidManifest.xml').read_text()
assert 'android.intent.action.ACTION_POWER_CONNECTED' not in m
print('Wiring: selection and live spans, date and time, and opt-in service-scoped power receiver verified.')
PY

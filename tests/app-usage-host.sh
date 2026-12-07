#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" "$src/UsageSessions.java" tests/UsageSessionsTest.java
java -cp "$out" za.co.edgeswitch.sidebar.UsageSessionsTest
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
base=Path('src/main/java/za/co/edgeswitch/sidebar')
manifest=ET.parse('src/main/AndroidManifest.xml').getroot()
ns='{http://schemas.android.com/apk/res/android}'
assert any(x.get(ns+'name')=='android.permission.PACKAGE_USAGE_STATS' for x in manifest.findall('uses-permission'))
usages=[x for x in manifest.find('application') if 'AppUsage' in x.get(ns+'name','')]
assert len(usages)==1 and usages[0].tag=='activity' and usages[0].get(ns+'exported')=='false'
callers=[p.name for p in base.glob('*.java') if 'AndroidUsageSnapshot.read(' in p.read_text()]
assert callers==['AppUsageView.java']
viewer=(base/'AppUsageView.java').read_text()
activity=(base/'AppUsageActivity.java').read_text()
assert viewer.count('refreshUsage()')==2
assert 'refresh.setOnClickListener(v -> refreshUsage())' in viewer
assert 'refreshTask.cancel(true)' in viewer and 'FLAG_SECURE' in activity
assert 'extends LinearLayout' in viewer and 'AlertDialog' not in viewer and 'PopupMenu' not in viewer
assert 'state.putLong("token",token)' in viewer and 'state.putString(' not in viewer
assert 'SidebarService.OPEN_USAGE' in activity and 'viewer.handoff()' in activity
assert 'R.drawable.ic_sidebar_usage' in (base/'SidebarService.java').read_text()
data=(base/'AndroidUsageSnapshot.java').read_text()
for blocked in ['SharedPreferences','SQLite','JobScheduler','AlarmManager','NotificationListenerService','HttpURLConnection','openFileOutput']:
    assert blocked not in data, blocked
print('App usage service boundary: direct Android reads only on the viewer Refresh tap; no storage or scheduled capture.')
PY

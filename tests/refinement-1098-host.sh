#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" "$p/SearchRank.java" tests/PreviousSearchRank.java tests/PreparedSearchRankTest.java
java -Xmx256m -cp "$out" za.co.edgeswitch.sidebar.PreparedSearchRankTest
bash tests/app-feature-search/host.sh
bash tests/deep-search-refresh-host.sh
python3 - <<'PY'
from pathlib import Path
p=Path('src/main/java/za/co/edgeswitch/sidebar')
s=(p/'SidebarService.java').read_text()
assert 'boolean settings=app.isSetting(!needle.isEmpty())' in s
assert '&& !app.isSetting' not in s or 'app.isSetting(true)' in s
assert 'action!=null&&action.appFeature' in s
assert 'SavedShortcuts.Suppression suppression=searchKey.isEmpty()?null:new SavedShortcuts.Suppression(this)' in s
c=(p/'ScreenAiController.java').read_text()
assert 'main.removeCallbacks(retryRead)' in c
assert 'target.same(current)' in c
assert 'focusRetried=true' in c
assert 'SystemClock.sleep(1200)' not in c
d=(p/'AutoFreezeActivity.java').read_text().split('private void showDiagnostics()',1)[1].split('private void newAppEnrollment',1)[0]
for prohibited in ('AutoFreeze.change(', 'startService(', 'Runtime.getRuntime()', 'forceStop', 'NotificationArchiveStore.liveOptIn('):
    assert prohibited not in d, prohibited
print('PASS: scoped feature inclusion, search suppression snapshot and one-shot/cancelled diagnostic paths.')
PY

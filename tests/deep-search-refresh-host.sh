#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" \
 "$p/SearchRank.java" "$p/SettingsEntryKey.java" tests/DeepSearchRefreshTest.java
java -cp "$out" za.co.edgeswitch.sidebar.DeepSearchRefreshTest
python - <<'PY'
from pathlib import Path
p=Path('src/main/java/za/co/edgeswitch/sidebar')
service=(p/'SidebarService.java').read_text()
manual=(p/'ManualData.java').read_text()
assert 'close.setOnClickListener(v->{if(filesPanel!=null)filesPanel.refresh();else refreshData(true);})' in service
assert 'ManualData.commit(this,revision,result,full)' in service
assert 'deepSettings=full?SystemPages.discover(context,cancel):SystemPages.cached(context)' in service
assert 'appFeatures=full?AppFeatureSearch.collect(context,cancel):AppFeatureSearch.cached(context)' in service
assert 'if(revision!=requested) return;' in manual
assert 'saveSearchIndex && snapshot.catalog!=null && snapshot.catalog.searchIndexUpdated' in manual
assert 'AppFeatureSearch.commit(c,snapshot.catalog.appFeatures)' in manual
assert 'SystemPages.commit(c,snapshot.catalog.deepSettings)' in manual
assert 'SystemPages.resolve(this,app.page)' in service
assert 'if(full)throw ex' in service
print('Deep-search wiring: existing Refresh requests full discovery, enforces current revision and preserves cached routes on a failed scan.')
PY

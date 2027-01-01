#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
python - <<'PY'
from pathlib import Path
import re
p=Path('src/main/java/za/co/edgeswitch/sidebar')
a=(p/'NotificationArchiveActivity.java').read_text()
s=(p/'SidebarService.java').read_text()
m=(p/'MainActivity.java').read_text()
manifest=Path('src/main/AndroidManifest.xml').read_text()
section=manifest.split('name=".NotificationArchiveActivity"',1)[1].split('/>',1)[0]
assert 'android:exported="false"' in section
assert 'android:excludeFromRecents="true"' in section and 'android:taskAffinity=""' in section
assert 'android:enableOnBackInvokedCallback="true"' in section
assert 'Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP' in a
assert 'WindowManager.LayoutParams.FLAG_SECURE' in a
assert 'archiveBack=this::returnToPanel' in a
assert 'unregisterOnBackInvokedCallback(archiveBack)' in a
back=a.split('private void returnToPanel()',1)[1].split('private void showFloating',1)[0]
assert back.index('selection.finish()')<back.index('archive.consumeBack()')<back.index('showFloating(')
assert 'setAction(SidebarService.OPEN_FROM_ARCHIVE).putExtra(EXTRA_VIEW_STATE,state)' in a
assert 'archive.setOnClickListener(v->openFloatingViewer(SidebarService.OPEN_FROM_ARCHIVE))' in m
assert 'if ((fromArchive||fromFiles||fromUsage) && (running || searchOnly))' in s
assert 'searchOnly = openSearch || fromArchive || fromFiles || fromUsage;' in s
assert re.search(r'if\s*\(fromArchive\)\s*\{?\s*showArchive\(archiveState\);', s)
assert 'panel.addView(archiveViewer,' in s
assert 'current.flags|=WindowManager.LayoutParams.FLAG_SECURE;' in s
assert 'archiveViewer.consumeBack()' in s and 'running = !searchOnly;' in s
v=(p/'NotificationArchiveView.java').read_text()
assert 'Back to EdgeSwitch panel' in v and 'Open notification archive fullscreen' in v
assert 'if(inline!=null)' in v
print('Archive navigation: both entries float first, secure overlay, optional fullscreen and Back preserve state.')
PY

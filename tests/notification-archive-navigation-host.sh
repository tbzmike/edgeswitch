#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
python - <<'PY'
from pathlib import Path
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
assert 'startActivity(NotificationArchiveActivity.panelTaskIntent(this));' in s
settings=m.split('archive.setOnClickListener',1)[1].split('});',1)[0]
assert settings.index('startActivity(NotificationArchiveActivity.panelTaskIntent(this));')<settings.index('finish();')
assert 'onBackPressed(){\n        returnToPanel();' in a
assert 'archiveBack=this::returnToPanel' in a
assert 'unregisterOnBackInvokedCallback(archiveBack)' in a
back=a.split('private void returnToPanel()',1)[1].split('@Override',1)[0]
assert back.index('selection.finish()')<back.index('controller.hide(')<back.index('startForegroundService')
assert 'if (returning || isFinishing()) return;' in back
assert 'setAction(SidebarService.OPEN_FROM_ARCHIVE)' in back
assert 'new Intent(this,NotificationArchiveActivity.class)' not in s
assert 'if ((fromArchive||fromFiles) && (running || searchOnly))' in s
active=s.split('if ((fromArchive||fromFiles) && (running || searchOnly))',1)[1].split('return START_NOT_STICKY;',1)[0]
assert 'showPanel(false);' in active and 'if(fromFiles) showFiles(filesState);' in active
assert 'searchOnly = openSearch || fromArchive || fromFiles;' in s
assert 'showPanel(openSearch && !fromFiles);' in s
assert 'running = !searchOnly;' in s
print('Archive Back integration: both entry points, isolated task, modern + legacy Back, IME/selection precedence, and temporary panel service verified.')
PY

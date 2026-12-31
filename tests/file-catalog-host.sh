#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set ANDROID_JAR to platform android.jar}"
temp=$(mktemp -d); trap 'rm -rf "$temp"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -cp "$ANDROID_JAR" -d "$temp" \
    "$src/FileWalk.java" "$src/SharedPath.java" tests/SharedPathTest.java "$src/FilesCatalog.java" tests/FilesCatalogTest.java
java -cp "$temp:$ANDROID_JAR" za.co.edgeswitch.sidebar.FilesCatalogTest
java -cp "$temp" za.co.edgeswitch.sidebar.SharedPathTest
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
ns='{http://schemas.android.com/apk/res/android}'
m=ET.parse('src/main/AndroidManifest.xml').getroot()
perms={n.get(ns+'name') for n in m.findall('uses-permission')}
assert 'android.permission.MANAGE_EXTERNAL_STORAGE' in perms
assert not any(x in perms for x in ['android.permission.WRITE_EXTERNAL_STORAGE',
    'android.permission.READ_EXTERNAL_STORAGE','android.permission.READ_MEDIA_IMAGES','android.permission.READ_MEDIA_VIDEO',
    'android.permission.READ_MEDIA_AUDIO'])
for name in ('.FilesActivity','.FilesFolderPickerActivity'):
    child=next(x for x in m.find('application').findall('activity') if x.get(ns+'name')==name)
    assert child.get(ns+'exported')=='false'
src=Path('src/main/java/za/co/edgeswitch/sidebar')
picker=(src/'FilesFolderPickerActivity.java').read_text()
folders=(src/'FilesFolders.java').read_text()
service=(src/'SidebarService.java').read_text()
assert 'Intent.ACTION_OPEN_DOCUMENT_TREE' in picker
assert 'FLAG_GRANT_WRITE_URI_PERMISSION' in picker and 'permission.isWritePermission()' in folders
assert 'result.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION' in folders
assert 'panel.addView(filesPanel,' in service and 'filesTab = tab(tabs,"Files",5)' in service
provider=next(x for x in m.find('application').findall('provider') if x.get(ns+'name')=='.SharedFileProvider')
assert provider.get(ns+'exported')=='false' and provider.get(ns+'grantUriPermissions')=='true'
src_provider=(src/'SharedFileProvider.java').read_text()
assert 'MODE_READ_ONLY' in src_provider and 'MODE_WRITE' not in src_provider
assert src_provider.count('throw new UnsupportedOperationException()')==3
print('Files boundary: floating panel, private read-only provider with individual grants, optional folder picker.')
PY

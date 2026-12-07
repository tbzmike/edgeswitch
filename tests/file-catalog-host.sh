#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set ANDROID_JAR to platform android.jar}"
temp=$(mktemp -d); trap 'rm -rf "$temp"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -cp "$ANDROID_JAR" -d "$temp" \
    "$src/FileWalk.java" "$src/FilesCatalog.java" tests/FilesCatalogTest.java
java -cp "$temp:$ANDROID_JAR" za.co.edgeswitch.sidebar.FilesCatalogTest
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
ns='{http://schemas.android.com/apk/res/android}'
m=ET.parse('src/main/AndroidManifest.xml').getroot()
perms={n.get(ns+'name') for n in m.findall('uses-permission')}
assert not any(x in perms for x in ['android.permission.MANAGE_EXTERNAL_STORAGE','android.permission.WRITE_EXTERNAL_STORAGE',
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
assert 'FLAG_GRANT_WRITE_URI_PERMISSION' not in picker+folders
assert 'panel.addView(filesPanel,' in service and 'filesTab = tab(tabs,"Files",5)' in service
print('Files boundary: floating panel, private helper screens and selected-folder read permission only.')
PY

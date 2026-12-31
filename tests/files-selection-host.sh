#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d);trap 'rm -rf "$tmp"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" "$src/SharedPath.java" "$src/FileBatchPolicy.java" "$src/ScopedFileSelection.java" tests/FileBatchPolicyTest.java
java -cp "$tmp" za.co.edgeswitch.sidebar.FileBatchPolicyTest
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as E
root=E.parse('src/main/AndroidManifest.xml').getroot();ns='{http://schemas.android.com/apk/res/android}'
app=root.find('application')
assert next(a for a in app.findall('activity') if a.get(ns+'name')=='.FileBatchShareActivity').get(ns+'exported')=='false'
assert next(a for a in app.findall('activity') if a.get(ns+'name')=='.EnableActivity').get(ns+'exported')=='false'
base=Path('src/main/java/za/co/edgeswitch/sidebar'); share=(base/'ShareRouting.java').read_text(); public=(base/'ShareWithActivity.java').read_text(); provider=(base/'SharedFileProvider.java').read_text();ops=(base/'FileBatchOps.java').read_text()
assert 'ownedSelection&&SharedFiles.own(uri)' in share and 'inspect(c,in,resolveType,false)' in share
assert 'protected boolean ownedSelection(){return false;}' in public and 'FLAG_GRANT_WRITE_URI_PERMISSION' not in share
assert 'MODE_READ_ONLY' in provider and 'MODE_WRITE' not in provider and 'throw new UnsupportedOperationException()' in provider
assert 'StandardOpenOption.CREATE_NEW' in ops and 'EnumSet.noneOf(FileVisitOption.class)' in ops and 'FLAG_SUPPORTS_DELETE' in ops
assert 'FLAG_SUPPORTS_RENAME' in ops and 'FLAG_DIR_SUPPORTS_CREATE' in ops and 'previous.contains(fresh)' in ops
print('PASS: private internal file-share route, read-only outgoing grants, no implicit write rights, explicit provider capabilities, non-overwriting local writes and no-follow traversal.')
PY

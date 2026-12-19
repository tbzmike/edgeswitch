#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" "$src"/{FileOpenPolicy,FileImageLimits,MarkdownPreview}.java tests/{FileOpenPolicyTest,FilePreviewTest}.java
java -cp "$out" za.co.edgeswitch.sidebar.FileOpenPolicyTest
java -cp "$out" za.co.edgeswitch.sidebar.FilePreviewTest
if [[ -n ${ANDROID_JAR:-} ]]; then
    java -m jdk.compiler/com.sun.tools.javac.Main -cp "$ANDROID_JAR:$out" -d "$out" "$src"/{FilesOpener,FileImageLimits,SharedFiles,SharedPath,FileWalk,FilesCatalog,PickerCapabilities,PickerMatch}.java
fi
python3 - <<'PY'
from pathlib import Path
s=Path("src/main/java/za/co/edgeswitch/sidebar/FilesOpener.java").read_text()
assert "FLAG_GRANT_READ_URI_PERMISSION" in s
assert "FLAG_GRANT_WRITE_URI_PERMISSION" not in s
assert "FLAG_GRANT_PREFIX_URI_PERMISSION" not in s and "!hasTemporaryRead(c,uri)" in s
assert "FLAG_GRANT_PERSISTABLE_URI_PERMISSION" not in s
assert 'openAssetFileDescriptor(file.uri,"r",signal)' in s
assert ".setComponent(choice.component)" in s and "MATCH_DEFAULT_ONLY" in s
assert "checkUriPermission(uri" in s and "DocumentsContract.isDocumentUri" in s
assert "MATCH_DISABLED_COMPONENTS" in s and "MATCH_DISABLED_UNTIL_USED_COMPONENTS" in s
assert "find(context,file.uri,choice.mime,false,file.external,current)" in s and "!hasReadGrant(context,file.uri)" in s
assert "!componentEnabled || (!appEnabled&&!includeDisabled)" in s
assert 'request.getExtras()' not in s and 'clip.getItemCount()!=1' in s
assert 'context.grantUriPermission(pkg,file.uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)' in s
assert 'context.revokeUriPermission(granted,uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)' in s
assert 'context.startActivityForResult(launch,request)' in s
o=Path("src/main/java/za/co/edgeswitch/sidebar/OpenWithActivity.java").read_text()
assert 'if(result==RESULT_OK)deliverAfterThaw()' in o and 'revokeViewerGrant()' in o
assert 'RECEIVED_PREFS="received_file_openers"' in s
import xml.etree.ElementTree as ET
a='{http://schemas.android.com/apk/res/android}'
m=ET.parse("src/main/AndroidManifest.xml")
for n in m.findall("./application/activity"):
    if n.attrib.get(a+"name")==".OpenWithActivity":
        assert n.attrib[a+"exported"]=="true"
        i=n.find("intent-filter")
        assert i.find("action").attrib[a+"name"]=="android.intent.action.VIEW"
        assert i.find("data").attrib=={a+"scheme":"content",a+"mimeType":"*/*"}
    if n.attrib.get(a+"name")==".EnableActivity":
        assert n.attrib[a+"exported"]=="false"
print("File opener access: one selected document, exact read-only grants, and explicit compatible app.")
PY

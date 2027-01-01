#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PY'
from pathlib import Path
from xml.etree import ElementTree as ET
base=Path("src/main")
src=base/"java/za/co/edgeswitch/sidebar"
manifest=ET.parse(base/"AndroidManifest.xml").getroot()
android="{http://schemas.android.com/apk/res/android}"
act=next(a for a in manifest.findall("application/activity") if a.get(android+"name")==".ShareWithActivity")
assert act.get(android+"exported")=="true"
assert act.get(android+"theme")=="@style/FilePickerTheme"
actions={a.get(android+"name") for a in act.findall("intent-filter/action")}
assert actions=={"android.intent.action.SEND","android.intent.action.SEND_MULTIPLE"}
query_actions={a.get(android+"name") for a in manifest.findall("queries/intent/action")}
assert actions<=query_actions
router=(src/"ShareRouting.java").read_text()
outbound=router[router.index("        Intent intent(){"):router.index("        boolean canRead(")]
assert "FLAG_GRANT_READ_URI_PERMISSION" in outbound
for forbidden in ("FLAG_GRANT_WRITE_URI_PERMISSION","FLAG_GRANT_PREFIX_URI_PERMISSION",
                  "FLAG_GRANT_PERSISTABLE_URI_PERMISSION","new Intent(in)","putExtras","grantUriPermission"):
    assert forbidden not in outbound, forbidden
assert 'MAX_URIS=32' in router and 'getIntent()!=null)return null' in router and '!payload.canRead(c)' in router
assert 'ai.exported' in router and 'c.getPackageName().equals(ai.packageName)' in router
ui=(src/"ShareWithActivity.java").read_text()
assert ui.count("route(choice,remember.isChecked())")==1 and 'PickerWindow.attach(this,body)' in ui
assert 'windows.row(row,palette,choice.component,choice.label,true' in ui
assert 'route(choice,remember.isChecked(),mode,false)' in ui
window=router[router.index("    static boolean launchWindow("):router.index("    static ComponentName remembered(")]
assert 'Choice current=find(c,p,chosen)' in window and 'current.disabled' in window
assert 'p.intent().setComponent(current.component)' in window
assert 'FLAG_ACTIVITY_MULTIPLE_TASK' in window and 'grantUriPermission' not in window
assert 'FLAG_GRANT_WRITE_URI_PERMISSION' not in window and 'FLAG_GRANT_PERSISTABLE_URI_PERMISSION' not in window
assert 'ShareRouting.launchWindow(this,original,live.component,options)' in ui
assert 'Intent.FLAG_ACTIVITY_MULTIPLE_TASK),options)' in window
# Native options do not extend the read-only URI permission contract.
assert 'button("Clear default"' in ui and 'targetComponent' not in ui
enable=(src/"EnableActivity.java").read_text()
assert 'ShareRouting.find(this,chosenShare,target)' in enable
assert 'ShareRouting.launch(this,chosenShare,target)' in enable
print("PASS: Share filters, chooser-only target launch, bounded exact read transfer, frozen revalidation and visible defaults.")
PY
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" src/main/java/za/co/edgeswitch/sidebar/PickerMatch.java tests/PickerMatchTest.java
java -cp "$tmp" za.co.edgeswitch.sidebar.PickerMatchTest
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" src/main/java/za/co/edgeswitch/sidebar/SharedWebLinks.java tests/SharedWebLinksTest.java
java -cp "$tmp" za.co.edgeswitch.sidebar.SharedWebLinksTest

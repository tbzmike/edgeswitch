#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as E
a='{http://schemas.android.com/apk/res/android}'
m=E.parse('src/main/AndroidManifest.xml')
service=next(n for n in m.findall('./application/service') if n.get(a+'name')=='.ForegroundEnableService')
assert service.get(a+'permission')=='android.permission.BIND_ACCESSIBILITY_SERVICE'
cfg=E.parse('src/main/res/xml/foreground_enable_service.xml').getroot()
assert cfg.get(a+'canRetrieveWindowContent')=='false'
assert cfg.get(a+'accessibilityEventTypes')=='typeWindowStateChanged'
s=Path('src/main/java/za/co/edgeswitch/sidebar/ForegroundEnableService.java').read_text()
for expected in ['info.packageNames=!newExcluded.isEmpty()?null', 'visibilityChanged==null', 'newTargets.isEmpty()?new String[]{getPackageName()}', 'if(!targets.contains(pkg)||pkg.equals(active))return', 'shouldHide!=hidden&&isActivity(pkg,event.getClassName())', 'EnableRuleRun.forRule(this,pkg,EnableRuleReport.DETECTION', 'pkg.equals(active)', 'pending.retainAll(targets)', 'run.close()', 'ManualData.interactive(this)']:
    assert expected in s, expected
for forbidden in ['getRootInActiveWindow','getSource()','getWindows()','postDelayed','Timer','startActivity(']:
    assert forbidden not in s, forbidden
print('PASS: explicit handle exclusions with package-filtered defaults, no node access, no polling, cancellation and existing enable execution.')
PY

tm=$(mktemp -d)
trap 'rm -rf "$tm"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tm" src/main/java/za/co/edgeswitch/sidebar/RuleEventBudget.java tests/RuleEventBudgetTest.java
java -cp "$tm" za.co.edgeswitch.sidebar.RuleEventBudgetTest
python3 - <<'PYCODE'
from pathlib import Path
s=Path('src/main/java/za/co/edgeswitch/sidebar')
foreground=(s/'ForegroundEnableService.java').read_text()
assert 'info.eventTypes=newTargets.isEmpty()&&newExcluded.isEmpty()?0:' in foreground
assert 'budget.invalidate(owner)' in foreground and 'watchPackageChanges(!targets.isEmpty())' in foreground
idle=(s/'AutoFreeze.java').read_text()
assert 'new ShizukuRecents(c,"idle",false)' in idle and 'if(preconnect&&access!=null' in idle
assert 'ForegroundEnableService.packageChanged(pkg)' in idle
assert 'eagerExternal&&!EmbeddedShizukuProvider.isEmbedded()' in (s/'ShizukuRecents.java').read_text()
keep=(s/'AccessibilityKeepAlive.java').read_text()
assert 'enabled(context)&&hasArmed(context)' in keep and 'if(!enabled(c)||!hasArmed(c))return;' in keep
print('PASS: no unused event delivery, idle pre-bind, or unarmed observer verification; real package invalidation remains connected.')
PYCODE

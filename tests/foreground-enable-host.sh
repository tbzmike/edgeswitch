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

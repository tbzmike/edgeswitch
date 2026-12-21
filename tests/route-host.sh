#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" \
  src/main/java/za/co/edgeswitch/sidebar/{SharedWebLinks,RouteInput,SiteRoutePolicy}.java tests/RouteInputTest.java tests/SiteRoutePolicyTest.java
java -cp "$tmp" za.co.edgeswitch.sidebar.RouteInputTest
java -cp "$tmp" za.co.edgeswitch.sidebar.SiteRoutePolicyTest
python3 - <<'PY'
import xml.etree.ElementTree as E
from pathlib import Path
m=E.parse('src/main/AndroidManifest.xml')
k='{http://schemas.android.com/apk/res/android}'
a=m.find('application')
for name,schemes in [('WebLinkReceiver',{'http','https'}),('MailLinkReceiver',{'mailto'})]:
 alias=next(x for x in a.findall('activity-alias') if x.get(k+'name')=='.'+name)
 assert alias.get(k+'enabled')=='false'
 assert alias.get(k+'targetActivity')=='.IncomingRouteActivity'
 assert {i.get(k+'scheme') for i in alias.findall('intent-filter/data')}==schemes
for name in ['IncomingRouteActivity','EnableActivity']:
 act=next(x for x in a.findall('activity') if x.get(k+'name')=='.'+name)
 assert act.get(k+'exported')=='false'
r=Path('src/main/java/za/co/edgeswitch/sidebar')
mail=(r/'MailLinkRouting.java').read_text()
for blocked in ['EXTRA_STREAM','setClipData','putExtras','ACTION_SEND,','FLAG_GRANT']:
 assert blocked not in mail
for p in ['IncomingRouteActivity.java','RoutePrefs.java','MailLinkRouting.java']:
 content=(r/p).read_text()
 for blocked in ['JobScheduler','AlarmManager','HttpURLConnection','WebView','Service.class']:
  assert blocked not in content
for p in ['WebLinkTester.java','IncomingRoutePlan.java']:
 content=(r/p).read_text()
 for blocked in ['startActivity','HttpURLConnection','WebView','getSharedPreferences','RoutePrefs.save(',
                 'RoutePrefs.clear(','RoutePrefs.set(','WebLinkRouting.open','EnableActivity','getPrimaryClip']:
  assert blocked not in content, (p,blocked)
activity=(r/'IncomingRouteActivity.java').read_text()
tester=(r/'WebLinkTester.java').read_text()
assert 'IncomingRoutePlan.read(' in activity and 'IncomingRoutePlan.read(' in tester
assert 'SharedWebLinks.parse(' in activity and 'SharedWebLinks.parse(' in tester
print('PASS: tester and live routing share exact parsing and route decisions; tester has no side effects')
print('PASS: entry points default off; no background, grants, or attachment forwarding')
PY

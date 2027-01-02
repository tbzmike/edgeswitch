#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/../.."
a(){ timeout 90 adb -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
source=za.co.edgeswitch.testfixture
target=za.co.edgeswitch.filehandler
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/chooser-window.xml >/dev/null && a exec-out cat /sdcard/chooser-window.xml; }
diag(){
 a shell dumpsys activity activities > diagnostics/chooser-window-tasks.txt || true
 a shell dumpsys window windows > diagnostics/chooser-window-windows.txt || true
 dump > diagnostics/chooser-window.xml || true
 python3 - <<'DIAG' || true
import xml.etree.ElementTree as E
print([(n.get('text'),n.get('content-desc'),n.get('enabled')) for n in E.parse('diagnostics/chooser-window.xml').iter('node') if n.get('text') or n.get('content-desc')])
DIAG
 a shell logcat -d -s AndroidRuntime:E EdgeSwitchWindow:V EdgeRecents:V > diagnostics/chooser-window-log.txt || true
}
trap diag ERR
xy(){
 dump | python3 -c 'import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and sys.argv[1] not in ("Search EdgeSwitch settings","Search apps or descriptions","Choose second app","Search other installed apps by name or package"):continue
 texts=(n.get("text",""),n.get("content-desc",""))
 needle=sys.argv[1]
 # Android framework buttons apply uppercase styling; data assertions
 # remain strictly case-sensitive, including URL query and fragment.
 if not needle.startswith(("WEB_OPEN_OK","READ_ONLY_OK","SHARE_OK")):
  texts=tuple(t.casefold() for t in texts);needle=needle.casefold()
 if any(t==needle or (sys.argv[2]=="prefix" and t.startswith(needle)) for t in texts):
  if sys.argv[3]=="enabled" and n.get("enabled")!="true": continue
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b: print((l+r)//2,(t+b)//2);break
else:sys.exit(1)' "$1" "${2:-exact}" "${3:-any}" 2>/dev/null
}
waitxy(){ for _ in {1..12};do if xy "$@";then return;fi;sleep .35;done;echo "Missing: $*" >&2; return 1; }
tap(){ local p; p=$(waitxy "$@");a shell input tap $p; }
taskid(){ a shell dumpsys activity activities | python3 -c 'import re,sys
for line in sys.stdin:
 if "Task{" in line and sys.argv[1] in line:
  m=re.search(r"#[0-9]+",line)
  if m:print(m.group(0)[1:]);break
else:sys.exit(1)' "$1"; }
begin(){
 a shell am force-stop "$source"; a shell am force-stop "$target";a shell input keyevent KEYCODE_HOME
 # HOME task transitions can arrive after am start on an emulator under
 # load. Let the launcher settle, and permit one actual source-start retry.
 sleep 2
 a shell am start -W -n "$source/.WindowSourceActivity" --es page "$1" >/dev/null || return 1
 if ! waitxy "Original source page: $1" >/dev/null;then
  a shell am start -W -n "$source/.WindowSourceActivity" --es page "$1" >/dev/null || return 1
  waitxy "Original source page: $1" >/dev/null || return 1
 fi
 taskid za.co.edgeswitch.testfixture.chooserwindow || return 1
}
a install -r --no-incremental build/emulator-fixture.apk
a install -r --no-incremental build/emulator-file-handler.apk
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
if [[ "${WINDOW_NATIVE:-0}" == 1 ]];then
 if [[ "${WINDOW_ROOT:-0}" == 1 ]];then
  python3 embedded-engine/smoke.py build/emulator-app.apk unused unused --own-only --release --root-own-only
 else
  python3 embedded-engine/smoke.py build/emulator-app.apk unused unused --own-only --release
 fi
 a shell settings put global enable_freeform_support 1
  a shell settings put global force_resizable_activities 1
else
 a install -r --no-incremental build/emulator-app.apk
 a shell pm clear "$pkg" >/dev/null
fi
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell am start -W -f 0x04000000 -n "$pkg/.MainActivity" >/dev/null
if [[ "${WINDOW_NATIVE:-0}" != 1 ]];then
 if ! pos=$(waitxy 'Skip all tutorials');then
  a shell am start -W -f 0x04000000 -n "$pkg/.MainActivity" >/dev/null
  pos=$(waitxy 'Skip all tutorials')
 fi
 a shell input tap $pos;tap 'Skip setup for now'
 if pos=$(xy 'Continue without sidebar');then a shell input tap $pos;fi
fi
if [[ "${WINDOW_CASE:-all}" == ordinary-panel-split || "${WINDOW_CASE:-all}" == ordinary-existing-split ]];then
 # Real panel and real authorized built-in engine. Do NOT opt in to general
 # automatic enable: only explicit pair selection authorizes the two thaws.
 tap 'Start EdgeSwitch'
 a shell input keyevent KEYCODE_HOME; sleep 3
 existing=""
 if [[ "$WINDOW_CASE" == ordinary-existing-split ]];then
   a shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$target/.Launcher" >/dev/null
   waitxy REDIRECT_DESTINATION_OK >/dev/null
   existing=$(taskid za.co.edgeswitch.filehandler.redirect)
   first='Fixture Text Reader';second='Edge Test App';firstInput=Fixture%sText%sReader;secondInput=Edge%sTest%sApp
 else
   a shell pm disable-user --user 0 "$source" >/dev/null
   a shell pm disable-user --user 0 "$target" >/dev/null
   a shell pm list packages -d "$source" |grep -F "package:$source"
   a shell pm list packages -d "$target" |grep -F "package:$target"
   first='Edge Test App';second='Fixture Text Reader';firstInput=Edge%sTest%sApp;secondInput=Fixture%sText%sReader
 fi
 for _ in {1..12};do
   a shell dumpsys window windows > diagnostics/ordinary-panel-before.txt
   handle=$(python3 - <<'HANDLE'
import re
s=open('diagnostics/ordinary-panel-before.txt').read()
for b in re.split(r'\n\s*Window #\d+',s):
 if 'EdgeSwitch handle' not in b.splitlines()[0]:continue
 m=re.search(r'\bframe=\[(\d+),(\d+)\]\[(\d+),(\d+)\]',b)
 if m:
  l,t,r,v=map(int,m.groups());print((l+r)//2,(t+v)//2);break
HANDLE
)
   [[ -n "$handle" ]] && break; sleep .5
 done
 [[ -n "$handle" ]]
 a shell input tap $handle
 if p=$(xy 'Show keyboard');then a shell input tap $p;fi
 a shell input text "$firstInput"
 tap "Split screen with $first" exact enabled
 if [[ -z "$existing" ]];then
    a shell pm list packages -d "$source" | grep -F "package:$source"
 fi
 tap 'Choose second app'
 a shell input text "$secondInput"
 tap "$second"
 for _ in {1..30};do
  a shell dumpsys activity activities > diagnostics/ordinary-panel-tasks.txt
  if grep -E "Task\\{.*$source.*mode=multi-window" diagnostics/ordinary-panel-tasks.txt &&
     grep -E "Task\\{.*$target.*mode=multi-window" diagnostics/ordinary-panel-tasks.txt;then break;fi
  sleep 1
 done
 grep -E "Task\\{.*$source.*visible=true.*mode=multi-window" diagnostics/ordinary-panel-tasks.txt
 grep -E "Task\\{.*$target.*visible=true.*mode=multi-window" diagnostics/ordinary-panel-tasks.txt
 if [[ -n "$existing" ]];then
    grep -E "Task\\{.*#$existing .*$target.redirect.*visible=true.*mode=multi-window" diagnostics/ordinary-panel-tasks.txt
 fi
 ! grep -E "Task\\{.*$pkg.*visible=true.*mode=fullscreen" diagnostics/ordinary-panel-tasks.txt
 a shell pm list packages -e "$source" | grep -F "package:$source"
 a shell pm list packages -e "$target" | grep -F "package:$target"
 a shell dumpsys window windows > diagnostics/ordinary-panel-windows.txt
 python3 - <<'PANEL'
import re
body=open('diagnostics/ordinary-panel-windows.txt').read()
boxes=[]
for app in ('za.co.edgeswitch.testfixture.FixtureActivity','za.co.edgeswitch.filehandler.RedirectDestinationActivity'):
 blocks=[b for b in re.split(r'\n\s*Window #\d+',body) if app in b.splitlines()[0]]
 assert len(blocks)==1,app
 m=re.search(r'\bframe=\[(\d+),(\d+)\]\[(\d+),(\d+)\]',blocks[0]);assert m,app
 l,t,r,b=map(int,m.groups());assert l<r and t<b
 boxes.append((l,t,r,b))
a,b=boxes
assert a[2]<=b[0] or b[2]<=a[0] or a[3]<=b[1] or b[3]<=a[1],boxes
print("PASS actual ordinary panel launcher-alias to separate redirect task split geometry",boxes)
PANEL
 a exec-out screencap -p > diagnostics/ordinary-panel-split.png
 echo "PASS ordinary split selected both real apps; no Settings task is visible"
 exit 0
fi
# The authentic search result row must not be confused with its EditText.
for _ in {1..10};do
 if pos=$(xy 'Search EdgeSwitch settings');then a shell input tap $pos;break;fi
 a shell input swipe 540 400 540 1800 350
done
a shell input text Web%sand%semail%slink%srouting
tap 'Web and email link routing'
route_enabled(){
 dump | python3 -c 'import sys,xml.etree.ElementTree as E
items=[n for n in E.parse(sys.stdin).iter("node") if n.get("text","").casefold()=="offer edgeswitch for web links"]
assert len(items)==1 and items[0].get("checked")=="true",items'
}
# Enabling an Android component can refresh the settings window and dismiss
# its dialog. Reopen the actual route dialog and verify the checked state,
# never blindly toggle an already-enabled route back off.
for _ in {1..3};do
 if ! xy 'Offer EdgeSwitch for web links' >/dev/null;then tap 'Web and email link routing';fi
 if route_enabled;then break;fi
 tap 'Offer EdgeSwitch for web links';sleep 1
 if ! xy 'Offer EdgeSwitch for web links' >/dev/null;then tap 'Web and email link routing';fi
 if route_enabled;then break;fi
done
route_enabled
if pos=$(xy Done);then a shell input tap $pos;fi
# Normal exact link remains unchanged, no optional geometry.
id=$(begin ordinary)
tap 'Open exact link'
waitxy 'Open in popup: Fixture JW Library' prefix >/dev/null
waitxy 'Open split screen: Fixture JW Library' prefix >/dev/null
dump | python3 -c 'import sys,xml.etree.ElementTree as E
nodes=[n for n in E.parse(sys.stdin).iter("node") if n.get("content-desc","").startswith(("Open in popup:","Open split screen:"))]
assert len(nodes)>=4,[(n.get("content-desc"),n.get("enabled")) for n in nodes]
assert all(n.get("enabled")=="true" and n.get("clickable")=="true" for n in nodes),nodes
assert any("Fixture Browser" in n.get("content-desc","") for n in nodes)
print("PASS every displayed site and browser row has both enabled buttons:",len(nodes))'
tap 'Fixture JW Library'
waitxy 'WEB_OPEN_OK https://www.jw.org/finder?wtlocale=E&docid=123#section' prefix >/dev/null
echo "PASS normal exact link and both chooser icon semantics"
if [[ "${WINDOW_NATIVE:-0}" != 1 ]];then
 id=$(begin unsupported)
 tap 'Open exact link'
 dump | python3 -c 'import sys,xml.etree.ElementTree as E
n=[x for x in E.parse(sys.stdin).iter("node") if x.get("content-desc","").startswith("Open split screen: Fixture JW Library")]
assert len(n)==1 and n[0].get("enabled")=="true" and n[0].get("clickable")=="true",n'
 tap 'Open split screen: Fixture JW Library' prefix enabled
 waitxy 'Open split screen: Fixture JW Library' prefix enabled >/dev/null
 tap Cancel
 waitxy 'Original source page: unsupported' >/dev/null
 echo "PASS unsupported device keeps split button selectable; no unintended launch; cancel preserves original page"
 exit 0
fi
kind=${WINDOW_CASE:-all}
confirm_original(){
 # A tap is intentionally allowed before the background probe completes.
 # Wait for a possible confirmation, or for genuine launch/departure.
 for _ in {1..14};do
  if xy 'Choose the original app' >/dev/null;then
    tap 'Edge Test App (za.co.edgeswitch.testfixture)' prefix;return
  elif xy 'Confirm original app' >/dev/null;then
    tap 'Yes, split with this app';return
  elif ! xy 'Open split screen: Fixture JW Library' prefix >/dev/null && ! xy 'Open split screen: Keep Alive Test App' prefix >/dev/null;then
    return
  fi
  sleep .3
 done
}
if [[ "$kind" == other-search-split ]];then
 a install -r --no-incremental build/emulator-a11y-fixture.apk
 a shell pm disable-user --user 0 za.co.edgeswitch.a11yfixture >/dev/null
 id=$(begin other_app)
 tap 'Open exact link'
 tap 'Search other installed apps'
 tap 'Search other installed apps by name or package'
 a shell input text za.co.edgeswitch.a11yfixture
 a shell input keyevent KEYCODE_BACK
 waitxy 'Open split screen: Keep Alive Test App' prefix enabled >/dev/null
 a exec-out screencap -p >diagnostics/other-app-search.png
 tap 'Open split screen: Keep Alive Test App' prefix enabled
 confirm_original
 tap 'Open app only'
 for _ in {1..25};do
  a shell dumpsys activity activities >diagnostics/other-app-tasks.txt
  if grep -E "Task\{.*#$id .*visible=true.*mode=multi-window" diagnostics/other-app-tasks.txt &&
      grep -E 'Task\{.*za.co.edgeswitch.a11yfixture.*visible=true.*mode=multi-window' diagnostics/other-app-tasks.txt;then break;fi
  sleep 1
 done
 grep -E "Task\{.*#$id .*visible=true.*mode=multi-window" diagnostics/other-app-tasks.txt
 grep -E 'Task\{.*za.co.edgeswitch.a11yfixture.*visible=true.*mode=multi-window' diagnostics/other-app-tasks.txt
 a shell pm list packages -e za.co.edgeswitch.a11yfixture |grep -F package:za.co.edgeswitch.a11yfixture
 grep -E 'Intent \{ act=android.intent.action.MAIN cat=\[android.intent.category.LAUNCHER\].*cmp=za.co.edgeswitch.a11yfixture/' diagnostics/other-app-tasks.txt
 ! grep -E 'dat=https:.*cmp=za.co.edgeswitch.a11yfixture/' diagnostics/other-app-tasks.txt
 a exec-out screencap -p >diagnostics/other-app-split.png
 echo "PASS searching an unmatched frozen app by package, explicit app-only confirmation, native split against exact original task with no link delivered"
 exit 0
fi
if [[ "$kind" == baseline-web-referrer ]];then
 id=$(begin webreferrer)
 tap 'Open link with web referrer'
 waitxy 'Open split screen: Fixture JW Library' prefix >/dev/null
 sleep 5
 dump >diagnostics/baseline-web-referrer.xml
 a shell dumpsys activity -a activities "$pkg" >diagnostics/baseline-chooser-origin.txt
 a shell dumpsys activity activities >diagnostics/baseline-chooser-tasks.txt
 python3 - <<'PY_FAIL'
import xml.etree.ElementTree as E
rows=[n for n in E.parse('diagnostics/baseline-web-referrer.xml').iter('node') if n.get("content-desc","").startswith("Open split screen: Fixture JW Library")]
assert len(rows)==1 and rows[0].get("enabled")=="false" and "No unambiguous" in rows[0].get("content-desc"),rows
print("REPRODUCED: known working native split, external VIEW with web referrer, target split incorrectly disabled")
PY_FAIL
 tap Cancel
 waitxy 'Original source page: webreferrer' >/dev/null
 exit 0
fi
if [[ "$kind" == confirm-source ]];then
 id=$(begin confirm_source)
 a shell am start -W -a android.intent.action.VIEW -d "'https://www.jw.org/finder?wtlocale=E&docid=123#section'" -n "$pkg/.WebLinkReceiver" >/dev/null
 waitxy 'Split with' prefix >/dev/null
 tap 'Split with' prefix
 waitxy 'Window diagnostics' >/dev/null
 waitxy 'Copy diagnostics' >/dev/null
 tap Close
 tap 'Open split screen: Fixture JW Library' prefix enabled
 waitxy 'Confirm original app' >/dev/null
 tap Cancel
 waitxy 'Open split screen: Fixture JW Library' prefix enabled
 tap 'Open split screen: Fixture JW Library' prefix enabled
 tap 'Yes, split with this app'
 for i in {1..20};do
   a shell dumpsys activity activities >diagnostics/confirmed-source-tasks.txt
   if grep -E "Task\{.*#$id .*mode=multi-window" diagnostics/confirmed-source-tasks.txt && grep -E "Task\{.*$target.*mode=multi-window" diagnostics/confirmed-source-tasks.txt; then echo 'PASS explicit confirmation of unique visible source; actual existing task split after refusal and retry'; exit 0;fi
   sleep 1
 done
 exit 1
fi
if [[ "$kind" == same-target ]];then
 id=$(begin samepackage)
 tap 'Open exact link'
 waitxy 'Open in popup: Fixture source handler' prefix >/dev/null
 waitxy 'Open split screen: Fixture source handler' prefix >/dev/null
 for _ in {1..20};do if dump |grep -F 'same app' >/dev/null;then break;fi;sleep .5;done
 dump | python3 -c 'import xml.etree.ElementTree as E,sys
nodes=[n for n in E.parse(sys.stdin).iter("node") if "Fixture source handler" in n.get("content-desc","") and n.get("content-desc","").startswith(("Open in popup:","Open split screen:"))]
assert len(nodes)==2 and all(n.get("enabled")=="true" and "same app" in n.get("content-desc","") for n in nodes),nodes'
 tap Cancel
 waitxy 'Original source page: samepackage' >/dev/null
 echo "PASS same-package buttons visible with explicit reason; original task unchanged"
 exit 0
fi
if [[ "$kind" == all || "$kind" == split || "$kind" == frozen-split || "$kind" == web-referrer-split || "$kind" == implicit-referrer-split || "$kind" == missing-source-split ]];then
id=$(begin splitpage)
if [[ "$kind" == frozen-split ]];then a shell pm disable-user --user 0 "$target" >/dev/null;fi
if [[ "$kind" == web-referrer-split ]];then tap 'Open link with web referrer';elif [[ "$kind" == implicit-referrer-split ]];then tap 'Resolve implicit link';elif [[ "$kind" == missing-source-split ]];then
 a shell am start -W -a android.intent.action.VIEW -d "'https://www.jw.org/finder?wtlocale=E&docid=123#section'" -n "$pkg/.WebLinkReceiver" >/dev/null
else tap 'Open exact link';fi
waitxy 'Open split screen: Fixture JW Library' prefix enabled >/dev/null
dump | python3 -c 'import sys,xml.etree.ElementTree as E
nodes=[n for n in E.parse(sys.stdin).iter("node") if n.get("content-desc","").startswith(("Open in popup:","Open split screen:"))]
assert len(nodes)>=4 and all(n.get("enabled")=="true" and n.get("clickable")=="true" for n in nodes),nodes
print("PASS live/frozen site and browser rows remain selectable before or after check")'
a exec-out screencap -p >diagnostics/chooser-app-icons.png
tap 'Open split screen: Fixture JW Library' prefix enabled
confirm_original
if [[ "$kind" == frozen-split ]];then
 for i in {1..10};do
  if pos=$(xy 'Allow one-tap enable with Shizuku');then a shell input tap $pos;break;fi
  if xy 'WEB_OPEN_OK' prefix >/dev/null;then break;fi
  sleep .5
 done
fi
# The source pane may retain accessibility focus in genuine split.
# Verify actual task identity and exact intent before focusing the target.
for _ in {1..15};do
 a shell dumpsys activity activities >diagnostics/chooser-link-split.txt
 if grep -E "Task\{.*#$id .*mode=multi-window" diagnostics/chooser-link-split.txt &&
    grep -E "Task\{.*$target.*mode=multi-window" diagnostics/chooser-link-split.txt;then break;fi
 sleep 1
done
grep -E "Task\{.*#$id .*mode=multi-window" diagnostics/chooser-link-split.txt
grep -E "Task\{.*$target.*mode=multi-window" diagnostics/chooser-link-split.txt
grep -F 'dat=https://www.jw.org/finder?wtlocale=E&docid=123#section' diagnostics/chooser-link-split.txt
# ActivityManager moves each task before WindowManager delivers its new
# frame. Wait boundedly for both actual non-overlapping frames, not just
# split-mode task metadata; keep the original rigorous geometry criterion.
split_geometry(){
a shell dumpsys window windows > diagnostics/chooser-link-windows.txt
python3 - <<'PY_SPLIT'
import re
body=open('diagnostics/chooser-link-windows.txt').read()
boxes=[]
for app in ('za.co.edgeswitch.testfixture.WindowSourceActivity','za.co.edgeswitch.filehandler.JwLinks'):
 blocks=[b for b in re.split(r'\n\s*Window #\d+',body) if app in b.splitlines()[0]]
 assert len(blocks)==1,app
 m=re.search(r'\bframe=\[(\d+),(\d+)\]\[(\d+),(\d+)\]',blocks[0])
 assert m,app
 l,t,r,b=map(int,m.groups());assert l<r and t<b
 boxes.append((l,t,r,b))
a,b=boxes
assert a[2]<=b[0] or b[2]<=a[0] or a[3]<=b[1] or b[3]<=a[1],boxes
# Source contains interactive buttons around the vertical center. Tap a
# blank lower margin, never a button that would start another chooser.
sl,st,sr,sb=boxes[0];tl,tt,tr,tb=boxes[1]
print((sl+sr)//2,st+min(120,max(60,(sb-st)//10)),(tl+tr)//2,(tt+tb)//2)
PY_SPLIT
}
geometry=""
for _ in {1..20};do
 if geometry=$(split_geometry 2>/dev/null);then break;fi
 sleep .5
done
if [[ -z "$geometry" ]];then split_geometry;exit 1;fi
read -r sx sy tx ty <<<"$geometry"
a exec-out screencap -p >diagnostics/chooser-link-split.png
a shell input tap "$tx" "$ty"
waitxy 'WEB_OPEN_OK https://www.jw.org/finder?wtlocale=E&docid=123#section' prefix >/dev/null
dump > diagnostics/chooser-link-target.xml
a shell input tap "$sx" "$sy"
# Small split panes may clip the fixture's text header. Inspect the exact
# original Activity record as well as the visible source controls.
waitxy 'Resolve implicit link' >/dev/null
a shell dumpsys activity activities |grep -F "za.co.edgeswitch.testfixture/.WindowSourceActivity t$id" >/dev/null
dump > diagnostics/chooser-link-source.xml
echo "PASS exact link and unchanged original page with two non-overlapping native task bounds"
if [[ "$kind" == frozen-split ]];then
 a shell pm list packages -e "$target" | grep -F "package:$target"
 echo "PASS frozen target enabled, exact content and native split retained"
fi
fi
if [[ "$kind" == social-popup || "$kind" == frozen-social-popup ]];then
 # Establish an existing singleTask source for the selected non-launcher app.
 a shell am start -W -n "$target/.SocialActivity" -a android.intent.action.VIEW -d 'https://social.edgeswitch.example/post?id=1#old' >/dev/null
 waitxy 'SOCIAL_OK https://social.edgeswitch.example/post?id=1#old' prefix >/dev/null
 oldTarget=$(taskid za.co.edgeswitch.filehandler.social)
 a shell am force-stop "$source"
 a shell am start -W -n "$source/.WindowSourceActivity" --es page socialpage >/dev/null
 waitxy 'Original source page: socialpage' >/dev/null
 id=$(taskid za.co.edgeswitch.testfixture.chooserwindow)
 if [[ "$kind" == frozen-social-popup ]];then a shell pm disable-user --user 0 "$target" >/dev/null;fi
 tap 'Open single-task link'
 tap 'Open in popup: Fixture Social' prefix enabled
 if [[ "$kind" == frozen-social-popup ]];then
  for i in {1..10};do
   if pos=$(xy 'Allow one-tap enable with Shizuku');then a shell input tap $pos;break;fi
   if xy 'SOCIAL_OK' prefix >/dev/null;then break;fi
   sleep .5
  done
 fi
 waitxy 'SOCIAL_OK https://social.edgeswitch.example/post?id=84#reply' prefix >/dev/null
 dump | grep -F 'SOCIAL_OK https://social.edgeswitch.example/post?id=84#reply' >/dev/null
 for _ in {1..12};do
  a shell dumpsys activity activities >diagnostics/chooser-social-popup.txt
  if grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-social-popup.txt;then break;fi;sleep 1
 done
 grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-social-popup.txt
 grep -E "Task\{.*#$id .*visible=true.*mode=fullscreen" diagnostics/chooser-social-popup.txt
 if [[ "$kind" == social-popup ]];then grep -E "Task\{.*#$oldTarget .*mode=freeform" diagnostics/chooser-social-popup.txt;fi
 a shell dumpsys window windows >diagnostics/chooser-social-windows.txt
 python3 - <<'PY_SOCIAL'
import re
body=open('diagnostics/chooser-social-windows.txt').read()
blocks=[b for b in re.split(r'\n\s*Window #\d+',body) if 'za.co.edgeswitch.filehandler.SocialActivity' in b.splitlines()[0]]
assert len(blocks)==1, "Expected exactly one target deep-link window"
m=re.search(r'\bframe=\[(\d+),(\d+)\]\[(\d+),(\d+)\]',blocks[0])
assert m, "Missing real target frame"
l,t,r,b=map(int,m.groups())
assert 0<r-l<1080 and 0<b-t<2400,(l,t,r,b)
print("PASS actual popup frame", (l,t,r,b))
PY_SOCIAL
 a exec-out screencap -p >diagnostics/chooser-social-popup.png
 echo "PASS non-launcher singleTask exact deep-link popup, original task retained"
 if [[ "$kind" == frozen-social-popup ]];then a shell pm list packages -e "$target"|grep -F "package:$target";fi
fi
if [[ "$kind" == fixed-social-popup ]];then
 a shell settings put global force_resizable_activities 0
 id=$(begin fixedpage)
 tap 'Open non-resizable link'
 tap 'Open in popup: Fixture Fixed Social' prefix enabled
 # Wait for the actual exact receiver's Activity record, not the incoming
 # chooser's URI or source page visible beneath a translucent chooser.
 for _ in {1..24};do
  a shell dumpsys activity activities >diagnostics/chooser-fixed-popup.txt
  if python3 - <<'PY_FIXED'
import re,sys
body=open('diagnostics/chooser-fixed-popup.txt').read()
blocks=re.split(r'\n\s*\* Hist\s+#\d+: ActivityRecord',body)
found=[b for b in blocks[1:] if 'za.co.edgeswitch.filehandler/.FixedSocialActivity' in b.splitlines()[0]
       and re.search(r'Intent \{[^\n]*dat=https://social\.edgeswitch\.example/fixed\?id=12#reply[^\n]*cmp=za\.co\.edgeswitch\.filehandler/\.FixedSocialActivity',b)]
sys.exit(0 if found else 1)
PY_FIXED
  then
   if grep -E "Task\{.*$target.fixed.*visible=true.*mode=freeform" diagnostics/chooser-fixed-popup.txt;then
    waitxy 'SOCIAL_OK https://social.edgeswitch.example/fixed?id=12#reply' prefix >/dev/null
    a shell dumpsys window windows >diagnostics/chooser-fixed-windows.txt
    python3 - <<'PY_FRAME'
import re
body=open('diagnostics/chooser-fixed-windows.txt').read()
blocks=[b for b in re.split(r'\n\s*Window #\d+',body) if 'za.co.edgeswitch.filehandler.FixedSocialActivity' in b.splitlines()[0]]
assert len(blocks)==1
m=re.search(r'\bframe=\[(\d+),(\d+)\]\[(\d+),(\d+)\]',blocks[0]);assert m
l,t,r,b=map(int,m.groups());assert 0<r-l<1080 and 0<b-t<2400
PY_FRAME
    echo "PASS Android permitted real non-fullscreen popup despite manifest; exact receiver confirmed"
    exit 0
   fi
   if grep -E "topResumedActivity=ActivityRecord\{.*$source/\.WindowSourceActivity t$id[ }]" diagnostics/chooser-fixed-popup.txt &&
      ! grep -E "Task\{.*$pkg/\.WebLinkReceiver.*visible=true" diagnostics/chooser-fixed-popup.txt &&
      xy 'Original source page: fixedpage' >/dev/null;then
    grep -E "Task\{.*#$id .*visible=true.*mode=fullscreen" diagnostics/chooser-fixed-popup.txt
    echo "PASS Android refused popup after exact target Activity delivery; original source is top-resumed and chooser is closed"
    exit 0
   fi
  fi
  sleep 1
 done
 echo "FAIL no verified actual non-resizable receiver return or popup after exact launch"
 exit 1
fi
if [[ "$kind" == all || "$kind" == popup-file ]];then
a shell am force-stop "$source";a shell am force-stop "$target";a shell input keyevent KEYCODE_HOME
id=$(begin popupfile)
tap 'Open exact file'
tap 'Open in popup: Fixture Text Reader' prefix enabled
waitxy 'READ_ONLY_OK' prefix >/dev/null
for _ in {1..10};do
 a shell dumpsys activity activities >diagnostics/chooser-file-popup.txt
 if grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-file-popup.txt; then break;fi;sleep 1
done
grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-file-popup.txt
a exec-out screencap -p > diagnostics/chooser-file-popup.png
echo "PASS real popup with exact externally granted file; read-only"
fi
if [[ "$kind" == all || "$kind" == popup-share ]];then
a shell am force-stop "$source";a shell am force-stop "$target";a shell input keyevent KEYCODE_HOME
id=$(begin sharepopup)
tap 'Share exact text'
tap 'Search apps or descriptions'
a shell input text Fixture%sText%sReader
a shell input keyevent KEYCODE_BACK
tap 'Open in popup: Fixture Text Reader' prefix enabled
waitxy 'SHARE_OK 0' prefix >/dev/null
dump | grep -F 'Exact window share content 572' >/dev/null
a shell dumpsys activity activities >diagnostics/chooser-share-popup.txt
# Give actual task move a bounded chance to settle.
for _ in {1..10};do
 a shell dumpsys activity activities >diagnostics/chooser-share-popup.txt
 if grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-share-popup.txt;then break;fi;sleep 1
done
grep -E "Task\{.*$target.*mode=freeform" diagnostics/chooser-share-popup.txt
a exec-out screencap -p > diagnostics/chooser-share-popup.png
echo "PASS real popup with exact share text"
fi

#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/../.."
a(){ timeout 90 adb -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/shell-ci.xml >/dev/null && a exec-out cat /sdcard/shell-ci.xml; }
diag(){ dump > diagnostics/local-shell.xml || true; a shell logcat -d -s AndroidRuntime:E > diagnostics/local-shell-log.txt || true; }
trap diag ERR
xy(){
 dump | python3 -c 'import re,sys,xml.etree.ElementTree as E
needle=sys.argv[1].casefold()
for n in E.parse(sys.stdin).iter("node"):
 text=n.get("text","").casefold()
 desc=n.get("content-desc","").casefold()
 if sys.argv[2]=="button" and n.get("class")!="android.widget.Button":continue
 if text==needle or desc==needle or (sys.argv[2]=="prefix" and (text.startswith(needle) or desc.startswith(needle))):
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:print((l+r)//2,(t+b)//2);break
else:sys.exit(1)' "$1" "${2:-exact}" 2>/dev/null
}
waitxy(){ for _ in {1..15};do if xy "$@";then return;fi;sleep .3;done;echo "Missing $*" >&2;return 1; }
tap(){ local p;p=$(waitxy "$@");a shell input tap $p; }
waittext(){ for _ in {1..12};do if dump |grep -F "$1" >/dev/null;then return;fi;sleep .5;done;echo "Missing output $1" >&2;return 1; }
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
python3 embedded-engine/smoke.py dist/EdgeSwitch-1.0.134.apk unused unused --own-only --release
a shell am start -W -f 0x04000000 -n "$pkg/.MainActivity" >/dev/null
# Open through the actual settings search instead of directly invoking a private activity.
tap 'Search EdgeSwitch settings'
a shell input text ADB%sShell
a shell input keyevent KEYCODE_BACK
tap 'ADB Shell · Shizuku' prefix
waittext 'Built-in Shizuku · UID 2000'
tap 'Examples'
tap 'Shell identity'
waittext 'Shows which account'
tap 'Use command' button
tap Run
waittext 'Run on this device?'
tap Cancel button
! dump |grep -F 'Exit code 0'
tap Run
tap Run button
waittext 'uid=2000(shell)'
waittext 'Exit code 0'
echo 'PASS real authorized shell UID 2000, explicit cancellation and exit code'
tap 'Save command'
tap 'Bookmarks'
tap id
tap 'Clear'
tap 'Logcat'
tap 'Recent system log'
tap Run
tap Run button
waittext 'Exit code 0'
waittext 'beginning of'
echo 'PASS bookmarks and native logcat command'
tap 'Clear'
tap 'Logcat'
tap 'Live system log'
tap Run
tap Run button
waittext 'Running'
tap Stop
waittext 'Stopped'
echo 'PASS continuous Logcat command stopped'
tap 'Clear'
tap 'Examples'
tap 'Shell identity'
waittext 'Shows which account'
tap 'Use command' button
tap Run
tap Run button
waittext 'Exit code 0'
tap 'Find in output'
a shell input text uid
a shell input keyevent KEYCODE_BACK
waittext 'uid=2000(shell)'
echo 'PASS output filtering'
a shell input keyevent KEYCODE_BACK
diag

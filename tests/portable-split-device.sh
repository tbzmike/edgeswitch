#!/usr/bin/env bash
# Dedicated Android emulator: exercise an in-place upgrade and the real settings/overlay.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
ADB=${ADB:-adb}
a(){ timeout 25 "$ADB" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ||
   $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
mkdir -p diagnostics
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
dump(){
 a shell uiautomator dump /sdcard/portable-split.xml >/dev/null &&
 a exec-out cat /sdcard/portable-split.xml
}
trap 'a shell dumpsys activity activities >diagnostics/portable-split-tasks.txt || true; dump >diagnostics/portable-split.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/portable-split-crash.txt || true; a shell dumpsys window windows >diagnostics/portable-split-windows.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and n.get("content-desc")!=sys.argv[1] and sys.argv[1]!="Search EdgeSwitch settings": continue
 if (n.get("text") or "").casefold() in (sys.argv[1].casefold(), ("✓ "+sys.argv[1]).casefold()) or n.get("content-desc")==sys.argv[1]:
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:
   print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){ for _ in {1..6};do if xy "$1";then return;fi; sleep .45;done;echo "Missing: $1" >&2;return 1; }
tap(){ local p;p=$(waitxy "$1");a shell input tap $p; }
scroll(){
 local dims w h dims2
 dims=$(a shell wm size | tr -d '\r' | tail -1 | grep -oE '[0-9]+x[0-9]+')
 w=${dims%x*};h=${dims#*x}
 a shell input swipe "$((w/2))" "$((h*4/5))" "$((w/2))" "$((h/3))" 420
}
scrolltap(){
 local p
 for _ in {1..5};do
   if p=$(xy "$1"); then a shell input tap $p; return; fi
   scroll
 done
 echo "Missing after scrolling: $1" >&2;return 1
}
handle(){
 local pos
 pos=$(a shell dumpsys window windows | python3 -c '
import re,sys
for window in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
 if "EdgeSwitch handle}" not in window.splitlines()[0]: continue
 match=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",window)
 if match:
  l,t,r,b=map(int,match.groups())
  print((l+r)//2,(t+b)//2)
  break
else: sys.exit("Missing sidebar handle")
') || return 1
 read -r hx hy <<<"$pos"
 a shell input tap "$hx" "$hy"
}

settings(){
 a shell am start -W -n "$pkg/.MainActivity" >/dev/null
}
absent(){
 local label=$1
 if xy "$label" >/dev/null; then echo "Unexpected control: $label" >&2; return 1; fi
}
open_from_handle(){
 for _ in {1..8}; do if handle; then return; fi; sleep .4; done
 return 1
}
a install -r --no-incremental "$2"
a shell pm clear "$pkg"
a install -r --no-incremental "$1"
a install -r --no-incremental build/emulator-fixture.apk
a install -r --no-incremental build/emulator-split-fixture.apk
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
a install -r --no-incremental build/emulator-home-fixture.apk
a shell cmd package set-home-activity --user 0 za.co.edgeswitch.testhome/.Home
a shell input keyevent KEYCODE_HOME
waitxy 'EdgeSwitch test Home' >/dev/null
home=$(a shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME)
echo "$home"
grep -F 'za.co.edgeswitch.testhome/' <<<"$home"
[[ "$home" != *com.google.android.apps.nexuslauncher* ]]
settings
tap "Start EdgeSwitch"
waitxy "Sidebar is on" >/dev/null
a shell input keyevent KEYCODE_HOME
pair(){
    open_from_handle
    tap "Show keyboard"
    a shell input text Edge%sTest%sApp
    tap "Split screen with Edge Test App"
    tap "Choose second app"
    a shell input text Edge%sPair%sApp
    tap "Edge Pair App"
}
pair
waitxy "Use your phone’s split screen" >/dev/null
waitxy "Open Edge Test App" >/dev/null
tap Cancel
echo 'PASS: second-app search works on non-Pixel Home, with a guided native split fallback even without Shizuku.'
if ! a shell pm list features | grep -Fq 'android.software.freeform_window_management' ; then
    open_from_handle
    tap "Show keyboard"
    a shell input text Edge%sTest%sApp
    tap "Open Edge Test App in floating window"
    waitxy "Use your phone’s pop-up view" >/dev/null
    tap Cancel
    echo 'PASS: the app’s window icon offers the native Recents guidance instead of an unsupported error.'
fi
a install -r --no-incremental build/shizuku-test.apk
a shell 'p=$(pm path moe.shizuku.privileged.api | head -1); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' > diagnostics/split-shizuku-start.txt
a shell dumpsys activity service SystemUIService WMShell help > diagnostics/wm-shell-help.txt
a shell am force-stop "$pkg"
settings
tap "Start EdgeSwitch"
waitxy "Sidebar is on" >/dev/null
tap 'Search EdgeSwitch settings'
a shell input text set%sup%slive%srecents%swith%sshizuku
tap 'Set up Live Recents with Shizuku'
scrolltap 'Set up Live Recents with Shizuku'
granted=false
for _ in {1..20};do
 if dump | grep -F 'Shizuku verified without root.' >/dev/null;then granted=true;break;fi
 for ok in 'Allow' 'Allow all the time' 'Always allow' 'Allow only this time';do
    if pos=$(xy "$ok");then a shell input tap $pos;break;fi
 done
 sleep .5
done
[[ "$granted" == true ]] || { a shell logcat -d -s EdgeRecents ShizukuServer AndroidRuntime > diagnostics/shizuku-debug.txt; echo "Shizuku permission check did not confirm"; exit 1; }
tap OK
a shell input keyevent KEYCODE_HOME
pair
for _ in {1..15};do
 a shell dumpsys activity activities > diagnostics/portable-split-tasks.txt
 if grep -E 'Task\{.*(za\.co\.edgeswitch\.testfixture|za\.co\.edgeswitch\.splitfixture).*mode=multi-window' diagnostics/portable-split-tasks.txt | grep -Fq 'za.co.edgeswitch.testfixture' &&
    grep -E 'Task\{.*(za\.co\.edgeswitch\.testfixture|za\.co\.edgeswitch\.splitfixture).*mode=multi-window' diagnostics/portable-split-tasks.txt | grep -Fq 'za.co.edgeswitch.splitfixture';then
    echo 'PASS: both selected apps are in native split screen without Pixel Launcher, via non-root Shizuku.'
    exit 0
 fi
 sleep 1
done
echo "The two selected tasks were not verified in Android multi-window mode." >&2
dump > diagnostics/portable-split.xml || true
exit 1

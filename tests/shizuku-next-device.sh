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
 a shell uiautomator dump /sdcard/providers.xml >/dev/null &&
 a exec-out cat /sdcard/providers.xml
}
trap 'dump >diagnostics/providers.xml || true; a shell logcat -d -s AndroidRuntime:E EdgeSwitch:V >diagnostics/providers-crash.txt || true; a shell dumpsys window windows >diagnostics/providers-windows.txt || true' ERR
xy(){
 dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and sys.argv[1] not in ("Find a user app","Search EdgeSwitch settings"): continue
 if (n.get("text") or "").casefold() in (sys.argv[1].casefold(), ("✓ "+sys.argv[1]).casefold()) or n.get("content-desc")==sys.argv[1] or (n.get("text") or "").partition("\n")[0]==sys.argv[1]:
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
settings(){
 a shell am start -W -n "$pkg/.MainActivity" >/dev/null
}
a install --no-incremental -r "$2"
a shell pm clear "$pkg"
a install --no-incremental -r "$1"
a install --no-incremental -r build/emulator-fixture.apk
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell wm size 1080x2400
settings
a install --no-incremental build/shizuku-next.apk
[[ "$(a shell id -u | tr -d '\r')" == 2000 ]]
manager=moe.shizuku.privileged.api
if ! a shell 'p=$(pm path moe.shizuku.privileged.api | head -1); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' > diagnostics/shizuku-next-start.txt; then
  a shell monkey -p "$manager" -c android.intent.category.LAUNCHER 1 >/dev/null
  for _ in {1..20}; do
    a shell test -r /sdcard/Android/data/moe.shizuku.privileged.api/start.sh && break
    sleep .5
  done
  a shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh >> diagnostics/shizuku-next-start.txt
fi
settings
tap 'Search EdgeSwitch settings'
a shell input text set%sup%slive%srecents%swith%sshizuku
tap 'Set up Live Recents with Shizuku'
scrolltap 'Set up Live Recents with Shizuku'
verified=false
for _ in {1..22};do
 if dump | grep -F 'Shizuku verified without root.' >/dev/null; then verified=true;break;fi
 for ok in 'Allow' 'Allow all the time' 'Always allow' 'Allow only this time'; do
    if pos=$(xy "$ok"); then a shell input tap $pos;break;fi
 done
 sleep .5
done
[[ "$verified" == true ]]
echo 'PASS: Shizuku Next used the existing EdgeSwitch Live Recents setup without root.'

if [[ ${TEST_FREEZE_ALL_COMBINED:-0} != 1 ]]; then exit 0; fi
fixture=za.co.edgeswitch.testfixture
system_app=$(a shell pm list packages -s | tr -d '\r' |
    awk -F: '$2 ~ /^com\.(android|google\.android)\.(deskclock|calculator2?|calendar)$/ && !found++ {print $2}')
test -n "$system_app"
trap 'a shell pm enable --user 0 "$system_app" >/dev/null 2>&1 || true; a shell locksettings clear --old 4826 >/dev/null 2>&1 || true; rm -rf "$out"' EXIT

authenticate_freezer(){
    for _ in {1..15}; do
        if dump | grep -Eq 'PIN area|Use PIN'; then break; fi
        sleep .45
    done
    if p=$(xy 'Use PIN'); then a shell input tap $p; fi
    a shell input text 4826
    a shell input keyevent KEYCODE_ENTER
}
enabled_state(){
    a shell dumpsys package "$1" | tr -d '\r' |
        sed -nE 's/^[[:space:]]*User 0:.*[[:space:]]enabled=([0-4])([[:space:]].*|$)/\1/p'
}
wait_both_frozen(){
    for _ in {1..20}; do
        if [[ $(enabled_state "$fixture") == 3 && $(enabled_state "$system_app") == 3 ]]; then return; fi
        sleep 1
    done
    echo "Expected both selected apps frozen: user=$(enabled_state "$fixture"), system=$(enabled_state "$system_app")" >&2
    return 1
}
a shell locksettings set-pin 4826
a shell am start -W -f 0x10008000 -n "$pkg/.MainActivity" >/dev/null
tap 'Search EdgeSwitch settings'
a shell input text Auto%sFreeze
tap 'Auto Freeze'
scrolltap 'Choose user apps to freeze (0)'
tap 'Edge Test App'
tap Save
scrolltap 'Manage user and system apps'
tap 'System apps'
authenticate_freezer
for _ in {1..8}; do
    if dump | grep -F 'Checked system apps are included in Auto Freeze' >/dev/null; then break; fi
done
dump | grep -F 'Checked system apps are included in Auto Freeze' >/dev/null
a shell uiautomator dump /sdcard/freezer-105.xml >/dev/null
field=$(a exec-out cat /sdcard/freezer-105.xml | python3 -c '
import re,sys,xml.etree.ElementTree as E
for node in E.parse(sys.stdin).iter("node"):
    if node.get("class")=="android.widget.EditText":
        x,y,r,b=map(int,re.findall(r"\d+",node.get("bounds")))
        print((x+r)//2,(y+b)//2)
        break
else: sys.exit(1)')
a shell input tap $field
a shell input text "$system_app"
a shell input keyevent KEYCODE_BACK
snapshot=$(dump)
picker=$(python3 - "$system_app" "$snapshot" <<'PY'
import re,sys,xml.etree.ElementTree as E
root=E.fromstring(sys.argv[2])
for row in root.iter("node"):
    if not any(n.get("text")==sys.argv[1] for n in row if n.get("class")=="android.widget.LinearLayout"):
        if not any(n.get("text")==sys.argv[1] for n in row.iter("node")):
            continue
    checks=[n for n in row.iter("node") if n.get("class")=="android.widget.CheckBox"
            and n.get("enabled")=="true" and n.get("checked")=="false"]
    if len(checks)==1:
        x,y,r,b=map(int,re.findall(r"\d+",checks[0].get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else: sys.exit(1)
PY
)
a shell input tap $picker
a shell input keyevent KEYCODE_HOME
a shell am start -W -a "$pkg.action.FREEZE_ALL" -n "$pkg/.FreezerShortcutEntryActivity" >/dev/null
authenticate_freezer
waitxy 'Freeze 2' >/dev/null
review=$(dump)
grep -F "$fixture" <<<"$review"
grep -F "$system_app" <<<"$review"
tap 'Freeze 2'
wait_both_frozen
echo 'PASS: the authenticated Home shortcut reviewed and froze a selected user app and system app.'
a shell pm enable --user 0 "$fixture"
a shell pm enable --user 0 "$system_app"
a shell input keyevent KEYCODE_HOME
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity" >/dev/null
tap 'Freeze all'
authenticate_freezer
wait_both_frozen
a shell pm list packages -e --user 0 com.android.systemui | grep -F 'package:com.android.systemui'
echo 'PASS: the sidebar Freeze all button froze both selected apps and left the protected System UI enabled.'

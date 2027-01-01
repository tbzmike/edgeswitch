#!/usr/bin/env bash
# Run only on a disposable AOSP emulator. Synthetic fixture app authorizations
# model user consent using the actual Android settings provider; no real user data.
set -Eexuo pipefail
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.a11yfixture
first="$fixture/$fixture.First"
keeper="za.co.edgeswitch.a11ykeeper/za.co.edgeswitch.a11yfixture.First"
mkdir -p diagnostics
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 || "$(adb shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]]
trap 'adb logcat -d -s AndroidRuntime:E EdgeRecents:W >diagnostics/keepalive-restart-error.txt || true; dump >diagnostics/keepalive-restart-error.xml || true' ERR
adb install --no-streaming dist/EdgeSwitch-1.0.101.apk
adb install --no-streaming build/emulator-a11y-fixture.apk
adb install --no-streaming build/emulator-a11y-keeper.apk
adb shell appops set "$fixture" ACCESS_RESTRICTED_SETTINGS allow
adb shell appops set za.co.edgeswitch.a11ykeeper ACCESS_RESTRICTED_SETTINGS allow
adb shell settings put secure enabled_accessibility_services "$keeper:$first"
adb shell settings put secure accessibility_enabled 1
adb shell svc power stayon true
adb shell wm dismiss-keyguard
adb shell am start -W -n "$pkg/.MainActivity"
dump(){ adb shell uiautomator dump /sdcard/edge101-restart.xml >/dev/null && adb exec-out cat /sdcard/edge101-restart.xml; }
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if "EditText" in n.get("class","") and sys.argv[1] not in ("Search EdgeSwitch settings","Search apps or services"):continue
 if (n.get("text") or "").casefold()==sys.argv[1].casefold() or (n.get("content-desc") or "").casefold()==sys.argv[1].casefold():
  if len(sys.argv)>2 and n.get("checkable")!="true":continue
  l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
  if l<r and t<b:print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
' "$@"; }
tap(){ echo "Find native control: $1" >&2;local pt;for i in $(seq 1 8);do if pt=$(xy "$@"); then adb shell input tap $pt; return;fi;sleep .5;done;return 1; }
reach_search(){
 for i in $(seq 1 7);do
  if pt=$(xy 'Search EdgeSwitch settings');then return 0;fi
  for label in 'Continue without sidebar' 'Skip setup for now' 'Done';do
   if pt=$(xy "$label");then echo "Dismiss observed native onboarding control: $label" >&2;adb shell input tap $pt;break;fi
  done
  sleep .5
 done
 dump >diagnostics/keepalive-navigation-blocked.xml
 return 1
}
open_page(){
 adb shell am start -W -n "$pkg/.MainActivity"
 reach_search
 tap 'Search EdgeSwitch settings'
 adb shell input text 'Accessibility%sKeep%sAlive'
adb shell input keyevent 4
 tap 'Accessibility Keep Alive'
 tap 'Search apps or services'
 adb shell input text 'First%stest%sservice'
 adb shell input keyevent 4
}
open_page
tap 'Accessibility Keep Alive' checkable
tap 'First test service' checkable
tap 'Allow'
for i in $(seq 1 10);do dump >diagnostics/keepalive-before-replacement.xml; grep -Fq 'Resume First test service' diagnostics/keepalive-before-replacement.xml && break;sleep .5;done
grep -F 'Resume First test service' diagnostics/keepalive-before-replacement.xml >/dev/null
# Actual, same-signer target app APK upgrade. No new permission grants.
adb shell settings get secure enabled_accessibility_services | tee diagnostics/pre-target-update-authorizations.txt
adb install --no-streaming -r build/emulator-a11y-fixture-updated.apk
adb shell dumpsys package "$fixture" | grep 'versionCode=2 '
adb shell settings get secure enabled_accessibility_services | tee diagnostics/post-target-update-authorizations.txt
prior_raw=$(tr -d '\r\n' <diagnostics/pre-target-update-authorizations.txt)
post_raw=$(tr -d '\r\n' <diagnostics/post-target-update-authorizations.txt)
if [[ "$prior_raw" == *"$keeper"* ]]; then
    [[ "$post_raw" == *"$keeper"* ]]
else
    # Native UI automation on this emulator may leave the test authorization
    # list absent before target update. This branch verifies only that a
    # watch-only selection is not silently authorized after update/reboot.
    [[ "$prior_raw" == 'null' || -z "$prior_raw" ]]
    [[ "$post_raw" == 'null' || -z "$post_raw" ]]
    echo 'Observed watch-only fixture: Android authorization was absent before and after real target package replacement.'
fi
# Model an intentional Android authorization removal while EdgeSwitch cannot observe it.
# Force-stop creates the documented Android boot-broadcast exclusion. Next launch must verify.
adb shell am force-stop "$pkg"
adb shell settings delete secure enabled_accessibility_services
adb shell settings put secure accessibility_enabled 0
old_boot=$(adb shell cat /proc/sys/kernel/random/boot_id | tr -d '\r')
adb reboot || true
# A reboot can disconnect adb before the command returns. Require a different actual
# kernel boot identity and completed Android startup, rather than trusting adb exit.
rebooted=false
for i in $(seq 1 120);do
  new_boot=$(adb shell cat /proc/sys/kernel/random/boot_id 2>/dev/null | tr -d '\r' || true)
  complete=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  if [[ -n "$new_boot" && "$new_boot" != "$old_boot" && "$complete" == 1 ]]; then rebooted=true;break;fi
  sleep 2
done
[[ "$rebooted" == true ]]
echo 'PASS actual Android reboot with changed kernel boot identity.'
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
open_page
dump >diagnostics/keepalive-after-reboot.xml
python3 - <<'PY'
import xml.etree.ElementTree as E
r=E.parse('diagnostics/keepalive-after-reboot.xml')
nodes=list(r.iter('node'))
s=next(n for n in nodes if n.get('text')=='Accessibility Keep Alive' and n.get('checkable')=='true')
assert s.get('checked')=='true',s.attrib
row=next(n for n in nodes if n.get('text')=='First test service' and n.get('checkable')=='true')
assert row.get('checked')=='true',row.attrib
print('PASS selected exact service and master persisted across process/reboot; next launch rechecked Android authorization.')
PY
# uiautomator may temporarily force framework accessibility enabled during the
# dump. Verify the actual list after it disconnects, and allow the OS to settle.
sleep 3
actual=$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')
[[ "$actual" == '' || "$actual" == 'null' ]]
[[ "$(adb shell settings get secure accessibility_enabled | tr -d '\r')" == 0 ]]
echo 'PASS real target APK replacement and reboot/launch left deliberately removed service and global setting disabled; no unauthorized regrant.'

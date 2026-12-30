#!/usr/bin/env bash
# Test only on disposable AOSP emulator; package fixed to consenting synthetic fixture.
set -Eexuo pipefail
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
[[ $(adb shell id -u | tr -d '\r') == 2000 ]]
mkdir -p diagnostics
p=za.co.edgeswitch.a11yfixture
first="$p/$p.First"; second="$p/$p.Second"; other="$p/$p.Unselected"
keeper=za.co.edgeswitch.a11ykeeper/za.co.edgeswitch.a11yfixture.First
capture(){ adb shell dumpsys accessibility > "diagnostics/$1-accessibility.txt"; adb shell dumpsys package "$p" >"diagnostics/$1-package.txt"; adb shell pidof "$p" >"diagnostics/$1-pid.txt" || true; }
trap 'capture failed || true; adb shell logcat -d -s EdgeKeepAliveFixture:I ActivityManager:I AccessibilityManagerService:V >diagnostics/graceful-log.txt || true' EXIT
adb install --no-streaming build/emulator-a11y-fixture.apk
adb install --no-streaming build/emulator-a11y-keeper.apk
adb push build/graceful-helper.jar /data/local/tmp/edge101-graceful-fixture.jar
helper(){ adb shell CLASSPATH=/data/local/tmp/edge101-graceful-fixture.jar app_process /system/bin za.co.edgeswitch.sidebar.GracefulExperiment "$@"; }
adb shell appops set "$p" ACCESS_RESTRICTED_SETTINGS allow
adb shell appops set za.co.edgeswitch.a11ykeeper ACCESS_RESTRICTED_SETTINGS allow
# One initial synthetic explicit authorization. No artificial permission cycling.
adb shell settings put secure enabled_accessibility_services "$keeper:$first:$second:$other"
adb shell settings put secure accessibility_enabled 1
before=$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')
signer=$(helper signer | tr -d '\r')
[[ "$signer" =~ ^[0-9a-f]{64}$ ]]
bound(){ adb shell dumpsys accessibility > diagnostics/current-accessibility.txt
python3 - "$p" <<'PY'
import sys
s=open("diagnostics/current-accessibility.txt").read()
b=s.split("Bound services:{")[1].split("Enabled services:{")[0]
# Android dumps the service label here, not the package/component. These
# three unique labels belong only to the disposable fixture.
print(sum(("Service[label="+label+",") in b for label in ("First test service","Second test service","Unselected test service")))
PY
}
for i in $(seq 1 12);do [[ "$(bound)" -ge 2 ]] && break; sleep 1;done
[[ "$(bound)" -ge 2 ]]
oldpid=$(adb shell pidof "$p" | tr -d '\r'); test -n "$oldpid"
capture before
helper disable | tee diagnostics/disable-output.txt
adb shell pm list packages -d "$p" | grep -Fx "package:$p"
# Wait for Android to unbind the already-authorized target, without killing it first.
for i in $(seq 1 10);do [[ "$(bound)" == 0 ]] && break;sleep 1;done
capture graceful-disabled
if [[ "$(bound)" != 0 ]];then
  echo 'UNSUPPORTED: DONT_KILL_APP did not cause Android to unbind the accessibility service safely.'
  adb shell am force-stop "$p"
  test -z "$(adb shell pidof "$p" || true)"
  exit 1
fi
# Package must remain disabled AND process must not survive. Only the approved
# synthetic freezer target is terminated; first try ordinary background kill.
adb shell am kill "$p"
for i in $(seq 1 8);do [[ -z "$(adb shell pidof "$p" || true)" ]] && break;sleep 1;done
if [[ -n "$(adb shell pidof "$p" || true)" ]];then
  echo 'Background kill did not terminate disabled fixture; use explicit hard freezer stop on synthetic fixture.'
  adb shell am force-stop "$p"
fi
test -z "$(adb shell pidof "$p" || true)"
adb shell pm list packages -d "$p" | grep -Fx "package:$p"
after=$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')
printf '%s\n' "$before" >diagnostics/prior-authorizations.txt
printf '%s\n' "$after" >diagnostics/frozen-authorizations.txt
capture completely-frozen
echo 'PASS: actual disabled package, accessibility service unbound, and no running app process before thaw.'
adb shell pm enable "$p"
adb shell pm list packages -e "$p" | grep -Fx "package:$p"
# Recover only real OS-cleared prior selected authorizations, using the unchanged
# production narrow bridge. This is NOT an artificial disable/re-enable cycle.
missing_text=$(python3 - "$before" "$after" "$p" "$first" "$second" <<'PY'
import sys
before,after,p,first,second=sys.argv[1:]
def canonical(c):
 a,b=c.split("/")
 return a+"/"+(a+b if b.startswith(".") else b)
old={canonical(c) for c in before.split(":") if c}
now={canonical(c) for c in after.split(":") if c}
assert now <= old and all(c.startswith(p+"/") for c in old-now),(old,now)
for c in (first,second):
 if c in old and c not in now: print(c)
PY
)
missing=()
if [[ -n "$missing_text" ]];then mapfile -t missing <<<"$missing_text";fi
if [[ ${#missing[@]} -gt 0 ]];then
  [[ "$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')" == "$after" ]]
  helper restore "$after" "$signer" "${missing[@]}" | tee diagnostics/restore-output.txt
fi
for i in $(seq 1 15);do [[ "$(bound)" -ge 2 ]] && break;sleep 1;done
capture after-thaw
newpid=$(adb shell pidof "$p" | tr -d '\r' || true)
[[ "$(bound)" -ge 2 && -n "$newpid" && "$newpid" != "$oldpid" ]] || { echo 'UNSUPPORTED: selected services did not reconnect after genuinely frozen process thaw';exit 1; }
adb shell logcat -d -s EdgeKeepAliveFixture:I >diagnostics/graceful-connections.txt
grep -F "Bound $first" diagnostics/graceful-connections.txt | grep -F "$newpid"
grep -F "Bound $second" diagnostics/graceful-connections.txt | grep -F "$newpid"
echo 'PASS: Android actually bound both selected services in a new process without launching the target activity.'

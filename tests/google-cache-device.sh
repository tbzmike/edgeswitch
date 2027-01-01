#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 30 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ "$(a shell getprop ro.kernel.qemu | tr -d '\r')" == 1 || "$(a shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]]
mkdir -p diagnostics
EDGE=za.co.edgeswitch.sidebar
FIXTURE=za.co.edgeswitch.testfixture
trap 'a shell logcat -d -s AndroidRuntime:E > diagnostics/google-cache-crash.txt || true; a shell uiautomator dump /sdcard/es-cache.xml >/dev/null 2>&1 || true; a pull /sdcard/es-cache.xml diagnostics/google-cache-ui.xml || true' ERR
a install --no-incremental -r build/emulator-app.apk
a install --no-incremental -r build/emulator-fixture.apk
# Only the emulator-only adb root capability is used for this disposable fixture.
# Do not stop or clear an actual Google package.
# Restarting emulator adbd can close the transport before its reply is delivered.
# Retry only that emulator connection; still require verified uid 0.
for i in {1..4}; do
    a root || true
    a wait-for-device || true
    if [[ "$(a shell id -u 2>/dev/null | tr -d '\r' || true)" == 0 ]]; then break; fi
    sleep 2
done
[[ "$(a shell id -u | tr -d '\r')" == 0 ]]
a shell cmd package help > diagnostics/pm-help.txt
grep -F 'clear [--user USER_ID] [--cache-only] PACKAGE' diagnostics/pm-help.txt
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -n "$FIXTURE/.CacheProbeActivity"
for i in {1..20}; do
  if a shell test -f "/data/user/0/$FIXTURE/cache/maintenance-cache" &&
     a shell test -f "/data/user/0/$FIXTURE/files/maintenance-data"; then break; fi
  sleep .3
done
a shell test -f "/data/user/0/$FIXTURE/cache/maintenance-cache"
a shell test -f "/data/user/0/$FIXTURE/files/maintenance-data"
a shell test -f "/data/user/0/$FIXTURE/shared_prefs/maintenance-sentinel.xml"
a shell am force-stop --user 0 "$FIXTURE"
a shell cmd package clear --user 0 --cache-only "$FIXTURE" | tr -d '\r' | grep -Fx Success
a shell test ! -f "/data/user/0/$FIXTURE/cache/maintenance-cache"
a shell cat "/data/user/0/$FIXTURE/files/maintenance-data" | grep -F 'persistent data'
a shell cat "/data/user/0/$FIXTURE/shared_prefs/maintenance-sentinel.xml" | grep -F 'persistent preference'
echo "PASS: Android 16 root force-stop and cache-only command removed fixture cache and preserved files and preferences."
a shell am start -W -n "$EDGE/.AutoFreezeActivity"
dump(){ a shell uiautomator dump /sdcard/es-cache.xml >/dev/null 2>&1; a exec-out cat /sdcard/es-cache.xml; }
coords(){ dump | python3 -c 'import re,sys,xml.etree.ElementTree as ET
for n in ET.parse(sys.stdin).iter("node"):
    if sys.argv[1].casefold() in n.get("text","").casefold():
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if r>x and b>y: print((x+r)//2,(y+b)//2);break
else: sys.exit(1)' "$1"; }
pos=''
for n in {1..12}; do
  if pos=$(coords 'Google apps cache maintenance (root): Off'); then break; fi
  a shell input swipe 500 1580 500 650 450
done
[[ -n "$pos" ]]
a shell input tap $pos
sleep 1
dump | grep -F 'Enable root Google apps maintenance?'
pos=$(coords 'Cancel')
a shell input tap $pos
sleep 1
coords 'Google apps cache maintenance (root): Off'
echo "PASS: optional maintenance is off on clean install and declining confirmation keeps it off."

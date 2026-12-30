#!/usr/bin/env bash
# Disposable Android emulator; synthetic non-SAF attachment and viewer only.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
sender=za.co.edgeswitch.testfixture
reader=za.co.edgeswitch.filehandler
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){
    a shell rm -f /sdcard/edgeswitch-router-test.xml
    a shell uiautomator dump /sdcard/edgeswitch-router-test.xml >/dev/null 2>&1 || return 1
    a exec-out cat /sdcard/edgeswitch-router-test.xml
}
diag(){
    dump > diagnostics/open-with-ui.xml || true
    a shell dumpsys window windows > diagnostics/open-with-windows.txt || true
    a shell dumpsys activity top > diagnostics/open-with-top.txt || true
    a shell dumpsys activity permissions > diagnostics/open-with-grants.txt || true
    a shell logcat -d -s AndroidRuntime:E ActivityTaskManager:W UriGrantsManagerService:W > diagnostics/open-with-log.txt || true
}
trap diag ERR
xy(){
    dump | python3 -c '
import re,sys,xml.etree.ElementTree as ET
needle=sys.argv[1].casefold()
for n in ET.parse(sys.stdin).iter("node"):
    if any(needle in n.get(field,"").casefold() for field in ("text","content-desc")):
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            sys.exit(0)
sys.exit(1)' "$1" 2>/dev/null
}
waitxy(){
    for _ in {1..12}; do if xy "$1"; then return; fi; sleep .5; done
    echo "External file routing test did not find: $1" >&2; return 1
}
tap(){ local p; p=$(waitxy "$1"); a shell input tap $p; }
send(){ a shell am start -W -n "$sender/.FixtureFileSender" --es mode "$1"; }
read_ok(){
    waitxy 'READ_ONLY_OK' >/dev/null
    waitxy 'EdgeSwitch routed the same file.' >/dev/null
}
manual(){
    tap 'Enable manually in Android Settings'
    waitxy 'App info' >/dev/null
    a shell pm enable --user 0 "$reader"
    sleep .7
    a shell input keyevent KEYCODE_BACK
    read_ok
}

a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a install -r --no-incremental "$3"
a shell pm clear "$pkg"
a shell pm clear "$sender"
a shell pm clear "$reader"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell pm disable-user --user 0 "$reader"
send no-grant
waitxy 'couldn’t read this file' >/dev/null
tap Close
send chooser
tap EdgeSwitch
waitxy 'report.pdf' >/dev/null
waitxy 'Clear default for this type' >/dev/null
picker_width(){
  local width
  for _ in {1..6};do
    if width=$(dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
    if n.get("package")!="za.co.edgeswitch.sidebar":continue
    if n.get("text") or n.get("content-desc"):continue
    l,t,r,b=map(int,re.findall(r"\d+", n.get("bounds")))
    print(r-l)
    sys.exit(0)
sys.exit(1)' 2>/dev/null);then printf '%s\n' "$width";return;fi
    sleep .4
  done
  echo 'Picker bounds not available' >&2
  return 1
}
floating=$(picker_width)
tap 'Full screen'
waitxy 'Floating window' >/dev/null
expanded=$(picker_width)
if (( expanded <= floating )); then echo "Picker did not expand: $floating → $expanded"; exit 1; fi
tap 'Floating window'
waitxy 'Full screen' >/dev/null
[[ $(picker_width) == "$floating" ]]
tap 'Remember this viewer for this file type'
tap 'Fixture Text Reader, frozen'
manual
echo "PASS: first frozen file-viewer handoff retained the exact read-only document."
# Finish the viewer, not just its visible task. Android must release the
# exact read-only Activity grant when the receiving Activity finishes.
tap 'Close fixture viewer'
closed=false
for _ in {1..40}; do
    top=$(a shell dumpsys activity activities)
    if ! grep -E 'topResumedActivity|mResumedActivity' <<<"$top" | grep -q "$reader"; then closed=true; break; fi
    sleep .5
done
if [[ "$closed" != true ]]; then
    echo "Viewer did not actually close" >&2; diag; exit 1
fi
for _ in {1..40}; do
    a shell dumpsys activity permissions > diagnostics/open-with-grants.txt
    if ! grep -F "targetPkg=$reader" diagnostics/open-with-grants.txt | grep -q "sourcePkg=$sender"; then break; fi
    sleep .5
done
if grep -F "targetPkg=$reader" diagnostics/open-with-grants.txt | grep -q "sourcePkg=$sender"; then
    echo "Temporary file viewer grant was not revoked after confirmed Activity finish" >&2; diag; exit 1
fi
echo "PASS: Android removed the viewer read grant when the Activity finished."
a shell pm disable-user --user 0 "$reader"
a shell am force-stop "$reader"
sleep 1
send resolved
# Remembered disabled reader routes directly to the unexported EnableActivity, not another chooser.
waitxy 'Enable manually in Android Settings' >/dev/null
manual
echo "PASS: remembered frozen viewer reopened the same document with a fresh read-only grant."
a shell am force-stop "$reader"
sleep 1
send resolved
read_ok
echo 'PASS: chooser visibility, rejection without a read grant, exact read-only grant to disabled and enabled viewers, and remembered routing.'

a shell am force-stop "$reader"
send wildcard
read_ok
a shell am force-stop "$reader"
send existing-grant
read_ok
echo 'PASS: wildcard MIME and pre-existing exact URI grant are routed without assuming intent flags.'

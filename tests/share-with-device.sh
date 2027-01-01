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
    a shell rm -f /sdcard/edgeswitch-share-test.xml
    a shell uiautomator dump /sdcard/edgeswitch-share-test.xml >/dev/null 2>&1 || return 1
    a exec-out cat /sdcard/edgeswitch-share-test.xml
}
diag(){
    dump > diagnostics/share-with-ui.xml || true
    a shell dumpsys window windows > diagnostics/share-with-windows.txt || true
    a shell dumpsys activity top > diagnostics/share-with-top.txt || true
    a shell dumpsys activity permissions > diagnostics/share-with-grants.txt || true
    a shell logcat -d -s AndroidRuntime:E ActivityTaskManager:W UriGrantsManagerService:W > diagnostics/share-with-log.txt || true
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
    echo "Share routing test did not find: $1" >&2; return 1
}
tap(){ local p; p=$(waitxy "$1"); a shell input tap $p; }
tap_result(){
    local xypos path
    for _ in {1..6}; do
        if xypos=$(xy "$1"); then a shell input tap $xypos; return; fi
        path=$(dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
    if n.get("class")=="android.widget.ScrollView" and n.get("scrollable")=="true":
        x,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        print((x+r)//2,t+(b-t)*4//5,(x+r)//2,t+(b-t)//4)
        break
else: sys.exit(1)
')
        a shell input swipe $path 400
    done
    echo "No picker result: $1" >&2; return 1
}
send(){ a shell am start -W -n "$sender/.FixtureShareSender" --es mode "$1"; }
received(){
    waitxy "SHARE_OK $1" >/dev/null
    waitxy "$2" >/dev/null
}
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a install -r --no-incremental "$3"
a shell pm clear "$pkg"
a shell pm clear "$sender"
a shell pm clear "$reader"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
if [[ ${LINK_TEST_ONLY:-0} != 1 ]]; then
a shell pm disable-user --user 0 "$reader"
send no-grant
waitxy 'couldn’t read this share' >/dev/null
tap Close
# A close may return before Android destroys the outgoing fixture task.
# Wait for the actual rejection sheet to go, then start a fresh synthetic sender
# (not the old top-most share Activity which can swallow the new launch).
closed=false
for _ in {1..12}; do
    focus=$(a shell dumpsys window | grep 'mCurrentFocus=' | head -1 || true)
    if [[ -n "$focus" && "$focus" != *ShareWithActivity* ]] && ! xy 'couldn’t read this share' >/dev/null; then
        closed=true; break
    fi
    sleep .5
done
[[ $closed == true ]]
a shell am force-stop "$sender"
send chooser
for _ in {1..8}; do
    if xy 'Share with EdgeSwitch' >/dev/null; then break; fi
    # Android may reorder share targets while the chooser settles. Re-read
    # the current coordinates after transition rather than assuming one tap landed.
    if xy 'Sharing 1 file' >/dev/null && pos=$(xy EdgeSwitch); then a shell input tap $pos; fi
    sleep .65
done
waitxy 'Share with EdgeSwitch' >/dev/null
waitxy 'Fixture Text Reader' >/dev/null
waitxy 'frozen' >/dev/null
waitxy 'Clear default' >/dev/null
tap 'Full screen'
waitxy 'Floating window' >/dev/null
tap 'Floating window'
waitxy 'Full screen' >/dev/null
tap 'Remember selected app'
tap_result 'Fixture Text Reader'
tap 'Enable manually in Android Settings'
waitxy 'App info' >/dev/null
a shell pm enable --user 0 "$reader"
sleep 2
a shell input keyevent KEYCODE_BACK
received 1 'EdgeSwitch routed the same file.'
a shell am force-stop "$reader"
send resolved
waitxy 'Remembered: Fixture Text Reader' >/dev/null
# A saved choice must not skip the picker or send by itself.
tap 'Clear default'
sleep .35
if xy 'Remembered: Fixture Text Reader' >/dev/null; then exit 1; fi
tap_result 'Fixture Text Reader'
received 1 'EdgeSwitch routed the same file.'
a shell am force-stop "$reader"
send multiple
waitxy '2 attachments' >/dev/null
tap_result 'Fixture Text Reader'
received 2 'Second shared file.'
a shell am force-stop "$reader"
send text
waitxy 'Shared text' >/dev/null
tap_result 'Fixture Text Reader'
received 0 'Original shared text'
echo 'PASS: Android Share chooser, no-grant rejection, frozen/manual enabling, always-present picker and Clear default, exact read-only attachment(s) and plain text.'

a shell am force-stop "$reader"
send video-mislabeled
waitxy 'Receives: MP4 video' >/dev/null
waitxy 'Fixture Video Receiver' >/dev/null
if xy 'Fixture Text Reader' || xy 'Fixture Broad Receiver'; then
    echo 'Wrong format or unverified receiver shown as compatible' >&2; exit 1
fi
tap 'Full screen'
tap 'Show unverified matches'
found=false
for _ in {1..5}; do
    if xy 'Fixture Broad Receiver' >/dev/null && xy 'Broad match only' >/dev/null; then found=true;break;fi
    a shell input swipe 525 1370 525 620 380
done
[[ $found == true ]]
for _ in {1..5}; do
    if xy 'Hide unverified matches' >/dev/null; then break;fi
    a shell input swipe 525 640 525 1430 380
done
tap 'Hide unverified matches'
tap 'Fixture Video Receiver'
received 1 'Synthetic video routing marker.'
fi
a shell pm enable --user 0 "$reader"
a shell am force-stop "$reader"
send link
waitxy 'Shared link' >/dev/null
tap 'Share original text'
waitxy 'Receives: link as text' >/dev/null
tap_result 'Fixture Text Reader'
received 0 'https://example.org/example'
echo 'PASS: provider MIME beats a misleading PDF type; exact video, broad opt-in, and link labels verified.'

a shell am force-stop "$reader"
send jw-link
waitxy 'Open link · www.jw.org' >/dev/null
waitxy 'Apps for this website' >/dev/null
waitxy 'Fixture JW Library' >/dev/null
if xy 'Fixture Facebook' >/dev/null; then echo 'Wrong-site app offered' >&2; exit 1; fi
tap_result 'Fixture JW Library'
waitxy 'WEB_OPEN_OK https://www.jw.org/finder?wtlocale=E&docid=123' >/dev/null
echo 'PASS: JW.ORG Finder link in a sentence routes to its declared app with the exact query untouched.'
a shell am force-stop "$reader"
send web-link
waitxy 'Open link · www.example.org' >/dev/null
waitxy 'Web browsers' >/dev/null
if xy 'Fixture JW Library' >/dev/null || xy 'Fixture Facebook' >/dev/null; then
    echo 'Unrelated site app offered for a generic link' >&2; exit 1
fi
tap_result 'Fixture Browser'
waitxy 'WEB_OPEN_OK https://www.example.org/story' >/dev/null
echo 'PASS: an unrelated web link opens in a general browser.'
a shell am force-stop "$reader"
send multi-link
tap 'Choose link (1 of 2)'
tap 'www.facebook.com/watch'
waitxy 'Open link · www.facebook.com' >/dev/null
tap_result 'Fixture Facebook'
waitxy 'WEB_OPEN_OK https://www.facebook.com/watch/?v=123' >/dev/null
echo 'PASS: choosing the Facebook URL from a multi-link share switches the dedicated app choices.'

a shell am force-stop "$reader"
a shell pm disable-user --user 0 "$reader"
send jw-link
waitxy 'Fixture JW Library, frozen' >/dev/null
tap_result 'Fixture JW Library, frozen'
tap 'Enable manually in Android Settings'
waitxy 'App info' >/dev/null
a shell pm enable --user 0 "$reader"
a shell input keyevent KEYCODE_BACK
waitxy 'WEB_OPEN_OK https://www.jw.org/finder?wtlocale=E&docid=123' >/dev/null
echo 'PASS: a frozen domain app can be re-enabled and receives the original link, not a generic app launch.'

a shell am force-stop "$reader"
a shell pm disable-user --user 0 "$reader"
send web-link
waitxy 'Web browsers' >/dev/null
# The lower browser row may be offscreen in the floating picker; tap_result scrolls to its exact accessible label.
if xy 'Fixture JW Library' >/dev/null || xy 'Fixture Facebook' >/dev/null; then
    echo 'Unrelated site app offered for the frozen browser case' >&2; exit 1
fi
tap_result 'Fixture Browser, frozen'
tap 'Enable manually in Android Settings'
waitxy 'App info' >/dev/null
a shell pm enable --user 0 "$reader"
a shell input keyevent KEYCODE_BACK
waitxy 'WEB_OPEN_OK https://www.example.org/story' >/dev/null
echo 'PASS: Share with shows a compatible frozen browser and opens the exact generic link after enabling it.'

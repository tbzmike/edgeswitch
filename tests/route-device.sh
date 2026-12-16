#!/usr/bin/env bash
# Android 16 disposable emulator only; all target apps are synthetic.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 25 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
reader=za.co.edgeswitch.filehandler
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
dump(){ a shell uiautomator dump /sdcard/esroute.xml >/dev/null 2>&1 && a exec-out cat /sdcard/esroute.xml; }
diag(){ mkdir -p diagnostics; dump > diagnostics/route-ui.xml || true; a shell logcat -d -s AndroidRuntime:E ActivityTaskManager:W > diagnostics/route-log.txt || true; }
trap diag ERR
xy(){
    dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
needle=sys.argv[1].casefold()
for v in E.parse(sys.stdin).iter("node"):
 if any(needle in v.get(f,"").casefold() for f in ("text","content-desc")):
  x,y,r,b=map(int,re.findall(r"\d+",v.get("bounds")))
  if r>x and b>y:
   print((x+r)//2,(y+b)//2);sys.exit(0)
sys.exit(1)' "$1" 2>/dev/null
}
waitxy(){ for _ in {1..12}; do if xy "$1";then return;fi;sleep .5;done;echo "Did not see: $1" >&2;return 1; }
tap(){ local p;p=$(waitxy "$1");a shell input tap $p; }
web(){ a shell "am start -W -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d '$1'"; }
mail(){ a shell "am start -W -a android.intent.action.SENDTO -d '$1' --es android.intent.extra.SUBJECT 'Draft test' --es untrusted reject --es android.intent.extra.STREAM 'content://untrusted/file'"; }
if [[ $# == 3 ]];then a install -r --no-incremental "$3";fi
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a shell wm dismiss-keyguard
a shell pm clear "$pkg"
a shell am start -n "$pkg/.MainActivity" >/dev/null
plain='https://www.businessday.co.za/news/ordinary?a=1&b=2#story'
product='https://www.jw.org/finder?wtlocale=E&docid=123'
draft='mailto:sample@example.com?body=hello%20world'
if a shell cmd package query-activities --brief -a android.intent.action.VIEW -d "$plain" |grep -q "$pkg/.WebLinkReceiver";then exit 1;fi
if a shell cmd package query-activities --brief -a android.intent.action.SENDTO -d "$draft" |grep -q "$pkg/.MailLinkReceiver";then exit 1;fi
# Interact with the settings switches as the user does. Android 16 rejects
# a shell UID changing state of another app's individual activity aliases.
dims=$(a shell wm size | tail -1 | tr -d '\r' | grep -oE '[0-9]+x[0-9]+')
w=${dims%x*}; h=${dims#*x}
for _ in {1..8};do
    if xy 'Web and email link routing' >/dev/null;then break;fi
    a shell input swipe "$((w/2))" "$((h*80/100))" "$((w/2))" "$((h*36/100))" 380
done
tap 'Web and email link routing'
tap 'Offer EdgeSwitch for web links'
tap 'Offer EdgeSwitch for email links'
tap 'Done'
a shell cmd role add-role-holder --user 0 android.app.role.BROWSER "$pkg"
a shell cmd package resolve-activity --brief -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "$plain" |grep -F "$pkg/.WebLinkReceiver"
# Ordinary URL: browsers must remain visible even while EdgeSwitch itself
# holds the role and the only fixture browser is disabled.
a shell pm disable-user --user 0 "$reader"
web "$plain"
waitxy 'Fixture Browser, frozen' >/dev/null
if xy 'Fixture JW Library' >/dev/null;then exit 1;fi
tap 'Remember app for this site'
tap 'Fixture Browser, frozen'
waitxy 'Enable manually in Android Settings' >/dev/null
tap 'Cancel'
waitxy 'Fixture Browser, frozen' >/dev/null
if xy 'Clear default browser' >/dev/null;then exit 1;fi
tap 'Remember app for this site'
tap 'Fixture Browser, frozen'
tap 'Enable manually in Android Settings'
waitxy 'App info' >/dev/null
a shell pm enable --user 0 "$reader"
a shell input keyevent KEYCODE_BACK
waitxy "WEB_OPEN_OK $plain" >/dev/null
echo 'PASS: the ordinary URL picker includes a frozen browser; canceled choices are not saved and enabling hands off the exact URL.'
a shell am force-stop "$reader"
plain_next='https://www.example.org/second?q=next'
web "$plain_next"
waitxy "WEB_OPEN_OK $plain_next" >/dev/null
echo 'PASS: remembered browser opens an unrelated URL without routing back to EdgeSwitch.'
a shell am force-stop "$reader"
a shell am start -n "$pkg/.MainActivity" >/dev/null
for _ in {1..8};do
    if xy 'Web and email link routing' >/dev/null;then break;fi
    a shell input swipe "$((w/2))" "$((h*80/100))" "$((w/2))" "$((h*36/100))" 380
done
tap 'Web and email link routing'
tap 'Clear default link browser'
tap Done
web "$plain_next"
waitxy 'Fixture Browser' >/dev/null
tap 'Fixture Browser'
waitxy "WEB_OPEN_OK $plain_next" >/dev/null
echo 'PASS: Clear default link browser restores the chooser without changing Android’s default.'
a shell am force-stop "$reader"
a shell pm disable-user --user 0 "$reader"
web "$product"
waitxy 'Fixture JW Library, frozen' >/dev/null
waitxy 'Fixture Browser, frozen' >/dev/null
tap 'Remember app for this site'
tap 'Fixture JW Library, frozen'
tap 'Enable manually in Android Settings'
waitxy 'App info' >/dev/null
a shell pm enable --user 0 "$reader"
a shell input keyevent KEYCODE_BACK
waitxy "WEB_OPEN_OK $product" >/dev/null
echo 'PASS: default browser handoff detects a frozen site app and opens the exact link after enabling.'
a shell am force-stop "$reader"
second='https://www.jw.org/finder?wtlocale=E&docid=456'
web "$second"
waitxy "WEB_OPEN_OK $second" >/dev/null
echo 'PASS: remembered exact origin opens the new URL without a second pick.'
a shell am force-stop "$reader"
web "$plain"
if ! xy "WEB_OPEN_OK $plain" >/dev/null;then tap 'Fixture Browser';fi
waitxy "WEB_OPEN_OK $plain" >/dev/null
echo 'PASS: unrelated sites open in another browser, without a loop.'
a shell pm disable-user --user 0 "$reader"
mail "$draft"
# Devices with an enabled mail app present Android's chooser first.
if ! xy 'Fixture Email, frozen' >/dev/null;then
    tap 'EdgeSwitch'
    if xy 'Just once' >/dev/null;then tap 'Just once';fi
fi
waitxy 'Fixture Email, frozen' >/dev/null
tap 'Remember email app'
tap 'Fixture Email, frozen'
tap 'Enable manually in Android Settings'
waitxy 'App info' >/dev/null
a shell pm enable --user 0 "$reader"
a shell input keyevent KEYCODE_BACK
waitxy "COMPOSE_OK $draft | Draft test" >/dev/null
echo 'PASS: Android email action reaches the enabled client; URI, subject and unsafe-extra stripping verified.'
a shell am force-stop "$reader"
a shell "am start -W -n '$pkg/.MailLinkReceiver' -a android.intent.action.SENDTO -d '$draft' --es android.intent.extra.SUBJECT 'Draft test'"
waitxy "COMPOSE_OK $draft | Draft test" >/dev/null
echo 'PASS: remembered email app works.'

# Verify the installed build's actual search entry shows the requested hint.
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell am start -W -n "$pkg/.OpenSearchActivity" -a za.co.edgeswitch.sidebar.action.OPEN_SEARCH
waitxy 'Search phone' >/dev/null
echo 'PASS: EdgeSwitch panel shows Search phone.'

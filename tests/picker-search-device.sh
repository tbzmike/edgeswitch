#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}
ev=${EV:-emulator-5554}
a(){ timeout 25 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
sender=za.co.edgeswitch.testfixture
reader=za.co.edgeswitch.filehandler
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){
  a shell uiautomator dump /sdcard/edgeswitch-picker-search.xml >/dev/null 2>&1 &&
    a exec-out cat /sdcard/edgeswitch-picker-search.xml
}
trap 'dump > diagnostics/picker-search.xml || true; a logcat -d -s AndroidRuntime:E > diagnostics/picker-search-logcat.txt || true' ERR
coords(){
  dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
target=sys.argv[1]
for n in E.parse(sys.stdin).iter("node"):
    if n.get("package")!="za.co.edgeswitch.sidebar":continue
    if not any(target == n.get(k,"") for k in ("text","content-desc","resource-id")): continue
    x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
    if r>x and b>y:
        print((x+r)//2,(y+b)//2)
        sys.exit(0)
sys.exit(1)
' "$1" 2>/dev/null
}
waitfor(){
  local pos
  for _ in {1..10}; do if pos=$(coords "$1"); then echo "$pos"; return; fi; done
  echo "Missing picker control: $1" >&2; return 1
}
tap(){ local pos; pos=$(waitfor "$1"); a shell input tap $pos; }
search(){
  tap "$pkg:id/picker_app_search"
  a shell input text "$1"
}
assert_absent(){
  local xml
  xml=$(dump)
  if grep -F "$1" <<<"$xml"; then
    echo "Unexpected picker row: $1" >&2
    return 1
  fi
}
# Closing through force-stop keeps cases independent of the emulator's IME.
close_picker(){ a shell am force-stop "$pkg"; }
send(){ a shell am start -W -n "$sender/.Fixture${1}Sender" --es mode "$2"; }
a install -r --no-incremental "$1"
a install -r --no-incremental "$2"
a install -r --no-incremental "$3"
a shell pm clear "$pkg"
if [[ -n "${4:-}" ]]; then
  a install -r --no-incremental "$4"
  a shell am instrument -w za.co.edgeswitch.descriptiontest/za.co.edgeswitch.sidebar.PickerDescriptionInstrumentation \
    | grep -F 'PASS: seeded verified offline store description'
fi
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell pm disable-user --user 0 "$reader"

send File resolved
waitfor 'Open with EdgeSwitch' >/dev/null
search zzq99
waitfor 'No apps match your search.' >/dev/null
assert_absent 'Fixture Text Reader, frozen'
a shell input keyevent KEYCODE_MOVE_END KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL
waitfor 'Fixture Text Reader, frozen' >/dev/null
a shell input text 'ZA.CO.EDGESWITCH.FILEHANDLER'
waitfor 'Fixture Text Reader, frozen' >/dev/null
close_picker
echo 'PASS: Open with filters by package name, and clearing restores the frozen app.'

send Share resolved
waitfor 'Share with EdgeSwitch' >/dev/null
search zzq99
waitfor 'No apps match your search.' >/dev/null
assert_absent 'Fixture Text Reader, frozen'
a shell input keyevent KEYCODE_MOVE_END KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL
a shell input text 'DOCUMENTPROOF'
waitfor 'Fixture Text Reader, frozen' >/dev/null
if [[ -n "${4:-}" ]]; then
  a shell input keyevent KEYCODE_MOVE_END $(for _ in {1..13}; do printf 'KEYCODE_DEL '; done)
  a shell input text ARCHIVEPROOF
  waitfor 'Fixture Text Reader, frozen' >/dev/null
  echo 'PASS: Share with finds a frozen app using the locally stored store description.'
fi
close_picker
echo 'PASS: Share with finds a frozen compatible app by its installed description.'

a shell pm enable --user 0 "$reader"
send Share jw-link
waitfor 'Apps for this website' >/dev/null
search 'LIBRARY'
waitfor 'Fixture JW Library' >/dev/null
assert_absent 'Fixture Facebook'
assert_absent 'Web browsers'
close_picker
echo 'PASS: Link app search filters site and browser categories without showing unrelated apps.'

if [[ -n "${4:-}" ]]; then
  a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
  open_main(){
    a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
    tap 'Search apps & settings'
    a shell input text ARCHIVEPROOF
  }
  open_main
  waitfor 'No matches. Tap Refresh if data has changed.' >/dev/null
  close_picker
  a shell am instrument -w -e enableMain yes za.co.edgeswitch.descriptiontest/za.co.edgeswitch.sidebar.PickerDescriptionInstrumentation \
    | grep -F 'PASS: seeded verified offline store description'
  open_main
  waitfor 'Fixture Text Reader' >/dev/null
  close_picker
  echo 'PASS: main search ignores stored descriptions by default and finds them when enabled.'
fi

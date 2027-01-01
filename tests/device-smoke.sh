#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/sidebar-tab-navigation.sh"
ADB=${ADB:-adb}
EV=${EV:-emulator-5554}
apk=${1:-build/EdgeSwitch-0.1.14.apk}
a(){ "$ADB" -s "$EV" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=${2:-}
fixture_pkg=za.co.edgeswitch.testfixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ||
   $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]] || { echo 'Refusing to run on a physical device'; exit 1; }
api=$(a shell getprop ro.build.version.sdk | tr -d "\r")
[[ "$api" == 35 || "$api" == 36 ]]
a install -r "$apk"
if [[ -n $fixture ]]; then
  a install -r "$fixture"
  a shell pm enable --user 0 "$fixture_pkg"
fi
a shell pm clear "$pkg"
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell am start -W -n "$pkg/.MainActivity"
source "$(dirname "$0")/finish-whats-new-guide.sh"
finish_whats_new_guide a
tmp=$(mktemp)
cleanup() {
  local rc=$?
  if (( rc )); then
    a shell dumpsys window windows | grep -Ei 'EdgeSwitch|mCurrentFocus' >&2 || true
    a shell logcat -b crash -d >&2 || true
    if [[ -n "${SMOKE_SCREENSHOT:-}" ]]; then a exec-out screencap -p > "$SMOKE_SCREENSHOT" || true; fi
  fi
  rm -f "$tmp"
  exit "$rc"
}
trap cleanup EXIT
dump() {
  local i
  for i in 1 2 3; do
    a shell rm -f /sdcard/edgeswitch-test.xml
    a shell uiautomator dump /sdcard/edgeswitch-test.xml >/dev/null 2>&1 || true
    if a exec-out cat /sdcard/edgeswitch-test.xml > "$tmp" && grep -q '<hierarchy' "$tmp"; then break; fi
    sleep 1
  done
  cat "$tmp"
}
xy() {
  dump > /dev/null
  python3 - "$tmp" "$1" "${2:-}" <<'PY'
import xml.etree.ElementTree as E, sys, re
for n in E.parse(sys.argv[1]).iter('node'):
    if sys.argv[3] and n.get('class')!=sys.argv[3]:continue
    if (n.get('text','').casefold() == sys.argv[2].casefold() or n.get('content-desc','').casefold() == sys.argv[2].casefold()):
        x,y,X,Y=map(int,re.findall(r'\d+',n.get('bounds')))
        if X>x and Y>y:
            print((x+X)//2,(y+Y)//2)
            break
else: sys.exit('Not visible: ' + sys.argv[2])
PY
}
tap() { local p x y; p="$(xy "$@")"; read -r x y <<<"$p"; a shell input tap "$x" "$y"; }
windows() { a shell dumpsys window windows | grep -E 'Window #[0-9]+ Window\{.*EdgeSwitch (handle|panel)\}' || true; }
check_window() { local name="$1" expected="$2" got; got="$(windows | grep -c "EdgeSwitch $name}" || true)"; [[ "$got" == "$expected" ]] || { windows; echo "Expected $expected $name window, got $got"; return 1; }; }
for attempt in 1 2 3; do
  if xy "System UI isn't responding" >/dev/null 2>&1; then tap 'Wait'; sleep 4; else break; fi
done
# Use package-specific permission setup only on the disposable emulator.
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell am force-stop "$pkg"
a shell am start -W -n "$pkg/.MainActivity"
for attempt in 1 2 3; do
  if xy "System UI isn't responding" >/dev/null 2>&1; then tap 'Wait'; sleep 4; else break; fi
done
if xy 'Start EdgeSwitch' >/dev/null 2>&1; then tap 'Start EdgeSwitch'; else xy 'Sidebar is on' >/dev/null; fi
sleep 2
check_window handle 1
check_window panel 0
# The old toggle is now the actual Sidebar handle configuration dialog.
tap 'Search EdgeSwitch settings'
a shell input text 'Sidebar%shandle'
a shell input keyevent KEYCODE_BACK
xy 'Sidebar handle' 'android.widget.EditText' >/dev/null
tap 'Sidebar handle' 'android.widget.TextView'
tap 'Keep current position'
tap 'Middle left'
tap 'Save'
sleep 1
check_window handle 1
a shell input keyevent KEYCODE_HOME
read -r w h <<<"$(a shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+' | tr x ' ')"
# Verify the real window moved to the left and use its current centre.
read -r left_x mid_y <<<"$(a shell dumpsys window windows | python3 -c '
import re,sys
for part in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
    if not part.splitlines() or "EdgeSwitch handle}" not in part.splitlines()[0]:continue
    m=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",part)
    if m:
        x,y,r,b=map(int,m.groups()); print((x+r)//2,(y+b)//2);sys.exit(0)
sys.exit("No actual handle window")')"
[[ "$left_x" -lt "$((w/2))" ]]
a shell input tap "$left_x" "$mid_y"
sleep 3
check_window panel 1
xy 'All apps'
if [[ -n $fixture ]]; then
  tap 'Search apps & settings'
  a shell input text 'Edge%sTest'
  xy 'Edge Test App'
  tap 'All apps'
  check_window panel 1
fi
if [[ -n $fixture ]]; then
  app='Edge Test App'
  target=$fixture_pkg
  # All apps clears the query, and alphabetically later rows can be below the
  # viewport. Find the exact fixture via the same visible search field before
  # exercising its long-press and Pin action instead of assuming it is on-screen.
  if ! xy "$app" >/dev/null 2>&1; then
    tap 'Search apps & settings'
    a shell input text 'Edge%sTest'
    for _ in {1..10}; do
      if xy "$app" >/dev/null 2>&1; then break; fi
      sleep .4
    done
  fi
elif xy 'Clock' >/dev/null 2>&1; then
  app=Clock
  target=com.android.deskclock
else
  app=Settings
  target=com.android.settings
  if ! xy "$app"; then
    a shell input swipe "$((left_x+120))" "$((h*3/4))" "$((left_x+120))" "$((h/3))" 400
  fi
fi
app_position=$(xy "$app")
read -r px py <<<"$app_position"
a shell input swipe "$px" "$py" "$px" "$py" 1100
# The current action tray is a bounded ScrollView. Read real visible rows as
# it scrolls; the six first actions may fill the viewport before window/pin.
menu_float=false
menu_mini=false
menu_pin=false
dump >/dev/null
read -r mx my1 my2 <<<"$(python3 - "$tmp" <<'PYMENU'
import xml.etree.ElementTree as E,sys,re
for n in E.parse(sys.argv[1]).iter('node'):
    if n.get('scrollable')=='true' and any(c.get('text') in ('Freeze app','Rename app','Create app pair') for c in n.iter('node')):
        x,y,r,b=map(int,re.findall(r'\d+',n.get('bounds')))
        print((x+r)//2,y+(b-y)*4//5,y+(b-y)//5)
        break
else:
    # If the whole tray fits, no scroll is needed; use the action rows only.
    print('0 0 0')
PYMENU
)"
for _ in {1..12}; do
    if xy 'Open in floating window' >/dev/null 2>&1; then menu_float=true; fi
    if xy 'Open as miniature' >/dev/null 2>&1; then menu_mini=true; fi
    if xy 'Pin' >/dev/null 2>&1; then menu_pin=true; tap 'Pin'; break; fi
    [[ "$mx" != 0 ]]
    a shell input swipe "$mx" "$my1" "$mx" "$my2" 400
    sleep .35
done
[[ "$menu_pin" == true ]]
echo "Observed action tray: floating=$menu_float miniature=$menu_mini; exact Pin selected."
tap 'Pinned'
xy "$app"
tap "$app"
sleep 3
state="$(a shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' || true)"
grep -F "$target" <<<"$state"
check_window panel 0
check_window handle 1
a shell input tap "$left_x" "$mid_y"
sleep 2
tap 'Recent'
xy "$app"
tap 'Close'
sleep 1
check_window panel 0
if [[ -n $fixture ]]; then
  # Android 15/16 Settings does not expose Enable for a sideloaded
  # third-party app disabled by shell (native App info shows Archive,
  # Uninstall, Force stop). Verify actual handoff for it, then exercise
  # manual enable and automatic return on a harmless preinstalled Clock
  # in this disposable emulator, which Android does allow users to enable.
  launch_disabled() {
    local package="$1" label="$2"
    a shell input keyevent KEYCODE_HOME
    a shell pm disable-user --user 0 "$package"
    a shell pm list packages -d --user 0 | grep -Fx "package:$package"
    sleep 2
    a shell input tap "$left_x" "$mid_y"
    sleep 2
    scroll_sidebar_tabs forward
    tap 'Disabled'
    if ! xy "$label" >/dev/null 2>&1; then
      tap 'Search apps & settings'
      a shell input text "${label// /%s}"
      a shell input keyevent KEYCODE_BACK
    fi
    tap "$label"
    for _ in {1..20}; do
      if a shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$pkg/.EnableActivity"; then break; fi
      sleep .5
    done
    tap 'Enable manually in Android Settings'
    local opened=false
    for attempt in 1 2; do
      for _ in {1..15}; do
        if a shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F 'com.android.settings' >/dev/null; then
          if xy 'App info' >/dev/null 2>&1 && xy "$label" >/dev/null 2>&1; then opened=true; break; fi
        fi
        sleep .5
      done
      [[ "$opened" == true ]] && break
      [[ "$attempt" == 1 ]] || break
      if a shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$pkg/.EnableActivity" >/dev/null; then
        tap 'Enable manually in Android Settings'
      else
        break
      fi
    done
    [[ "$opened" == true ]]
    echo "PASS: exact Android App info opened for disabled $package"
  }
  launch_disabled "$fixture_pkg" 'Edge Test App'
  if xy 'Enable' >/dev/null 2>&1; then
    manual_pkg="$fixture_pkg"
  else
    xy 'Uninstall' >/dev/null
    a shell pm list packages -d --user 0 | grep -Fx "package:$fixture_pkg"
    echo 'PASS: Android Settings exposes no Enable action for the shell-disabled third-party fixture, and its disabled state is preserved.'
    a shell input keyevent KEYCODE_BACK
    sleep .8
    # Finish the user-cancelled handoff before returning the disposable
    # fixture to its original test setup state. No action on a real phone.
    if xy 'Cancel' >/dev/null 2>&1; then tap 'Cancel'; fi
    a shell pm enable --user 0 "$fixture_pkg"
    # Use only the noncritical, preinstalled Clock package, on the emulator.
    manual_pkg="$(a shell pm list packages -s | tr -d '\r' | grep -E '^package:com\.(android|google\.android)\.deskclock$' | head -1 | cut -d: -f2)"
    [[ -n "$manual_pkg" ]]
    a shell pm list packages -e --user 0 | grep -Fx "package:$manual_pkg"
    launch_disabled "$manual_pkg" 'Clock'
  fi
  tap 'Enable'
  for _ in {1..20}; do
    if ! a shell pm list packages -d --user 0 | grep -Fx "package:$manual_pkg"; then break; fi
    sleep .5
  done
  a shell pm list packages -e --user 0 | grep -Fx "package:$manual_pkg"
  a shell input keyevent KEYCODE_BACK
  for _ in {1..30}; do
    if a shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$manual_pkg"; then break; fi
    sleep .5
  done
  a shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$manual_pkg"
  check_window panel 0
  echo 'Android runtime smoke passed: disabled app listed, manually enabled, and automatically opened.' 
fi
a shell am start -W -n "$pkg/.MainActivity"
# Check the actual platform capability status, not a presumed root grant.
# If custom windows are available the menu must show both controls;
# if unavailable it must correctly hide them (native window tests separately
# verify the real authorized popup and miniature operations).
# A hot return preserves the actual Sidebar handle settings query.
# Clear it through the visible settings search control, not Back from an
# unrelated activity, then verify the real empty field before typing.
if xy 'Clear settings search' >/dev/null 2>&1; then tap 'Clear settings search'; fi
xy 'Search EdgeSwitch settings' 'android.widget.EditText' >/dev/null
tap 'Search EdgeSwitch settings'
a shell input text 'Window%ssupport'
a shell input keyevent KEYCODE_BACK
xy 'Window support' 'android.widget.EditText' >/dev/null
tap 'Window support' 'android.widget.TextView'
dump >/dev/null
if grep -Fq 'Custom EdgeSwitch windows are available with root.' "$tmp"; then
    [[ "$menu_float" == true && "$menu_mini" == true ]]
elif grep -Fq 'This device has opened a native pop-up through Shizuku.' "$tmp"; then
    [[ "$menu_float" == true ]]
elif grep -Fq 'The pop-up button stays hidden until EdgeSwitch verifies a real floating launch.' "$tmp"; then
    [[ "$menu_float" == false && "$menu_mini" == false ]]
else
    echo 'Unrecognized real Window support status'; exit 1
fi
tap 'Done'
if xy 'Clear settings search' >/dev/null 2>&1; then tap 'Clear settings search'; fi
xy 'Search EdgeSwitch settings' 'android.widget.EditText' >/dev/null
tap 'Search EdgeSwitch settings'
a shell input text stop%sedgeswitch
a shell input keyevent KEYCODE_BACK
xy 'stop edgeswitch' 'android.widget.EditText' >/dev/null
tap 'Stop EdgeSwitch' 'android.widget.TextView'
sleep 2
check_window handle 0
check_window panel 0
report="$(a shell logcat -b crash -d)"
if grep -F "Process: $pkg" <<<"$report"; then
    echo 'EdgeSwitch crash observed' >&2
    exit 1
fi
echo 'Android runtime smoke passed: handle, edge switch, pinned app, normal launch, Recent, close, stop.'

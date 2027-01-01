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
xy 'Open in floating window'
xy 'Open as miniature'
tap 'Pin'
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
  a shell input keyevent KEYCODE_HOME
  a shell pm disable-user --user 0 "$fixture_pkg"
  sleep 2
  a shell input tap "$left_x" "$mid_y"
  sleep 2
  scroll_sidebar_tabs forward
  tap 'Disabled'
  tap 'Edge Test App'
  tap 'Enable manually in Android Settings'
  # The app-info screen must be for the fixture, never another package.
  a shell dumpsys activity activities | grep 'topResumedActivity' | grep -F 'com.android.settings'
  tap 'Enable'
  a shell input keyevent KEYCODE_BACK
  sleep 3
  a shell dumpsys activity activities | grep 'topResumedActivity' | grep -F "$fixture_pkg"
  check_window panel 0
  echo 'Android runtime smoke passed: disabled app listed, manually enabled, and automatically opened.'
fi
a shell am start -W -n "$pkg/.MainActivity"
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

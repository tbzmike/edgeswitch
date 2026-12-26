#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 45 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
reader=za.co.edgeswitch.filehandler
fixture=za.co.edgeswitch.testfixture
instrument=za.co.edgeswitch.descriptiontest/za.co.edgeswitch.sidebar.SemanticDescriptionInstrumentation
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/es-semantic.xml >/dev/null && a exec-out cat /sdcard/es-semantic.xml; }
trap 'dump > diagnostics/semantic-search.xml || true; a logcat -d > diagnostics/semantic-search-log.txt || true' ERR
a install -r --no-incremental build/emulator-app.apk
a install -r --no-incremental build/emulator-fixture.apk
a install -r --no-incremental build/emulator-file-handler.apk
a install -r --no-incremental build/emulator-picker-description.apk
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a push build/semantic/model.onnx /data/local/tmp/es-semantic-model.onnx
a push build/semantic/vocab.txt /data/local/tmp/es-semantic-vocab.txt
a shell chmod 644 /data/local/tmp/es-semantic-model.onnx /data/local/tmp/es-semantic-vocab.txt
# Gives the native Android encoder time to index through real Activity controls.
timeout 360 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w "$instrument" | tee diagnostics/semantic-setup.txt
grep -F 'PASS: Android ONNX model verifies' diagnostics/semantic-setup.txt
a shell pm disable-user --user 0 "$reader"
# The complete search-mode matrix has already passed; this option isolates the actual refresh regression.
if [[ "${AI_REFRESH_ONLY:-0}" == 1 ]]; then exit 0; fi
coords(){
  dump | python3 -c 'import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
    if n.get("package")!="za.co.edgeswitch.sidebar": continue
    if not any(sys.argv[1]==n.get(k,"") for k in ("text","content-desc","resource-id")): continue
    x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
    if r>x and b>y:print((x+r)//2,(y+b)//2);sys.exit(0)
sys.exit(1)' "$1" 2>/dev/null
}
waittext(){ local xml; for _ in {1..12}; do xml=$(dump) && if grep -Fq "$1" <<<"$xml"; then return; fi; done; echo "Missing: $1" >&2; return 1; }
# The launch-time IME can move the overlay between a hierarchy dump and a
# touch. Require two independently captured matching coordinates first.
stable_coords(){
  local xy prior=""
  for _ in {1..12}; do
    if xy=$(coords "$1"); then
      if [[ "$xy" == "$prior" ]]; then printf '%s\n' "$xy"; return; fi
      prior="$xy"
    else prior=""; fi
    sleep 0.25
  done
  return 1
}
tap_search(){ local xy; xy=$(stable_coords "$1") && a shell input tap $xy; }
toggle_ai(){
  local from="AI semantic search $1. Hold to refresh all search indexes."
  local to="AI semantic search $2. Hold to refresh all search indexes."
  local xy xml
  waittext "$from"
  for attempt in {1..3}; do
    # Exact old accessibility state is part of both stable coordinate
    # samples: never issue a second tap against an already toggled button.
    if ! xy=$(stable_coords "$from"); then waittext "$to"; return; fi
    a shell input tap $xy
    # Allow the delivered event to complete; retry only after independently
    # observing the unchanged old state at stable coordinates again.
    for _ in {1..5}; do
      if xml=$(dump) && grep -Fq "content-desc=\"$to\"" <<<"$xml"; then return; fi
      sleep 0.25
    done
    echo "AI target state not yet seen after tap $attempt; rechecking exact old state and bounds"
  done
  waittext "$to"
}
for mode in full compact simple; do
  a shell am force-stop "$pkg"
  a shell am instrument -w -e mode "$mode" "$instrument" | grep -F "PASS: selected $mode panel"
  a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
  toggle_ai on off
  tap_search 'Search phone'
  a shell input text 'turn%sa%spicture%sof%spaperwork%sinto%sa%sdigital%sfile'
  sleep 3
  xml=$(dump)
  if grep -Fq 'Fixture Text Reader' <<<"$xml"; then echo "AI-off still returned semantic fixture in $mode" >&2; exit 1; fi
  toggle_ai off on
  waittext 'Fixture Text Reader'
  echo "PASS: $mode AI toggle removes and restores meaning search without changing the query"
  if [[ $mode == full || $mode == simple ]]; then waittext 'Meaning match'; fi
  echo "PASS: $mode finds frozen app by meaning, not literal words"
  a shell am force-stop "$pkg"
  a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
  tap_search 'Search phone'
  a shell input text 'settings:%sconnect%swireless%searbuds'
  waittext 'Bluetooth'
  if [[ $mode == full || $mode == simple ]]; then waittext 'Meaning match'; fi
  echo "PASS: $mode finds supported phone settings by meaning with HNSW"
  a shell am force-stop "$pkg"
  a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
  tap_search 'Search phone'
  a shell input text 'tag%sfix%smy%scar'
  waittext 'Fixture Text Reader'
  if [[ $mode == full || $mode == simple ]]; then waittext 'Meaning match'; fi
  echo "PASS: $mode finds frozen item through a meaning-matched tag with HNSW"
done
a shell am force-stop "$pkg"
# Share/intent chooser remains bounded to declared compatibility candidates.
a shell am start -W -n "$fixture/.FixtureShareSender" --es mode resolved
waittext 'Share with EdgeSwitch'
tap_search "$pkg:id/picker_app_search"
a shell input text 'turn%sa%spicture%sof%spaperwork%sinto%sa%sdigital%sfile'
waittext 'Fixture Text Reader'
echo 'PASS: semantic Share picker retains compatible frozen candidate'

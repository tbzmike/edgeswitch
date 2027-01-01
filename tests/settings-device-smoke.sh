#!/usr/bin/env bash
# Run only on a dedicated Android emulator. Arguments: app APK, signed probe APK.
set -euo pipefail
ADB=${ADB:-adb}
EV=${EV:-emulator-5554}
a(){ "$ADB" -s "$EV" "$@"; }
[[ $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ||
   $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
if [[ -n ${ROUTE_LOG:-} ]]; then
  # Reuse the app-context probe's verified routes from the same AVD image.
  raw=$(cat "$ROUTE_LOG")
else
  a install --no-incremental -r "$1"
  a install --no-incremental -r "$2"
  raw=$(a shell am instrument -w -r za.co.edgeswitch.settingsprobe/.Probe | tr -d '\r')
  printf '%s\n' "$raw"
fi
grep -q 'EdgeSwitch SystemPages probe passed' <<<"$raw"
grep -Eq 'deep_counts=fresh=[1-9][0-9]*, preferences=[1-9][0-9]*, native_icons=[1-9][0-9]*, restored=[1-9][0-9]*' <<<"$raw"
grep -Eq 'deep_target=.+[|][A-Za-z0-9_.]+/[A-Za-z0-9_.$]+' <<<"$raw" 
for page in wifi bluetooth apps nfc app-info; do
  line=$(sed -n "s/^INSTRUMENTATION_RESULT: route_$page=//p" <<<"$raw")
  if [[ $page == nfc && -z $line ]]; then echo 'NFC skipped: not exposed by this emulator'; continue; fi
  [[ -n $line ]] || { echo "Missing route $page"; exit 1; }
  IFS='|' read -r action component <<<"$line"
  [[ $action =~ ^android[.]settings[.][A-Za-z_]+$ && $component =~ ^[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+$ ]]
  # adb joins arguments into a remote shell command. Quote dollar signs in Settings inner activities.
  if [[ $page == app-info ]]; then output=$(a shell "am start -W -a '$action' -n '$component' -d 'package:$pkg'")
  else output=$(a shell "am start -W -a '$action' -n '$component'"); fi
  printf '%s: %s\n' "$page" "$output"
  grep -q 'Status: ok' <<< "$output"
  ! grep -qiE 'exception|error:' <<< "$output"
done
echo 'Settings destination launch checks passed.'

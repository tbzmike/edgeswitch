#!/usr/bin/env bash
# Disposable emulator only: grants test permissions and creates a synthetic contact.
set -euo pipefail
cd "$(dirname "$0")/../.."
adb=${ADB:-adb}
ev=${EV:-emulator-5554}
apk=${1:-build/search-device-app.apk}
a(){ timeout 80 "$adb" -s "$ev" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
a install -r --no-incremental "$apk"
a install -r --no-incremental build/search-device-fixture.apk
a install -r --no-incremental build/search-device-test.apk
a shell pm grant za.co.edgeswitch.searchfixture android.permission.READ_CONTACTS
a shell pm grant za.co.edgeswitch.searchfixture android.permission.WRITE_CONTACTS
a shell pm grant za.co.edgeswitch.sidebar android.permission.READ_CONTACTS
a shell am force-stop za.co.edgeswitch.searchfixture
a shell logcat -c
a shell am start -W -n za.co.edgeswitch.searchfixture/.EntryActivity --ez seed true
for i in $(seq 1 15); do
 if a shell logcat -d -s EdgeSearchFixture:I | grep SEARCH_FIXTURE_SEEDED; then break; fi
 sleep 2
done
a shell logcat -d -s EdgeSearchFixture:I | grep SEARCH_FIXTURE_SEEDED
log=$(mktemp)
trap 'rm -f "$log"' EXIT
timeout 200 "$adb" -s "$ev" shell am instrument -w za.co.edgeswitch.searchtest/za.co.edgeswitch.sidebar.ExtendedSearchInstrumentation | tee "$log"
grep -F 'Extended Android search checks passed:' "$log"
a shell logcat -d -s EdgeSearchFixture:I | grep SEARCH_FIXTURE_OPENED

#!/usr/bin/env bash
# Disposable rootable Android emulator setup only; actual freeze uses the
# authorized built-in shell engine at UID 2000, not root.
set -Eeuo pipefail
a(){ timeout 200 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
waitboot(){
  for i in {1..90}; do
    if [[ $(a shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true) == 1 ]];then
      sleep 4
      [[ $(a shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true) == 1 ]] && return 0
    fi
    sleep 2
  done
  echo 'Emulator did not boot' >&2;return 1
}
adbd_mode(){
  local uid=$1 action=$2
  # adb root/unroot and remount-triggered reboot both restart adbd; boot_complete
  # can precede a stable transport. Confirm the actual requested UID twice.
  for attempt in {1..25};do
    if [[ $(a shell id -u 2>/dev/null | tr -d '\r' || true) != "$uid" ]];then
      a "$action" || true
      sleep 3
    fi
    if [[ $(a shell id -u 2>/dev/null | tr -d '\r' || true) == "$uid" ]];then
      sleep 2
      [[ $(a shell id -u 2>/dev/null | tr -d '\r' || true) == "$uid" ]] && return 0
    fi
    sleep 2
  done
  echo "adbd did not stabilize at fixture UID $uid" >&2;return 1
}
trap 'a shell logcat -d -s AndroidRuntime:E EdgeRecents:I > diagnostics/system-freezer-native.log || true' EXIT
test -s build/emulator-drag-fixture.apk
adbd_mode 0 root
# Writable system image is intentional for this fixture. Refuse to substitute
# an installed user-app or claim system-package coverage if remount fails.
a remount -R || true
sleep 5
waitboot
adbd_mode 0 root
a remount | tee diagnostics/system-freezer-remount.txt
a shell mkdir -p /system/app/EdgeFreezeWitness
a push build/emulator-drag-fixture.apk /system/app/EdgeFreezeWitness/EdgeFreezeWitness.apk
a shell chmod 644 /system/app/EdgeFreezeWitness/EdgeFreezeWitness.apk
a shell restorecon -R /system/app/EdgeFreezeWitness || true
a reboot
sleep 5
waitboot
adbd_mode 2000 unroot
[[ $(a shell id -u | tr -d '\r') == 2000 ]]
a shell pm list packages -s | tr -d '\r' | grep -Fx 'package:za.co.edgeswitch.dragfixture'
a shell pm path za.co.edgeswitch.dragfixture | tr -d '\r' | grep -E '^package:/system/app/EdgeFreezeWitness/'
echo 'PASS: harmless synthetic fixture is an actual installed system package.'
TEST_SYSTEM_AUTO_FREEZE=1 TEST_EMBEDDED_ENGINE=1 TEST_RELEASE_ENGINE=1 bash tests/saved-enable-device.sh

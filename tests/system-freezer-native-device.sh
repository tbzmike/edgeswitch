#!/usr/bin/env bash
# Disposable rootable Android emulator setup only; actual freeze uses the
# authorized built-in shell engine at UID 2000, not root.
set -Eeuo pipefail
a(){ timeout 200 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
waitboot(){
  a wait-for-device
  for i in {1..90}; do
    [[ $(a shell getprop sys.boot_completed | tr -d '\r') == 1 ]] && return 0
    sleep 2
  done
  echo 'Emulator did not boot' >&2;return 1
}
trap 'a shell logcat -d -s AndroidRuntime:E EdgeRecents:I > diagnostics/system-freezer-native.log || true' EXIT
test -s build/emulator-drag-fixture.apk
a root
a wait-for-device
# Writable system image is intentional for this fixture. Refuse to substitute
# an installed user-app or claim system-package coverage if remount fails.
a remount -R || true
waitboot
a root
a wait-for-device
a remount | tee diagnostics/system-freezer-remount.txt
a shell mkdir -p /system/app/EdgeFreezeWitness
a push build/emulator-drag-fixture.apk /system/app/EdgeFreezeWitness/EdgeFreezeWitness.apk
a shell chmod 644 /system/app/EdgeFreezeWitness/EdgeFreezeWitness.apk
a shell restorecon -R /system/app/EdgeFreezeWitness || true
a reboot
waitboot
a unroot
a wait-for-device
[[ $(a shell id -u | tr -d '\r') == 2000 ]]
a shell pm list packages -s | tr -d '\r' | grep -Fx 'package:za.co.edgeswitch.dragfixture'
a shell pm path za.co.edgeswitch.dragfixture | tr -d '\r' | grep -E '^package:/system/app/EdgeFreezeWitness/'
echo 'PASS: harmless synthetic fixture is an actual installed system package.'
TEST_SYSTEM_AUTO_FREEZE=1 TEST_EMBEDDED_ENGINE=1 TEST_RELEASE_ENGINE=1 bash tests/saved-enable-device.sh

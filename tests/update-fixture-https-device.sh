#!/usr/bin/env bash
# Disposable rooted emulator only. Generated CA and signer never leave this runner.
set -euxo pipefail
P=za.co.edgeswitch.sidebar
probe=za.co.edgeswitch.updaterinstalltest/za.co.edgeswitch.updatertest.InstallTest
mkdir -p /tmp/edgefixture diagnostics
DIAGNOSTICS="$PWD/diagnostics"
trap 'rc=$?; adb shell settings put global http_proxy :0 || true; cat /tmp/edgefixture/proxy.log > "$DIAGNOSTICS"/fixture-proxy.log || true; adb logcat -d > "$DIAGNOSTICS"/fixture-logcat.txt || true; [ ! -s /tmp/edgefixture/pid ] || kill "$(cat /tmp/edgefixture/pid)" || true; exit "$rc"' EXIT
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(adb shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
cd /tmp/edgefixture
openssl req -x509 -newkey rsa:2048 -nodes -keyout ca.key -out ca.pem -days 1 -subj '/CN=Isolated EdgeSwitch Fixture CA' -addext 'basicConstraints=critical,CA:TRUE' -addext 'keyUsage=critical,keyCertSign,cRLSign'
openssl req -newkey rsa:2048 -nodes -keyout leaf.key -out leaf.csr -subj '/CN=api.github.com'
printf 'subjectAltName=DNS:api.github.com,DNS:github.com,DNS:www.google.com,DNS:connectivitycheck.gstatic.com,DNS:clients3.google.com,DNS:connectivitycheck.android.com,DNS:www.gstatic.com,DNS:play.googleapis.com\nkeyUsage=digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\n' > leaf.ext
openssl x509 -req -in leaf.csr -CA ca.pem -CAkey ca.key -CAcreateserial -out leaf.pem -days 1 -extfile leaf.ext
CA_NAME="$(openssl x509 -subject_hash_old -noout -in ca.pem).0"
cp ca.pem "$CA_NAME"
adb root; adb wait-for-device
adb shell 'mkdir -p /data/local/tmp/fixture-cacerts; cp /apex/com.android.conscrypt/cacerts/* /data/local/tmp/fixture-cacerts/'
adb push "$CA_NAME" "/data/local/tmp/fixture-cacerts/$CA_NAME"
adb shell 'chmod 0755 /data/local/tmp/fixture-cacerts; chmod 0644 /data/local/tmp/fixture-cacerts/*; chown root:root /data/local/tmp/fixture-cacerts /data/local/tmp/fixture-cacerts/*; chcon u:object_r:system_file:s0 /data/local/tmp/fixture-cacerts /data/local/tmp/fixture-cacerts/*'
adb shell 'for z in $(pidof zygote64 zygote); do nsenter --mount=/proc/$z/ns/mnt -- mount --bind /data/local/tmp/fixture-cacerts /apex/com.android.conscrypt/cacerts; done'
adb shell "for z in \$(pidof zygote64 zygote); do nsenter --mount=/proc/\$z/ns/mnt -- ls -l /apex/com.android.conscrypt/cacerts/$CA_NAME || echo \"CA id $CA_NAME unavailable in zygote \$z\"; done"
cd - >/dev/null
python3 tests/update-fixture-proxy.py build/emulator-update-target.apk /tmp/edgefixture/leaf.pem /tmp/edgefixture/leaf.key > /tmp/edgefixture/proxy.log 2>&1 &
echo $! >/tmp/edgefixture/pid
sleep 1
adb shell svc wifi enable
adb shell svc data enable
adb shell settings put global http_proxy 10.0.2.2:8899
adb install --no-streaming -g build/emulator-update-baseline.apk
adb install --no-streaming -g build/emulator-update-installer-test.apk
adb shell pm grant "$P" android.permission.POST_NOTIFICATIONS
adb shell appops set "$P" REQUEST_INSTALL_PACKAGES allow
adb shell am start -W -n "$P/.MainActivity"
sleep 3
check=$((0x45535543)); download=$((0x45535544))
metadata=/repos/tbzmike/edgeswitch/releases/latest
asset=/tbzmike/edgeswitch/releases/download/v1.0.99/EdgeSwitch-1.0.99.apk
adb shell cmd jobscheduler run -f "$P" "$check"
for i in $(seq 1 30); do
 if grep -q "FIXTURE completed $metadata" /tmp/edgefixture/proxy.log; then break; fi
 sleep 2
done
grep -F "FIXTURE completed $metadata" /tmp/edgefixture/proxy.log
adb shell dumpsys connectivity > "$DIAGNOSTICS"/connectivity-before-first.txt
adb shell dumpsys jobscheduler > "$DIAGNOSTICS"/scheduler-before-first.txt
adb shell cmd jobscheduler run -f "$P" "$download" || true
for i in $(seq 1 50); do
 if adb shell grep -q 'SHA-256 mismatch' "/data/user/0/$P/shared_prefs/verified_update.xml" 2>/dev/null; then break; fi
 sleep 2
done
grep -F "FIXTURE completed $asset" /tmp/edgefixture/proxy.log
adb shell grep -q 'SHA-256 mismatch' "/data/user/0/$P/shared_prefs/verified_update.xml"
adb shell test ! -f "/data/user/0/$P/files/verified-update/verified.apk"
echo "PASS: actual automatic HTTPS transfer rejected wrong SHA-256 without caching"
# Independent clean run, never bypass a production stopped/failed policy.
adb shell pm clear "$P"
adb shell pm grant "$P" android.permission.POST_NOTIFICATIONS
adb shell appops set "$P" REQUEST_INSTALL_PACKAGES allow
touch /tmp/edgefixture/good
adb shell am start -W -n "$P/.MainActivity"
sleep 3
adb shell cmd jobscheduler run -f "$P" "$check"
for i in $(seq 1 20); do
 if [[ $(grep -c "FIXTURE completed $metadata" /tmp/edgefixture/proxy.log) -ge 2 ]]; then break; fi
 sleep 2
done
adb shell dumpsys connectivity > "$DIAGNOSTICS"/connectivity-before-second.txt
adb shell cmd jobscheduler run -f "$P" "$download" || true
for i in $(seq 1 60); do
 if adb shell test -f "/data/user/0/$P/files/verified-update/verified.apk"; then break; fi
 sleep 2
done
adb exec-out cat "/data/user/0/$P/files/verified-update/verified.apk" >/tmp/edgefixture/received.apk
cmp build/emulator-update-target.apk /tmp/edgefixture/received.apk
adb shell dumpsys package "$P" | grep 'versionCode=212 '
adb shell grep -q 'Verified and ready' "/data/user/0/$P/shared_prefs/verified_update.xml"
echo "PASS: scheduled metadata check automatically enqueued actual TLS transfer; byte-exact verified cache and no silent install"
adb shell am instrument -w -e network yes "$probe" | tee diagnostics/native-install.txt || true
grep -F 'PASS: Android displayed installation confirmation after verified in-app installer.' diagnostics/native-install.txt
for i in $(seq 1 45); do
 if adb shell dumpsys package "$P" | grep -q 'versionCode=213 '; then break; fi
 sleep 2
done
adb shell dumpsys package "$P" | grep 'versionCode=213 '
adb shell am instrument -w -e verify yes "$probe" | tee -a diagnostics/native-install.txt
grep -F 'PASS: installation completed to version 213 and existing app data survived.' diagnostics/native-install.txt

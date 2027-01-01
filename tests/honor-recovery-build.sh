#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# Build the exact implementation with a simulated HONOR identity in a disposable copy.
# It is never signed with the release key or packaged in the release artifacts.
[[ -z "${SIGNING_KEYSTORE:-}" ]]
root="$PWD"
temp="$(mktemp -d)"
trap 'rm -rf "$temp"' EXIT
cp -a src third-party tests build.sh RELEASES.md "$temp/"
mkdir -p "$temp/docs"
cp -a docs/public-release-history.md "$temp/docs/"
python3 - "$temp/src/main/java/za/co/edgeswitch/sidebar/HonorSidebarRecovery.java" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1]);s=p.read_text()
assert s.count("SidebarRecoveryPolicy.isHonor(Build.MANUFACTURER, Build.BRAND)")==1
p.write_text(s.replace("SidebarRecoveryPolicy.isHonor(Build.MANUFACTURER, Build.BRAND)",'SidebarRecoveryPolicy.isHonor("HONOR", "HONOR")'))
# Test-only: disable sticky recreation when watchdog is opted in so the test proves
# the distinct fallback path instead of mistaking OS recreation for watchdog recovery.
service=p.with_name("SidebarService.java")
s=service.read_text()
assert s.count("private int sidebarRestartMode() {")==1
service.write_text(s.replace("private int sidebarRestartMode() {","private int sidebarRestartMode() {\n        if(HonorSidebarRecovery.watchdogEnabled(this))return START_NOT_STICKY;"))
PY
export SHIZUKU_AAR_DIR="$root/build/shizuku" DHIZUKU_AAR_FILE="$root/build/dhizuku/dhizuku.aar" ZXING_CORE_JAR="$root/build/core-3.5.3.jar"
(cd "$temp"; bash build.sh)
keytool -genkeypair -storetype PKCS12 -keystore "$temp/honor.p12" -storepass android -alias test -dname "CN=HONOR recovery emulator fixture" -keyalg RSA -keysize 2048 -validity 30 >/dev/null
"$BUILD_TOOLS/apksigner" sign --ks "$temp/honor.p12" --ks-pass pass:android --out build/emulator-honor-recovery.apk "$temp/build/unsigned.apk"
"$BUILD_TOOLS/apksigner" verify build/emulator-honor-recovery.apk

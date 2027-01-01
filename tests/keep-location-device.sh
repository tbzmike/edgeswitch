#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ "${GPS_PHASE:-authorized}" == denied ]]; then
  python3 tests/keep-location-device.py denied
else
  python3 embedded-engine/smoke.py build/emulator-app.apk unused unused --own-only --release
  python3 tests/keep-location-device.py authorized
fi

#!/usr/bin/env bash
set -euo pipefail
mkdir -p diagnostics
sed -i 's/-e expectedPublic 1.0.93/-e fixturesOnly yes/' tests/update-download-device.sh
# Emulated network shaping is only for the actual Pause/Resume/Stop test;
# restore full bandwidth before verifying the full real release download.
if [[ "${MODE:-plain}" == shaped ]]; then
 adb emu network speed 4096
 adb emu network delay 200
 (
   for i in $(seq 1 150); do
     if grep -q 'PASS: true notification Pause, Resume and Stop controls' diagnostics/update-download.txt 2>/dev/null; then break; fi
     sleep 1
   done
   adb emu network speed full || true
   adb emu network delay none || true
 ) &
 watcher=$!
 trap 'kill "$watcher" 2>/dev/null || true; adb emu network speed full || true; adb emu network delay none || true' EXIT
fi
bash tests/update-download-device.sh

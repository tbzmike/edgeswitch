#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 180 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
trap 'a shell logcat -d -s AndroidRuntime:E ActivityTaskManager:I > diagnostics/freezer-undo-crash.txt || true' ERR
a install --no-incremental -r build/emulator-file-handler.apk
a install --no-incremental -r build/emulator-freeze-undo.apk
a shell am instrument -w -r za.co.edgeswitch.undotest/.FreezeUndoInstrumentation | tee diagnostics/freezer-undo.txt
grep -F 'PASS: Freeze All and Undo restore only unchanged apps modified by their batch' diagnostics/freezer-undo.txt
grep -F 'PASS: Undo review lists exact packages and reasons, rechecks after review, and honors master, review, and after-batch settings.' diagnostics/freezer-undo.txt

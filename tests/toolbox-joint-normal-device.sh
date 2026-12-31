#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
TEST_EMBEDDED_ENGINE=1 TEST_RELEASE_ENGINE=1 TEST_ACCESSIBILITY_KEEPALIVE=1 TEST_ACCESSIBILITY_TOOLBOX=1 TEST_TOOLBOX_PHASE=configure bash tests/saved-enable-device.sh
python3 tests/toolbox-joint-normal-flow.py

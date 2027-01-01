#!/usr/bin/env bash
set -euo pipefail
case "${GROUP:?}" in
  rebind-*) TEST_EMBEDDED_ENGINE=1 TEST_RELEASE_ENGINE=1 TEST_ACCESSIBILITY_KEEPALIVE=1 TEST_ACCESSIBILITY_REBIND_DIAGNOSTIC=1 bash tests/saved-enable-device.sh ;;
  bridge-*) TEST_EMBEDDED_ENGINE=1 TEST_RELEASE_ENGINE=1 TEST_ACCESSIBILITY_KEEPALIVE=1 bash tests/saved-enable-device.sh ;;
  *) echo "Unknown disposable fixture group" >&2; exit 2 ;;
esac

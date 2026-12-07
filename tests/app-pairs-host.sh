#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" "$src/AppPairLedger.java" tests/AppPairLedgerTest.java
java -cp "$out" za.co.edgeswitch.sidebar.AppPairLedgerTest
python3 - <<'PY'
from pathlib import Path
root=Path("src/main/java/za/co/edgeswitch/sidebar")
s=(root/"SidebarService.java").read_text()
assert "beginSplit(app,true)" in s
assert "SavedAppPairs.save(this,splitFirst.name,second.name)" in s
assert "SavedAppPairs.remove(this,pair)" in s
assert s.count("NativeSplitRequest.send(")==1
assert "SavedAppPairs.activeLauncher(this,first)" in s and "SavedAppPairs.activeLauncher(this,second)" in s
data=(root/"SavedAppPairs.java").read_text()
assert "FLAG_ACTIVITY" not in data
assert "getLaunchIntentForPackage" not in data
assert "CATEGORY_LAUNCHER" in data and "getClassName().equals(info.name)" in data
print("App pairs use one native split transport and exact enabled launcher validation.")
PY

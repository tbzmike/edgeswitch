#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
src=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$work" "$src"/{SemanticWork,SemanticVectorIndex,SemanticBatchCommit}.java tests/SemanticRefreshHostTest.java
java -cp "$work" za.co.edgeswitch.sidebar.SemanticRefreshHostTest

python3 - <<'PYTEST'
from pathlib import Path
root=Path("src/main/java/za/co/edgeswitch/sidebar")
manual=(root/"ManualData.java").read_text()
service=(root/"SidebarService.java").read_text()
semantic=(root/"SemanticRefreshService.java").read_text()
main=(root/"MainActivity.java").read_text()
narrow=service.split("static Catalog refreshShortcutCatalog",1)[1].split("private void cancelRefresh",1)[0]
assert "ShortcutSearch.collect" in narrow and "shortcutId()==null" in narrow
assert "SemanticEncoder" not in narrow and "SemanticModels" not in narrow
assert "refreshShortcutCatalog" in manual and "ManualData.collect(this,true,job.signal)" in semantic
assert "Refresh app shortcuts" in main and "frame.shortcutVisibility.setOnLongClickListener" in service
assert "app shortcuts refreshed" in semantic
print("PASS: dedicated shortcut refresh and Smart Semantic catalog share actual publisher discovery; no model work for shortcut-only action.")
PYTEST

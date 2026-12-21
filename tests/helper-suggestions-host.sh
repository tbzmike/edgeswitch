#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$work" \
  src/main/java/za/co/edgeswitch/sidebar/HelperSuggestionPolicy.java tests/HelperSuggestionPolicyTest.java
java -cp "$work" za.co.edgeswitch.sidebar.HelperSuggestionPolicyTest
python3 - <<'PY'
from pathlib import Path
root=Path("src/main/java/za/co/edgeswitch/sidebar")
s=(root/"HelperSuggestions.java").read_text()
launch=(root/"AppLaunch.java").read_text()
assert "HelperSuggestions.launched" in launch.split("static void remember(Context context,ComponentName component)",1)[1].split("static void remember(Context context,String key)",1)[0]
assert "HelperSuggestions.launched" not in (root/"ForegroundEnableService.java").read_text()
assert "store.getBoolean(OPT_IN,false)" in s and ".clear().putBoolean(OPT_IN,enable)" in s
for prohibited in ("startActivity(", "setApplicationEnabledSetting", "requestPermissions", "AlarmManager",
                   "JobScheduler","new Handler(","android.permission.INTERNET","URLConnection"):
    assert prohibited not in s,prohibited
assert "local_helper_suggestions" not in (root/"BackupData.java").read_text()
print("PASS: opt-in only, launcher dispatch hook only, no background receiver/work or backup collection.")
PY

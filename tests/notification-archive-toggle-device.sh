#!/usr/bin/env bash
# Disposable Android emulator; no root grant or real archived notifications needed.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){
 a shell rm -f /sdcard/edgeswitch-archive-float.xml
 a shell uiautomator dump /sdcard/edgeswitch-archive-float.xml >/dev/null 2>&1 || return
 a exec-out cat /sdcard/edgeswitch-archive-float.xml
}
diag(){
 dump > diagnostics/archive-float-ui.xml || true
 a shell dumpsys window windows > diagnostics/archive-float-windows.txt || true
 a shell logcat -d -s AndroidRuntime:E > diagnostics/archive-float-crashes.txt || true
}
trap diag ERR
xy(){
 dump | python3 -c '
import sys,re,xml.etree.ElementTree as E
q=sys.argv[1].casefold()
for n in E.parse(sys.stdin).iter("node"):
    if q in tuple(n.get(k,"").casefold() for k in ("text","content-desc")):
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if r>x and b>y: print((r+x)//2,(b+y)//2);break
else: sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){
 for _ in {1..12}; do if xy "$1"; then return; fi; sleep .5; done
 echo "Missing archive UI: $1" >&2;return 1
}
tap(){ local pt;pt=$(waitxy "$1");a shell input tap $pt; }
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
secure_panel(){
 a shell dumpsys window windows | python3 -c '
import sys,re
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
    if "EdgeSwitch panel}" in w.splitlines()[0] and "SECURE" in w: break
else: sys.exit("Archive overlay is not secure")
'
}
a root
a wait-for-device
test "$(a shell id -u | tr -d '\r')" = 0
a install -r --no-incremental "$1"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
work=$(mktemp -d)
trap 'diag; rm -rf "$work"' ERR
trap 'rm -rf "$work"' EXIT
base=/data/user/0/$pkg
python3 - "$work" <<'FIXTURE'
import pathlib, sqlite3, sys, time
root=pathlib.Path(sys.argv[1]); now=int(time.time()*1000)
(root/'notification_archive_local.xml').write_text(f"""<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><boolean name="auto" value="true"/><boolean name="import_on_power" value="true"/>
<long name="last_nonempty_read" value="{now}"/></map>
""")
with sqlite3.connect(root/'edgeswitch-notification-archive.db') as db:
    db.execute("CREATE TABLE history(id TEXT PRIMARY KEY NOT NULL, posted INTEGER NOT NULL, pkg TEXT NOT NULL, title TEXT, body TEXT)")
    db.execute("INSERT INTO history VALUES (?,?,?,?,?)", ("test-id",now,"com.android.settings","Saved QA notification","Kept while imports are paused"))
FIXTURE
uid=$(a shell stat -c %u "$base" | tr -d '\r')
a shell mkdir -p "$base/shared_prefs" "$base/no_backup"
a push "$work/notification_archive_local.xml" "$base/shared_prefs/notification_archive_local.xml"
a push "$work/edgeswitch-notification-archive.db" "$base/no_backup/edgeswitch-notification-archive.db"
a shell chown -R "$uid:$uid" "$base/shared_prefs" "$base/no_backup"
a shell restorecon -RF "$base/shared_prefs" "$base/no_backup"
open_archive(){
 a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
 tap 'Notification archive'
 waitxy 'Saved QA notification' >/dev/null
}
readprefs(){ a shell cat "$base/shared_prefs/notification_archive_local.xml"; }
open_archive
tap 'Auto-import: On'
waitxy 'Auto-import: Off' >/dev/null
waitxy 'Saved QA notification' >/dev/null
waitxy 'Import saved Android notifications' >/dev/null
prefs=$(readprefs)
grep -F 'name="auto_import_paused" value="true"' <<<"$prefs"
grep -F 'name="import_on_power" value="true"' <<<"$prefs"
grep -F 'name="auto" value="true"' <<<"$prefs"
a shell am force-stop "$pkg"
open_archive
waitxy 'Auto-import: Off' >/dev/null
tap 'Auto-import: Off'
tap 'Turn on'
waitxy 'Auto-import: On' >/dev/null
a shell dumpsys jobscheduler > "$work/active-jobs"
grep -F 'za.co.edgeswitch.sidebar/.NotificationArchiveJob' "$work/active-jobs"
tap 'Auto-import: On'
waitxy 'Auto-import: Off' >/dev/null
a shell dumpsys jobscheduler > "$work/paused-jobs"
if grep -F 'JOB #' "$work/paused-jobs" | grep -F 'za.co.edgeswitch.sidebar/.NotificationArchiveJob'; then
 echo 'Scheduled job remained active after pausing' >&2; exit 1
fi
waitxy 'Saved QA notification' >/dev/null
echo 'PASS: one control pauses configured timer/power modes, survives restart, restores schedule and keeps saved data.'

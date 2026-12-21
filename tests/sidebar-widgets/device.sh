#!/usr/bin/env bash
# Run on the Android emulator against an already installed EdgeSwitch test build.
set -Eeuo pipefail
a(){ timeout 25 adb -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.widgetfixture
a install --no-incremental -r "${1:-build/edgeswitch-widget-fixture.apk}"
dump(){ a shell uiautomator dump /sdcard/edgeswitch-widgets.xml >/dev/null && a exec-out cat /sdcard/edgeswitch-widgets.xml; }
diag(){
 mkdir -p diagnostics
 dump >diagnostics/sidebar-widgets.xml || true
 python3 -c 'import xml.etree.ElementTree as E; print([(n.get("text"),n.get("content-desc"),n.get("hint")) for n in E.parse("diagnostics/sidebar-widgets.xml").iter("node") if n.get("text") or n.get("content-desc") or n.get("hint")])' || true
 a shell dumpsys appwidget > diagnostics/sidebar-widgets-dump.txt || true
 a shell logcat -d >diagnostics/sidebar-widgets-log.txt || true
}
trap diag ERR
xy(){ dump | python3 -c '
import re,sys,xml.etree.ElementTree as E
want=sys.argv[1].casefold()
for n in E.parse(sys.stdin).iter("node"):
    labels=(n.get("text",""),n.get("content-desc",""),n.get("resource-id",""),n.get("hint",""))
    if any(t.casefold()==want or (want.endswith("*") and t.casefold().startswith(want[:-1])) for t in labels):
        l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if l<r and t<b:
            print((l+r)//2,(t+b)//2);break
else: sys.exit(1)
' "$1" 2>/dev/null; }
findxy(){ local xy_out; for _ in {1..5}; do if xy_out=$(xy "$1"); then echo "$xy_out"; return; fi; sleep .35; done; echo "Could not find $1" >&2; return 1; }
tap(){ local p; p=$(findxy "$1"); a shell input tap $p; }
expect(){ findxy "$1" >/dev/null; }
start_widgets(){
 # Use a clean Settings screen after earlier test activities.
 a shell am force-stop "$pkg"
 a shell am start -W -n "$pkg/.MainActivity"
 tap "Search EdgeSwitch settings"
 sleep .7
 a shell input text widgets
 # Dismiss the IME before tapping the Settings result. Gboard can overlap it
 # during layout and apply an autocorrect suggestion instead of opening it.
 a shell input keyevent KEYCODE_BACK
 sleep .5
 tap "${WIDGET_SETTINGS_LABEL:-Sidebar widgets}"
 expect "Add widget"
}
pick(){
 tap 'Add widget'
 local p center x y
 for _ in {1..7}; do
   if p=$(xy 'EdgeSwitch configurable proof widget*'); then a shell input tap $p; return; fi
   center=$(xy 'Drive quick actions*' || xy 'Chrome search*' || echo '540 1300')
   read -r x y <<< "$center"
   a shell input swipe "$x" "$y" "$x" "$((y-290))" 330
   sleep .35
 done
 echo 'Widget fixture was not in the installed provider list' >&2
 return 1
}
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
start_widgets
expect "No widgets yet*"
# Deny the first bind request. Test BIND denial separately from provider config cancellation.
a shell cmd appwidget revokebind --package "$pkg" --user 0
pick
p=
for id in android:id/button2 Cancel "Don't allow"; do if p=$(xy "$id"); then break; fi; done
[[ -n "$p" ]]
a shell input tap $p
expect "Widget not added."
expect "No widgets yet*"
echo 'PASS: Android widget bind denial leaves no visible widget.'
# Use the emulator shell's explicit test-only grant to avoid OEM permission-dialog labels
# in the next checks. No programmatic grant exists in EdgeSwitch itself.
a shell cmd appwidget grantbind --package "$pkg" --user 0
pick
tap "Cancel proof widget"
expect "Widget not added."
expect "No widgets yet*"
pick
tap "Save proof widget"
expect "Active EdgeSwitch proof widget"
tap "Full screen"
expect "Floating view"
expect "Active EdgeSwitch proof widget"
tap "Floating view"
expect "Active EdgeSwitch proof widget"
tap "Close widgets"
a shell am force-stop "$pkg"
start_widgets
expect "Active EdgeSwitch proof widget"
tap "Remove widget: EdgeSwitch configurable proof widget"
tap "Remove"
expect "No widgets yet*"
a shell am force-stop "$pkg"
start_widgets
expect "No widgets yet*"
a shell cmd appwidget revokebind --package "$pkg" --user 0
a uninstall "$fixture"
echo 'PASS: configurable widget cancellation, rendering, floating/full-screen, persistence, and removal.'

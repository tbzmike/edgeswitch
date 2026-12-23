#!/usr/bin/env bash
set -Eeuo pipefail
a(){ timeout 30 adb -s "${EV:-emulator-5554}" "$@"; }
app=za.co.edgeswitch.sidebar
mkdir -p diagnostics
trap 'a shell dumpsys window windows >diagnostics/handle-adjust-windows.txt || true; a shell logcat -d -s EdgeSwitch:V AndroidRuntime:E >diagnostics/handle-adjust-log.txt || true; a exec-out screencap -p >diagnostics/handle-adjust.png || true' ERR
point(){
    a shell uiautomator dump /sdcard/handle-adjust.xml >/dev/null
    a exec-out cat /sdcard/handle-adjust.xml | python3 -c '
import sys, re, xml.etree.ElementTree as E
label,part=sys.argv[1:]
for n in E.parse(sys.stdin).iter("node"):
    if label.casefold() not in (n.get("text","").casefold(),n.get("content-desc","").casefold()): continue
    l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
    if l==r or t==b: continue
    print({"min":l+4,"mid":(l+r)//2,"max":r-4}[part],(t+b)//2)
    break
else: sys.exit("Missing UI control: "+label)
' "$1" "${2:-mid}"
}
tap(){
    local p
    p=$(point "$@") || return 1
    a shell input tap $p
}
frame(){
    a shell dumpsys window windows | python3 -c '
import re,sys
for w in re.split(r"\n\s*Window #\d+",sys.stdin.read())[1:]:
    if "EdgeSwitch handle}" not in w.splitlines()[0]: continue
    if "Surface: shown=true" not in w: continue
    f=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",w)
    if f: print(*f.groups()); break
else: sys.exit("No visible EdgeSwitch handle")
'
}
wait_frame(){
    for _ in {1..25}; do
        if frame 2>/dev/null; then return; fi
        sleep .4
    done
    return 1
}
a install -r --no-incremental "$1"
a shell appops set "$app" SYSTEM_ALERT_WINDOW allow
a shell svc power stayon true
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell settings put system accelerometer_rotation 0
a shell settings put system user_rotation 0
a shell am start -W -n "$app/.MainActivity" >/dev/null
if ! tap 'Start EdgeSwitch'; then
    tap 'Continue to EdgeSwitch'
    tap 'Start EdgeSwitch'
fi
read -r oldl oldt oldr oldb <<<"$(wait_frame)"
# Sidebar handle is a Settings button. If it is below the fold, search settings for it.
open_handle(){
    if ! tap 'Sidebar handle'; then
        tap 'Search EdgeSwitch settings'
        a shell input text 'Sidebar%shandle'
        a shell input keyevent KEYCODE_BACK
        tap 'Sidebar handle'
    fi
}
open_handle
tap 'Left/right position' min
tap 'Up/down position' min
tap 'Handle height / length' max
tap Save
a shell input keyevent KEYCODE_HOME
sleep 1
read -r l t r b <<<"$(wait_frame)"
[[ "$l" == 0 && "$t" -lt "$oldt" && $((b-t)) -gt $((oldb-oldt)) ]]
a shell input tap "$(((l+r)/2))" "$(((t+b)/2))"
tap Close
echo 'PASS: settings moved the taller handle to the left edge, and it still opens the panel.'
a shell am start -W -n "$app/.MainActivity" >/dev/null
open_handle
tap 'Left/right position' max
tap 'Up/down position' mid
tap 'Handle height / length' min
tap 'Handle opacity' min
tap Save
a shell input keyevent KEYCODE_HOME
sleep 1
read -r l2 t2 r2 b2 <<<"$(wait_frame)"
displayWidth=$(a shell wm size | tail -n 1 | grep -oE '[0-9]+x[0-9]+' | cut -dx -f1)
[[ "$r2" == "$displayWidth" && "$t2" -gt "$t" && $((b2-t2)) -lt $((b-t)) ]]
# Zero opacity must affect only drawing: the saved handle still opens the panel.
a exec-out screencap -p >diagnostics/handle-transparent.png
a shell input tap "$(((l2+r2)/2))" "$(((t2+b2)/2))"
tap Close
a shell am start -W -n "$app/.MainActivity" >/dev/null
open_handle
tap 'Handle opacity' max
tap Save
a shell input keyevent KEYCODE_HOME
sleep .5
[[ "$(wait_frame)" == "$l2 $t2 $r2 $b2" ]]
a exec-out screencap -p >diagnostics/handle-opaque.png
cat >diagnostics/OpacityPixels.java <<'JAVA'
import java.io.File;
import javax.imageio.ImageIO;
class OpacityPixels {
    public static void main(String[] args) throws Exception {
        var clear=ImageIO.read(new File("diagnostics/handle-transparent.png"));
        var opaque=ImageIO.read(new File("diagnostics/handle-opaque.png"));
        int y=Integer.parseInt(args[0]),x=opaque.getWidth()-1, changed=0;
        for(int i=y-8;i<=y+8;i++) {
            int p=opaque.getRGB(x,i), q=clear.getRGB(x,i), delta=0;
            for(int k=0;k<3;k++)delta+=Math.abs((p>>>(8*k)&255)-(q>>>(8*k)&255));
            if(delta>15)changed++;
        }
        if(changed<6)throw new AssertionError("Opacity did not change visible pixels at the screen edge: "+changed);
        System.out.println("PASS: opacity changed visible pixels at the final screen column without changing touch bounds.");
    }
}
JAVA
java diagnostics/OpacityPixels.java "$(((t2+b2)/2))"
a shell input keyevent KEYCODE_SLEEP
sleep 1
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
[[ "$(wait_frame)" == "$l2 $t2 $r2 $b2" ]]
# Hold with a stationary segment then drag inward in one touch sequence.
p="$((l2+8)) $(((t2+b2)/2))"
read -r x y <<<"$p"
a shell input draganddrop "$x" "$y" "$((x-140))" "$y" 550
sleep 1
read -r l3 t3 r3 b3 <<<"$(wait_frame)"
[[ "$r3" -lt "$((r2-70))" && "$t3" == "$t2" && "$b3" == "$b2" ]]
a shell input tap "$(((l3+r3)/2))" "$(((t3+b3)/2))"
tap Close
echo 'PASS: right edge, saved position after wake, and inward drag with height preserved.'

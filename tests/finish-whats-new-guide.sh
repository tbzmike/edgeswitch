#!/usr/bin/env bash
# Fresh-install tests enter normal settings using the real visible Done button.
# Do not mark the guide seen through preferences or bypass a production UI.
finish_whats_new_guide() {
    local a_cmd="${1:-a}" focus xy attempt
    for attempt in {1..10}; do
        focus=$("$a_cmd" shell dumpsys window | grep 'mCurrentFocus=' | head -1 || true)
        if [[ "$focus" == *za.co.edgeswitch.sidebar*WhatsNewActivity* || "$focus" == *za.co.edgeswitch.sidebar*GettingStartedActivity* ]]; then
            "$a_cmd" shell uiautomator dump /sdcard/edge-guide.xml >/dev/null
            xy=$("$a_cmd" exec-out cat /sdcard/edge-guide.xml | python3 -c '
import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
    if (n.get("text") or "").casefold() in ("done", "skip setup for now", "continue without sidebar") and n.get("package")=="za.co.edgeswitch.sidebar":
        x,y,r,b=map(int,re.findall(r"-?\d+",n.get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2);break
else: sys.exit(1)
') || { sleep .4; continue; }
            "$a_cmd" shell input tap $xy
            sleep 1
            continue
        fi
        if [[ "$focus" == *za.co.edgeswitch.sidebar*MainActivity* ]]; then return 0; fi
        sleep .5
    done
    echo "MainActivity not reached after actual guide interaction" >&2
    return 1
}

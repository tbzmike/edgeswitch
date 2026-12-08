#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$0")/.."
app=za.co.edgeswitch.sidebar
manager=moe.shizuku.privileged.api
[[ "$(adb shell id -u | tr -d '\r')" == 2000 ]]
adb install -r --no-incremental build/shizuku-test.apk
adb shell 'p=$(pm path moe.shizuku.privileged.api); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' > diagnostics/shizuku-start.txt
adb shell am force-stop "$app"
adb shell am start -W -n "$app/.MainActivity"
snapshot(){
  adb shell uiautomator dump /sdcard/shizuku-recent.xml >/dev/null
  adb exec-out cat /sdcard/shizuku-recent.xml > diagnostics/shizuku-ui.xml
}
center(){
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse("diagnostics/shizuku-ui.xml").iter("node"):
    if re.search(sys.argv[1], n.get("text","")):
        x,y,r,b=map(int,re.findall(r"\d+",n.attrib["bounds"]))
        print((x+r)//2,(y+b)//2)
        break
else: sys.exit(1)
PY
}
opened=false
for _ in {1..12}; do
  snapshot
  if pt=$(center '^Set up Live Recents with Shizuku$'); then
    read -r x y <<< "$pt"; adb shell input tap "$x" "$y"; opened=true; break
  fi
  adb shell input swipe 460 1540 460 1120 350
done
[[ "$opened" == true ]]
for _ in {1..25}; do
  snapshot
  if grep -Fq 'Shizuku verified without root.' diagnostics/shizuku-ui.xml; then
    echo 'PASS: EdgeSwitch used ADB-started Shizuku to read live tasks; root was not granted.'
    exit 0
  fi
  if pt=$(center '^(Allow|Allow all the time|Always allow|Allow only this time)$'); then
    read -r x y <<< "$pt"; adb shell input tap "$x" "$y"
  fi
  sleep 1
done
echo 'Shizuku setup did not confirm a non-root snapshot.'
exit 1

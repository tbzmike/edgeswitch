#!/usr/bin/env bash
# Disposable emulator only. Tests local-only file previews with disposable fixtures.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}; ev=${EV:-emulator-5554}
a(){ timeout 28 "$adb" -s "$ev" "$@"; }
pkg=za.co.edgeswitch.sidebar
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
dump(){ a shell rm -f /sdcard/edgeswitch-files-test.xml; a shell uiautomator dump /sdcard/edgeswitch-files-test.xml >/dev/null 2>&1 || return; a exec-out cat /sdcard/edgeswitch-files-test.xml; }
diag(){
    dump > diagnostics/file-previews-ui.xml || true
    a shell dumpsys window windows > diagnostics/file-previews-windows.txt || true
    a shell logcat -d -s AndroidRuntime:E > diagnostics/file-previews-crashes.txt || true
}
trap diag ERR
source tests/sidebar-tab-navigation.sh
xy(){
  dump | python3 -c '
import re, sys, xml.etree.ElementTree as ET
need=sys.argv[1].casefold().split("|")
for n in ET.parse(sys.stdin).iter("node"):
    vals=[n.get(k,"").casefold() for k in ("text","content-desc")]
    if any(any(v.startswith(p[:-1]) if p.endswith("*") else v==p for v in vals) for p in need):
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if r>x and b>y: print((x+r)//2,(y+b)//2); break
else: sys.exit(1)
' "$1" 2>/dev/null
}
waitxy(){
  for _ in {1..12}; do if xy "$1"; then return; fi; sleep .6; done
  echo "Files test did not find: $1" >&2; return 1
}
tap(){ local p; p=$(waitxy "$1"); a shell input tap $p; }
panel(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
open_panel(){ a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"; scroll_sidebar_tabs forward; scroll_sidebar_tabs forward; waitxy "Pinned|All apps|Files" >/dev/null; for _ in {1..4}; do if xy Files >/dev/null; then tap Files; panel; return; fi; scroll_sidebar_tabs forward; done; return 1; }

a install -r --no-incremental "$1"
a shell pm clear "$pkg"
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell appops set --uid "$pkg" MANAGE_EXTERNAL_STORAGE allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
a shell mkdir -p /sdcard/Download/PreviewFixture
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
printf '# A preview heading\n\n- First item\n1. Second item\n\n~~~\n# Literal code\n~~~\n' > "$fixture/Preview.md"
printf 'not an image\n' > "$fixture/Broken.png"
python3 - "$fixture/Valid.png" <<'PNG'
import struct, sys, zlib
w=h=64
def chunk(tag, data):
    return struct.pack('>I',len(data))+tag+data+struct.pack('>I',zlib.crc32(tag+data)&0xffffffff)
header=struct.pack('>IIBBBBB',w,h,8,2,0,0,0)
body=b''.join(b'\0'+bytes((17,120+y,y))*w for y in range(h))
with open(sys.argv[1],'wb') as file:
    file.write(b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',header)+chunk(b'IDAT',zlib.compress(body))+chunk(b'IEND',b''))
PNG
for item in Preview.md Broken.png Valid.png; do a push "$fixture/$item" "/sdcard/Download/PreviewFixture/$item"; done
open_panel
tap '▸  Download|Download'
tap '▸  PreviewFixture|PreviewFixture'
tap Preview.md
waitxy 'A preview heading*' >/dev/null
dump | python3 -c '
import xml.etree.ElementTree as E,sys
t=[n.get("text","") for n in E.parse(sys.stdin).iter("node")]
assert any(s.startswith("A preview heading") and "• First item" in s
           and "1. Second item" in s and "# Literal code" in s for s in t),t
'
panel
tap 'Back to files'
tap Valid.png
waitxy 'Image preview' >/dev/null
panel
tap 'Files options'
tap 'Full screen'
waitxy 'Image preview' >/dev/null
tap 'Back to floating Files'
waitxy 'Image preview' >/dev/null
panel
tap 'Open with'
waitxy 'Open with · Valid.png' >/dev/null
waitxy 'Clear default for this type' >/dev/null
tap 'Files options'
tap 'Full screen'
waitxy 'Open with · Valid.png' >/dev/null
tap 'Back to floating Files'
waitxy 'Open with · Valid.png' >/dev/null
panel
tap 'Back to files'
tap Broken.png
waitxy 'Couldn’t preview this file. Try Open with.' >/dev/null
waitxy 'Open with' >/dev/null
panel
echo 'PASS: floating styled Markdown, local image decode, full-screen round trip, Open with, and invalid-image fallback.'

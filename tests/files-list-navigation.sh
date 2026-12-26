#!/usr/bin/env bash
# Real touch navigation for virtualized Files lists. Requires a(), dump(), xy(), waitxy().
# All gestures stay inside the observed Files ListView or sidebar tab strip.
file_scroll() {
    local coords
    coords=$(dump | python3 -c '
import sys,re,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
    if n.get("class")=="android.widget.ListView" and n.get("scrollable")=="true":
        l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if b-t>60 and r>l:
            x=(l+r)//2; y1=t+(b-t)*3//4; y2=t+(b-t)//4
            if sys.argv[1]=="backward": y1,y2=y2,y1
            print(x,y1,x,y2);break
else:sys.exit(1)
' "$1" 2>/dev/null) || return 1
    a shell input swipe $coords 450
    sleep .35
}
file_row_xy() {
    local p direction _
    for _ in {1..2}; do
        if p=$(xy "$1"); then echo "$p";return;fi
        sleep .35
    done
    for direction in forward backward; do
        for _ in {1..8}; do
            file_scroll "$direction" || break
            if p=$(xy "$1"); then echo "$p";return;fi
        done
    done
    # A short bounded normal wait allows an in-flight decoration to arrive.
    waitxy "$1"
}
file_row_tap() { local p; p=$(file_row_xy "$1"); a shell input tap $p; }
file_order() {
    local page all="" _
    # Ensure the first observed row really is at the start of this small fixture.
    for _ in {1..6}; do file_scroll backward || break; done
    for _ in {1..10}; do
        if ! page=$(dump | python3 -c '
import sys,xml.etree.ElementTree as E
args=set(sys.argv[1:])
root=E.parse(sys.stdin)
for view in root.iter("node"):
    if view.get("class")!="android.widget.ListView": continue
    vals=[n.get("text") for n in view.iter("node") if n.get("text") in args]
    if len(vals)!=len(set(vals)): print("ERROR duplicate visible row: "+repr(vals));sys.exit(0)
    print("\n".join(vals));break
else:sys.exit(1)
' "$@"); then continue;fi
        if [[ "$page" == ERROR\ duplicate* ]]; then echo "$page" >&2;return 1;fi
        all+="$page"$'\n'
        if printf '%s' "$all" | python3 -c '
import sys
observed=list(dict.fromkeys(line for line in sys.stdin.read().splitlines() if line))
expected=sys.argv[1:]
assert not any(x not in expected for x in observed)
sys.exit(0 if observed==expected else 1)
' "$@";then return;fi
        file_scroll forward || break
    done
    printf 'Expected ordered Files rows: %s\nObserved:\n%s\n' "$*" "$all" >&2
    return 1
}
open_files_panel() {
    local p _
    a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity"
    waitxy 'Pinned|Recent|All apps|Files' >/dev/null
    if p=$(xy 'Hide keyboard'); then a shell input tap $p; sleep .35; fi
    for _ in {1..8}; do
        if p=$(xy Files); then a shell input tap $p; panel; waitxy 'Files options' >/dev/null; return;fi
        scroll_sidebar_tabs forward || true
        sleep .35
    done
    echo "Files tab not visible after bounded sidebar tab navigation" >&2;return 1
}

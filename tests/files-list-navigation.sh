#!/usr/bin/env bash
# Real touch navigation for virtualized Files lists. Requires a(), dump(), xy(), waitxy().
# All gestures stay inside the observed Files ListView or sidebar tab strip.
file_scroll() {
    local coords
    coords=$(dump | python3 -c '
import sys,re,hashlib,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
    if n.get("class")=="android.widget.ListView" and n.get("scrollable")=="true":
        l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        if b-t>60 and r>l:
            x=(l+r)//2; y1=t+(b-t)*3//4; y2=t+(b-t)//4
            if sys.argv[1]=="backward": y1,y2=y2,y1
            signature=hashlib.sha1(str([(v.get("text"),v.get("bounds")) for v in n.iter("node") if v.get("text")]).encode()).hexdigest()
            print(x,y1,x,y2,signature);break
else:sys.exit(1)
' "$1" 2>/dev/null) || return 1
    local x1 y1 x2 y2 signature
    read -r x1 y1 x2 y2 signature <<< "$coords"
    if [[ ${file_track_viewport:-0} == 1 ]]; then
        if [[ $signature == "$file_previous_viewport" ]]; then
            (( file_same_viewport+=1 ))
            [[ $file_same_viewport -lt 2 ]] || return 1
        else
            file_same_viewport=0
        fi
        file_previous_viewport=$signature
    fi
    a shell input swipe "$x1" "$y1" "$x2" "$y2" 450
    sleep .35
}
file_row_xy() {
    local p direction _ file_track_viewport=1 file_previous_viewport='' file_same_viewport=0
    for _ in {1..2}; do
        if p=$(xy "$1"); then echo "$p";return;fi
        sleep .35
    done
    # Recents commonly resumes with the first row partly clipped by a saved
    # scroll position. Return toward the top before searching later rows.
    # Two-line metadata makes each viewport contain fewer rows; allow enough
    # overlapping gestures to traverse a complete small fixture in each direction.
    for direction in backward forward; do
        file_previous_viewport=''; file_same_viewport=0
        for _ in {1..20}; do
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

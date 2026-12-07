#!/usr/bin/env bash
# Source into a device script defining a() and dump(). Never inject gestures outside the tab strip.
scroll_sidebar_tabs() {
    local left right y
    read -r left right y <<< "$(dump | python3 -c '
import re, sys, xml.etree.ElementTree as ET
for n in ET.parse(sys.stdin).iter("node"):
    if n.get("resource-id","").endswith(":id/sidebar_tab_strip") and n.get("scrollable")=="true":
        x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
        inset=max(10,(r-x)//15)
        if r-x>2*inset and b>y:
            print(x+inset,r-inset,(y+b)//2)
            break
else: sys.exit(1)
')" || return 1
    if [[ $1 == forward ]]; then
        a shell input swipe "$right" "$y" "$left" "$y" 300
    else
        a shell input swipe "$left" "$y" "$right" "$y" 300
    fi
}

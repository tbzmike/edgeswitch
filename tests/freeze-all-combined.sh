fixture=za.co.edgeswitch.testfixture
system_app=$(a shell pm list packages -s | tr -d '\r' |
    awk -F: '$2 ~ /^com\.(android|google\.android)\.(deskclock|calculator2?|calendar)$/ && !found++ {print $2}')
test -n "$system_app"
trap 'a shell pm enable --user 0 "$system_app" >/dev/null 2>&1 || true; a shell locksettings clear --old 4826 >/dev/null 2>&1 || true; rm -rf "$out"' EXIT

authenticate_freezer(){
    for _ in {1..15}; do
        if dump | grep -Eq 'PIN area|Use PIN'; then break; fi
        sleep .45
    done
    if p=$(xy 'Use PIN'); then a shell input tap $p; fi
    a shell input text 4826
    a shell input keyevent KEYCODE_ENTER
}
frozen_state(){
    local state
    state=$(a shell dumpsys package "$1" | tr -d '\r' | awk '/^[[:space:]]*User 0:/{ print; exit }')
    if [[ ${TEST_FREEZE_PROVIDER:-shizuku} == dhizuku ]]; then
        [[ "$state" == *" hidden=true "* ]]
    else
        [[ "$state" == *" enabled=3 "* ]]
    fi
}
wait_both_frozen(){
    for _ in {1..20}; do
        if frozen_state "$fixture" && frozen_state "$system_app"; then return; fi
        sleep 1
    done
    echo "Expected both selected packages frozen." >&2
    a shell dumpsys package "$fixture" | awk '/User 0:/'
    a shell dumpsys package "$system_app" | awk '/User 0:/'
    return 1
}
a shell locksettings set-pin 4826
a shell am start -W -f 0x10008000 -n "$pkg/.MainActivity" >/dev/null
tap 'Search EdgeSwitch settings'
a shell input text Auto%sFreeze
tap 'Auto Freeze'
if [[ ${TEST_FREEZE_PROVIDER:-shizuku} == dhizuku ]]; then
    scrolltap 'Freeze provider: Shizuku'
    tap 'Dhizuku (user apps)'
    waitxy 'Freeze provider: Dhizuku' >/dev/null
fi
scrolltap 'Choose user apps to freeze (0)'
tap 'Edge Test App'
tap Save
scrolltap 'Manage user and system apps'
tap 'System apps'
authenticate_freezer
for _ in {1..8}; do
    if dump | grep -F 'Checked system apps are included in Auto Freeze' >/dev/null; then break; fi
done
dump | grep -F 'Checked system apps are included in Auto Freeze' >/dev/null
a shell uiautomator dump /sdcard/freezer-105.xml >/dev/null
field=$(a exec-out cat /sdcard/freezer-105.xml | python3 -c '
import re,sys,xml.etree.ElementTree as E
for node in E.parse(sys.stdin).iter("node"):
    if node.get("class")=="android.widget.EditText":
        x,y,r,b=map(int,re.findall(r"\d+",node.get("bounds")))
        print((x+r)//2,(y+b)//2)
        break
else: sys.exit(1)')
a shell input tap $field
a shell input text "$system_app"
a shell input keyevent KEYCODE_BACK
snapshot=$(dump)
picker=$(python3 - "$system_app" "$snapshot" <<'PY'
import re,sys,xml.etree.ElementTree as E
root=E.fromstring(sys.argv[2])
for row in root.iter("node"):
    if not any(n.get("text")==sys.argv[1] for n in row.iter("node")):
        continue
    checks=[n for n in row.iter("node") if n.get("class")=="android.widget.CheckBox"
            and n.get("enabled")=="true" and n.get("checked")=="false"]
    if len(checks)==1:
        x,y,r,b=map(int,re.findall(r"\d+",checks[0].get("bounds")))
        if r>x and b>y:
            print((x+r)//2,(y+b)//2)
            break
else: sys.exit(1)
PY
)
a shell input tap $picker
a shell input keyevent KEYCODE_HOME
a shell am start -W -a "$pkg.action.FREEZE_ALL" -n "$pkg/.FreezerShortcutEntryActivity" >/dev/null
authenticate_freezer
waitxy 'Freeze 2' >/dev/null
review=$(dump)
grep -F "$fixture" <<<"$review"
grep -F "$system_app" <<<"$review"
tap 'Freeze 2'
wait_both_frozen
a shell pm list packages -e --user 0 com.android.systemui | grep -F 'package:com.android.systemui'
echo "PASS: the authenticated Home shortcut froze a selected user app and system app with ${TEST_FREEZE_PROVIDER:-shizuku}."
if [[ ${TEST_FREEZE_PROVIDER:-shizuku} == dhizuku ]]; then exit 0; fi
a shell pm enable --user 0 "$fixture"
a shell pm enable --user 0 "$system_app"
a shell input keyevent KEYCODE_HOME
a shell am start -W -a "$pkg.action.OPEN_SEARCH" -n "$pkg/.OpenSearchActivity" >/dev/null
tap 'Freeze all'
authenticate_freezer
wait_both_frozen
a shell pm list packages -e --user 0 com.android.systemui | grep -F 'package:com.android.systemui'
echo 'PASS: the sidebar Freeze all button froze both selected apps and left the protected System UI enabled.'

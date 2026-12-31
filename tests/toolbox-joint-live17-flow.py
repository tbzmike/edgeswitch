#!/usr/bin/env python3
# Disposable-emulator normal interaction test. No Instrumentation or
# UiAutomation is connected during any actual scoped service/capture launch.
import os, subprocess, sys, time, re, xml.etree.ElementTree as ET
from pathlib import Path
ADB=os.getenv("ADB","adb")
EV=os.getenv("EV","emulator-5554")
EDGE="za.co.edgeswitch.sidebar"
TOOLBOX="za.co.tebza.toolbox"
SERVICE=TOOLBOX+"/"+TOOLBOX+".SmartSelectService"
SOURCE="za.co.tebza.smartfixture/.Source"
D=Path("diagnostics");D.mkdir(exist_ok=True)
def adb(*args,check=True):
    return subprocess.run([ADB,"-s",EV,*args],check=check,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=50).stdout
def sh(*args):return adb("shell",*args).decode("utf-8",errors="replace")
assert sh("getprop","ro.kernel.qemu").strip()=="1" or sh("getprop","ro.boot.qemu").strip()=="1"
def tree():
    sh("uiautomator","dump","/sdcard/edgeswitch-toolbox-normal.xml")
    raw=adb("exec-out","cat","/sdcard/edgeswitch-toolbox-normal.xml")
    D.joinpath("toolbox-normal-last-ui.xml").write_bytes(raw)
    try:return ET.fromstring(raw)
    except ET.ParseError:return ET.Element("empty")
def txt(n):return (n.get("text","")+" "+n.get("content-desc","")).strip()
def center(n):
    a,b,c,d=map(int,re.findall(r"\d+",n.get("bounds","")))
    assert a<c and b<d,n.attrib
    return (a+c)//2,(b+d)//2
def tap_at(n,settle=1.35):
    # uiautomator dump command returned and its process exited before this
    # deliberate tap. No test automation service stays connected.
    time.sleep(settle)
    x,y=center(n)
    sh("input","tap",str(x),str(y))
def find_exact(label,timeout=25,kind=None):
    deadline=time.monotonic()+timeout
    while time.monotonic()<deadline:
        root=tree()
        for n in root.iter("node"):
            if kind and n.get("class")!=kind:continue
            if label.casefold() in (n.get("text","").casefold(),n.get("content-desc","").casefold()):
                if n.get("enabled","true")=="true":return n
        time.sleep(.35)
    raise AssertionError("Missing exact "+label+" in "+" | ".join(txt(n) for n in root.iter("node") if txt(n)))
def wait_check(what,fn,timeout=40,interval=.8):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        if fn():return
        time.sleep(interval)
    raise AssertionError(what)
def auth_names():
    out=set()
    for item in sh("settings","get","secure","enabled_accessibility_services").strip().split(":"):
        if "/" not in item:continue
        pkg,c=item.split("/",1)
        if c.startswith("."):c=pkg+c
        out.add(pkg+"/"+c)
    return out
def frozen():return "package:"+TOOLBOX in sh("pm","list","packages","-d").splitlines()
def recovered():
    if SERVICE not in auth_names():return False
    x=sh("dumpsys","accessibility")
    # Only the selected actual service; native service dump may indent/list
    # it in one of the Bound services lines on Android14/16.
    for i,line in enumerate(x.splitlines()):
        if "Bound services" in line and SERVICE in (line+" ".join(x.splitlines()[i+1:i+5])):return True
    return False
def exact_row(label,timeout=30):
    deadline=time.monotonic()+timeout
    while time.monotonic()<deadline:
        root=tree();parents={child:par for par in root.iter() for child in par}
        for node in root.iter("node"):
            if node.get("text","").casefold()!=label.casefold() or node.get("class")=="android.widget.EditText":continue
            # The app owner detail proves this is the Toolbox publisher row,
            # not a different calculator or the search field.
            a=node
            for _ in range(5):
                if a is None:break
                group=" ".join(txt(n) for n in a.iter("node"))
                if "App shortcut · Tebza Toolbox" in group and len(list(a.iter("node")))<24:return node
                a=parents.get(a)
        time.sleep(.35)
    raise AssertionError("Missing exact Toolbox publisher row "+label+" in "+" | ".join(txt(n) for n in root.iter("node") if txt(n)))
def open_panel():
    sh("am","start","-W","-a",EDGE+".action.OPEN_SEARCH","-n",EDGE+"/.OpenSearchActivity")
    wait_check("EdgeSwitch actual panel search field not visible",lambda:any(n.get("class")=="android.widget.EditText" and n.get("package")==EDGE for n in tree().iter("node")),18,.4)
def search(q):
    root=tree();edit=next((n for n in root.iter("node") if n.get("class")=="android.widget.EditText" and n.get("package")==EDGE),None)
    if edit is None:raise AssertionError("EdgeSwitch search not visible")
    tap_at(edit)
    sh("input","keycombination","113","29");time.sleep(.2)
    if q:sh("input","text",q.replace(" ","%s"))
    else:sh("input","keyevent","KEYCODE_DEL")
    time.sleep(.6)
def source():
    sh("am","start","-W","-n",SOURCE,"--ez","secure","false")
    find_exact("TEBZA TEST\nSCREEN TEXT")
    # Wait for the source to be the only visible non-Edge task before opening.
    time.sleep(1.5)
def wait_target():
    # .16 finishes its transparent entry before opening the live overlay.
    # Native window state and actual resumed source, not a preview Activity,
    # prove that the overlay is operating on the original visible app.
    wait_check("Actual scoped native authorization missing",lambda:SERVICE in auth_names(),45)
    def exact():
        window=sh("dumpsys","window","windows")
        tasks=sh("dumpsys","activity","activities")
        return "Smart Select live screen" in window and bool(re.search(r"(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture",tasks))
    wait_check("Actual source did not resume beneath live Toolbox overlay",exact,45)
    print("PASS: actual original source resumed beneath live overlay, authorization restored",flush=True)
    # No UIAutomation between click and live capture/region action.
def diag():
    for cmd,name in [(["dumpsys","accessibility"],"accessibility"),(["dumpsys","window","windows"],"windows"),(["dumpsys","activity","activities"],"tasks"),(["logcat","-d"],"logcat"),(["dumpsys","alarm"],"alarm"),(["dumpsys","power"],"power"),(["dumpsys","activity","services",EDGE],"services")]:
        try:D.joinpath("toolbox-normal-"+name+".txt").write_text(sh(*cmd))
        except Exception:pass
try:
    wait_check("Initial user-authorized Toolbox service not present",lambda:SERVICE in auth_names(),20)
    # Public app shortcut launches an actual review. Only the test-selected
    # Toolbox may appear in this bulk selection; never shell-disable the app.
    sh("am","start","-W","-a",EDGE+".action.FREEZE_ALL","-n",EDGE+"/.FreezerShortcutEntryActivity")
    find_exact("Tebza Toolbox\n"+TOOLBOX)
    tap_at(find_exact("Freeze 1"))
    wait_check("Actual manual freezer did not disable Toolbox and revoke service",lambda:frozen() and SERVICE not in auth_names(),55)
    print("PASS: normal EdgeSwitch review genuinely froze Toolbox and revoked selected service",flush=True)
    sh("input","keyevent","KEYCODE_HOME");time.sleep(.8)
    # Start the real user-enabled persistent sidebar after the cold-entry
    # manual freezer test. A temporary search-only service intentionally
    # stops when its panel closes and never schedules Auto Freeze.
    sh("am","start","-W","-a",EDGE+".action.START_SIDEBAR","-n",EDGE+"/.StartSidebarActivity")
    def persistent_sidebar():
        d=sh("dumpsys","activity","services",EDGE)
        return EDGE+"/.SidebarService" in d and "isForeground=true" in d
    wait_check("Persistent user-started SidebarService not running",persistent_sidebar,30)
    sh("input","keyevent","KEYCODE_HOME");time.sleep(1)
    print("PASS: actual Start EdgeSwitch user shortcut started persistent sidebar, not search-only service",flush=True)
    open_panel();search("Calculator");tap_at(exact_row("Calculator"))
    wait_check("Unrelated Calculator did not wake Toolbox",lambda:not frozen(),45)
    wait_check("Actual Toolbox main activity not resumed",lambda:any("topResumedActivity" in x or "mResumedActivity" in x for x in sh("dumpsys","activity","activities").splitlines() if TOOLBOX+"/.Main" in x),25)
    assert SERVICE not in auth_names(),"Ordinary unrelated Toolbox route restored selected service"
    print("PASS: normal unrelated Calculator shortcut thawed Toolbox without selected service",flush=True)
    source();open_panel();search("Smart Select");exact_row("Smart Select / Select Text")
    search("Select Text");tap_at(exact_row("Smart Select / Select Text"))
    wait_target()
    subprocess.run([sys.executable,"tests/toolbox-joint-live17-region-device.py","search"],check=True)
    # One more exact launch while the service remains authorized. Verify
    # direct live exposed-text selection from the original app, no OCR claim.
    source();open_panel();search("Select Text");tap_at(exact_row("Smart Select / Select Text"));wait_target()
    subprocess.run([sys.executable,"tests/toolbox-joint-live17-region-device.py","text-word"],check=True)
    # Exact second launch for direct native text-handle expansion. No
    # result or OCR screen may substitute the original source.
    source();open_panel();search("Smart Select");tap_at(exact_row("Smart Select / Select Text"));wait_target()
    subprocess.run([sys.executable,"tests/toolbox-joint-live17-region-device.py","text-range"],check=True)
    # Genuine configured one-minute Auto Freeze timer. Android's inexact
    # wakeup alarm may be batched; no accelerated clock or synthetic trigger.
    assert persistent_sidebar(),"Persistent sidebar stopped before screen-off timer"
    sh("input","keyevent","KEYCODE_SLEEP")
    wait_check("Device did not become noninteractive",lambda:"mWakefulness=Asleep" in sh("dumpsys","power") or "mInteractive=false" in sh("dumpsys","power") or "Display Power: state=OFF" in sh("dumpsys","power"),15)
    wait_check("Actual screen-off alarm not scheduled",lambda:"AUTO_FREEZE" in sh("dumpsys","alarm") or (frozen() and SERVICE not in auth_names()),25,1)
    print("PASS: actual screen-off Auto Freeze alarm scheduled",flush=True)
    wait_check("Real configured screen-off alarm did not deliver verified Toolbox freeze/revoke (Android may batch inexact alarms)",lambda:frozen() and SERVICE not in auth_names(),210,3)
    print("PASS: actual screen-off Auto Freeze timer revoked Toolbox service on genuine freeze",flush=True)
    sh("input","keyevent","KEYCODE_WAKEUP");sh("wm","dismiss-keyguard");time.sleep(1.5)
    source();open_panel()
    search("")
    # Empty search opens Recents. Exact row must already be present in
    # ordinary chronological history; do not type search for this launch.
    tap_at(exact_row("Smart Select / Select Text"))
    wait_target()
    subprocess.run([sys.executable,"tests/toolbox-joint-live17-region-device.py","recents"],check=True)
    print("PASS: exact native normal-shell Toolbox search aliases, original source region, actual one-minute freeze/revoke and original source frozen Recents",flush=True)
except BaseException:
    diag();raise

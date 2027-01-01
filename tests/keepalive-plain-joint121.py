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
# Exact controlled emulator fixture; no production Settings writes are made by
# the test except the explicit native-user revocation negative case.
phase=os.environ.get("KEEP_PHASE","shortcut")
assert phase in ("main","shortcut","recents","optout","paused","first","native-off")
negative=phase in ("paused","first","native-off","optout")
UNRELATED="za.co.edgeswitch.testfixture"
def bound():
 x=sh("dumpsys","accessibility")
 return bool(re.search(r"Bound services:\{[^}]*Toolbox Smart Select \(optional\)",x,re.DOTALL))
def overlay_now():return "Smart Select live screen" in sh("dumpsys","window","windows")
def original():
 return bool(re.search(r"(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture",sh("dumpsys","activity","activities")))
def freeze_real():
 sh("am","start","-W","-a",EDGE+".action.FREEZE_ALL","-n",EDGE+"/.FreezerShortcutEntryActivity")
 find_exact("Tebza Toolbox\n"+TOOLBOX)
 tap_at(find_exact("Freeze 1"))
 wait_check("Actual manual freezer did not disable Toolbox",frozen,55)
 print("PLAIN REAL FROZEN",flush=True)
def start_persistent():
 sh("input","keyevent","KEYCODE_HOME");time.sleep(.8)
 sh("am","start","-W","-a",EDGE+".action.START_SIDEBAR","-n",EDGE+"/.StartSidebarActivity")
 wait_check("Persistent sidebar missing",lambda:EDGE+"/.SidebarService" in sh("dumpsys","activity","services",EDGE),30)
 sh("input","keyevent","KEYCODE_HOME");time.sleep(1)
def state():
 tasks=sh("dumpsys","activity","activities")
 now={"authorized":SERVICE in auth_names(),"bound":bound(),"frozen":frozen(),"overlay":overlay_now(),"original":original(),
      "toolbox_activity":bool(re.search(r"(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.toolbox.*SmartSelectActivity",tasks))}
 return now
def timeline(label,wanted,seconds=35):
 import json
 start=time.monotonic();records=[];prior=None;found=False
 while time.monotonic()-start<seconds:
  current=state();current["elapsed"]=round(time.monotonic()-start,2)
  assert other.issubset(auth_names()),"Unrelated service authorizations were changed"
  assert "package:"+UNRELATED in sh("pm","list","packages","-d"),"Unrelated deliberately disabled app was enabled"
  signature=tuple((k,v) for k,v in current.items() if k!="elapsed")
  if signature!=prior:
   print(label+" "+str(current),flush=True);records.append(current);prior=signature
  if wanted is not None and wanted(current):found=True;break
  time.sleep(.45)
 D.joinpath("plain-"+label+".json").write_text(json.dumps(records,indent=2))
 if wanted is not None:assert found,"Actual plain path did not meet recovery: "+str(records)
 return records
def launch_shortcut(search_text):
 source();open_panel();search(search_text);tap_at(exact_row("Smart Select / Select Text"))
 wait_check("Exact route failed to thaw Toolbox",lambda:not frozen(),45)
def direct_shortcut():
 source();sh("am","start","-W","-a","android.intent.action.VIEW","-d","tebzatools://open/select_text_on_screen","-n",TOOLBOX+"/.SmartSelectActivity")
def revoke_exact_native():
 # Explicit test-owner native revocation on disposable emulator: remove ONLY
 # selected exact entry; all other raw authorizations preserved.
 raw=sh("settings","get","secure","enabled_accessibility_services").strip()
 def normalized(value):
  pkg,cls=value.split("/",1);return pkg+"/"+(pkg+cls if cls.startswith(".") else cls)
 revised=":".join(x for x in raw.split(":") if x and normalized(x)!=SERVICE)
 assert revised and revised!=raw
 sh("settings","put","secure","enabled_accessibility_services",revised)
 wait_check("Test owner exact native revocation not observed",lambda:SERVICE not in auth_names(),5)
try:
 if phase in ("first","paused"):
  assert SERVICE not in auth_names() and not bound(),"Negative fixture accidentally authorized"
 else:
  wait_check("Initial UI consent absent",lambda:SERVICE in auth_names(),20)
  wait_check("Initial real service not connected",bound,20)
 other=auth_names()-{SERVICE};assert other
 sh("pm","disable-user","--user","0",UNRELATED)
 wait_check("Unrelated disabled test app did not freeze",lambda:"package:"+UNRELATED in sh("pm","list","packages","-d"),10)
 start_persistent()
 if not negative:
  # Prove actual native live entry and explicit synthetic-only screenshot
  # opt-in before freeze, and create real history for the Recents case.
  source();open_panel();search("Select Text");tap_at(exact_row("Smart Select / Select Text"))
  wait_target()
  subprocess.run([sys.executable,"tests/toolbox-joint-live17-region-device.py","search"],check=True)
 freeze_real()
 # Wait longer than the native short post-freeze observation window, leaving
 # the genuine per-package witness alive only while actual package frozen.
 for delay in (0,2,6):
  time.sleep(delay);print("REAL FROZEN STATE",frozen(),"auth",SERVICE in auth_names(),"bound",bound(),flush=True)
 assert not bound() and frozen() and other.issubset(auth_names())
 if phase in ("main","first","paused","optout","native-off"):
  open_panel();search("Calculator");tap_at(exact_row("Calculator"))
  wait_check("Actual ordinary Toolbox Main did not thaw",lambda:not frozen(),45)
  wait_check("Actual Main activity not resumed",lambda:any("topResumedActivity" in x or "mResumedActivity" in x for x in sh("dumpsys","activity","activities").splitlines() if TOOLBOX+"/.Main" in x),20)
 else:
  launch_shortcut("" if phase=="recents" else "Select Text")
 if phase in ("first","paused"):
  recs=timeline(phase,None,24);assert all(not x["authorized"] and not x["bound"] for x in recs),"Never-authorized or explicitly paused consent was restored"
  direct_shortcut()
  recs=timeline(phase+"-direct",None,26)
  assert all(not x["authorized"] and not x["bound"] and not x["overlay"] for x in recs)
  print("PASS selected "+phase+" no grant or live capture on ordinary thaw and direct launch",flush=True)
 elif phase=="native-off":
  wait_check("Prior native authorization unavailable for explicit test-owner revocation",lambda:SERVICE in auth_names(),15)
  revoke_exact_native();recs=timeline("intentional-native-off",None,24)
  assert all(not x["authorized"] and not x["bound"] for x in recs),"Intentional native revocation was overridden"
  print("PASS explicit selected native revocation after actual thaw remains off",flush=True)
 elif phase=="optout":
  recs=timeline("restart-optout",None,25)
  seen=False
  for a in recs:
   if a["authorized"]:seen=True
   if seen:assert a["authorized"],"Unopted restart toggled the service after authorization was present"
  assert seen
  print("PASS restart opt-out did not cycle prior authorization; natural connection may vary",flush=True)
 else:
  if phase=="main":
   recs=timeline("ordinary-main",lambda x:x["authorized"] and x["bound"] and not x["frozen"])
   direct_shortcut();timeline("ordinary-main-followup-direct",lambda x:x["authorized"] and x["bound"] and x["overlay"] and x["original"])
  else:
   recs=timeline(phase,lambda x:x["authorized"] and x["bound"] and x["overlay"] and x["original"])
  # Exactly one selected service transition (retained case true->false->true;
  # loss case false->true->false->true) with all other services unchanged.
  seen=False;cycles=0
  for a in recs:
   if a["authorized"]:seen=True
   elif seen:cycles+=1;seen=False
  assert cycles<=1,"More than one selected restart after thaw"
  subprocess.run([sys.executable,"tests/toolbox-joint-live17-region-device.py","text-word"],check=True)
  print("PASS ordinary plain "+phase+" genuine package thaw, real bound service, original live source and exact clipboard; no need revoke or exact rule",flush=True)
except BaseException:
 diag();raise
finally:diag()

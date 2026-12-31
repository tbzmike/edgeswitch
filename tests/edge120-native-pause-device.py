#!/usr/bin/env python3
"""Non-root, real Android 16 smoke using the upstream unmodified Shizuku API client.
The APKs must be from the same debug build; NEVER run this on a person's phone.
This first integration gate uses the documented shell starter, not a claim of verifying wireless pairing.
"""
import subprocess as sp, sys, time, re, xml.etree.ElementTree as ET
from pathlib import Path
manager="build/emulator-app.apk";companion="unused";probe="build/NativeClient-debug.apk"
own_only=True;root_own=False;release=True
pkg="za.co.edgeswitch.sidebar"
legacy="eu.darken.porter.probe.native"
permission="moe.shizuku.manager.permission.API_V23"
server="edgeswitch_engine_server"
def adb(*args,check=True):
    return sp.run(["adb","-s","emulator-5554",*args],check=check,stdout=sp.PIPE,stderr=sp.STDOUT,text=True,timeout=90).stdout.strip()
def shell(*args,check=True): return adb("shell",*args,check=check)
def poll(desc,pred,seconds=60):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        try:
            v=pred()
            if v:return v
        except (ET.ParseError,sp.CalledProcessError): pass
        time.sleep(1)
    raise AssertionError(desc)
def nodes():
    shell("uiautomator","dump","/sdcard/es70-smoke.xml")
    return list(ET.fromstring(adb("exec-out","cat","/sdcard/es70-smoke.xml")).iter("node"))
def match(n,label):
    needle=label.casefold()
    return any((n.get(k,"").casefold().startswith(needle[:-1]) if needle.endswith("*") else n.get(k,"").casefold()==needle) for k in ("text","content-desc"))
def find(label):
    for n in nodes():
        if n.get("class")=="android.widget.EditText" and label.casefold()!="search edgeswitch settings":continue
        if match(n,label):
            xy=list(map(int,re.findall(r"-?\d+",n.get("bounds",""))))
            if len(xy)==4 and xy[0]<xy[2] and xy[1]<xy[3]:return xy
def tap(label):
    l,t,r,b=poll("Missing UI: "+label,lambda:find(label));shell("input","tap",str((l+r)//2),str((t+b)//2))
def ui_has(label):return find(label) is not None
def open_compat():
    def locate_entry():
        for label in ("Shizuku compatibility","Get compatibility app"):
            if ui_has(label): return label
    # Bringing the launcher task forward can restore its engine dashboard
    # (the actual screen seen on the previous emulator), not the settings page.
    # Use the dashboard entry directly if present; otherwise reopen the normal
    # user-visible settings entry, clearing only the activity stack.
    start_main()
    try:
        entry=poll("engine dashboard or app settings",lambda:locate_entry() or ("settings" if ui_has("Search EdgeSwitch settings") else None),seconds=12)
    except AssertionError:
        shell("am","start","-W","-f","0x04000000","-n",pkg+"/.MainActivity")
        entry=poll("engine dashboard or app settings after restoring launcher",lambda:locate_entry() or ("settings" if ui_has("Search EdgeSwitch settings") else None),seconds=15)
    if entry=="settings":
        if ui_has("Clear settings search"): tap("Clear settings search")
        open_engine_settings()
        entry=poll("compatibility entry",locate_entry,seconds=20)
    tap(entry)
    poll("actual compatibility switch",lambda:ui_has("Allow other apps to use EdgeSwitch*"))
def start_main():shell("am","start","-W","-n",pkg+"/.MainActivity")
def logs():return adb("logcat","-d","-s","PorterProbe:I","*:S")
def launch_probe():
    shell("am","force-stop",legacy); adb("logcat","-c")
    shell("am","start","-W","-n",legacy+"/eu.darken.porter.probe.ProbeActivity")
def expect(value):poll("Missing log: "+value,lambda:value in logs())
def check_no_grant():
    assert "AUTHORIZED" not in logs(),logs()
    assert "USER_SERVICE uid=" not in logs(),logs()
def open_engine_settings():
    """Follow the visible Sidebar settings group, avoiding the IME-dependent
    settings search viewport. This is still real UI navigation and consent."""
    label="Built-in privileged engine"
    # Clear a possibly restored search before opening the settings group.
    for _ in range(12):
        if ui_has("Search EdgeSwitch settings"):break
        shell("input","swipe","540","300","540","1600","350")
    assert ui_has("Search EdgeSwitch settings"), "Could not return to the visible settings header"
    if ui_has("Clear settings search"):tap("Clear settings search")
    for _ in range(12):
        if ui_has("Sidebar, collapsed"):
            tap("Sidebar, collapsed")
        if ui_has(label):
            tap(label)
            return
        shell("input","swipe","540","1590","540","460","350")
    raise AssertionError("Could not locate actual Built-in privileged engine settings button")

# Native Porter probe uses the already-pinned SDK built from upstream; no
# separate compatibility companion installation or permission bypass.
import importlib.util
spec=importlib.util.spec_from_file_location("location_guard","tests/keep-location-device.py")
g=importlib.util.module_from_spec(spec);spec.loader.exec_module(g)
def mobile_state():
    sub=int(shell("settings","get","global","multi_sim_data_call"))
    value=shell("settings","get","global","mobile_data"+str(sub))
    if value not in ("0","1"):value=shell("settings","get","global","mobile_data")
    assert value in ("0","1")
    return value=="1"
try:
    sp.run(["python3","embedded-engine/smoke.py",manager,"unused","unused","--own-only","--release"],check=True,timeout=250)
    print(adb("install","--no-incremental",probe),flush=True)
    # The actual running manager dashboard visibly reports the policy even
    # before an external compatibility companion is installed. No toggle/permission
    # is changed; the engine is already explicitly paused for third-party access.
    poll("Actual engine dashboard shows external app access paused",lambda:ui_has("App access is paused"))
    poll("Actual zero approved external apps",lambda:ui_has("Authorized: 0*"))
    print("PASS: actual manager confirms external app access paused with zero approved external apps.",flush=True)
    for attempt in range(3):
        launch_probe();expect("MODE daemon=false peek=false")
        try:
            poll("Actual paused native third-party permission denial",lambda:"DENIED" in logs() or "SecurityException" in logs() or "AUTHORIZED" in logs(),seconds=20)
        except AssertionError:
            check_no_grant()
            assert not shell("pidof",legacy+":porter-probe",check=False)
            if attempt==2:raise
            print("Retry only missing native probe response; compatibility remains OFF",flush=True)
            continue
        check_no_grant()
        assert not shell("pidof",legacy+":porter-probe",check=False)
        print("PASS: actual native external client explicitly denied under the user-visible compatibility OFF state; no host created.",flush=True)
        break
    # No access switch change: exact own manager's actual UI must still work.
    g.prepare();g.settings("Keep mobile data on")
    assert not g.toggle_value("Keep mobile data on")
    shell("cmd","phone","data","disable")
    g.wait("Native data switch off",lambda:not mobile_state(),20)
    g.toggle(True,"Keep mobile data on")
    g.wait("Exact own manager data restoration while external access paused",mobile_state,65)
    g.wait("Actual own data guard active",lambda:g.label_contains("Active · mobile data switch on"),35)
    g.toggle(False,"Keep mobile data on")
    g.wait("Own guard off",lambda:not g.service_active(),30)
    shell("cmd","phone","data","disable");time.sleep(4)
    assert not mobile_state()
    assert not shell("pidof",legacy+":porter-probe",check=False)
    print("PASS: actual own signed-manager service still restored exact data while native external client denied; opt-out verified.",flush=True)

finally:
    Path("diagnostics").mkdir(exist_ok=True)
    try:
        shell("uiautomator","dump","/sdcard/es70-smoke.xml")
        Path("diagnostics/screen.xml").write_text(adb("exec-out","cat","/sdcard/es70-smoke.xml"))
    except Exception: pass
    for name,args in [("logcat.txt",("logcat","-d")),("windows.txt",("shell","dumpsys","window","windows")),("activity.txt",("shell","dumpsys","activity","activities"))]:
        try:Path("diagnostics",name).write_text(adb(*args,check=False))
        except Exception: pass
    try:
        with open("diagnostics/screen.png","wb") as f:sp.run(["adb","-s","emulator-5554","exec-out","screencap","-p"],stdout=f,timeout=10)
    except Exception:pass

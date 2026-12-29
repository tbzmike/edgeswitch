#!/usr/bin/env python3
"""Non-root, real Android 16 smoke using the upstream unmodified Shizuku API client.
The APKs must be from the same debug build; NEVER run this on a person's phone.
This first integration gate uses the documented shell starter, not a claim of verifying wireless pairing.
"""
import subprocess as sp, sys, time, re, xml.etree.ElementTree as ET
from pathlib import Path
manager, companion, probe=map(str,sys.argv[1:4])
own_only="--own-only" in sys.argv[4:]
root_own="--root-own-only" in sys.argv[4:]
assert not root_own or own_only
release="--release" in sys.argv[4:]
pkg="za.co.edgeswitch.sidebar"
legacy="eu.darken.porter.probe.legacy"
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
        search_settings("privileged engine")
        tap("Built-in privileged engine")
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
def search_settings(text):
    def has_query_field(expected=None):
        return any(n.get("class")=="android.widget.EditText"
                   and (expected is None or n.get("text")==expected)
                   and n.get("package")==pkg for n in nodes())
    def to_search_top():
        # On Android 14 the viewport may be scrolled down among search results
        # after IME inset changes. Explicitly return to the actual query field.
        for _ in range(5):
            if has_query_field():return
            shell("input","swipe","540","300","540","1700","300")
        assert has_query_field(),"Settings query field not reachable"
    to_search_top()
    if ui_has("Clear settings search"):tap("Clear settings search")
    tap("Search EdgeSwitch settings")
    shell("input","text",text.replace(" ","%s"))
    poll("Actual settings query entered: "+text,lambda:has_query_field(text),seconds=10)
    # Back can clear an already-hidden search. Only send it if an actual IME
    # is showing. Then check the field still contains the intended query.
    if "mInputShown=true" in shell("dumpsys","input_method"):
        shell("input","keyevent","KEYCODE_BACK")
    to_search_top()
    assert has_query_field(text),"IME dismissal unexpectedly changed settings query"

try:
    assert shell("getprop","ro.kernel.qemu")=="1"
    assert shell("id","-u")=="2000"
    assert not shell("pidof",server,check=False)
    shell("input","keyevent","KEYCODE_WAKEUP");shell("wm","dismiss-keyguard")
    for x in ((manager,) if own_only else (manager,probe)): print(adb("install","--no-incremental",x),flush=True)
    start_main()
    tap("Skip all tutorials");tap("Skip setup for now");tap("Continue without sidebar")
    poll("Default EdgeSwitch menu missing",lambda:ui_has("Sidebar is off"))
    assert not shell("pidof",server,check=False)
    assert not shell("pidof",pkg+":engine",check=False), "Engine manager process started before opt-in"
    assert "package:moe.shizuku.privileged.api" not in shell("pm","list","packages").splitlines()
    print("PASS: original launcher and onboarding remain, engine off by default.",flush=True)
    search_settings("privileged engine")
    tap("Built-in privileged engine")
    poll("Explicit engine consent dialog",lambda:ui_has("Enable built-in privileged engine?"))
    for attempt in range(4):
        tap("Enable")
        time.sleep(0.6)
        if not ui_has("Enable built-in privileged engine?"):break
    poll("Engine consent was accepted",lambda:not ui_has("Enable built-in privileged engine?"))
    def manager_resumed():
        return any("eu.darken.porter.manager." in l and ("MainActivity" in l or "OnboardingActivity" in l)
                   for l in shell("dumpsys","activity","activities").splitlines() if re.search(r"(topResumedActivity|mResumedActivity|ResumedActivity)\s*[=:]",l))
    poll("Actual engine manager or onboarding resumed after consent",manager_resumed)
    # Upstream first-run walkthrough must be completed normally (no pre-seeded preferences).
    for i in range(9):
        if ui_has("Get started"):
            tap("Get started");break
        if ui_has("Continue"):tap("Continue");time.sleep(1);continue
        if not ui_has("Welcome to EdgeSwitch Engine"):break
        time.sleep(1)
    # Start with ADB shell for this stage. On-device Wireless debugging pairing is a separate gate.
    apk=shell("pm","path",pkg).splitlines()[0].removeprefix("package:")
    abi=shell("getprop","ro.product.cpu.abi")
    abi={"x86":"x86","x86_64":"x86_64","arm64-v8a":"arm64","armeabi-v7a":"arm"}[abi]
    starter=str(Path(apk).parent/"lib"/abi/"libporter.so")
    if root_own:
        assert shell("su","0","id","-u")=="0","Emulator root unavailable"
        shell("su","0",starter)
    else:shell(starter)
    def service_pid():
        failure=adb("logcat","-d","-s","EdgeSwitchEngine:E","*:S")
        if "Manager identity lookup failed" in failure:
            print(failure,flush=True)
            raise AssertionError("Engine identity lookup failed")
        return shell("pidof",server,check=False)
    poll("Engine service failed to start",service_pid)
    if release:
        poll("Actual manager reports the running service",lambda:ui_has("EdgeSwitch Engine is running*"))
    else:
        poll("Engine didn't deliver binders",lambda:"sent binders" in adb("logcat","-d","-s","Service:V","*:S"))
    print("PASS: actual service started as "+("root." if root_own else "ADB shell."),flush=True)
    if own_only:
        # The instrumentation suite resumes from this real user-activated state.
        assert "package:moe.shizuku.privileged.api" not in shell("pm","list","packages").splitlines()
        print("PASS: own engine started without a separate Shizuku or companion installation.",flush=True)
        sys.exit(0)
    # No third-party legacy binder before compatibility bridge.
    launch_probe();expect("MODE daemon=false peek=false");time.sleep(3);check_no_grant()
    print("PASS: legacy app not granted automatically.",flush=True)
    # Install the small same-signed compatibility APK independently; test user approval, not PM grant.
    print(adb("install","--no-incremental",companion),flush=True)
    shell(starter)
    poll("Engine restart incomplete",lambda:shell("pidof",server,check=False))
    # The legacy application's bind callback may race its request listener on a
    # cold launch. Retry only a missing response; any actual grant fails at once.
    # Require an explicit denial (or a SecurityException), not absence alone.
    for attempt in range(4):
        launch_probe();expect("MODE daemon=false peek=false")
        try:
            poll("Paused app must be denied",lambda:"DENIED" in logs() or "SecurityException" in logs() or "AUTHORIZED" in logs(),seconds=12)
        except AssertionError:
            check_no_grant()
            assert not shell("pidof",legacy+":porter-probe",check=False)
            if attempt==3: raise
            print("Retry cold legacy permission callback without changing engine state",flush=True)
            continue
        check_no_grant()
        assert not shell("pidof",legacy+":porter-probe",check=False)
        print("PASS: paused legacy app explicitly denied, no privileged host.",flush=True)
        break
    open_compat()
    tap("Allow other apps to use EdgeSwitch*")
    poll("Compatibility switch on",lambda:ui_has("On · apps still require individual approval*"))
    launch_probe();expect("BINDER uid=2000 version=13")
    tap("Deny");expect("DENIED");check_no_grant()
    print("PASS: unchanged Shizuku client connected and explicit denial denied its service.",flush=True)
    launch_probe();expect("BINDER uid=2000 version=13")
    # Actual independent user service reads a fixture visible to shell, not normal app UID.
    shell("sh","-c","'printf %s porter-ci-shell-access > /data/local/tmp/porter-probe.txt; chmod 600 /data/local/tmp/porter-probe.txt'")
    tap("Allow all the time");expect("AUTHORIZED managerOperationDenied=true")
    expect("USER_SERVICE uid=2000 file=porter-ci-shell-access")
    print("PASS: authorized unchanged Shizuku API client uses real shell user service; manager-only operation denied.",flush=True)
    shell("pm","revoke",legacy,permission)
    poll("Revoked service still running",lambda:not shell("pidof",legacy+":porter-probe",check=False))
    launch_probe();expect("BINDER uid=2000 version=13")
    tap("Deny");expect("DENIED");check_no_grant()
    print("PASS: grant revocation ended privileged user service; re-access denied.",flush=True)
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

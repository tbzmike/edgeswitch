#!/usr/bin/env python3
"""Actual Settings switch/boot test, isolated disposable Android emulator only."""
import subprocess as sp, time, sys, re, xml.etree.ElementTree as ET
from pathlib import Path
pkg="za.co.edgeswitch.sidebar"
def adb(*args, check=True, timeout=90):
    p=sp.run(["adb","-s","emulator-5554",*args],stdout=sp.PIPE,stderr=sp.STDOUT,text=True,timeout=timeout)
    if check and p.returncode:raise AssertionError((args,p.stdout))
    return p.stdout.strip()
def shell(*args,**kw):return adb("shell",*args,**kw)
def wait(desc,f,seconds=40):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        try:
            result=f()
            if result:return result
        except (AssertionError,ET.ParseError,sp.TimeoutExpired):pass
        time.sleep(.3)
    raise AssertionError(desc)
def ui():
    shell("uiautomator","dump","/sdcard/location-guard.xml")
    return ET.fromstring(adb("exec-out","cat","/sdcard/location-guard.xml"))
def nodes(label,cls=None):
    return [x for x in ui().iter("node") if x.get("text")==label or x.get("content-desc")==label if cls is None or x.get("class")==cls]
def bounds(x):
    a,b,c,d=map(int,re.findall(r"\d+",x.get("bounds")))
    return str((a+c)//2),str((b+d)//2)
def tap(label,cls=None):
    n=wait("UI control missing "+label,lambda:nodes(label,cls))
    shell("input","tap",*bounds(n[0]))
def label_contains(q):return any(q in x.get("text","") for x in ui().iter("node"))
def launch():
    shell("am","start","-W","-f","0x10008000","-n",pkg+"/.MainActivity")
    # First-run onboarding and optional What's New are real asynchronous
    # activities; do not assume the next button appears in the same frame.
    cutoff=time.monotonic()+70
    while time.monotonic()<cutoff:
        root=ui()
        if any(x.get("class")=="android.widget.EditText" and ("Search EdgeSwitch settings" in x.get("text","") or "Search EdgeSwitch settings" in x.get("content-desc","")) for x in root.iter("node")):return
        unchecked=[x for x in root.iter("node") if x.get("text")=="Skip all tutorials" and x.get("checked")=="false"]
        if unchecked:
            shell("input","tap",*bounds(unchecked[0]));time.sleep(.5);continue
        for label in ("Continue without sidebar","Skip setup for now","Done"):
            visible=[x for x in root.iter("node") if (x.get("text") or "").casefold()==label.casefold() or (x.get("content-desc") or "").casefold()==label.casefold()]
            if visible:
                shell("input","tap",*bounds(visible[0]));break
        time.sleep(.5)
    Path("diagnostics/gps-launch-failure.xml").write_text(ET.tostring(ui(),encoding="unicode"))
    raise AssertionError("EdgeSwitch settings")
def select_setting(label):
    # Use the real searchable settings result. Clicking a label's clickable
    # ancestor avoids touching a hidden title or the IME over that result.
    launch()
    def enter_query():
        for attempt in range(3):
            candidates=[x for x in ui().iter("node") if x.get("class")=="android.widget.EditText" and x.get("package")==pkg]
            assert candidates,"No real settings search field"
            q=candidates[0];shell("input","tap",*bounds(q))
            if q.get("text") not in ("","Search EdgeSwitch settings"):
                shell("input","keyevent","KEYCODE_MOVE_END");shell("input","keyevent",*(["KEYCODE_DEL"]*max(30,len(q.get("text",""))+2)))
            for ch in label:
                shell("input","text","%s" if ch==" " else ch)
                time.sleep(.12)
            if nodes(label,"android.widget.EditText"):
                wait("Real visible settings result "+label,lambda:nodes(label,"android.widget.TextView"),20);return
        raise AssertionError("Exact IME search query not entered: "+label)
    enter_query()
    def click_result():
        r=ui();parents={child:parent for parent in r.iter() for child in parent}
        candidates=[n for n in r.iter("node") if n.get("class")!="android.widget.EditText" and (n.get("text")==label or n.get("content-desc")==label)]
        for n in candidates:
            while n is not None and n.get("clickable")!="true":n=parents.get(n)
            if n is not None:
                shell("input","tap",*bounds(n));return True
        return False
    # IME may intercept the first tap on a result. Hide it while explicitly
    # confirming the query still exists, then click the actual result.
    shell("input","keyevent","KEYCODE_BACK")
    if not nodes(label,"android.widget.TextView"):
        enter_query()
        shell("input","keyevent","KEYCODE_BACK")
    if not click_result():tap(label,"android.widget.TextView")
    time.sleep(.8)
def stop_sidebar(running):
    # Native Settings search callback is a user action, not a shell stop.
    # Require visible exact result, handle keyboard, and verify actual service
    # state before moving on. On old releases row layout can intercept a
    # clickable-ancestor center tap; use its visible title or IME Search.
    label="Stop EdgeSwitch"
    for attempt in range(3):
        if not running():return
        launch()
        search=wait("Real settings search for Stop",lambda:nodes("Search EdgeSwitch settings","android.widget.EditText"))
        shell("input","tap",*bounds(search[0]));shell("input","text",label.replace(" ","%s"))
        matches=wait("Visible exact Stop sidebar action",lambda:nodes(label),20)
        if attempt==0:
            # Single-line search IME uses ACTION_SEARCH.
            shell("input","keyevent","KEYCODE_ENTER")
        else:
            shell("input","keyevent","KEYCODE_BACK")
            matches=wait("Visible Stop action after keyboard dismissal",lambda:nodes(label),10)
            shell("input","tap",*bounds(matches[0]))
        try:wait("Actual explicit Stop removed sidebar",lambda:not running(),8);return
        except AssertionError:
            Path("diagnostics/sidebar-stop-attempt-"+str(attempt)+".xml").write_text(ET.tostring(ui(),encoding="unicode"))
    raise AssertionError("Actual native Stop action not performed")
def settings(label="Keep GPS on"):
    select_setting(label)
    try:return wait("Actual guard switch "+label,lambda:nodes(label,"android.widget.Switch"),8)
    except AssertionError:
        # Fall back to the genuine visible settings group, not direct start
        # of a nonexported Activity. This verifies both supported UI routes.
        launch()
        for _ in range(16):
            n=nodes("Apps & links, collapsed")
            if n:shell("input","tap",*bounds(n[0]))
            candidate=nodes(label)
            if candidate:
                shell("input","tap",*bounds(candidate[0]))
                try:return wait("Actual guard switch by settings group",lambda:nodes(label,"android.widget.Switch"),7)
                except AssertionError:pass
            shell("input","swipe","500","1550","500","450","400")
        Path("diagnostics/guard-settings-failure.xml").write_text(ET.tostring(ui(),encoding="unicode"))
        raise AssertionError("Guard setting route did not open: "+label)
def toggle_value(label="Keep GPS on"):
    # Android 16 may show its own warning after external master-off.
    # Dismiss only affirmative Close, not Turn on location. Real guard
    # must still restore the setting independently.
    def target():
        root=ui()
        labels=[x.get("text") for x in root.iter("node")]
        if "no location access" in [x.casefold() for x in labels if x] and "turn on location" in [x.casefold() for x in labels if x]:
            close=[x for x in root.iter("node") if (x.get("text") or "").casefold()=="close" and x.get("class")=="android.widget.Button"]
            if close:shell("input","tap",*bounds(close[0]))
            return None
        return [x for x in root.iter("node") if x.get("text")==label and x.get("class")=="android.widget.Switch"]
    return wait("Guard switch "+label,target)[0].get("checked")=="true"
def toggle(desired,label="Keep GPS on"):
    if toggle_value(label)!=desired:tap(label,"android.widget.Switch")
    wait("Switch did not reflect selection "+label,lambda:toggle_value(label)==desired)
def native_state():
    # Android 11 implements the setter but not the later shell query.
    # Its authoritative user-scoped master Location setting is LOCATION_MODE.
    if shell("getprop","ro.build.version.sdk")=="30":
        mode=shell("settings","--user","0","get","secure","location_mode").strip()
        assert mode in ("0","1","2","3"),"Android native location state unavailable: "+mode
        return mode!="0"
    result=shell("cmd","location","is-location-enabled","--user","0").strip()
    assert result in ("true","false"),"Android native location state unavailable"
    return result=="true"
def set_user_restriction(key,on):
    # Android shell cannot impose user policy; use root only on the disposable
    # emulator to act as its administrator. Never grant app or engine root.
    assert shell("getprop","ro.kernel.qemu")=="1"
    previous_engine=shell("pidof","edgeswitch_engine_server",check=False)
    adb("root");adb("wait-for-device")
    try:
        wait("Disposable emulator root administrator",lambda:shell("id","-u",check=False)=="0",20)
        shell("pm","set-user-restriction","--user","0",key,"1" if on else "0")
        Path("diagnostics/admin-"+key+"-"+str(on)+".txt").write_text(shell("dumpsys","user",check=False))
    finally:
        adb("unroot");adb("wait-for-device")
        wait("Restore ordinary shell UID",lambda:shell("id","-u",check=False)=="2000",20)
    # Changing adbd's process UID restarts its process group. If that
    # synthetic administrator operation killed the pre-existing shell
    # server, reconnect the existing authorized built-in engine exactly
    # as for the real reboot fixture; do not grant app root or new consent.
    current_engine=shell("pidof","edgeswitch_engine_server",check=False)
    print("Synthetic admin setup "+key+"="+str(on)+" built-in server before="+repr(previous_engine)+" after="+repr(current_engine),flush=True)
    if previous_engine and not current_engine:
        apk=shell("pm","path",pkg).splitlines()[0].removeprefix("package:")
        abi=shell("getprop","ro.product.cpu.abi")
        shell(str(Path(apk).parent/"lib"/abi/"libporter.so"))
        wait("Previous authorized shell server restored after fixture adbd restart",lambda:shell("pidof","edgeswitch_engine_server",check=False),35)
        print("Reconnected prior authorized built-in server after emulator adbd restart.",flush=True)
def set_location(on):
    shell("cmd","location","set-location-enabled","true" if on else "false","--user","0")
def service_active():
    return pkg+"/.KeepLocationService" in shell("dumpsys","activity","services",pkg)
def no_location_access():
    # No app-level location permissions were granted; actual master Location control
    # uses only the built-in privileged command. Existing unrelated feature permissions
    # in the manifest do not constitute runtime readings.
    info=shell("dumpsys","package",pkg)
    assert not re.search(r"android.permission.ACCESS_(?:FINE|COARSE)_LOCATION: granted=true",info)
    # Check actual provider registrations, not historical unrelated package state.
    dump=shell("dumpsys","location")
    Path("diagnostics/location-provider-dump.txt").write_text(dump)
    for line in dump.splitlines():
        if pkg in line and re.search(r"(request=|LocationRequest\[|interval=)",line,re.I):
            raise AssertionError("Unexpected location request: "+line)
def stays_off(seconds=5):
    deadline=time.monotonic()+seconds
    while time.monotonic()<deadline:
        assert not native_state(),"Master Location incorrectly restored"
        time.sleep(.4)
def prepare():
    assert shell("getprop","ro.kernel.qemu")=="1"
    assert shell("id","-u")=="2000"
    Path("diagnostics").mkdir(exist_ok=True)
    shell("input","keyevent","KEYCODE_WAKEUP");shell("wm","dismiss-keyguard")
    shell("settings","put","system","screen_off_timeout","600000")
def denied():
    adb("install","--no-incremental","build/emulator-app.apk")
    settings()
    assert not toggle_value() and not service_active(),"Default-off behavior"
    set_location(False);toggle(True)
    wait("No built-in engine status",lambda:label_contains("Waiting for authorized built-in Shizuku"))
    assert service_active()
    stays_off()
    no_location_access()
    toggle(False)
    wait("Service stopped",lambda:not service_active())
    assert not native_state()
    print("PASS: default off, actual user settings toggle, denied built-in provider leaves Location off, no sensor reading, stopped service.",flush=True)
    # Separate default-off and denied-provider behavior for mobile data.
    settings("Keep mobile data on")
    assert not toggle_value("Keep mobile data on")
    shell("cmd","phone","data","disable")
    legacy=int(shell("getprop","ro.build.version.sdk"))<33
    if legacy:
        switch=nodes("Keep mobile data on","android.widget.Switch")[0]
        assert switch.get("enabled")=="false"
        wait("Legacy safety status",lambda:label_contains("cannot safely confirm current cellular registration"))
    else:
        toggle(True,"Keep mobile data on")
        wait("Mobile guard denied-provider status",lambda:label_contains("Waiting for authorized built-in Shizuku"))
    until=time.monotonic()+5
    while time.monotonic()<until:
        assert shell("settings","get","global","mobile_data").strip()=="0","Unapproved mobile data restoration"
        if legacy:assert not service_active(),"Unsupported data-only guard became resident"
        time.sleep(.4)
    if not legacy:toggle(False,"Keep mobile data on")
    wait("Mobile guard stopped",lambda:not service_active())
    print("PASS: mobile-data default-off and denied/unsupported provider caused no write.",flush=True)
    adb("uninstall",pkg)
def authorized():
    settings()
    assert not toggle_value()
    set_location(False);toggle(True)
    wait("Location restored after user enables guard",native_state,20)
    wait("Verified user-visible active status",lambda:label_contains("Active · Location on"))
    for attempt in range(6):
        set_location(False)
        wait("Location restored after external master change "+str(attempt),native_state,15)
    # Use the actual native Location page once, not just shell equivalence.
    shell("am","start","-W","-a","android.settings.LOCATION_SOURCE_SETTINGS")
    def native_switch():
        return [n for n in ui().iter("node") if n.get("class")=="android.widget.Switch" and n.get("checked")=="true" and "com.android.settings"==n.get("package")]
    n=wait("Android Location native switch",native_switch,25)
    shell("input","tap",*bounds(n[0]))
    # The toggle is restored quickly; native Location is authoritative.
    wait("Restored actual native Settings Location change",native_state,20)
    # Confirm non-polling service survives the app's ordinary sidebar lifetime
    # and screen-off while respecting Android power management.
    shell("input","keyevent","KEYCODE_SLEEP");set_location(False)
    wait("Location restored while screen off",native_state,25)
    shell("input","keyevent","KEYCODE_WAKEUP");shell("wm","dismiss-keyguard")
    settings();assert toggle_value()
    no_location_access()
    # Turn off immediately as another external setting change occurs; wait for
    # acknowledged stop, then make an independent off change and verify no late
    # privileged restoration from the previous in-flight command.
    x=bounds(nodes("Keep GPS on","android.widget.Switch")[0])
    set_location(False);shell("input","tap",*x)
    wait("User OFF confirmed",lambda:not toggle_value())
    wait("Guard service stopped after pending work",lambda:not service_active(),15)
    set_location(False);stays_off()
    print("PASS: authorized built-in restore, repeated real master changes, native settings, screen-off, acknowledged OFF and no late writes.",flush=True)
    # Enable for actual reboot lifecycle; preserve true opt-in, reboot, observe
    # its boot-started foreground service without launching the settings app.
    toggle(True);wait("Re-enabled guard",native_state,20)
    shell("input","keyevent","KEYCODE_HOME")
    adb("reboot")
    wait("Emulator boot",lambda:shell("getprop","sys.boot_completed",check=False,timeout=8)=="1",180)
    shell("input","keyevent","KEYCODE_WAKEUP");shell("wm","dismiss-keyguard")
    wait("Opt-in boot receiver restored foreground monitor",service_active,90)
    # ADB shell starter is only the test harness equivalent of explicitly
    # reauthorizing the existing built-in engine after boot; no new grant.
    set_location(False)
    if not shell("pidof","edgeswitch_engine_server",check=False):
        stays_off(4)
        apk=shell("pm","path",pkg).splitlines()[0].removeprefix("package:")
        abi=shell("getprop","ro.product.cpu.abi")
        starter=str(Path(apk).parent/"lib"/abi/"libporter.so")
        shell(starter)
    wait("Rebooted guard recovered when built-in authorized",native_state,90)
    settings();assert toggle_value()
    toggle(False);wait("Rebooted guard OFF service stopped",lambda:not service_active(),20)
    set_location(False);stays_off()
    print("PASS: real reboot retains explicit opt-in and restarts the event monitor; reconnect restores Location; disabling persists and stops service.",flush=True)
if __name__=="__main__":
    prepare()
    try:
        (denied if sys.argv[1]=="denied" else authorized)()
    finally:
        try:Path("diagnostics/location-guard-last.xml").write_text(ET.tostring(ui(),encoding="unicode"))
        except Exception:pass
        Path("diagnostics/location-guard-log.txt").write_text(shell("logcat","-d",check=False))
        Path("diagnostics/location-guard-service.txt").write_text(shell("dumpsys","activity","services",pkg,check=False))

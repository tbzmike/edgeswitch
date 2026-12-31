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
    for label in ("Skip all tutorials","Skip setup for now","Continue without sidebar","Done"):
        if nodes(label):
            tap(label)
            time.sleep(.3)
    wait("EdgeSwitch settings",lambda:label_contains("Search EdgeSwitch settings"))
def settings():
    launch()
    search=wait("Real settings search",lambda:nodes("Search EdgeSwitch settings","android.widget.EditText"))
    shell("input","tap",*bounds(search[0]))
    shell("input","text","Keep%sGPS%son")
    tap("Keep GPS on")
    wait("Actual GPS switch",lambda:nodes("Keep GPS on","android.widget.Switch"))
def toggle_value():return wait("GPS switch",lambda:nodes("Keep GPS on","android.widget.Switch"))[0].get("checked")=="true"
def toggle(desired):
    if toggle_value()!=desired:tap("Keep GPS on","android.widget.Switch")
    wait("Switch did not reflect selection",lambda:toggle_value()==desired)
def native_state():return shell("cmd","location","is-location-enabled","--user","0").strip()=="true"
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
    adb("uninstall",pkg)
def authorized():
    settings()
    assert not toggle_value()
    set_location(False);toggle(True)
    wait("Location restored after user enables guard",native_state,20)
    wait("Verified user-visible active status",lambda:label_contains("Active · Location on"))
    for attempt in range(3):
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
        Path("diagnostics/location-guard-log.txt").write_text(shell("logcat","-d",check=False))
        Path("diagnostics/location-guard-service.txt").write_text(shell("dumpsys","activity","services",pkg,check=False))

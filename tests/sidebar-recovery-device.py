#!/usr/bin/env python3
"""Verify actual Recents dismissal, OS-managed restart and deliberate stop on a disposable emulator."""
import importlib.util, re, time
from pathlib import Path
spec=importlib.util.spec_from_file_location("guard","tests/keep-location-device.py")
g=importlib.util.module_from_spec(spec);spec.loader.exec_module(g);g.prepare()
pkg=g.pkg
def service():
    s=g.shell("dumpsys","activity","services",pkg)
    return len(set(re.findall(r"ServiceRecord\{([a-f0-9]+)[^\n]*"+re.escape(pkg)+r"/\.SidebarService",s)))==1 and re.search(r"isForeground=true|foregroundId=10",s)
def pid():return g.shell("pidof",pkg,check=False).strip()
def gone(seconds=12):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        assert not service(),"Deliberately stopped sidebar unexpectedly resumed";time.sleep(.8)
def main_task():
    lines=g.shell("dumpsys","activity","recents").splitlines()
    return [l for l in lines if re.search(r"Recent #\d+:.*(?:A=\S*"+re.escape(pkg)+r"|"+re.escape(pkg)+r")",l)]
def launcher():
    g.shell("am","start","-W","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-n",pkg+"/.MainActivity")
try:
    g.adb("install","--no-incremental","build/emulator-app.apk",timeout=180)
    g.launch();g.shell("appops","set",pkg,"SYSTEM_ALERT_WINDOW","allow")
    g.shell("am","start","-W","-a",pkg+".action.START_SIDEBAR","-n",pkg+"/.StartSidebarActivity")
    g.wait("Actual persistent sidebar",service,40)
    g.launch()
    g.wait("Settings MainActivity in recent tasks",main_task,20)
    size=g.shell("wm","size");w,h=map(int,re.findall(r"(\d+)x(\d+)",size)[-1])
    g.shell("input","keyevent","KEYCODE_APP_SWITCH");time.sleep(2)
    g.shell("input","swipe",str(w//2),str(h//2),str(w//2),str(h//9),"350")
    g.wait("Actual launcher Recents swipe dismissed EdgeSwitch activity task",lambda:not main_task(),25)
    assert service(),"Recents dismissal killed rather than preserved foreground sidebar"
    print("PASS: actual Android Recents dismissal removed task but preserved one foreground sidebar",flush=True)
    # Root is only the disposable test harness to produce a real SIGKILL,
    # never an app permission or a production requirement.
    original=pid();assert original.isdigit()
    g.adb("root");g.adb("wait-for-device")
    assert g.shell("id","-u")=="0"
    g.shell("kill","-9",original)
    g.wait("Android sticky restart with new process and one foreground sidebar",lambda:pid() and pid()!=original and service(),65)
    print("PASS: actual non-HONOR sigkill recovered sidebar through OS sticky restart; no app root or watchdog granted",flush=True)
    g.adb("unroot");g.adb("wait-for-device")
    g.shell("am","force-stop",pkg);gone()
    assert not pid(),"Android force-stop did not stop app process"
    launcher()
    g.wait("Explicit normal launcher reopen restores prior enabled sidebar",service,45)
    print("PASS: actual Android force stop respected until explicit launcher reopening",flush=True)
    g.select_setting("Stop EdgeSwitch");g.wait("Explicit Stop removes sidebar",lambda:not service(),20);gone()
    launcher();gone(8)
    print("PASS: explicit EdgeSwitch Stop persists across normal reopen",flush=True)
    g.shell("am","start","-W","-a",pkg+".action.START_SIDEBAR","-n",pkg+"/.StartSidebarActivity")
    g.wait("Sidebar started again explicitly",service,35)
    label="Recover sidebar after unexpected close"
    g.select_setting(label)
    g.wait("Actual sidebar recovery setting",lambda:g.nodes(label,"android.widget.Switch"),25)
    g.toggle(False,label)
    original=pid();assert original.isdigit()
    g.adb("root");g.adb("wait-for-device");assert g.shell("id","-u")=="0"
    g.shell("kill","-9",original);gone(15)
    g.adb("unroot");g.adb("wait-for-device")
    launcher();gone(8)
    print("PASS: opt-out prevents system restart and explicit reopen auto-start",flush=True)
finally:
    Path("diagnostics/sidebar-recovery-tasks.txt").write_text(g.shell("dumpsys","activity","recents",check=False))
    Path("diagnostics/sidebar-recovery-services.txt").write_text(g.shell("dumpsys","activity","services",pkg,check=False))
    Path("diagnostics/sidebar-recovery-log.txt").write_text(g.shell("logcat","-d",check=False))

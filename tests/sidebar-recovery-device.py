#!/usr/bin/env python3
"""Verify actual Recents dismissal, OS-managed restart and deliberate stop on a disposable emulator."""
import importlib.util, re, time, sys, subprocess
from pathlib import Path
spec=importlib.util.spec_from_file_location("guard","tests/keep-location-device.py")
g=importlib.util.module_from_spec(spec);spec.loader.exec_module(g);g.prepare()
pkg=g.pkg
mode=sys.argv[1] if len(sys.argv)>1 else "all"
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
    if mode in ("all","recents"):
        g.launch()
        g.wait("Settings MainActivity in recent tasks",main_task,20)
        size=g.shell("wm","size");w,h=map(int,re.findall(r"(\d+)x(\d+)",size)[-1])
        g.shell("input","keyevent","KEYCODE_APP_SWITCH");time.sleep(2)
        def card():
            tree=g.ui();Path("diagnostics/sidebar-overview.xml").write_text(g.ET.tostring(tree,encoding="unicode"))
            choices=[]
            for n in tree.iter("node"):
                if not n.get("package","").startswith("com.google.android.apps.nexuslauncher"):continue
                desc=(n.get("content-desc") or "")+" "+(n.get("text") or "")
                resource=n.get("resource-id","")
                if "EdgeSwitch" not in desc and not ("task_view" in resource or "snapshot" in resource):continue
                box=list(map(int,re.findall(r"\d+",n.get("bounds",""))))
                if len(box)==4 and box[2]-box[0]>w*.25 and box[3]-box[1]>h*.25:choices.append((box,n))
            return max(choices,key=lambda v:(v[0][2]-v[0][0])*(v[0][3]-v[0][1]))[0] if choices else None
        box=card()
        if box:
            x=(box[0]+box[2])//2;y=(box[1]+box[3])//2
            g.shell("input","swipe",str(x),str(y),str(x),"50","150")
            time.sleep(2)
        if main_task():
            # Actual Android Recents Clear all is a supported user action; the
            # disposable emulator has only our synthetic task, no user data.
            for _ in range(4):
                tree=g.ui();Path("diagnostics/sidebar-overview.xml").write_text(g.ET.tostring(tree,encoding="unicode"))
                clear=[n for n in tree.iter("node") if (n.get("text") or n.get("content-desc") or "").casefold()=="clear all"]
                if clear:
                    g.shell("input","tap",*g.bounds(clear[0]));break
                # Scroll the real horizontal task carousel to its Clear all end.
                g.shell("input","swipe",str(w//4),str(h//2),str(w*7//8),str(h//2),"220")
                time.sleep(.7)
        subprocess.run(["adb","-s","emulator-5554","exec-out","screencap","-p"],stdout=open("diagnostics/sidebar-overview-last.png","wb"),check=False)
        g.wait("Actual Android Recents action removed the EdgeSwitch activity task",lambda:not main_task(),25)
        assert service(),"Recents dismissal killed rather than preserved foreground sidebar"
        print("PASS: actual Android Recents dismissal removed task but preserved one foreground sidebar",flush=True)
        if mode=="recents":sys.exit(0)
    # Root is only the disposable test harness to produce a real SIGKILL,
    # never an app permission or a production requirement.
    g.shell("input","keyevent","KEYCODE_HOME")
    time.sleep(.5)
    def settings_resumed():
        state=g.shell("dumpsys","activity","activities")
        return any(pkg in l for l in state.splitlines() if "topResumedActivity" in l or "mResumedActivity" in l)
    g.wait("Settings not foreground before unexpected termination",lambda:not settings_resumed(),15)
    original=pid();assert original.isdigit()
    g.adb("root");g.adb("wait-for-device")
    assert g.shell("id","-u")=="0"
    g.shell("kill","-9",original)
    g.wait("Android sticky restart with new process and one foreground sidebar",lambda:pid() and pid()!=original and service(),65)
    assert not settings_resumed(),"Recovery unexpectedly opened EdgeSwitch Settings"
    print("PASS: actual non-HONOR sigkill recovered sidebar through OS sticky restart; no app root or watchdog granted",flush=True)
    g.adb("unroot");g.adb("wait-for-device")
    g.shell("am","force-stop",pkg);gone()
    assert not pid(),"Android force-stop did not stop app process"
    launcher()
    g.wait("Explicit normal launcher reopen restores prior enabled sidebar",service,45)
    print("PASS: actual Android force stop respected until explicit launcher reopening",flush=True)
    g.stop_sidebar(service);g.wait("Explicit Stop removes sidebar",lambda:not service(),20);gone()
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

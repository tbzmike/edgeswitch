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
    if mode=="watchdog":
        subprocess.run(["python3","embedded-engine/smoke.py","build/emulator-app.apk","unused","unused","--own-only","--release"],check=True,timeout=230)
    else:g.adb("install","--no-incremental","build/emulator-app.apk",timeout=180)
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
    # The emulator's su binary permits an isolated shell harness to signal
    # a process. Do not restart adbd: that destroys an authorized shell engine.
    assert g.shell("su","0","id","-u")=="0"
    def settings_resumed():
        state=g.shell("dumpsys","activity","activities")
        return any(pkg in l for l in state.splitlines() if "topResumedActivity" in l or "mResumedActivity" in l)
    def search_enter(label):
        g.launch();n=g.wait("Actual settings search",lambda:g.nodes("Search EdgeSwitch settings","android.widget.EditText"))
        g.shell("input","tap",*g.bounds(n[0]));g.shell("input","text",label.replace(" ","%s"))
        g.wait("Actual search result",lambda:g.nodes(label));g.shell("input","keyevent","KEYCODE_ENTER")
    def dialog_button(label):
        return [n for n in g.ui().iter("node") if n.get("class")=="android.widget.Button"
                and (n.get("text") or "").casefold()==label.casefold()]
    if mode=="watchdog":
        search_enter("Shizuku watchdog")
        g.wait("Actual watchdog options",lambda:dialog_button("Turn on") or dialog_button("Turn off"),20)
        n=dialog_button("Turn on")
        if n:g.shell("input","tap",*g.bounds(n[0]))
        g.wait("Watchdog user authorization enabled",lambda:dialog_button("Turn off"),20)
        # Wait for real shell service arm log, not just a saved preference.
        g.wait("Authorized watchdog armed",lambda:"Armed" in g.shell("logcat","-d","-s","EdgeHonorWatchdog:I","*:S"),45)
        n=dialog_button("Close")
        if n:g.shell("input","tap",*g.bounds(n[0]))
        print("PASS: actual prior authorized built-in shell watchdog armed from visible settings.",flush=True)
    g.shell("input","keyevent","KEYCODE_HOME");time.sleep(.5)
    g.wait("Settings not foreground before unexpected termination",lambda:not settings_resumed(),15)
    original=pid();assert original.isdigit()
    g.shell("logcat","-c")
    g.shell("su","0","kill","-9",original)
    g.wait("Original process actually terminated",lambda:pid()!=original,35)
    def deferred():
        return "Android deferred sidebar foreground recovery; previous user intent retained" in g.shell("logcat","-d","-s","EdgeHonorWatchdog:I","*:S")
    def restarted():return pid() and pid()!=original and service()
    g.wait("Android resumed sidebar or explicitly denied foreground restoration",lambda:restarted() or deferred(),80)
    if deferred() and not restarted():
        # A prior opted-on shell watchdog gets its single existing 12s attempt.
        # No workaround is attempted if OS refuses that token.
        if mode=="watchdog":
            limit=time.monotonic()+40
            while time.monotonic()<limit and not restarted():time.sleep(.8)
        if not restarted():
            assert not settings_resumed(),"Unexpected Settings UI"
            print("PASS: Android foreground restriction explicitly retained prior intent; no forced restart.",flush=True)
            launcher();g.wait("Explicit launcher resumes previously enabled sidebar after Android denial",service,45)
            print("PASS: actual launcher resume after OS denied background foreground promotion.",flush=True)
        else:print("PASS: authorized one-shot watchdog recovered sidebar after system deferral.",flush=True)
    else:
        assert not settings_resumed(),"Recovery unexpectedly opened EdgeSwitch Settings"
        print("PASS: actual non-HONOR SIGKILL recovered sidebar through OS sticky restart.",flush=True)
    g.shell("am","force-stop",pkg);gone(16)
    assert not pid(),"Android force-stop did not stop app process"
    launcher();g.wait("Explicit normal launcher reopen restores prior enabled sidebar",service,45)
    print("PASS: actual Android force stop respected until explicit launcher reopening",flush=True)
    g.stop_sidebar(service);g.wait("Explicit Stop removes sidebar",lambda:not service(),20);gone()
    launcher();gone(8)
    print("PASS: explicit EdgeSwitch Stop persists across normal reopen",flush=True)
    if mode=="watchdog":sys.exit(0)
    g.shell("am","start","-W","-a",pkg+".action.START_SIDEBAR","-n",pkg+"/.StartSidebarActivity")
    g.wait("Sidebar started again explicitly",service,35)
    label="Recover sidebar after unexpected close"
    search_enter(label)
    try:g.wait("Actual sidebar recovery setting",lambda:g.nodes(label,"android.widget.Switch"),10)
    except AssertionError:
        g.launch()
        for _ in range(25):
            n=g.nodes("Sidebar, collapsed")
            if n:g.shell("input","tap",*g.bounds(n[0]))
            if g.nodes(label,"android.widget.Switch"):break
            g.shell("input","swipe","500","1500","500","500","450")
        g.wait("Actual recovery switch in Sidebar settings group",lambda:g.nodes(label,"android.widget.Switch"),10)
    g.toggle(False,label)
    original=pid();assert original.isdigit()
    g.shell("su","0","kill","-9",original)
    gone(15)
    launcher();gone(8)
    print("PASS: opt-out prevents system restart and explicit reopen auto-start",flush=True)
finally:
    try:Path("diagnostics/sidebar-recovery-final.xml").write_text(g.ET.tostring(g.ui(),encoding="unicode"))
    except Exception:pass
    Path("diagnostics/sidebar-recovery-tasks.txt").write_text(g.shell("dumpsys","activity","recents",check=False))
    Path("diagnostics/sidebar-recovery-services.txt").write_text(g.shell("dumpsys","activity","services",pkg,check=False))
    Path("diagnostics/sidebar-recovery-log.txt").write_text(g.shell("logcat","-d",check=False))

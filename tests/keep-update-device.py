#!/usr/bin/env python3
"""Actual in-place previous source build → candidate update, disposable emulator."""
import importlib.util, re, sys,time
from pathlib import Path
spec=importlib.util.spec_from_file_location("location_guard","tests/keep-location-device.py")
g=importlib.util.module_from_spec(spec);spec.loader.exec_module(g)
g.prepare()
pkg=g.pkg
mode=sys.argv[1]
def running():
    state=g.shell("dumpsys","activity","services",pkg)
    return pkg+"/.SidebarService" in state and ("isForeground=true" in state or "foregroundId=10" in state)
def top():
    state=g.shell("dumpsys","activity","activities")
    return "\n".join(line for line in state.splitlines() if re.search(r"(topResumedActivity|mResumedActivity|ResumedActivity)\s*[=:]",line))
def check_background():
    assert pkg not in top(),"Update unexpectedly opened an EdgeSwitch Activity: "+top()
try:
    # Exact previous .120 and .121 production payloads are signed with the
    # same disposable fixture key, not an actual user's key.
    if mode=="engine":
        g.sp.run(["python3","embedded-engine/smoke.py","build/emulator-perf-baseline.apk","unused","unused","--own-only","--release"],check=True,timeout=200)
        assert g.shell("pidof","edgeswitch_engine_server")
    else:g.adb("install","--no-incremental","build/emulator-perf-baseline.apk",timeout=150)
    assert "versionName=1.0.120" in g.shell("dumpsys","package",pkg)
    g.launch()
    g.shell("appops","set",pkg,"SYSTEM_ALERT_WINDOW","allow")
    g.shell("am","start","-W","-a",pkg+".action.START_SIDEBAR","-n",pkg+"/.StartSidebarActivity")
    g.wait("Previous actual persistent sidebar",running,35)
    if mode=="off":
        g.stop_sidebar(running)
        g.wait("Actual user Stop removed previous sidebar",lambda:not running(),25)
    elif mode=="force-stop":
        g.shell("am","force-stop",pkg)
        g.wait("Android Force stop removed previous sidebar",lambda:not running(),25)
    g.shell("input","keyevent","KEYCODE_HOME")
    g.wait("Original launcher remains visible",lambda:pkg not in top(),15)
    g.adb("install","--no-incremental","-r","build/emulator-app.apk",timeout=150)
    version=g.shell("dumpsys","package",pkg)
    assert "versionName=1.0.121" in version
    if mode in ("on","engine"):
        g.wait("Prior enabled sidebar resumes after real signed-compatible update",running,40)
        g.wait("Restored sidebar without Settings activity",lambda:pkg not in top(),15)
        state=g.shell("dumpsys","activity","services",pkg)
        assert len(re.findall(r"ServiceRecord[^\n]*"+re.escape(pkg)+r"/\.SidebarService",state))==1
        check_background()
        print("PASS: .120→.121 actual package update restores previously enabled persistent sidebar, no Settings UI, one service.",flush=True)
        if mode=="engine":
            # Only after background resume has been proved, reopen settings to
            # exercise the already authorized server through a real guard.
            g.settings("Keep GPS on");g.set_location(False);g.toggle(True)
            g.wait("Existing authorized built-in engine usable after APK update",g.native_state,70)
            g.toggle(False)
            print("PASS: pre-existing built-in engine retained authorization and performed actual Location restore after package update.",flush=True)
    else:
        end=time.monotonic()+12
        while time.monotonic()<end:
            assert not running(),"Previously deliberately stopped sidebar started after update"
            check_background();time.sleep(.5)
        print("PASS: .120→.121 actual package update respects "+mode+" sidebar. No UI auto-open.",flush=True)
finally:
    Path("diagnostics/post-update-tasks.txt").write_text(g.shell("dumpsys","activity","activities",check=False))
    Path("diagnostics/post-update-services.txt").write_text(g.shell("dumpsys","activity","services",pkg,check=False))
    Path("diagnostics/post-update-log.txt").write_text(g.shell("logcat","-d",check=False))

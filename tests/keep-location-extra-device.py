#!/usr/bin/env python3
import importlib.util, re, time, sys
from pathlib import Path
spec=importlib.util.spec_from_file_location("location_guard","tests/keep-location-device.py")
g=importlib.util.module_from_spec(spec);spec.loader.exec_module(g)
g.prepare()
pkg=g.pkg
mode=sys.argv[1] if len(sys.argv)>1 else "all"
policy=False
try:
    g.settings();assert not g.toggle_value()
    g.set_location(False)
    if mode in ("admin","all"):
        # Actual Android restriction established before opt-in, never bypassed.
        policy=True
        g.set_user_restriction("no_config_location",True)
        g.toggle(True)
        g.wait("Actual administrator policy refusal",lambda:g.label_contains("Android administrator restrictions"))
        g.stays_off()
        g.toggle(False);g.wait("Stopped after admin denial",lambda:not g.service_active())
        g.set_user_restriction("no_config_location",False);policy=False
        g.toggle(True);g.wait("After explicit opt-in and cleared admin policy",g.native_state,40)
        g.wait("Native verified active status",lambda:g.label_contains("Active · Location on"))
        print("PASS: Android administrator restriction prevented GPS restoration; explicit opt-in after clearing policy resumes.",flush=True)
        if mode=="admin":
            g.toggle(False);g.wait("Guard off",lambda:not g.service_active())
            sys.exit(0)
    else:
        g.toggle(True);g.wait("Native active guard before notification tests",g.native_state,40)
        g.wait("Native verified active status",lambda:g.label_contains("Active · Location on"))
    # Idle guard is a service in the existing app process, not an independent
    # process or location-sensor user.
    pid=g.shell("pidof",pkg)
    assert pid
    service=g.shell("dumpsys","activity","services",pkg)
    Path("diagnostics/location-guard-active.txt").write_text(service)
    assert pkg+"/.KeepLocationService" in service
    assert ":location" not in service
    time.sleep(6)
    g.no_location_access()
    threads=g.shell("ps","-T","-p",pid)
    Path("diagnostics/location-guard-idle-threads.txt").write_text(threads)
    assert "EdgeSwitch Loca" not in threads, "Restore worker remained resident when Location already on"
    # Android Force stop is intentional. The existing user opt-in remains,
    # but neither guard nor boot/update receiver may revive a stopped package
    # until Android allows a real user launch.
    g.shell("am","force-stop",pkg)
    g.wait("Force-stop removed foreground monitor",lambda:not g.service_active())
    g.set_location(False);g.stays_off()
    g.settings();assert g.toggle_value()
    g.wait("Explicit user relaunch restored configured monitor",g.native_state,25)
    print("PASS: Android Force stop is respected; deliberate user relaunch resumes the existing opt-in.",flush=True)
    # Grant notification permission only in this disposable synthetic fixture,
    # so the user-visible notification action can be tested.
    g.shell("pm","grant",pkg,"android.permission.POST_NOTIFICATIONS")
    # Ensure refreshed notification after explicit stop/enable cycle.
    g.toggle(False);g.wait("Stop before notification test",lambda:not g.service_active())
    g.toggle(True);g.wait("Guard restarted",g.service_active)
    g.shell("cmd","statusbar","expand-notifications")
    def notification_action():
        return g.nodes("Turn off")
    try: nodes=g.wait("Visible notification action",notification_action,10)
    except AssertionError:
        # Expand the app's notification if Android collapsed the actions.
        guard=g.wait("Visible guard notification",lambda:g.nodes("Keep GPS on"),15)[0]
        x,y=map(int,g.bounds(guard))
        g.shell("input","swipe",str(x),str(y),str(x),str(y+300),"400")
        nodes=g.wait("Expanded notification action",notification_action,15)
    g.shell("input","tap",*g.bounds(nodes[0]))
    g.wait("Notification stop shuts down guard",lambda:not g.service_active(),20)
    g.set_location(False);g.stays_off()
    g.shell("cmd","statusbar","collapse")
    g.settings();assert not g.toggle_value(),"Notification stop did not persist disabled preference"
    print("PASS: same-process idle monitor had no restore thread/location request, notification Turn off persisted OFF and stopped.",flush=True)
finally:
    if policy:g.set_user_restriction("no_config_location",False)
    try:Path("diagnostics/location-guard-extra-last.xml").write_text(g.ET.tostring(g.ui(),encoding="unicode"))
    except Exception:pass
    Path("diagnostics/location-guard-extra-log.txt").write_text(g.shell("logcat","-d",check=False))

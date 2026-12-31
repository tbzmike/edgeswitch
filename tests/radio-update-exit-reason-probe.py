#!/usr/bin/env python3
import importlib.util,time,subprocess as sp
from pathlib import Path
spec=importlib.util.spec_from_file_location("guard","tests/keep-location-device.py")
g=importlib.util.module_from_spec(spec);spec.loader.exec_module(g);g.prepare()
pkg=g.pkg
def exit_history(label):
 raw=g.shell("dumpsys","activity","exit-info",pkg,check=False)
 Path("diagnostics/exit-"+label+".txt").write_text(raw)
 # Print only the exact app's exit metadata, not other processes or logs.
 for line in raw.splitlines():
  if "reason=" in line or "subreason=" in line or "description=" in line:
   print(label+" "+line.strip(),flush=True)
def same_package_update():g.adb("install","--no-incremental","-r","build/emulator-app.apk",timeout=150)
try:
 sp.run(["python3","embedded-engine/smoke.py","build/emulator-app.apk","unused","unused","--own-only","--release"],check=True,timeout=250)
 g.settings();g.set_location(False);g.toggle(True);g.wait("Actual active guard",g.native_state,30)
 g.shell("input","keyevent","KEYCODE_HOME")
 same_package_update()
 time.sleep(18);exit_history("update-running")
 print("Same-version replacement auto-resumed guard: "+str(g.service_active()),flush=True)
 # Deliberate user reopen is allowed; preserve previous opted intent.
 g.settings();assert g.toggle_value()
 g.wait("Explicit reopening starts opted guard",g.service_active,40)
 g.shell("input","keyevent","KEYCODE_HOME")
 g.shell("am","force-stop",pkg)
 time.sleep(4);exit_history("deliberate-force-stop")
 assert not g.service_active()
 same_package_update()
 time.sleep(18);exit_history("update-after-force-stop")
 assert not g.service_active(),"Actual force-stop intent must not be overridden by package update"
 g.set_location(False);g.stays_off()
 print("PASS: true force stop remained stopped through package replacement; exit metadata captured.",flush=True)
finally:
 Path("diagnostics/radio-update-exit-log.txt").write_text(g.shell("logcat","-d",check=False))

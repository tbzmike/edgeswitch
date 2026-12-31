#!/usr/bin/env python3
"""Actual UI and no-polling legacy mobile-data guard refusal in disposable emulator."""
import importlib.util,sys,time
from pathlib import Path
spec=importlib.util.spec_from_file_location("guard","tests/keep-location-device.py")
g=importlib.util.module_from_spec(spec);spec.loader.exec_module(g);g.prepare()
pkg=g.pkg
def mobile():
 sub=int(g.shell("settings","get","global","multi_sim_data_call"));assert sub>=0
 v=g.shell("settings","get","global","mobile_data"+str(sub))
 if v not in ("0","1"):v=g.shell("settings","get","global","mobile_data")
 assert v in ("0","1")
 return v=="1"
try:
 assert int(g.shell("getprop","ro.build.version.sdk")) in (30,31,32)
 nodes=g.settings("Keep mobile data on")
 switch=nodes[0]
 assert switch.get("class")=="android.widget.Switch" and switch.get("enabled")=="false" and switch.get("checked")=="false",switch.attrib
 g.wait("Actual unsupported safe status",lambda:g.label_contains("cannot safely confirm current cellular registration"),20)
 g.shell("cmd","phone","data","disable")
 g.wait("Actual external mobile switch OFF",lambda:not mobile(),20)
 g.shell("input","tap",*g.bounds(switch))
 until=time.monotonic()+12
 while time.monotonic()<until:
  assert not mobile(),"Unsupported guard wrote Android mobile data"
  assert not g.service_active(),"Unsupported data-only guard unnecessarily active"
  time.sleep(.4)
 assert not g.toggle_value("Keep mobile data on")
 g.no_location_access()
 print("PASS: actual legacy user UI disables only unsafe mobile-data restore; no foreground service, no radio write, no location access.",flush=True)
finally:
 Path("diagnostics/legacy-data-ui.log").write_text(g.shell("logcat","-d",check=False))
 Path("diagnostics/legacy-data-ui.xml").write_text(g.ET.tostring(g.ui(),encoding="unicode"))

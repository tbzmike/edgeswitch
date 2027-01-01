#!/usr/bin/env python3
"""Cold manager recreation, exact existing authorized engine; disposable emulator."""
import importlib.util,re,time,subprocess as sp,sys
from pathlib import Path
spec=importlib.util.spec_from_file_location("guard","tests/keep-location-device.py")
g=importlib.util.module_from_spec(spec);spec.loader.exec_module(g);g.prepare()
pkg=g.pkg;mode=sys.argv[1] if len(sys.argv)>1 else "cold";label="Keep mobile data on"
def pid(name):return g.shell("pidof",name,check=False).strip()
def data_state():
 sub=int(g.shell("settings","get","global","multi_sim_data_call"))
 assert sub>=0
 p=g.shell("settings","get","global","mobile_data"+str(sub))
 v=p if p in ("0","1") else g.shell("settings","get","global","mobile_data")
 assert v in ("0","1")
 return v=="1"
def set_data(on):g.shell("cmd","phone","data","enable" if on else "disable")
def stays_off(seconds=8):
 end=time.monotonic()+seconds
 while time.monotonic()<end:
  assert not data_state(),"Unauthorized mobile-data restoration"
  time.sleep(.25)
def exact_dialog(label):
 return [n for n in g.ui().iter("node") if n.get("class")=="android.widget.Button" and (n.get("text") or "").casefold()==label.casefold()]
def cold_manager(previous_manager):
 main=pid(pkg);engine=pid("edgeswitch_engine_server");manager=pid(pkg+":engine")
 assert main.isdigit() and engine.isdigit() and previous_manager.isdigit()
 if not manager:
  print("Prior live manager process already removed by Android; cold state independently confirmed.",flush=True)
  return main,engine
 assert manager.isdigit()
 # A disposable emulator's su signals only the manager test process, does
 # not grant root to either EdgeSwitch or its already-authorized shell engine.
 assert g.shell("su","0","id","-u")=="0"
 g.shell("su","0","kill","-9",manager)
 g.wait("Actual previous isolated manager process terminated",lambda:pid(pkg+":engine")!=manager,20)
 assert pid(pkg)==main and pid("edgeswitch_engine_server")==engine,"Test unexpectedly killed main/authorized shell server"
 assert not pid(pkg+":engine"),"Manager already auto-restarted before the intended cold test"
 print("Cold manager PID terminated while exact app and authorized shell engine survive.",flush=True)
 return main,engine
try:
 sp.run(["python3","embedded-engine/smoke.py","build/emulator-app.apk","unused","unused","--own-only","--release"],check=True,timeout=250)
 previous_manager=pid(pkg+":engine");assert previous_manager.isdigit()
 g.settings(label);assert not g.toggle_value(label)
 original={k:g.shell("settings","get","global",k) for k in ("data_roaming","wifi_on","airplane_mode_on","multi_sim_data_call")}
 set_data(False);g.wait("Actual external data OFF",lambda:not data_state(),15)
 main,engine=cold_manager(previous_manager)
 g.toggle(True,label)
 g.wait("Actual data restored after manager process died without losing authorization",data_state,80)
 g.wait("Actual visible guard active after cold manager",lambda:g.label_contains("Active · mobile data switch on"),35)
 assert pid(pkg)==main and pid("edgeswitch_engine_server")==engine
 assert pid(pkg+":engine").isdigit(),"Manager process did not recreate"
 for k,v in original.items():assert g.shell("settings","get","global",k)==v,"Unrelated setting changed: "+k
 print("PASS: genuine user-authorized data restore with cold :engine, original main/shell PIDs retained.",flush=True)
 # Verify subsequent actual launch is healthy while manager remains warm.
 set_data(False);g.wait("Warm repeated data restoration",data_state,65)
 if mode=="force":
  g.shell("input","keyevent","KEYCODE_HOME");g.shell("am","force-stop",pkg)
  g.wait("Actual deliberate app force-stop removed monitor",lambda:not g.service_active(),25)
  set_data(False);stays_off(15)
  assert not pid(pkg) and not pid(pkg+":engine"),"App force-stop unexpectedly revoked by binder prep"
  print("PASS: true Android Force stop left both app and manager process stopped, no native radio write.",flush=True)
 elif mode=="disable":
  disable_label="Disable built-in engine"
  g.select_setting(disable_label)
  n=None
  for attempt in range(4):
   n=exact_dialog("Disable")
   if n:break
   # Exact result label, not the equally-named EditText query box.
   # On Android 16 the first automated search gesture focused the query;
   # dismiss IME and require a visible true TextView result before clicking.
   g.shell("input","keyevent","KEYCODE_BACK")
   matches=g.nodes(disable_label,"android.widget.TextView")
   if not matches:
    g.select_setting(disable_label)
    matches=g.wait("Actual visible disable engine search result",lambda:g.nodes(disable_label,"android.widget.TextView"),12)
   g.shell("input","tap",*g.bounds(matches[0]))
   try:n=g.wait("Visible user disable-engine confirmation",lambda:exact_dialog("Disable"),8);break
   except AssertionError:pass
  assert n,"Actual disable-engine confirmation not visible"
  g.shell("input","tap",*g.bounds(n[0]))
  g.wait("Actual shell engine stopped after explicit engine disable",lambda:not pid("edgeswitch_engine_server"),45)
  print("PASS: explicit user confirmation stopped exact authorized shell engine.",flush=True)
  g.settings(label);assert g.toggle_value(label)
  set_data(False);stays_off(15)
  g.wait("Guard reports lack of previously authorized built-in engine",lambda:g.label_contains("Waiting for authorized built-in Shizuku"),30)
  g.toggle(False,label);g.wait("Guard off after explicit consent withdrawal",lambda:not g.service_active(),25)
  print("PASS: explicit built-in engine disable withdrew authority, no provider relaunch or radio write.",flush=True)
 else:
  g.toggle(False,label);g.wait("Explicit guard off",lambda:not g.service_active(),25)
  set_data(False);stays_off()
  print("PASS: no late restore after opt-out in cold-manager test.",flush=True)
finally:
 Path("diagnostics/radio-cold-manager-log.txt").write_text(g.shell("logcat","-d",check=False))
 try:Path("diagnostics/radio-cold-manager-final.xml").write_text(g.ET.tostring(g.ui(),encoding="unicode"))
 except Exception:pass

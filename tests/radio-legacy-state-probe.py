#!/usr/bin/env python3
import subprocess as s,re,time,json
def adb(*args):return s.check_output(["adb","-s","emulator-5554",*args],text=True,stderr=s.STDOUT).strip()
def shell(*args):return adb("shell",*args)
def states():
 text=shell("dumpsys","telephony.registry")
 m=re.search(r"^\s*mServiceState=\{mVoiceRegState=(\d+)\([^)]*\), mDataRegState=(\d+)\(",text,re.M)
 if not m:raise RuntimeError("Native registration state unavailable")
 return [int(x) for x in m.groups()]
def wait(desc,check):
 t=time.monotonic()+45
 while time.monotonic()<t:
  if check():return
  time.sleep(.4)
 raise AssertionError(desc)
sub=int(shell("settings","get","global","multi_sim_data_call"))
assert sub>=0
adb("push","build/legacy-radio-state.jar","/data/local/tmp/legacy-radio-state.jar")
def probe(label):
 lines=shell("CLASSPATH=/data/local/tmp/legacy-radio-state.jar","app_process","/system/bin","LegacyRadioStateProbe",str(sub))
 print(json.dumps({"label":label,"registration":states(),"roaming":shell("getprop","gsm.operator.isroaming"),"network_types":lines}),flush=True)
 return lines
try:
 adb("emu","gsm","voice","home");adb("emu","gsm","data","home")
 wait("Actual home registration",lambda:states()==[0,0])
 shell("svc","data","disable")
 probe("home-with-user-data-off")
 adb("emu","gsm","voice","unregistered");adb("emu","gsm","data","unregistered")
 wait("Actual unregistered radio",lambda:states()==[1,1])
 probe("actual-unregistered-with-user-data-off")
 adb("emu","gsm","voice","roaming");adb("emu","gsm","data","roaming")
 wait("Actual roaming registration",lambda:states()==[0,0] and "true" in shell("getprop","gsm.operator.isroaming"))
 probe("actual-roaming-with-user-data-off")
finally:
 adb("emu","gsm","voice","home");adb("emu","gsm","data","home")

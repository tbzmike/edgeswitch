#!/usr/bin/env python3
# Actual native synthetic-source result verification after Instrumentation exits.
import os, subprocess, sys, time, re, xml.etree.ElementTree as ET, io
from pathlib import Path
from PIL import Image
ADB=os.getenv("ADB","adb")
EV=os.getenv("EV","emulator-5554")
phase=sys.argv[1] if len(sys.argv)>1 else "search"
assert phase in ("search","recents")
def adb(*args,check=True):
    return subprocess.run([ADB,"-s",EV,*args],check=check,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=50).stdout
def sh(*args): return adb("shell",*args).decode("utf-8",errors="replace")
assert sh("getprop","ro.kernel.qemu").strip()=="1" or sh("getprop","ro.boot.qemu").strip()=="1"
Path("diagnostics").mkdir(exist_ok=True)
def tree():
    sh("uiautomator","dump","/sdcard/edgeswitch-toolbox-joint.xml")
    raw=adb("exec-out","cat","/sdcard/edgeswitch-toolbox-joint.xml")
    Path("diagnostics/actual-toolbox-"+phase+"-ui.xml").write_bytes(raw)
    try:return ET.fromstring(raw)
    except ET.ParseError:return ET.Element("empty")
def text(n):
    return (n.get("text","")+" "+n.get("content-desc","")).lower()
def find(label,timeout=32):
    deadline=time.monotonic()+timeout
    label=label.lower()
    while time.monotonic()<deadline:
        root=tree()
        for n in root.iter("node"):
            if label in text(n): return n
        time.sleep(.4)
    words=[n.get("text","")+" "+n.get("content-desc","") for n in root.iter("node")]
    raise AssertionError("Missing "+label+" in actual Toolbox result: "+" | ".join(w for w in words if w.strip()))
def tap(n):
    x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds","")))
    sh("input","tap",str((x+r)//2),str((y+b)//2));time.sleep(.4)
# No UIAutomation tree request until the one-shot capture should have
# completed. The separate instrument is already disconnected.
time.sleep(8.5)
find("Screen region selector")
find("Read text")
toggle=find("Allow screenshots of Smart Select results only")
if toggle.get("checked")!="true":
    tap(toggle)
    assert find("Allow screenshots of Smart Select results only").get("checked")=="true"
time.sleep(1)
raw=adb("exec-out","screencap","-p")
Path("diagnostics/actual-toolbox-"+phase+"-synthetic-result.png").write_bytes(raw)
im=Image.open(io.BytesIO(raw)).convert("RGB")
red=green=0
for r,g,b in im.getdata():
    if (r,g,b)==(227,24,65):red+=1
    if (r,g,b)==(22,161,104):green+=1
assert red>400 and green>400, (red,green)
print("PASS: actual Toolbox "+phase+" native region selector and original synthetic source pixels",red,green,flush=True)
tap(find("Close"))
time.sleep(2)

#!/usr/bin/env python3
"""Actual native live Toolbox overlay with original synthetic Source only.
No instrumentation or UiAutomation is connected until selection completes."""
import os,subprocess,time,re,sys,xml.etree.ElementTree as ET,io
from pathlib import Path
from PIL import Image
ADB=os.getenv("ADB","adb"); EV=os.getenv("EV","emulator-5554")
phase=sys.argv[1];assert phase in ("search","text-word","text-range","recents")
D=Path("diagnostics");D.mkdir(exist_ok=True)
def adb(*a,check=True):return subprocess.run([ADB,"-s",EV,*a],check=check,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=60).stdout
def sh(*a):return adb("shell",*a).decode(errors="replace")
assert sh("getprop","ro.kernel.qemu").strip()=="1" or sh("getprop","ro.boot.qemu").strip()=="1"
def tree():
    sh("uiautomator","dump","/sdcard/live-joint.xml")
    raw=adb("exec-out","cat","/sdcard/live-joint.xml");D.joinpath("toolbox-live-"+phase+"-ui.xml").write_bytes(raw)
    try:return ET.fromstring(raw)
    except ET.ParseError:return ET.Element("empty")
def find(word,timeout=30,exact=False):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        root=tree()
        for n in root.iter("node"):
            text=n.get("text","").strip().lower();combined=text+" "+n.get("content-desc","").lower()
            if text==word.lower() if exact else word.lower() in combined:return n
        time.sleep(.3)
    raise AssertionError(word+" missing: "+ET.tostring(root,encoding="unicode")[:5000])
def click(word,exact=False):
    n=find(word,exact=exact);x1,y1,x2,y2=map(int,re.findall(r"\d+",n.get("bounds")));sh("input","tap",str((x1+x2)//2),str((y1+y2)//2))
def screen():return Image.open(io.BytesIO(adb("exec-out","screencap","-p"))).convert("RGB")
assert "Smart Select live screen" in sh("dumpsys","window","windows")
assert re.search(r"(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture",sh("dumpsys","activity","activities"))
# The first launch intentionally retains Toolbox's own secure-overlay
# default. Do not try to capture that protected UI. Its actual saved
# synthetic source crop will prove source identity, then opt in to
# Toolbox's own result screenshots using the real user-facing switch.
if phase!="search":
    colors=set()
    for _ in range(9):
        try:frame=screen()
        except Exception:time.sleep(.35);continue
        w,h=frame.size
        for y in [.08,.12,.16,.20]:
            pixel=frame.getpixel((int(w*.08),int(h*y)))
            if pixel in ((227,24,65),(120,55,225)):colors.add(pixel)
        if len(colors)>=2:break
        time.sleep(.31)
    assert colors=={(227,24,65),(120,55,225)},("Live original source did not reveal both actual animated phases after user opt-in",colors)
    print("PASS: actual "+phase+" live original Source continues rendering beneath overlay, no capture before selection",flush=True)
def display():
    size=sh("wm","size");w,h=map(int,re.findall(r"(\d+)x(\d+)",size)[-1]);d=int(re.findall(r"(\d+)",sh("wm","density"))[-1])/160
    return w,h,d
def rawtap(x,y):sh("input","tap",str(round(x)),str(round(y)))
w,h,d=display();oval=phase=="recents"
if phase.startswith("text-"):
    # The actual user-facing direct text mode only, not OCR or a preview.
    rawtap(w/2-42*d,114*d);time.sleep(2.8)
    assert "Smart Select live screen" in sh("dumpsys","window","windows")
    assert re.search(r"(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture",sh("dumpsys","activity","activities"))
    rawtap(.29*w,.48*h);time.sleep(3.0)
    def highlight():
        pic=screen();center=pic.crop((int(.07*w),int(.35*h),int(.94*w),int(.64*h)))
        n=sum(1 for r,g,b in center.getdata() if 170<r<220 and g>225 and b>215)
        assert n>100,("Actual source word highlight not visible",n)
        pic.save(D/("toolbox-live17-"+phase+"-highlight.png"))
        return pic
    pic=highlight()
    if phase=="text-range":
        # The production overlay draws the end handle in exact teal. Locate
        # the rightmost handle in this synthetic screenshot instead of
        # assuming one physical DPI or hand-written text character bounds.
        points=[]
        for y in range(int(.35*h),int(.66*h)):
            for x in range(int(.07*w),int(.94*w)):
                if pic.getpixel((x,y))==(8,126,130):points.append((x,y))
        assert len(points)>30,"Actual live native text handles not visible"
        maxx=max(x for x,y in points);near=[(x,y) for x,y in points if x>=maxx-round(16*d)]
        x=round((min(x for x,y in near)+max(x for x,y in near))/2);y=round(sum(y for x,y in near)/len(near))
        # Derive the chosen first line and actual second word's last glyph
        # from this known synthetic screenshot. The second line can be
        # wider; dragging to a guessed far-right fraction might select it.
        tint=[]
        for yy in range(int(.35*h),int(.64*h)):
            for xx in range(int(.07*w),int(.94*w)):
                r,g,b=pic.getpixel((xx,yy))
                if 170<r<220 and g>225 and b>215:tint.append((xx,yy))
        assert tint,"Actual first-line selection highlight missing"
        # A few lightly anti-aliased handle pixels fall below the first
        # line. Identify the dense horizontal fill rows, not that halo.
        from collections import Counter
        row_counts=Counter(yy for xx,yy in tint);peak=max(row_counts.values())
        filled_rows=[yy for yy,n in row_counts.items() if n>peak*.60]
        assert filled_rows,"Actual filled text highlight missing"
        top=min(filled_rows);bottom=max(filled_rows)
        glyphs=[]
        for yy in range(top,bottom+1):
            for xx in range(x+max(2,round(5*d)),int(.94*w)):
                r,g,b=pic.getpixel((xx,yy))
                if r<65 and g<65 and b<65:glyphs.append((xx,yy))
        assert glyphs,"Could not locate unselected TEST word in the actual first line"
        last=max(xx for xx,yy in glyphs);ends=[(xx,yy) for xx,yy in glyphs if xx>=last-round(4*d)]
        targetx=last;targety=round(sum(yy for xx,yy in ends)/len(ends))
        sh("input","swipe",str(x),str(y),str(targetx),str(targety),"600");time.sleep(.4);highlight()
    rawtap(w/2-54*d,114*d);time.sleep(8)
    assert "Smart Select live screen" not in sh("dumpsys","window","windows"),"Live Copy did not dismiss overlay"
    assert re.search(r"(topResumedActivity|ResumedActivity|Resumed:).*za.co.tebza.smartfixture",sh("dumpsys","activity","activities"))
    # Synthetic source's green card displays actual user-authorized clipboard.
    rawtap(w*.5,h*.89);expected="TEBZA TEST" if phase=="text-range" else "TEBZA"
    find("CLIP: "+expected,exact=True)
    print("PASS: actual EdgeSwitch exact search direct live "+phase+" highlight/handles, clipboard exact subset "+expected+", no result editor",flush=True)
    sys.exit(0)
else:
    rawtap(w/2 if oval else w/2-64*d,76*d);time.sleep(.4)
    box=(.15*w,.54*h,.85*w,.85*h)
    sh("input","swipe",*[str(round(x)) for x in box],"500");time.sleep(.3)
    rawtap(w/2+8*d,114*d);time.sleep(6)
    assert "Smart Select live screen" not in sh("dumpsys","window","windows"),"Temporary live overlay did not close after deliberate capture"
    find("Captured selected region only")
    def files():return {f for f in adb("shell","find","/storage/emulated/0","-maxdepth","4","-name","'SmartSelect-*.png'",check=False).decode().splitlines() if f.startswith("/storage/emulated/0/") and f.endswith(".png")}
    before=files();click("Save PNG",True);click("Save",True);find("Saved selected image")
    new=files()-before;assert len(new)==1,new;path=next(iter(new));raw=adb("exec-out","cat",path)
    D.joinpath("toolbox-live-"+phase+"-selected.png").write_bytes(raw)
    im=Image.open(io.BytesIO(raw)).convert("RGBA")
    assert im.width>20 and im.height>20,im.size
    rgb=im.convert("RGB");green=sum(1 for px in rgb.getdata() if px==(22,161,104))
    assert green>400,(green,im.size)
    if oval:assert im.getpixel((0,0))[3]==0 and im.getpixel((im.width//2,im.height//2))[3]>240,im.size
    else:assert im.getpixel((2,2))[3]==255,im.size
    print("PASS: actual EdgeSwitch "+phase+" selected "+("oval" if oval else "rectangle")+" from original source via live capture; saved PNG green pixels="+str(green),flush=True)
    if phase=="search":
        toggle=find("Allow screenshots of Smart Select results only")
        if toggle.get("checked")!="true":click("Allow screenshots of Smart Select results only")
        assert find("Allow screenshots of Smart Select results only").get("checked")=="true"
        print("PASS: explicit Toolbox own-result screenshot opt-in for synthetic live rendering verification only",flush=True)
click("Close",True);time.sleep(2)

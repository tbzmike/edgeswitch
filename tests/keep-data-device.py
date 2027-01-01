#!/usr/bin/env python3
import importlib.util,time,re
from pathlib import Path
spec=importlib.util.spec_from_file_location("location_guard","tests/keep-location-device.py")
g=importlib.util.module_from_spec(spec);spec.loader.exec_module(g)
g.prepare()
LABEL="Keep mobile data on"
def data_sub():return int(g.shell("settings","get","global","multi_sim_data_call").strip())
def mobile_state():
    sub=data_sub()
    per=g.shell("settings","get","global","mobile_data"+str(sub)).strip()
    plain=g.shell("settings","get","global","mobile_data").strip()
    return (per if per in ("0","1") else plain)=="1"
def mobile(on):
    g.shell("cmd","phone","data","enable" if on else "disable")
def stays_off(seconds=6):
    t=time.monotonic()+seconds
    while time.monotonic()<t:
        assert not mobile_state(),"Mobile-data guard made an unauthorized write"
        time.sleep(.4)
def airplane(on):g.shell("cmd","connectivity","airplane-mode","enable" if on else "disable")
def setting(k):return g.shell("settings","get","global",k)
def data_toggle(on):g.toggle(on,LABEL)
def verify():
    g.settings(LABEL)
    assert not g.toggle_value(LABEL),"Data default not off"
    assert not g.service_active(),"Default-off GPS and data guard resident"
    sub=data_sub();assert sub>=0
    orig={k:setting(k) for k in ("data_roaming","data_roaming"+str(sub),"wifi_on","airplane_mode_on","multi_sim_data_call")}
    mobile(False);g.wait("Native user mobile data off",lambda:not mobile_state())
    data_toggle(True)
    g.wait("Actual exact-default SIM user setting restored",mobile_state,65)
    g.wait("Actual confirmed mobile data status",lambda:g.label_contains("Active · mobile data switch on"),40)
    for _ in range(5):
        mobile(False);g.wait("External native mobile-data off restored",mobile_state,65)
    assert data_sub()==sub
    for k,v in orig.items():assert setting(k)==v,"Changed unrelated setting "+k
    # Both independent guards share the foreground service.
    g.settings("Keep GPS on");assert not g.toggle_value()
    g.set_location(False);g.toggle(True);g.wait("GPS restored while data guard remains on",g.native_state,20)
    g.settings(LABEL);assert g.toggle_value(LABEL);data_toggle(False)
    mobile(False);stays_off();assert g.native_state() and g.service_active()
    g.settings("Keep GPS on");assert g.toggle_value();g.toggle(False)
    g.wait("Both Off stops shared monitor",lambda:not g.service_active(),45)
    print("PASS: exact native data restoration, no SIM/roaming/Wi-Fi/airplane change; independent switches and one shared foreground monitor.",flush=True)
    # Airplane mode is never changed by the guard; disable data while airplane
    # mode is on and prove no restoration until the user leaves airplane mode.
    g.settings(LABEL);airplane(True);g.wait("Airplane mode on",lambda:setting("airplane_mode_on")=="1")
    mobile(False);data_toggle(True)
    g.wait("Airplane refusal status",lambda:g.label_contains("Paused · airplane mode"),25)
    stays_off();assert setting("airplane_mode_on")=="1"
    def voice_state():
        state=g.shell("dumpsys","telephony.registry")
        match=re.search(r"^\s*mServiceState=\{mVoiceRegState=(\d+)\(",state,re.M)
        assert match,"Native voice registration unavailable"
        return int(match.group(1))
    # Real airplane OFF may itself reset the emulator modem to home
    # registration. Do not equate an emulator console command to confirmed
    # Android registration. Sample actual current native state, and never
    # flag an authorized ON transition after real home registration.
    transition=[]
    airplane(False);g.wait("User airplane off",lambda:setting("airplane_mode_on")=="0")
    end=time.monotonic()+5
    while time.monotonic()<end:
        state=voice_state();enabled=mobile_state()
        transition.append((state,enabled))
        # A prior observed registered state can legitimately have enabled
        # the switch; later temporary network loss must not turn it off.
        if enabled:break
        time.sleep(.15)
    print("Native airplane-off registration/switch observations: "+repr(transition),flush=True)
    g.wait("Authorized mobile-data recovery after airplane mode off",mobile_state,90)
    # Independent native unregistered refusal: establish the actual modem
    # state while guard is OFF, then explicitly opt in and prove no write.
    data_toggle(False);g.wait("Data guard stopped before unregistered fixture",lambda:not g.service_active(),45)
    mobile(False)
    try:
        print("Emulator voice unregistered: "+repr(g.adb("emu","gsm","voice","unregistered")),flush=True)
        print("Emulator data unregistered: "+repr(g.adb("emu","gsm","data","unregistered")),flush=True)
        g.wait("Confirmed native unregistered voice state",lambda:voice_state()==1,25)
        data_toggle(True)
        end=time.monotonic()+4
        while time.monotonic()<end:
            assert voice_state()==1,"Emulator reverted unregistered fixture unexpectedly"
            assert not mobile_state(),"Mobile-data guard wrote during confirmed unregistered network"
            time.sleep(.25)
        print("PASS: no data write against actual confirmed unregistered network.",flush=True)
        data_toggle(False);g.wait("Unregistered guard stopped",lambda:not g.service_active(),45)
    finally:
        g.adb("emu","gsm","voice","home")
        g.adb("emu","gsm","data","home")
        g.wait("Confirmed home network restored",lambda:voice_state()==0,30)
    data_toggle(True);g.wait("Confirmed registered network permits data restore",mobile_state,65)
    data_toggle(False);g.wait("Data monitor off",lambda:not g.service_active(),45)
    mobile(False)
    g.set_user_restriction("no_config_mobile_networks",True)
    data_toggle(True);g.wait("Admin restriction status",lambda:g.label_contains("Paused · Android administrator restriction"),25)
    stays_off()
    data_toggle(False);g.wait("Guard off",lambda:not g.service_active(),45)
    g.set_user_restriction("no_config_mobile_networks",False)
    print("PASS: actual airplane-mode and Android mobile-network administrator refusal; no unauthorized restoration.",flush=True)
    # Actual in-place reinstallation (same exact payload) verifies package-
    # replacement receiver and durable user opt-in without opening Settings.
    data_toggle(True);g.wait("Re-enabled data guard",mobile_state,65)
    g.shell("input","keyevent","KEYCODE_HOME")
    g.adb("install","--no-incremental","-r","build/emulator-app.apk",timeout=150)
    if int(g.shell("getprop","ro.build.version.sdk"))==33:
        # Exact Android 13 exit-history probe proved normal package replacement
        # and explicit force-stop indistinguishable. Fail closed, then require
        # the real user-facing open to resume the previous opt-in.
        g.wait("Android 13 package replacement guard inactive",lambda:not g.service_active(),20)
        mobile(False);stays_off(8)
        g.settings(LABEL);assert g.toggle_value(LABEL)
        g.wait("Android 13 real settings reopen resumed the opted guard",mobile_state,90)
        print("PASS: Android 13 ambiguous stop classification stays paused until deliberate settings reopen; no unsafe force-stop bypass.",flush=True)
    else:
        g.wait("Opted mobile-data monitor resumed after real package replacement",g.service_active,80)
        mobile(False);g.wait("Data guard restored setting after package update",mobile_state,85)
        g.settings(LABEL);assert g.toggle_value(LABEL)
    # Actual Android reboot, only the saved opt-in is restored.
    g.shell("input","keyevent","KEYCODE_HOME")
    g.adb("reboot");g.wait("Emulator boot",lambda:g.shell("getprop","sys.boot_completed",check=False,timeout=8)=="1",180)
    g.shell("input","keyevent","KEYCODE_WAKEUP");g.shell("wm","dismiss-keyguard")
    g.wait("Data guard boot monitor",g.service_active,90)
    mobile(False)
    if not g.shell("pidof","edgeswitch_engine_server",check=False):
        stays_off(4)
        apk=g.shell("pm","path",g.pkg).splitlines()[0].removeprefix("package:")
        abi=g.shell("getprop","ro.product.cpu.abi")
        g.shell(str(Path(apk).parent/"lib"/abi/"libporter.so"))
    g.wait("Data restored after boot authorized built-in engine",mobile_state,90)
    g.settings(LABEL);assert g.toggle_value(LABEL);data_toggle(False)
    g.wait("Stopped after data opt-out",lambda:not g.service_active(),45)
    mobile(False);stays_off()
    print("PASS: durable data opt-in after package replacement and documented Android 13 reopen, reboot; confirmed opt-out stops restoration.",flush=True)
if __name__=="__main__":
    try:verify()
    finally:
        # Preserve actual failed state before synthetic admin cleanup can
        # restart adbd and make a live authorized engine look disconnected.
        try:Path("diagnostics/data-guard-last.xml").write_text(g.ET.tostring(g.ui(),encoding="unicode"))
        except Exception:pass
        Path("diagnostics/data-guard-log.txt").write_text(g.shell("logcat","-d",check=False))
        Path("diagnostics/data-guard-radio.txt").write_text(g.shell("dumpsys","telephony.registry",check=False))
        if "no_config_mobile_networks" in g.shell("dumpsys","user",check=False):g.set_user_restriction("no_config_mobile_networks",False)
        g.shell("cmd","connectivity","airplane-mode","disable",check=False)

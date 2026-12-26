#!/usr/bin/env python3
"""Exercise actual wireless pairing, root startup and the in-app legacy compatibility install.

Only run on a fresh disposable emulator. The pinned upstream smoke harness supplies reliable
Android notification UI and pairing dialogue handling (Apache-2.0, Porter contributors).
No pairing key, permission state or production secret is pre-seeded.
"""
from pathlib import Path
from types import SimpleNamespace
import importlib.util
import re
import sys
import time
import shutil

pkg="za.co.edgeswitch.sidebar"
legacy="eu.darken.porter.probe.legacy"
compat="moe.shizuku.privileged.api"
server="edgeswitch_engine_server"
mode=sys.argv[1]
assert mode in ("wireless","root","upgrade")
manager=Path(sys.argv[2]).resolve()
client=Path(sys.argv[3]).resolve()
upstream=Path(sys.argv[4]).resolve()
release="--release" in sys.argv[5:]
out=Path("diagnostics").resolve()
out.mkdir(exist_ok=True)
# Use unchanged helper methods from the exact pinned test sources; adapt only package, process
# and branding labels for the integrated manager, never the permission/ADB operation.
harness=out/"harness";harness.mkdir(exist_ok=True)
for name in ("emulator-smoke.py","boot-smoke.py"):
    source=(upstream/name).read_text()
    if name=="emulator-smoke.py":
        source=source.replace('MANAGER = "eu.darken.porter"','MANAGER = "za.co.edgeswitch.sidebar"')
    source=source.replace("porter_server",server)
    (harness/name).write_text(source)
spec=importlib.util.spec_from_file_location("engine_boot",harness/"boot-smoke.py")
boot=importlib.util.module_from_spec(spec)
spec.loader.exec_module(boot)

class StartTest(boot.Boot):
    # Android alert buttons may be uppercased by the platform. Never select the typed query.
    def find(self,nodes,text=None,package=pkg,prefix=False,occurrence=0,desc=None):
        matches=[]
        for node in nodes:
            if node.get("package")!=package or node.get("enabled")!="true":continue
            if node.get("class")=="android.widget.EditText" and text!="Search EdgeSwitch settings":continue
            if desc is not None:
                hit=node.get("content-desc","").casefold()==desc.casefold()
            else:
                label=node.get("text","").casefold()
                hit=label.startswith(text.casefold()) if prefix else label==text.casefold()
            if hit:
                bounds=list(map(int,re.findall(r"\d+",node.get("bounds",""))))
                if len(bounds)==4 and bounds[0]<bounds[2] and bounds[1]<bounds[3]:matches.append(bounds)
        return matches[occurrence] if len(matches)>occurrence else None

    def home_entry(self,first=False,updated=False):
        self.shell("am","start","-W","-f","0x04000000","-n",pkg+"/.MainActivity")
        if first:
            self.tap("Skip all tutorials")
            self.tap("Skip setup for now")
            self.tap("Continue without sidebar")
            self.until("existing settings",lambda:self.locate("Sidebar is off"))
            assert not self.pid(server)
            assert not self.pid(pkg+":engine")
        if updated:
            # The actual signed update opens the release guide exactly once; verify
            # its heading and dismiss the visible control before navigating Settings.
            self.until("updated release guide is visible",lambda:self.locate("What's new in EdgeSwitch 1.0.83"),timeout=60)
            self.tap("Done",screenshot="service-upgrade-whats-new")
            self.until("existing settings after update guide",lambda:self.locate("Search EdgeSwitch settings"),timeout=60)
            print("PASS: signed upgrade displayed its What's New guide; Done returned to Settings.",flush=True)
        # Clear any previous settings query first. Retain actual user-facing entry point.
        if self.locate(desc="Clear settings search"):
            self.tap(desc="Clear settings search")
        self.tap("Search EdgeSwitch settings")
        self.shell("input","text","privileged%sengine")
        time.sleep(0.6)
        self.shell("input","keyevent","KEYCODE_BACK")
        self.tap("Built-in privileged engine")
        if first:self.tap("Enable")
        # The exact native dashboard is reached through this settings action,
        # never launched from adb as an unexported component.
        if first:
            for _ in range(8):
                if self.locate("Get started"):
                    self.tap("Get started")
                    break
                if self.locate("Continue"):
                    self.tap("Continue")
                    continue
                break
        self.until("engine dashboard resumed",lambda:"eu.darken.porter.manager.MainActivity" in self.shell("dumpsys","activity","activities"))

    def notified(self,title):
        try:return any(title in r for r in self.manager_notifications())
        except RuntimeError:return False

    def pair_start(self):
        self.shell("pm","grant",pkg,"android.permission.POST_NOTIFICATIONS",check=False)
        self.shell("pm","grant",pkg,"android.permission.NEARBY_WIFI_DEVICES",check=False)
        # Start pairing from the app. Developer-options enablement is the setting normally
        # toggled by tapping the build number; the actual pairing code is entered via UI.
        self.tap("Pairing",scroll=True,screenshot="home-pairing")
        self.until("searching for pairing service notification",lambda:self.notified("Searching for pairing service"),timeout=60)
        self.shell("settings","put","global","development_settings_enabled","1")
        self.tap("Developer options",scroll=True)
        self.turn_on_wireless_debugging()
        self.tap("Pair device with pairing code",boot.SETTINGS,scroll=True,screenshot="pairing-code")
        code=self.until("one-time pairing code",lambda:next((n.get("text") for n in self.ui().iter("node") if n.get("package")==boot.SETTINGS and re.fullmatch(r"\d{6}",n.get("text",""))),None))
        self.until("pairing service found",lambda:self.notified("Pairing service found"),timeout=60)
        self.tap_notification_action("Pairing service found","Enter pairing code")
        self.type_into_reply(code)
        self.shell("input","keyevent","KEYCODE_ENTER")
        self.until("pairing successful",lambda:self.notified("Pairing successful"),timeout=90)
        assert not self.pid(server),"Service was already running before user pressed Start"
        self.tap_notification_action("Pairing successful","Start",screenshot="pairing-start")
        pid=self.until("server started by paired connection",lambda:self.pid(server),timeout=120)
        engine_pid=self.until("manager process",lambda:self.pid(pkg+":engine"))
        if not release:
            self.until("actual in-app ADB client logs",lambda:"AdbClient" in self.adb("logcat","-d","--pid="+engine_pid,"-s","AdbClient:D","*:S"),timeout=60)
        if release:self.home_entry();self.until("manager reports running",lambda:self.locate("EdgeSwitch Engine is running",prefix=True),timeout=60)
        else:self.until("server sent binders",lambda:"sent binders" in self.server_log(pid),timeout=60)
        print("PASS: actual Android Wireless debugging code paired in app notification and app started the non-root service without shell starter.",flush=True)

    def root_start(self):
        assert self.root_available(),"Root unavailable in this emulator image"
        # Exercise the root-identity service using the documented starter under emulator su.
        # This verifies the root engine and its clients, not a physical root-manager grant dialog.
        self.shell("su","0",self.starter_binary(pkg))
        pid=self.until("root server started",lambda:self.pid(server),timeout=90)
        if release:self.home_entry();self.until("manager reports running",lambda:self.locate("EdgeSwitch Engine is running",prefix=True),timeout=90)
        else:self.until("root server sent binders",lambda:"sent binders" in self.server_log(pid),timeout=90)
        print("PASS: actual root engine started in disposable emulator.",flush=True)

    def verify_current_service_build(self):
        self.home_entry()
        self.tap("EdgeSwitch Engine is running",prefix=True)
        def details():
            text="\n".join((n.get("text") or "")+" "+(n.get("content-desc") or "") for n in self.ui().iter("node"))
            return re.sub(r"[\u200e\u200f\u202a-\u202e\u2066-\u2069]", "", text)
        version="Version: 1.0.83 (197)"
        self.until("installed and running service report the same release",lambda:details().count(version)>=2,timeout=60)
        shown=details()
        assert "Service update available" not in shown and "Could not update EdgeSwitch Engine service" not in shown,shown
        print("PASS: installed and running service versions match; no spurious service update.",flush=True)
        self.shell("input","keyevent","KEYCODE_BACK")

    def open_compatibility(self):
        self.home_entry()
        # The normal Home has a compatibility card; Settings gives the same screen.
        if self.locate("Shizuku compatibility"):
            self.tap("Shizuku compatibility")
        elif self.locate("Get compatibility app"):
            self.tap("Get compatibility app")
        else:
            self.tap("Settings",desc="Settings")
            self.tap("Shizuku compatibility",scroll=True)
    def install_and_authorize(self,uid):
        self.open_compatibility()
        assert not self.installed(compat)
        self.tap("Allow other apps to use EdgeSwitch",prefix=True,scroll=True,screenshot="install-ready")
        self.tap("Cancel")
        assert not self.installed(compat),"Cancel must not install the companion"
        self.tap("Allow other apps to use EdgeSwitch",prefix=True,scroll=True)
        self.tap("Install and enable")
        self.until("companion installed from embedded app",lambda:self.installed(compat),timeout=90)
        print("PASS: user-initiated in-app companion installation succeeded.",flush=True)
        self.launch_probe(legacy,server_uid=uid)
        self.tap("Allow all the time",pkg)
        self.authorized(legacy,server_uid=uid)
        print("PASS: unchanged Shizuku app used real UID "+uid+" service, manager-only operation refused.",flush=True)
        pid=self.pid(server)
        self.open_compatibility()
        self.tap("Allow other apps to use EdgeSwitch",prefix=True,scroll=True,screenshot="compatibility-off")
        self.until("third-party host ended",lambda:not self.pid(legacy+":porter-probe"))
        assert self.pid(server)==pid,"Own engine restarted or stopped"
        assert self.installed(compat),"OFF should not uninstall or download anything"
        def denied_log(): return self.adb("logcat","-d","-s","PorterProbe:I","*:S")
        for attempt in range(4):
            self.shell("am","force-stop",legacy)
            self.adb("logcat","-c")
            self.shell("am","start","-W","-n",legacy+"/eu.darken.porter.probe.ProbeActivity")
            try:
                self.until("third-party app was denied while off",lambda: any(t in denied_log() for t in ("DENIED","SecurityException","AUTHORIZED")),timeout=12)
            except AssertionError:
                assert "AUTHORIZED" not in denied_log() and "USER_SERVICE uid=" not in denied_log()
                assert not self.pid(legacy+":porter-probe")
                if attempt==3: raise
                print("Retry cold legacy permission callback without changing engine state",flush=True)
                continue
            assert "AUTHORIZED" not in denied_log() and "USER_SERVICE uid=" not in denied_log()
            assert not self.pid(legacy+":porter-probe")
            break
        self.open_compatibility()
        self.tap("Allow other apps to use EdgeSwitch",prefix=True,scroll=True,screenshot="compatibility-on")
        self.launch_probe(legacy,server_uid=uid)
        self.authorized(legacy,server_uid=uid)
        assert self.pid(server)==pid
        print("PASS: OFF terminated third-party service, denied new access, kept engine running; ON restored approved access.",flush=True)

    def recovery_after_pairing(self):
        self.shell("am","start","-W","-f","0x04000000","-n",pkg+"/.MainActivity")
        if self.locate(desc="Clear settings search"):
            self.tap(desc="Clear settings search")
        self.tap("Search EdgeSwitch settings")
        self.shell("input","text","built-in%sengine%srecovery")
        self.shell("input","keyevent","KEYCODE_BACK")
        self.tap("Built-in engine recovery")
        self.tap("Enable recovery")
        def enabled():
            output=self.shell("dumpsys","package",pkg)
            lines=output.splitlines()
            for index,line in enumerate(lines):
                if line.strip()=="enabledComponents:":
                    indent=len(line)-len(line.lstrip())
                    for value in lines[index+1:]:
                        if len(value)-len(value.lstrip())<=indent:break
                        if "BootCompleteReceiver" in value:return True
            return False
        self.until("start on boot is enabled by recovery setup",enabled,timeout=45)
        self.until("built-in watchdog foreground service",lambda:"WatchdogService" in self.shell("dumpsys","activity","services",pkg),timeout=45)
        assert self.shell("settings","get","global","adb_wifi_enabled")=="1","Wireless debugging was switched off during setup"
        before=self.pid(server)
        self.shell("kill","-9",before)
        self.until("watchdog restarted the paired non-root service",lambda: self.pid(server) and self.pid(server)!=before,timeout=180)
        self.until("wireless debugging retained",lambda:self.shell("settings","get","global","adb_wifi_enabled")=="1",timeout=60)
        # Test what happens when Android turns off wireless debugging while a
        # previously-authorized shell server is running. Never fake a binder.
        self.shell("settings","put","global","adb_wifi_enabled","0")
        time.sleep(3)
        if self.shell("settings","get","global","adb_wifi_enabled")=="0" and self.pid(server):
            self.launch_probe(legacy,server_uid="2000")
            self.authorized(legacy,server_uid="2000")
            print("PASS: authorized built-in shell service remained usable while wireless debugging was off.",flush=True)
        else:
            print("Android stopped or restored the debugging transport; proceeding to verify actual boot recovery.",flush=True)

        def reboot_and_resume(remember_network):
            boot_before=self.shell("settings","get","global","boot_count")
            self.reboot()
            self.unlock()
            assert self.shell("settings","get","global","boot_count")!=boot_before,"Device did not really reboot"
            network_prompt=False
            def resumed_or_network_consent():
                nonlocal network_prompt
                pid=self.pid(server)
                if pid:return pid
                # Only the real Android consent UI for this disposable trusted
                # emulator network; never write keys or the network trust list.
                nodes=list(self.ui().iter("node"))
                system_text=" ".join(n.get("text","") for n in nodes if n.get("package")==boot.SYSTEMUI)
                if ("Allow wireless debugging on this network?" in system_text
                        and "AndroidWifi" in system_text):
                    network_prompt=True
                    if remember_network:
                        checkbox=next((n for n in nodes if n.get("package")==boot.SYSTEMUI
                            and n.get("text")=="Always allow on this network"),None)
                        assert checkbox is not None,"Expected Android's trusted-network checkbox"
                        if checkbox.get("checked")!="true":
                            self.tap("Always allow on this network",boot.SYSTEMUI)
                    self.tap("Allow",boot.SYSTEMUI,screenshot="boot-network-consent")
                    print("Android requested network approval after reboot; approved the emulator network through its system dialog.",flush=True)
                return None
            self.until("paired engine resumed after real reboot without host starter",resumed_or_network_consent,timeout=240)
            self.home_entry()
            self.until("manager reports paired service running after reboot",lambda:self.locate("EdgeSwitch Engine is running",prefix=True),timeout=60)
            assert self.shell("settings","get","global","adb_wifi_enabled")=="1"
            self.verify_current_service_build()
            return network_prompt

        prompted=reboot_and_resume(True)
        print("PASS: actual boot recovery from saved pairing; Android network authorization requested="+str(prompted),flush=True)
        prompted_again=reboot_and_resume(False)
        if prompted_again:
            print("Android required network consent again despite saved trust; reboot succeeded after normal approval, no re-pairing.",flush=True)
        else:
            print("PASS: paired engine automatically resumed on the remembered Wi-Fi network after second actual reboot, no additional approval or pairing.",flush=True)
        print("PASS: in-app recovery settings, real paired non-root engine crash recovery, wireless debugging retained and real boot recovery.",flush=True)

    def verify_service_upgrade(self):
        # Start the previous matched release and verify its replacement,
        # then install the signed updated APK with its running paired ADB service.
        self.home_entry()
        self.tap("EdgeSwitch Engine is running",prefix=True)
        def service_text():
            text="\n".join((n.get("text") or "")+" "+(n.get("content-desc") or "") for n in self.ui().iter("node"))
            return re.sub(r"[\u200e\u200f\u202a-\u202e\u2066-\u2069]", "", text)
        self.until("previous matched service version is visible",
                   lambda:service_text().count("Version: 1.0.82 (196)")>=2,timeout=60)
        old=self.pid(server)
        assert old,"Previous engine must be running prior to upgrade"
        self.shell("input","keyevent","KEYCODE_BACK")
        print(self.adb("install","--no-incremental","-r",str(manager)),flush=True)
        self.home_entry(updated=True)
        self.until("existing or replacement service connected after APK update",lambda:self.locate("EdgeSwitch Engine is running",prefix=True),timeout=90)
        self.tap("EdgeSwitch Engine is running",prefix=True)
        action=self.until("current service or update action",
            lambda:"current" if service_text().count("Version: 1.0.83 (197)")>=2
            else "Retry update" if self.locate("Retry update")
            else "Update service" if self.locate("Update service") else None,timeout=60)
        if action!="current":
            self.tap(action)
            # The dialog title and confirmation have identical text; click the
            # visible enabled action inside the dialog, not the underlying card.
            self.tap(action,occurrence=1,screenshot="confirm-service-upgrade")
            self.until("replacement engine process connected",lambda:self.pid(server) and self.pid(server)!=old,timeout=100)
            self.until("current installed and running service",lambda:service_text().count("Version: 1.0.83 (197)")>=2,timeout=90)
        assert self.pid(server)!=old,"The prior process was never replaced"
        assert "UID: 2000" in service_text(),service_text()
        assert "Could not update EdgeSwitch Engine service" not in service_text(),service_text()
        assert "Service update available" not in service_text(),service_text()
        self.shell("input","keyevent","KEYCODE_BACK")
        print("PASS: signed 1.0.82 upgraded the running paired ADB engine to matching 1.0.83 without root or re-pairing.",flush=True)

    def stop_and_verify(self):
        self.home_entry()
        self.tap("EdgeSwitch Engine is running",prefix=True)
        self.tap("Stop EdgeSwitch Engine")
        self.tap("Stop EdgeSwitch Engine",occurrence=1,screenshot="manual-stop")
        self.until("engine exited on manual stop",lambda:not self.pid(server),timeout=60)
        time.sleep(15)
        assert not self.pid(server),"Engine restarted without explicit request"
        print("PASS: manual stop ended the engine and it remained stopped.",flush=True)

test=StartTest(SimpleNamespace(serial="emulator-5554",output=out,release=release))
try:
    assert test.shell("getprop","ro.kernel.qemu")=="1","Disposable emulator only"
    assert test.shell("id","-u")=="2000","Host adb must remain shell"
    assert not test.installed(pkg) and not test.installed(compat)
    test.unlock()
    initial=Path("build/previous.apk").resolve() if mode=="upgrade" else manager
    print(test.adb("install","--no-incremental",str(initial)),flush=True)
    print(test.adb("install","--no-incremental",str(client)),flush=True)
    test.shell("sh","-c","printf %s porter-ci-shell-access > /data/local/tmp/porter-probe.txt; chmod 600 /data/local/tmp/porter-probe.txt")
    test.home_entry(first=True)
    if mode in ("wireless","upgrade"):test.pair_start()
    else:test.root_start()
    if mode=="upgrade":
        test.verify_service_upgrade()
        test.verify_current_service_build()
    else:
        test.verify_current_service_build()
        test.install_and_authorize("2000" if mode=="wireless" else "0")
        if mode=="wireless":test.recovery_after_pairing()
    test.stop_and_verify()
finally:
    for filename,args in [("logcat.txt",("logcat","-d")),("activity.txt",("shell","dumpsys","activity","activities")),("windows.txt",("shell","dumpsys","window","windows"))]:
        try:(out/filename).write_text(test.adb(*args,check=False))
        except Exception:pass
    try:test.screenshot("final")
    except Exception:pass

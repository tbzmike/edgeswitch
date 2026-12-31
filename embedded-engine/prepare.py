#!/usr/bin/env python3
"""Prepare a separate pinned engine build. No toolchains, keys or APKs belong in source.
Porter (Apache-2.0) provides reviewed server, pairing, manager and compatibility source.
EdgeSwitch keeps its application id and its existing standalone source layout.
"""
from pathlib import Path
import subprocess, shutil, re, hashlib, urllib.request, zipfile, xml.etree.ElementTree as ET
import sys

ROOT = Path(__file__).resolve().parents[1]
ENGINE = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else ROOT / "build-engine"
PIN = "a1ded29c392124848c88d9ba0b450603f567dbea"
SDK_PIN = "309e12a1fb0ed38a85c1e5204f3de8fb338fc583"
PACKAGE = "za.co.edgeswitch.sidebar"
# The integrated app and its bundled service must advertise the identical EdgeSwitch
# release version. A mismatch previously made the updater replace a current service.
edge_manifest = ET.parse(ROOT/"src/main/AndroidManifest.xml").getroot()
EDGE_VERSION_NAME = edge_manifest.get("{http://schemas.android.com/apk/res/android}versionName")
EDGE_VERSION_CODE = int(edge_manifest.get("{http://schemas.android.com/apk/res/android}versionCode"))
assert re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+",EDGE_VERSION_NAME)

ANDROID = "{http://schemas.android.com/apk/res/android}"
TOOLS = "{http://schemas.android.com/tools}"
ET.register_namespace("android", ANDROID[1:-1])
ET.register_namespace("tools", TOOLS[1:-1])

def run(*cmd, cwd=None):
    subprocess.run(cmd,cwd=cwd,check=True)

def git_out(*args,cwd):
    return subprocess.check_output(["git",*args],cwd=cwd,text=True).strip()

def replace(path, old, new, count=1):
    content=path.read_text()
    actual=content.count(old)
    if actual != count:
        raise RuntimeError(f"{path}: expected {count} copies of {old!r}, got {actual}")
    path.write_text(content.replace(old,new))

def get_file(url,dest,sha):
    if not dest.exists():
        dest.parent.mkdir(parents=True,exist_ok=True)
        run("curl","-fsSL","--retry","3",url,"-o",str(dest))
    if hashlib.sha256(dest.read_bytes()).hexdigest()!=sha:
        raise RuntimeError(f"dependency mismatch: {dest.name}")

if ENGINE.exists():
    raise RuntimeError("Choose a new output directory; never modify a previous build in place.")
ENGINE.mkdir(parents=True)
run("git","init",str(ENGINE))
run("git","remote","add","origin","https://github.com/d4rken-org/porter.git",cwd=ENGINE)
run("git","fetch","--depth=1","origin",PIN,cwd=ENGINE)
run("git","checkout","--detach",PIN,cwd=ENGINE)
run("git","submodule","update","--init","--depth=1","api",cwd=ENGINE)
assert git_out("rev-parse","HEAD",cwd=ENGINE)==PIN
assert git_out("rev-parse","HEAD",cwd=ENGINE/"api")==SDK_PIN
# Reuse code, not branding or documentation. Retain notices and licenses.
mgr=ENGINE/"manager"
server=ENGINE/"server/src/main/java/eu/darken/porter/privileged"
main=mgr/"src/main/java/eu/darken/porter/manager"
compat=ENGINE/"compat"
# Identifiers that must be unique to EdgeSwitch, not Porter or original Shizuku.
# Legacy wire identifiers remain an interoperability contract only. The independently
# implemented compatibility companion uses the legacy package ID, not our manager.
for p in ENGINE.rglob("*"):
    if not p.is_file() or ".git" in p.parts or p.suffix not in {".kt",".java",".kts",".xml",".cpp",".h"}: continue
    if any(x in p.parts for x in ("docs","fastlane","test","androidTest","screenshotTest")): continue
    s=p.read_text()
    # Do not change Kotlin/Java class namespace, Binder descriptors, upstream links, or AIDL.
    ns=s.replace('"eu.darken.porter"',f'"{PACKAGE}"')
    ns=ns.replace("eu.darken.porter.permission",PACKAGE+".engine.permission")
    ns=ns.replace("eu.darken.porter.intent.action.REQUEST_BINDER",PACKAGE+".engine.action.REQUEST_BINDER")
    ns=ns.replace("porter_server","edgeswitch_engine_server")
    ns=ns.replace("/com.android.shell/porter.json","/com.android.shell/edgeswitch-engine.json")
    ns=ns.replace("/com.android.shell/porter-connections.json","/com.android.shell/edgeswitch-engine-connections.json")
    if ns!=s: p.write_text(ns)
# Avoid auto-installing or downloading the upstream app. EdgeSwitch's own updater stays unchanged.
shutil.copyfile(mgr/"src/gplay/java/eu/darken/porter/manager/updater/UpdaterFlavor.kt",
                mgr/"src/foss/java/eu/darken/porter/manager/updater/UpdaterFlavor.kt")
shutil.copyfile(mgr/"src/gplay/java/eu/darken/porter/manager/updater/UnsupportedUpdateChecker.kt",
                mgr/"src/foss/java/eu/darken/porter/manager/updater/UnsupportedUpdateChecker.kt")
# apksigner v2/v3 preserves the original entries and may insert zero padding
# before its signing block to align to 4 KiB. Accept precisely that standard
# padding, never changed entries or metadata. Upstream full signature verification remains.
replace(ENGINE/"buildSrc/src/main/kotlin/eu/darken/porter/release/ReleaseSigning.kt",
        'require(ApkSigningBlock.strip(published).contentEquals(unsigned)) {',
        '''val stripped = ApkSigningBlock.strip(published)
        val cd = ByteBuffer.wrap(unsigned).order(ByteOrder.LITTLE_ENDIAN).getInt(unsigned.size - 6)
        require(cd >= 0 && cd <= unsigned.size - 22)
        val pad = (4096 - cd % 4096) % 4096
        val padded = unsigned.copyOfRange(0, cd) + ByteArray(pad) + unsigned.copyOfRange(cd, unsigned.size)
        ByteBuffer.wrap(padded).order(ByteOrder.LITTLE_ENDIAN).putInt(padded.size - 6, cd + pad)
        require(stripped.contentEquals(unsigned) || stripped.contentEquals(padded)) {''')
# Keep app/service release identity identical; API protocol and companion contract stay pinned.
build=mgr/"build.gradle.kts"
replace(build,'versionCode = rootProject.extra["versionCode"] as Int',f'versionCode = {EDGE_VERSION_CODE}')
replace(build,'versionName = rootProject.extra["versionName"] as String',f'versionName = "{EDGE_VERSION_NAME}"')
replace(build,'implementation(project(":shizuku-compat"))','implementation(project(":edgeswitch-ui"))')
server_build=ENGINE/"server/build.gradle.kts"
replace(server_build,'${rootProject.extra["versionName"]}',EDGE_VERSION_NAME)
replace(server_build,'${rootProject.extra["versionCode"]}',str(EDGE_VERSION_CODE))

# No shrink during the first integration: preserve dynamically loaded user services and native class names.
replace(build,'isMinifyEnabled = true','isMinifyEnabled = false')
replace(build,'isShrinkResources = true','isShrinkResources = false')
# Keep stable target SDK (compile SDK 37 is needed by the pinned engine, which has SDK 37 compatibility code).
replace(build,'applicationId = "'+PACKAGE+'"','applicationId = "'+PACKAGE+'"\n        minSdk = 28\n        targetSdk = 36')
replace(ENGINE/"settings.gradle.kts",'include(":server", ":starter", ":shell", ":manager", ":common", ":compat", ":probe")',
        'include(":server", ":starter", ":shell", ":manager", ":common", ":compat", ":probe", ":edgeswitch-ui")')
# Use our signing identity in both APKs. Test debug build uses the same debug certificate for both.
replace(compat/"build.gradle.kts",'versionName = rootProject.extra["versionName"] as String','versionName = "1.0.70"')
# Copy EdgeSwitch's 272 Java files, existing resources, and manifest as a library, unchanged apart
# from packaging and distinct theme name. No new external permissions are granted automatically.
ui=ENGINE/"edgeswitch-ui"
shutil.copytree(ROOT/"src/main",ui/"src/main")
manifest=ui/"src/main/AndroidManifest.xml"
tree=ET.parse(manifest); root=tree.getroot()
for attr in ["package", ANDROID+"versionCode", ANDROID+"versionName"]: root.attrib.pop(attr,None)
uses=root.find("uses-sdk")
if uses is not None: root.remove(uses)
app=root.find("application")
for child in app:
    name=child.get(ANDROID+"name","")
    if name.startswith("."): child.set(ANDROID+"name",PACKAGE+name)
    if child.tag=="activity" and ANDROID+"theme" not in child.attrib: child.set(ANDROID+"theme","@style/EdgeSwitchAppTheme")
    if child.get(ANDROID+"name")=="rikka.shizuku.ShizukuProvider":
        child.set(ANDROID+"name", PACKAGE+".EmbeddedShizukuProvider")
for attr in list(app.attrib): del app.attrib[attr]
# Standalone client provider's metadata/permissions intentionally remain present.
tree.write(manifest,encoding="utf-8",xml_declaration=True)
for p in (ui/"src/main/res").rglob("*.xml"):
    s=p.read_text(); s=s.replace('name="AppTheme"','name="EdgeSwitchAppTheme"').replace('@style/AppTheme','@style/EdgeSwitchAppTheme')
    p.write_text(s)
# Existing app resources are namespaced to the library. PackageManager still reports the original app id.
(ui/"build.gradle.kts").write_text('''
plugins { id("com.android.library") }
android {
    namespace = "za.co.edgeswitch.sidebar"
    defaultConfig { minSdk = 28 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
}
dependencies {
    api(project(":aidl"))
    api(project(":shared"))
    api(files("libs/shizuku-api.jar", "libs/shizuku-provider.jar", "libs/dhizuku.jar", "libs/zxing.jar", "libs/onnxruntime.jar"))
    implementation("androidx.annotation:annotation:1.3.0")
}
''')
# Avoid duplicate Shizuku classes: upstream server uses its pinned AIDL and shared constants;
# existing client API/provider bytecode remain exactly 13.1.5. Its BinderContainer is wire compatible.
lib=ui/"libs"; lib.mkdir()
shizuku_sums={line.split()[1].lstrip("*"):line.split()[0] for line in (ROOT/"third-party/shizuku/13.1.5.sha256").read_text().splitlines() if line.strip()}
for mod in ("api","provider"):
    dest=lib/(mod+".aar")
    get_file("https://repo.maven.apache.org/maven2/dev/rikka/shizuku/"+mod+"/13.1.5/"+mod+"-13.1.5.aar",dest,shizuku_sums[mod+".aar"])
    with zipfile.ZipFile(dest) as z: (lib/("shizuku-"+mod+".jar")).write_bytes(z.read("classes.jar"))
    dest.unlink()
dest=lib/"dhizuku.aar"
get_file("https://repo.maven.apache.org/maven2/io/github/iamr0s/Dhizuku-API/2.8.0/Dhizuku-API-2.8.0.aar",dest,(ROOT/"third-party/dhizuku/2.8.0.sha256").read_text().split()[0])
with zipfile.ZipFile(dest) as z: (lib/"dhizuku.jar").write_bytes(z.read("classes.jar"))
dest.unlink()
get_file("https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar",lib/"zxing.jar",(ROOT/"third-party/zxing/3.5.3.sha256").read_text().split()[0])
# Optional semantic search runtime (no model or native session loaded until opted in).
ort=lib/"ort.aar"
get_file("https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/onnxruntime-android-1.22.0.aar",ort,(ROOT/"third-party/onnxruntime/1.22.0.sha256").read_text().split()[0])
with zipfile.ZipFile(ort) as z:
    (lib/"onnxruntime.jar").write_bytes(z.read("classes.jar"))
    for name in z.namelist():
        if name.startswith("jni/") and name.endswith(".so"):
            target=ui/"src/main/jniLibs"/name.removeprefix("jni/")
            target.parent.mkdir(parents=True,exist_ok=True)
            target.write_bytes(z.read(name))
ort.unlink()
licenses=ui/"src/main/assets/licenses";licenses.mkdir(parents=True,exist_ok=True)
shutil.copy2(ROOT/"RELEASES.md",ui/"src/main/assets/edgeswitch-releases.md")
shutil.copy2(ROOT/"docs/public-release-history.md",ui/"src/main/assets/edgeswitch-public-releases.md")
for name in ("LICENSE","ThirdPartyNotices.txt"):
    shutil.copy2(ROOT/"third-party/onnxruntime"/name,licenses/("onnxruntime-"+name))
# Default launcher remains EdgeSwitch, never the engine's dashboard. Existing activities keep theme.
mp=mgr/"src/main/AndroidManifest.xml"; mt=ET.parse(mp); mr=mt.getroot(); ma=mr.find("application")
ma.set(ANDROID+"label","EdgeSwitch"); ma.set(ANDROID+"icon","@drawable/ic_sidebar")
ma.set(ANDROID+"allowBackup","false"); ma.attrib.pop(ANDROID+"banner",None)
ma.attrib.pop(ANDROID+"dataExtractionRules",None); ma.attrib.pop(ANDROID+"fullBackupContent",None)
ma.set(ANDROID+"directBootAware","false")
# Retain the existing external Shizuku API uses-permission (the stock manager stays supported).
for el in mr.findall("uses-permission"):
    if el.get(ANDROID+"name")=="moe.shizuku.manager.permission.API_V23": mr.remove(el)
for el in list(ma):
    n=el.get(ANDROID+"name","")
    # The privileged SDK permits only ONE endpoint per process. Isolate the optional manager UI and
    # native API in :engine; the original sidebar and Shizuku legacy client stay in the default process.
    if el.tag in ("activity","service","receiver","provider"):
        el.set(ANDROID+"process",":engine")
    # Do not even instantiate the optional process for binder requests or
    # package updates on installations that have not enabled the engine.
    if n in (".receiver.BinderRequestReceiver",".receiver.PackageReplacedReceiver",".PorterManagerProvider"):
        el.set(ANDROID+"enabled","false")
    if n==".MainActivity":
        el.set(ANDROID+"exported","false")
        el.attrib.pop(ANDROID+"banner",None)
        for f in el.findall("intent-filter"): el.remove(f)
    if n in (".receiver.ManualStartReceiver",".receiver.ManualStopReceiver",".adb.AdbPairingAccessibilityService"):
        el.set(ANDROID+"exported","false") if n!=".adb.AdbPairingAccessibilityService" else None
        el.set(ANDROID+"enabled","false")
# Only these privileged endpoints are exported; preserve upstream caller checks and OS permission.
ma.append(ET.Element("activity",{ANDROID+"name":".EdgeSwitchEngineEntry",ANDROID+"exported":"true",ANDROID+"permission":PACKAGE+".engine.permission.MANAGER",ANDROID+"process":":engine"}))
# WorkManager is only needed by the optional manager. Remove its startup initializer; lazily
# initialize it in the engine process with Configuration.Provider. Run its jobs/receivers there.
startup=ET.Element("provider",{ANDROID+"name":"androidx.startup.InitializationProvider",ANDROID+"authorities":PACKAGE+".androidx-startup",ANDROID+"exported":"false",TOOLS+"node":"merge"})
startup.append(ET.Element("meta-data",{ANDROID+"name":"androidx.work.WorkManagerInitializer",TOOLS+"node":"remove"}))
ma.append(startup)
work_components={
    "service": ["androidx.work.impl.background.systemalarm.SystemAlarmService","androidx.work.impl.background.systemjob.SystemJobService"],
    "receiver": ["androidx.work.impl.utils.ForceStopRunnable$BroadcastReceiver",
                 "androidx.work.impl.background.systemalarm.ConstraintProxy$BatteryChargingProxy",
                 "androidx.work.impl.background.systemalarm.ConstraintProxy$BatteryNotLowProxy",
                 "androidx.work.impl.background.systemalarm.ConstraintProxy$StorageNotLowProxy",
                 "androidx.work.impl.background.systemalarm.ConstraintProxy$NetworkStateProxy",
                 "androidx.work.impl.background.systemalarm.RescheduleReceiver",
                 "androidx.work.impl.background.systemalarm.ConstraintProxyUpdateReceiver",
                 "androidx.work.impl.diagnostics.DiagnosticsReceiver"]
}
for tag,names in work_components.items():
    for name in names: ma.append(ET.Element(tag,{ANDROID+"name":name,ANDROID+"process":":engine"}))
mt.write(mp,encoding="utf-8",xml_declaration=True)
# Independent signed bridge may open the engine dashboard, but ordinary apps cannot reach
# that entry directly. The bridge still requests no shell/system privilege of its own.
cmp=compat/"src/main/AndroidManifest.xml"
ct=ET.parse(cmp); cr=ct.getroot()
cr.insert(0,ET.Element("uses-permission",{ANDROID+"name":PACKAGE+".engine.permission.MANAGER"}))
ct.write(cmp,encoding="utf-8",xml_declaration=True)
replace(compat/"src/main/java/eu/darken/porter/compat/OpenPorterActivity.kt",
        "packageManager.getLaunchIntentForPackage(PorterIdentity.PACKAGE)",
        'android.content.Intent().setClassName(PorterIdentity.PACKAGE, "eu.darken.porter.manager.EdgeSwitchEngineEntry")')

# Strip restricted images from both modules, substitute the user's existing EdgeSwitch vector.
icon=ROOT/"src/main/res/drawable/ic_sidebar.xml"
for module in (mgr,compat):
    res=module/"src/main/res"; names=set()
    for p in list(res.glob("drawable*/*")):
        if p.suffix.lower() in (".png",".webp",".jpg") or p.stem in ("ic_launcher","ic_porter"):
            names.add(p.stem); p.unlink()
    (res/"drawable").mkdir(exist_ok=True)
    for name in names: shutil.copyfile(icon,res/"drawable"/(name+".xml"))
    # Use our explicit app branding in the UI; legitimate upstream attribution remains in notices.
    for p in res.glob("values*/strings.xml"):
        s=p.read_text()
        s=re.sub(r">([^<]*)<",lambda m:">"+re.sub(r"\bPorter\b","EdgeSwitch Engine",m.group(1))+"<",s)
        if module == mgr:
            # Existing Shizuku is never removed or imported automatically.
            copy = {
                "compat_conflict_description": "An existing Shizuku installation uses the same Android package name. Keep it, or remove it manually if you decide to use EdgeSwitch Engine with apps that only support Shizuku. Approve those apps again after installation.",
                "onboarding_shizuku_replace": "Apps that only support Shizuku can connect through the optional EdgeSwitch compatibility app. If another Shizuku is installed, you can choose to keep it or change manually later under Settings → Shizuku compatibility.",
                "compat_about_details_access": "You decide which apps have access in EdgeSwitch Engine. Access approvals from another Shizuku installation are not imported automatically.",
                "compat_conflict_remove_first": "To switch from %1$s, stop it and uninstall it manually, then return here to install EdgeSwitch Engine Compatibility.",
                "compat_restart_required": "Android needs a restart before it can install EdgeSwitch Engine Compatibility. Restart your device, start the engine, and tap Install automatically."
            }
            for name, wording in copy.items():
                expression = r'<string name="' + name + r'"[^>]*>.*?</string>'
                if p.parent.name == "values":
                    s, count = re.subn(expression, lambda _: '<string name="' + name + '">' + wording + '</string>', s, flags=re.S)
                    if count != 1: raise RuntimeError("Missing expected resource: " + name)
                else:
                    s = re.sub(expression, "", s, flags=re.S)
        p.write_text(s)
# Disable automatic import/removal of any installed third-party manager: the compatibility
# UI can install our companion if absent, but foreign-package replacement is a user-managed step.
cp=main/"compatibility/CompatibilityRepository.kt"
replace(cp,'val replaceable = status == Status.CONFLICT && running && supported && primaryUser && !otherUsers',
        'val replaceable = false && status == Status.CONFLICT && running && supported && primaryUser && !otherUsers')
# D8 release-mode generated invalid register typing when the caught
# NoSuchMethodError was forwarded as a fourth reflection argument. Android 16
# rejected the entire class before even running its normal package lookup.
# Keep the exact direct native call, exact typed reflection fallback and
# original exception policy; do not pass the optional suppressed cause.
compat17=server/"util/Android17Compat.kt"
replace(compat17,
        '        } catch (e: NoSuchMethodError) {\n            return getPackageInfoByReflection(packageName, flags, userId, e)',
        '        } catch (_: NoSuchMethodError) {\n            return getPackageInfoByReflection(packageName, flags, userId)')
replace(compat17,
        'private fun getPackageInfoByReflection(packageName: String, flags: Long, userId: Int, cause: NoSuchMethodError): PackageInfo?',
        'private fun getPackageInfoByReflection(packageName: String, flags: Long, userId: Int): PackageInfo?')
replace(compat17,'            failure.addSuppressed(cause)\n','')
# Keep the strict manager identity check and make lookup failures diagnosable
# in production (the upstream warning only prints the generic result state).
replace(server/"PorterServer.kt",
        'LOGGER.w("manager app is %s in user 0, exiting...", manager.state)',
        'LOGGER.w("manager app is %s in user 0, exiting...", manager.state)\n                if (manager.cause != null) android.util.Log.e("EdgeSwitchEngine", "Manager identity lookup failed", manager.cause)')
# Do not force-stop the entire EdgeSwitch app when the engine's manager binder delivery fails.
replace(server/"PorterServer.kt",'ActivityManagerApis.forceStopPackageNoThrow(MANAGER_APPLICATION_ID, userId)',
        '// EdgeSwitch sidebar must not be force-stopped on a delivery retry.')
# Pass the standard legacy Binder to our own protected provider regardless of the optional
# compatibility companion; external apps are still gated by the signed companion and permissions.
replace(server/"PorterServer.kt",'sendBinderToManager(porterEndpoint, MANAGER_USER_ID)',
        'sendBinderToManager(porterEndpoint, MANAGER_USER_ID)\n        sendBinderToUserApp(ClientRouting.Wire.SHIZUKU, endpoint, MANAGER_APPLICATION_ID, MANAGER_USER_ID)')
replace(server/"BinderSender.kt",'PorterServer.sendBinderToManager(porterBinder, userId)',
        'PorterServer.sendBinderToManager(porterBinder, userId)\n                    PorterServer.sendBinderToUserApp(ClientRouting.Wire.SHIZUKU, shizukuBinder, packageName, userId)')
# A cold :engine manager provider can lack its native Porter server binder while the
# already authorized own app process and shell server survive (verified Android 12/12L).
# Before the approved user-service start command is returned, confirm the
# manager provider readiness once on the existing start executor. This is delivery
# of the existing native endpoint only, never a new client grant or token bypass.
us=server/"ShizukuUserServiceManager.kt"
replace(us,"    /** One live record and the identity it was created for. */",'''    // Installed at bootstrap before the first authorized user-service bind.
    @Volatile private var prepareManagerBinder: ((() -> Boolean) -> Boolean)? = null
    private val prepareLog = rikka.shizuku.server.util.Logger("PorterNativePrepare")

    fun setManagerBinderPreparation(callback: (() -> Boolean) -> Boolean) {
        check(prepareManagerBinder == null)
        prepareManagerBinder = callback
    }

    // Use the upstream manager's actual token index under its monitor, not
    // Java/Kotlin reference equality of an identity snapshot. Still require
    // the exact recorded signer, package, appId and caller of this live start.
    private fun approvedRecordStillLive(
        record: UserServiceRecord, identity: PackageIdentity.Identity,
        packageName: String, callingUid: Int, token: String,
    ): Boolean = synchronized(this) {
        if (record.isRemoved) {
            prepareLog.w("Native preparation refused: record removed")
            return@synchronized false
        }
        if (!record.starting || record.service != null) {
            prepareLog.w("Native preparation refused: record not starting or already attached")
            return@synchronized false
        }
        if (record.token != token || !isUserServiceTokenLive(token)) {
            prepareLog.w("Native preparation refused: upstream launch token no longer live")
            return@synchronized false
        }
        if (record.ownerUid != callingUid || identity.packageName != packageName ||
            identity.appId != UserHandleCompat.getAppId(callingUid)) {
            prepareLog.w("Native preparation refused: record owner changed")
            return@synchronized false
        }
        val current = hostIdentities[record] ?: run {
            prepareLog.w("Native preparation refused: recorded installation identity absent")
            return@synchronized false
        }
        if (current.packageName != identity.packageName || current.appId != identity.appId ||
            current.signerDigests != identity.signerDigests) {
            prepareLog.w("Native preparation refused: recorded installation signer changed")
            return@synchronized false
        }
        if (current !== identity) prepareLog.i("Native preparation: exact semantic identity confirmed despite different object reference")
        // The existing EdgeSwitch compatibility-toggle.patch deliberately
        // pauses EXTERNAL client access while retaining only exact signed
        // manager-host records. Use its original actual publish gate, after
        // canonical live-token/record checks; do not invent another exemption.
        if (!allowsPublish(token)) {
            prepareLog.w("Native preparation refused: existing publish authorization denied")
            return@synchronized false
        }
        if (accessPaused) prepareLog.i("Native preparation: existing exact manager-host authorization confirmed while external access paused")
        true
    }

    private fun launchStillLive(
        record: UserServiceRecord, identity: PackageIdentity.Identity,
        packageName: String, callingUid: Int, token: String,
    ): Boolean {
        if (!approvedRecordStillLive(record, identity, packageName, callingUid, token)) return false
        return try {
            val userId = UserHandleCompat.getUserId(callingUid)
            val info = Android17Compat.getPackageInfoOrThrow(packageName, PackageIdentity.lookupFlags(), userId)
            val app = info?.applicationInfo ?: run {
                prepareLog.w("Native preparation refused: client installation unavailable")
                return false
            }
            if (app.uid != callingUid || !identity.matches(PackageIdentity.classify(info, userId).observed)) {
                prepareLog.w("Native preparation refused: client installation identity changed")
                return false
            }
            if (!app.enabled || (app.flags and android.content.pm.ApplicationInfo.FLAG_STOPPED) != 0) {
                prepareLog.w("Native preparation refused: client disabled or deliberately stopped")
                return false
            }
            approvedRecordStillLive(record, identity, packageName, callingUid, token)
        } catch (_: Exception) {
            prepareLog.w("Native preparation refused: client identity lookup unavailable")
            false
        }
    }

    /** One live record and the identity it was created for. */''')
replace(us,'''        return ServiceStarter.commandForUserService(
            appProcess,
            managerApk(reconciler.managerBaseline),
            PorterServer.MANAGER_APPLICATION_ID,
            token, packageName, classname, processNameSuffix, callingUid, identity.signerDigests, debug,
        )''','''        // Both the approved host identity and the current manager APK baseline
        // have been checked before arranging the native endpoint readiness.
        val command = ServiceStarter.commandForUserService(
            appProcess,
            managerApk(reconciler.managerBaseline),
            PorterServer.MANAGER_APPLICATION_ID,
            token, packageName, classname, processNameSuffix, callingUid, identity.signerDigests, debug,
        )
        // The pinned user-service manager calls this on its existing start
        // executor, outside the record monitor. Confirm the endpoint before
        // spawning the starter; an asynchronous main-handler post can arrive
        // too late or silently fail. The starter still validates its own token.
        val prepare = prepareManagerBinder ?: throw SecurityException("Native manager preparation unavailable")
        if (!prepare { launchStillLive(record, identity, packageName, callingUid, token) })
            throw SecurityException("Native manager binder could not be confirmed")
        return command''')
replace(server/"PorterServer.kt",'''    companion object {

        const val MANAGER_APPLICATION_ID: String = PorterProtocol.MANAGER_APPLICATION_ID''','''    private fun managerCanReceivePreparedBinder(): Boolean {
        return try {
            if (!isManagerInstallation(managerAppId)) {
                LOGGER.w("Native preparation refused: manager identity changed")
                return false
            }
            val info = Android17Compat.getPackageInfoOrThrow(
                MANAGER_APPLICATION_ID, PackageIdentity.lookupFlags(), MANAGER_USER_ID,
            ) ?: run {
                LOGGER.w("Native preparation refused: manager installation unavailable")
                return false
            }
            val app = info.applicationInfo ?: return false
            val allowed = app.uid == managerAppId && app.enabled &&
                (app.flags and android.content.pm.ApplicationInfo.FLAG_STOPPED) == 0
            if (!allowed) LOGGER.w("Native preparation refused: manager disabled, stopped or different user")
            allowed
        } catch (_: Exception) {
            LOGGER.w("Native preparation refused: manager identity lookup unavailable")
            false
        }
    }

    /** No poll, new grant or token bypass: deliver the existing native endpoint
     * to the exact already-authorized manager provider only if cold/missing. */
    private fun prepareManagerForAuthorizedLaunch(stillLive: () -> Boolean): Boolean {
        if (!stillLive() || !managerCanReceivePreparedBinder()) return false
        val name = MANAGER_APPLICATION_ID + ClientRouting.providerSuffix(ClientRouting.Wire.PORTER)
        var provider: IContentProvider? = null
        try {
            provider = ActivityManagerApis.getContentProviderExternal(name, MANAGER_USER_ID, null, name)
            if (provider == null || !provider.asBinder().pingBinder()) {
                LOGGER.w("Native preparation refused: manager provider unavailable")
                return false
            }
            val reply = IContentProviderCompat.call(
                provider, null, null, name, PorterProtocol.DELIVERY_METHOD_GET_BINDER, null, Bundle(),
            )
            val current = reply?.getBinder(PorterProtocol.DELIVERY_EXTRA_BINDER)
            if (current != null && current.pingBinder()) {
                if (current !== porterEndpoint) {
                    LOGGER.w("Native preparation refused: unexpected live manager endpoint")
                    return false
                }
                return stillLive() && managerCanReceivePreparedBinder()
            }
            // The provider reference is already held. Do not wake or whitelist
            // anything again, and never deliver after a stopped/replaced host.
            if (!stillLive() || !managerCanReceivePreparedBinder()) return false
            val extra = Bundle().apply { putBinder(PorterProtocol.DELIVERY_EXTRA_BINDER, porterEndpoint) }
            IContentProviderCompat.call(
                provider, null, null, name, PorterProtocol.DELIVERY_METHOD_SEND_BINDER, null, extra,
            )
            // Deliver is synchronous. One exact read-back, not a poll, proves
            // the expected existing endpoint really reached the cold provider.
            val verified = IContentProviderCompat.call(
                provider, null, null, name, PorterProtocol.DELIVERY_METHOD_GET_BINDER, null, Bundle(),
            )?.getBinder(PorterProtocol.DELIVERY_EXTRA_BINDER)
            if (verified == null || verified !== porterEndpoint || !verified.pingBinder()) {
                LOGGER.w("Native preparation refused: manager binder delivery not confirmed")
                return false
            }
            if (!stillLive() || !managerCanReceivePreparedBinder()) return false
            LOGGER.i("Prepared native manager binder for a live authorized user-service launch")
            return true
        } catch (tr: Throwable) {
            LOGGER.w(tr, "Native manager binder preparation unavailable; launch validation remains required")
            return false
        } finally {
            if (provider != null) {
                try { ActivityManagerApis.removeContentProviderExternal(name, null) }
                catch (tr: Throwable) { LOGGER.w(tr, "removeContentProviderExternal") }
            }
        }
    }

    companion object {

        const val MANAGER_APPLICATION_ID: String = PorterProtocol.MANAGER_APPLICATION_ID''')
replace(server/"PorterServer.kt",'''            userServiceManager.setReconciler(reconciler)

            BinderSender.register(service.endpoint, service.porterEndpoint)''','''            userServiceManager.setReconciler(reconciler)
            userServiceManager.setManagerBinderPreparation { live ->
                service.prepareManagerForAuthorizedLaunch(live)
            }

            BinderSender.register(service.endpoint, service.porterEndpoint)''')
# The manager already has full permission via its checked installation identity; report it
# to the original Shizuku client so existing EdgeSwitch code does not request itself access.
replace(server/"PorterServer.kt",'reply.remove(BIND_APPLICATION_PERMISSION_GRANTED)',
        'reply.putBoolean(BIND_APPLICATION_PERMISSION_GRANTED, true)')
replace(server/"PorterServer.kt",'method = "sendBinder"',
        'method = if (packageName == MANAGER_APPLICATION_ID) "edgeswitch:sendEmbeddedBinder" else "sendBinder"')
# Separate manager process: the original legacy client can attach in the main process without
# conflicting with Porter's standard one-endpoint-per-process security rule. Keep native and recovery dormant.
appkt=main/"PorterApplication.kt"
s=appkt.read_text()
s=s.replace("class PorterApplication : Application() {", "class PorterApplication : Application(), androidx.work.Configuration.Provider {\n    override val workManagerConfiguration: androidx.work.Configuration get() = androidx.work.Configuration.Builder().setDefaultProcessName(packageName + \":engine\").build()")
start=s.index("        init {")
end=s.index("        lateinit var application",start)
initial=s[start:end]
# Make lazy activation idempotent, and preserve existing user setting on later boots.
initial=initial.replace("        init {","        private fun initializeNative() {",1)
s=s[:start]+initial+'''
        private var engineInitialized = false
        // File existence is cross-process, unlike cached SharedPreferences. Private to this app UID.
        private fun enabledMarker(context: Context) = java.io.File(context.createDeviceProtectedStorageContext().filesDir, "edgeswitch_engine_enabled")
        @JvmStatic fun isEnabled(context: Context): Boolean = enabledMarker(context).isFile
        @JvmStatic fun isEngineProcess(context: Context): Boolean = Application.getProcessName() == context.packageName + ":engine"

        @JvmStatic fun setEngineEndpoints(context: Context, enable: Boolean) {
            val pm = context.packageManager
            val target = if (enable) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                         else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            for (name in listOf("receiver.BinderRequestReceiver", "receiver.PackageReplacedReceiver", "PorterManagerProvider")) {
                val component = android.content.ComponentName(context.packageName, "eu.darken.porter.manager." + name)
                if (pm.getComponentEnabledSetting(component) != target)
                    pm.setComponentEnabledSetting(component, target, android.content.pm.PackageManager.DONT_KILL_APP)
            }
        }
        @JvmStatic fun markDisabled(context: Context) {
            val marker = enabledMarker(context)
            check(!marker.exists() || marker.delete()) { "Could not disable engine" }
            setEngineEndpoints(context, false)
        }
        @JvmStatic @Synchronized fun enableEngine(context: Context) {
            check(isEngineProcess(context)) { "Engine manager runs only in its own process" }
            val marker = enabledMarker(context)
            if (!marker.isFile) {
                marker.parentFile?.mkdirs()
                check(marker.createNewFile() || marker.isFile) { "Could not save engine opt-in" }
            }
            setEngineEndpoints(context, true)
            if (!engineInitialized) {
                initializeNative()
                application.init(context.applicationContext)
                engineInitialized = true
            }
        }

'''+s[end:]
s=s.replace("        init(this)","        if (isEnabled(this)) { if (isEngineProcess(this)) enableEngine(this) else setEngineEndpoints(this, true) }")
appkt.write_text(s)
# Explicit entry: retain external manager if it is alive. User can stop it, then start built-in.
(main/"EdgeSwitchEngineEntry.kt").write_text('''package eu.darken.porter.manager

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import rikka.shizuku.Shizuku
import za.co.edgeswitch.sidebar.EmbeddedShizukuProvider

class EdgeSwitchEngineEntry : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == "za.co.edgeswitch.sidebar.DISABLE_ENGINE") {
            disableEngine()
            return
        }
        if (intent.action == "za.co.edgeswitch.sidebar.ENGINE_RECOVERY" && PorterApplication.isEnabled(this)) {
            configureRecovery()
            return
        }
        // Normal entry checks an active external binder in the sidebar process before launch.
        // This manager process must never attach a second legacy endpoint.
        if (!PorterApplication.isEnabled(this)) {
            AlertDialog.Builder(this).setTitle("Enable built-in privileged engine?")
                .setMessage("The engine uses authorized ADB shell or root access. It can manage apps and other approved Shizuku clients. Wireless debugging pairing or a root grant is still required. No other app receives access without your approval.")
                .setPositiveButton("Enable") { _, _ -> openEngine() }
                .setNegativeButton("Cancel") { _, _ -> finish() }.setOnCancelListener { finish() }.show()
        } else openEngine()
    }
    private fun configureRecovery() {
        val context = applicationContext
        val active = PorterSettings.watchdog && PorterSettings.isStartOnBoot(context)
                && !PorterSettings.wirelessDebuggingOff && !PorterSettings.stopAfterBootStart
        AlertDialog.Builder(this).setTitle("Built-in engine recovery")
            .setMessage((if (active) "Recovery is configured. " else "") +
                "Keep the built-in engine available using its watchdog and start on boot. " +
                "This keeps the existing wireless debugging connection available when Android permits it. " +
                "Android may require you to unlock, connect to a trusted Wi-Fi network or approve debugging again. " +
                "Manual Stop, disabling recovery, and revoking Android debugging remain under your control.")
            .setPositiveButton("Enable recovery") { _, _ ->
                Thread {
                    try {
                        repeat(12) {
                            if (!ServerBinder.isAlive) Thread.sleep(250)
                        }
                        check(ServerBinder.isAlive) { "Start the built-in engine once, then enable recovery." }
                        val mode = PorterSettings.lastLaunchMode
                        check(mode != PorterSettings.LaunchMethod.UNKNOWN) { "The start method is not recorded yet; try again." }
                        if (mode == PorterSettings.LaunchMethod.ADB) {
                            check(context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                "Start the paired engine again so Android can grant the boot recovery permission."
                            }
                        }
                        PorterSettings.setWirelessDebuggingOff(false)
                        PorterSettings.setStopAfterBootStart(false)
                        PorterSettings.setStartOnBoot(context, true)
                        PorterSettings.setWatchdog(context, true)
                        runOnUiThread {
                            android.widget.Toast.makeText(context, "Engine watchdog and boot recovery enabled", android.widget.Toast.LENGTH_LONG).show()
                            finish()
                        }
                    } catch (e: Exception) {
                        runOnUiThread {
                            AlertDialog.Builder(this).setTitle("Recovery needs setup")
                                .setMessage(e.message ?: "Start the paired engine and try again.")
                                .setPositiveButton("Open engine") { _, _ -> openEngine() }
                                .setNegativeButton("Cancel") { _, _ -> finish() }
                                .show()
                        }
                    }
                }.start()
            }
            .setNeutralButton("Engine settings") { _, _ -> openEngine() }
            .setNegativeButton("Cancel") { _, _ -> finish() }.setOnCancelListener { finish() }.show()
    }
    private fun disableEngine() {
        if (!PorterApplication.isEnabled(this)) { finish(); return }
        val context = applicationContext
        val expectedRunning = intent.getBooleanExtra("boundInSidebar", false)
        // No polling while idle. This bounded wait is only for a user-initiated shutdown.
        Thread {
            try {
                if (expectedRunning) {
                    repeat(12) {
                        if (!ServerBinder.isAlive) Thread.sleep(250)
                    }
                    check(ServerBinder.isAlive) { "Open the engine dashboard and stop its service first." }
                }
                // Stop automatic restart paths before stopping the owned server.
                PorterSettings.setWatchdog(context, false)
                PorterSettings.setStartOnBoot(context, false)
                context.stopService(Intent(context, eu.darken.porter.manager.adb.AdbPairingService::class.java))
                androidx.work.WorkManager.getInstance(context).cancelAllWork().result.get(15, java.util.concurrent.TimeUnit.SECONDS)
                val server = ServerBinder.binder.value
                if (server != null && server.pingBinder()) {
                    // Only this manager's verified native endpoint, never the external Shizuku binder.
                    runCatching { eu.darken.porter.manager.authorization.AuthorizationManager.setGlobalAccess(server, false) }
                    eu.darken.porter.manager.service.ServiceStatusRepository.stop(server)
                    repeat(20) { if (server.pingBinder()) Thread.sleep(250) }
                    check(!server.pingBinder()) { "Engine service has not stopped. Try again." }
                }
                PorterApplication.markDisabled(context)
                runOnUiThread {
                    android.widget.Toast.makeText(context, "Built-in engine disabled", android.widget.Toast.LENGTH_SHORT).show()
                    finish()
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        android.os.Process.killProcess(android.os.Process.myPid())
                    }, 300)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    AlertDialog.Builder(this).setTitle("Engine not disabled")
                        .setMessage(e.message ?: "Open the engine dashboard and try stopping it first.")
                        .setPositiveButton("OK") { _, _ -> finish() }.show()
                }
            }
        }.start()
    }
    private fun openEngine() {
        PorterApplication.enableEngine(this)
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
''')
# System/companion entry points do nothing until enablement. The protected provider must
# reject an unexpected starter, otherwise a crafted shell-start bypasses opt-in UI.
p=main/"PorterManagerProvider.kt"
replace(p,'if (extras == null) return null','if (extras == null || context?.let { !PorterApplication.isEnabled(it) } != false) return null')
for rel in ("receiver/BinderRequestReceiver.kt","receiver/BootCompleteReceiver.kt","receiver/PackageReplacedReceiver.kt"):
    p=main/rel; s=p.read_text()
    s=s.replace("override fun onReceive(context: Context, intent: Intent) {","override fun onReceive(context: Context, intent: Intent) {\n        if (!eu.darken.porter.manager.PorterApplication.isEnabled(context)) return",1)
    p.write_text(s)
# Package the original notices and notices for every reused dependency.
assets=mgr/"src/main/assets/licenses"; assets.mkdir(exist_ok=True)
for src,name in [(ENGINE/"LICENSE","porter-Apache-2.0.txt"),(ENGINE/"NOTICE","porter-NOTICE.txt"),(ROOT/"LICENSE","EdgeSwitch-LICENSE.txt"),(ROOT/"NOTICE","EdgeSwitch-NOTICE.txt")]:
    shutil.copyfile(src,assets/name)
for name in ("shizuku","dhizuku","zxing"): shutil.copyfile(ROOT/"third-party"/name/"LICENSE",assets/(name+"-LICENSE.txt"))
run("patch", "-p1", "--batch", "--forward", "-i", str(ROOT/"embedded-engine/compatibility-toggle.patch"), cwd=ENGINE)
print("Prepared pinned EdgeSwitch Engine project:", ENGINE)

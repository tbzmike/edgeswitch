#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set the Android API 36 android.jar as for build.sh}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS as for build.sh}"
if [[ "${TEST_FIXTURES_ONLY:-0}" != 1 ]]; then
    [[ -f build/unsigned.apk && -d build/java ]] || { echo 'Build EdgeSwitch first.' >&2; exit 1; }
else
    mkdir -p build
fi
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
keytool -genkeypair -storetype PKCS12 -keystore "$temp/test.p12" -storepass android \
    -alias test -dname "CN=EdgeSwitch emulator tests" -keyalg RSA -keysize 2048 -validity 30 >/dev/null

sign() {
    "$BUILD_TOOLS/apksigner" sign --ks "$temp/test.p12" --ks-pass pass:android --out "$2" "$1"
    "$BUILD_TOOLS/apksigner" verify "$2"
}

build_test() {
    local manifest=$1 classpath=$2 destination=$3
    shift 3
    rm -rf "$temp/classes" "$temp/dex"
    mkdir -p "$temp/classes" "$temp/dex"
    local fixture_res="$(dirname "$manifest")/res"
    local resources=()
    if [[ -d "$fixture_res" ]]; then
        "$BUILD_TOOLS/aapt2" compile --dir "$fixture_res" -o "$temp/fixture-res.zip"
        resources+=("$temp/fixture-res.zip")
    fi
    "$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$manifest" -o "$temp/resources.apk" "${resources[@]}"
    java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options \
        -classpath "$classpath" -d "$temp/classes" "$@"
    mapfile -t classes < <(find "$temp/classes" -name '*.class' | sort)
    local min_api="${TEST_D8_MIN_API:-35}"
    if [[ "$manifest" == tests/picker-description/AndroidManifest.xml ]]; then min_api=34; fi
    "$BUILD_TOOLS/d8" --min-api "$min_api" --lib "$ANDROID_JAR" --output "$temp/dex" "${classes[@]}"
    python3 - "$temp" <<'PY'
from pathlib import Path
from sys import argv
from zipfile import ZipFile

directory = Path(argv[1])
with ZipFile(directory / 'resources.apk', 'a') as archive:
    for dex in (directory / 'dex').glob('classes*.dex'):
        archive.write(dex, dex.name)
PY
    "$BUILD_TOOLS/zipalign" -f 4 "$temp/resources.apk" "$temp/aligned.apk"
    sign "$temp/aligned.apk" "$destination"
}

if [[ "${TEST_FIXTURES_ONLY:-0}" != 1 ]]; then sign build/unsigned.apk build/emulator-app.apk
elif [[ -n "${TEST_APP_TO_RESIGN:-}" ]]; then sign "$TEST_APP_TO_RESIGN" build/emulator-app.apk
fi
if [[ -n "${TEST_PERF_BASELINE:-}" ]]; then sign "$TEST_PERF_BASELINE" build/emulator-perf-baseline.apk; fi
build_test tests/fixture/src/main/AndroidManifest.xml "$ANDROID_JAR" build/emulator-fixture.apk \
    tests/fixture/src/main/java/za/co/edgeswitch/testfixture/*.java
if [[ "${TEST_SETTINGS_PROBE:-0}" == 1 ]]; then
    build_test tests/settings-probe/src/main/AndroidManifest.xml "$ANDROID_JAR" build/emulator-settings-probe.apk \
        tests/settings-probe/src/main/java/za/co/edgeswitch/settingsprobe/Probe.java
fi
if [[ "${TEST_TEBZA_IR:-0}" == 1 ]]; then
    TEST_D8_MIN_API=28 build_test tests/tebza-ir/fixture/AndroidManifest.xml "$ANDROID_JAR" build/emulator-tebza-fixture.apk tests/tebza-ir/fixture/Routes.java
    TEST_D8_MIN_API=28 build_test tests/tebza-ir/probe/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-tebza-probe.apk tests/tebza-ir/probe/TebzaRouteTest.java
    if [[ -n "${PUBLIC_PULSE_APK:-}" ]]; then
        sign "$PUBLIC_PULSE_APK" build/emulator-tebza-real.apk
        TEST_D8_MIN_API=28 build_test tests/tebza-ir/producer/AndroidManifest.xml "$ANDROID_JAR" build/emulator-tebza-producer.apk tests/tebza-ir/producer/SeedTest.java
    fi
fi
if [[ "${TEST_APP_LOCK:-0}" == 1 ]]; then
    TEST_D8_MIN_API=28 build_test tests/app-lock/fixture/AndroidManifest.xml "$ANDROID_JAR" build/emulator-app-lock-fixture.apk tests/app-lock/fixture/*.java
    TEST_D8_MIN_API=28 build_test tests/app-lock/probe/AndroidManifest.xml "$ANDROID_JAR" build/emulator-app-lock-probe.apk tests/app-lock/probe/LockDeviceTest.java
fi
if [[ "${TEST_CONTACT_AVATARS:-0}" == 1 ]]; then
    build_test tests/contact-index/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-contact-avatars.apk \
        tests/contact-index/ContactIndexDeviceTest.java
fi
if [[ "${TEST_SCREEN_AI:-0}" == 1 ]]; then
    TEST_D8_MIN_API=28 build_test tests/screen-ai/fixture/AndroidManifest.xml "$ANDROID_JAR" build/emulator-screen-ai-fixture.apk \
        tests/screen-ai/fixture/Reader.java
    TEST_D8_MIN_API=28 build_test tests/screen-ai/unlisted/AndroidManifest.xml "$ANDROID_JAR" build/emulator-screen-ai-unlisted.apk \
        tests/screen-ai/fixture/Reader.java
    TEST_D8_MIN_API=28 build_test tests/screen-ai/AndroidManifest.xml "$ANDROID_JAR" build/emulator-screen-ai-probe.apk \
        tests/screen-ai/ScreenAiProbe.java tests/screen-ai/ScreenAiRegistrationProbe.java
fi
if [[ "${TEST_SCREEN_AI_CLOUD:-0}" == 1 ]]; then
    printf %s android > "$temp/cloud-test-password"
    SIGNING_KEYSTORE="$temp/test.p12" SIGNING_PASSWORD_FILE="$temp/cloud-test-password" SIGNING_ALIAS=test \
        bash tests/screen-ai-cloud/build-device.sh
fi
if [[ "${TEST_AUTO_ENROLL:-0}" == 1 ]]; then
    mkdir -p build/auto-enroll-fixtures
    enroll_names=(live home after offline)
    if [[ "${TEST_INDEPENDENT_ENROLL:-0}" == 1 ]]; then
        enroll_names+=(lockonly both freezeronly neither)
    fi
    for name in "${enroll_names[@]}"; do
        activity=''
        if [[ "$name" == home ]]; then
            activity='<activity android:name="android.app.Activity" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.HOME"/><category android:name="android.intent.category.DEFAULT"/></intent-filter></activity>'
        elif [[ "$name" == lockonly || "$name" == both || "$name" == freezeronly || "$name" == neither ]]; then
            activity='<activity android:name="android.app.Activity" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity>'
        fi
        cat > "$temp/enroll-manifest.xml" <<EOF
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="za.co.edgeswitch.enrollfixture.$name">
  <uses-sdk android:minSdkVersion="28" android:targetSdkVersion="36"/>
  <application android:label="Auto Enrollment $name" android:hasCode="false">$activity</application>
</manifest>
EOF
        "$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$temp/enroll-manifest.xml" -o "$temp/enroll.apk"
        "$BUILD_TOOLS/zipalign" -f 4 "$temp/enroll.apk" "$temp/enroll-aligned.apk"
        sign "$temp/enroll-aligned.apk" "build/auto-enroll-fixtures/$name.apk"
    done
fi
if [[ "${TEST_EDGE_FRAME_PROFILE:-0}" == 1 ]]; then
    mkdir -p build/profile-fixtures
    # Eight harmless emulator-only packages, 14 genuine exported launcher
    # aliases each. This retains >100 actual app routes with heterogeneous
    # framework icons and labels instead of testing only 100 identical rows.
    for n in $(seq 1 8); do
        python3 - "$n" >"$temp/profile-manifest.xml" <<'PYPROFILE'
import sys
n=int(sys.argv[1])
icons=['ic_menu_camera','ic_menu_call','ic_menu_compass','ic_menu_day','ic_menu_directions',
       'ic_menu_gallery','ic_menu_help','ic_menu_info_details','ic_menu_manage',
       'ic_menu_mapmode','ic_menu_mylocation','ic_menu_search','ic_menu_send','ic_menu_view']
p=f'za.co.edgeswitch.profilefixture.p{n}'
print(f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{p}"><uses-sdk android:minSdkVersion="28" android:targetSdkVersion="36"/><application android:label="Profile sample {n}" android:hasCode="false"><activity android:name="android.app.Activity" android:exported="false"/>')
for i,icon in enumerate(icons,1):
    print(f'<activity-alias android:name=".Launcher{i}" android:label="Profile application {n:02d}-{i:02d}" android:targetActivity="android.app.Activity" android:icon="@android:drawable/{icon}" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity-alias>')
print('</application></manifest>')
PYPROFILE
        "$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$temp/profile-manifest.xml" -o "$temp/profile.apk"
        "$BUILD_TOOLS/zipalign" -f 4 "$temp/profile.apk" "$temp/profile-aligned.apk"
        sign "$temp/profile-aligned.apk" "build/profile-fixtures/profile$n.apk"
    done
fi

if [[ "${TEST_ACCESSIBILITY_KEEPALIVE:-0}" == 1 ]]; then
    TEST_D8_MIN_API=28 build_test tests/accessibility-keep-alive/fixture/AndroidManifest.xml "$ANDROID_JAR" build/emulator-a11y-fixture.apk tests/accessibility-keep-alive/fixture/*.java
    TEST_D8_MIN_API=28 build_test tests/accessibility-keep-alive/keeper/AndroidManifest.xml "$ANDROID_JAR" build/emulator-a11y-keeper.apk tests/accessibility-keep-alive/fixture/First.java
    mkdir -p "$temp/a11y-updated/res"
    cp -R tests/accessibility-keep-alive/fixture/res/. "$temp/a11y-updated/res/"
    sed 's/android:versionCode="1"/android:versionCode="2"/;s/android:versionName="1.0"/android:versionName="2.0"/' tests/accessibility-keep-alive/fixture/AndroidManifest.xml >"$temp/a11y-updated/AndroidManifest.xml"
    TEST_D8_MIN_API=28 build_test "$temp/a11y-updated/AndroidManifest.xml" "$ANDROID_JAR" build/emulator-a11y-fixture-updated.apk tests/accessibility-keep-alive/fixture/*.java

fi
if [[ "${TEST_SAVED_ENABLE:-0}" == 1 ]]; then
    build_test tests/shizuku-runtime/AndroidManifest.xml "$ANDROID_JAR" build/emulator-saved-enable.apk \
        tests/shizuku-runtime/DirectTest.java
fi
if [[ "${TEST_LOCK_INTEGRATION:-0}" == 1 ]]; then
    TEST_D8_MIN_API=28 build_test tests/app-lock-integration/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-app-lock-integration.apk tests/app-lock-integration/AppLockIntegrationDeviceTest.java
fi
if [[ "${TEST_LOCK_CONTROLS:-0}" == 1 ]]; then
    TEST_D8_MIN_API=28 build_test tests/app-lock-controls/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-app-lock-controls.apk tests/app-lock-controls/AppLockControlsDeviceTest.java
fi
if [[ "${TEST_UPDATE_ALERTS:-0}" == 1 ]]; then
    TEST_D8_MIN_API=28 build_test tests/update-alerts/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-update-alerts.apk tests/update-alerts/UpdateAlertDeviceTest.java
fi
if [[ "${TEST_UPDATER:-0}" == 1 ]]; then
    build_test tests/release-updater/AndroidManifest.xml "$ANDROID_JAR" build/emulator-updater.apk \
        tests/release-updater/UpdaterTest.java
fi
if [[ "${TEST_WINDOW_ENGINE:-0}" == 1 ]]; then
    build_test tests/window-engine/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-window-test.apk \
        tests/window-engine/WindowEngineInstrumentation.java
fi

if [[ "${TEST_FREEZER_MANY_APPS:-0}" == 1 ]]; then
    mkdir -p build/freezer-fixtures
    for n in $(seq -w 1 132); do
        cat > "$temp/freezer-manifest.xml" <<EOF
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="za.co.edgeswitch.largefixture.app$n">
  <uses-sdk android:minSdkVersion="28" android:targetSdkVersion="36"/>
  <application android:label="Large freezer $n" android:hasCode="false"/>
</manifest>
EOF
        "$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$temp/freezer-manifest.xml" -o "$temp/large.apk"
        "$BUILD_TOOLS/zipalign" -f 4 "$temp/large.apk" "$temp/large-aligned.apk"
        sign "$temp/large-aligned.apk" "build/freezer-fixtures/app$n.apk"
    done
fi

if [[ "${TEST_BLUETOOTH_MANY_APPS:-0}" == 1 ]]; then
    for n in {1..11}; do
        cat > "$temp/bluetooth-manifest.xml" <<EOF
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="za.co.edgeswitch.btfixture.app$n">
  <uses-sdk android:minSdkVersion="28" android:targetSdkVersion="36"/>
  <application android:label="BT fixture app $n" android:hasCode="false"/>
</manifest>
EOF
        "$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$temp/bluetooth-manifest.xml" -o "$temp/bt.apk"
        "$BUILD_TOOLS/zipalign" -f 4 "$temp/bt.apk" "$temp/bt-aligned.apk"
        sign "$temp/bt-aligned.apk" "build/bluetooth-fixture-$n.apk"
    done
fi

if [[ "${TEST_HANDOFF_RULES:-0}" == 1 ]]; then
    "$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest tests/handoff-helper/AndroidManifest.xml -o "$temp/handoff-helper.apk"
    "$BUILD_TOOLS/zipalign" -f 4 "$temp/handoff-helper.apk" "$temp/handoff-aligned.apk"
    sign "$temp/handoff-aligned.apk" build/emulator-handoff-helper.apk
fi

if [[ "${TEST_FILE_HANDLER:-0}" == 1 ]]; then
    build_test tests/file-handler/src/main/AndroidManifest.xml "$ANDROID_JAR" build/emulator-file-handler.apk \
        tests/file-handler/src/main/java/za/co/edgeswitch/filehandler/*.java
fi

if [[ "${TEST_FREEZE_UNDO:-0}" == 1 ]]; then
    build_test tests/freezer-undo/AndroidManifest.xml "$ANDROID_JAR" build/emulator-freeze-undo.apk \
        tests/freezer-undo/FreezeUndoInstrumentation.java
fi

if [[ "${TEST_DRAG_FREEZE:-0}" == 1 ]]; then
    build_test tests/auto-freeze/fixture/AndroidManifest.xml "$ANDROID_JAR" build/emulator-drag-fixture.apk \
        tests/auto-freeze/fixture/StubActivity.java
fi

if [[ "${TEST_PANEL_ENTRANCE:-0}" == 1 ]]; then
    build_test tests/panel-entrance/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-panel-entrance.apk \
        tests/panel-entrance/PanelEntranceInstrumentation.java tests/panel-entrance/SidebarIdleInstrumentation.java \
        tests/panel-entrance/RunningRecentsInstrumentation.java tests/panel-entrance/BluetoothProfileSettingsInstrumentation.java
fi
if [[ "${TEST_PICKER_DESCRIPTION:-0}" == 1 ]]; then
    build_test tests/picker-description/AndroidManifest.xml "$ANDROID_JAR:build/java:build/onnxruntime/onnxruntime.jar" build/emulator-picker-description.apk \
        tests/picker-description/*Instrumentation.java
fi
if [[ "${TEST_PORTABLE_SPLIT:-0}" == 1 ]]; then
    if [[ "${TEST_HOME_FIXTURE:-0}" == 1 ]]; then
        build_test tests/split-home-fixture/AndroidManifest.xml "$ANDROID_JAR" build/emulator-home-fixture.apk \
            tests/split-home-fixture/Home.java
    fi
    build_test tests/split-portable-fixture/AndroidManifest.xml "$ANDROID_JAR" build/emulator-split-fixture.apk \
        tests/split-portable-fixture/Second.java
fi

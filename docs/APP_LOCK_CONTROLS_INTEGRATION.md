# App Lock optional controls
Merge the independent source files and include these entries in the existing application manifest (no additional Android permissions are needed):

```xml
<activity android:name=".AppLockControlsActivity" android:exported="false"/>
<service android:name=".AppLockTileService" android:label="App Lock" android:icon="@android:drawable/ic_lock_lock"
    android:permission="android.permission.BIND_QUICK_SETTINGS_TILE" android:exported="true">
    <intent-filter><action android:name="android.service.quicksettings.action.QS_TILE"/></intent-filter>
</service>
<receiver android:name=".AppLockWidget" android:label="App Lock controls" android:exported="false">
    <intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter>
    <meta-data android:name="android.appwidget.provider" android:resource="@xml/app_lock_widget_info"/>
</receiver>
```

App Lock settings: add a secure controls button targeting `new Intent(this, AppLockControlsActivity.class)`. The destination authenticates the owner before revealing state/history, and reauthenticates before changes.

Service integration:
- Register `AppLockControls.setStateListener(this::suspensionChanged)` on connection and unregister at destruction. A state change (start, expiry, explicit resume, screen off) reevaluates actual protected foreground; invalidate old grants/gate as appropriate. A scheduled once-only expiry is triggered in RAM, never a poller.
- Call `AppLockControls.setProtectionAvailable(...)` on connection, config change and loss, using configured active rules and working detector status, **not** including suspension. Clear suspension any time master is disabled or rule set changes.
- `AppLockControls.suspended(context)` must be honored for both foreground gates and known launch preflight; do not let preview visibility change unless independently authorized by existing policy.
- Screen-off event: `AppLockControls.clearSuspension()`; it also observes this event with a temporary receiver only while suspended.
- `AppLockControls.record(context, packageId, "success" | "cancel" | "unavailable" | "failed")` at final authentication outcomes. Never pass screen data or names from nodes. The control itself writes local suspended/resumed metadata.
- On service teardown call `setProtectionAvailable(false)` and `setStateListener(null)` to ensure fail-closed suspension state.
- No process persistence of suspension; app stop/reboot clears it. Authentication delegates to existing OS-native `FreezerDeviceAuth`. Device credential state must remain secure and currently unlocked.

Limitations: the tile and widget are secure shortcuts, never direct toggles; no status is disclosed on their surfaces. Android/OEM can remove service, prevent background starts or disable accessibility. No fake system dialogs, camera data, or third-party private notifications are collected here. An Android app cannot guarantee anti-force-stop or uninstall; report detector availability and test physical ROMs separately.

## Runtime fixture
Include the following in `tests/build-test-apks.sh` beside other fixture branches (same test signer as build/emulator-app.apk):
```bash
if [[ "${TEST_LOCK_CONTROLS:-0}" == 1 ]]; then
    TEST_D8_MIN_API=28 build_test tests/app-lock-controls/AndroidManifest.xml "$ANDROID_JAR:build/java" build/emulator-app-lock-controls.apk tests/app-lock-controls/AppLockControlsDeviceTest.java
fi
```
Run `TEST_LOCK_CONTROLS=1` while preparing re-signed exact candidate fixture and run `bash tests/app-lock-controls-device.sh` on Android 14 and/or 16 Google APIs emulator. This tests native credential entry/cancellation, receiver exposure, secure UI, suspension with screen-off and callback, private bounded history, actual Quick Settings tile click, and launcher pin+click widget. It intentionally fails if the actual emulator launcher cannot pin widgets or statusbar cannot click the tile; do not report an unverified path as passing. The fixture simulates detection availability, so separate core tests still need to exercise actual AppLockService and gate behavior.

On the integrated candidate (only when AppLockBackupActivity is present), set `TEST_APP_LOCK_BACKUP=1 bash tests/app-lock-controls-device.sh`; include build/emulator-fixture.apk. The extra path verifies nonexported secure backup UI, native authentication cancellation before SAF, actual authenticated export to Downloads, actual import from Downloads with second auth and third confirmation auth, final cancellation, eligibility filtering and preservation of existing rules/options and master/mode. Standalone controls CI leaves this optional flag off.

Use `TEST_APP_LOCK_BACKUP_ONLY=1 bash tests/app-lock-controls-device.sh` in a separate emulator job to run only the integrated backup fixture even if the launcher/tile is unsupported. This is the preferred separate regression group.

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

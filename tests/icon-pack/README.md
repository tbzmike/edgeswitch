# Icon pack verification

Run `bash tests/icon-pack/test-host.sh` from the source root for mapping tests.

After the normal build, use `bash tests/icon-pack/build-device.sh` (same SDK variables)
to create disposable, test-signed APKs. Use a fresh Android 16 emulator, not your daily
phone, since the disposable target APK does not share the production signing key.

```sh
adb install build/icon-pack-device/edgeswitch-test.apk
adb install build/icon-pack-device/fixture.apk
adb install build/icon-pack-device/test.apk
adb shell am instrument -w za.co.edgeswitch.iconstest/.IconPackDeviceTest
```

The fixture exposes an ADW theme action but no launcher entry. The instrumented test
opens the icon pack screen from EdgeSwitch Settings, picks the fixture, verifies
component icons and unmapped-app fallback, then switches back to System icons.

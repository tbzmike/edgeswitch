# Backup & restore smoke test

Use a **disposable Android 16 emulator**, not a phone with real EdgeSwitch data.
This test replaces its settings and creates, then removes, a JSON file in the
emulator's Downloads.

Build EdgeSwitch first. With the same `ANDROID_JAR`, `BUILD_TOOLS`, signing
keystore and signing password-file exports used for that build:

```sh
bash tests/backup/build.sh
adb install -r --no-incremental build/EdgeSwitch-0.1.17.apk
adb install -r --no-incremental build/backup-test.apk
adb shell am instrument -w -r za.co.edgeswitch.backuptest/za.co.edgeswitch.sidebar.BackupTest
```

The test uses the actual Settings control, backup screen buttons, and restore
confirmation. It intercepts Android's document-picker request and supplies an
app-owned MediaStore Downloads document URI as the picker result. The export
and restore then exercise real Android content streams and SharedPreferences.
It tests cancellation, replacement, malformed and oversized backup rejection,
recovery from an interrupted restore, and preserved settings/tag/pin/recent
values. It does not verify the visual appearance of a particular ROM's document
picker, shortcuts owned by the Android launcher, or permission prompts.

# EdgeSwitch 0.1.5

A native, standalone Android sidebar. It does not replace the default launcher.

## Features
- Material 3 Expressive-inspired layout, segmented controls, grouped rows, and dynamic light and dark colors from Android 14 onward. Older Android versions use a built-in light or dark palette.
- The sidebar slides in from either edge and settles with a short spring. Controls respond to taps; motion stops when the transition finishes. **Reduce motion** in EdgeSwitch disables its custom motion. The app also honors Android's animator setting.
- No third-party libraries or extra permissions for appearance or motion.

## On the phone
1. Install the signed APK and open EdgeSwitch.
2. Tap **Allow display over other apps**. In Android Settings, pick EdgeSwitch and allow it.
3. Return to EdgeSwitch and tap **Start sidebar**. The small colored handle appears on the right by default. You can move it to the left from the app.
4. Tap the handle and type in **Search apps & settings** to search enabled and disabled apps by name or package, or open matching Android Settings screens. The **Settings** tab lists shortcuts supported on your phone. Try “WiFi networks”, “Bluetooth”, “NFC”, “app settings”, or “app info WhatsApp”. Clear the query to return to the current tab. Tap an app to open it or hold it to pin it. **Recent** only lists launches initiated from EdgeSwitch.
5. Stop the sidebar from its settings screen or optional notification. The app does not automatically restart after reboot or a forced stop.

Shortcuts open system pages only; they don’t toggle radios, scan networks or devices, or read nearby Wi-Fi names. NFC is shown only when supported. The app skips missing, protected, or non-system destinations.

Android may hide the handle on lock or security-sensitive screens. In **Disabled**, tap an installed app that has a launcher screen. To re-enable it in one tap on subsequent launches, choose **Allow one-tap enable with root** and approve EdgeSwitch in your root manager. Without root, choose **Enable manually in Android Settings**, tap Enable there and return to EdgeSwitch; it then opens the app. You may turn off automatic enable in EdgeSwitch settings. Only the selected app in the current Android profile is changed. Work-policy restrictions and packages without launcher activities are not overridden.

This version switches apps using Android's normal task-launch behavior. It does not create freeform windows or force-stop, unfreeze, or read other apps. Android and the launched app decide whether an existing screen is restored.

There is no internet, accessibility, device usage, or wake-lock permission. A foreground service owns the small visible handle; there is no background polling or periodic update. The app catalog loads on demand. App pins, recent sidebar launches, and settings stay on-device.

## Build from source
The reference build uses OpenJDK 21 with its compiler module, the Android API 36 platform, Android Build Tools 36.0.0, Bash, and Python 3. There are no third-party app dependencies.

```sh
ANDROID_JAR="$ANDROID_HOME/platforms/android-36/android.jar" \
BUILD_TOOLS="$ANDROID_HOME/build-tools/36.0.0" ./build.sh
```

This creates `build/unsigned.apk`. To produce an installable update, set `SIGNING_KEYSTORE`, `SIGNING_PASSWORD_FILE`, and, if necessary, `SIGNING_ALIAS` when invoking the script. The same signing key is needed for an in-place update. Never put a signing key or password in the source ZIP. For matching release builds, leave `ECJ_JAR` unset and use OpenJDK 21, Android Platform 36 revision 2, and Android Build Tools 36.0.0 on Linux. `ECJ_JAR` is supported as a developer fallback but produces a different binary.

## Tests
`tests/AppOrderTest.java` checks pin order, list persistence, and bounded, deduplicated recents. `tests/EnableCommandTest.java` verifies per-profile command scope and strict package-name validation.
`tests/device-smoke.sh` runs on a dedicated Android 16 emulator, never on a personal phone. It uses test-only adb commands to grant overlay permission, interacts with the UI, and checks window ownership and activity state.

Run `ANDROID_JAR=… bash tests/host-checks.sh` for motion, search, routing, recents and launch flag regression checks.

## License

EdgeSwitch source code, metadata, and project artwork are available under the [Apache License, Version 2.0](LICENSE).

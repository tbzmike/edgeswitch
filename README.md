# EdgeSwitch 0.1.10

A native, standalone Android sidebar. It does not replace the default launcher.

## New in 0.1.6
- Hold the handle until it vibrates, then drag. It docks on the nearest edge and remembers its height.
- Press Enter or Go in a non-empty search to open the top result.
- Find more system Settings features, including Developer options when enabled for your profile. Results that open a containing screen say so. EdgeSwitch doesn't use root to navigate Settings or change these settings. On supported ROMs, try “WhatsApp notifications”, “app language WhatsApp”, or “default links Chrome” for an app’s own Settings screen.

## Features
- Material 3 Expressive-inspired layout, segmented controls, grouped rows, and dynamic light and dark colors from Android 14 onward. Older Android versions use a built-in light or dark palette.
- The sidebar slides in from either edge and settles with a short spring. Controls respond to taps; motion stops when the transition finishes. **Reduce motion** in EdgeSwitch disables its custom motion. The app also honors Android's animator setting.
- No third-party libraries or extra permissions for appearance or motion.

## On the phone
1. Install the signed APK and open EdgeSwitch.
2. Tap **Allow display over other apps**. In Android Settings, pick EdgeSwitch and allow it.
3. Return to EdgeSwitch and tap **Start sidebar**. The small colored handle appears on the right by default. You can move it to the left from the app.
4. Tap the handle and type in **Search apps & settings** to search enabled and disabled apps by name or package, or open matching Android Settings screens. The **Settings** tab lists shortcuts supported on your phone. Try “WiFi networks”, “Bluetooth”, “NFC”, “app settings”, or “app info WhatsApp”. Clear the query to return to the current tab. Tap an app to open it or hold it to choose Pin, Floating, or Miniature. **Recent** only lists launches initiated from EdgeSwitch.
5. Stop the sidebar from its settings screen or optional notification. The app does not automatically restart after reboot or a forced stop.

Shortcuts open system pages only; they don’t toggle radios, scan networks or devices, or read nearby Wi-Fi names. NFC is shown only when supported. The app skips missing, protected, or non-system destinations.

Android may hide the handle on lock or security-sensitive screens. In **Disabled**, tap an installed app that has a launcher screen. To re-enable it in one tap on subsequent launches, choose **Allow one-tap enable with root** and approve EdgeSwitch in your root manager. Without root, choose **Enable manually in Android Settings**, tap Enable there and return to EdgeSwitch; it then opens the app. You may turn off automatic enable in EdgeSwitch settings. Only the selected app in the current Android profile is changed. Work-policy restrictions and packages without launcher activities are not overridden.

Single tap and Enter open apps fullscreen. Hold an app in the sidebar to open a floating window or live miniature. These modes require Android 15 or 16, ROM support for freeform windows, overlay permission, and root authorization in your root manager. The sidebar can run independently without root.

A live miniature shows the existing app on its own Android virtual display. Tap the miniature to expand it or hold and drag to move it. An expanded live window has drag, resize, minimize, maximize and close controls. Use its keyboard button to bring the same task into a native freeform window, then tap the app’s text field. Multiple miniatures can remain live at once. Android can still reclaim tasks under memory pressure.

Use **Recover floating windows** in EdgeSwitch or **Restore all and stop** in the window controls notification to return managed tasks to the phone display. The window service pauses reconciliation when the screen is locked or off and uses lightweight task reads while previews stay on virtual displays.

## Build from source
The reference build uses OpenJDK 21 with its compiler module, the Android API 36 platform, Android Build Tools 36.0.0, Bash, and Python 3. There are no third-party app dependencies.

```sh
ANDROID_JAR="$ANDROID_HOME/platforms/android-36/android.jar" \
BUILD_TOOLS="$ANDROID_HOME/build-tools/36.0.0" ./build.sh
```

This creates `build/unsigned.apk`. To produce an installable update, set `SIGNING_KEYSTORE`, `SIGNING_PASSWORD_FILE`, and, if necessary, `SIGNING_ALIAS` when invoking the script. The same signing key is needed for an in-place update. Never put a signing key or password in the source ZIP. For matching release builds, leave `ECJ_JAR` unset and use OpenJDK 21, Android Platform 36 revision 2, and Android Build Tools 36.0.0 on Linux. `ECJ_JAR` is supported as a developer fallback but produces a different binary.

## Tests and GitHub Actions

Run `ANDROID_JAR=… bash tests/host-checks.sh` for sidebar routing, search, recents, motion and launch flags. The workflow also runs Smart S task identity and window-frame regression tests. Its API 35 and 36 jobs use disposable Google APIs emulators to test live surface pixels, task and activity retention, gestures, keyboard input, multiple miniatures and the sidebar.

GitHub Actions accepts `EDGESWITCH_KEYSTORE_BASE64` and `EDGESWITCH_KEYSTORE_PASSWORD` repository secrets and an optional `EDGESWITCH_KEY_ALIAS` variable. It verifies the signing certificate against the 0.1.9 APK before attaching a signed update.

## License

The combined EdgeSwitch application includes the GPL-3.0 Smart S Launcher window engine. See [engine provenance and licensing](porting/smart-s-window-engine/PORTING.md) and the [GPL text](porting/smart-s-window-engine/LICENSE). Original EdgeSwitch code carries its [Apache-2.0 license](LICENSE).

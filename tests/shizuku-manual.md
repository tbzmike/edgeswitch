# Shell-mode Shizuku acceptance checks

Use a disposable test app with a launcher activity, not system components.
1. On Android 11 or newer, start current Shizuku via Wireless debugging on a non-rooted phone. Do not authorize root in EdgeSwitch.
2. Disable the test app in Android Settings or use an ADB session on a disposable emulator to set it disabled for the current user. Start the sidebar and select the app in **Disabled**.
3. Press **Allow one-tap enable with Shizuku** and decline. The app must stay disabled and not appear in **Recent**; manual enable must still be offered.
4. Use Shizuku to allow EdgeSwitch, tap the same item and choose Shizuku. Confirm Android enables it, the exact test app comes to the foreground, and **Recent** lists it. Disable it again and verify single tap now enables and opens it without another prompt.
5. Disable it once more. Stop Shizuku and verify EdgeSwitch does not claim it re-enabled. Manual enable still works on return; any root fallback requires separate prior opt-in.
6. With separate root authorization on a supported device, check that normal launches and existing floating/miniature choices are unchanged. Do not grant root or select protected packages solely to run the non-root smoke test.

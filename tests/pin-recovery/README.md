# Exact pinned shortcut recovery

Build the app with its release signer, then run this directory's build.sh with
the same environment as the app build. The APKs are for a disposable Android
test device, not production phones. Install the app, fixture, and test APKs.
Run:

    adb shell am instrument -w -r za.co.edgeswitch.qa019/za.co.edgeswitch.sidebar.PinRecoveryTest

The test freezes and thaws only its own fixture. The ordinary Home launcher is
not switched. It checks a locally saved, captured-style ID without a system pin,
opens the publisher's current public manifest action with its exact URI, checks
recents and tags, and verifies that a missing private ID opens the repair UI
without being silently replaced or removed. This does not assert recovery for a
private action no longer published by the source app.

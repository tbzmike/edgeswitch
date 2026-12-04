# Landscape checks
For the JVM geometry test, compile and run SidebarGeometry.java and SidebarGeometryTest.java.

On a disposable API 29+ emulator with the exact signed app already installed, set the same build environment as `build.sh`, then:

```sh
bash tests/landscape/build.sh
adb shell appops set za.co.edgeswitch.sidebar SYSTEM_ALERT_WINDOW allow
adb shell wm dismiss-keyguard
adb install -r --no-incremental build/landscape-test.apk
adb shell am instrument -w -r za.co.edgeswitch.landscape/za.co.edgeswitch.sidebar.LandscapeTest
```

The instrumentation opens the live handle, enters a query, rotates to landscape, checks the overlay reflows without replacement, confirms the top Refresh action replaces the cached snapshot, and checks that closing, sleep, wake, and reopen neither refresh data nor leave the panel active while the display sleeps.

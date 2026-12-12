# EdgeSwitch Pixel Swipe Bridge 0.2.8

Optional add-on for Pixel Launcher package `com.google.android.apps.nexuslauncher`,
version code 907 (Android 16). EdgeSwitch itself is not replaced.

Disable the previous EdgeSwitch bridge in LSPosed before enabling 0.2.8.
Keep its scope on Pixel Launcher only. Restart Pixel Launcher once after switching.
The change uses a separate add-on ID because the current installed add-on's
signing key could not be confirmed. Keep the older bridge disabled for rollback.

After installation, check repeated slow and quick Home → swipe-up cycles.
Home should close EdgeSwitch, and with the swipe setting off, the drawer should
open normally. A deliberate tap on the search bar should still open EdgeSwitch.
Host regression tests and APK build verification do not substitute for a
real-device LSPosed test.

Build with Android SDK API 36, Build Tools 36.0.0, and the compile-only Xposed API
82 jar, via ANDROID_JAR, BUILD_TOOLS and XPOSED_API_JAR respectively.
Run `bash tests/host-checks.sh` for the pure-Java regression tests.

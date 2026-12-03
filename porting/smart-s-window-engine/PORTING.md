# Smart S Launcher window engine — initial source import

Upstream: https://github.com/tbzmike/smart-s-launcher/tree/a70354f328aadbd2aeed34da51c9b96312b2ea5d

The exact upstream freeform source package and selected tests are imported with their GPL-3.0 license. They are outside the compiled src/main tree pending integration with EdgeSwitch's service, resource and root-transport interfaces. No runtime change is implied. The public EdgeSwitch main is 0.1.5; integration must use the user's newer 0.1.9 source. No APK should be published from this staging import.

Integration requirements:
- Replace the native shrink-based miniature system with LiveBubbleDisplays, FreeformSession and FreeformOverlayService; never run both window managers simultaneously.
- Retain EdgeSwitch's standalone sidebar and catalog. Adapt launcher-only dependencies, settings and home callbacks; do not import its search or history database.
- Preserve exact task/user/component checks, display ownership, resource configuration retention, recovery, input focus, teardown and window-control handoffs.
- Run upstream regression tests and verify runtime behavior on Android 15/16 before publishing. A combined derivative must satisfy applicable GPL terms; this isolated staging commit does not change EdgeSwitch's original license.

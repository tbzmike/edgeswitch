# EdgeSwitch — Android sidebar with built-in Shizuku-compatible engine

EdgeSwitch is an Android multitasking sidebar, app freezer, universal phone search and link router with its own **built-in Shizuku-compatible engine**. On Android 11 and newer, you can use its privileged features through Wireless debugging without root or a separate Shizuku download. The optional bundled compatibility component lets other compatible Shizuku apps use the EdgeSwitch Engine too, with your approval.

[Download the latest release (APK and source ZIP)](https://github.com/tbzmike/edgeswitch/releases/latest) · [Version 1.0.72 release notes](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.72) · [Current source and documentation](https://github.com/tbzmike/edgeswitch/tree/v1.0.72)

## Built-in Shizuku alternative

- **No separate Shizuku download required:** activate the optional EdgeSwitch Engine through Wireless debugging (Android 11+) or authorized root.
- **Compatible with other Shizuku apps:** enable the Shizuku compatibility switch in the engine settings and approve installation of the small component already bundled in the APK. Approve each client individually. Android treats this component as a separate package; it is not a second privileged engine.
- **External Shizuku and root remain supported:** keep your existing setup if you prefer. EdgeSwitch does not remove an existing Shizuku installation. The built-in engine stays dormant on fresh installs until enabled; you can disable it when not needed.
- **Live Recents and optional watchdog:** with authorized access, green dots identify live app tasks, and the watchdog can recover the sidebar after unexpected termination. Deliberate Stop and Android Force stop are respected. Tested on Android 11–16 emulators; firmware-specific behavior can vary.

### Getting started

1. Install the signed APK from [GitHub Releases](https://github.com/tbzmike/edgeswitch/releases/latest).
2. Open EdgeSwitch, follow its permission guide, allow display over other apps, and start the sidebar.
3. In EdgeSwitch settings, search for **Built-in privileged engine**. Enable it and follow the Wireless debugging pairing instructions, or use authorized root.
4. To let other Shizuku-compatible apps use the engine, enable **Shizuku compatibility** and follow the on-screen consent prompts. No additional APK download is necessary.
5. To stop using the built-in engine, search settings for **Disable built-in engine**.

## Main features

- Full, Compact and Simple floating panels, customizable appearance and edge gestures.
- Universal search for installed apps, supported shortcuts, settings, tags and more.
- Freeze and automatically re-enable chosen apps when opening links or shortcuts; optional Auto Freeze and helper rules.
- Smart web and email routing, including support for frozen apps.
- Live Recents, green-dot running-app controls, and optional background recovery.
- Floating scientific calculator, QR/barcode scanner, and configurable swipe-up system and media actions.
- Split screen and floating windows on supported Android devices and ROMs.

EdgeSwitch does not replace your home launcher. Some advanced functions depend on Android permissions, the selected privilege backend and device support.

## Source and release documentation

The actively published APK and matching source ZIP are available on [GitHub Releases](https://github.com/tbzmike/edgeswitch/releases/latest). For the exact code, build instructions, changelog and license information of version 1.0.72, see its [tagged source tree](https://github.com/tbzmike/edgeswitch/tree/v1.0.72). This repository's default branch contains older development history.

For historical setup instructions, see the [0.1.63 README](https://github.com/tbzmike/edgeswitch/blob/v0.1.63/README.md). Those instructions predate the built-in engine.

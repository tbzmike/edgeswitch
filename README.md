# EdgeSwitch — Universal Android semantic search, HNSW and built-in Shizuku

EdgeSwitch brings **universal phone search with real, offline semantic search and HNSW (Hierarchical Navigable Small World) vector indexing** to compatible Android phones. Search by meaning, not just exact words, across installed apps (including frozen apps), app descriptions, Android settings and phone features, and your saved tags. EdgeSwitch is also an Android multitasking sidebar, app freezer and smart link router with its own **built-in Shizuku-compatible engine**. On Android 11 and newer, compatible devices can use privileged features through Wireless debugging without root or a separate Shizuku download. The optional bundled compatibility component lets other compatible Shizuku apps use the EdgeSwitch Engine too, with your approval.

[Latest stable release — signed APK, matching source ZIP and release notes](https://github.com/tbzmike/edgeswitch/releases/latest)

**Latest stable: EdgeSwitch 1.0.132.** App Lock was removed. Existing App Lock rules no longer gate apps; notification content previously hidden by App Lock may be visible. Android screen lock and separate Freezer authentication remain unchanged.

**Previously introduced in EdgeSwitch 1.0.121.** Ordinary Accessibility Keep Alive now handles a previously authorized service that retains authorization but becomes disconnected during a verified freeze. After actual thaw, an opted one-time reconnect can restore the real selected service without needing the revoke-on-freeze switch or a matching rule. No freeze exemption, first-time grant, unrelated service changes or extra polling while frozen. Android14/16 genuine native tests: all 14 paired groups with Toolbox 0.2.22 (Main/Search/Recents and safety), 66 broad groups accounted after test-fixture corrections. Physical devices remain separate verification. [Release and actual verification](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.121).

**Previously introduced in EdgeSwitch 1.0.120.** Verified native built-in Shizuku manager recovery on Android11–16, GPS guard Android11–16, mobile data guard Android13–16. Android11–12L mobile-data restoration deliberately unavailable when safe current registration cannot be verified (no privileged write or extra data-only observer). Android13 may require reopening after an update; explicit Stop, Force stop and engine disable remain respected. 52 native broad runtime groups passed with exact fixture retries, plus focused cold recovery and authorization tests. On old Android11–13, accessibility re-add may fail closed if native admin policy verification is unavailable; reproduced on prior 1.0.119. Physical Pixel, Xiaomi HyperOS, Samsung One UI, OPPO ColorOS, realme UI and HONOR MagicOS remain separate tests. [Release and actual verification](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.120).

**Previously introduced in EdgeSwitch 1.0.119.** More reliable System Auto Freeze with protected essential phone roles, verified package state, clear pending/rejected outcomes, and no blind provider retries. Android14/16 native scheduled system freeze and authenticated thaw verified. Existing secure lock and freezer exception rules remain. [Release and verification](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.119).

**Previously introduced in EdgeSwitch 1.0.118.** Independent default-off **Keep GPS on** and **Keep mobile data on** guards use the already-authorized built-in Shizuku engine, without location fixes, persistent polling, roaming/SIM changes, or external/root fallback. Previously enabled sidebar resumes after updates and requests Android-managed recovery after unexpected closure; deliberate Stop and Android Force stop remain respected. Initially tested on Android 14/16; later 1.0.120 adds the Android compatibility verification and limitations above. [Release notes and exact verification](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.118).

**Previously introduced in EdgeSwitch 1.0.116.** Opt-in, per-service on-demand accessibility control, genuine-freeze revocation and exact shortcut/activity rules, including Tebza Toolbox Smart Select from Search or Recents. First Android permission and separate exact consent are required; unrelated tools do not receive access. Includes removable-SD support and file manager multi-selection, batch operations, dense-card swipes and prior panel/freezer fixes. Tested natively on Android 14/16 emulators; actual physical ROM and direct `su` behavior remain unverified. [Release and direct downloads](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.116) · [Setup and limitations](https://github.com/tbzmike/edgeswitch/blob/v1.0.116/docs/ACCESSIBILITY_ACTIONS.md).

[Download signed APK](https://github.com/tbzmike/edgeswitch/releases/download/v1.0.132/EdgeSwitch-1.0.132.apk) · [Matching source ZIP](https://github.com/tbzmike/edgeswitch/releases/download/v1.0.132/EdgeSwitch-1.0.132-source.zip) · [SHA256SUMS](https://github.com/tbzmike/edgeswitch/releases/download/v1.0.132/SHA256SUMS.txt)

**Try it without root:** install the latest APK, open the sidebar and search for an Android setting such as Bluetooth. The optional built-in engine can then be enabled for freezing and other privileged features.

## Universal semantic search and HNSW for Android

- **True semantic search:** optional on-device English MiniLM embeddings find apps and supported phone features by meaning, not merely matching names. For example, “make a document from a photo” can find a document scanner, and “wireless connection” can find relevant phone settings.
- **Fast HNSW vector search:** choose HNSW for approximate nearest-neighbor search, Exact for exhaustive semantic matching, or Auto to select an appropriate method for the index size.
- **Independent controls:** enable semantic app-description search, phone features/settings search and saved-tag search individually. Build each chosen index explicitly; normal text, shortcut and tag search remains available with semantic search off.
- **Works offline after setup:** the optional model is downloaded once and the indexes are built locally. Search runs on the device, including frozen apps; it does not require an online AI service. Ordinary search results appear immediately and semantic matches arrive asynchronously.
- **Lightweight by design:** the optional model is unloaded after idle or panel dismissal; disabled semantic features do not run or index in the background. Supported across Full, Compact and Simple panels.

**Enable it:** open EdgeSwitch Settings → App descriptions → Smart semantic search. Download the model, build the indexes you need, and turn on the corresponding switches. EdgeSwitch requires Android 9 or later; semantic model support, phone-feature availability and speed depend on the device. Its semantic search covers the supported indexed categories, not every file, message or screen in every app.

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
- Universal phone search, optional offline semantic search and HNSW vector indexing for installed apps, descriptions, phone features/settings and tags.
- Freeze and automatically re-enable chosen apps when opening links or shortcuts; optional Auto Freeze and helper rules.
- Smart web and email routing, including support for frozen apps.
- Live Recents, green-dot running-app controls, and optional background recovery.
- Floating scientific calculator, QR/barcode scanner, and configurable swipe-up system and media actions.
- Split screen and floating windows on supported Android devices and ROMs.

EdgeSwitch does not replace your home launcher. Some advanced functions depend on Android permissions, the selected privilege backend and device support.

## Source and release documentation

The actively published APK and matching source ZIP are available on [GitHub Releases](https://github.com/tbzmike/edgeswitch/releases/latest). Download the matching named source ZIP from the same release as the APK; its release tag identifies the corresponding source tree and documentation. This repository's default branch contains older development history. For historical reference, see the [1.0.76 tagged source tree](https://github.com/tbzmike/edgeswitch/tree/v1.0.76).

For historical setup instructions, see the [0.1.63 README](https://github.com/tbzmike/edgeswitch/blob/v0.1.63/README.md). Those instructions predate the built-in engine.

### ADB Shell

In EdgeSwitch Settings, search for **ADB Shell · Shizuku**. Use your already-authorized engine for local Android shell commands. Features include 215 categorized presets with plain-English explanations, app/path prompts, panel keyword and optional semantic/HNSW search, live output, Logcat, bookmarks, opt-in history, output search, copy and export. Panel results always open the preset for review, never execute it automatically. Meaning search uses the installed optional model and the phone features scope; its small preset index ships with EdgeSwitch. Based on the feature concept of [aShellYou](https://github.com/DP-Hridayan/aShellYou); this local shell implementation is independent. No remote ADB, OTG/fastboot or screen mirroring is included.

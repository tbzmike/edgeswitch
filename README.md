# EdgeSwitch — Universal Android semantic search, HNSW and built-in Shizuku

EdgeSwitch brings **universal phone search with real, offline semantic search and HNSW (Hierarchical Navigable Small World) vector indexing** to compatible Android phones. Search by meaning, not just exact words, across installed apps (including frozen apps), app descriptions, Android settings and phone features, and your saved tags. EdgeSwitch is also an Android multitasking sidebar, app freezer and smart link router with its own **built-in Shizuku-compatible engine**. On Android 11 and newer, compatible devices can use privileged features through Wireless debugging without root or a separate Shizuku download. The optional bundled compatibility component lets other compatible Shizuku apps use the EdgeSwitch Engine too, with your approval.

[Latest stable release — signed APK, matching source ZIP and release notes](https://github.com/tbzmike/edgeswitch/releases/latest)

**Latest stable: EdgeSwitch 1.0.113.** File manager multi-selection, batch details, copy/same-volume move, rename, confirmed deletion, ZIP creation and multi-file sharing are available in authorized storage. Full and Compact support horizontal swipes on ordinary cards even in dense Recents; green-dot cards preserve background-task dismissal. Includes earlier rule/freezer and targeted panel workload fixes. Native Android 14/16 verification and limitations are documented in the [1.0.113 release notes](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.113). Physical ROM, arbitrary writable SAF provider behavior and universal animation/launch speed remain unverified.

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

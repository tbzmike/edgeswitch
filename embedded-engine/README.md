# EdgeSwitch Engine (1.0.73)

This optional service is integrated from the open-source Porter project, not a repackaged Shizuku APK. The legacy compatibility companion uses the Shizuku client package and permission names for API interoperability, while keeping its independent implementation, explicit app approvals and EdgeSwitch branding.

## Use on a phone
1. In EdgeSwitch Settings search **Built-in privileged engine** and tap Enable.
2. Use the engine's wireless debugging pairing on Android 11+ or start with root if your phone has it. Follow Android's prompts. The engine requires the user's explicit authorization; it is not a way to root a phone or bypass Android permissions.
3. EdgeSwitch itself can now use its internal engine directly. The optional compatibility app is only for third-party apps that require the original Shizuku API/package. Open the engine settings → **Shizuku compatibility** and turn on **Allow other apps to use EdgeSwitch**, then confirm **Install and enable**. If external Shizuku/Next is already installed, stop it and keep it if you prefer; the compatibility app cannot share its package ID. To switch, manually remove it and then install the compatibility app. No automatic replacement/import of previous approvals. The switch pauses or resumes third-party access without stopping the internal engine. Existing individual approvals are preserved. The unchanged signed 1.0.70 compatibility APK is bundled in the 1.0.73 main APK.
4. Approve each client in the engine, and revoke access whenever needed. Manual Stop is respected. Watchdog/boot/service-update options are off by default. Existing external Shizuku, root and other EdgeSwitch modes remain available. Wireless debugging and root availability vary by device.

## Build from the source archive
The pinned upstream source and API are retrieved by `python3 embedded-engine/prepare.py /absolute/new/output-directory`. The script checks the exact commits and the hashes of existing EdgeSwitch dependencies, and prepares the full combined Gradle project without changing the original source checkout. The original `build.sh` builds the legacy standalone UI, not the integrated engine.

- JDK 21, Android SDK platform 37.0, Build Tools 37.0.0, NDK 29.0.14206865, CMake 3.31.6. The upstream `tools/ci/install-sdk.py` installs these from Android SDK sources.
- In the generated project run `./gradlew :manager:assembleFossDebug :compat:assembleDebug :probe:assembleLegacyDebug` for test builds. These are not compatible with the official production signing identity.
- Reproducible release: `./gradlew :compat:assembleRelease -Pporter.unsignedRelease=true`. Sign the companion using the same certificate as the manager, v2/v3 signing, preserving original ZIP alignment and disabling verity padding changes. Then `./gradlew :manager:assembleFossRelease -Pporter.unsignedRelease=true -Pporter.compatSignatureFrom=/absolute/path/to/signed-companion.apk`. The build verifies the companion's exact contents (allowing only standard zero signing alignment padding) and valid signature before embedding it. Sign the resulting manager with the same certificate. Never publish or share signing keys or passwords.
- A public APK signature block may be extracted and reapplied with `embedded-engine/apk-signature.py` to reconstruct the exact pre-signed APK from the exact unsigned bytes. Both hashes must match. The public block contains no private key.

## Attribution
Porter project: https://github.com/d4rken-org/porter (pinned commit a1ded29c392124848c88d9ba0b450603f567dbea), API pinned at 309e12a1fb0ed38a85c1e5204f3de8fb338fc583. Apache-2.0, with the upstream NOTICE and original dependency licenses included in the generated project and APK. The original EdgeSwitch notices and GPL-derived code notices remain intact. The original upstream artwork and trademarks are not used as EdgeSwitch branding.

EdgeSwitch Settings → **Disable built-in engine** stops its own authorized server and background work, without stopping another provider or the sidebar. The sidebar watchdog supports Android 11+; Android 15+ uses system-managed recreation first. Manual Stop and Force stop remain effective. Built-in Live Recents uses its own authorized bounded shell snapshot directly.

# Publishing stable EdgeSwitch builds

For each stable release, check the version name and increment the version code, run the tests, and verify the APK's package name and signing-certificate fingerprint against the last stable release. Use the matching source tree and the original release signer. Keep the signer and its credentials outside Git and out of release assets.

1. Commit the exact source used to build the signed APK, including license notices and any release notes. Tag that commit with the version, for example `v0.1.17`.
2. On GitHub, publish a stable release for that tag and label it **Latest**. Attach the matching signed `EdgeSwitch-X.Y.Z.apk` and source ZIP, and record their SHA-256 checksums. Do not mark unsigned builds or test previews as Latest.
3. Confirm the release returned by `/repos/tbzmike/edgeswitch/releases/latest` is the intended tag and check the downloadable APK and source checksums. EdgeSwitch uses this endpoint when the user taps **Check for updates**.

F-Droid or other store submissions are separate from a GitHub release.

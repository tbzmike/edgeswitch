# Publishing stable EdgeSwitch builds

Publish every new signed release build to GitHub so the in-app updater can detect it. For each release, check the version name and increment the version code, run the tests, and verify the APK's package name and signing-certificate fingerprint against the last stable release. Use the matching source tree and the original release signer. Keep the signer and its credentials outside Git and out of release assets.

1. Commit the exact source used to build the signed APK, including license notices and any release notes. Tag that commit with the version, for example `v0.1.17`.
2. On GitHub, publish a stable release for that tag and label it **Latest**. Attach the matching signed `EdgeSwitch-X.Y.Z.apk` and source ZIP, and record their SHA-256 checksums. Do not mark unsigned builds or test previews as Latest.
3. Confirm the release returned by `/repos/tbzmike/edgeswitch/releases/latest` is the intended tag and check the downloadable APK and source checksums. EdgeSwitch uses this endpoint when the user taps **Check for updates**.

F-Droid or other store submissions are separate from a GitHub release.

## 1.0.116 (stable)
- Consented exact on-demand accessibility Enable/Disable; verified real freezer revocation with optional exact route-only restore. Existing exceptions and unrelated services preserved, no first-grant bypass or independent thaw solely for accessibility.
- Actual Toolbox 0.2.17 Search and frozen Recents restore on Android 14/16: native connection, prior live source, rectangle/oval image capture and direct word clipboard. Durable rule save/edit/remove and rejection of failed/stale writes. Optional one-time exact eligible rebind only after verified thaw.
- 65 broad required build/native verification groups passed. A one-minute inexact alarm delivered after about 106 seconds in actual screen-off native tests. Root-mode and ADB-mode Shizuku tested, direct su and physical OEM not tested. Android may require renewed native authorization if proof is missing or state changes.
- [Release](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.116) · [APK](https://github.com/tbzmike/edgeswitch/releases/download/v1.0.116/EdgeSwitch-1.0.116.apk) · [Source](https://github.com/tbzmike/edgeswitch/releases/download/v1.0.116/EdgeSwitch-1.0.116-source.zip) · [Setup](https://github.com/tbzmike/edgeswitch/blob/v1.0.116/docs/ACCESSIBILITY_ACTIONS.md).
- APK SHA-256: `18afcf4181bdd74195e14140c8f98e51f579eea2fbb60ce96749465fa657f5c5`; source SHA-256: `cd62d775319db4a046c1818334d8a83ef0446187fe4c655b234a238aee484c8e`. Original signing certificate retained.

## 1.0.115 (stable)
- Removable SD card support in native floating and full-screen file managers via explicit Android storage authorization. Existing internal storage, multi-selection, file operations and permitted read/write behavior retained. [Release notes](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.115).

## 1.0.113 (stable)
- File manager: individual/all selection, batch details, verified shared-storage copy, same-volume move, rename, confirmed delete, ZIP archiving, multi-file Send/Open with and read-only URI grants. Existing previews, favorites, Recents, floating and full-screen behavior preserved.
- Includes 1.0.112 dense-card horizontal visible-tab switching: ordinary cards navigate, rendered green-dot cards only dismiss eligible background tasks. Empty-space swipes and Simple's no-visible-tabs behavior preserved.
- Includes 1.0.111 targeted row/icon reuse, deferred presentation reads and scroll workload reductions with original animations. Native frame pacing and launch timing remained mixed; no claim of verified universal physical smoothness.
- All distinct production-native gates passed across Android 14/16 emulators, including exact file content, 31,831-entry lazy selection, actual gesture directions, freezer authentication, shortcuts and panel history. Writable arbitrary third-party/OEM SAF operations and physical OEM ROMs remain to be confirmed. Shared-storage move is same-volume only; multi-file handoff supports up to 32 files.
- Original signer, exact matching source ZIP and SHA-256 checksums: [1.0.113 signed stable release](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.113).

## 1.0.110 (stable)
- Missing/uninstalled automatic-enable helpers no longer produce repeated permission warnings; installed disabled helpers still thaw and saved rules are retained.
- Reduced duplicate rule checks/reports; suspend unused accessibility observations and unnecessary idle provider binding without removing features or changing permissions.
- Corrected Full-panel Freeze All / Defrost All when Lock Freezer on entry is off; independent system-app authentication retained.
- Verified 36 native Android 14–16 runtime regression groups and additional independent old/new idle tests. Original signer, matching source and checksums retained. Physical device and battery percentage remain unverified.
- [Signed APK, matching source ZIP, and measured verification](https://github.com/tbzmike/edgeswitch/releases/tag/v1.0.110).

## 0.1.26 (private PixelOS test)
- Native split-screen action on compatible Pixel Launcher 907 using Pixel Swipe Bridge 0.2.4.
- Independent installed-app search for the second app; long press and normal tap outside the picker are unchanged.

## 0.1.27 (private test)
- Add per-app shortcuts to long press without removing window actions.
- Show app package names when browsing, filtering or adding tags.
- Let the sidebar panel snap left, centre or right using its own draggable grip.

## 0.1.28 (private test)
- Centre the popup by default while retaining chosen left and right placements.
- Slide the panel in from the bottom or top, and obey Reduce motion.
- Harmonize panel surfaces with the system's dynamic wallpaper palette.

## 0.1.35
- Include the local notification archive in explicit backups and merge it on restore.
- Route Back from the archive to the EdgeSwitch panel.
- Keep signed GitHub releases discoverable via the in-app updater.

## 0.1.36
- Expand the local index with nested installed Settings preferences and app-published features.
- Rebuild the deeper index on manual Refresh and recheck a route before launching.
- Keep stable search keys for previously pinned Settings destinations when a more specific route is available.

## 0.1.37
- Match common typing mistakes, such as “chst” for “chat”, while keeping literal matches ahead of typo matches.
- Resize the EdgeSwitch panel from any edge or corner without resizing launched apps.
- Add or remove tags using the Tags button on each search result, without leaving the panel.

## 0.1.38
- Add the Smart S–style Usage history viewer with five tabs and no background tracking.
- Read Android usage data only on Refresh after Usage access is granted; do not modify Recents.

## 0.1.39
- Add a floating-panel Files tab with read-only selected folders, subtree search, media filters, and bidirectional sorting.
- Preview TXT and Markdown locally; open in compatible apps, including disabled apps through the existing enable flow. Remember or clear default openers.
- Offer optional full screen without losing the file preview.

## 0.1.40
- Add file and folder favourites and saved split-screen app pairs inside the floating panel, without background indexing.
- Open App usage and Notification archive in secure floating viewers first, with optional fullscreen and state-preserving return.
- Keep usage imports manual and the existing archive retention and import settings unchanged.

## 0.1.41

- Single-line, horizontally scrollable floating panel tabs.
- On-demand, read-only shared storage browsing from the Files tab, with a narrower folder-picker fallback.

## 0.1.42

- Remember Files navigation and display preferences. Add Storage home for the current volume.

## 0.1.43

- Add bounded image and readable Markdown previews to floating Files.
- Undo removing pins and file favorites.
- Optional compact panel with long-press icon labels.
- Route external files from Android’s chooser to preferred compatible viewers.

## 0.1.44

- Route Android Share to compatible installed apps, including approved disabled apps, using only the selected read-only grants.
- Show an icon-based floating Open and Share picker, with optional fullscreen and clear defaults.

## 0.1.45

- Add configurable one-way helper app enable rules for sidebar launches.

## 0.1.46

- Add an optional Every detected game group to any enable rule.

## 0.1.64
- Search compatible apps by name or Android package name in the floating Open with and Share with pickers, including the link chooser and the Files panel’s Open with list.
- Clearing the search restores the original choices. Existing compatibility checks, frozen-app handling, and remembered defaults are unchanged.

## 0.1.65
- Settings → App descriptions offers a manual download of public Google Play descriptions with fallback to F-Droid, Aptoide, Uptodown and APKPure for installed apps, including frozen apps. Saved descriptions are available offline.
- Open with and Share with search the saved descriptions, built-in app descriptions, and capability labels as well as names and package names. Descriptions do not change which apps are eligible.
- Downloads stop when the screen is left. Missing store listings do not prevent normal app search.
- Optional main-panel description matches stay off by default and rank below normal search results.
- Saves full public descriptions and What’s New when readable. The download report distinguishes full, partial, failed and unchecked apps, with per-app reasons.

## 0.1.73

- Return new fullscreen activities to floating windows when Android identifies their caller as an EdgeSwitch floating window. Give separate tasks their own floating controls.

## 0.1.74

- Open regular floating windows directly in Android freeform at the requested bounds. Keep the virtual display for live miniatures.
- Recover the exact floating task if a new activity sends it fullscreen. Check Android’s caller record for a separate fullscreen task.

## 0.1.75

- Expand live miniatures into native floating windows using the existing Android task.
- Show the app icon until the miniature preview draws and keep the launcher background undimmed during startup.

## 0.1.76

- Move live miniatures away from visible floating windows and their controls when space allows. Use a compact preview in narrow spaces and restore the saved placement when clear.

## 0.1.80

- Add Settings → Appearance with independent system/light/dark modes, five color palettes, wallpaper colors and custom hex colors.
- Preview Soft, Arc and Outline before applying; keep appearance settings in backups.

## 0.1.82
- Compact panel opens to Recents and gives the list the full panel width. Show keyboard opens search without restoring the standard toolbar.
- Settings → Recents limit accepts 1–100 entries; 20 is still the default.

## 0.1.88
- Settings → Web and email link routing offers separate, off-by-default Android entry points.
- Enable web routing, then choose EdgeSwitch in the Android default-browser prompt. For an exact site handler or email composer, pick the application and optionally remember it. Shizuku is first for permitted thawing. A selected fallback browser receives web links when no site app matches.
- Chrome navigation kept inside a tab is not intercepted. The Google app must send its result to Android for EdgeSwitch to see it. Any Google/Chrome behavior on an individual phone is subject to verification.
- Email routing uses Android compose links, never sends mail or reads inboxes, and does not forward attachments or access grants. Link contents are not recorded here; only explicitly saved origins and app choices are stored locally. Restore the default browser before disabling web routing.
- The floating panel search box says “Search phone” in both panel modes.

## 0.1.89
- The web search browser selector lists installed browsers even when EdgeSwitch holds the Android browser role. Set or clear a default for searches in EdgeSwitch settings without changing Android’s browser role. Normal browser sessions still require opt-in; private searches never silently downgrade.
- Search phone finds saved web searches when web history is enabled. Selecting a saved result reopens the full query and its original engine; disabled history remains hidden and cleared as before.
- Recents retains up to 100 distinct local entries, independent of the display limit, so lowering the display count no longer deletes older entries. Previously discarded entries cannot be recovered from EdgeSwitch.

## 0.1.90
- Settings → Search history has separate, off-by-default switches for web and phone queries. Phone history saves submitted searches and queries used to choose a result; web history saves only browser dispatches. No raw keystroke recording.
- Search history is separate from the Recents list and its 100-item limit. Distinct queries are searchable in Search phone with the latest use; repeated searches update their count. Choosing an archived phone query restores the query instead of opening a different app.
- History stays in an app-private local database outside backups, with opt-in notice for private-tab queries. Turning a switch off hides that category and stops saving. Clear search history deletes both categories without changing Recents.

## 0.1.91
- Settings → Supported links lists locally indexed Android link declarations, including disabled apps. Refresh discovers new, changed and removed packages. Unchanged readable manifests are reused; installed split APKs are included.
- Declared domains are distinct from Android verification or a promise that all paths open. Android still validates the exact incoming URL and target before routing, including after thawing. No browsing history or app-store descriptions are needed.
- The arrow next to a saved web search fills Search phone and leaves the keyboard open for editing. Tapping the result itself still opens that search.

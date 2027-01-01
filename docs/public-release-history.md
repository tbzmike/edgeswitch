# Published EdgeSwitch release history

Archived from the project's public GitHub Releases. Older preview/private changes may also appear in the source release notes. Historical limitations and verification notes refer to their own versions, not necessarily the currently installed build.

## v1.0.81 (2026-12-26)

## What’s new
- The Show/Hide shortcuts control now hides the inline app tile shortcuts and unfiltered shortcut rows only; valid shortcuts remain searchable and launchable in Full, Compact and Simple. Frozen apps are enabled before opening the exact published shortcut.
- Files Recents now discovers recently created, downloaded or modified accessible files **and folders**, newest first, including files that have never been opened in EdgeSwitch. It scans on demand within authorized storage and granted folders; opened-file history is separate and clearable without deleting original files.
- Original signing identity, built-in Shizuku-compatible engine, updater and previous features retained.

## Verification
All 42 required regression groups passed on the exact signed candidate, including Android 14/16 Files and shortcut tests, Android 11–16 watchdog tests, built-in/external Shizuku and root, and the 1.0.80 → 1.0.81 upgrade and updater controls. Physical devices have not been tested.

## Important Dhizuku warning
Android Device Policy Manager can crash during boot when reapplying Dhizuku device-owner app-hiding policies on affected Android 14 and Android 16 builds. Full offline Dhizuku reboot is not reliable and is excluded from the required verification groups. Avoid Dhizuku on affected or unverified builds; use built-in Shizuku, external Shizuku or root instead. Rootless Shizuku still requires authorized startup after reboot.

## v1.0.80 (2026-12-26)

## What’s new
- Show or hide app shortcuts in Full, Compact and Simple modes.
- Remove duplicate and unavailable publisher shortcuts, and verify that frozen apps are enabled before launching the exact shortcut. Private shortcuts remain subject to Android launcher permissions.
- Floating Files with drag/resize, fullscreen support and Recent files.
- Built-in engine, updater, prior features and original signing identity retained.

## Important Dhizuku warning
Android Device Policy Manager can crash during boot when reapplying Dhizuku device-owner app-hiding policies on affected Android 14 and Android 16 builds. Dhizuku manual and screen-off freeze and thaw passed; full offline reboot is not reliable across the tested builds. Do not use Dhizuku on affected or unverified builds; use built-in Shizuku, external Shizuku or root instead. Rootless Shizuku still requires authorized startup after reboot.

42 of 44 verification groups passed, including all requested new features. The two failed Dhizuku offline reboot checks are not counted as passes. Android 14 and 16 emulator verification is complete; physical-device testing is still required.

## v1.0.79 (2026-12-25)

Fix keyboard-on-launch and package thaw readiness before opening exact published shortcuts. Public and Android-authorized launcher routes are supported; private shortcuts require launcher permission. Built-in engine, updater and previous features retained. All 41 original regression groups plus an authorized private-shortcut test passed for this exact signed APK. Dhizuku offline reboot passed on Android 14 and the Android 16 Google APIs extension 19 image. Important: the older Android 16 default emulator image exhibited a platform Device Policy Manager boot crash when reapplying app-hiding policies. Avoid Dhizuku on affected or unverified Android 16 builds; use the built-in Shizuku engine or root instead. Rootless Shizuku still needs authorized startup after a reboot; Dhizuku is a separate device-owner provider.

## v1.0.78 (2026-12-25)

Built-in verified APK updater: download directly inside EdgeSwitch, Pause Resume and Stop in app and notification, byte-range resume, checksum and original signing certificate verification, and explicit Android PackageInstaller confirmation. Existing calculator and EdgeSwitch features are preserved.

## v1.0.77 (2026-12-25)

Updated the floating calculator: simple keypad by default, scientific expansion, two independent calculators with horizontal gestures, pull-down dated history, editable recall that updates the same entry, 365-day retention without an entry cap, legacy history migration, exact fractions and haptics. Existing EdgeSwitch features and built-in Shizuku remain intact.

## v1.0.76 (2026-12-25)

Removed the fixed 128-app Freezer and Auto Freeze selection cap. Unlimited eligible app selection, quick actions and all per-app decisions, with scalable manual operation budgets and resumable bounded screen-off passes that respect user cancellation and existing protection rules. Built-in Shizuku, external providers, and all other existing features are preserved. Verified with large installed-app test and Android 11–16 regression matrix.

## v1.0.75 (2026-12-25)

Corrected installed/running service release identity to prevent false update failures. Faster verified freeze and defrost using the built-in engine connection; safer external helper identities; bounded Auto Freeze retry and provider protection. Optional built-in engine recovery setup enables the engine watchdog and start on boot, preserving wireless debugging when Android permits it. Idle sleep does not cut Wi-Fi when using the built-in shell engine. Manual Stop and permission controls remain effective. Android emulator test matrix, real paired recovery and signed upgrade passed; physical-device behavior remains to be tested.

## v1.0.74 (2026-12-25)

Independent optional offline semantic search for supported phone features/settings and saved tags, alongside existing app descriptions. Shared MiniLM model, Exact/HNSW/Auto; unused scopes load no indexes and Exact/small Auto skip the graph. Model session and loaded indexes release on idle or dismissal. Expanded searchable Help & tutorials. Android emulator test matrix and signed upgrade passed; physical-device speed and behavior remain to be tested.

## v1.0.73 (2026-12-25)

Optional offline semantic app description search with a quantized MiniLM model, persisted HNSW and exact vector search, asynchronous meaning matches and unchanged instant keyword search. Model/index setup is explicit; semantic search never changes app compatibility and releases its model session on idle. Android emulator test matrix and signed upgrade passed; physical-device speed and behavior remain to be tested.

## v1.0.72 (2026-12-25)

Optional watchdog recovery on Android 11–16 with version-appropriate safeguards, system-managed recreation first on Android 15+, and manual Stop and Force stop retained. The optional built-in engine can be fully disabled and does not start merely because users use external Shizuku or direct root. Built-in Live Recents reads the authorized task snapshot directly, preserving existing external Shizuku/root behavior. Android emulator test matrix and signed upgrade passed. Physical-device behavior remains to be tested.

## v1.0.71 (2026-12-24)

One optional Shizuku compatibility On/Off switch in EdgeSwitch Engine settings. Enable the already bundled signed component with explicit confirmation. Off suspends third-party access while the internal engine keeps working. A conflicting external Shizuku is never automatically removed. Android 16 emulator regression, signed upgrade and compatibility tests passed; physical phones remain untested.

## v1.0.70 (2026-12-24)

Optional built-in authorized ADB/root engine. Settings: Built-in privileged engine. Wireless pairing and per-app authorization; optional Shizuku compatibility companion for existing third-party Shizuku clients, install from engine settings after manually removing any conflicting external Shizuku installation if you choose to switch. Existing external Shizuku supported. Android 16 emulator regressions, signed upgrade, pairing and compatibility verified; physical devices remain untested.

## v1.0.69 (2026-12-24)

Expanded swipe-up action catalog to 30 choices: native media transport and volume, dialer, alarms, flashlight, Android system actions and settings. Existing choices and gestures preserved. Some features need optional permissions and compatible hardware. Android 16 emulator tests passed; physical phone hardware not tested.

## v1.0.68 (2026-12-24)

Simple mode now brings running green-dot apps to the top on a count tap, restores normal order on a second tap, supports real dragging of every side and corner, saves its own geometry, and adapts shortcuts between stacked and spaced two-column layouts. Shared scroll stability fixes prevent mid-fling card refreshes in all three modes. Android 16 emulator tests passed; physical phones not tested.

## v1.0.67 (2026-12-24)

Optional root Google app cache maintenance after Auto Freeze. Off by default; guards live Play Store/Wallet/Play Services and configured exceptions; only uses a verified cache-only command. No integrity modifications or background polling. Android 16 emulator and disposable fixture tests passed; physical rooted phones not tested.

## v1.0.66 (2026-12-23)

Separate cards now has independently spaced controls: compact Auto links switch, visible gaps between tabs, running summary, Close all, Simple title and refresh, and footer. Existing styles, shortcuts, transparent cards and gestures remain. Android 16 emulator tests passed; physical phones not tested.

## v1.0.65 (2026-12-23)

Separate cards now float directly over the underlying wallpaper or app with no enclosing background, smaller transparent gaps, individual 2dp theme borders, roomy full-width shortcut groups and staggered per-card entrance using the selected direction and speed. All styles now have full-width, spaced shortcut groups; other backgrounds and animations unchanged. Android 16 emulator checks and existing regressions passed; physical phones not tested.

## v1.0.64 (2026-12-23)

Two optional separated card styles using existing theme colors. Simple mode has Live Recents green dots and horizontal dismissal. Close all apps in all three modes closes eligible background tasks without freezing them. Requires Android 15+ and authorized Live Recents for task dismissal. Existing features and signed upgrade verified on Android 16 emulator; physical phones not tested.

## v1.0.63 (2026-12-23)

Home-screen Start EdgeSwitch widget and launcher shortcut; both start the existing sidebar on tap. Settings: Home-screen Start controls. No periodic widget refresh, no extra background service. Android 16 emulator verified actual pinned widget and shortcut, prior features and signed upgrade. Physical phones not tested.

## v1.0.62 (2026-12-23)

Direct Shizuku watchdog setting on every device, off by default. Android 15+ and authorized non-root Shizuku required. HONOR automatic recovery unchanged. Manual and Android stop controls preserved. Verified on Android 16 emulator with generic and simulated HONOR identities; physical phones not tested.

## v1.0.61 (2026-12-23)

Opt-in HONOR Shizuku watchdog using a single event-driven fallback after verified unexpected low-memory or SIGKILL termination. Android 15+ and authorized non-root Shizuku required. Manual and Android stop controls preserved. No polling, wake locks or system-package changes. Verified on an Android 16 emulator simulating HONOR, not physical MagicOS.

## v1.0.60 (2026-12-23)

HONOR-specific Android-managed sidebar recovery after unexpected process termination, bounded transient handle retries and local diagnostics. Simple mode now uses the same universal search as Full and Compact. Other manufacturers retain existing behavior. Manual Stop and Android force-stop are respected; no system package changes, polling or wake locks. Verified on Android 16 emulator with simulated HONOR identity, not physical MagicOS.

## v1.0.59 (2026-12-23)

Full, Compact and new Simple panel modes. Direct inline real app shortcuts support frozen app enable-and-launch. Simple is a narrow edge panel with grouped icons and shortcuts, bottom app search and keyboard and mode controls. Existing settings and gestures remain available.

## v1.0.58 (2026-12-23)

Device Admin activation and active status are available only through Settings search. The owner can manage or deactivate it from the search result and Android settings. Start and Stop EdgeSwitch, link routing and gestures remain unchanged.

## v1.0.57 (2026-12-23)

Activate Device Admin is available only through Settings search while inactive. Active Device Admin remains visible and can be deactivated freely. Start and Stop EdgeSwitch behavior, link routing and gestures are unchanged.

## v1.0.56 (2026-12-23)

Start EdgeSwitch appears only while the sidebar is stopped. Stop EdgeSwitch is available through settings search. Optional Android Device Admin can be activated and deactivated by the owner without requesting any device policies. Existing frozen app routing and gestures remain intact.

## v1.0.55 (2026-12-22)

Waits for native link resolution after thaw, re-dispatches the full original link through the Android handler when ready, and adds instant Freeze app from the app long-press menu without opening the Freezer list. Includes privacy-safe local handoff diagnostics.

## v1.0.54 (2026-12-22)

Improves exact deep-link delivery after thaw using Android native resolution and the original VIEW category; avoids forcing a separate app task while preserving chooser, verified domain association, remembered defaults and browser fallback.

## v1.0.53 (2026-12-22)

Recovers frozen website apps using verified Android domain associations and exact post-thaw resolution, including a certificate-checked Gmail association. Adds search within incoming web/email app choosers while preserving Remember, Clear default, Auto links and browser fallback.

## v1.0.52 (2026-12-22)

Fixes frozen website handler discovery using exact installed APK declarations when Android omits the handler. The original URL is revalidated after enabling, with Android-approved automatic routing, remembered defaults, site exceptions and browser fallback preserved.

## v1.0.51 (2026-12-22)

Wider floating scientific calculator with haptic keys, exact fractions, degree/radian functions, and 200 local calculations. Dismiss or minimize to resume; Close resets the current calculation only. Existing gestures are unchanged.

## v1.0.50 (2026-12-21)

Adds a configurable swipe up gesture, an offline calculator, and quick access to selected EdgeSwitch or Android features, plus opt-in notification badges and previews in Compact and Full. Existing down and inward swipes and long presses are unchanged.

## v1.0.48 (2026-12-21)

Adds pinned folders, a floating Android widget panel, and optional per-app handle hiding. Existing gestures, link defaults, Recents, and frozen-app launch rules keep their existing behavior.

## v1.0.47 (2026-12-21)

Adds skippable first-install setup, clear permission guidance, optional one-time inline tips, and searchable, offline help for individual features. Upgrades do not show the welcome screen.

## v1.0.46 (2026-12-21)

Opt-in automatic QR web-link opening and retail barcode search. The scanner uses compatible frozen defaults and falls back to a previously remembered browser when needed.

## v1.0.45 (2026-12-21)

Makes hold and release on the EdgeSwitch handle more tolerant of small finger movements, with swipe down for running apps enabled or disabled. Deliberate hold and drag still moves the handle.

## v1.0.44 (2026-12-21)

Enable Swipe down for running apps in Settings → Sidebar handle to open a vertical strip of background app icons beside the handle. Uses Live Recents on demand. Normal panel gestures, barcode scanner and handle drag remain available.

## v1.0.43 (2026-12-21)

Pause scheduled Auto Freeze for one app at a time. Review possible Auto Freeze conflicts before saving app-enabling rules. Hold the handle still and release to open the offline QR and barcode scanner; hold and drag still moves the handle. Optional local scan history is off by default.

## v1.0.42 (2026-12-21)

Undo a verified bulk battery change, filter panel search with frozen/running/settings, and opt into local suggestions for helper rules you can review before saving.

## v1.0.41 (2026-12-21)

Optimize all installed user apps or exempt them in one tap. Includes frozen apps, skips system apps, and verifies the actual Android battery optimization state.

## v1.0.40 (2026-12-21)

See the last handoff result without saving request contents, retry an interrupted handoff from the same picker, and set individual sites to Always ask or Open in browser while Auto links is on.

## v1.0.39 (2026-12-20)

Run existing Enable rules for Android-delivered links, email drafts, shares and Open with handoffs. The selected app receives the original request after its configured helpers are enabled. No polling, private-request interception, or new permissions.

## v1.0.38 (2026-12-20)

Bluetooth panel profiles prioritize chosen apps while a paired device is connected. Test a web link previews the route without opening anything. Undo last settings change restores a supported layout, search or sleep preference.

## v1.0.37 (2026-12-20)

Settings > Auto Freeze > Freeze controls adds independent switches, a read-only End session review, optional detailed Undo review, and clearer freeze explanations.

## v1.0.36 (2026-12-20)

Use once temporarily enables an app and its helpers. Undo Freeze All restores unchanged apps from the last manual batch. Hold a green dot to see the last recorded Auto Freeze decision.

## v1.0.35 (2026-12-20)

Opt in to opening links directly in remembered or Android-approved site apps. The Auto links switch is in both panel modes and in Settings. Compact mode also shows a Running tab when background apps are detected.

## v1.0.34 (2026-12-19)

Enable rules now shows the last run, verified helper status, and known failure reasons. Test a rule without opening its trigger app. Diagnostics stay local and add no polling.

## v1.0.33 (2026-12-19)

Open with now uses an exact temporary read grant scoped to the viewing activity, including for frozen and remembered viewers. Includes optional app-launch detection for enable rules and a searchable viewer picker.

## v1.0.30 (2026-12-18)

EdgeSwitch home-screen shortcuts now apply helper rules. Panel and EdgeSwitch shortcut launches report an unmet helper rule instead of opening the app anyway.

## v1.0.29 (2026-12-18)

The Running tab appears beside Recent when there are live background apps. EdgeSwitch reopens on your last tab, with Recent as the fallback if Running is empty.

## v1.0.28 (2026-12-17)

Prioritize matching recent searches on the first letter, then use regular search ranking. Choose top-to-bottom or bottom-to-top results, move Search phone to the bottom, and move the footer controls to the top independently.

## v1.0.27 (2026-12-17)

Add independent idle-sleep controls for mobile data, Wi-Fi and Bluetooth, and a separate Wi-Fi on-screen-on switch. Mobile data that EdgeSwitch turned off restores on screen-on with Shizuku running.

## v1.0.25 (2026-12-16)

Add 1-, 5-, and 10-minute options to EdgeSwitch Settings → Idle sleep. Existing choices, the 30-minute default, sleep exceptions and the separate Auto Freeze timer are unchanged.

## v1.0.24 (2026-12-16)

Add a 1-minute option to EdgeSwitch Settings → Idle sleep. Existing choices, the 30-minute default, sleep exceptions and the separate Auto Freeze timer are unchanged.

## v1.0.23 (2026-12-16)

Discover app shortcuts on the first search, retain exact launcher shortcuts when Android grants Home access, and re-enable frozen apps before opening the selected shortcut. Some private shortcuts may need reconnecting through Android after freezing or changing Home apps.

## v1.0.22 (2026-12-16)

Bluetooth rules can enable any number of eligible user-installed and system apps, on connection or disconnection. A disconnect-only rule no longer requires a connection app.

## v1.0.21 (2026-12-16)

App and Bluetooth rules retain package names, icons and tags. A remembered link app stays selected while frozen; Clear default is available in the chooser.

## v1.0.20 (2026-12-16)

Paired-device Bluetooth rules can enable selected apps on connection, then refreeze apps the rule enabled, enable a different set, or do nothing on disconnect. A connected rule device prevents sleep; turning Bluetooth off suspends device listening.

## v1.0.18 (2026-12-16)

Idle sleep and Auto Freeze share the same exceptions, with independent timers. The handle retains independent position, size and opacity controls.

## v1.0.17 (2026-12-16)

Tap the running-app count to put green-dot apps first. Tap it again to restore the Recents timeline. Available in both compact and full mode.

## v1.0.16 (2026-12-16)

Sidebar idle sleep defaults to 30 minutes. Choose another timeout or No sleep in Settings → Sidebar. Sleep closes the idle panel and drops its memory cache. Tap the handle to wake it.

## v1.0.15 (2026-12-16)

Web search lists compatible frozen browsers. Picking one enables it and opens the original search. Remember and clear the search browser independently of Android defaults.

## v1.0.14 (2026-12-16)

Once Shizuku or Root is saved, opening frozen apps goes directly through that method without showing the chooser. Change the method in Settings → Apps & links.

## v1.0.13 (2026-12-16)

Sidebar handle settings now separate height, thickness, left/right position, up/down position, and opacity. Drag the handle or position it exactly; it can sit flush with either side. At 0% opacity, the handle is invisible but still responds to touch.

## v1.0.12 (2026-12-16)

### Incoming links and frozen apps
- Links Android hands to EdgeSwitch now list matching site apps and compatible browsers, including disabled apps. Selecting a frozen app reuses the enable flow and forwards the original URL.
- Remember a site app or browser after it opens successfully. Clear the browser used for incoming links under Settings → Web and email link routing without changing Android’s default browser.
- External Open with keeps the viewer in the chooser task for the current temporary read-only file grant. No write access is handed to the viewer.

Android 16 emulator coverage includes disabled browsers, site apps and email clients, incoming and shared URLs, compatible file viewers, exact read-only shares, and remembering and clearing defaults. Physical Redmi/PixelOS and Shizuku auto-enable were not tested in this run.


## v1.0.10 (2026-12-15)

The panel entrance uses an EdgeSwitch-owned clock, frame queue and easing. Slides and fades run independently of Android animation settings. At 10× the panel displays its final state on the first visible frame.

## v1.0.9 (2026-12-15)

Panel slides are drawn into the overlay surface, and fades adjust window opacity. At 10× the panel is in its settled position on the first frame. Tested by capturing screen pixels with Android animations disabled.

## v1.0.8 (2026-12-15)

Panel entrance speed now goes up to 10×, with steps of 0.5×. Find it under Settings → Sidebar → Panel entrance speed. Existing selections carry over.

## v1.0.7 (2026-12-15)

Panel entrance speed now controls how long the movement and fade stay visible. Slides travel farther with a steadier curve in compact and full mode. Tested with Android system animations disabled.

## v1.0.6 (2026-12-15)

EdgeSwitch panel entrance has independent timing for four slide directions and fade, with speeds from 0.5× to 3× and an instant option. Automatic app enabling tries authorized Shizuku first when available, with root fallback under the existing permissions. Explicit Auto Freeze provider choices remain available.

## v1.0.5 (2026-12-15)

Description downloads continue in the background and with the screen off. Choose User apps, System apps, or Both. The progress notification offers Pause, Resume and Stop, and already saved descriptions are kept.

## v1.0.4 (2026-12-15)

Panel entrance speed is now adjustable from 0.5× to 3× in six steps. The default 1× keeps the previous timing. This setting applies to slides and fade, and respects No entrance animation and Reduce motion.

## v1.0.3 (2026-12-14)

Panel entrance now offers Bottom, Top, Left, Right, Fade, and No entrance animation. Stable Recents and floating windows reduce repeated checks, the keyboard reuses recently refreshed search data, and locked live previews pause by default unless enabled in Settings.

## v1.0.2 (2026-12-14)

Choose a panel row layout in Settings → Appearance. Layout A is the default, with original app artwork on the right and window buttons under the name. Layout B stacks window buttons on the left. Layout C groups them in one menu. All three layouts passed Android 16 emulator testing at 3× icon size.

## v1.0.1 (2026-12-14)

Smaller panel controls in Compact and Full modes, a single footer row, and Small, Medium and Large choices in Settings → Appearance → Panel button size. App icon size remains independent.

## v0.1.106 (2026-12-13, prerelease)

Restores the sidebar handle lifecycle from the user-confirmed 0.1.90 release, while retaining current features and settings. Includes visible scan progress and keeps verified capabilities across rescans.

## v0.1.105 (2026-12-13)

Rescan visibly starts and finishes with a scan count and results; it does not erase already verified split-screen or pop-up support. Split-screen reports distinguish Android hardware support from a verified EdgeSwitch launch. Compatible Pixel Swipe Bridge users can confirm the two-app test when Shizuku is not connected.

## v0.1.104 (2026-12-13, tag v0.1.104-auto-freeze-providers)

This EdgeSwitch 0.1.104 build is the baseline for future development. It includes the restored handle, the split-screen visibility and device scan fixes, and a choice of **Shizuku**, **Root**, or **Dhizuku** in Auto Freeze. EdgeSwitch uses the existing app selections, screen-off delay, and exceptions.

The Android 16 emulator verified that the configured Auto Freeze timer hid a selected app through Dhizuku, waking left it frozen, and tapping it in EdgeSwitch defrosted and opened it. Dhizuku must already be configured as Device Owner for this provider to work. The HONOR X7e still needs physical-device verification.

[Source baseline](https://github.com/tbzmike/edgeswitch/tree/baseline/0.1.104-auto-freeze-providers) · [Android 16 test results](https://github.com/tbzmike/edgeswitch/actions/runs/49141716338)


## v0.1.104 (2026-12-13)

The same sidebar handle window now stays attached across sleep and wake. Android's normal lock-screen rules remain in place. EdgeSwitch restores the handle after unlock or a display-on event, with bounded retries and no periodic watchdog. Includes the frozen-icon and saved-search colors.

## v0.1.103 (2026-12-13)

Frozen apps keep their icon artwork in greyscale; re-enabled apps regain native or icon-pack colors. Saved phone and web search titles use a distinct contrast-checked text color in light, dark, wallpaper and custom palettes.

## v0.1.102 (2026-12-13)

The sidebar handle restores after wake or unlock, with bounded retries and no watchdog. Manual Stop is respected. Split screen is verified only when two native windows are visible side by side; EdgeSwitch now waits for the fullscreen transition before requesting split. See Settings → Sidebar → Window support, or Rescan device features for a manufacturer lookup.

## v0.1.100 (2026-12-13)

## Device compatibility

- Checks available features on first launch, with Shizuku Next setup and download from GitHub. Run **Rescan device features** in Settings after changes.
- Hides unavailable split and pop-up actions. Native pop-up uses direct launch through Shizuku after verifying a real floating window. Verify your device in **Settings → Sidebar → Window support**; Honor MagicOS compatibility is not guaranteed.
- Settings provides **Collapse all tabs** and **Expand all tabs** without exiting.


## v0.1.97 (2026-12-13)

# EdgeSwitch 0.1.97

- Collapse all tabs keeps EdgeSwitch Settings open; Close all tabs dismisses Settings without changing preferences.
- Long-press an app in Settings → Auto Freeze → Manage user and system apps to Add to Home screen. This works with frozen and enabled launchable apps, including system apps after the existing system-tab authentication. Frozen shortcuts use the existing thaw-and-launch path. Apps without a launch screen can pin App info. Published app actions can also be pinned separately. Your launcher confirms placement.


## v0.1.96 (2026-12-13)

# EdgeSwitch 0.1.96

- Optional Live notification capture saves new posts to the existing local archive using Android Notification Access. No root, Shizuku, polling, or old-dismissed-notification backfill. Turn it on in Settings → History → Live notification capture or from the archive. Turning it off stops new saves and keeps existing entries.
- Auto Freeze can use a connected Notification Access listener to check active notification packages if Shizuku is unavailable. It still skips the rule if no authorized source can supply notification state.
- See docs/non-root-features.md for App Usage, notifications, freezer/defrost, task controls, native windows, shortcuts, and other permission options.


## v0.1.95 (2026-12-13)

# EdgeSwitch 0.1.95

- The Pixel Swipe Bridge still works on supported Pixel Launcher builds. Other launchers can use native split through Shizuku when Android exposes the window command. EdgeSwitch checks that both selected apps reach split view.
- If a phone doesn’t expose the automatic path, use the in-app handoff to your phone’s Recents controls. Existing EdgeSwitch floating windows and miniatures are unchanged. A native pop-up handoff is offered when EdgeSwitch freeform isn’t supported.
- Automatic split is not guaranteed across OEM models or OS updates; Pixel app-drawer gestures are not installed into other launchers.


## v0.1.94 (2026-12-13)

# EdgeSwitch 0.1.94

- Shizuku Next uses the same setup as stock Shizuku; no root is needed when it runs via ADB.
- Settings → Apps & links → Dhizuku freezer adds manual Freeze, Defrost, and Defrost and open for user apps using Android package delegation. Dhizuku must already be the device owner. EdgeSwitch does not change device ownership or manage Android system apps through Dhizuku. Defrost the apps in this list before removing Dhizuku.
- Dhizuku is separate from Shizuku Live Recents, window controls, and the regular Auto Freeze schedule.


## v0.1.93 (2026-12-13)

# EdgeSwitch 0.1.93

- Settings is grouped into collapsible Sidebar, Appearance, Search, Apps & links, History, and Backup & help tabs.
- Search EdgeSwitch settings by name or related words. Results show the section and open the appropriate page or highlight the matched control without changing it.
- All matching is local and only runs while Settings is open.


## v0.1.92 (2026-12-13)

# EdgeSwitch 0.1.92

- In Live Recents, swipe a green-dot background row left or right to close its task. EdgeSwitch keeps the entry in Recents and does not freeze the app. Visible and focused tasks are not closed.
- Uses Shizuku first; optional root can be used if previously authorized and Shizuku is unavailable.


## v0.1.91 (2026-12-13)

- **Settings → Supported links** lists Android-declared domains and link types for installed apps, including frozen apps. **Refresh** picks up new or changed apps and removes uninstalled apps. No background polling.
- Android still validates an exact URL before EdgeSwitch offers or opens it. The saved inventory is not a list of verified websites and does not override app link settings.
- Tap the arrow beside a saved web search to fill the search box and edit without opening a browser. Tap the row to open the original search.

## v0.1.90 (2026-12-13)

- **Settings → Search history:** opt into web history, phone history or both. Searches are saved on submission or result selection, never as you type.
- Find past queries from **Search phone** even after they are no longer in Recents. Repeated queries are consolidated.
- Search history is stored locally outside backups. Turn a switch off to hide and stop saving that category. Use **Clear search history** to delete the archive independently of Recents.

## v0.1.89 (2026-12-13)

- Choose an installed browser for EdgeSwitch web search even when EdgeSwitch holds the Android default-browser role. Use **Set as default search browser** in the chooser or **Settings → Web search → Clear default browser** to reset the choice. Android’s default is unchanged.
- Saved web searches appear in **Search phone** while web history is enabled. Private searches still require a compatible browser; no silent switch to a normal tab.
- Recents now keeps up to 100 distinct launches independently of how many you choose to display. Older entries already discarded by previous versions cannot be recovered.

## v0.1.88 (2026-12-13)

### Web and email link routing
- In EdgeSwitch settings, turn on either link handler. For web links, then choose EdgeSwitch as Android’s default browser. Both handlers are off by default.
- Choose a compatible app and optionally remember it. A frozen app uses the existing Shizuku-first enable flow. If there is no website app, a compatible browser opens the original link.
- Email opens a draft in a chosen app. EdgeSwitch does not read inboxes, send email, keep link contents, or run a background monitor.
- Only links sent to EdgeSwitch by Android are handled. Chrome’s in-tab navigation is not intercepted. On the Google app, turn off Open web pages in the app to try external routing.

- The search box now says **Search phone**.


## v0.1.87 (2026-12-12)

Web searches opened by EdgeSwitch can now appear in Recents with a timestamp and the original search engine. Enable Save web searches in Recents under Settings → Web search. History stays on this device; turning off the toggle clears it. Does not read Chrome or Digital Wellbeing history.


## v0.1.86 (2026-12-12)

Optional Google, Bing and DuckDuckGo web fallback after local search, with opt-in online suggestions and a separate browser account toggle. Account off requires a browser that supports private Custom Tabs. Recents now offers a direct Usage Access shortcut and an app-only last-use fallback based on observed Android sessions.


## v0.1.85 (2026-12-12)

Recents now shows matched, completed foreground session durations beside the last launch time when Android Usage Access is enabled. Reads usage history on demand without continuous tracking. Leaves the duration blank when Android has no reliable match.


## v0.1.82 (2026-12-11)

- Compact mode opens directly to Recents. The top toolbar and idle search bar are hidden, and the list uses the full width of the floating panel.
- Tap Show keyboard to search in the same panel. Results stay above the keyboard.
- Settings → Recents limit lets you choose 1–100 entries; the default is 20.

Normal mode and the floating app window engine are unchanged.


## v0.1.81 (2026-12-11)

- Panel styles are now above colors and Apply stays visible as you scroll.
- The Custom color tile no longer stretches and hides the styles.
- Applying an appearance updates an already-open main EdgeSwitch panel without restarting the sidebar or clearing the search.


## v0.1.80 (2026-12-11)

Open EdgeSwitch settings → Appearance to mix and match three independent choices:

- Mode: Follow system, Light, or Dark.
- Color: Wallpaper, Lagoon, Jade, Ember, Orchid, Graphite, or your own hex color.
- Style: Soft (the original look), Arc (rounder cards and controls), or Outline (visible borders and sharper corners).

Preview changes before applying them. Your appearance is included in EdgeSwitch backups. This update does not change the floating-window engine or need extra permissions.


## v0.1.84 (2026-12-10)

The Recent tab now shows the last recorded launch beside each app or action. Recent launches show “Just now” or minutes ago. Older ones show the local time, with the date if it was on another day.

This uses EdgeSwitch’s existing launch history, requires no new permission or background polling, and leaves untimed older entries blank.


## v0.1.83 (2026-12-10)

Built from the selected 0.1.76 baseline, with no changes to floating-window dragging.

- Search results show their saved tags.
- Frozen app icons keep their native or icon-pack artwork in greyscale.
- Hold an app and tap **Rename app**. Search by either name or restore the original name.
- Panel subpages have Back navigation. **Back returns to previous panel page** in Settings controls Android Back; on-screen Back still works when it is off.

The release uses the same update certificate as 0.1.76.


## v0.1.79 (2026-12-10)

EdgeSwitch 0.1.79 adds a visible Auto-import switch next to Import in the notification archive, found under Notification import & archive in EdgeSwitch settings.

Turning it off pauses both the timer and power-connection imports. Saved notifications and the selected schedule are kept, and Import remains available for manual use. Turning it back on resumes the selected schedules. Existing import permissions and supported-device requirements are unchanged.

This does not override Android's restrictions on showing the EdgeSwitch handle in Android Settings.

## v0.1.78 (2026-12-10)

The corrected release based on 0.1.76. Includes all 0.1.77 panel changes and adds last-launch times to Recent rows: relative minutes for the first hour, then local clock time and date when needed. Existing entries with no recorded time stay blank. No new permissions or background tracking.

This APK uses the existing release signer and internal Android build number 87, newer than 0.1.84 (85). If the 0.1.83 or 0.1.84 updater does not offer this lower display version, install this APK directly over the previous one. The floating-window engine and Pixel Swipe Bridge are unchanged.

## v0.1.77 (2026-12-10)

Rebuilt from the selected v0.1.76 source, without changing floating-window dragging or the Pixel Swipe Bridge.

- Saved tags are visible in search.
- Frozen apps keep their native or icon-pack icon in grayscale.
- Long-press an app to rename it inside EdgeSwitch or restore its original name.
- Subpages have a Back button; the Back gesture behaviour is configurable in Settings.

For the same changes plus launch times, install [0.1.78](https://github.com/tbzmike/edgeswitch/releases/tag/v0.1.78). These corrected releases have higher internal Android build numbers than the earlier 0.1.83 and 0.1.84 APKs. If your in-app updater still shows no update on one of those higher display versions, use the 0.1.78 APK directly.

## v0.1.76 (2026-12-10)

## EdgeSwitch 0.1.76

- Live miniatures move clear of floating windows and their controls when there is space.
- In tighter layouts, they use a compact preview and return to their saved position when clear.

This release packages the selected 0.1.76 baseline, with the exact signed APK and matching source ZIP. It updates in place from compatible releases signed with the same certificate (0.1.62 and later). Versions signed with the earlier certificate need a backup, uninstall, clean install, and restore. Android does not install 0.1.76 over a higher version code as a normal update.

The source rebuild reproduced the supplied signed APK byte for byte. This release does not claim to fix every Android fullscreen transition.


## v0.1.72 (2026-12-09)

- Split-screen picks and saved pairs can include frozen apps. EdgeSwitch re-enables only the selected apps that need it after both are chosen, before handing them to the native split launcher.
- Uses the existing automatic-enable permission: Shizuku first, then root only if opted in. Saving a pair does not thaw its apps.
- No Pixel Swipe Bridge update or additional background service.


## v0.1.71 (2026-12-09)

- The row split-screen icon now dismisses the keyboard and hands focus back to the panel before opening the second-app picker, matching the long-press route.
- No change to the Pixel Swipe Bridge, the native split-screen handoff or the release signer.
- Android 16 CI exercises the row icon with the keyboard open and verifies that second-app search still works. Actual split with the PixelOS launcher bridge is not exercised by that emulator.


## v0.1.70 (2026-12-09)

Hold and drag the sidebar handle anywhere in the usable screen area, or choose a bottom, middle, or top preset. The Sidebar handle settings control size, orientation, style, colour, opening gesture, position lock and vibration. The handle stays outside the system navigation strip and lifts above the keyboard when needed.


## v0.1.69 (2026-12-09)

App rows, including search results, now have split-screen and floating-window shortcuts on the left. The app label and icon stay a separate fullscreen tap target. Duplicate aliases from older shortcut sources no longer repeat in the long-press menu. Android split-screen still uses the existing compatible Pixel Launcher bridge.


## v0.1.68 (2026-12-09)

Restores live miniature and floating windows after unlocking even if the usual unlock broadcast is delayed. Recovery checks are limited to a short wake window and never intentionally reveal windows on the lock screen. Tested on the Android 16 emulator; behavior on individual ROM builds can differ.


## v0.1.67 (2026-12-09)

## Keep floating sessions through screen-off

Locking the phone now hides miniature and floating controls without tearing down live window previews or closing the app. On unlock, EdgeSwitch reattaches each validated preview to the same task.

**Keep live windows running with screen off** is on by default in EdgeSwitch settings. Turn it off to suspend live display output while locked and still return to the same window session. The lock screen stays private. Android and the app still control whether particular media can play while locked.

This uses the same signing key as 0.1.66.

## v0.1.66 (2026-12-09)

## Clearer app description downloads

User-installed apps, including frozen apps, are checked first. System apps are checked last, and system packages without app code are skipped without contacting stores.

The download screen shows a progress bar with the actual package count, percentage, current app and store. The report groups full and partial descriptions, missing listings, lookup errors and skipped system resources. Tap a category, then an app, to see the store-by-store details. Unprocessed apps are counted separately after cancellation.

Descriptions still download only when requested. This update uses the same signing key as 0.1.65.

## v0.1.65 (2026-12-09)

## Search app descriptions offline

Open **Settings → App descriptions → Download or refresh descriptions**. EdgeSwitch checks Google Play first, then F-Droid, Aptoide, Uptodown and APKPure for a matching public description. It saves the full text and **What’s New** when available; a short summary is marked partial. **View last download report** shows full, partial, failed and unchecked counts, with store-by-store reasons where applicable. Some listings are inaccessible or don’t publish release notes. Downloads run on demand while this screen is open and do not send your files, links or search terms.

The floating **Open with** and **Share with** pickers search compatible apps by description. To search saved descriptions in the main panel, turn on **Search app descriptions in the main panel** under **App descriptions**. It’s off by default and normal matches rank first.

This APK installs over 0.1.64 with the same signing key.


## v0.1.64 (2026-12-09)

## Search apps in the floating picker

Type an app name or package name in **Open with** or **Share with**, including the link picker and Files tab. Clear the search to show all compatible choices again. Frozen app handling and saved defaults are unchanged.

## Installation

Installs over 0.1.62 or 0.1.63 using the replacement signing key. If you still have a build with the original signing key, back up, uninstall, install, and restore.


## v0.1.63 (2026-12-09)

## Auto Freeze

The screen-off timer now applies to checked user apps and checked eligible system apps. Charging, foreground (including Live Recents when enabled) and active-notification exceptions still apply. Core Android components, the active home and keyboard, and active device admins stay protected from automatic system-app freezing. Review checked System apps before the next timer run.

## Installation

Installs over 0.1.62 if it uses the replacement signing key. For an older build with the original key, export a backup first, uninstall, clean install and restore.

## v0.1.62 (2026-12-09)

## Important: new signing key

EdgeSwitch 0.1.62 cannot install over an older EdgeSwitch build signed with the previous key. Before uninstalling, export an EdgeSwitch backup to Downloads or another location outside the app. Then uninstall, install 0.1.62, restore the backup and re-enable Android permissions. If you aren’t ready to migrate, keep your current install.

## Freezer

- Unlock the System apps tab with your phone lock to select, freeze or defrost eligible preinstalled apps.
- Core Android components and your active home and keyboard stay protected. System selections are not included in scheduled Auto Freeze.
- Shizuku is tried first; root remains optional.


## v0.1.61 (2026-12-08)

Refreshes local search data once when the EdgeSwitch search keyboard appears. No background polling.


## v0.1.60 (2026-12-08)

Share detects links in text, lists installed apps that support the website and web browsers separately, and lets you choose a URL when a message contains several links.
Settings now offers a manual installed-app list export. Nothing is uploaded automatically.


## v0.1.59 (2026-12-08)

Share and Open with explain supported formats. Broad matches are hidden by default. Long-press an app for details and optional Google Play or F-Droid lookup.


## v0.1.58 (2026-12-08)

Freeze all from the snowflake or search, and Defrost all from search, now act on selected apps after device authentication without opening a review list.


## v0.1.57 (2026-12-08)

The EdgeSwitch panel and handle stay above the on-screen keyboard. The handle returns to your saved position when the keyboard closes.


## v0.1.56 (2026-12-08)

- Search for Freeze all and Defrost all in EdgeSwitch, or find both shortcuts by long-pressing the EdgeSwitch launcher icon.
- The panel snowflake opens Freeze all for your selected apps.
- Review the selected apps and untick any to skip before confirming. Existing Shizuku-first and optional Freezer lock are unchanged.


## v0.1.55 (2026-12-08)

- Fix the Android parser that prevented Live Recents from showing green dots.
- Prefer ADB-started Shizuku for Live Recents and Freezer, with root available as an optional fallback.
- Freezer keeps its selected-app and screen-off safeguards. Ordinary Recents still works without Shizuku or root.
- Built-in notification history import and native managed floating controls retain their previous root requirements.


## v0.1.54 (2026-12-08)

- Check Live Recents root access directly from Settings, without enabling Auto Freeze or automatic thaw. The check distinguishes missing Magisk authorization and unavailable Android task information.
- Recents directs you to Settings when live status is unavailable. A slower Android task query has extra time, without increasing the refresh frequency.


## v0.1.53 (2026-12-08)

- Recents keeps up to 20 entries and shows a green dot once per opened app that still holds a live Android task. The top shows the total, and the rows distinguish foreground from retained background tasks. Service-only wakes do not count.
- Settings → Live Recents is on by default. Turn it off to stop task snapshots and hide the dots and count. The normal history and other Auto Freeze rules stay on.
- When enabled, Live Recents works with root and the Auto Freeze foreground exception keeps the marked apps unfrozen. Status checks run only while Recents is open or once when Auto Freeze needs it.


## v0.1.51 (2026-12-08)

- Auto Freeze now has independent Charging, Apps with notifications, and Apps on foreground exceptions.
- The notification option checks active notifications once at freeze time using existing root access, with no listener, notification text capture, or polling. Foreground protection uses Android Usage Access. Auto Freeze skips the run if enabled exception data cannot be verified.
- Charging and foreground remain on by default; notification exceptions are opt-in.


## v0.1.50 (2026-12-08)

- Frozen apps have a blue tint regardless of checkbox selection. Filter by frozen status or selection, include apps without launcher icons, and sort by name, package name, or last update.
- The System apps tab uses the phone’s own authentication. System checkboxes are disabled; manual Freeze still shows a warning.
- Optional Lock Freezer on entry (under Settings → Auto Freeze) is off by default. No new background work.


## v0.1.49 (2026-12-08)

- User apps no longer blocked just because they provide VPN, launcher, keyboard, accessibility or similar services. EdgeSwitch excludes itself so it stays available for recovery.
- System apps show a warning before a manual or bulk freeze; Android may still reject a package change. They are not part of scheduled Auto Freeze.
- Bulk actions still affect only checked apps. No new background jobs.


## v0.1.48 (2026-12-08)

- Tap a single Freezer checkbox to select or deselect just that app. Drag down the checkbox column to select a range, with haptic feedback for actual selection changes when Android touch feedback is enabled.
- **Freezer → Bulk actions** lets you freeze or unfreeze all checked apps. Untick apps in the confirmation list to skip them for that run without changing your Auto Freeze list.
- Auto Freeze and its selectable screen-off delay are unchanged. No new idle polling or always-running service.


## v0.1.47 (2026-12-08)

- **Settings → Auto Freeze → Manage user and system apps** opens the Freezer. Search by app name or package, filter by frozen state or selection, and drag down the checkbox column to select or deselect a batch. Drag elsewhere to scroll.
- Long-press a row for Run, Freeze/Defrost where allowed, list controls, App info, compatible settings handlers, Android’s uninstall confirmation and launcher pinning for the app or available shortcuts.
- Choose a screen-off delay of **1, 5, 10, 15, 30, 45 or 60 minutes**. Auto Freeze is off by default. It requires root and Usage Access and only acts on selected user apps. Protected system packages are visible but cannot be frozen.
- No polling, new resident service or live notification capture. Uses one Android alarm for the chosen screen-off delay; Android may defer it. Skips on wake, during media or calls, while EdgeSwitch manages floating windows, and while charging if enabled.
- Frozen apps stop sending notifications until defrosted. Defrost apps in your old freezer before removing it.


## v0.1.46 (2026-12-08)

- **Settings → Enable rules**: for any app, choose specific helper apps, **Every detected game**, or both.
- Launch that app or its shortcut from the EdgeSwitch panel. Using existing root or Shizuku permission, EdgeSwitch enables matching frozen packages before opening the app. No background checks, signal interception, or game launches.
- Game matching uses Android’s game metadata. Add unmarked games by selecting them individually.


## v0.1.45 (2026-12-08)

- **Settings → Enable rules**: pick the app you open and the helper apps you want available first.
- Applies to app and app shortcut launches from the EdgeSwitch panel. Uses only your existing root or Shizuku enable permission. Already-enabled helpers are skipped, and re-enabled helpers stay enabled.
- No background checks, sign-in request interception, or handling of codes. Opening the same app from another launcher does not run the rule.


## v0.1.44 (2026-12-08)

- Pick EdgeSwitch from Android’s Share menu, then choose a compatible app for text or one or several files. EdgeSwitch hands off the selection; you still control any sending inside that app.
- Open and Share pickers start floating and can expand to fullscreen. App rows show the app icon, name, and a small snowflake if the app needs re-enabling.
- Clear a remembered choice for this type in the picker, or clear all remembered Open and Share choices from EdgeSwitch settings.


## v0.1.43 (2026-12-08)

- Choose **EdgeSwitch** in Android’s file chooser to open the exact file in a compatible viewer. Remember a viewer to allow automatic routing; an approved disabled viewer can be re-enabled through existing permissions.
- Preview local images and read Markdown with headings, lists and code styled inside the floating Files tab. Open with and fullscreen are still available.
- Undo removing a pin or a Files favorite, without losing its previous position.
- Enable Compact panel in EdgeSwitch settings for more room. Hold a toolbar icon to see its label. Off by default.
- Pixel Swipe Bridge is unchanged.


## v0.1.42 (2026-12-08)

- Files reopens the last accessible folder and remembers your filter, sort order, and direction. Search terms and previews are not retained between visits.
- Tap the house icon (**Storage home**) to jump to the root of the current volume or granted folder. It keeps your filter and sort settings.
- No added permissions, idle work, or launcher/bridge changes.


## v0.1.41 (2026-12-07)

- Swipe the floating panel’s tabs sideways to see more. Labels stay on one line.
- Files lets you start at internal storage and switch to mounted storage volumes after Android’s optional **All files access** grant. No folder picker is required in this mode.
- Files remains read-only and scans only when you browse, search, or refresh. Android’s protected app folders stay unavailable. **Storage → Choose folder** is still available for narrower access.


## v0.1.40 (2026-12-07)

- Pin profiles' files and folders from floating **Files → Favorites** as read-only references.
- Use floating **Pairs → Create app pair** to choose the first and second app. Open or remove saved pairs there. Launching uses existing native split support on a compatible Pixel Launcher/Bridge setup.
- **App usage** and **Notification archive** open floating by default. Each has optional **Full screen** and state-preserving return.
- Usage refresh stays manual. Existing archive retention/import settings are unchanged.

The signed APK is byte-identical to the one used in the successful Favorites, Pairs and App usage emulator runs. The corrected archive mode-switch smoke uses the same signed APK and explicit UI controls.

APK SHA-256: `c7f16986419f769a0fe80c9c30bc7d99c6c595cf7823f6f5712ebdd7ad80b004`  
Source ZIP SHA-256: `41ba0f92705035728dcbdcf10b1cf6e2895e2548be1a4e7626ce89e838201aef`


## v0.1.39 (2026-12-07)

- The new **Files** tab browses a folder you choose, inside the resizable EdgeSwitch panel.
- Search subfolders, filter media types, and sort by name, size, or modified time in either direction.
- Preview TXT and Markdown as selectable text, or open the selected document read-only in a compatible app. User-selected disabled handlers use EdgeSwitch’s existing app-enable workflow.
- Remember or clear EdgeSwitch’s opener defaults. Full screen is optional.
- Uses Android’s folder picker, no storage-wide access or background scanning.

APK SHA-256: `f35dd2d4f27da8810ea15a6d173ce1de48a023688f453c004106ea13238fb49a`  
Source ZIP SHA-256: `659819ce7d3b6903bd5bf9a532a58fbd5bb8ab0c44e8518ff24bf59b8257eea2`


## v0.1.38 (2026-12-07)

- Smart S Launcher’s Overview, Heatmap, Timeline, Detailed and Installs views are now available in EdgeSwitch.
- Tap the chart icon, grant **Usage access** and tap **Refresh usage**. No live usage tracking or background usage database.
- Android limits detailed events to recent history. Installs uses first install and latest update dates for currently visible apps, not an uninstall log.
- EdgeSwitch Recents, notifications and the existing signing key are unchanged.

APK SHA-256: `f940872ceb7944b21205df8b5611e6d8034189fa8713c1ec0a2c2d7c5dc371e0`  
Source ZIP SHA-256: `fbd0b3c573ab68643af4617816b774bd28435de56289eedaf774870ebb80a2d1`


## v0.1.37 (2026-12-07)

- Typo-tolerant search finds `chat` for `chst` while keeping literal matches first.
- Resize the EdgeSwitch panel from any edge or corner. Portrait and landscape layouts are remembered separately.
- Use **Tags** on a search result to add or remove tags without leaving search.

This APK uses the existing EdgeSwitch signing certificate and installs as an update.

APK SHA-256: `d777893fc74013e0628639f900fd37e2ddd1adc2d62e327ad1bf1ff71fe921fd`  
Source ZIP SHA-256: `e6ab5a77efe6c90137c48c8f1e561c288f268eb613f294515819b1ec4f1ddb27`


## v0.1.36 (2026-12-07)

## Deeper search
- **Refresh** rebuilds the on-device index of nested Settings preferences, Settings entry points, app-published features, and supported shortcuts. The refreshed index is retained locally.
- Deep Settings entries open a verified child page where available, or focus the matching preference in its section. EdgeSwitch never changes the setting as part of search.
- Installed apps can contribute published preferences, network-usage screens and accessibility service settings. Non-public features are not indexed.
- No new permissions, periodic indexing or Pixel Swipe Bridge update.

Validated 114 exported Settings wrapper/resource associations against the PixelOS Settings APK. Local host and signed build checks passed; on-phone opening behavior is not yet verified.

APK SHA-256: `d67e24592b14978a51e4046ca381213e6e2970f9d53925ea68cba11b6d107d07`
Source ZIP SHA-256: `de3382c88630211430e07b67e656e130cc2004302dd3e21d3d18e16a5996c246`


## v0.1.35 (2026-12-07)

## What changed
- Manual EdgeSwitch backups now include the notification archive. Restore merges archived notifications without duplicates and keeps newer entries.
- Back from the notification archive returns to the EdgeSwitch panel.
- Install the signed APK over the previous version; no bridge update is needed. The notification backup ZIP is not encrypted, so keep it private.

The host backup and navigation tests passed. The new gestures and backup flow have not yet been re-tested on the Redmi.

APK SHA-256: `f0595adc596fdc1fa01fb808d681bbb20b164790f5dbf2556b156b68880f8358`
Source ZIP SHA-256: `86fa8d1c31b9ab3b54eea10242b8c2b8c8df9fddf5901bc5ad66ca847261317d`


## v0.1.20 (2026-12-05)

### App shortcuts
- Manual Refresh indexes externally accessible shortcuts from enabled and disabled apps and keeps saved shortcuts when an app is frozen. No background scanning.
- To save launcher-only shortcuts, open **Add or manage saved shortcuts → Start shortcut capture**, choose EdgeSwitch temporarily as Home, tap **Index and save launcher shortcuts**, then restore your preferred launcher. Android cannot reveal unpublished actions or private pins belonging to another launcher.
- After thawing an app, a saved shortcut opens its exact action when available. If Android removed a private binding, EdgeSwitch opens a repair screen without dropping the pin or tags.

The Android 16 emulator passed public and launcher-only shortcut tests and saved-pin recovery. Ice Box itself was not run on that emulator. Install the signed APK over 0.1.18 or 0.1.19; no need to uninstall.

SHA-256:
- APK: `0bde901779603a8125424d6e1ecf01c7959653f405f2dc91da9d619d32865a6b`
- Source ZIP: `7428101d4f1c64379a27f2a4259beab207127087367c45342fd8c3f1bbd0432c`

## v0.1.18 (2026-12-04)

## Manual refresh and quieter idle
- The sidebar’s top Refresh button updates apps, shortcuts, tags, Settings links and optional contacts. Close remains in the footer. Recents update on use.
- No scheduled sidebar indexing. Sleep closes the panel and cancels refresh work. Wake restores the handle without rescanning. Idle floating bubbles no longer trigger repeated checks.
- The sidebar reflows in landscape without losing your search, and the Settings screen uses two columns where space permits.

Tested on Android 16: rotation, sleep/wake, cached reopen, manual refresh and Contacts snapshot behavior. Install this signed APK in place over your existing version.

APK SHA-256: `77e813e3df1d01e6a9056e5861999077c6512c048a44ee5f731f2098fafe334c`

Source ZIP SHA-256: `003603f8ff772efd9fda1f4377830c8d271e63b7f6ffe04d20491f9190c0a86b`

## v0.1.17 (2026-12-04)

## What’s new
- Saved shortcuts and tags remain visible when supported apps are frozen. Android can discard private shortcut links on disable; recreate a missing private link in the original app after thawing.
- Apply a compatible installed icon pack in Settings.
- Save and restore pins, tags, Recents, settings, icon pack selection, and saved window layouts to a file. Android permissions and private shortcut bindings are not portable.
- Check GitHub from the app for newer stable releases. If GitHub limits an in-app request, use the Releases page directly.

Install the signed APK as an in-place update; Android will confirm installation. On Android 16, shortcut/tag retention, icon selection, and backup/restore were verified with test fixtures.

APK SHA-256: `a72e4a84eb2e085ae249b175e58f9ab1bfc55256f5bdce7bbb5686fe70b1ab51`

Source ZIP SHA-256: `6a39ab18700f5ef20885dd66440c8683ff57292ee01a53a90f16541e4a42c458`

## v0.1.5 (2026-12-03)

First open-source release under Apache-2.0. EdgeSwitch opens apps and Android Settings shortcuts from a lightweight edge sidebar. This packaging release does not add floating windows.

The APK uses the same signing key as earlier EdgeSwitch builds.

APK SHA-256: `50842621b476cc04b1211986b673662b5c5745b080f6fccf7b781b32b7ba95e1`

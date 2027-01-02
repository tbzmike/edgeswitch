## 1.0.134

- ADB Shell now contains 215 categorized, searchable command presets with plain-language descriptions, app/path input prompts and review before Run. All presets are searchable in the panel; the bundled local semantic vector and HNSW index uses the existing optional language model without rebuilding other indexes.

## 1.0.133

- New local ADB Shell powered by authorized built-in or external Shizuku: command editor, live output with stop, command examples, Logcat presets, bookmarks, optional local history, output filtering, copy and text export. Commands run only on explicit confirmation; no background execution or direct-root fallback.

## 1.0.132

- Keep both popup and split controls selectable on every external link, browser, frozen handler and searched app row, plus shared-content and file chooser rows. A selected window action can wait for the authorized engine instead of being greyed out; incomplete checks have a deadline and can be retried. Exact link validation, source-task confirmation, and actual window verification are retained.

## 1.0.131

- App Lock has been removed at the owner’s request. Its settings, activity picker, password prompts, services, tile and widget are no longer included. Previously configured rules are inactive; applications are no longer gated and previously hidden notifications may be visible in the archive. Existing Freezer authentication, Android screen lock, all other app settings and functionality are unchanged.

## 1.0.130

- Remove repeated read-only warning toasts in the Advanced App Lock Activity Browser. Read-only entries keep their inline status, and expandable entries remain browsable. Selection and authentication behavior remain unchanged. Permit ordinary screenshots of the authenticated activity/app catalogue only; credential prompts and recovery screens retain their protections.
- Extend opt-in eligibility to known ordinary built-in YouTube, YouTube Music, Calendar and Notes apps, with the same critical-role and supported-activity checks.

## 1.0.129

- Fix Enter submission in Horizontal Simple when the retained vertical search preference is bottom-up. Use the actual current ranked result adapter across all four modes; refuse stale query results.

## 1.0.128

- Make Advanced App Lock Activity Browser a protection picker only. Tap a package to browse its declared activities, long-press to select an eligible package or activity, use checkboxes to select multiple independent rules, and use Options for individual rule configuration and optional screen-header marking. Read-only protected entries never launch from this browser or create rules.

## 1.0.127

- Horizontal Simple keeps ordinary search results in the same scrollable horizontal strip, preserving their actions and ranking. The panel shortcut cycles through Full, Compact, Simple and Horizontal Simple directly.
- Advanced App Lock broadens its searchable catalogue to Android-discoverable installed packages and declared activities, including non-launcher, disabled and ROM entries. Existing eligible apps and exact supported activities remain selectable; non-launchable and protected system/control entries remain discoverable but read-only. Security and recovery controls are not locked out.

## 1.0.126

- Keep an already-attached single native floating window’s controls when Android confirms the same task and final gesture geometry. A following drag starts from the latest observed bounds; topology changes and uncertain states still rebuild controls. Avoids losing a resize gesture during redundant overlay recreation.

## 1.0.125

- Correct the recent exact floating-child launch provenance parser for Android history records whose numbering is aligned with spaces. Caller UID, package, task, user, age and existing visibility/focus checks remain required.

## 1.0.124

- Simple · Horizontal is selectable beside Full, Compact and original Simple. A wide, independently resizable panel uses the existing Simple app cards in a virtualized left/right scrolling strip, with larger icons, actual running status, launch times/durations, app shortcuts, visible scrollable tabs and bottom search/controls. Search results use the existing vertical list while typing; files and other subpages remain unchanged.
- Horizontal swipes scroll the cards. Eligible green-dot background apps retain the explicit Close background app action on long press, rather than accidentally closing during carousel scrolling. Full, Compact and vertical Simple gesture behavior is unchanged.

## 1.0.123

- Optional separate App Lock themes and a user-selected favorite image behind the clearly labelled lock screen. The image is reduced locally to a maximum 1080-pixel side, metadata is discarded, and no storage URI, cloud upload or background camera access is retained.
- Authenticate once to temporarily unlock a chosen set of existing eligible whole-app rules for 5, 15 or 30 minutes. Other rules remain in force; screen off, timeout, process death, detector loss and protection changes clear the in-memory session. No Android settings, permission or administrative control lockout.

## 1.0.122

- Optional separate local App Lock password, salted PBKDF2-HMAC-SHA256 verifier and bounded retry delays. It replaces biometric/device-credential prompts for selected eligible user apps and dedicated App Lock management screens when configured. Remove it from authenticated App Lock settings to restore device authentication. Existing trusted contexts and re-entry grace still apply. Phone screen lock and Android Accessibility are still required. Android Settings, package installer and administrative permission controls remain available. This is ordinary app privacy, not a device-supervision or anti-removal mechanism.
- Advanced App Lock now permits selected ordinary built-in calculator, gallery and music packages where Android reports them as noncritical. System-managed Device admin apps can be found in the Activity Browser and general settings search for navigation only. Android settings, installer and permission/admin controls remain accessible.

## 1.0.121

- Ordinary Accessibility Keep Alive: when a selected, previously Android-authorized and connected service retains its exact authorization while its package is genuinely frozen, a continuously observed in-memory restart-only witness can queue the existing optional one-time reconnect after actual thaw. Revoke-on-freeze and exact launch rules are not required, still optional and off unless configured.
- No automatic first-time grant, no service-only package thaw, no global accessibility toggle, no extra polling while frozen and no recovery for deliberately paused, changed, unverified or restricted authorization. Existing engine, freezer exceptions, optional explicit disable/enable and scoped rules remain. Android controls service binding; a sole service may not be safely cycleable without another authorized connected service. Physical OEM testing is separate from emulator evidence.



## 1.0.120

- The existing authorized built-in Shizuku-compatible engine now prepares its native manager binder for an already-approved live user-service start if Android removed its separate manager process. It rechecks the manager/client identities and live record first. The original token and permission checks remain required; no new permission, polling, temporary whitelist or force-stop override.
- Keep GPS on remains supported on Android 11 and later. Keep mobile data on is available on Android 13 and later. Android 11–12L may report stale cellular registration properties even when the modem is actually unregistered. Those versions cannot establish safe current subscription eligibility through an explicitly location-renouncing call; mobile-data restoration is therefore unavailable, with no privileged radio read/write or additional resident data-only observer. A previously opted-on setting is paused and can be cleared; ordinary sleep policy is not overridden by an unavailable guard.
- Android 13 may require opening EdgeSwitch after a package update. Native exit-history testing found the same USER REQUESTED/FORCE STOP classification for in-place replacement and deliberate stop, so the existing safe refusal remains. An explicit Force stop is never bypassed.
- Existing system-app Auto Freeze safeguards, ordinary freezer exceptions, accessible service rules, file management and sidebar behavior are retained. Physical Pixel, HyperOS, One UI, ColorOS, realme UI and MagicOS compatibility is not guaranteed by emulator tests; Android/OEM restrictions and user-granted engine authority still apply.

## 1.0.119

- System Auto Freeze now checks Android's actual critical roles, including current dialer, SMS app, emergency calling handlers, Home, input methods and active administrators. A role that cannot be verified is treated as protected; an old saved selection can be removed from the System apps screen without changing that app.
- Confirm actual Android package state after the authorized freezer command. Distinguish accepted but pending, unverified, rejected, unavailable and protected targets. Never immediately issue a duplicate through a different provider when a mutation may still be settling. Confirmation uses only bounded, temporary observation; no new persistent poll or service.
- System Auto Freeze still requires a secure device lock; ordinary selected user apps keep the existing locking settings and exceptions. Manual authenticated thaw remains available for previously frozen system apps. Android or manufacturer policy can still prevent changes; a result is not reported as frozen until verified.
- Existing sidebar recovery, GPS/data guards, Keep Alive, and app-launch rules remain. See build provenance for the exact native emulator test scope; physical manufacturer compatibility is not guaranteed.

## 1.0.118

- **Sidebar recovery:** The previously enabled sidebar now requests Android-managed sticky recovery on all supported manufacturers by default, with a setting to disable it. Dismissing Recents does not stop the foreground sidebar; optional authorized Shizuku watchdog remains separate. A true Force stop remains effective until explicitly reopening EdgeSwitch; manual Stop stays off. No additional monitor or polling.

- Independent opt-in Keep GPS on and Keep mobile data on guards, default off. Both reuse one foreground monitor in the existing app process. Mobile-data restoration targets only the verified default active subscription, pauses on airplane mode, roaming or uncertain identity/restrictions, and uses authorized built-in Shizuku only. Idle-sleep mobile data disable is skipped only while the data guard is enabled. No location readings, polling, roaming/default SIM changes or unrelated radio writes.

- Resume a previously enabled sidebar automatically after in-place package updates (default on, separate opt-out). No Settings Activity opened. Explicit stop, overlay permissions and existing separate boot/engine recovery settings remain respected; opted-in radios monitor resumes when Android permits.

## 1.0.117

- Add opt-in Keep GPS on; event-driven master Location restoration using authorized built-in Shizuku only, with bounded retries and status. No GPS fix requests, unrelated setting writes, separate root/external Shizuku fallback or administrator restriction bypass.

## 1.0.116

- Add explicit Enable and Disable actions for individually consented accessibility services, also available in existing app-launch rules. First authorize the exact service in Android Settings; no silent first grant. An explicit stop pauses Keep Alive until a proven, permitted restart. Consent-bearing rule edits/removals are confirmed only after a checked background disk commit.
- Optionally revoke an individually selected service only after its app is actually frozen, respecting existing freezer rules and exceptions. Cold Quick Freezer and Auto Freeze initialize the configured observer before observing a new verified freeze. A verified thaw can restore its prior authorization, or defer restoration to a selected exact shortcut/activity rule. This enables a dedicated Smart Select shortcut without restoring the service for unrelated utilities in the same app.
- Scoped rules match the exact published shortcut ID or supported activity route from EdgeSwitch. Thaw the app normally, enable the selected service, verify Android's authorization and connection where supported, then launch. Root fallback and Shizuku require existing user authorization. No global accessibility toggle, automatic first grant, unrelated service changes or service-only app thaw. A scoped launch may need the optional per-service verified-thaw restart to reconnect after Android suppresses a crashed service. An uncertain grant, native revocation, Android policy or loss of proof may require manual Android authorization again. See docs/ACCESSIBILITY_ACTIONS.md.
- Retains 1.0.115 removable storage, 1.0.113 file selection and 1.0.112 card swipes. Transient saved shortcut launchers preserve the source task beneath translucent publisher destinations. Physical device/ROM confirmation remains required.


## 1.0.115

- Files → Storage lists Android-reported removable memory cards and other shared storage independently of All files access. Mounted readable cards have their own storage location and UUID; unavailable or read-only storage is explicitly described instead of hidden.
- If direct access is restricted, select **Choose folder on [card]** to use Android’s existing folder picker. A card adopted as private/internal storage may not expose a separate public volume. Only Android's real mounted shared volumes or explicitly granted document folders are used; no root bypass and no new storage permission requested automatically.
- Mount/eject changes refresh the visible Files panel and invalidate cached entries on demand; the listener stops when the file panel closes. Existing selection, share, ZIP, favorites, recents and scoped mutation controls remain. Read-only volumes cannot be changed. Physical memory-card/OEM testing remains separate from emulator verification.

## 1.0.113 (private device test)

- Select individual files and folders with checkboxes, or Select all for the current loaded Browse, Favorites or Recents listing. Selections reset on scope changes; the lazy all-minus-exceptions model avoids allocating a row record for every file in huge folders.
- The contextual actions include Share, single-file Open with, compatible multi-file Open with, aggregate details, add/remove favorites, remove opened history, ZIP archive creation, single-item rename, shared-storage copy and same-volume move, copy names/locations and confirmed permanent deletion.
- ZIP generation shows honest item/byte progress; long operations run on an existing on-demand file worker. Cancellation and failures are reported. File writes stay inside canonical shared paths or provider-authorized SAF documents, refuse protected roots/symlinks and never broaden read-only URI handoff grants. ZIP and copy do not overwrite existing items; folder operations can partially complete if interrupted.
- Retains private 1.0.111 performance evaluation and 1.0.112 gestures. Physical-device smoothness and OEM provider behavior remain to be validated; this is not a public release.

## 1.0.112 (private device test)

- Horizontally swipe the body of a rendered card without a green running dot to switch to an adjacent visible tab in Full or Compact, even when Recents fills the entire panel. Left = next; right = previous. Empty-space gestures remain.
- Green-dot cards never navigate tabs. Only eligible background tasks can close using the existing live Android authorization, protection and task checks; foreground, unsupported or otherwise protected cards remain no-op. Route is captured at touch-down from the actual rendered badge and row identity.
- Child controls (shortcuts, floating/split actions, notification/tag controls and long-press green-dot reason) retain their normal taps and long presses, not tab navigation; horizontal drags on controls are cancelled. Vertical scrolling, simple mode's lack of hidden tabs and visible-tab boundary behavior are preserved.
- Based on the private 1.0.111 evaluation. No new broad animation performance claim; on-device confirmation is still required.

## 1.0.111 (private device test)

- Reuse recycled shortcut controls and icon backgrounds, avoid unchanged label/layout rebinding, and defer advisory package checks until the entrance or an active scroll finishes. Actual app launch and freezer checks remain authoritative.

- Retain the exact 1.0.110 entrance scheduler and window/opacity rendering. A separate experimental scheduler/render approach regressed Android 14 native presentation in controlled tests and is not included; all configured motion and controls are preserved.
- Move UI package state reads off the render thread using bounded, stale-response-safe event-driven snapshots. Actual launches and freezer/authentication checks remain authoritative. Invalidate only changed-package native icon entries, coalesce row refreshes, and repair underfilled viewports only after scrolling settles.
- Actual native animation, scroll, tab, and launch frame pacing comparison with exact 1.0.110 baseline, 1,000+1,000 histories. No physical battery or phone-smoothness claims from emulator measurements.

## 1.0.110

- Full panel and quick Freeze All / Defrost All use the existing Lock Freezer on entry setting for ordinary selected user apps, even without a configured device credential. With lock On, native authentication remains mandatory. System app changes retain their independent credential requirement; a mixed unsecured batch skips protected system targets rather than blocking ordinary user apps. No changes to automatic freeze exceptions or selection.

- Automatically detected app-launch rules now distinguish truly missing helpers from installed disabled helpers. Missing/uninstalled helpers stay in the saved rule and are marked skipped in the local report; they do not repeatedly generate a permission warning. Explicit EdgeSwitch launches and manual tests still fail closed if a configured dependency is missing. The settings editor lets you remove obsolete helpers.
- Passive rule observation coalesces repeated window events (3 seconds after a normal completion, 10 seconds after a genuine failure) and rate-limits repeated identical helper warnings. Relevant package changes and verified freezer changes invalidate the check immediately; existing selected helpers continue to thaw when available. Identical passive diagnostic records are reused for five minutes rather than repeatedly written. Event delivery is disabled when neither app-launch rules nor handle exclusions need it.
- Idle exception checks no longer pre-bind a privileged Shizuku UserService when no Live Recents or notification read is needed. Keep Alive unregisters passive observers when no selected service remains explicitly armed, then restores observation on explicit Resume. No new timer, poll, wake lock, or auto-enable permission is introduced; all existing freeze exceptions and security checks remain.
- Battery runtime checks measure avoided work, not physical Redmi battery percentages; physical power use and Wispr-specific binding remain device-test matters.

## 1.0.109

- Optional one-time, selected-service-only accessibility restart after verified thaw, if Android has not connected the already authorized service. Explicit per-service consent required; no global switch, unrelated authorization changes, new permission grants or repeated retries. Separate actual connection diagnostic. Android / OEM binding remains platform-controlled.

## 1.0.108

- Swipe horizontally on blank space in the app list, outside any app card, to switch to the previous/next visible tab. Running appears only when supported and nonempty; hidden tabs are skipped, and first/last tabs do not wrap.
- Full mode uses its existing tab order. Compact supports its visible Recent/Running pair. Simple has no tab strip and remains unchanged. Card swipes retain existing background-task close behavior where authorized; a deliberate horizontal swipe on a card that cannot be closed is a no-op rather than an unintended tap/launch. Swipes beginning on any card do not change tabs. Vertical-first/mixed movements, canceled gestures, keyboard/search, subpages and resize grips preserve their existing behavior.
- Keep 1.0.107 Accessibility Keep Alive independent freezer behavior and explicit rearm diagnostics. Multiple selected services removed in separate events during one verified frozen package are collected monotonically inside the bounded window, never after thaw. Unrelated changes or re-additions discard proof. Preserve prior chooser/window controls and history. No new idle background work.

## 1.0.107

- Keep Alive never changes Freezer selection, excludes a selected application, or unfreezes an app just for accessibility. Optional before/after freeze observation errors cannot veto an actual authorized freezer operation. Existing separate notification/foreground/Bluetooth/pause/system/safety rules are preserved.
- Copy Keep Alive diagnostics distinguishes the latest selected-package automatic/manual freeze decision from native authorization and Android-reported connection; records why a recovery observation was not captured or became invalid, without copying unrelated services, private content or credentials. Selected-but-unarmed consent is explicit; after an absent/unverified authorization, enable that exact service in Android Settings and tap Resume before freezing.
- Separate bounded in-flight backend confirmation from post-confirmation freeze loss observation; a slow confirmed freeze no longer consumes the entire observation interval. Unconfirmed/expired, unrelated changes and revoked/unknown consent still fail closed. No authorization or AppOps changes outside the existing exact verified restoration. Android controls service process reconnection.
- Preserve 1.0.106 native policy, 1.0.105 chooser and 1.0.104 managed controls. Physical Redmi/Wispr verification needed before publishing.

## 1.0.106

- Accessibility Keep Alive retains an exact verified freeze-loss proof across a bounded post-thaw Android service-registration interval, including automatically enabled rule helpers; it does not discard proof merely because the service declaration is temporarily unavailable. A single pre-dispatch engine-connection retry is allowed only while the exact proof is unchanged.
- Check Android's current device-admin and native restricted-settings policy, including the actual read-only enhanced-confirmation decision when active. Recognize verified unrestricted legacy DEFAULT on Android 15/16; explicitly restricted or unverified policy fails closed. Never change AppOps, global switch, unrelated authorizations or previously unapproved services.
- Prefer the already-authorized built-in (or active external) Shizuku; only an explicitly opted-in root backend may retry a confirmed pre-write connection/policy-check incompatibility. Never fall back after a restriction, changed authorization or uncertain write. Copyable local diagnostics show selected-service native authorization/connection before and after the last recovery and provider/result. Report whether Android authorization is retained/restored, no verified proof exists, or Android reports the authorized service connected. Do not launch a frozen target solely for Keep Alive or force Android to rebind by toggling a permission. Process restart or intentional revocation still requires explicit resume if no continuously observed proof remains.
- Preserve 1.0.105 chooser and 1.0.104 physically confirmed managed floating controls. PixelOS physical confirmation required before publication.

## 1.0.105

- Chooser split uses actual Android task identity and the existing native split verification approach; do not reject a covered app or declared resize flag alone. When Android cannot identify the caller uniquely, select the original running task explicitly, with no arbitrary source selection. Android may still refuse a particular task pair.
- Show real app icons before app names, including enabled and frozen link targets, and keep exact link preview/copy unchanged.
- Search other installed apps by label or package in the web-link chooser. If no verified link handler exists, open only the explicitly chosen launcher (with confirmation), without sending the URL or changing defaults. No background app scan or link transfer to an unverified app.
- Preserve the ordinary panel and managed floating controls from 1.0.104. Physical device confirmation of chooser split is required before publication.

## 1.0.104

- Preserve the physically confirmed managed floating panel behavior from 1.0.103; no changes to its native controls or exact link Copy action.
- Ordinary split recognizes the real same-user app task after a clicked launcher (including redirects/aliases), preserves an already-visible first app page, allows Android's native controller to determine resizability, and verifies both actual selected panes. Prefer the existing compatible, ready Pixel Recents bridge; no automatic Settings fallback.
- When the user explicitly selects a pair, thaw only its disabled destinations with already-authorized Shizuku or existing authorized root/Dhizuku, irrespective of the unrelated general automatic-enable preference. No permission grant, preference change, unrelated thaw or background work.
- Copyable stage-specific ordinary split diagnostics include selected app/task identities and provider capability, without URLs or content. Physical PixelOS confirmation is required before publication.

## 1.0.103

- Show the exact original selected web, shared or scanned link in its chooser with a compact expandable text row and explicit Copy link action. No app is launched, and private attachment URIs are not shown.
- Restore the existing managed floating engine as the preferred route when its separate root consent is already granted. Exact chooser actions no longer change the ordinary panel native-popup preference.
- Show copyable window diagnostics, and request explicit confirmation before pairing a uniquely visible source when Android omits the original caller. Native popup does not repeat a failed task transition.
- Physical Redmi/OEM confirmation is required before a stable release; native OS controls and Android task policies vary.

## 1.0.102

- Apply the selected app artwork scale directly to visible and recycled Full, Compact and Simple panel rows. Width-aware measurement prevents clipping on narrow custom panels while preserving the selected scale whenever it fits; shortcut controls and icon cache remain unchanged.

- Keep Alive now lists Android-recognized accessibility services as well as package declarations, including non-exported services that Android can bind. Search app and service labels, retain disabled-app declarations, and display unverified authorization entries as read-only; no permission is granted or regranted from a catalog entry.

- Fix external chooser split-screen checking when a link supplies a web referrer rather than an Android package. Read the actual Android activity/caller record through already authorized Shizuku (ADB or root mode), verify the original task, and explain/retry an unavailable split route. No unrelated task fallback.
- Improve exact-content popup with one same-task Shell transition retry and verify actual freeform geometry; an unsupported target gets an explicit warning and returns to the original task when safely possible. Normal link, share and file routing stays unchanged.

## 1.0.101

- Optional Accessibility Keep Alive (off by default), searchable exact services from enabled or frozen apps. Select individual services, or choose several from one app; first authorize each in Android Accessibility Settings.
- Tracks authorization and signing identity; when an EdgeSwitch-initiated freeze demonstrably removes only target service authorizations, attempts a narrow restoration after verified thaw using already-authorized Shizuku or explicitly opted-in root, if Android policy permits. No service is granted for the first time, no frozen app is thawed for accessibility, and unrelated settings and global disable remain untouched.
- Settings changes, package changes, launch, reboot and update verification are event-driven. Android normally reconnects services whose authorization remains intact; ambiguous or intentional disabling, lost proof after process death/reboot, unsupported policy checks or signing changes require explicit user action. Does not force restart or toggle an authorized but disconnected service. No independent background polling.

## 1.0.100
 
- App launch choosers for exact links/email, web searches, shares, received files and the Files panel show separate accessible popup and split-screen actions alongside their unchanged normal-row launch. Incompatible/unsupported/protected targets are explicitly disabled.
- Window launches revalidate the original target, thaw through the existing controlled path, keep the exact URI and temporary read grant in ordinary Android intent delivery, and use only bounded task metadata for privileged layout operations. Split requires an unambiguous same-user source task; actual non-overlapping visible split geometry or popup task geometry must be observed before success is reported. No generic-app or wrong-task fallback.

## 1.0.99

- Download verified updates automatically when Android provides an unmetered network and sufficient battery/storage; optional off switch, progress/Pause/Resume/Stop, no automatic installation. Existing explicit notification opt-out is respected. Manual download works inside EdgeSwitch.
- Correct an Android foreground-service lifecycle crash after rapid Stop and new download; stale notification actions no longer launch foreground services. Both manual and scheduled transfers use the same trusted redirects, range resume, SHA-256, package/version and original signer checks.
- Includes the following audited refinements from the unpublished 1.0.98 candidate.

- Search reuses normalized query terms across catalog rows, avoids unnecessary fuzzy work, and shares one failed-shortcut snapshot during a search render. Existing fuzzy/alias/tag matching, hidden-shortcut search, recents and all panel modes are preserved.
- Settings-scoped search includes real app-published preferences and network/accessibility settings, with the same launch-time validation. Added Android's app usage and notification bubble settings and additional public system Settings routes when the device exposes a suitable system handler. Not every ROM exposes every route.
- Auto Freeze diagnostics shows a read-only provider/access/safety snapshot and aggregates the last recorded decisions without running freeze commands or reading notification text. Configured root is not proof of working root.
- Screen AI tolerates a single no-focus transition after dismissing the panel, and cancels a bounded text retry cleanly without a sleeping worker. Existing foreground, permission, secure-window, sensitive-content and cloud-review protections remain unchanged.

## 1.0.97

- Optional new-app freezer enrollment: only genuinely new eligible installations; no upgrades, existing apps, or protected roles are automatically added. Normal freeze rules and exceptions remain.
- Optional standard whole-app and advanced independently identifiable activity/screen protection, with native device authentication, configurable rules and explicit permission diagnostics. See App Lock settings and [security/compatibility notes](docs/app-lock-acceptance.md).
- Portable App Lock backup/restore authenticates both operations and merges valid app/activity rules and authentication/relock choices; no passwords, biometric information, private screen identifiers or trusted locations are exported.

## 1.0.96

- Quicker floating-panel opening and scrolling: retain the 1,000-entry history, cache decoded histories and catalog keys, and merge only the newest web rows needed for the displayed limit. No history entry is removed.
- Load visible app and settings artwork off the layout thread with bounded work, recycled-row identity checks and package/configuration invalidation. Release workers at close and caches at screen-off or idle; contact and notification avatars remain permission-gated.
- Move the opening freeze-state reconciliation after the first paint. Preserve Bluetooth protection, all panel modes, search, shortcuts, and existing launch checks.

## 1.0.95

- Auto Freeze → Except for includes a default-on Apps enabled by Bluetooth rules switch and a Manage Bluetooth rules button. When on, connection-enabled Bluetooth apps have a temporary freeze exception until the last connection ends. No change to the configured disconnect behavior or other app selections.
- Recover existing connected car audio/headset profiles when the sidebar starts or a rule is edited, without periodic Bluetooth polling.
- Show Bluetooth protection in Auto Freeze decisions; preserve other foreground, notification, charging, provider and manual controls.

## 1.0.78

- Built-in verified release download and package installation, pause/resume/stop controls in app and notification, byte-range resume and SHA-256/certificate checks.

## 1.0.74
- Independent offline meaning search for phone features/settings and saved tags; expanded feature tutorials.

## 1.0.73
- Optional offline semantic app description search using quantized MiniLM and persisted HNSW, with explicit local model/index setup, exact search fallback and no changes to app compatibility.

## 1.0.72
- Extend optional Shizuku watchdog to Android 11 and later, with version-specific recovery tokens respecting deliberate stop. Android 15+ uses system-managed recreation first and the authorized helper as backup.
- Stop the optional engine through its own settings control; external Shizuku and direct root remain independent.
- Read Live Recents snapshots directly through the authorized embedded engine with bounded read-only commands and no persistent extra helper.

# Publishing stable EdgeSwitch builds

Publish every new signed release build to GitHub so the in-app updater can detect it. For each release, check the version name and increment the version code, run the tests, and verify the APK's package name and signing-certificate fingerprint against the last stable release. Use the matching source tree and the original release signer. Keep the signer and its credentials outside Git and out of release assets.

1. Commit the exact source used to build the signed APK, including license notices and any release notes. Tag that commit with the version, for example `v0.1.17`.
2. On GitHub, publish a stable release for that tag and label it **Latest**. Attach the matching signed `EdgeSwitch-X.Y.Z.apk` and source ZIP, and record their SHA-256 checksums. Do not mark unsigned builds or test previews as Latest.
3. Confirm the release returned by `/repos/tbzmike/edgeswitch/releases/latest` is the intended tag and check the downloadable APK and source checksums. EdgeSwitch uses this endpoint when the user taps **Check for updates**.

F-Droid or other store submissions are separate from a GitHub release.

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

## 1.0.12
- Incoming links routed by Android show matching site apps and installed browsers, including frozen targets. When a frozen target is chosen, EdgeSwitch reuses its existing enable flow, then opens the original link.
- Remembered site and browser choices only save after a successful handoff. Clear the link browser in the picker or Web and email link routing without changing Android’s default browser.
- External Open with keeps the viewer handoff in the chooser task so it receives the current temporary read-only grant instead of relying on an old task.

## 1.0.13

- Sidebar handle settings separate height/length, thickness, and left/right and up/down placement. The painted handle can sit flush against either side without shrinking its touch target.
- Handle opacity adjusts from invisible to fully visible without changing its touch area.

## 1.0.18
- Idle sleep and Auto Freeze use the same configured exceptions, with independent timers. Idle sleep defers while an exception applies rather than changing freezer selections.

## 1.0.19
- Show app icons, package names, tags and enabled state in the Enable rules list and pickers. Search by a name, package, or tag.
- Reuse one Shizuku connection for the whole rule and verify helper state before finishing the launch.

## 1.0.20
- Run local enable rules when a paired Bluetooth device connects. Each device can do nothing, enable a different app list, or refreeze only apps this connection thawed. No scans, polling, new foreground service, or cloud data.
- A connected rule device prevents idle sleep. Bluetooth off removes the device listener and returns to the existing idle schedule.

## 1.0.21
- Save an explicit remembered link app before enabling it, and retain it while frozen or if enabling fails. Keep clear-default controls easy to reach and allow direct opening as a setting.

## 1.0.26
- Settings → Connectivity during idle sleep offers independent mobile data, Wi-Fi and Bluetooth switches. They are off by default.
- With Shizuku running, chosen connections switch off only while the screen is off and the sidebar is asleep. Waking the screen reverses EdgeSwitch's changes, including mobile data. Connections already off are left alone.
- Idle sleep rules, exceptions and the separate Auto Freeze timer are unchanged. Use Quick Settings if the phone stops Shizuku before connections can be restored.

## 1.0.27
- Add a separate Wi-Fi screen-on switch. It can turn Wi-Fi on when the screen wakes even without the Wi-Fi sleep control, and skips airplane mode. With it off, Wi-Fi switched off during sleep stays off on wake.

## 1.0.40
- Settings → Web and email link routing → Last handoff shows one local result for link, email, Android Share, or Open with. It stores no URL, message or file content.
- Return to the original picker after an interrupted enable; retry the same validated request or choose another app without resending it.
- Auto links exceptions allow Always ask and Open in browser per exact site origin. Rules are dormant while Auto links is off and do not replace remembered app defaults.

## 1.0.41
- Settings → Battery optimization offers two bulk actions for installed user apps, including frozen apps.
- Uses Android access where available, then authorized Shizuku and optional approved root; verifies Android's actual optimization state after each fallback.
- System apps are not targeted, and the action does not freeze apps or change manufacturer-specific power settings.

## 1.0.42
- Undo the last recorded battery optimization batch without replacing the prior mix of exemptions.
- Search from the floating panel using frozen, running, and settings prefixes without altering ordinary search.
- Opt into local helper-rule suggestions based on repeated launches made through EdgeSwitch. Turning suggestions off clears learned data, not approved rules.

## 1.0.43

- Adds per-app scheduled Auto Freeze pauses and pre-save rule conflict checks. Neither feature adds a background monitor.
- Opens the offline QR and barcode scanner directly from a stationary handle hold and release. Hold and drag retains handle positioning. Compatible links use the existing frozen-app handoff.
- Optional local scan history stores up to 50 recent results, can be cleared, and excludes Wi-Fi and authenticator setup codes.

## 1.0.44

- In Settings → Sidebar handle, enable **Swipe down for running apps**. A deliberate downward swipe opens a vertical strip of app icons beside the handle for background apps found by Live Recents.
- Icons open apps normally, including any configured enable rules. The strip does not open with no eligible apps, and does not poll in the background. The usual sidebar swipe, scanner hold-and-release and handle hold-and-drag are unchanged.

## 1.0.45

- The handle’s scanner shortcut tolerates small finger movements after a long press. A deliberate hold-and-drag still moves the handle, and a quick downward swipe still shows running app icons when enabled.

## 1.0.46
- Opt-in QR web-link opening and product barcode searches from new scanner results. Use current frozen defaults or the last available remembered browser; saved scans never auto-open.

## 1.0.47
- First-time Getting started guide with a skippable sidebar permission, optional permissions and a Shizuku setup link. Quiet inline tips can be skipped altogether, and existing installs aren’t interrupted.
- Help & tutorials offers searchable, offline guides even if automatic tips are disabled.

## 1.0.48
- In the full floating panel, use Pinned → Pinned folders to group apps, shortcuts and settings without changing ordinary pins. Folder items use the same launch and frozen-app rules.
- Open Widgets from Pinned or Sidebar widgets from Settings. Choose Android widgets, use floating or full-screen view, and remove widgets individually. The widget host listens only while its screen is visible; it doesn’t wake frozen widget providers.
- Settings → Sidebar handle → Hide handle in selected apps uses the existing optional Accessibility service. It is inactive with an empty list, does not poll, and never reads screen contents.

## 1.0.51
- Wider floating scientific calculator with haptic keys, fraction/decimal toggle, degrees/radians, and local 200-calculation history. Minimize or dismiss to preserve the current session; Close clears the current session only.

## 1.0.52
- Recover frozen website handlers from their exact installed manifest filters when the ordinary resolver omits them. Verify Android approval for automatic routing and revalidate the original link after enabling. No background scans, guessed domain associations or URL logging.

## 1.0.53
- Recover associated frozen site packages independently of the ordinary resolver and APK filters. Revalidate the complete URI after thaw with the chosen package, including DEFAULT-only VIEW filters. The verified Gmail seed is restricted to the official signing fingerprints and exact mail host/path; other apps use their Android domain association.
- Search compatible enabled and frozen apps in the incoming web and email chooser. Remember and Clear default remain accessible.

## 1.0.54
- Resolve the exact original link through Android's native activity preference after enabling the selected website app. Preserve the original VIEW category when supported, fall back only to a verified exact activity, and avoid forcing a separate launcher task.

## 1.0.55
- A frozen website app is enabled first, then EdgeSwitch waits briefly for Android's real link handler to become ready and forwards the exact original link through native dispatch when available. No separate launcher page or background watcher; Last handoff includes only the local delivery method and target activity.
- Freeze one enabled app directly from its long-press menu without opening the freezer list.

## 1.0.56
- Show Start EdgeSwitch only while the sidebar is stopped; Stop EdgeSwitch is available through settings search only.
- Optional revocable Device Admin without device policies. Android determines its system-level force-stop and uninstall protections.

## 1.0.57
- Device Admin activation is search-only; active admin management/deactivation remains visible.

## 1.0.58
- Device Admin status and controls are search-only in both states. Owner can deactivate through search or Android settings.

## 1.0.59
- Quick inline shortcuts in Full, Compact and Simple. Exact saved/published shortcut identity uses the existing enable-and-launch path.
- Simple mode presents a slim edge panel with grouped applications and bottom search, keyboard and mode switching.

## 1.0.60
- HONOR-specific Android-managed sticky sidebar recovery when previously started, bounded transient handle retries and local background protection diagnostics. Manual stop and OS force stop remain available; no new background monitor or changes to system packages. Other devices retain their service policy.

Simple mode now shares universal search with Full and Compact, including Android settings, shortcuts, saved searches and optional web fallback.

## 1.0.61
- Optional HONOR Shizuku-assisted recovery after unexpected low-memory or SIGKILL process termination. Requires non-root authorized Shizuku and Android 15+. Event-driven, bounded, cancellable; does not override explicit stop or ambiguous exits. Other devices unchanged.

## 1.0.62

- Shizuku watchdog is discoverable on every device and opt-in on Android 15+ regardless of manufacturer. The existing HONOR automatic recovery remains separate; manual stop is respected.

## 1.0.63

- One-tap Start EdgeSwitch home-screen widget and pinnable app shortcut. Explicitly starts the existing sidebar, never stops it, and respects Android overlay permission.

## 1.0.64

- Optional Glass cards and Separate cards with theme-derived colors, individual spacing, subtle outlines and elevation. Existing styles remain unchanged.
- Simple mode Live Recents green dots and horizontal dismiss. Close all apps uses the existing safe task removal flow on Android 15+ with authorized Shizuku or root, never freezes or clears app data, and skips protected apps.

## 1.0.65

- Separate cards: truly transparent gaps without a panel background, individual thicker theme borders, and staggered entrance using the existing animation setting. All five styles have roomy full-card-width shortcut groups; other styles retain their existing background and animation.

## 1.0.66

- Remove touching control surfaces in Separate cards: consistent 5dp gaps between header rows, tabs, Auto links, running controls, optional usage-access action and footer buttons. Auto links becomes a compact independent switch; Simple title and refresh are independent.

## 1.0.67

- Optional root-only Google app cache maintenance after the existing screen-off Auto Freeze pass. Defers if Play Store, Wallet or Play Services has a live task or protection exception. Force-stops installed targets and uses the ROM's explicitly supported cache-only command, never clears app data. Off by default; no additional alarms or polling.

## 1.0.68
- Simple mode running-first sorting, independent draggable four-sided/corner resizing and responsive shortcut columns.
- Fix disappearing/jumping app cards during scrolling in Full, Compact and Simple, including live recents and asynchronous row refreshes.

## 1.0.69
- Expand swipe-up actions from six to 30 configurable phone, media, volume and system controls. Existing masks and gestures preserved. Permission-gated flashlight and system accessibility actions; native settings panels with older Android fallback.

## 1.0.79

- Fixed automatic search keyboard opening on normal sidebar launch in Full, Compact and Simple modes, including animated entrances and a previously saved subpage. Manual dismissal remains respected.

- Launch exact app-published shortcuts after their package is enabled and ready. Public actions and Android-authorized launcher bindings are supported; private actions without launcher access are reported explicitly instead of falsely reporting success. Distinguish publisher records from captured pins.
- Wait for the enabled package and launcher readiness before opening a frozen app or shortcut; already-enabled apps still open directly.

## 1.0.80

- One persistent Show/Hide app shortcuts button across Full, Compact and Simple panel modes, with matching searchable settings and rollback/backup support. Hide only app shortcut controls/results, not apps, Android settings or contacts.
- Validate publisher shortcut identity and launchability, remove duplicates and suppress unavailable shortcuts instead of offering repeated repair screens. Thaw first through the chosen provider and open only the exact authorized target.
- Built-in Files can open as a floating window and includes a Recents view of files actually used.

## 1.0.81

- Hide app shortcuts from panel tiles and the unfiltered view without hiding valid shortcut search results. Tap a result to enable a frozen app and launch its exact published shortcut. Applies to Full, Compact and Simple.

- Files Recents lists newly created/downloaded/modified accessible files and folders, ordered newest first, without needing to open them first. Opened history remains separate, and storage access permissions are respected.

## 1.0.82

- Universal Recents across Full, Compact and Simple modes: recently opened apps, valid app shortcuts, phone settings, features, contacts and other supported results remain available under the existing history preferences. Hiding inline app shortcuts does not hide explicitly opened recent results.
- Device-specific Android settings and icons: discover the actual installed ROM's supported and accessible settings routes, including deeper settings offered by its Settings app. Android-protected private screens are not bypassed.
- **AI** button on every panel: tap to toggle smart semantic search; long-press to refresh apps, descriptions, settings, features and shortcuts and rebuild the local semantic/HNSW indexes. The notification shows progress and provides Pause, Resume and Stop. Existing index remains usable during refresh; no permanent indexing service when idle.
- Show authorized chat and contact profile pictures when the source supplies them. No private app databases are read.
- What's New after updates includes clickable directions, a persistent update log, and guidance for using the built-in Shizuku-compatible engine. External Shizuku remains optional; verify your built-in setup before deciding to remove the external app.


- Manual file thaw now waits for the enabled-package readiness signal before handing the original read-only URI to the viewer. Update downloader refreshes a paused notification after Android's notification rate-limit window.

## 1.0.83

- Files has a simpler, responsive Browse/Recents/Favorites interface with storage and folder breadcrumbs, collapsible search, sort/filter options, file/folder counts, and a compact floating/fullscreen route.
- Large directories load progressively and recycle visible rows. Folder counts and accessible image, PDF and APK thumbnails load on demand. Rows show file size, modified timestamps and file-type icons; Recents groups by date without needing to open files first. Storage and folder permissions remain unchanged; Files remains read-only.

## 1.0.84

- Optional Screen AI: native preview, manual/selected/shared text, offline read aloud, validated extraction, private Save and Read later. Separate opt-in from semantic phone search.
- Android 14+ only: explicit one-shot capture in individually allowed foreground apps, with Android secure-window check. Android 11–13 use text entry, selection or Share. No background reading; deliberate stop and permission revocation are respected.
- Optional private invitation-only Groq/Supabase cloud text pilot, off by default. Exact per-request preview and consent, text actions, custom prompts and local flashcard review. Live synthetic summary and authentication/idempotency smoke checks passed; a shared free allowance limits use. No public unrestricted access, paid plan, background inference, image/audio upload or automatic sending. Local tools remain offline.

## 1.0.85

- Make Screen AI screenshot protection optional and off by default.
- Keep the expiring authorized cloud session across popup dismissal, without storing invitation credentials or starting background inference.

## 1.0.86

- Public Screen AI without account/invitation; explicit per-request consent and automatic short-lived server authorization only when sending. Manual tools available on fresh install, capture off by default. Limited shared free quota; no embedded private provider key or background inference.

## 1.0.87

- Refresh app shortcuts on demand in Settings, or long-press the shortcut visibility button in Full, Compact or Simple. Single tap retains existing show/hide behavior; valid shortcuts remain searchable. Refresh revalidates the real published shortcut catalog without waking frozen apps or loading the semantic model.
- Holding AI refreshes apps, descriptions, phone settings, features and actual app shortcuts before rebuilding semantic/HNSW indexes; progress includes the shortcut count.

## 1.0.88

- Screen AI foreground reading becomes the main workflow on Android 14+. First open provides a visible permission setup for supported apps; Android Accessibility authorization is still required. After authorization a tap reads the current permitted visible text automatically; direct Summary and Ask about screen use that text for review. Manual entry stays available as a fallback.
- Optional one-time supported-app scope, or retain individual-app permission. Secure windows, identified sensitive apps, password fields, keyboards and lock screens remain excluded. Nothing is read in the background; no cloud request is sent without review. Android 11–13 retain selected/shared/manual text.

## 1.0.89

- Screen AI uses an action-first panel for captured text: summary, writer, chat, read aloud, extract, save, flashcards and custom actions are directly accessible. The text editor is optional and can be revealed for review. Extra tools include translation, explanation and cloud extraction.
- My Info Vault saves optional reusable writing context privately, with individually selected items included in the reviewed request. Original starter custom prompts can be used or saved; imported JSON stays user-controlled.
- Save reviewed AI results to the private reading queue. Explicitly saved conversations can be opened, resumed, updated, or deleted. No automatic screen/chat storage, cloud calls, or background reading.

## 1.0.90

- Integrate the Tebza IR publisher index for named remotes, scenes, features and settings; exact destination validation after thaw, removal of obsolete publisher IDs, and on-demand refresh.

- On-demand Tebza IR publisher refresh when the panel opens; saved IR and Android TV names appear without a full refresh or background polling.

## 1.0.91

- Reduce card allocation during scrolling, cache native icons, skip redundant remote-publisher catalog rebuilds, and coalesce launch-history redraws. Keep exact shortcut and frozen-app validation. No new always-running processes.
- Delay Live Recents snapshots during active scrolling and reduce redundant automatic keyboard-triggered full scans; manual refresh and package-change invalidation remain immediate.

## 1.0.92

- Add an optional More apps by Tebza page in Settings → Backup & help. This local page lists related developer apps; release links open only after a tap. No new services, background checks, or permissions.

## 1.0.93

- Retain up to 1,000 distinct launches and independently show the configured 1–100 Recents rows in all panel modes. Optional web history increases to 1,000; no new background activity.
- Keep verified Tebza IR named routes searchable even during temporary provider unavailability. Maintain a separate publisher catalog allowance and revalidate exact routes before launch; successful publisher reads remove deleted IDs.
- Display updated Tebza IR device artwork in search and Recents using validated local drawable resources, falling back safely for older versions.

## 1.0.94

- Daily Android-scheduled release metadata checks survive reboot, require a network and avoid low-battery work. A notification is sent once per newer stable verified release; tapping it opens EdgeSwitch's existing updater. No background downloading/installing, no persistent worker and no new permissions.
- Automatic update notifications are on by default, respect Android notification permission and can be disabled under Check for updates. Manual checks remain available regardless.

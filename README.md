# EdgeSwitch — Android sidebar with built-in Shizuku-compatible engine


## New in 1.0.121

- Ordinary Accessibility Keep Alive: when a selected, previously Android-authorized and connected service retains its exact authorization while its package is genuinely frozen, a continuously observed in-memory restart-only witness can queue the existing optional one-time reconnect after actual thaw. Revoke-on-freeze and exact launch rules are not required, still optional and off unless configured.
- No automatic first-time grant, no service-only package thaw, no global accessibility toggle, no extra polling while frozen and no recovery for deliberately paused, changed, unverified or restricted authorization. Existing engine, freezer exceptions, optional explicit disable/enable and scoped rules remain. Android controls service binding; a sole service may not be safely cycleable without another authorized connected service. Physical OEM testing is separate from emulator evidence.

See [1.0.121 native verification and limitations](EDGE_1_0_121_VERIFICATION.md).

## New in 1.0.120

- The existing authorized built-in Shizuku-compatible engine now prepares its native manager binder for an already-approved live user-service start if Android removed its separate manager process. It rechecks the manager/client identities and live record first. The original token and permission checks remain required; no new permission, polling, temporary whitelist or force-stop override.
- Keep GPS on remains supported on Android 11 and later. Keep mobile data on is available on Android 13 and later. Android 11–12L may report stale cellular registration properties even when the modem is actually unregistered. Those versions cannot establish safe current subscription eligibility through an explicitly location-renouncing call; mobile-data restoration is therefore unavailable, with no privileged radio read/write or additional resident data-only observer. A previously opted-on setting is paused and can be cleared; ordinary sleep policy is not overridden by an unavailable guard.
- Android 13 may require opening EdgeSwitch after a package update. Native exit-history testing found the same USER REQUESTED/FORCE STOP classification for in-place replacement and deliberate stop, so the existing safe refusal remains. An explicit Force stop is never bypassed.
- Existing system-app Auto Freeze safeguards, ordinary freezer exceptions, accessible service rules, file management and sidebar behavior are retained. Physical Pixel, HyperOS, One UI, ColorOS, realme UI and MagicOS compatibility is not guaranteed by emulator tests; Android/OEM restrictions and user-granted engine authority still apply.

## New in 1.0.119

- System Auto Freeze now checks Android's actual critical roles, including current dialer, SMS app, emergency calling handlers, Home, input methods and active administrators. A role that cannot be verified is treated as protected; an old saved selection can be removed from the System apps screen without changing that app.
- Confirm actual Android package state after the authorized freezer command. Distinguish accepted but pending, unverified, rejected, unavailable and protected targets. Never immediately issue a duplicate through a different provider when a mutation may still be settling. Confirmation uses only bounded, temporary observation; no new persistent poll or service.
- System Auto Freeze still requires a secure device lock; ordinary selected user apps keep the existing locking settings and exceptions. Manual authenticated thaw remains available for previously frozen system apps. Android or manufacturer policy can still prevent changes; a result is not reported as frozen until verified.
- Existing sidebar recovery, GPS/data guards, Keep Alive, and app-launch rules remain. See build provenance for the exact native emulator test scope; physical manufacturer compatibility is not guaranteed.

## New in 1.0.118

- **Sidebar recovery:** The previously enabled sidebar now requests Android-managed sticky recovery on all supported manufacturers by default, with a setting to disable it. Dismissing Recents does not stop the foreground sidebar; optional authorized Shizuku watchdog remains separate. A true Force stop remains effective until explicitly reopening EdgeSwitch; manual Stop stays off. No additional monitor or polling.

- Independent opt-in Keep GPS on and Keep mobile data on guards, default off. Both reuse one foreground monitor in the existing app process. Mobile-data restoration targets only the verified default active subscription, pauses on airplane mode, roaming or uncertain identity/restrictions, and uses authorized built-in Shizuku only. Idle-sleep mobile data disable is skipped only while the data guard is enabled. No location readings, polling, roaming/default SIM changes or unrelated radio writes.

- Resume a previously enabled sidebar automatically after in-place package updates (default on, separate opt-out). No Settings Activity opened. Explicit stop, overlay permissions and existing separate boot/engine recovery settings remain respected; opted-in radios monitor resumes when Android permits.

## New in 1.0.117

Optional default-off Keep GPS on restores the master Android Location switch through an already-authorized built-in Shizuku. No location readings, polling or new permissions. The notification and settings switch offer immediate opt-out. Android/OEM restrictions may prevent restoration.


## New in 1.0.116

- Add explicit Enable and Disable actions for individually consented accessibility services, also available in existing app-launch rules. First authorize the exact service in Android Settings; no silent first grant. An explicit stop pauses Keep Alive until a proven, permitted restart. Consent-bearing rule edits/removals are confirmed only after a checked background disk commit.
- Optionally revoke an individually selected service only after its app is actually frozen, respecting existing freezer rules and exceptions. Cold Quick Freezer and Auto Freeze initialize the configured observer before observing a new verified freeze. A verified thaw can restore its prior authorization, or defer restoration to a selected exact shortcut/activity rule. This enables a dedicated Smart Select shortcut without restoring the service for unrelated utilities in the same app.
- Scoped rules match the exact published shortcut ID or supported activity route from EdgeSwitch. Thaw the app normally, enable the selected service, verify Android's authorization and connection where supported, then launch. Root fallback and Shizuku require existing user authorization. No global accessibility toggle, automatic first grant, unrelated service changes or service-only app thaw. A scoped launch may need the optional per-service verified-thaw restart to reconnect after Android suppresses a crashed service. An uncertain grant, native revocation, Android policy or loss of proof may require manual Android authorization again. See docs/ACCESSIBILITY_ACTIONS.md.
- Retains 1.0.115 removable storage, 1.0.113 file selection and 1.0.112 card swipes. Transient saved shortcut launchers preserve the source task beneath translucent publisher destinations. Physical device/ROM confirmation remains required.


## New in 1.0.115

- Files → Storage lists Android-reported removable memory cards and other shared storage independently of All files access. Mounted readable cards have their own storage location and UUID; unavailable or read-only storage is explicitly described instead of hidden.
- If direct access is restricted, select **Choose folder on [card]** to use Android’s existing folder picker. A card adopted as private/internal storage may not expose a separate public volume. Only Android's real mounted shared volumes or explicitly granted document folders are used; no root bypass and no new storage permission requested automatically.
- Mount/eject changes refresh the visible Files panel and invalidate cached entries on demand; the listener stops when the file panel closes. Existing selection, share, ZIP, favorites, recents and scoped mutation controls remain. Read-only volumes cannot be changed. Physical memory-card/OEM testing remains separate from emulator verification.

## New in 1.0.113 (private device test)

- Files now supports individual checkboxes, a lazy Select all for the current listing, selection counts and contextual actions in the floating and full-screen layouts. Browse, Favorites, Recents and search scopes clear selections on navigation; normal single-file taps still open the file outside selection mode.
- Share selected files with exact read-only Android grants. Single-file Open with keeps the original viewer chooser; multi-file Open with shows only Android attachment handlers, including frozen apps that can be enabled through the existing authorized flow. Details, favorites, rename, ZIP creation, deliberate permanent deletion, and shared-storage copy/move are accessible from the same selection menu.
- File writes remain explicit, bounded and cancelable where the platform permits. ZIP and copy never overwrite an existing file; provider-authorized writes require actual SAF flags and grant, and the exported share receiver cannot use the internal file manager's access. No new background workers are kept running once the panel is closed.
- The private 1.0.111 animation evaluation and 1.0.112 card-gesture behavior remain included. Device smoothness is not claimed until tested on the user's phone; physical OEM storage/provider behavior is not claimed from emulator checks alone.

## New in 1.0.112 (private device test)

- Horizontally swipe the body of a rendered card without a green running dot to switch to an adjacent visible tab in Full or Compact, even when Recents fills the entire panel. Left = next; right = previous. Empty-space gestures remain.
- Green-dot cards never navigate tabs. Only eligible background tasks can close using the existing live Android authorization, protection and task checks; foreground, unsupported or otherwise protected cards remain no-op. Route is captured at touch-down from the actual rendered badge and row identity.
- Child controls (shortcuts, floating/split actions, notification/tag controls and long-press green-dot reason) retain their normal taps and long presses, not tab navigation; horizontal drags on controls are cancelled. Vertical scrolling, simple mode's lack of hidden tabs and visible-tab boundary behavior are preserved.
- Based on the private 1.0.111 evaluation. No new broad animation performance claim; on-device confirmation is still required.

## New in 1.0.111 (private device test)

- Reuse recycled shortcut controls and icon backgrounds, avoid unchanged label/layout rebinding, and defer advisory package checks until the entrance or an active scroll finishes. Actual app launch and freezer checks remain authoritative.

- Retain the 1.0.110 entrance timing, window rendering and opacity path without changing direction, speed, duration or card style. The persistent handle is unchanged. Counterbalanced native emulators showed an Android 14 entrance-pacing regression with a different scheduler/render approach, so that experimental approach is not included.
- Move package-enabled state reads for visible rows, Running and Frozen scopes to bounded asynchronous presentation snapshots with package-event and verified freezer invalidation; launch, shortcuts, App Lock and freezer authorization continue to validate live state independently. Avoid throwing away unrelated native icon cache entries on an app change.
- Coalesce state refreshes until scrolling settles and defer exceptional viewport repair until the fling ends. Keep exact launcher routes, 1,000-entry history, view limit, motion settings, and all 1.0.110 security/recovery fixes.
- Prior 1.0.109/1.0.110 renderer source was identical. Physical user-reported animation regression is not claimed reproduced by source review alone. Native before/after default-motion profiling tests are included; physical phone confirmation is still required.

## New in 1.0.110

- Full panel and quick Freeze All / Defrost All use the existing Lock Freezer on entry setting for ordinary selected user apps, even without a configured device credential. With lock On, native authentication remains mandatory. System app changes retain their independent credential requirement; a mixed unsecured batch skips protected system targets rather than blocking ordinary user apps. No changes to automatic freeze exceptions or selection.

- Automatically detected app-launch rules now distinguish truly missing helpers from installed disabled helpers. Missing/uninstalled helpers stay in the saved rule and are marked skipped in the local report; they do not repeatedly generate a permission warning. Explicit EdgeSwitch launches and manual tests still fail closed if a configured dependency is missing. The settings editor lets you remove obsolete helpers.
- Passive rule observation coalesces repeated window events (3 seconds after a normal completion, 10 seconds after a genuine failure) and rate-limits repeated identical helper warnings. Relevant package changes and verified freezer changes invalidate the check immediately; existing selected helpers continue to thaw when available. Identical passive diagnostic records are reused for five minutes rather than repeatedly written. Event delivery is disabled when neither app-launch rules nor handle exclusions need it.
- Idle exception checks no longer pre-bind a privileged Shizuku UserService when no Live Recents or notification read is needed. Keep Alive unregisters passive observers when no selected service remains explicitly armed, then restores observation on explicit Resume. No new timer, poll, wake lock, or auto-enable permission is introduced; all existing freeze exceptions and security checks remain.
- Battery runtime checks measure avoided work, not physical Redmi battery percentages; physical power use and Wispr-specific binding remain device-test matters.

## New in 1.0.109

Optional, separately consented one-time accessibility restart for a previously authorized selected service after a verified EdgeSwitch thaw and restoration, only if Android still reports that service disconnected. Another authorized service must be connected; EdgeSwitch never writes the global switch or changes other service membership. Exact signer, declaration, authorization list, native policy, enabled package and active consent are checked before each phase. If interrupted or uncertain, the restart stops without a retry and Android Accessibility can be used to authorize and Resume manually. Android controls binding; the diagnostic reports real connection, not merely authorization.

## New in 1.0.108

- Swipe horizontally on blank space in the app list, outside any app card, to switch to the previous/next visible tab. Running appears only when supported and nonempty; hidden tabs are skipped, and first/last tabs do not wrap.
- Full mode uses its existing tab order. Compact supports its visible Recent/Running pair. Simple has no tab strip and remains unchanged. Card swipes retain existing background-task close behavior where authorized; a deliberate horizontal swipe on a card that cannot be closed is a no-op rather than an unintended tap/launch. Swipes beginning on any card do not change tabs. Vertical-first/mixed movements, canceled gestures, keyboard/search, subpages and resize grips preserve their existing behavior.
- Keep 1.0.107 Accessibility Keep Alive independent freezer behavior and explicit rearm diagnostics. Multiple selected services removed in separate events during the same verified frozen package are collected monotonically inside the existing bounded observation window, never after thaw; unrelated changes or re-additions discard proof. Preserve prior chooser/window controls and history. No new idle background work.

## New in 1.0.107

- Keep Alive never changes Freezer selection, excludes a selected application, or unfreezes an app just for accessibility. Optional before/after freeze observation errors cannot veto an actual authorized freezer operation. Existing separate notification/foreground/Bluetooth/pause/system/safety rules are preserved.
- Copy Keep Alive diagnostics distinguishes the latest selected-package automatic/manual freeze decision from native authorization and Android-reported connection; records why a recovery observation was not captured or became invalid, without copying unrelated services, private content or credentials. Selected-but-unarmed consent is explicit; after an absent/unverified authorization, enable that exact service in Android Settings and tap Resume before freezing.
- Separate bounded in-flight backend confirmation from post-confirmation freeze loss observation; a slow confirmed freeze no longer consumes the entire observation interval. Unconfirmed/expired, unrelated changes and revoked/unknown consent still fail closed. No authorization or AppOps changes outside the existing exact verified restoration. Android controls service process reconnection.
- Preserve 1.0.106 native policy, 1.0.105 chooser and 1.0.104 managed controls. Physical Redmi/Wispr verification needed before publishing.

## New in 1.0.106

- Accessibility Keep Alive retains an exact verified freeze-loss proof across a bounded post-thaw Android service-registration interval, including automatically enabled rule helpers; it does not discard proof merely because the service declaration is temporarily unavailable. A single pre-dispatch engine-connection retry is allowed only while the exact proof is unchanged.
- Check Android's current device-admin and native restricted-settings policy, including the actual read-only enhanced-confirmation decision when active. When the Settings-only feature flags are not accessible to a shell/root helper on Android 15/16, require an unrestricted native enhanced-confirmation result in addition to the legacy AppOps gate; missing or restricted results fail closed. Recognize verified unrestricted legacy DEFAULT on Android 15/16; explicitly restricted or unverified policy fails closed. Never change AppOps, global switch, unrelated authorizations or previously unapproved services.
- Prefer the already-authorized built-in (or active external) Shizuku; only an explicitly opted-in root backend may retry a confirmed pre-write connection/policy-check incompatibility. Never fall back after a restriction, changed authorization or uncertain write. Copyable local diagnostics show selected-service native authorization/connection before and after the last recovery and provider/result. Report whether Android authorization is retained/restored, no verified proof exists, or Android reports the authorized service connected. Do not launch a frozen target solely for Keep Alive or force Android to rebind by toggling a permission. Process restart or intentional revocation still requires explicit resume if no continuously observed proof remains.
- Preserve 1.0.105 chooser and 1.0.104 physically confirmed managed floating controls. PixelOS physical confirmation required before publication.

## New in 1.0.105

- Chooser split uses actual Android task identity and the existing native split verification approach; do not reject a covered app or declared resize flag alone. When Android cannot identify the caller uniquely, select the original running task explicitly, with no arbitrary source selection. Android may still refuse a particular task pair.
- Show real app icons before app names, including enabled and frozen link targets, and keep exact link preview/copy unchanged.
- Search other installed apps by label or package in the web-link chooser. If no verified link handler exists, open only the explicitly chosen launcher (with confirmation), without sending the URL or changing defaults. No background app scan or link transfer to an unverified app.
- Preserve the ordinary panel and managed floating controls from 1.0.104. Physical device confirmation of chooser split is required before publication.

## New in 1.0.104

- Preserve the physically confirmed managed floating panel behavior from 1.0.103; no changes to its native controls or exact link Copy action.
- Ordinary split recognizes the real same-user app task after a clicked launcher (including redirects/aliases), preserves an already-visible first app page, allows Android's native controller to determine resizability, and verifies both actual selected panes. Prefer the existing compatible, ready Pixel Recents bridge; no automatic Settings fallback.
- When the user explicitly selects a pair, thaw only its disabled destinations with already-authorized Shizuku or existing authorized root/Dhizuku, irrespective of the unrelated general automatic-enable preference. No permission grant, preference change, unrelated thaw or background work.
- Copyable stage-specific ordinary split diagnostics include selected app/task identities and provider capability, without URLs or content. Physical PixelOS confirmation is required before publication.

## New in 1.0.103

- Show the exact original selected web, shared or scanned link in its chooser with a compact expandable text row and explicit Copy link action. No app is launched, and private attachment URIs are not shown.
- Restore the existing managed floating engine as the preferred route when its separate root consent is already granted. Exact chooser actions no longer change the ordinary panel native-popup preference.
- Show copyable window diagnostics, and request explicit confirmation before pairing a uniquely visible source when Android omits the original caller. Native popup does not repeat a failed task transition.
- Physical Redmi/OEM confirmation is required before a stable release; native OS controls and Android task policies vary.

## New in 1.0.102

[Exact Android verification and device limits for the four reported bugs](docs/edge-switch-1.0.102-verification.md).

- Apply the selected app artwork scale directly to visible and recycled Full, Compact and Simple panel rows. Width-aware measurement prevents clipping on narrow custom panels while preserving the selected scale whenever it fits; shortcut controls and icon cache remain unchanged.

- Keep Alive now lists Android-recognized accessibility services as well as package declarations, including non-exported services that Android can bind. Search app and service labels, retain disabled-app declarations, and display unverified authorization entries as read-only; no permission is granted or regranted from a catalog entry.

- Fix external chooser split-screen checking when a link supplies a web referrer rather than an Android package. Read the actual Android activity/caller record through already authorized Shizuku (ADB or root mode), verify the original task, and explain/retry an unavailable split route. No unrelated task fallback.
- Improve exact-content popup with one same-task Shell transition retry and verify actual freeform geometry; an unsupported target gets an explicit warning and returns to the original task when safely possible. Normal link, share and file routing stays unchanged.

## New in 1.0.101

[Exact Android verification, privilege limits, and manual recovery](docs/accessibility-keep-alive-1.0.101-verification.md).

- Optional Accessibility Keep Alive (off by default), searchable exact services from enabled or frozen apps. Select individual services, or choose several from one app; first authorize each in Android Accessibility Settings.
- Tracks authorization and signing identity; when an EdgeSwitch-initiated freeze demonstrably removes only target service authorizations, attempts a narrow restoration after verified thaw using already-authorized Shizuku or explicitly opted-in root, if Android policy permits. No service is granted for the first time, no frozen app is thawed for accessibility, and unrelated settings and global disable remain untouched.
- Settings changes, package changes, launch, reboot and update verification are event-driven. Android controls reconnection. Actual AOSP tests verified authorization restoration but exposed Android crashed-service state that can prevent an immediate service-process restart even while authorization is present. If Android reports Waiting to connect, manually restart that service from Android Accessibility settings if desired, then Resume tracking. Ambiguous/intentional disable, lost proof after process death/reboot, unsupported policy checks or signing changes require explicit user action. No forced service/permission cycling or independent background polling.

## New in 1.0.100

[Native chooser verification, original-signed upgrade and Android limitations](docs/chooser-windows-1.0.100-verification.md).

- App launch choosers for exact links/email, web searches, shares, received files and the Files panel show separate accessible popup and split-screen actions alongside their unchanged normal-row launch. Incompatible/unsupported/protected targets are explicitly disabled.
- Window launches revalidate the original target, thaw through the existing controlled path, keep the exact URI and temporary read grant in ordinary Android intent delivery, and use only bounded task metadata for privileged layout operations. Split requires an unambiguous same-user source task; actual non-overlapping visible split geometry or popup task geometry must be observed before success is reported. No generic-app or wrong-task fallback.

## New in 1.0.99

[Release verification and Android-specific limitations](docs/refinement-1.0.99-verification.md).

- Download verified updates automatically when Android provides an unmetered network and sufficient battery/storage; optional off switch, progress/Pause/Resume/Stop, no automatic installation. Existing explicit notification opt-out is respected. Manual download works inside EdgeSwitch.
- Correct an Android foreground-service lifecycle crash after rapid Stop and new download; stale notification actions no longer launch foreground services. Both manual and scheduled transfers use the same trusted redirects, range resume, SHA-256, package/version and original signer checks.
- Includes the following audited refinements from the unpublished 1.0.98 candidate.

- Search reuses normalized query terms across catalog rows, avoids unnecessary fuzzy work, and shares one failed-shortcut snapshot during a search render. Existing fuzzy/alias/tag matching, hidden-shortcut search, recents and all panel modes are preserved.
- Settings-scoped search includes real app-published preferences and network/accessibility settings, with the same launch-time validation. Added Android's app usage and notification bubble settings and additional public system Settings routes when the device exposes a suitable system handler. Not every ROM exposes every route.
- Auto Freeze diagnostics shows a read-only provider/access/safety snapshot and aggregates the last recorded decisions without running freeze commands or reading notification text. Configured root is not proof of working root.
- Screen AI tolerates a single no-focus transition after dismissing the panel, and cancels a bounded text retry cleanly without a sleeping worker. Existing foreground, permission, secure-window, sensitive-content and cloud-review protections remain unchanged.

## New in 1.0.97

- App Lock is an optional, owner-configured additional protection layer. Standard mode targets whole eligible apps and Advanced mode targets individually selected activities or supported identifiable screens. Android's native authentication handles device credentials and available enrolled biometrics; EdgeSwitch does not store those credentials.
- Auto Freeze can optionally enroll genuinely new, eligible user-installed apps in its existing selected-app list. No immediate freeze; existing charging, notification, foreground, Bluetooth and other exceptions keep their usual behavior.
- See [App Lock acceptance and Android limitations](docs/app-lock-acceptance.md). App-level protection does not replace Android's secure device lock, and external foreground events may be delayed or unavailable on some devices.

## New in 1.0.96

- Faster Full, Compact and Simple floating panel opening with bounded, deferred artwork loading while retaining 1,000 history entries.
- The Bluetooth connection exception keeps apps enabled by connected-device rules exempt from Auto Freeze until disconnect.

## New in 1.0.91

- Panel performance: reuse compatible card layouts, cache native icons within the panel, and coalesce history-driven redraws. Unchanged Tebza IR publisher results no longer rebuild and repaint the catalog. Shortcut identities are indexed in memory while in use; no new background service. Live Recents waits until scrolling settles; repeated keyboard opening no longer causes frequent full-device scans. Existing shortcut validation, freeze/defrost, theme and all three panel modes are retained.

## New in 1.0.90

- Tebza IR (formerly Pulse IR) publisher integration: search each named saved remote, saved scene, device category, and publisher-provided settings and features. Exact remote IDs are revalidated after thawing; they open their actual saved remote, not a generic app page. No Android dynamic shortcut-count cap for live provider results.
- Opening the panel refreshes only the accessible Tebza IR publisher on demand, so newly saved IR and Android TV remotes appear without a full refresh. Refresh app shortcuts or hold AI to include all publisher routes in the semantic index. No background or periodic provider polling. Existing Android-host and pinned shortcuts remain supported.

## New in 1.0.89

- Screen AI uses an action-first panel for captured text: summary, writer, chat, read aloud, extract, save, flashcards and custom actions are directly accessible. The text editor is optional and can be revealed for review. Extra tools include translation, explanation and cloud extraction.
- My Info Vault saves optional reusable writing context privately, with individually selected items included in the reviewed request. Original starter custom prompts can be used or saved; imported JSON stays user-controlled.
- Save reviewed AI results to the private reading queue. Explicitly saved conversations can be opened, resumed, updated, or deleted. No automatic screen/chat storage, cloud calls, or background reading.

## New in 1.0.88

- Screen AI foreground reading becomes the main workflow on Android 14+. First open provides a visible permission setup for supported apps; Android Accessibility authorization is still required. After authorization a tap reads the current permitted visible text automatically; direct Summary and Ask about screen use that text for review. Manual entry stays available as a fallback.
- Optional one-time supported-app scope, or retain individual-app permission. Secure windows, identified sensitive apps, password fields, keyboards and lock screens remain excluded. Nothing is read in the background; no cloud request is sent without review. Android 11–13 retain selected/shared/manual text.

## New in 1.0.87

- Refresh app shortcuts on demand in Settings, or long-press the shortcut visibility button in Full, Compact or Simple. Single tap retains existing show/hide behavior; valid shortcuts remain searchable. Refresh revalidates the real published shortcut catalog without waking frozen apps or loading the semantic model.
- Holding AI refreshes apps, descriptions, phone settings, features and actual app shortcuts before rebuilding semantic/HNSW indexes; progress includes the shortcut count.

## New in 1.0.86

- Account-free public Screen AI: the action is ready on a fresh install. Choose a cloud text action, review the selected content and tap Send to cloud AI. Automatic short-lived public authorization happens only after this explicit send; no invitation, account, provider key, background inference or automatic screen reading. Settings can disable Screen AI or cloud AI; screen-reading permission remains optional.
- All public sessions share a strictly limited free quota (up to 40 requests/day and 20,000 tokens across public users, also subject to total service caps and rate limits). The server can pause public access; private test invitations remain optional and separately quota-limited. There is no guarantee of availability after the allowance runs out; local tools work offline.

## New in 1.0.85

- Screen AI screenshots work by default; optional **Protect Screen AI from screenshots** in Screen AI and Cloud AI settings. Other apps' secure-window protection is unchanged.
- A successful private pilot invitation session survives closing/reopening the popup for its existing maximum 15 minutes, without saving the invitation or running background inference. Sign-out, screen-off, disabling Screen AI or process exit clears it.

## New in 1.0.84

- **Optional Screen AI**, separate from the existing AI semantic phone-search button. Turn it on in Settings → Screen AI; it adds a Screen AI action to the normal Full, Compact and Simple panels. The tools stay dormant when disabled.
- On Android 11–13, use manual text entry, selected text or Android Share. Android 14+ can optionally read the visible text of an individually permitted foreground app after an explicit tap and Android's secure-window protection check. No background reading, keylogging or recording. The capture is bounded, private and cancelable; unsupported, secure or detected sensitive screens are refused.
- Offline tools: read aloud with an installed offline voice, extract supported entities for explicit copying, and save reviewed text to a private searchable Read later library. No automatic message sending, calls, link opening or clipboard reading.
- **Optional private Screen AI text cloud pilot** on Groq via Supabase, separately off by default and requiring an authorized invitation and consent for each reviewed request. Text actions include summary, rewrite/grammar, reply, post, translation, chat, structured extraction, generated flashcards and custom prompts. Synthetic live summary and gateway/session refusal/idempotency tests verified; other action contracts were mock-tested. Inference Zero Data Retention is enabled; standard network metadata (IP, approximate location, request route/status/timing and user agent) may still be logged. Shared free allowance, not unrestricted public access or unlimited inference. Local prompt templates and flashcard review stay on-device. No paid plan, background inference, fallback provider, image/audio upload or automatic sending.
- See [Screen AI setup and privacy](docs/SCREEN_AI_FOUNDATION.md).

## New in 1.0.83

- Files has a simpler, responsive Browse/Recents/Favorites interface with storage and folder breadcrumbs, collapsible search, sort/filter options, file/folder counts, and a compact floating/fullscreen route.
- Large directories load progressively and recycle visible rows. Folder counts and accessible image, PDF and APK thumbnails load on demand. Rows show file size, modified timestamps and file-type icons; Recents groups by date without needing to open files first. Storage and folder permissions remain unchanged; Files remains read-only.

## New in 1.0.82

- **Automatic update notifications:** Android-scheduled metadata check about daily, connected and not low on battery. No automatic downloads/installations. Tap the notification to open Check for updates; the switch there controls background checks.
- Universal Recents across Full, Compact and Simple modes: recently opened apps, valid app shortcuts, phone settings, features, contacts and other supported results remain available under the existing history preferences. Hiding inline app shortcuts does not hide explicitly opened recent results.
- Device-specific Android settings and icons: discover the actual installed ROM's supported and accessible settings routes, including deeper settings offered by its Settings app. Android-protected private screens are not bypassed.
- **AI** button on every panel: tap to toggle smart semantic search; long-press to refresh apps, descriptions, settings, features and shortcuts and rebuild the local semantic/HNSW indexes. The notification shows progress and provides Pause, Resume and Stop. Existing index remains usable during refresh; no permanent indexing service when idle.
- Show authorized chat and contact profile pictures when the source supplies them. No private app databases are read.
- What's New after updates includes clickable directions, a persistent update log, and guidance for using the built-in Shizuku-compatible engine. External Shizuku remains optional; verify your built-in setup before deciding to remove the external app.

**Panel shortcut visibility:** the shortcuts button beside the panel header controls shows or hides app shortcuts in Full, Compact and Simple modes. The same preference is in Settings → Show app shortcuts on panel; hiding shortcuts removes their inline panel controls and unfiltered shortcut rows, but all valid shortcuts remain searchable and launchable (including frozen apps). Saved pins and freeze state are unchanged.


**Files Recents:** See recently created, downloaded or modified files and folders in shared storage and folders you've granted access to, even if you haven't opened them in EdgeSwitch. Recents scans on demand with a bounded search, and a separate opened history preserves your previously used files. Android storage permissions still apply.

## New in 1.0.77

- Floating calculator opens with a simple keypad; expand scientific functions with one key. Swipe right for the independent second calculator, left to return. Pull down on the display for scrollable history, and tap a row to edit its full calculation and update that same row on equals.
- Each calculator retains a rolling 365 days of timestamped calculations locally, without a fixed entry limit. Original creation and subsequent update times are displayed; existing saved primary history migrates to indexed local storage. Minimize restores the active calculation; Close clears only the active calculation, not history.

## New in 1.0.76

- Freezer and Auto Freeze selections no longer have a fixed app-count cap. Select any number of eligible installed user or system apps; existing authorization and protected-package rules remain.
- Large manual batches use an app-count-scaled operation budget and retain their verified Undo records. Screen-off Auto Freeze continues in bounded passes, remembering completed targets, checking safety on each pass and stopping when the screen wakes. Reports retain all decisions.

## New in 1.0.75
- The built-in service reports the exact EdgeSwitch release version, fixing false service-update prompts and repeat restart attempts.
- Built-in engine package changes use its existing authorized connection, avoiding cold helper startup for freeze and defrost. Confirm the actual Android package state for each change.
- Settings → Built-in engine recovery offers watchdog and start-on-boot setup after the first successful engine start. Keeps the optional turn-off-wireless-debugging-after-start option off. Android may require Wi-Fi authorization or pairing again. Explicit stop and permission revocation remain respected.
- Auto Freeze retries bounded interrupted batches while the same screen-off period remains active; privilege providers are protected from freezing. Idle sleep preserves Wi-Fi when using the built-in ADB-shell engine.

## New in 1.0.74
- Optional independent semantic search for phone features/settings and saved tags, using the same offline model and Auto/Exact/HNSW selection. Build the phone/tag indexes explicitly; app-description search remains independent. Existing exact matches and supported route checks stay intact.
- Expanded searchable in-app Help & tutorials covering current panel, engine, watchdog, search, freezer, links, gestures, tools, and backup features.

## New in 1.0.73
- Optional offline Smart semantic search for app descriptions, including frozen apps. Download the pinned English MiniLM model and build the local index in Settings → App descriptions → Smart semantic search. Ordinary search stays instant; meaning matches arrive asynchronously and never change link/file compatibility. Exact, HNSW and Auto modes. The optional model closes after idle or panel dismissal; rebuild changed descriptions explicitly.

## New in 1.0.72
- Optional Shizuku watchdog supports Android 11 and later with platform-specific recovery; Android 15+ uses Android-managed service recreation first. Deliberate Stop and Force stop remain effective.
- Search settings for **Disable built-in engine** to shut down its own server and background work without stopping the sidebar, external Shizuku, or direct-root functionality. Fresh installs leave the optional engine dormant.
- Built-in-engine Live Recents now reads the bounded task snapshot directly from its authorized shell connection, retaining the UserService fallback and independent external Shizuku and root backends.

## New in 1.0.71
- Shizuku compatibility now has one On/Off switch. First activation installs the already bundled signed compatibility component with explicit consent. No separate download.
- Off pauses third-party engine access and ends their hosted services and tracked commands. EdgeSwitch's own verified engine connections and user services stay available; individual approvals are preserved for reactivation.
- A foreign Shizuku installation is never automatically removed.

## New in 1.0.70
- Optional built-in EdgeSwitch Engine, using authorized wireless debugging (Android 11+) or root. It replaces neither your existing EdgeSwitch settings nor the external Shizuku option.
- In EdgeSwitch Settings, search for **Built-in privileged engine**. Enable it explicitly, then start via wireless pairing or root. Other apps are not automatically authorized.
- For apps that only recognize Shizuku, the engine includes an optional small compatibility app (not a second privileged engine). If another Shizuku is already installed, keep using it or manually stop/uninstall it before switching; EdgeSwitch never uninstalls it automatically. In the engine settings choose **Shizuku compatibility**, then **Install automatically**, and approve each client individually. You can revoke access and stop the engine.
- Card-list recovery and short handle-swipe handling have been refined across the existing panel modes.

## New in 1.0.69
- Choose from 30 swipe-up actions: existing EdgeSwitch tools, media transport and volume, dialer and alarms, flashlight, Home, Android Recents, notifications, Quick settings, screenshot, lock screen and common connectivity/display/battery settings.
- Native media and volume controls need no root or Shizuku. Some system actions require optional Accessibility access; flashlight requires camera permission and flash hardware. No continuous monitoring. Unsupported controls fail safely.
- The existing one-action direct launch, multi-action picker, inward/down swipes, long press, and saved selections are unchanged.

## New in 1.0.68
- Simple mode: tap the running-app count to bring green-dot apps to the top; tap again to restore the normal shelf.
- Drag any side or corner with the keyboard hidden. Simple mode remembers its own size and position in portrait and landscape, independently of Full/Compact.
- Shortcut buttons adapt to the available width, stacking in narrow panels and switching to two spaced columns in wider panels.
- Shared scrolling list now keeps visible cards clipped and correctly recycled, defers background row changes until scrolling settles, and preserves the visible app position instead of resetting the panel.

## New in 1.0.67
- Optional root-only Google app cache maintenance after Auto Freeze. Play Store, Wallet and Play Services must have no live activity or configured exception; only caches are cleared through the verified cache-only command. Off by default, no polling or app-data clearing.

## New in 1.0.66
- Separate cards: independent, spaced header controls, compact Auto links pill, gaps between tabs, running controls and Simple-mode title/refresh. The usage access action remains available in a narrower pill when needed. Other styles and all existing functions unchanged.

## New in 1.0.65
- Separate cards now removes the outer panel background entirely so the underlying app or wallpaper shows through small gaps. Each tile has its own 2dp themed outline. All five styles now have comfortable full-card-width shortcuts with 7dp spacing.
- Separate cards enters as a staggered stack, respecting the chosen entrance direction/fade, speed and reduced-motion setting. Other styles retain their existing motion.

## New in 1.0.64
- Appearance → Panel style: Glass cards and Separate cards use individually spaced rounded cards, outlines and shadows with your existing theme colors. Existing styles remain.
- Simple mode shows live green-dot apps with the existing Live Recents permission. Swipe a background app sideways to dismiss its task without freezing it. Close all apps is available in Full, Compact and Simple when live task access is available on Android 15+; focused/visible tasks, protected packages and configured notification exceptions are skipped.

## New in 1.0.63
- Start EdgeSwitch directly from a Home-screen widget or pinned shortcut; Settings → Home-screen Start controls. No periodic widget refresh or separate background service.

## New in 1.0.62
- Shizuku watchdog is now a direct, optional Settings control on every model. Android 11+ and authorized non-root Shizuku are required; it remains off by default. Automatic HONOR recovery is unchanged.

## New in 1.0.61
- Optional Shizuku watchdog for HONOR Android 15+: a separate authorized non-root helper waits for sidebar process death, checks the system exit reason, and makes a single cancellable recovery request after unexpected low-memory/SIGKILL termination. Enable under HONOR background protection → Shizuku watchdog. Off by default; manual Stop and Android stop controls remain effective. No polling, wake locks or system-package changes. Normal Android recovery remains first.

## New in 1.0.60
- Simple mode keeps its narrow app shelf when search is empty; typed queries now use the same universal search as Full and Compact, including settings, app actions, history, contacts where permitted, tags and web fallback.
- HONOR-only system-managed sticky sidebar recovery after unexpected process termination, with a local background protection status and Android process-exit diagnostics. Intentional Stop and operating-system force stop remain respected; no privileged watchdog, wake locks, polling or system package changes. Other manufacturers keep the existing non-sticky service policy.
- Bounded recovery attempts after a transient overlay rejection on HONOR. Actual MagicOS firmware behaviour is device-dependent.

## New in 1.0.59
- App cards display up to four real published or saved shortcuts for quick access, including frozen apps. Additional shortcuts remain available through the app actions menu.
- Three panel modes: Full, Compact and a narrow Simple mode with centred app icons, grouped shortcuts, bottom app search and keyboard/mode controls. Settings also provides a Panel mode picker.

## New in 1.0.58
- Device Admin is search-only whether inactive or active. Search for **Device Admin** to see the activation or active-management control, including deactivation. Android device-admin settings remain available.

## New in 1.0.57
- Search EdgeSwitch settings for **Activate Device Admin**. The main settings page hides activation while inactive; active Device Admin remains visible and can always be deactivated by the owner.

## New in 1.0.56
- Settings shows **Start EdgeSwitch** only when the sidebar is off. Search settings for **Stop EdgeSwitch** to stop it; the notification no longer has a Stop action.
- Optional **Device Admin** protects against accidental stopping and uninstalling wherever Android enforces that protection. Deactivate it at any time in EdgeSwitch or Android settings. No device policies are requested; Android retains control of stopping the app.

## New in 1.0.55
- A frozen website app is enabled first, then EdgeSwitch waits briefly for Android's real link handler to become ready and forwards the exact original link through native dispatch when available. No separate launcher page or background watcher; Last handoff includes only the local delivery method and target activity.
- Long-press an enabled app and select **Freeze app** to freeze that app directly without opening the freezer list.

## New in 1.0.54
- Resolve the exact original link through Android's native activity preference after enabling the selected website app. Preserve the original VIEW category when supported, fall back only to a verified exact activity, and avoid forcing a separate launcher task.

## New in 1.0.53
- Recover a frozen website app using Android’s verified domain association even when both exact activity discovery sources miss it. After waking it, resolve the original URL using Android itself; never substitute the app’s home page. Includes an offline, Google-signed Gmail association for mail.google.com/mail/ when the platform omits association metadata. Auto links still requires Android approval; an explicitly remembered compatible app can also open automatically.
- Search the incoming web and email app chooser by name, package or installed description, including frozen candidates. Remember and Clear default remain available.

## New in 1.0.52
- Frozen website handlers omitted by Android’s resolver are recovered from their installed APK’s exact supported-link declarations, then rechecked after enabling. Auto links, remembered choices, explicit site exceptions, and browser fallback stay intact.

## New in 1.0.51
- Wider floating scientific calculator with haptic key presses, exact fractions, degree/radian trig, powers, roots, logarithms and factorials. Minimize or dismiss to resume from swipe-up; Close ends the calculation without deleting the last 200 saved calculations. History stays on the device. (The 200-entry limit was replaced by a rolling year in 1.0.77.)

## New in 1.0.50
- **Settings → Sidebar handle → Swipe up actions** adds an offline calculator and configurable quick actions. One action opens directly; several open a menu. No action is selected by default, and the existing inward/down swipes and long presses are unchanged.

## New in 1.0.49
- Optional notification badges and current notification previews in Compact and Full modes. In Settings, search for **Panel notification previews**. Requires separate Android Notification Access; nothing is saved or sent, and existing app actions stay available.

## New in 1.0.43
- Hold the EdgeSwitch handle still, then release to open the QR and barcode scanner directly. Hold and drag still moves the handle. Scans stay on the phone unless you choose to open or search a result. Optional **Scan history** is off by default and keeps up to 50 scans locally; it does not save Wi-Fi or authenticator setup codes.
- Long-press an app in the floating panel to pause scheduled Auto Freeze for 15 minutes, one hour, or until you resume it. Resuming removes only that app's pause.
- Review potential rule conflicts before saving. The review explains when Auto Freeze could freeze an app enabled by a rule without changing the rule or any app state.

## New in 1.0.42
- **Settings → Battery optimization → Undo last battery change** restores only verified changes recorded in the most recent bulk action. It cannot undo an action done before this version.
- Search phone with prefixes such as `frozen camera`, `running music`, and `settings hotspot`. Running uses the existing Live Recents permission.
- **Settings → Enable rules → Suggest helper rules** optionally learns from repeated launches made through EdgeSwitch. Suggestions stay local and require approval before becoming rules.

## New in 1.0.41
- Use **Settings → Battery optimization** to optimize all installed user apps or exempt them in one tap, including frozen apps.
- Uses Android access first, then authorized Shizuku, then optional enabled root. The result reports the apps whose state Android confirmed; system apps and app freezing are unchanged.

## New in 1.0.40
- See **Last handoff** and manage **Auto links exceptions** under **Web and email link routing**.
- Retry the same link, email, share, or file after an interrupted enable, or choose another app. The local result does not save the URL, draft, share or file.

## New in 1.0.39

- Android-delivered web links, email drafts, shares and Open with use the selected app’s Enable rule before delivering the original request. Configured helpers and the selected app can be thawed using existing authorization; an incomplete rule leaves the chooser available. No private app-to-app requests are intercepted and no background watcher is added.


## New in 0.1.63

- Screen-off Auto Freeze applies to checked user apps and checked eligible system apps. Charging, active-notification and foreground (including Live Recents when enabled) exceptions still apply. Core system components, the current home and keyboard, and active device admins stay protected from automatic system-app freezing.

## New in 0.1.62

- Unlock Freezer → System apps with your phone lock to check or drag-select preinstalled apps and freeze or unfreeze the checked apps. Core Android and active home/keyboard components stay protected. System selections do not run on the Auto Freeze timer.

## New in 0.1.61

- Opening the search keyboard refreshes local search data once per panel opening. Typing remains available, and other apps’ keyboards do not trigger a refresh.

A native, standalone Android sidebar. It does not replace the default launcher.

## New in 0.1.60

- The Share picker finds web links inside messages, offers installed apps for the website first and general browsers next, and keeps forwarding the original text as a separate choice. For messages with several links, choose which URL to open. Link detection never loads or follows a URL.

- Settings → Export app list saves a local text report of installed apps, their package IDs, versions and enabled or disabled state. It does not contain contacts, notifications, usage or shared content.

## New in 0.1.59

- Share and Open with choices explain the format each app declares, such as links, photos, videos, or PDFs. Unverified broad matches are separate and cannot become defaults.
- Hold an app in the system sharing or file picker to see details and optionally look up its public Google Play or F-Droid description. Only that app’s package name is looked up; shared content stays off the network.

## New in 0.1.58

- The panel snowflake and search results for Freeze all and Defrost all act directly on your selected apps after phone authentication, without a review screen.

## New in 0.1.57

- The floating panel and its handle fit above the on-screen keyboard. The handle returns to its saved height after the keyboard closes.

## New in 0.1.56

- Freeze all and Defrost all are searchable and available as launcher shortcuts. The panel snowflake opens the same selected-app review. No actions run before confirmation.

## New in 0.1.55

- Live Recents checks ADB-started Shizuku first; root is an optional, separately authorized fallback. No notification or accessibility access is needed.
- Freezer prefers Shizuku for manual and scheduled operations. Root is an optional fallback; notification exceptions still fail closed if they cannot be checked.
- Android’s built-in historical notification archive and managed floating-window controls retain their previous root requirements until a compatible non-root route is verified.

## New in 0.1.54

- **Check Live Recents root access** lets you authorize root directly for Live Recents, without enabling Auto Freeze or automatic thaw. It distinguishes missing root from an unavailable Android live-task list. A slower task check has more time to complete.

## New in 0.1.53

- **Settings → Live Recents** controls the dots, count, and live task snapshots (including the extra Auto Freeze protection for live recent apps). It is on by default and changes immediately. Turning it off leaves the normal 20-entry history and other Auto Freeze exceptions intact.

## New in 0.1.52

- Recents holds up to 20 entries. With authorized root, it shows a green dot and a unique running-app count for user-opened recent apps with a live Android activity, including those kept in memory after minimizing. A killed app or a service-only background wake has no dot.
- Running checks refresh only while Recents is visible, and run once when needed for the Auto Freeze foreground exception. With that exception on, live apps in Recents stay enabled. No new background monitor.
- A cached task may not be actively using the CPU. Exact task visibility depends on the Android build.

## New in 0.1.51

- Auto Freeze has three independent exceptions: **Charging**, **Apps with notifications**, and **Apps on foreground**. Charging and foreground retain their previous defaults; the notification exception is opt-in.
- When enabled, the notification exception uses one root snapshot of Android’s active notification keys for the current Android user. It does not get notification titles or text, save notification data, register a listener, or add polling. If required exception data is unavailable, Auto Freeze skips the run rather than freezing an app it cannot check.
- The foreground exception protects resumed apps and the last app Android reported in the foreground before the screen went off. Usage Access is only needed for that exception. The existing media, calls and floating-window safeguards remain.

## New in 0.1.50

- Frozen rows stay blue whether checked or unchecked. Filter by frozen status and selection independently, include or hide packages without a launcher icon, and sort by name, package name or newest update.
- Optionally turn on **Lock Freezer on entry** under **Settings → Auto Freeze** (off by default). The System apps tab independently uses your existing Android screen lock. On Android 11 and later the system can also offer enrolled, app-supported biometrics. EdgeSwitch does not see or store your credentials.
- System apps cannot be checked or changed in bulk. An individual Freeze still shows a system-app warning. Leaving the System apps tab or backgrounding the screen locks it again.

## New in 0.1.49

- User-installed apps are no longer blocked just because they provide VPN, keyboard, launcher, accessibility or similar services, or have no launcher icon. EdgeSwitch keeps itself out of its own freezer so it remains available for recovery.
- Manual freezing of system apps shows a warning instead of hiding the action. Check them on the System apps tab to include them in a manual bulk run. Android may still deny a package change. System app selection is session-only and never enters the screen-off Auto Freeze list.
- Bulk actions still apply only to checked apps, and individual apps can be unticked before confirmation. No new background jobs.

## New in 0.1.48

- Tapping a Freezer checkbox changes only that app. Drag-select starts after an intentional vertical move, so normal finger movement during a tap no longer starts a batch. Taps and batch changes give system haptic feedback when enabled.

- In the Freezer, **Bulk actions** lets you freeze or unfreeze all checked apps in one run. Untick individual apps in the confirmation list to skip them without changing their Auto Freeze selection.

## New in 0.1.47
- The Freezer has searchable **User apps** and **System apps** tabs with names, icons, package IDs, selection checkboxes and frozen-state filters. Long-press for Run, Freeze/Defrost, list controls, App info, supported launcher shortcuts and Android’s uninstall confirmation. Home shortcuts are limited to actions an app exposes and launchers that accept pinning. The full installed package list stays on-device.
- Drag down the checkbox column to select or deselect a batch; the rest of the list still scrolls normally. A selection is saved once when you lift your finger.

- **Settings → Auto Freeze** is off by default. Select the apps you want to freeze and a screen-off delay of 1, 5, 10, 15, 30, 45 or 60 minutes. The optional 30-minute choice is not preset.
- Auto Freeze runs only while the regular sidebar is enabled. It schedules one Android alarm per screen-off session, cancels on wake or sidebar stop, and uses no periodic polling, notification listener, exact-alarm permission or new resident service. Android may defer the alarm in Doze.
- Requires root and Usage Access to protect the last foreground app. It skips while playing media, on a call, or while EdgeSwitch manages floating windows. Skip while charging is on by default. System apps are not scheduled for Auto Freeze.
- Freeze means Android disables the chosen package without uninstalling it or deleting its data. Its notifications and background jobs won’t run while disabled. Use EdgeSwitch’s existing Disabled tab to re-enable it. After switching from another freezer, defrost your apps there first. Disabling the schedule does not automatically thaw them.

## New in 0.1.46

- Any enable rule can include **Every detected game**. When you launch that rule’s app from the panel, EdgeSwitch checks Android’s game metadata and re-enables the matching frozen games. No game is opened. You can still add specific helpers, including apps Android does not label as games.

## New in 0.1.45

- **Settings → Enable rules** lets you choose helper apps that EdgeSwitch re-enables before opening a specific app or app shortcut from the panel. It uses existing root or Shizuku permission. Rules do not apply to starts from other launchers, do not intercept signals, and do not re-freeze helper apps.

## New in 0.1.44

- Choose EdgeSwitch in Android’s Share menu, then select a compatible app. The picker is floating by default, and can expand to fullscreen.
- Open and Share choices show app icons and names. A small snowflake marks apps that need re-enabling.
- Clear a remembered choice in the picker, or clear all EdgeSwitch Open and Share choices in Settings. Android’s defaults are unchanged.

## New in 0.1.43

- In Android’s chooser, select **EdgeSwitch** to pass a file to a compatible installed viewer. An enabled single match opens immediately; if there are multiple matches or a disabled viewer needs approval, choose once and optionally remember it. A remembered viewer can re-enable through existing authorization. Only a temporary read grant for the selected file is forwarded.

- Files previews Markdown headings and lists, and supported local images, in the floating panel. **Open with** and optional fullscreen remain available.
- Unpinning an app or shortcut, or removing a file or folder favorite, now offers **Undo** in the panel.
- Turn on **Compact panel** in EdgeSwitch settings for more room. Hold an icon to see its label. Off by default.

## New in 0.1.42

- Files remembers the last accessible folder, sort, direction, and filter. Tap **Storage home** (house icon) to go straight to the root of your current storage. Search terms and file contents are not saved.

## New in 0.1.41

- Swipe sideways along the floating panel’s single-line tabs to see more.
- Files starts at internal shared storage after a one-time **Allow storage access** grant. **Storage** switches to other mounted volumes or a picker-selected folder. Private app folders remain inaccessible.

## New in 0.1.40

- In **Files**, hold a document or folder to add it to **Favorites**. Favorites are references, not copies and not a storage index. Opening one rechecks read permission to its original folder.
- In the floating **Pairs** tab, tap **Create app pair**, then select the first and second apps. Open or remove saved pairs from the same tab. Opening uses the existing native split-screen bridge on compatible ROMs; saving does not require the bridge.
- **App usage** and **Notification archive** open in the floating panel by default. Each has optional **Full screen** and a way back to the same floating view. Usage refresh stays manual.

## Files tab

**Files** opens a file manager inside the resizable EdgeSwitch panel. On Android 11 and newer, **Allow storage access** uses Android’s optional All files access permission to browse shared folders and explicitly manage selected items; private app folders remain inaccessible. **Storage → Choose folder** uses Android’s picker if you prefer narrower access. Read-only grants still work for reading; writes need a provider-authorized write grant and supported operation. Browse folders, search their contents, filter by media type, or sort by name, size and modification time in either direction. **Refresh** rereads that folder; filtering or sorting an already loaded view does not rescan storage.

TXT and Markdown preview locally as selectable text. **Open with** offers compatible apps and passes only a read grant for the selected document. Long-press a file to override a saved choice. Disabled compatible apps are listed; choosing one can use the existing Shizuku/root authorization or Android’s manual enable flow. **Defaults** clears EdgeSwitch’s saved choices or forgets the folder. **Full screen** is optional; Back returns to the floating Files tab. No indexing service, automatic editing, or background file scan.

Use the checkbox on a file or folder, or **Select all** for the currently loaded listing (including its active search/type filter). The selected-item count opens actions: share, compatible Open with, details, favorites, ZIP archive, confirmed permanent deletion, rename (single item), copy/move to a chosen shared-storage folder, and copy names/locations. Browse, Favorites and Recents each have independent selection; changing the listing clears it, so invisible items cannot be deleted by mistake. Ordinary taps open files when nothing is selected; in selection mode they toggle the row. Back clears selection. **Copy/Move → Paste** requires a shared-storage destination; Move requires the same volume. ZIP generation, copy, metadata and mutations run only on demand with cancellation and result reporting (bulk operations and folder walks are capped at 10,000 items per operation/tree). ZIPs and copy/move do not overwrite existing items. Selected folders include descendants; protected storage containers, private app paths, symlinks and unsupported documents are refused. Folder operations can partially complete if interrupted; the results show failures. Android shares at most 32 exact file URIs read-only; ZIP folders or larger batches before sharing. Multi-file Open with uses actual `ACTION_SEND_MULTIPLE` handlers instead of pretending single-document viewers accept several files. EdgeSwitch’s private storage provider remains read-only to other apps.

## App usage history

Tap the **App usage** chart icon in the EdgeSwitch panel, grant Android’s **Usage access**, then tap **Refresh usage**. This viewer uses Smart S Launcher’s Overview, Heatmap, Timeline, Detailed and Installs layouts. EdgeSwitch reads Android’s records on demand, keeps the snapshot in memory and never starts a usage tracker, writes a usage database or uploads usage data. Android keeps detailed events for only a short time; older periods may show daily totals but not a timeline. Installs shows first install and last update data available for currently visible installed apps, not an uninstall log. Recents is unchanged.

## New in 0.1.37

- EdgeSwitch tolerates common typing mistakes, such as `chst` for `chat`. Results that match what you actually typed stay ahead of typo matches.
- Drag the panel's edge marks or corners to resize the panel itself. The separate handle and floating app windows are unchanged.
- Tap **Tags** on a search result and choose **Add tag** or **Remove tag** without leaving the panel. You can still manage tags in Settings.

## Deeper search

Tap **Refresh** at the top of the EdgeSwitch panel to rebuild the local search index. It includes nested preferences discoverable through supported Android Settings screens, app-published settings and features, and the shortcuts EdgeSwitch can already reach. Compare the result subtitle to see which screen will open. Android and individual apps still control which screens are exposed; an app’s private features cannot be listed or opened without its support.

The deeper index is built on demand, not while the phone is idle. Refresh does not launch apps, change Settings values, or enable any installed services.

## Notification archive

The bell in the sidebar opens EdgeSwitch’s searchable local archive. On supported rooted Android 16 phones, you can opt in to read-only imports from Android’s saved notification history. EdgeSwitch keeps imported entries for up to 30 days, without adding a live notification listener or changing Android’s own history.

- Search, select and copy text, share via Android’s chooser, or open the originating app.
- Optional timed imports can be set from 1 to 12 hours. The separate plug-in trigger needs the existing sidebar service to be running.
- Back from the archive returns to the EdgeSwitch panel when Android allows the overlay.
- Manual backups include the local notification archive. Keep the backup private: it can contain personal notification text.

## New in 0.1.18

- The top **Refresh** button updates Android settings routes, apps, shortcuts, tags, and optional contacts. The first sidebar open only loads the basic list; contact indexing always starts from a manual refresh. Close stays in the footer.
- Recents still update when an item opens. Searching filters the in-memory snapshot; EdgeSwitch does not schedule periodic indexing or rescan on package broadcasts. Screen off closes the sidebar and cancels refresh work. The enabled sidebar still has its idle Android service so it can restore its handle when the screen wakes.
- The sidebar and settings adapt to landscape. Contact snapshots stay in memory, not in the backup, and need a refresh after Android stops the app process.

## New in 0.1.17

- **Refresh** indexes externally launchable manifest shortcuts of enabled and disabled apps without re-enabling them. EdgeSwitch retains previously discovered shortcut identities even when an app or its launcher publication is temporarily unavailable.
- For private or dynamic launcher shortcuts, use **Add or manage saved shortcuts → Start shortcut capture → Index and save launcher shortcuts**, then restore your normal Home app. This requests Android bindings for available published shortcuts without adding them to EdgeSwitch’s Pinned tab. Android cannot list private actions that were never published or import another launcher's private pins.
- Pinned and tagged app shortcuts are retained in EdgeSwitch even when their apps are disabled. Tapping a saved shortcut uses the existing Shizuku, root or Android Settings enable flow and then tries the exact shortcut, not the app’s main screen.
- For dynamic shortcuts, Android retains the publisher’s exact action for pins it authorized. **Add or manage saved shortcuts → Start shortcut capture → Reconnect all saved pins** rebinds available pinned actions while EdgeSwitch temporarily holds the Home role. Existing pins owned by a different Home app are not imported. Android does not expose a private pinned shortcut’s underlying action. If Android drops a binding during a freeze, EdgeSwitch first checks the same publisher and shortcut ID for a fresh, public manifest action. If no safe exact action exists, tapping the saved pin shows a repair screen; choose EdgeSwitch temporarily as Home to reconnect just that pin without deleting it. If the publisher no longer exposes the private action, recreate it in the original app after thawing. Recapturing the same publisher ID keeps its position and tags. A shortcut that was already unavailable before EdgeSwitch recorded it must first be made available again.
- **Icon pack** applies a compatible installed appfilter pack to the sidebar. Unmapped icons use the usual system drawable.
- **Backup and restore** writes or reads an explicit local file through Android’s document picker. Android permissions, other apps’ data, active window sessions and system-held shortcut bindings are not portable.
- **Check for updates** manually checks the official GitHub repository’s latest stable public release. It never downgrades or silently installs an APK.

## New in 0.1.16

- **Add or manage saved shortcuts** captures shortcuts that compatible apps send only to Home, including custom folder shortcuts. Android asks you to temporarily select **EdgeSwitch** (shown as **EdgeSwitch Shortcut Capture** on some devices). Open the publisher, use its **Add to Home** or **Create shortcut**, accept in EdgeSwitch, then use the **Restore** action to select your usual launcher. The shortcut appears in Pinned and Search, and in Recent after opening.
- This saves a fresh pin, not an import from another launcher. The existing launcher layout is not read or changed. EdgeSwitch stores a display label and Android's shortcut ID, not shortcut intents or folder permissions. Root and Shizuku are not needed for capture or fullscreen opening.

## New in 0.1.15

- Re-enable and open disabled apps without root using Shizuku v13+ started through Wireless debugging. Tap a disabled app and choose **Allow one-tap enable with Shizuku**, then grant permission. Only the selected app in the current profile is affected.
- Existing root and manual Android Settings routes remain available. On supported rooted devices the existing window modes are unchanged; Shizuku does not add rootless floating windows or live miniatures.

## New in 0.1.14

- **Recent** records successful sidebar launches, including supported chat/contact actions, app shortcuts and Settings screens. EdgeSwitch saves only a local contact action key and resolves it again when needed; turning off contact search clears those recent entries.
- Hold a shortcut, contact action or Settings result for **Open in floating window** or **Open as miniature**. On supported Android 15/16 devices, EdgeSwitch opens the original action with ordinary Android permissions, then uses authorized root only to move the task it can identify. An unverified or unsupported action never substitutes a different task or silently relaunches the app’s home screen.

## New in 0.1.13

The sidebar footer has **Show / Hide keyboard** on the left and **Close** on the right. The keyboard toggle keeps the query in place. Close dismisses the panel without stopping the sidebar service or hiding the edge handle.

## New in 0.1.12

- Search publicly exposed, launchable app shortcuts. Android limits private, dynamic and pinned shortcuts to authorized launchers; EdgeSwitch does not need to replace your launcher.
- Turn on **Search contacts** to search the Android address book on-device. Phone and SMS actions open the dialer or composer. Chat actions are shown only when the app exposes a compatible action for that contact. EdgeSwitch does not read chats or messages, and does not automatically call or send anything.
- In **Settings → Manage tags**, hold an item to add, remove or suggest tags. Type a tag normally in the sidebar or use `tag work` to search only tags. Existing sidebar long-press actions are unchanged.
- For an app in **Manage tags**, use **App info** or **Share APK**. Split installs are shared as a ZIP of the installed APK parts, not as a standalone installable APK.

## New in 0.1.11

In EdgeSwitch settings, turn on **Open keyboard on launch** to focus search and show the keyboard whenever you tap the edge handle to open the sidebar. It is off by default and does not open the keyboard when the service starts.

## New in 0.1.6
- Hold the handle until it vibrates, then drag. It docks on the nearest edge and remembers its height.
- Press Enter or Go in a non-empty search to open the top result.
- Find more system Settings features, including Developer options when enabled for your profile. Results that open a containing screen say so. EdgeSwitch doesn't use root to navigate Settings or change these settings. On supported ROMs, try “WhatsApp notifications”, “app language WhatsApp”, or “default links Chrome” for an app’s own Settings screen.

## Features
- Material 3 Expressive-inspired layout, segmented controls, grouped rows, and dynamic light and dark colors from Android 14 onward. Older Android versions use a built-in light or dark palette.
- The sidebar slides in from either edge and settles with a short spring. Controls respond to taps; motion stops when the transition finishes. **Reduce motion** in EdgeSwitch disables its custom motion. The app also honors Android's animator setting.
- No third-party libraries or extra permissions for appearance or motion.

## On the phone
1. Install the signed APK and open EdgeSwitch.
2. Tap **Allow display over other apps**. In Android Settings, pick EdgeSwitch and allow it.
3. Return to EdgeSwitch and tap **Start sidebar**. The small colored handle appears on the right by default. You can move it to the left from the app.
4. Tap the handle and type in **Search apps & settings** to search enabled and disabled apps by name or package, or open matching Android Settings screens. The **Settings** tab lists shortcuts supported on your phone. Try “WiFi networks”, “Bluetooth”, “NFC”, “app settings”, or “app info WhatsApp”. Clear the query to return to the current tab. Tap an app to open it or hold it to choose Pin, Floating, or Miniature. **Recent** only lists launches initiated from EdgeSwitch.
5. Stop the sidebar from its settings screen or optional notification. The app does not automatically restart after reboot or a forced stop.

Shortcuts open system pages only; they don’t toggle radios, scan networks or devices, or read nearby Wi-Fi names. NFC is shown only when supported. The app skips missing, protected, or non-system destinations.

Android may hide the handle on lock or security-sensitive screens. In **Disabled**, tap an installed app that has a launcher screen. Choose **Allow one-tap enable with Shizuku** while Shizuku is running, or **Allow one-tap enable with root**. If neither is available, choose **Enable manually in Android Settings**, tap Enable there and return to EdgeSwitch; it then opens the app. You may turn off automatic enable in EdgeSwitch settings. Only the selected app in the current Android profile is changed. Work-policy restrictions and packages without launcher activities are not overridden.

Single tap and Enter open apps fullscreen. Hold an app in the sidebar to open a floating window or live miniature. These modes require Android 15 or 16, ROM support for freeform windows, overlay permission, and root authorization in your root manager. The sidebar can run independently without root.

A live miniature shows the existing app on its own Android virtual display. Tap the miniature to restore the same task in a native floating window, or hold and drag to move the miniature. The restored window supports the Android keyboard and has drag, resize, minimize, maximize and close controls. Multiple miniatures can remain live at once. Android can still reclaim tasks under memory pressure.

Use **Recover floating windows** in EdgeSwitch or **Restore all and stop** in the window controls notification to return managed tasks to the phone display. The window service pauses reconciliation when the screen is locked or off and uses lightweight task reads while previews stay on virtual displays.

## Build from source
The reference build uses OpenJDK 21 with its compiler module, the Android API 36 platform, Android Build Tools 36.0.0, Bash, and Python 3. There are no third-party app dependencies.

```sh
ANDROID_JAR="$ANDROID_HOME/platforms/android-36/android.jar" \
BUILD_TOOLS="$ANDROID_HOME/build-tools/36.0.0" ./build.sh
```

This creates `build/unsigned.apk`. To produce an installable update, set `SIGNING_KEYSTORE`, `SIGNING_PASSWORD_FILE`, and, if necessary, `SIGNING_ALIAS` when invoking the script. The same signing key is needed for an in-place update. Never put a signing key or password in the source ZIP. For matching release builds, leave `ECJ_JAR` unset and use OpenJDK 21, Android Platform 36 revision 2, and Android Build Tools 36.0.0 on Linux. `ECJ_JAR` is supported as a developer fallback but produces a different binary.

## Tests and GitHub Actions

Run `ANDROID_JAR=… bash tests/host-checks.sh` for sidebar routing, search, recents, motion and launch flags. The workflow also runs Smart S task identity and window-frame regression tests. Its API 35 and 36 jobs use disposable Google APIs emulators to test live surface pixels, task and activity retention, gestures, keyboard input, multiple miniatures and the sidebar.

GitHub Actions accepts `EDGESWITCH_KEYSTORE_BASE64` and `EDGESWITCH_KEYSTORE_PASSWORD` repository secrets and an optional `EDGESWITCH_KEY_ALIAS` variable. It verifies the signing certificate against the 0.1.9 APK before attaching a signed update.

For additional on-device search tests, run `tests/search-device/build.sh` and `tests/search-device/run.sh` on a disposable emulator. They use a test app and a synthetic contact and check shortcut eligibility, contact consent, app-exposed chat actions, tags and APK sharing.

## License

The combined EdgeSwitch application includes the GPL-3.0 Smart S Launcher window engine. See [engine provenance and licensing](porting/smart-s-window-engine/PORTING.md) and the [GPL text](porting/smart-s-window-engine/LICENSE). Original EdgeSwitch code carries its [Apache-2.0 license](LICENSES/Apache-2.0.txt).

### Panel personalisation

Search results show the tags saved to each result. Hold an app in the panel and tap
**Rename app** to set a local display name; both names remain searchable. Use **Restore
original name** to undo it. Frozen rows use the selected icon pack or original Android
icon in greyscale. The panel Back button returns from subpages. Android Back does the same
unless **Back returns to previous panel page** is turned off in EdgeSwitch settings.

Recent rows show the recorded launch time for apps and actions opened with EdgeSwitch.
You’ll see minutes ago for the first hour, then the local time (and date for earlier days).
No background tracker or polling is required; rows without recorded times are left blank.

### App-launch rules and external file handoffs (1.0.31)

In **Enable rules**, choose **Enable app-launch detection**, then enable **EdgeSwitch app-launch rules** in Android Accessibility. Only configured app packages generate window-state callbacks; this service does not read screen content or poll in the background. Panel and EdgeSwitch shortcut launches still enable helpers before launching; for other apps the window event arrives just after the app opens. Root/Shizuku or a configured supported thaw method is still required.

Choose EdgeSwitch from Android's Open with menu to search all installed apps, with compatible file viewers listed first (including disabled viewers). A selected compatible frozen app is enabled before the original URI is delivered. An app without a compatible Android file-view activity is listed but cannot be made to read the file. Set a default by checking the remember box; clear automatically applied defaults in **Apps & links → Clear Open and Share defaults**. The original exact URI must have a valid read grant; only read access to that URI is forwarded.

### Open site links in apps automatically

Turn on **Auto links** in either floating-panel mode, or use **Settings → Web and email link routing**. EdgeSwitch skips its chooser when it already knows a compatible app you selected or Android approves the app for that site. Unverified matches still ask you first. Compact mode shows **Running** next to **Recent** only while background apps are detected.

### Use an app once, and understand what stayed enabled

- Hold an app in the floating panel and choose **Use once**. EdgeSwitch enables the app and its configured helpers as needed. The panel’s **End Use once session** option refreezes only apps actually enabled by that session. Close active apps or stop playback before ending; apps still protected stay enabled and can be retried. There is no new background watcher.
- Use **Undo Freeze All** from Search phone or Freezer. It reviews the last manual freeze batch and restores eligible apps whose state is still unchanged. It does not undo a scheduled Auto Freeze run.
- Hold a green dot or choose **Why is this app still awake?** in an app’s menu to see the last recorded Auto Freeze decision. If a condition held the sidebar awake instead, it is shown separately. This is a record of a past decision, not a live activity or CPU monitor.

App changes use the freezer permissions already configured on the device.

**Settings → Auto Freeze → Freeze controls** contains independent switches for Use once, Undo Freeze All, and Freeze explanations. End Use once review is on by default. It shows which apps can be refrozen, which are protected, and which changed. Confirmation rechecks the same apps; it never adds newly eligible apps that were not approved. Turn off starting sessions without losing the option to end a session already active. Undo can show or hide the after-batch shortcut and detailed restore review. Green-dot hold is optional, and recorded app decisions and blocked sidebar sleep reasons are kept separate.

### Bluetooth panel profiles, web link testing and Settings rollback

- In **Settings → Enable rules → Bluetooth panel profiles**, select an already paired device and order the apps to show first. Compact and full panels apply that list to Recent, Pinned and All apps while the connected device is observed. Disconnecting restores the normal order. A profile itself never runs, enables or freezes an app. If EdgeSwitch starts after the device connected, reconnect it once so the sidebar sees the event.
- In **Settings → Web and email link routing → Test a web link**, enter an exact web URL to see the app, browser or chooser EdgeSwitch would use, including frozen status. The preview resolves locally; it does not open a page, run a browser, unfreeze an app, or save the URL.
- In Settings, search for **Undo last settings change** to compare and restore the previous supported layout, search or idle-sleep preference. This is a single operation, not a backup restore. It does not edit permissions, connectivity, freeze selections, histories or app states.

### Built-in verified updates (1.0.78)

Open **Settings → Backup & help → Check for updates**. EdgeSwitch downloads the public stable APK into private app storage, with progress plus Pause, Resume and Stop controls in the update screen and notification. A paused or interrupted partial download resumes using a validated HTTP byte range (or safely restarts when the server does not support ranges). Stop removes the pending file only. The downloaded byte count and SHA-256 must match the published GitHub release, and the APK must be a newer EdgeSwitch build with the original signing certificate. Install through Android's own package installation session, after granting the install-from-this-source permission if needed and confirming Android's installation prompt. This path does not require root, Shizuku, a web browser or a third-party updater. Older versions need one normal APK update before this feature is available.

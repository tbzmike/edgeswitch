# EdgeSwitch 1.0.102 — four reported bugs

## Exact candidate identity

- Package `za.co.edgeswitch.sidebar`, versionCode 216, versionName 1.0.102.
- Production source commit `878442cf1e492d30bfc31a1dfa4fe774cb172519`, from public 1.0.101 `a53ba4aef67091a1fe6b3844ceea22820e328f36`. Superseded diagnostic candidates were not published.
- Exact production build: [run 52828299003](https://github.com/tbzmike/edgeswitch/actions/runs/52828299003).
- Exact unsigned APK SHA-256 `f1b34a180d5e08cbc243d382342d8fe39bac9e96b58bb64d9b5502073e799ee3`.
- Exact original-signed APK SHA-256 `717eebafb6ac894b15b7a45922d44a0752fe157c63d0f7b43c67001353a1b73f` (89,192,626 bytes); original signing certificate SHA-256 `1daca23323cd7a83a58d17fba36f0ce47beb0f957ba47d0c0d7a13b15076a227`.
- Embedded signed companion remains byte-identical: `040b9fcf484b57f2c4b6406a3302391b40f5ca607f4f48d47a7932086c7b61b7`. Verified original v3 signature and 16KiB alignment; public signature-block reconstruction produced byte-identical APK. No private signing key in source or CI.
- Exact signed verification: [run 52829955708](https://github.com/tbzmike/edgeswitch/actions/runs/52829955708).

## 1. Split screen greyed out

The previous chooser required a package-shaped Android-app referrer before asking the task service to identify an external source. Actual external VIEW callers can supply a web referrer instead. The original signed 1.0.101 reproduced the disabled split action with a known compatible source and target on Android 16 in [run 52824998718](https://github.com/tbzmike/edgeswitch/actions/runs/52824998718): chooser task #12 was translucent and visible over original source task #11, and Android recorded the source package and UID despite the HTTPS referrer. The older chooser also required Shizuku UID 2000, so an already authorized root-mode Shizuku service could not take the exact split route even when the phone itself supported native split.

The updated chooser uses a bounded, same-user Android activity-record provenance check, exact manifest alias handling, unique original task and recorded caller checks, and a read-only capability probe with an explicit retry/reason. A supplied referrer is not authoritative for external split. Already-authorized Shizuku ADB and root modes are accepted; no new permission request or generic-app fallback. Resizability, app protection, ambiguous sources and distinct tasks are enforced. The original source task must remain the same; exact URI, query and fragment are delivered by ordinary Android intent handoff. Only actual distinct visible non-overlapping panes report verified split. The exact original-signed Android16 runtime verified HTTPS-referrer and manifest-resolved implicit VIEW with deliberately incorrect Android-app referrer; source task/page retention, exact URI/query/fragment and both independent visible task frames passed. The corrected exact-signed frozen-target run [52831528049](https://github.com/tbzmike/edgeswitch/actions/runs/52831528049) verified the real disabled package became enabled and opened in native split, preserving original page and exact content. The first signed frozen-split run stopped at fixture source startup before the chooser; its bounded retry corrected only test navigation, no APK change. The actual root-mode built-in Shizuku process also started as UID 0 and passed the same original-signed native split test, with visible distinct source task #11 and target #13.

## 2. Floating icon launching fullscreen

The prior exact chooser dispatched the selected content normally, then attempted a bare mode/bounds transaction. Some tasks may remain fullscreen if the firmware ignores that operation or the app cannot resize. The updated exact window path can perform one coordinated transition of the already-launched task, without sending the VIEW a second time or moving another package. Genuine freeform geometry is checked. If Android refuses the window, an explicit notice distinguishes failure from success and the original source is restored when still safely identifiable and the exact failed target remains focused. No task move if user focus changed to another app.

Synthetic Android 16 non-launcher singleTask deep-link receivers (including an already-existing task and frozen target) and a non-resizable receiver are used in the runtime matrix. The exact original-signed native singleTask test retained existing freeform task #11, delivered the exact URI with query and fragment, verified actual target frame (152,336)–(928,2064) on a 1080×2400 display, and confirmed original source task #12 remained visible behind the popup. The same exact-signed root-mode and frozen-target tests passed native freeform; frozen target was confirmed enabled. Read-only file and exact shared-text popup regressions, same-package blocking, and Android14 normal link/cancel with unsupported split disabled all passed. The corrected exact original-signed non-resizable check [52832037998](https://github.com/tbzmike/edgeswitch/actions/runs/52832037998) waited for the actual target Activity record carrying the exact URL/query/fragment, then verified Android declined popup and original source task #11 was top-resumed, visible and chooser closed. The earlier check could see the original page behind the translucent chooser before dispatch; it was not sufficient evidence and is superseded by this stricter test. X itself and physical OEM devices are not available here. Android may decline resizing an individual app/activity, and the existing App Lock restrictions remain.

## 3. Missing accessibility applications or services

The old catalogue used only a PackageManager query and discarded every `exported=false` service. Android's system accessibility manager can recognize and bind such services. Actual original 1.0.101 emulator runs [52828239577](https://github.com/tbzmike/edgeswitch/actions/runs/52828239577) and [52829221433](https://github.com/tbzmike/edgeswitch/actions/runs/52829221433) independently observed a real `onServiceConnected` callback and system bound state for a non-exported synthetic service; the baseline UI navigation checks were incomplete, not falsely reported as successes.

The catalogue now merges current-user package declarations (including disabled apps) and Android AccessibilityManager's installed/enabled service lists. Permission, exact service declaration, package/signing identity and explicit individual authorization still apply. An otherwise unmatched Android authorization for an installed same-user package is read-only, never selectable or restorable. Services that lack the accessibility action and Android recognition or required bind permission are excluded from restoration. No grants for previously unauthorized services, no cross-profile discovery, no waking frozen apps and no overriding global/intentional disables or Android's restrictions.

Final candidate actual runtime on Android 14 and 16 passed initial real non-exported-service connection, visible independently selectable row, rejection of malformed declarations, disabled exported/non-exported catalogue rows, explicit consent, actual freeze/thaw, manual-disable and global-off safeguards. Android 14 retained authorization during freeze; Android 16 removed selected prior authorizations and they were restored after thaw, with unrelated/unselected state unchanged. Android still controls service-process reconnection: neither emulator immediately rebound the crashed service after thaw. The 1.0.101 documented limitation remains; if authorized but Waiting to connect, manually reconnect in Android Accessibility settings as desired, then Resume tracking. Freeze exclusions are appropriate for continuously critical services. The exact original-signed candidate also passed native Settings search and selectable row for the actual system-connected non-exported fixture in [corrected catalogue run 52830271075](https://github.com/tbzmike/edgeswitch/actions/runs/52830271075). Wispr Flow itself was not available for a physical device/package test.

## 4. Icon size in Full, Compact, Simple

The same selected preference is now applied directly to visible rows and every recycled binding, and the icon is measured against current panel width and adjacent controls. When space allows, all six original 1×–3× steps remain exact; very narrow custom panels fit artwork safely rather than clip it. Shortcut controls and icon cache identities are unchanged.

The actual native View, visible bounds and rendered drawable matrix were measured at a 420dpi, 1080×2400 emulator with minimum saved panel width. Android 14 and 16 final candidate results:

| Mode | 1× | 1.8× | 3× | Reopened 3× |
|--|--:|--:|--:|--:|
| Full | 89px | 160px | 267px | 267px |
| Compact | 89px | 160px | 267px | 267px |
| Simple | 131px | 236px | 393px | 393px |

All artwork and visible bounds matched the expected square exactly. The prior APK also measured correctly in this particular emulator geometry; the reported physical-phone symptom was not independently reproduced. The change explicitly removes reliance on new row construction and makes measurement responsive to narrow/custom layouts. The exact original-signed native Settings menu directly measured fixture artwork at Full 1× (89px) and 1.8× (160px), and its next screenshot showed other real app artwork at Full 3× (267px). That run’s final fixture-name assertion was blocked by an empty search field, not by incorrect size. The two strict same-payload all-mode tests measured every selected scale, actual drawable and reopen bounds successfully. The corrected exact-signed native Settings test [run 52832555392](https://github.com/tbzmike/edgeswitch/actions/runs/52832555392) selected 3× once, launched a real app through the panel, then switched Full → Compact → Simple using the actual mode controls. Calendar retained visible exact 267×267, 267×267 and 393×393px bounds respectively; all passed. A physical-device check is still important.

## Existing features and performance

The exact production build passed host checks for search/shortcut indexing, Screen AI, App Lock, freezer/radio rules, link/share/file routes, accessibility policy, and package assembly. Actual final runtime retained 1,000 launch records and 1,000 web history records in every panel mode, respecting configured 100 visible recents. Five warm measurements per mode (milliseconds; virtual hardware scheduling varies):

| Android | Full baseline→candidate | Compact | Simple |
|--|--:|--:|--:|
| 14 | 322→117 | 132→102 | 154→79 |
| 16 | 761→200 | 478→135 | 284→116 |

No observed material panel latency regression in these runs; not a physical hardware speed guarantee. The exact original-signed replacement from public 1.0.101 through Android PackageInstaller succeeded on Android 14 and 16, installed APK hash matched, and scheduled update check remained present.

### Final gate accounting

The original-signed verifier run 52829955708 confirmed both upgrade jobs, native web-referrer and implicit split, root-mode split, normal and frozen singleTask popup, root-mode popup, same-package rejection, exact read-only file and share popups, Android14 normal route/cancel, and all six same-payload accessibility/panel/icon jobs. Three earlier native test cases failed fixture navigation or source startup, not verified production functionality: frozen split, catalogue, and the keyboard-dependent icon-menu fixture. The corrected exact-signed runs 52831528049, 52830271075, and 52832555392 respectively passed. The stricter unsupported popup run 52832037998 independently confirmed actual target record and source return and supersedes the earlier insufficient sample. No production Java, manifest, resources, or APK bytes changed in these test-only corrections.

Real AOSP Android 14/16 emulators were used. Physical Redmi/PixelOS, HONOR, Samsung and other OEM firmware, the real Wispr Flow and X packages, absolute RAM/battery behavior and every third-party deep-link handler were not tested. Existing Android service rebind and protected-preview limitations remain. Existing updater replacement and scheduled job checks passed; live release metadata is checked after publication.

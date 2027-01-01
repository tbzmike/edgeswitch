# EdgeSwitch 1.0.97 verification (29 December 2026)

The released manager APK (package za.co.edgeswitch.sidebar, versionCode 211) has SHA-256 `d823da5246adf7ab9aebb07b6584e77329a1a7a9bee7cd2d4bbc095689c09ad0` and its original signing certificate. Production source is commit `ac97bdd553d6c809180e1b33adcdb4e82aa31ccb`; the release source adds only signature reproduction metadata, verification workflow, test-fixture refinements and this document. Instrumented fixtures used byte-verified production DEX/resources/manifest (and in the core retries all non-signature APK entries). No production change was made after the candidate was built.

## Runtime evidence

- [Signed candidate and legacy regression matrix](https://github.com/tbzmike/edgeswitch/actions/runs/52586159263): preparation and all 17 regression groups passed, including upgrades, embedded engine/freezer, Bluetooth, enrollment, floating panels, keyboard, update alerts, Tebza IR shortcuts, avatars and protected controls. The Android 16 panel group passed on retry.
- [Exact production feature stage](https://github.com/tbzmike/edgeswitch/actions/runs/52584115559): production build, both stress benchmarks, both enrollment, both trusted context fail-closed, both foreground detection, Android 14 integration/controls/backup passed. Scoped fixture retests below resolved the remaining test issues.
- [Core independent scopes](https://github.com/tbzmike/edgeswitch/actions/runs/52587234296) and [corrected scoped retests](https://github.com/tbzmike/edgeswitch/actions/runs/52588359888): whole app on Android 14/16 (native authentication, cancellation, reopening, leave/relock and screen-off); advanced activity selection, independent unprotected route, authentication, relock and shared-activity header protection on Android 11/14/16. Tests use a purpose-built fixture, not WhatsApp itself.
- [Android 11 targeted whole-app test](https://github.com/tbzmike/edgeswitch/actions/runs/52590989510): successful first external whole-app native authentication, exact grant and screen-off revocation. Prior [full-cycle attempts](https://github.com/tbzmike/edgeswitch/actions/runs/52589083340) showed cancellation going Home and a single new challenge on genuine re-entry; test instrumentation stalled on the second secure prompt. Full combined cancellation/re-entry authentication cycle was not independently completed on Android 11.
- [Android 16 exact integration retest](https://github.com/tbzmike/edgeswitch/actions/runs/52587049112): real whole-app native cancellation/success, advanced unprotected route, exact shortcut preflight, local notification masking without deletion, protected miniature safely routed fullscreen. Android 14 passed in the feature stage.
- [Android 16 controls and authenticated backup retests](https://github.com/tbzmike/edgeswitch/actions/runs/52587391011): native authentication/cancellation, suspension, screen-off, history, QS and widget; device-authenticated SAF export and validated merge, retaining existing rules. Android 14 passed the feature stage.

## Performance

On AOSP-style Android emulators with 1,000 launch and 1,000 web history entries retained and 100 visible entries, median panel open timings (milliseconds) compared with signed EdgeSwitch 1.0.96:

| API | Full | Compact | Simple |
|---|---:|---:|---:|
| Android 14 | 256 → 218 | 302 → 167 | 293 → 130 |
| Android 16 | 944 → 402 | 507 → 291 | 282 → 126 |

Both stress tests passed. These are emulator measurements, not claims about physical-device RAM or battery consumption. App Lock is optional; inactive observers stop event delivery and detection is event-driven. Hardware biometric authentication, HyperOS, MagicOS, One UI, device-specific system/private screens, physical trusted-network/location positive cases, and real-world RAM/battery measurements remain unverified.

## Important boundaries

See [App Lock acceptance and compatibility](app-lock-acceptance.md). Screen rules require an unambiguous user-selected visible header on a confirmed Activity and local fingerprinting, not a promise that arbitrary WhatsApp chats are lockable. EdgeSwitch controls its own previews and notification surfaces, not Android's OS Recents or shade; protected apps use fullscreen where floating/split presentation cannot be independently secured. External launches can briefly render while Android reports window events. Native device credentials/biometrics are handled by Android; EdgeSwitch never stores them. Custom separate PIN/pattern/password, fake crash impersonation, covert intruder photography, guaranteed uninstall/force-stop prevention and every proprietary ROM behavior are not implemented or verified. No private messages or screen content are transmitted by App Lock. Standard/advanced rules remain off until explicitly enabled and authorized.

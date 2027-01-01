# EdgeSwitch App Lock: acceptance and compatibility

Functional reference: [FingerSecurity guide (Rick Clephas)](https://android.gadgethacks.com/how-to/secure-any-android-app-with-your-fingerprint-0170292/). This release uses original EdgeSwitch code and native Android authentication, not FingerSecurity's implementation. The old reference's Android device-administrator behavior does not establish that equivalent restrictions are available on modern Android.

## Security boundaries

- Whole-app and independently identifiable activity rules are separate. A class name does not identify every screen within a single-activity app. Screen-level rules must use an explicitly selected, exact and local identity and distinguish ambiguous or unavailable identity. A WhatsApp conversation cannot be presumed protected solely because its parent Activity was found. Native in-app chat lock, where available, provides stronger protection.
- Native Android authentication never reveals a biometric template, PIN, pattern or password to EdgeSwitch. An unavailable authenticator, insecure device lock or cancelled prompt must never be interpreted as success.
- This is an additional, best-effort app-level access control layer, not a separate encrypted profile or replacement for Android's device lock. Android may delay foreground/accessibility callbacks; OS-provided Recents images, notification shade and third-party rendering are not owned by EdgeSwitch. Never claim a protected screen cannot briefly appear on external launch unless the actual path is verified to preflight before launch.
- Activity/screen rules must not impair emergency calling, current launcher, input method, Android authentication, permissions, settings or legitimate permission revocation/force-stop/uninstall. A normal app cannot promise persistence after force-stop, removal, revocation or safe mode. Report elevated-provider capabilities only when independently verified; never use root to bypass Android's security boundaries.
- No hidden camera access, background photography, copying message text, screen dumps, or network transmission for App Lock. User-selected local identifiers and local security events must be bounded, private and deletable. Portable backups explicitly exclude credentials, active grants and private screen fingerprints.
- Trusted-device/location exemptions are optional and weaker than authenticating every entry. Unknown or stale signals, missing permissions, disconnected devices and ambiguous identities must not grant access.

## Release acceptance checklist

Test the exact signed production candidate through actual Android entry points, and annotate the status with evidence; an untested capability is not verified. Where a specific proprietary ROM or biometric sensor is unavailable, say so.

| Requirement | Acceptance evidence |
|---|---|
| New apps to Auto Freeze | Off by default; genuine installation adds eligible app; updates, preexisting apps, essential apps not added; no immediate freeze; existing exceptions remain. |
| App Lock standard | Native secure-device prompt from launcher and EdgeSwitch; cancel leaves content inaccessible through gate; exact unlock and relock on leave/screen-off. |
| Activity Browser | Search readable and full component names; choose multiple installed activities; unselected activities from same package open independently; class identity not guessed. |
| Shared-activity screen selection | Explicit user selection; matching exact local identifier; sibling screen not locked; ambiguous/unsupported screens diagnosed; no private content persisted. |
| Native authentication | PIN/pattern/password as device supports, face/fingerprint where enrolled and exposed by Android, no app-stored credentials; test success, failure/cancel, no enrollment, screen off, recurrent sessions. |
| Rule management | Native authentication for changes, trusted exemption not applicable; no removal through ordinary unauthenticated control. |
| Automatic lock new apps | Separate off-default option, future genuine installations only, independently of Auto Freeze. |
| Relocking, suspension | Bounded rule-specific session; screen-off and leave behavior; disable clears monitoring; owner-authorized temporary suspension expires. |
| Preview and launch | Protected content hidden from EdgeSwitch's own miniatures and previews; exact shortcut/feature preflight safe where supported; no regressions in other launches, frozen, float, split, deep link. |
| Notification privacy | Optional local redaction in EdgeSwitch only, no deleting notification archive, clear limits for Android's system shade. |
| Trusted context | Explicit opt-in, actual current connection/fresh accurate location, fail locked for stale/unknown/lost identity; no idle polling. |
| Widget/tile and history | Authenticated controls; no sensitive text in local bounded history; no unsafe toggle bypass. |
| Backup/restore | User-selected document, device-authenticated export and merge, validate actual packages/classes, skip invalid and essential; keep master/mode unchanged. |
| Diagnostics/fallback | Only actual supported detection backends, no root or Shizuku escalation beyond already granted access, no false exact-match claims. |
| Performance | Exact 1.0.96 baseline vs candidate on Android 14/16, 1000 launch + 1000 web histories, all modes; no material regression and retained histories; nothing runs continuously when App Lock disabled. |
| Release | Original signing cert, version increment, signed upgrade, matching APK/source and public updater metadata latest. |

The physical tests for OEM-specific implementations (HyperOS, MagicOS, One UI) and actual hardware biometrics must be recorded separately from the AOSP-style emulators.

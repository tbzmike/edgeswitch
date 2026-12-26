# Screen AI foundation (optional)

This is an original EdgeSwitch integration inspired by the compact action/preview and library concepts described in [Arc for Android](https://www.appsrethink.com/arc/docs/). It is not Arc's UI or code, and it does not reuse Arc services or assets.

**Settings → Search → Screen AI** enables the separate local tools. Default is off. The existing **AI** semantic phone-search toggle, index refresh, app-launch accessibility rules and freeze engine are unchanged. In the normal running sidebar (Full, Compact or Simple), a separate **Screen AI** action appears only after opt-in. Search-only launcher windows do not start capture or prolong the transient search service.

## On-device tools

- A compact native-themed text preview supports manual text entry, Android selected plain text and Share text.
- Read aloud uses a matching installed Android **offline** TTS voice only; Stop, finish, error, leaving the preview, or closing it shuts down the engine. It never enables a network voice or silently installs voice data.
- Smart Extract validates web addresses, email, formatted phone numbers, calendar dates and explicitly labelled tasks. Copying is a separate tap; nothing is automatically opened, sent, dialed or added to a calendar.
- Save and Read later require explicit confirmation. Source and timestamp are optional and off by default. The library is searchable, markable, and individually deletable; it is stored in app-private no-backup storage, bounded to 150 entries and less than 1.7 MB. Clearing the library affects no other EdgeSwitch data.

## Optional foreground capture on Android 14+

1. Enable Screen AI tools.
2. Explicitly enable **Read permitted foreground screens**, read the disclosure, and agree to the platform protection check.
3. Enable **EdgeSwitch Screen AI (optional)** separately in Android Accessibility.
4. Select allowed apps individually. All apps start denied. System, identified credential, wallet, banking, authenticator and keyboard apps are excluded; an allowlist is still necessary because package/label classification cannot identify every sensitive screen.
5. Open that permitted app, then tap **Screen AI** in the normal sidebar. The sidebar is dismissed before capture. Only the current focused, active application window is considered.

Android does not expose a reliable ordinary-app FLAG_SECURE query. On Android 14+ the official [AccessibilityService.takeScreenshotOfWindow](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#takeScreenshotOfWindow(int,java.util.concurrent.Executor,android.accessibilityservice.AccessibilityService.TakeScreenshotCallback)) API enforces secure-window denial. After explicit consent *and* a tap, the service asks Android for that protection check. The returned hardware buffer is immediately closed without inspecting, converting, storing or transferring pixels. If that check fails, no text traversal is attempted. The app revalidates the same focused window/package/bounds before and after a short bounded accessibility traversal; it refuses visible password/credential fields, focused input fields, unavailable nodes and detected verification codes. Android can withhold nodes or change a screen in the same window, so capture is intentionally conservative; it cannot guarantee that arbitrary apps expose all text or that every private field is identifiable. Review/edit the preview before use.

Android 11–13 retain manual, selected and shared text tools rather than claiming a protected-window check not available on those versions.

## Resource, privacy and cloud boundaries

- The new Accessibility service and text-share alias are manifest-disabled until separately enabled by the user. The existing app-launch Accessibility service remains restricted (canRetrieveWindowContent=false).
- No accessibility events are requested or examined by Screen AI. There is no automatic recording, listening, clipboard reading, polling, analytics, background network work, model or indexing. Android holds a small bound Accessibility service only while the user authorizes capture. One-shot capture has a four-second cancellation/timeout, a bounded node walk, and shuts down its worker. Preview is FLAG_SECURE and transient. Any screenshot buffer returned after stop is still immediately closed.
- A native, separately opted-in private invitation-only Cloud AI text pilot uses Groq via the EdgeSwitch Supabase function (see [the backend source](../screen-ai-groq/README.md)). It includes exact reviewed text/instructions preview, consent per request, bounded in-memory chat history, reusable private templates and local flashcard review. Gateway JWT verification remains enabled; the app sends only the public project key in `apikey` and a private short-lived invitation session in `X-EdgeSwitch-Session` on authorized data requests. No Groq provider key or privileged database credential is in the Android app. The pilot uses Groq inference Zero Data Retention and does not intentionally log or persist selected cloud input/output; explicitly saved local text remains on the device. Inspection of synthetic session/assist infrastructure logs found no selected content, invitations or private session credentials. Infrastructure still logs operational metadata such as IP, approximate location, user agent, route, status/timing and public key prefix/hash; do not interpret content retention controls as anonymity or an absence of logs. Live synthetic summary and invalid invite/no session/tampered session/duplicate request smoke tests passed. Other textual modes are contract-tested with synthetic mocks; provider quality, especially translation, is not guaranteed. Shared free-plan allowance and private invitations limit access; no unrestricted public access or paid plan. The previous Cloudflare worker remains an inactive source prototype and is not a fallback. Visual processing/audio transcription and automatic insertion remain disabled; explicit copying only. The local offline tools continue without a server.

Official references: [Android Accessibility Service](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService), [AccessibilityNodeInfo](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo), [TextToSpeech](https://developer.android.com/reference/android/speech/tts/TextToSpeech), [Voice](https://developer.android.com/reference/android/speech/tts/Voice).

## Verification
Run bash tests/screen-ai-host.sh to verify privacy policies, validated extraction, disabled components, restricted original accessibility service, secure-gate ordering and lifecycle wiring.

On a dedicated synthetic Android emulator only, build candidate and test fixtures with matching test signatures, then run bash tests/screen-ai-device.sh. It verifies actual panel-tap foreground capture, secure/password/unlisted screens, manual selected text, local library, stop/opt-out and preserved semantic AI. Emulator voice availability varies; Stop is verified, not physical audible quality. Do not enable or modify real users' accessibility settings from a test.

Cloud verification: run `bash tests/screen-ai-cloud-host.sh`, then build the synthetic fixtures with `TEST_SCREEN_AI=1 TEST_SCREEN_AI_CLOUD=1 bash tests/build-test-apks.sh` and run `bash tests/screen-ai-cloud/run-device.sh` in a clean dedicated emulator. The configured release test checks the canonical public connection configuration without calling it. Tests use in-process synthetic payloads and explicit blank/invalid configuration fixtures; they never call the live provider. For release verification use the exact pinned app/test artifact digests.

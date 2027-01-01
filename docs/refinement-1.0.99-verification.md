# EdgeSwitch 1.0.99 verification and limitations

Version 1.0.99, code 213, package `za.co.edgeswitch.sidebar`. The unpublished
1.0.98 candidate was withheld after Android14 reproduced a foreground-service
timeout during rapid Stop/restart of an update transfer. 1.0.99 includes its
audited refinements and replaces the transfer lifecycle with shared verification
and a constrained, optional OS-scheduled automatic downloader. The owner receives
the build before any stable public release is promoted.

## Exact production build identity

- Public stable baseline: 1.0.97, tag commit `f4d7c3795a888df7b08c4e501d5749e73a13c3ea`.
- Production source commit: `305cc2fe0e48b60f8a9eef353e2f5a92b3cef5d8`.
- Production unsigned SHA-256: `9199af6ceb7e0c1637017e285cf833b093817b803032e5b499a2531d5f0c0473`.
- Signed APK (89,106,610 bytes), SHA-256: `ac94e2dfcf95acf9df8f00e70629597e06639ce92e4a948fd0e1577006a6274a`.
- Original signer certificate SHA-256: `1daca23323cd7a83a58d17fba36f0ce47beb0f957ba47d0c0d7a13b15076a227`.
- Embedded signed compatibility companion unchanged, SHA-256: `040b9fcf484b57f2c4b6406a3302391b40f5ca607f4f48d47a7932086c7b61b7`.
- CI built with pinned toolchain, compile SDK37/target SDK36; verified original
  APK v3 signature, 16 KiB alignment, exact package/code/version and companion.
  Local signing reconstructed the digest-verified production unsigned bytes;
  public signature-block extraction verified insertion-only equivalence.
  [Production CI](https://github.com/tbzmike/edgeswitch/actions/runs/52768589362);
  [original-signed package upgrade](https://github.com/tbzmike/edgeswitch/actions/runs/52770070851).
- This archive includes later verification-only scripts/documentation; no
  production source change occurred after the exact build commit. No private
  signing key, password, ephemeral fixture key or test CA credential is included.

## Search, history and responsive panel

100,000 randomized literal/typo/Unicode/reordered-word rank comparisons exactly
matched the previous rank algorithm. Candidate reused normalization and avoided
unnecessary failed-shortcut lookup; 90,000 rank operations in CI median
13.72 ms → 10.33 ms. Host tests verified actual publisher contracts, no private
or foreign launch, exact route revalidation, and Settings-scoped app-feature
inclusion. [Production CI](https://github.com/tbzmike/edgeswitch/actions/runs/52768589362).

Real Android14/16 search tests each refreshed and opened an exact publisher
preference (not its parent application), app-specific notification bubbles, and
app-specific Digital Wellbeing usage page. Independent fresh-panel tests passed
all six. Initial harness that reopened several transparent search activities in
sequence lost access to the third panel through UiAutomator; independent real
launches established each exact route. No generic hidden-activity fallback.
[Search route CI](https://github.com/tbzmike/edgeswitch/actions/runs/52770516667).

Actual Android emulator panel stress retained **1,000 launch history and 1,000
web history records** with display limited to 100 in Full, Compact and Simple.
Median open time (baseline → candidate, milliseconds):

| Emulator | Full | Compact | Simple |
| --- | ---: | ---: | ---: |
| Android14 | 470 → 261 | 338 → 294 | 441 → 166 |
| Android16 | 1090 → 455 | 747 → 405 | 576 → 135 |

These are observed emulator medians, baseline first, susceptible to warm-up,
CI load and timing variance. They are not a promised causal physical-device
speedup or a measurement of all gestures. [Panel jobs](https://github.com/tbzmike/edgeswitch/actions/runs/52768589362).

## Screen AI and Freezer

- Android14/16 actual UI tests: explicit Accessibility permission setup,
  automatically read the foreground WebView article without manual typing,
  contextual actions, protected/secure/password/unlisted windows excluded,
  one-shot worker cleanup, deliberate opt-out disables the service, no
  background capture on screen-off, existing app-launch Accessibility and
  semantic AI button preserved. No claim of every third-party app's screen
  readability or cloud service availability.
- Auto Freeze diagnostic UI opened via actual Settings search and displayed
  read-only provider/access/safety/decision snapshot on Android14 and 16.
  Initial test navigation tapped behind the on-screen keyboard; corrected
  test used real IME Search, asserted actual destination before scrolling.
  [Diagnostic CI](https://github.com/tbzmike/edgeswitch/actions/runs/52771588382).
- Actual new-app enrollment and App Lock integration passed Android14/16 in
  the 1.0.99 runtime. Embedded own Shizuku engine started as ADB shell, with no
  separate manager or companion, in combined freezer/BT jobs. Initial full
  freezer/BT matrix lacked its test-only file handler APK, so it stopped
  after engine startup before those actual final operations. Previous
  1.0.98 exact signed freezer and Bluetooth regression jobs passed both APIs;
  production freezer/BT source did not change from 1.0.98 to 1.0.99.
  Corrected 1.0.99 full fixture run [52773785919](https://github.com/tbzmike/edgeswitch/actions/runs/52773785919)
  was underway at archive preparation. Do not treat that pending run as a
  pass, or simulated car pairing as physical Bluetooth verification.

## App Lock regression

Standard full-app native credential and individually addressed activity tests
passed Android11/14/16. Shared-screen header tests passed Android11/14;
Android16 native prompt initially timed out but an independent exact-payload
repetition passed. Integration with protected previews passed Android14/16;
control UI passed Android16. Android14 controls native cancellation timed out
in both baseline 1.0.97 and candidate, so that specific fluctuation is not a new
verified behavior. Core App Lock production code was not changed by these
refinements. [Scoped 1.0.99 tests](https://github.com/tbzmike/edgeswitch/actions/runs/52771699560),
[baseline differential](https://github.com/tbzmike/edgeswitch/actions/runs/52767021592),
[combined tests](https://github.com/tbzmike/edgeswitch/actions/runs/52768589362).
Physical enrolled biometrics, WhatsApp chat-level accuracy and positive trusted
contexts remain device-dependent and have not been claimed verified.

## Automatic update and manual transfer gates

Default automatic download is enabled only when automatic update notifications
are enabled and Android grants notification access. One persisted JobScheduler
job waits for validated unmetered network, sufficient battery and storage.
Manual Download/Resume is user initiated. Both paths use identical trusted
HTTPS/redirect, byte-range, SHA-256, package/version and signer checks.
Only a verified APK enters the private ready cache; native installation always
requires the user to confirm. No browser is required for either path.
The update worker is not resident while idle.

- **Real network**: on both Android14 and Android16 a disposable 1.0.78
  manifest fixture using the exact transfer source automatically downloaded a
  genuine official 88,508,045-byte EdgeSwitch 1.0.79 APK over HTTPS, matched
  the published SHA-256 and correctly rejected the mismatched disposable app
  signer. No installation. This genuinely tested auto scheduling/network
  transfer and signature refusal, not the unpublished candidate URL.
  [Real network CI](https://github.com/tbzmike/edgeswitch/actions/runs/52769386613).
- **Positive same-signer**: on both Android14 and Android16 the actual
  constrained automatic job verified a complete private partial (the final
  downloaded bytes were seeded to model an interrupted completed transfer),
  produced the byte-exact ready cache with disposable same-signer test pin,
  and did not install by itself. The user-confirmed native Android UI then
  performed the exact candidate-payload upgrade to code213 with app data
  preserved. [Positive verification/installer CI](https://github.com/tbzmike/edgeswitch/actions/runs/52770156503).
  Original-signed production package upgrades from 1.0.97 independently
  passed Android14 and 16, preserving the original certificate and scheduling
  the persisted updater after replacement.
- Fully positive synthetic end-to-end TLS proxy was investigated in a
  disposable emulator only. Android NetworkMonitor's validation probes were
  blocked by the isolated proxy, making the constrained job ineligible; later
  proxy fixture retries still did not reach asset transfer. No production
  network trust or constraints were weakened, and this is **not** a claimed
  full positive synthetic network chain. The direct genuine official network
  and positive ready-cache/native-install tests above are separate evidence.
- **Manual transfer stress**: Android16 actual Pause/Resume/Stop, completed
  Stop → immediate new transfer, stale previous Stop action, SHA-damaged APK
  deletion and byte-exact public APK downgrade refusal all passed.
  Android14 repeated exact tests passed in both ordinary and emulator-shaped
  network runs. Some earlier Android14 timing tests saw APK reach version
  refusal before observing the requested pause; no prior fatal FGS timeout was
  seen in these 1.0.99 runs. [Android14 stress](https://github.com/tbzmike/edgeswitch/actions/runs/52772237467),
  [independent updater](https://github.com/tbzmike/edgeswitch/actions/runs/52771264706).
- Android14/16 actual periodic metadata job survived real reboot, deduped
  alerts, respected runtime notification denial and opt-out, routed notification
  directly to the in-app updater, did not notify offline. Android16 verified
  the real persisted unmetered auto-download queue, offline handling, Stop
  suppression for the same release, later release eligibility, explicit opt-out
  and no auto install.
- Android14 synthetic auto-offline assertion after emulator reboot initially
  failed because the disposable emulator had actually lost notification
  permission (`permission=-1`, NotificationManager disabled), making
  the automatic transfer intentionally ineligible. Identical direct native
  persisted scheduler request returned SUCCESS and pending job. This is not
  a scheduler constraint failure; no invisible background download occurred.
  Positive Android14 offline auto queue after re-grant was not separately
  rerun; test harness now explicitly restores the fixture permission before
  that positive case. [Diagnostic evidence](https://github.com/tbzmike/edgeswitch/actions/runs/52773280657).

The latest release detection against the actual 1.0.99 public release cannot
be verified until that exact release is published. Android doze, low storage,
declined notification permission, explicit force-stop and OEM power controls
may defer scheduling. No APK installs automatically. Physical Redmi, Honor,
HyperOS, MagicOS, Samsung One UI, Bluetooth car, and device biometrics remain
to be evaluated by the owner; emulator tests do not substitute for them.

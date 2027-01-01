#!/usr/bin/env bash
set -Eeuo pipefail
a(){ timeout 200 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
mkdir -p diagnostics
trap 'a shell logcat -d > diagnostics/saved-enable.log; for shot in edgeswitch-before-cards edgeswitch-floating-cards edgeswitch-controls-0 edgeswitch-controls-1 edgeswitch-controls-2 edgeswitch-scroll-failure edgeswitch-swipe-failure; do a pull "/sdcard/$shot.png" "diagnostics/$shot.png" || true; done' ERR
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
[[ "$(a shell id -u | tr -d '\r')" == 2000 ]]
if [[ ${TEST_EMBEDDED_ENGINE:-0} == 1 ]]; then
    for apk in emulator-fixture emulator-saved-enable; do
        a install --no-incremental -r "build/$apk.apk"
    done
    engine_smoke_flags=(--own-only)
    if [[ ${TEST_ROOT_ENGINE:-0} == 1 ]]; then engine_smoke_flags+=(--root-own-only); fi
    if [[ ${TEST_RELEASE_ENGINE:-0} == 1 ]]; then engine_smoke_flags+=(--release); fi
    python3 embedded-engine/smoke.py build/emulator-app.apk unused unused "${engine_smoke_flags[@]}"
else
    for apk in emulator-app emulator-fixture emulator-saved-enable shizuku-next; do
        a install --no-incremental -r "build/$apk.apk"
    done
    a shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
    a shell 'p=$(pm path moe.shizuku.privileged.api | head -1); p=${p#package:}; "$(dirname "$p")"/lib/*/libshizuku.so' > diagnostics/shizuku-start.txt
fi
a shell pm disable-user --user 0 za.co.edgeswitch.testfixture
instrument_args=()
if [[ ${TEST_EMBEDDED_ENGINE:-0} == 1 ]]; then instrument_args+=(-e embeddedEngineTest true); fi
if [[ ${TEST_ROOT_ENGINE:-0} == 1 ]]; then instrument_args+=(-e rootEngineTest true); fi
if [[ ${TEST_FLOATING_CARDS:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e floatingCardsTest true)
fi
if [[ ${TEST_CARD_RUNNING:-0} == 1 ]]; then instrument_args+=(-e cardRunningTest true); fi
if [[ ${TEST_THREE_PANEL_MODES:-0} == 1 ]]; then instrument_args+=(-e threePanelModesTest true); fi
if [[ ${TEST_PUBLISHER_SHORTCUT:-0} == 1 ]]; then instrument_args+=(-e publisherShortcutTest true); fi
if [[ ${TEST_SWIPE_UP:-0} == 1 ]]; then instrument_args+=(-e swipeUpTest true); fi
if [[ ${TEST_PINNED_FOLDERS:-0} == 1 ]]; then instrument_args+=(-e pinnedFoldersTest true); fi
if [[ ${TEST_HANDLE_SWIPE:-0} == 1 ]]; then instrument_args+=(-e handleSwipeTest true); fi
if [[ ${TEST_BARCODE_SCANNER:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e barcodeScannerTest true)
fi
if [[ ${TEST_RULE_CONFLICTS:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e ruleConflictsTest true)
fi
if [[ ${TEST_FREEZE_PAUSE:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e freezePauseTest true)
fi

if [[ ${TEST_FREEZER_MANY_APPS:-0} == 1 ]]; then
    [[ $(find build/freezer-fixtures -name '*.apk' | wc -l) == 132 ]]
    # Test APKs contain no code and no data. They are installed only on a disposable emulator.
    for apk in build/freezer-fixtures/*.apk; do a install --no-incremental -r "$apk"; done
    instrument_args+=(-e freezerManyAppsTest true)
fi
if [[ ${TEST_AUTO_ENROLL:-0} == 1 ]]; then
    for name in live home after offline; do
        a push "build/auto-enroll-fixtures/$name.apk" "/data/local/tmp/edgeswitch-enroll-$name.apk"
    done
    instrument_args+=(-e autoEnrollTest true)
fi
if [[ ${TEST_ACCESSIBILITY_KEEPALIVE:-0} == 1 ]]; then
    if [[ ${TEST_ACCESSIBILITY_DEMAND:-0} == 1 ]]; then instrument_args+=(-e accessibilityDemandTest true); fi
    if [[ ${TEST_COLD_DEMAND:-0} == 1 ]]; then instrument_args+=(-e coldDemandTest true); fi
    if [[ ${TEST_LEGACY_WARM:-0} == 1 ]]; then instrument_args+=(-e legacyWarmDemand true); fi
    if [[ ${TEST_ACCESSIBILITY_TOOLBOX:-0} == 1 ]]; then
      a install --no-incremental -r build/toolbox-test-exact.apk
      a install --no-incremental -r build/toolbox-smart-fixture.apk
      instrument_args+=(-e accessibilityToolboxTest true)
      if [[ -n ${TEST_TOOLBOX_PHASE:-} ]];then instrument_args+=(-e accessibilityToolboxPhase "$TEST_TOOLBOX_PHASE");fi
    fi
    if [[ ${TEST_ACCESSIBILITY_AUTO_FREEZE:-0} == 1 ]]; then instrument_args+=(-e accessibilityAutoFreezeTest true); fi
    if [[ ${TEST_ACCESSIBILITY_MANUAL_UI:-0} == 1 ]]; then instrument_args+=(-e accessibilityManualUiTest true); fi
    if [[ ${TEST_ACCESSIBILITY_STAGED_LOSS:-0} == 1 ]]; then instrument_args+=(-e accessibilityStagedLossTest true); fi
    if [[ ${TEST_ACCESSIBILITY_RESTART:-0} == 1 ]]; then instrument_args+=(-e accessibilityRestartTest true); fi
    if [[ ${TEST_ACCESSIBILITY_RESTART_REVOKED:-0} == 1 ]]; then instrument_args+=(-e accessibilityRestartRevokedTest true); fi
    for f in emulator-a11y-fixture emulator-a11y-keeper; do a install --no-incremental -r "build/$f.apk"; done
    # Synthetic app-only setup on disposable AOSP emulator. Owner authorization is
    # represented by the exact Android settings and restricted-appop allowance.
    # Synthetic test setup only: this app-op did not exist before Android 13.
    if [[ "$(a shell getprop ro.build.version.sdk | tr -d '\r')" -ge 33 ]]; then
      a shell appops set za.co.edgeswitch.a11yfixture ACCESS_RESTRICTED_SETTINGS allow
      a shell appops set za.co.edgeswitch.a11ykeeper ACCESS_RESTRICTED_SETTINGS allow
    fi
    # Package-added processing and service binding are asynchronous. Give the
    # disposable fixtures time to be indexed; require real callbacks and the
    # exact initial authorizations before launching instrumentation. This setup
    # models synthetic user consent only, never modifies a real device.
    sleep 2
    initial='za.co.edgeswitch.a11ykeeper/za.co.edgeswitch.a11yfixture.First:za.co.edgeswitch.a11yfixture/.First:za.co.edgeswitch.a11yfixture/.Second:za.co.edgeswitch.a11yfixture/.Unselected'
    if [[ ${TEST_ACCESSIBILITY_RULE:-0} == 1 ]]; then
      # The fixture will authorize the EdgeSwitch foreground service after
      # instrumentation starts, before Keep Alive records any consent.
      if [[ "$(a shell getprop ro.build.version.sdk | tr -d '\r')" -ge 33 ]]; then
        a shell appops set za.co.edgeswitch.sidebar ACCESS_RESTRICTED_SETTINGS allow
      fi
      instrument_args+=(-e accessibilityRuleTest true)
    fi
    ready=false
    for setupAttempt in 1 2;do
      a shell settings put secure enabled_accessibility_services "$initial"
      a shell settings put secure accessibility_enabled 1
      for attempt in {1..30};do
        a shell logcat -d -s EdgeKeepAliveFixture:I >diagnostics/a11y-initial-callbacks.txt
        raw=$(a shell settings get secure enabled_accessibility_services | tr -d '\r')
        if [[ "$raw" == *za.co.edgeswitch.a11yfixture/.First* || "$raw" == *za.co.edgeswitch.a11yfixture/za.co.edgeswitch.a11yfixture.First* ]] &&
           [[ "$raw" == *za.co.edgeswitch.a11yfixture/.Second* || "$raw" == *za.co.edgeswitch.a11yfixture/za.co.edgeswitch.a11yfixture.Second* ]] &&
           [[ "$raw" == *za.co.edgeswitch.a11yfixture/.Unselected* || "$raw" == *za.co.edgeswitch.a11yfixture/za.co.edgeswitch.a11yfixture.Unselected* ]] &&
           [[ "$raw" == *za.co.edgeswitch.a11ykeeper/za.co.edgeswitch.a11yfixture.First* ]] &&
           grep -Fq 'Bound za.co.edgeswitch.a11yfixture/za.co.edgeswitch.a11yfixture.First' diagnostics/a11y-initial-callbacks.txt &&
           grep -Fq 'Bound za.co.edgeswitch.a11yfixture/za.co.edgeswitch.a11yfixture.Second' diagnostics/a11y-initial-callbacks.txt;then ready=true;break;fi
        sleep .5
      done
      if [[ "$ready" == true ]];then break;fi
    done
    [[ "$ready" == true ]]
    a shell dumpsys accessibility > diagnostics/a11y-before-instrument.txt
    instrument_args+=(-e accessibilityKeepAliveTest true)
    if [[ ${TEST_ACCESSIBILITY_REBIND_DIAGNOSTIC:-0} == 1 ]]; then instrument_args+=(-e accessibilityRebindDiagnostic true);fi
fi
if [[ ${TEST_SYSTEM_AUTO_FREEZE:-0} == 1 ]]; then
    instrument_args+=(-e systemAutoFreezeTest true)
fi
if [[ ${TEST_FREEZE_RELIABILITY:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e freezeReliabilityTest true)
fi
if [[ ${TEST_SMART_FEATURES:-0} == 1 ]]; then instrument_args+=(-e smartFeaturesTest true); fi
if [[ ${TEST_BATTERY_OPTIMIZATION:-0} == 1 ]]; then instrument_args+=(-e batteryOptimizationTest true); fi
if [[ ${TEST_KEEP_DATA_SLEEP:-0} == 1 ]]; then
    a shell pm grant za.co.edgeswitch.sidebar android.permission.BLUETOOTH_CONNECT
    instrument_args+=(-e keepDataSleepTest true)
fi
if [[ ${TEST_SLEEP_RADIOS:-0} == 1 ]]; then
    a shell pm grant za.co.edgeswitch.sidebar android.permission.BLUETOOTH_CONNECT
    instrument_args+=(-e sleepRadiosTest true)
fi

if [[ ${TEST_FROZEN_SEARCH_BROWSER:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    a shell pm disable-user --user 0 com.android.chrome
    a shell pm disable-user --user 0 za.co.edgeswitch.filehandler
    instrument_args=(-e browserTest true)
fi
if [[ ${TEST_QUICK_FREEZER_LOCK:-0} == 1 ]]; then
    instrument_args+=(-e quickFreezerLockTest true)
fi
if [[ ${TEST_PASSIVE_RULE_BUDGET:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    a push build/emulator-file-handler.apk /data/local/tmp/edgeswitch-passive-helper.apk
    instrument_args+=(-e passiveRuleBudgetTest true)
fi
if [[ ${TEST_ENABLE_RULES:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e rulesTest true)
fi
if [[ ${TEST_BLUETOOTH_RULES:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e bluetoothTest true)
fi
if [[ ${TEST_BLUETOOTH_MANY_APPS:-0} == 1 ]]; then
    for n in {1..11}; do a install --no-incremental -r "build/bluetooth-fixture-$n.apk"; done
    instrument_args+=(-e bluetoothManyApps true)
fi
if [[ ${TEST_APP_SHORTCUTS:-0} == 1 ]]; then instrument_args+=(-e appShortcutsTest true); fi
if [[ ${TEST_RULE_DIAGNOSTICS:-0} == 1 ]]; then instrument_args+=(-e ruleDiagnosticsTest true); fi
if [[ ${TEST_USE_ONCE:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e useOnceTest true)
fi
if [[ ${TEST_AUTO_SITE:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e autoSiteTest true)
fi
if [[ ${TEST_HANDOFF_RULES:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    a install --no-incremental -r build/emulator-handoff-helper.apk
    instrument_args+=(-e handoffRulesTest true)
fi
if [[ ${TEST_DEFAULT_BROWSER_HANDOFF:-0} == 1 ]]; then
    a install --no-incremental -r build/emulator-file-handler.apk
    instrument_args+=(-e defaultBrowserHandoff true)
fi
timeout 720 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w -r "${instrument_args[@]}" za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/saved-enable.txt
if [[ ${TEST_ROOT_ENGINE:-0} == 1 ]]; then
  grep -F 'PASS: root engine enabled and opened the exact disabled app on first use and on the next tap.' diagnostics/saved-enable.txt
else
  grep -F 'PASS: non-root Shizuku enabled and opened the exact disabled app on first use and on the next tap.' diagnostics/saved-enable.txt
fi
if [[ ${TEST_AUTO_ENROLL:-0} == 1 ]]; then
    grep -F 'PASS: Auto Freeze new app opt-in, real installs, home exclusion, ordinary scheduled freeze and upgrade/deselection verified.' diagnostics/saved-enable.txt
    a shell am force-stop za.co.edgeswitch.sidebar
    a shell pm install /data/local/tmp/edgeswitch-enroll-offline.apk
    a shell am instrument -w -r -e autoEnrollCatchup true za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/auto-enroll-catchup.txt
    grep -F 'PASS: process-restart catch-up retained prior choices, enrolled a missed install and left it enabled.' diagnostics/auto-enroll-catchup.txt
    if [[ ${TEST_INDEPENDENT_ENROLL:-0} == 1 ]]; then
        for name in lockonly both freezeronly neither; do
            a push "build/auto-enroll-fixtures/$name.apk" "/data/local/tmp/edgeswitch-enroll-$name.apk"
        done
        a shell am instrument -w -r -e independentEnrollTest true za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/auto-enroll-independent.txt
        grep -F 'PASS: independent auto-lock and auto-freezer switches observed real new installations with neither, either or both features enabled.' diagnostics/auto-enroll-independent.txt
    fi
fi
if [[ ${TEST_SYSTEM_AUTO_FREEZE:-0} == 1 ]]; then
    grep -F 'PASS: actual one-minute system Auto Freeze alarm, essential phone roles unchanged, scheduled verified freeze and authenticated thaw.' diagnostics/saved-enable.txt
fi
if [[ ${TEST_FREEZER_MANY_APPS:-0} == 1 ]]; then
    grep -F "PASS: 132 actual installed apps selected, frozen, defrosted, and auto-frozen across continuations." diagnostics/saved-enable.txt
fi
if [[ ${TEST_FREEZE_RELIABILITY:-0} == 1 ]]; then
    grep -F 'PASS: real Freezer UI manual freeze/defrost cycles and Freeze All/Unfreeze All confirmed exact package states.' diagnostics/saved-enable.txt
    if [[ ${TEST_EMBEDDED_ENGINE:-0} == 1 ]]; then
      a shell logcat -d -s EdgeRecents:I | grep -F 'Built-in package change verified in'
      if [[ ${TEST_ROOT_ENGINE:-0} != 1 ]]; then grep -F 'PASS: built-in shell idle sleep does not queue a Wi-Fi cut or turn Wi-Fi off.' diagnostics/saved-enable.txt; fi
    fi
fi
if [[ ${TEST_FLOATING_CARDS:-0} == 1 ]]; then
    grep -F 'PASS: transparent floating card gap shows actual launcher pixels, tile borders remain opaque and shortcuts have full-size separated bounds.' diagnostics/saved-enable.txt
    for style in 0 1 2 3; do grep -F "PASS: full-size spaced shortcut buttons in appearance style $style" diagnostics/saved-enable.txt; done
    a pull /sdcard/edgeswitch-floating-cards.png diagnostics/edgeswitch-floating-cards.png
fi
if [[ ${TEST_CARD_RUNNING:-0} == 1 ]]; then
    grep -F 'PASS: separated theme-colored cards, green dots, horizontal dismiss and Close all apps in all three modes.' diagnostics/saved-enable.txt
    for mode in 0 1 2; do grep -F "PASS: actual scrolling and background timestamp refresh with continuous painted cards, mode $mode" diagnostics/saved-enable.txt; done
    for mode in 0 1 2; do
        grep -F "PASS: floating controls have real screen gaps in mode $mode" diagnostics/saved-enable.txt
        a pull "/sdcard/edgeswitch-controls-$mode.png" "diagnostics/edgeswitch-controls-$mode.png"
    done
fi
if [[ ${TEST_THREE_PANEL_MODES:-0} == 1 ]]; then
    grep -F "PASS: actual inline frozen shortcut launched its exact target in Full, Compact and Simple" diagnostics/saved-enable.txt
    grep -F "PASS: Simple mode uses universal search" diagnostics/saved-enable.txt
fi
if [[ ${TEST_SWIPE_UP:-0} == 1 ]]; then
    grep -F 'PASS: simple default, actual pull-down history, editable timestamped history, separate swipe calculators, scientific expansion, exact fraction, year retention and minimize/close verified.' diagnostics/saved-enable.txt
    for shot in simple history second scientific; do a pull "/sdcard/edgeswitch-calculator-$shot.png" "diagnostics/edgeswitch-calculator-$shot.png"; done
    grep -F 'PASS: swipe up is opt-in, opens Calculator directly or from a selected-actions menu, and preserves inward swipe.' diagnostics/saved-enable.txt
    grep -F 'PASS: real customizable swipe-up media volume raise/lower/mute/unmute' diagnostics/saved-enable.txt
    grep -F 'PASS: actual media session received play/pause, next and previous' diagnostics/saved-enable.txt
    grep -F 'PASS: optional authorized accessibility action opens real notification shade' diagnostics/saved-enable.txt
fi
if [[ ${TEST_PINNED_FOLDERS:-0} == 1 ]]; then
    grep -F 'PASS: pinned folder saved without changing ordinary pins and thawed the exact app.' diagnostics/saved-enable.txt
fi
if [[ ${TEST_BARCODE_SCANNER:-0} == 1 ]]; then
    grep -F 'PASS: stationary handle hold opened the live scanner' diagnostics/saved-enable.txt
    grep -F 'PASS: scanner hold opened with small downward finger movement and swipe-down enabled.' diagnostics/saved-enable.txt
    grep -F 'PASS: scanner auto-open thawed the exact site default and last available browser' diagnostics/saved-enable.txt
fi
if [[ ${TEST_RULE_CONFLICTS:-0} == 1 ]]; then
    grep -F 'PASS: helper and Bluetooth conflict warnings were read-only' diagnostics/saved-enable.txt
fi

if [[ ${TEST_FREEZE_PAUSE:-0} == 1 ]]; then
    grep -F 'PASS: app long-press sets each Auto Freeze pause' diagnostics/saved-enable.txt
fi

if [[ ${TEST_FROZEN_SEARCH_BROWSER:-0} == 1 ]]; then
    grep -F 'PASS: frozen browser picked, thawed, opened the exact query, remembered, thawed again, and cleared.' diagnostics/saved-enable.txt
fi

if [[ ${TEST_ENABLE_RULES:-0} == 1 ]]; then
    grep -F "PASS: the panel enabled two disabled helpers with non-root Shizuku" diagnostics/saved-enable.txt
    grep -F "PASS: an external app launch enabled its configured helper" diagnostics/saved-enable.txt
fi

if [[ ${TEST_QUICK_FREEZER_LOCK:-0} == 1 ]]; then
    grep -F "PASS: actual Full-panel Freeze/Defrost controls respect Freezer Lock OFF with and without device credential, Lock ON rejects missing/canceled auth and accepts native PIN, protected system targets remain gated." diagnostics/saved-enable.txt
fi
if [[ ${TEST_PASSIVE_RULE_BUDGET:-0} == 1 ]]; then
    grep -F "PASS: actual uninstall, skip, stored rule, repeat suppression, explicit gate, reinstall and genuine disabled warning verified." diagnostics/saved-enable.txt
    grep -F "PASS: no app-launch event delivery with zero rules and lazy idle Shizuku session without binding." diagnostics/saved-enable.txt
fi
if [[ ${TEST_RULE_DIAGNOSTICS:-0} == 1 ]]; then grep -F "PASS: the Enable rules screen reports failure, retries successfully" diagnostics/saved-enable.txt; fi
if [[ ${TEST_BLUETOOTH_RULES:-0} == 1 ]]; then grep -F "PASS: simulated paired-device events enabled, safely refroze, and enabled a different disconnect app" diagnostics/saved-enable.txt; fi

if [[ ${TEST_BLUETOOTH_MANY_APPS:-0} == 1 ]]; then grep -F "PASS: 12 mixed apps enabled on both Bluetooth events" diagnostics/saved-enable.txt; fi

if [[ ${TEST_APP_SHORTCUTS:-0} == 1 ]]; then
    grep -F "PASS: first panel search discovered a frozen app's published shortcut" diagnostics/saved-enable.txt
    home=$(a shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r' | tail -1 | cut -d/ -f1)
    [[ "$home" =~ ^[A-Za-z][A-Za-z0-9_.]+$ && "$home" != za.co.edgeswitch.sidebar ]]
    a shell cmd role add-role-holder --user 0 android.app.role.HOME za.co.edgeswitch.sidebar
    a shell am instrument -w -r -e shortcutPhase capture za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/shortcut-capture.txt
    grep -F "PASS: Android Home access opened the exact private dynamic shortcut." diagnostics/shortcut-capture.txt
    grep -F "PASS: authorized Home opened the exact private shortcut after verified thaw." diagnostics/shortcut-capture.txt
    grep -F "PASS: capture phase completed." diagnostics/shortcut-capture.txt
    a shell cmd role add-role-holder --user 0 android.app.role.HOME "$home"
    a shell am force-stop za.co.edgeswitch.sidebar
    a shell am start -W -n za.co.edgeswitch.sidebar/.MainActivity
    a shell am instrument -w -r -e shortcutPhase replay za.co.edgeswitch.shizukutest/.DirectTest | tee diagnostics/shortcut-replay.txt
    grep -F "PASS: restored Home replay " diagnostics/shortcut-replay.txt
fi

if [[ ${TEST_KEEP_DATA_SLEEP:-0} == 1 ]]; then
    grep -F "PASS: actual keep-data switch overrides only idle-sleep mobile data" diagnostics/saved-enable.txt
fi
if [[ ${TEST_SLEEP_RADIOS:-0} == 1 ]]; then
    grep -F 'PASS: Wi-Fi wake switch works independently of sleep and leaves Wi-Fi off when unchecked.' diagnostics/saved-enable.txt
    grep -F 'PASS: non-root Shizuku switched off selected radios only during screen-off idle sleep and restored mobile data on screen-on.' diagnostics/saved-enable.txt
fi

if [[ ${TEST_AUTO_SITE:-0} == 1 ]]; then
    grep -F 'PASS: missing frozen resolver results recovered exact declarations for two sites' diagnostics/saved-enable.txt
    grep -F 'PASS: frozen verified-domain package recovered from an absent BROWSABLE filter' diagnostics/saved-enable.txt
    grep -F 'PASS: incoming link chooser search filters compatible apps and keeps Remember available.' diagnostics/saved-enable.txt
    grep -F 'PASS: automatic site routing is opt-in, exact, works frozen through Shizuku, and preserves the chooser and defaults.' diagnostics/saved-enable.txt
    if [[ ${TEST_HANDOFF_RULES:-0} != 1 ]]; then
      grep -F 'PASS: web link tester checks the same exact route, explains frozen state and chooser, and never opens, thaws or changes defaults.' diagnostics/saved-enable.txt
    fi
fi

if [[ ${TEST_USE_ONCE:-0} == 1 ]]; then
    grep -F 'PASS: Use once and End session restored the original freeze state through the floating panel.' diagnostics/saved-enable.txt
fi


if [[ ${TEST_HANDOFF_RULES:-0} == 1 ]]; then
    grep -F 'PASS: link, Share and Open with enabled their configured helpers and delivered the exact original request.' diagnostics/saved-enable.txt
    grep -F 'PASS: an unavailable helper blocked the link before delivery.' diagnostics/saved-enable.txt
fi

if [[ ${TEST_DEFAULT_BROWSER_HANDOFF:-0} == 1 ]]; then
    grep -F 'PASS: Android default browser received a normal external link and thawed the remembered site app with the full URL.' diagnostics/saved-enable.txt
fi

if [[ ${TEST_HANDOFF_RULES:-0} == 1 ]]; then
    grep -F 'PASS: mailto woke the frozen mail app and its helper, preserved the draft, and stripped unrelated data.' diagnostics/saved-enable.txt
fi

if [[ ${TEST_BATTERY_OPTIMIZATION:-0} == 1 ]]; then
    if [[ ${TEST_EMBEDDED_ENGINE:-0} == 1 ]]; then
      grep -F 'PASS: EdgeSwitch received its own built-in engine binder after explicit activation, with no external manager.' diagnostics/saved-enable.txt
    else
      grep -F 'PASS: stock Android permission denial without authorized Shizuku caused no unapproved writes.' diagnostics/saved-enable.txt
    fi
    grep -F 'PASS: Battery Undo restored a mixed state' diagnostics/saved-enable.txt
    grep -F 'PASS: both one-tap battery actions reached verified states through non-root Shizuku' diagnostics/saved-enable.txt
fi

if [[ ${TEST_SMART_FEATURES:-0} == 1 ]]; then
    grep -F 'PASS: frozen fuzzy search, Settings scope, real running scope' diagnostics/saved-enable.txt
    grep -F 'PASS: opted-in EdgeSwitch launches suggested an exact helper rule' diagnostics/saved-enable.txt
fi

if [[ ${TEST_HANDLE_SWIPE:-0} == 1 ]]; then
    grep -F 'PASS: opted-in down swipe opened only vertical background app icons' diagnostics/saved-enable.txt
fi

if [[ ${TEST_ACCESSIBILITY_KEEPALIVE:-0} == 1 ]]; then
  if [[ ${TEST_ACCESSIBILITY_TOOLBOX:-0} == 1 ]]; then
    if [[ ${TEST_TOOLBOX_PHASE:-} == search ]];then grep -F "PASS: actual Toolbox scoped search connected and exact native target resumed; shell result verification next." diagnostics/saved-enable.txt
    elif [[ ${TEST_TOOLBOX_PHASE:-} == configure ]];then grep -F "PASS: actual native Toolbox consent and exact scoped rule configured; finish instrumentation before normal freeze and capture." diagnostics/saved-enable.txt
    else grep -F "PASS: actual Toolbox search aliases, exact service-scoped launch, timed revoke, and exact frozen Recents route." diagnostics/saved-enable.txt; fi
  elif [[ ${TEST_ACCESSIBILITY_DEMAND:-0} == 1 ]]; then
    if [[ ${TEST_COLD_DEMAND:-0} == 1 ]]; then grep -F 'PASS: actual authorized cold manager direct service UI' diagnostics/saved-enable.txt;
    elif [[ ${TEST_LEGACY_WARM:-0} == 1 ]]; then grep -F 'PASS: legacy warm direct exact service rebind.' diagnostics/saved-enable.txt;
    else grep -F 'PASS: selected accessibility action and confirmed-freeze safeguards.' diagnostics/saved-enable.txt; fi
  elif [[ ${TEST_ACCESSIBILITY_REBIND_DIAGNOSTIC:-0} == 1 ]]; then
    grep -F 'PASS: authorization lifecycle verified; leave restored services untouched for post-UiAutomation binding check.' diagnostics/saved-enable.txt
    # Instrumentation UiAutomation has disconnected. Do not start or toggle the target!
    sleep 15
    a shell dumpsys accessibility > diagnostics/accessibility-post-automation.txt
    a shell dumpsys package za.co.edgeswitch.a11yfixture > diagnostics/accessibility-package-post-automation.txt
    a shell logcat -d -s EdgeKeepAliveFixture:I ActivityManager:I > diagnostics/accessibility-connection-log.txt
    echo 'POST_AUTOMATION PID:' "$(a shell pidof za.co.edgeswitch.a11yfixture || true)"
    grep -Ei 'crashed|binding services|bound services|za.co.edgeswitch.a11yfixture' diagnostics/accessibility-post-automation.txt | cut -c1-600 | head -30 || true
    grep -F 'EdgeKeepAliveFixture' diagnostics/accessibility-connection-log.txt | tail -12 || true
  else
    if [[ ${TEST_ACCESSIBILITY_RESTART_REVOKED:-0} == 1 ]]; then grep -F "PASS: pending opt-in restart respects actual native revocation after verified restoration" diagnostics/saved-enable.txt;
    elif [[ ${TEST_ACCESSIBILITY_RESTART:-0} == 1 ]]; then grep -F "PASS: one explicitly opted-in restart after real verified freeze/rule thaw produced actual service connection" diagnostics/saved-enable.txt; fi
    grep -F "PASS: Keep Alive real freezer lifecycle and intentional-disable safeguards." diagnostics/saved-enable.txt
  fi
fi

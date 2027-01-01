#!/bin/bash
# Synthetic emulator only. Never enable accessibility or inspect content on physical users' devices.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 75 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.screenfixture
unlisted=za.co.edgeswitch.unlistedfixture
instrument=za.co.edgeswitch.screenaitest/za.co.edgeswitch.sidebar.ScreenAiProbe
registration_instrument=za.co.edgeswitch.screenaitest/za.co.edgeswitch.sidebar.ScreenAiRegistrationProbe
source_fixture=$fixture
[[ $(a shell getprop ro.kernel.qemu | tr -d '\r') == 1 || $(a shell getprop ro.boot.qemu | tr -d '\r') == 1 ]]
api=$(a shell getprop ro.build.version.sdk | tr -d '\r')
mkdir -p diagnostics
dump(){ a shell uiautomator dump /sdcard/es-screenai.xml >/dev/null && a exec-out cat /sdcard/es-screenai.xml; }
previous=$(a shell settings get secure enabled_accessibility_services | tr -d '\r')
previous_enabled=$(a shell settings get secure accessibility_enabled | tr -d '\r')
restore(){
  if [[ $previous == null || -z $previous ]]; then a shell settings delete secure enabled_accessibility_services >/dev/null || true
  else a shell settings put secure enabled_accessibility_services "$previous" >/dev/null || true; fi
  if [[ $previous_enabled == null || -z $previous_enabled ]]; then a shell settings delete secure accessibility_enabled >/dev/null || true
  else a shell settings put secure accessibility_enabled "$previous_enabled" >/dev/null || true; fi
}
trap restore EXIT
trap 'echo "Screen AI preflight failed at line $LINENO: $BASH_COMMAND" >&2; dump > diagnostics/screen-ai.xml || true; a shell dumpsys accessibility > diagnostics/screen-ai-accessibility.txt || true; a shell dumpsys activity services "$pkg" > diagnostics/screen-ai-services.txt || true; a shell dumpsys window windows > diagnostics/screen-ai-windows.txt || true; a shell dumpsys power > diagnostics/screen-ai-power.txt || true; a shell dumpsys activity activities > diagnostics/screen-ai-activities.txt || true; a shell settings get secure enabled_accessibility_services > diagnostics/screen-ai-enabled-services.txt || true; a logcat -d > diagnostics/screen-ai-log.txt || true' ERR
a install -r --no-incremental build/emulator-app.apk
a install -r --no-incremental build/emulator-screen-ai-fixture.apk
a install -r --no-incremental build/emulator-screen-ai-unlisted.apk
a install -r --no-incremental build/emulator-screen-ai-probe.apk
a shell pm clear "$pkg" >/dev/null
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
probe(){
  a shell am instrument -w -e api "$api" -e mode "$1" "$instrument" | tee "diagnostics/screen-ai-$1.txt"
  grep -Fq "PASS: Screen AI synthetic probe $1" "diagnostics/screen-ai-$1.txt"
}
registration_probe(){
  # A self-targeted probe must never force-stop EdgeSwitch while Android is
  # registering its enabled accessibility service. Give PackageMonitor time
  # to process broadcasts on heavily loaded fresh emulators.
  timeout 120 "${ADB:-adb}" -s "${EV:-emulator-5554}" shell am instrument -w "$registration_instrument" |
    tee diagnostics/screen-ai-installed.txt
  grep -Fxq "PASS: Screen AI exact AccessibilityManager registration" diagnostics/screen-ai-installed.txt
}
waitfor(){ for _ in {1..30}; do if "$@"; then return; fi; sleep .6; done; return 1; }
handle(){
  local pos
  pos=$(a shell dumpsys window windows | python3 -c '
import re,sys
for window in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
 if "EdgeSwitch handle}" not in window.splitlines()[0]:continue
 match=re.search(r"\b(?:frame|mFrame)=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",window)
 if match:
  l,t,r,b=map(int,match.groups());print((l+r)//2,(t+b)//2);break
else:sys.exit(1)
') || return 1
  a shell input tap $pos
}
coords(){
  dump | python3 -c 'import re,sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if n.get("package")!="za.co.edgeswitch.sidebar":continue
 if sys.argv[1] not in (n.get("text",""),n.get("content-desc","")):continue
 l,t,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
 if r>l and b>t:print((l+r)//2,(t+b)//2);sys.exit(0)
sys.exit(1)' "$1"
}
text_in_app(){
  dump | python3 -c 'import sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if n.get("package")=="za.co.edgeswitch.sidebar" and sys.argv[1] in n.get("text",""):sys.exit(0)
sys.exit(1)' "$1"
}
absent_in_app(){
  # Negative assertions must fail on a malformed hierarchy as well as on a
  # discovered forbidden marker. Plain ! under Bash errexit is not sufficient.
  dump | python3 -c 'import sys,xml.etree.ElementTree as E
for n in E.parse(sys.stdin).iter("node"):
 if n.get("package")!="za.co.edgeswitch.sidebar":continue
 if any(sys.argv[1] in n.get(key,"") for key in ("text","content-desc")):
  raise SystemExit("Unexpected Screen AI content/control: "+sys.argv[1])' "$1"
}
tap(){
  local pos prior=""
  for _ in {1..14};do
    if pos=$(coords "$1");then
      if [[ "$pos" == "$prior" ]];then a shell input tap $pos;return;fi
      prior="$pos"
    else prior="";fi
    sleep .25
  done
  return 1
}
panel_open(){ a shell dumpsys window windows | grep -F 'EdgeSwitch panel}' >/dev/null; }
capture(){
  open_panel
  if [[ ${1:-} == synthetic-preview ]];then
    # The only screenshot is the real sidebar entry over our own harmless test fixture.
    # Screen AI screenshot protection is optional; fixtures contain synthetic text only.
    local xml;xml=$(dump)
    grep -Fq 'ES FIRST FOREGROUND READER' <<<"$xml" || {
      # UIAutomator may expose only the active overlay. Confirm the underlying
      # synthetic activity from the system rather than drawing a fake preview.
      a shell dumpsys activity activities | grep -F "$fixture/.Reader" >/dev/null
    }
    if ! grep -Fq 'Screen AI · read visible text and use local tools' <<<"$xml";then
      printf '%s' "$xml" > diagnostics/screen-ai-missing-entry.xml
      echo "Screen AI optional control not visible after persisted opt-in" >&2
      return 1
    fi
    a exec-out screencap -p > "diagnostics/screen-ai-entry-api$api.png"
  fi
  # UIAutomator hierarchy dumps can suppress other accessibility services
  # temporarily. Find stable coordinates before the capture and allow the real
  # opt-in service to reconnect, then do not run UIAutomator during the one-shot.
  local pos
  pos=$(coords 'Screen AI · read visible text and use local tools') || return 1
  if (( api>=34 ));then
    # Do not invoke UIAutomator after finding coordinates and before capture.
    waitfor bound_service
    sleep .4
    a shell dumpsys accessibility > diagnostics/screen-ai-accessibility-before.txt
  fi
  a shell input tap $pos
  sleep 4.5
  waitfor focus "$pkg"
  if coords 'View / edit captured screen text' >/dev/null; then
    tap 'View / edit captured screen text'
  fi
}
collapse_preview(){
  if coords 'Hide captured screen text' >/dev/null; then tap 'Hide captured screen text'; fi
}
close_result(){ tap 'Close Screen AI';sleep .5; }
no_worker(){
  local pid;pid=$(a shell pidof "$pkg" | tr -d '\r' | awk '{print $1}')
  [[ -z $pid ]] && return 0
  local threads;threads=$(a shell ps -T -p "$pid") || return 1
  [[ -n "$threads" ]] && ! grep -E 'EdgeSwitch one-|one-shot screen' <<<"$threads" >/dev/null
}
no_ai_foreground(){
  a shell dumpsys activity services "$pkg" | python3 -c '
import re,sys
for service in re.split(r"\n\s*\*?\s*ServiceRecord\{",sys.stdin.read()):
 if service.strip() and "ScreenAi" in service.splitlines()[0] and re.search(r"isForeground=true",service):
  sys.exit(1)'
}
bound_service(){ a shell dumpsys activity services "$pkg" | grep -F "$pkg/.ScreenAiAccessService" >/dev/null; }
no_ai_service(){
  local services;services=$(a shell dumpsys activity services "$pkg") || return 1
  ! grep -F "$pkg/.ScreenAiAccessService" <<<"$services" >/dev/null
}
no_ai_notification(){
  a shell dumpsys notification | python3 -c '
import re,sys
for record in re.split(r"\n\s*NotificationRecord\(",sys.stdin.read()):
 if "za.co.edgeswitch.sidebar" in record[:500] and re.search(r"screen.?ai",record,re.I):
  sys.exit(1)'
}
focus(){
  # Android places per-display focus in dumpsys activity activities, not always
  # in the window/windows subsection. Require the exact resumed component.
  local snapshot; snapshot=$(a shell dumpsys activity activities) || return 1
  printf '%s\n' "$snapshot" | awk -v target="$1/" '
    /topResumedActivity|mResumedActivity|ResumedActivity/ && index($0,target){found=1}
    END{exit !found}'
}
start_fixture(){
  local target=${2:-$fixture}
  a shell am force-stop "$target"
  a shell am start -W -n "$target/za.co.edgeswitch.screenfixture.Reader" --es mode "$1" >/dev/null
  waitfor focus "$target"
  sleep 1
  source_fixture=$target
}
start_reader(){
  start_fixture plain
  a shell am start -a "$pkg.action.START_SIDEBAR" -n "$pkg/.StartSidebarActivity" >/dev/null
  waitfor focus "$fixture"
}
open_panel(){
  local count
  for count in {1..8};do
    if panel_open;then return 0;fi
    if handle;then
      for _ in {1..6};do
        sleep .5
        if panel_open;then return 0;fi
      done
    else sleep .6;fi
  done
  echo 'Sidebar panel did not open from actual handle' >&2;return 1
}
# Fresh install: manual tools available, capture still inactive. Existing AI search stays available.
probe defaults
start_reader
open_panel
waitfor coords 'AI semantic search off. Hold to refresh all search indexes.'
waitfor coords 'Screen AI · read visible text and use local tools'
waitfor no_ai_service;waitfor no_worker;no_ai_foreground;no_ai_notification
if (( api>=34 )); then
  # Exercise the first-use permission flow from the very popup shown on a fresh install.
  tap 'Screen AI · read visible text and use local tools'
  waitfor text_in_app 'Screen access has not been granted'
  tap 'Enable screen reading';waitfor text_in_app 'Read the current screen'
  tap 'ALLOW SUPPORTED APPS';waitfor focus 'com.android.settings'
  # Android still has to grant the actual Accessibility authorization.
  no_ai_service;no_worker;no_ai_foreground;no_ai_notification
  echo 'PASS: from fresh popup, explicit screen permission setup opens Android Accessibility; no capture or service starts automatically'
  # Keep the service component enabled from the actual first-use authorization.
  # Clearing app data here races Android's Accessibility service registration.
  a shell input keyevent KEYCODE_BACK
fi
a shell am force-stop "$pkg"
probe setup
probe library
probe persisted
echo "Verified fresh-process durable opt-in and capture permission on API $api"
# Leave the real app alive, not stopped by the previous instrumentation.
start_reader
if (( api>=34 )); then
  # Android 16 observed PACKAGE_CHANGED delivery after the first grant.
  # Wait until the OS itself lists the newly enabled service before writing
  # synthetic emulator accessibility authorization.
  registration_probe
  service="$pkg/.ScreenAiAccessService"
  old_service="$pkg/.ForegroundEnableService"
  if [[ $previous == null || -z $previous ]]; then combined="$old_service:$service"; else combined="$previous:$old_service:$service"; fi
  bound_label(){
    # Android prints additional bound services on continuation lines.
    a shell dumpsys accessibility | awk -v label="$1" '
      /Bound services:/ {section=1}
      /Enabled services:/ {section=0}
      section && index($0,"Service[label=" label ",") {found=1}
      END{exit !found}'
  }
  old_bound(){ bound_label 'EdgeSwitch app-launch rules'; }
  a shell settings put secure enabled_accessibility_services "$combined"
  a shell settings put secure accessibility_enabled 1
  if ! waitfor bound_service;then
    current=$(a shell settings get secure enabled_accessibility_services | tr -d '\r')
    if [[ "$current" != *"$service"* ]];then
      registration_probe
      a shell settings put secure enabled_accessibility_services "$combined"
      a shell settings put secure accessibility_enabled 1
      waitfor bound_service
    else echo 'Service enabled but not bound' >&2;exit 1;fi
  fi
fi
waitfor focus "$source_fixture"
waitfor no_worker;no_ai_foreground;no_ai_notification
secure_denied(){ text_in_app 'Android did not verify this window' || text_in_app 'No permitted foreground app'; }
password_denied(){ text_in_app 'No safe, readable text' || text_in_app 'No permitted foreground app'; }
if (( api>=34 )) && [[ "${SCREEN_AI_OPT_OUT_ONLY:-0}" != 1 ]]; then
  capture synthetic-preview
  waitfor text_in_app 'Captured visible text only'
  waitfor text_in_app 'ES FIRST FOREGROUND READER'
  echo 'PASS: actual first foreground capture'
  collapse_preview
  tap 'Smart extract';waitfor text_in_app 'validated items'
  # TTS may have no installed offline language on bare AVD. The stop/close must
  # clean any initialized engine regardless; do not claim audible playback.
  tap 'Read aloud';tap 'Stop audio';waitfor text_in_app 'Playback stopped.'
  close_result;waitfor no_worker;no_ai_foreground;no_ai_notification
  start_fixture second
  capture;waitfor text_in_app 'ES SECOND FOREGROUND READER'
  absent_in_app 'ES FIRST FOREGROUND READER';close_result
  echo 'PASS: second foreground isolated'
  start_fixture secure
  capture;waitfor secure_denied
  absent_in_app 'ES PRIVATE FIXTURE MARKER';close_result
  echo 'PASS: secure text excluded'
  start_fixture password
  capture;waitfor password_denied
  absent_in_app 'ES DUMMY PASSWORD FIXTURE';close_result
  echo 'PASS: password text excluded'
  start_fixture unlisted "$unlisted"
  capture;waitfor text_in_app 'No permitted foreground app'
  absent_in_app 'ES UNLISTED FOREGROUND MARKER'
  # Scope can be authorized through the blank preview without hunting in Settings.
  tap 'Allow supported apps';waitfor text_in_app 'Read the current screen'
  tap 'ALLOW SUPPORTED APPS';waitfor focus "$source_fixture"
  capture;waitfor text_in_app 'ES UNLISTED FOREGROUND MARKER';close_result
  start_fixture web
  capture;waitfor text_in_app 'ES WEB ARTICLE';waitfor text_in_app 'The synthetic library opens at noon on Friday.'
  collapse_preview
  waitfor coords 'AI Summary';waitfor coords 'AI Writer';waitfor coords 'Chat Screen';waitfor coords 'Create flashcards';waitfor coords 'Custom actions';waitfor coords 'Smart extract';waitfor coords 'Save content';close_result
  # Wide scope still refuses an explicitly protected window and leaves no worker.
  start_fixture secure
  capture;waitfor secure_denied;absent_in_app 'ES PRIVATE FIXTURE MARKER';close_result
  waitfor no_worker;no_ai_foreground;no_ai_notification
  echo 'PASS: actual user-facing supported-app authorization, WebView article automatic capture and contextual AI actions; protected screen remains unreadable'
  echo 'PASS: same foreground app, secure/password/unlisted window exclusion, and one-shot worker cleanup'
elif (( api<34 )); then
  capture synthetic-preview;waitfor text_in_app 'Android 11–13';absent_in_app 'ES FIRST FOREGROUND READER';close_result
fi
# Explicit selected/shared text remains useful without capture permission.
a shell am start -a android.intent.action.PROCESS_TEXT -t text/plain -n "$pkg/.ScreenAiShare" \
  --es android.intent.extra.PROCESS_TEXT "'Synthetic selected text'" >/dev/null
waitfor text_in_app 'Synthetic selected text'
if (( api>=34 )); then
  # Real opt-out must be performed while the Accessibility service is alive.
  # Starting instrumentation in the target process first kills its service and
  # prevents the user-facing disableSelf() flow from running.
  tap 'Settings'
  waitfor text_in_app 'Show Screen AI tools in the sidebar'
  switch_pos=$(coords 'Show Screen AI tools in the sidebar')
  actually_bound(){ bound_label 'EdgeSwitch Screen AI (optional)'; }
  waitfor actually_bound
  waitfor old_bound
  a shell input tap $switch_pos
  # Disabling the PROCESS_TEXT alias may close the originating task immediately
  # on Android 16. Either the off settings page or exact source restoration is
  # legitimate; prove the real permission/service and panel state below.
  off_or_source(){ text_in_app 'Screen AI is off.' || focus "$source_fixture"; }
  waitfor off_or_source
  waitfor no_ai_service
  no_enabled_service(){
    local enabled;enabled=$(a shell settings get secure enabled_accessibility_services) || return 1
    [[ "$enabled" != *ScreenAiAccessService* ]]
  }
  waitfor no_enabled_service
  waitfor old_bound
  a shell settings get secure enabled_accessibility_services | grep -F "$old_service" >/dev/null
  echo "PASS: existing app-launch accessibility service remains bound and authorized"
  waitfor no_worker;no_ai_foreground;no_ai_notification
  echo 'PASS: actual user opt-out disabled the live Accessibility service and its Android authorization'
  if focus "$pkg";then a shell input keyevent KEYCODE_BACK;fi
  waitfor focus "$source_fixture"
  open_panel
  waitfor coords 'AI semantic search off. Hold to refresh all search indexes.'
  absent_in_app 'Screen AI · read visible text and use local tools'
  echo 'PASS: off panel removed Screen AI but preserved existing AI semantic button'
else
  close_result
fi
a shell input keyevent KEYCODE_SLEEP
# Android16 may still be processing the screen-off transition 500ms after
# input injection. Wait for actual power-state transition AND panel removal.
screen_asleep(){
  local state;state=$(a shell dumpsys power) || return 1
  grep -E 'mWakefulness=(Asleep|Dozing)' <<<"$state" >/dev/null
}
panel_closed(){
  local windows;windows=$(a shell dumpsys window windows) || return 1
  ! grep -F 'EdgeSwitch panel}' <<<"$windows" >/dev/null
}
waitfor screen_asleep
waitfor panel_closed
waitfor no_worker;no_ai_foreground;no_ai_notification
echo 'PASS: actual screen-off power state and closed sidebar; no Screen AI work'

a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
probe off
waitfor no_ai_service;waitfor no_worker;no_ai_foreground;no_ai_notification
restore
echo 'PASS: disabled/opted-in/no background, selected text, screen-off, private library, semantic toggle retained'

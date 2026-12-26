#!/bin/bash
# Synthetic emulator only. Never enable accessibility or inspect content on physical users' devices.
set -Eeuo pipefail
cd "$(dirname "$0")/.."
a(){ timeout 45 "${ADB:-adb}" -s "${EV:-emulator-5554}" "$@"; }
pkg=za.co.edgeswitch.sidebar
fixture=za.co.edgeswitch.screenfixture
instrument=za.co.edgeswitch.screenaitest/za.co.edgeswitch.sidebar.ScreenAiProbe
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
trap 'echo "Screen AI preflight failed at line $LINENO: $BASH_COMMAND" >&2; dump > diagnostics/screen-ai.xml || true; a shell dumpsys accessibility > diagnostics/screen-ai-accessibility.txt || true; a shell dumpsys activity services "$pkg" > diagnostics/screen-ai-services.txt || true; a logcat -d > diagnostics/screen-ai-log.txt || true' ERR
a install -r --no-incremental build/emulator-app.apk
a install -r --no-incremental build/emulator-screen-ai-fixture.apk
a install -r --no-incremental build/emulator-screen-ai-probe.apk
a shell pm clear "$pkg" >/dev/null
a shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
probe(){
  a shell am instrument -w -e api "$api" -e mode "$1" "$instrument" | tee "diagnostics/screen-ai-$1.txt"
  grep -Fq "PASS: Screen AI synthetic probe $1" "diagnostics/screen-ai-$1.txt"
}
waitfor(){ for _ in {1..15}; do if "$@"; then return; fi; sleep .35; done; return 1; }
handle(){
  local pos
  pos=$(a shell dumpsys window windows | python3 -c '
import re,sys
for window in re.split(r"\n\s*Window #\d+",sys.stdin.read()):
 if "EdgeSwitch handle}" not in window.splitlines()[0]:continue
 if not ("Surface: shown=true" in window or "mDrawState=HAS_DRAWN" in window):continue
 match=re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]",window)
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
  waitfor handle;waitfor panel_open
  if [[ ${1:-} == synthetic-preview ]];then
    # The only screenshot is the real sidebar entry over our own harmless test fixture.
    # Screen AI preview has FLAG_SECURE and we never disable it for screenshots.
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
bound_service(){ a shell dumpsys activity services "$pkg" | grep -F '.ScreenAiAccessService}' >/dev/null; }
no_ai_service(){ ! a shell dumpsys activity services "$pkg" | grep -F '.ScreenAiAccessService}' >/dev/null; }
no_ai_notification(){
  a shell dumpsys notification | python3 -c '
import re,sys
for record in re.split(r"\n\s*NotificationRecord\(",sys.stdin.read()):
 if "za.co.edgeswitch.sidebar" in record[:500] and re.search(r"screen.?ai",record,re.I):
  sys.exit(1)'
}
start_reader(){
  a shell am start -W -a "$pkg.action.START_SIDEBAR" -n "$pkg/.StartSidebarActivity" >/dev/null
  a shell am start -W -n "$fixture/.Reader" --es mode plain >/dev/null
}
# First exercise the normal sidebar with the feature genuinely disabled, not only a
# host predicate. The original AI semantic button must still be present.
probe defaults
start_reader
waitfor handle;waitfor panel_open
waitfor coords 'AI semantic search off. Hold to refresh all search indexes.'
! coords 'Screen AI · read visible text and use local tools'
waitfor no_ai_service;waitfor no_worker;no_ai_foreground;no_ai_notification
a shell am force-stop "$pkg"
probe setup
probe library
probe persisted
echo "Verified fresh-process durable opt-in and capture permission on API $api"
if (( api>=34 )); then
  service="$pkg/.ScreenAiAccessService"
  if [[ $previous == null || -z $previous ]]; then combined="$service"; else combined="$previous:$service"; fi
  a shell settings put secure enabled_accessibility_services "$combined"
  a shell settings put secure accessibility_enabled 1
fi
start_reader
waitfor no_worker;no_ai_foreground;no_ai_notification
secure_denied(){ text_in_app 'Android did not verify this window' || text_in_app 'No permitted foreground app'; }
password_denied(){ text_in_app 'No safe, readable text' || text_in_app 'No permitted foreground app'; }
if (( api>=34 )); then
  capture synthetic-preview
  waitfor text_in_app 'Captured visible text only'
  waitfor text_in_app 'ES FIRST FOREGROUND READER'
  tap 'Smart extract';waitfor text_in_app 'validated items'
  # TTS may have no installed offline language on bare AVD. The stop/close must
  # clean any initialized engine regardless; do not claim audible playback.
  tap 'Read aloud';tap 'Stop audio';waitfor text_in_app 'Playback stopped.'
  close_result;waitfor no_worker;no_ai_foreground;no_ai_notification
  a shell am force-stop "$fixture"
  a shell am start -W -n "$fixture/.Reader" --es mode second >/dev/null
  capture;waitfor text_in_app 'ES SECOND FOREGROUND READER'
  ! text_in_app 'ES FIRST FOREGROUND READER';close_result
  a shell am force-stop "$fixture"
  a shell am start -W -n "$fixture/.Reader" --es mode secure >/dev/null
  capture;waitfor secure_denied
  ! text_in_app 'ES PRIVATE FIXTURE MARKER';close_result
  a shell am force-stop "$fixture"
  a shell am start -W -n "$fixture/.Reader" --es mode password >/dev/null
  capture;waitfor password_denied
  ! text_in_app 'ES DUMMY PASSWORD FIXTURE';close_result
  a shell am start -W -a android.settings.SETTINGS >/dev/null
  capture;waitfor text_in_app 'No permitted foreground app'
  close_result;waitfor no_worker;no_ai_foreground;no_ai_notification
  echo 'PASS: same foreground app, secure/password/system window exclusion, and one-shot worker cleanup'
else
  capture synthetic-preview;waitfor text_in_app 'Android 11–13';! text_in_app 'ES FIRST FOREGROUND READER';close_result
fi
# Explicit selected/shared text remains useful without capture permission.
a shell am start -W -a android.intent.action.PROCESS_TEXT -t text/plain -n "$pkg/.ScreenAiShare" \
  --es android.intent.extra.PROCESS_TEXT 'Synthetic selected text' >/dev/null
waitfor text_in_app 'Synthetic selected text'
close_result
a shell input keyevent KEYCODE_SLEEP
sleep .5
! panel_open
a shell input keyevent KEYCODE_WAKEUP
a shell wm dismiss-keyguard
probe off
waitfor no_ai_service;waitfor no_worker;no_ai_foreground;no_ai_notification
restore
echo 'PASS: disabled/opted-in/no background, selected text, screen-off, private library, semantic toggle retained'

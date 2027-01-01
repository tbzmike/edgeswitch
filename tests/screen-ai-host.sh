#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d);trap 'rm -rf "$out"' EXIT
p=src/main/java/za/co/edgeswitch/sidebar
java -m jdk.compiler/com.sun.tools.javac.Main -d "$out" "$p/ScreenAiPrivacy.java" "$p/ScreenAiEntities.java" tests/screen-ai/PolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.PolicyTest
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as E
A='{http://schemas.android.com/apk/res/android}'
root=E.parse('src/main/AndroidManifest.xml')
services={x.attrib[A+'name']:x for x in root.findall('./application/service')}
screen=services['.ScreenAiAccessService']
assert screen.attrib[A+'enabled']=='@bool/screen_ai_access_registered'
assert '<bool name="screen_ai_access_registered">false</bool>' in Path('src/main/res/values/screen_ai_access.xml').read_text()
assert '<bool name="screen_ai_access_registered">true</bool>' in Path('src/main/res/values-v34/screen_ai_access.xml').read_text()
assert screen.attrib[A+'permission']=='android.permission.BIND_ACCESSIBILITY_SERVICE'
alias=next(x for x in root.findall('./application/activity-alias') if x.attrib[A+'name']=='.ScreenAiShare')
assert alias.attrib[A+'enabled']=='true'
old=E.parse('src/main/res/xml/foreground_enable_service.xml').getroot()
assert old.attrib[A+'canRetrieveWindowContent']=='false'
new=E.parse('src/main/res/xml/screen_ai_service.xml').getroot()
assert A+'accessibilityEventTypes' not in new.attrib
assert new.attrib[A+'isAccessibilityTool']=='false'
p=Path('src/main/java/za/co/edgeswitch/sidebar')
# Cloud networking is isolated to the explicit, separately opt-in module.
cloud_names={'ScreenAiCloudClient.java','ScreenAiCloudConfig.java','ScreenAiCloudLibrary.java',
             'ScreenAiCloudMedia.java','ScreenAiCloudPolicy.java','ScreenAiCloudProtocol.java','ScreenAiCloudSheet.java'}
module='\n'.join(f.read_text() for f in p.glob('ScreenAi*.java') if f.name not in cloud_names)
cloud='\n'.join((p/name).read_text() for name in cloud_names)
for prohibited in ('getPrimaryClip(', 'WorkManager','AlarmManager','startForegroundService(',
                   'startService(', 'performGlobalAction(', 'dispatchGesture('):
    assert prohibited not in cloud, prohibited
for name in cloud_names-{'ScreenAiCloudClient.java'}:
    assert 'HttpURLConnection' not in (p/name).read_text(), name
client=(p/'ScreenAiCloudClient.java').read_text()
assert 'setInstanceFollowRedirects(false)' in client and 'setUseCaches(false)' in client
assert client.index('ScreenAiCloudPolicy.requestUrl(ScreenAiCloudConfig.origin(),origin,route)') < client.index('new URL(destination).openConnection()') < client.index('setInstanceFollowRedirects(false)') < client.index('setRequestProperty("apikey"')
assert 'session.access(origin)' in client and 'destination.equals(requested)' in client
assert 'expected.equals(headers)' in client and 'setRequestProperty("X-EdgeSwitch-Session",session)' in client
assert 'setRequestProperty("Authorization"' not in client
# Configured release: validate only the canonical public credentials, never print them.
import re
config=(p/'ScreenAiCloudConfig.java').read_text()
assert re.search(r'HTTPS_ORIGIN="https://[a-z0-9]{20}\.supabase\.co/functions/v1/screen-ai";',config)
assert re.search(r'PUBLIC_GATEWAY_KEY="sb_publishable_[A-Za-z0-9_-]{16,241}";',config)
assert 'prefs.getBoolean(ENABLE,true)' in (p/'ScreenAiCloudSheet.java').read_text()
assert 'new ScreenAiCloudClient()' not in Path('tests/screen-ai-cloud/CloudMockTest.java').read_text()
assert 'getNoBackupFilesDir()' in (p/'ScreenAiCloudLibrary.java').read_text()
assert 'Send to cloud AI' in (p/'ScreenAiCloudSheet.java').read_text()
for prohibited in ('getPrimaryClip(', 'HttpURLConnection','OkHttpClient','WorkManager','AlarmManager',
                   'startForegroundService(', 'startService(', 'performGlobalAction(', 'dispatchGesture('):
    assert prohibited not in module, prohibited
service=(p/'ScreenAiAccessService.java').read_text()
assert 'onAccessibilityEvent(AccessibilityEvent ignored){ /* Never inspect events. */ }' in service
assert 'info.eventTypes=0' in service
assert 'getRoot(0)' in service and 'isAccessibilityDataSensitive()' in service
controller=(p/'ScreenAiController.java').read_text()
assert controller.index('takeScreenshotOfWindow(')<controller.index('buffer.close()')<controller.index('service.read(')
assert 'worker.shutdownNow()' in controller and 'main.removeCallbacks(start)' in controller
assert 'Build.VERSION.SDK_INT<34' in controller
prefs=(p/'ScreenAiPrefs.java').read_text()
activity=(p/'ScreenAiActivity.java').read_text()
settings=(p/'ScreenAiSettingsActivity.java').read_text()
assert 'getBoolean(ALL_SUPPORTED,false)' in prefs
assert 'allSupported(c)||allowed(c).contains(pkg)' in prefs
assert 'remove(ALL_SUPPORTED)' in prefs
assert 'requestSupportedApps(this)' in activity
assert 'Allow supported apps' in settings and 'openAccessibility(owner)' in settings
assert 'AI Summary' in activity and 'Chat Screen' in activity and 'AI Writer' in activity
assert 'cloudAction("summary")' in activity and 'cloudAction("chat")' in activity
assert 'View / edit captured screen text' in activity and 'text.setVisibility(View.GONE)' in activity
assert 'My Info Vault' in activity and 'Saved conversations' in activity
assert 'screen_ai_info_vault.json' in (p/'ScreenAiCloudLibrary.java').read_text()
assert 'screen_ai_saved_chats.json' in (p/'ScreenAiCloudLibrary.java').read_text()
assert 'Include My Info Vault' in (p/'ScreenAiCloudSheet.java').read_text()
assert 'Save conversation locally?' in (p/'ScreenAiCloudSheet.java').read_text()
assert 'getNoBackupFilesDir()' in (p/'ScreenAiLibrary.java').read_text()
speech=(p/'ScreenAiSpeech.java').read_text()
assert 'isNetworkConnectionRequired()' in speech and 'tts.shutdown()' in speech
sidebar=(p/'SidebarService.java').read_text()
assert 'SemanticModels.togglePanel(this)' in sidebar and 'SemanticRefreshService.begin(this)' in sidebar
assert 'closePanelWithoutStopping();\n                ScreenAiController.open(this);' in sidebar
assert 'if(ScreenAiPrefs.enabled(this))ScreenAiController.cancel();' in sidebar
assert 'if(running&&!searchOnly&&ScreenAiPrefs.enabled(this)){' in sidebar
assert not any('ScreenAi' in x.attrib.get(A+'name','') for x in root.findall('./application/receiver'))
print('PASS: registered but unauthorized capture service, explicit-share entry available, independent old accessibility, no background events/worker/telemetry, secure check order, cleanup and existing AI preserved.')
PY

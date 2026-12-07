#!/usr/bin/env python3
"""Read-only validation against an owner's PixelOS Settings APK (never bundles it).

Usage: python3 tests/verify-deep-settings-apk.py /path/to/aapt2 /path/to/Settings.apk
"""
import concurrent.futures
import pathlib
import re
import subprocess
import sys
import zipfile

BASE = pathlib.Path(__file__).resolve().parents[1] / 'src/main/java/za/co/edgeswitch/sidebar'
PKG = 'com.android.settings'
aapt, apk = sys.argv[1:]

def dump(file):
    return subprocess.check_output([aapt, 'dump', 'xmltree', apk, '--file', file], text=True)

source = (BASE / 'SystemSettingsRoutes.java').read_text()
index = (BASE / 'SystemSettingsIndex.java').read_text()
assert 'getActivityInfo(' in index and 'route.fragment.equals(info.metaData.getString(' in index
assert 'Bundle highlight=new Bundle()' in index
assert 'target.putExtra(SystemSettingsRoutes.FRAGMENT_ARGUMENTS,highlight);' in index
assert 'if(direct&&activity(c,route)==null)return null;' in index
assert 'pkg.getLongVersionCode()' in index and 'toLanguageTags()' in index and 'DeveloperState.enabled(c)' in index
routes = re.findall(r'put\("([^"]+)","([^"]+)","([^"]+)",("[^"]+"|null),', source)
assert len(routes) >= 70
manifest = dump('AndroidManifest.xml')
elements = re.split(r'^          E: activity(?:-alias)? \(line=\d+\)\n', manifest, flags=re.M)
activity = {}
for part in elements[1:]:
    part = part.split('\n          E: ',1)[0]
    header = part.split('\n              E:',1)[0]
    name = re.search(r'android:name\(0x[\da-f]+\)="([^"]+)"', header)
    if name:
        activity[name[1]] = (part, header)
with zipfile.ZipFile(apk) as original:
    files = original.namelist()
    for name, fragment, xml, action in routes:
        declaration, header = activity[f'{PKG}.Settings${name}']
        assert 'android:exported(0x01010010)=true' in header, name
        assert not re.search(r'android:permission\(0x[\da-f]+\)=', header), name
        assert f'"{PKG}.{fragment}"' in declaration, name
        if action != 'null':
            assert action in declaration, (name, action)
        assert any(f.endswith(f'/{xml}.xml') for f in files), (name, xml)
screens = {
    'network_provider_internet': ('private_dns_settings','network_traffic_mode','mobile_network_list'),
    'display_settings': ('livedisplay','color_mode','color_contrast','icon_manager','text_reading_options'),
    'livedisplay': ('display_anti_flicker','display_reading_mode','color_calibration','picture_adjustment'),
    'connected_devices_advanced': ('wifi_display_settings','nfc_and_payment_settings','connected_device_printing'),
    'system_dashboard_fragment': ('gesture_settings','developer_options','device_diagnostics','reset_dashboard'),
    'development_settings': ('enable_adb',),
}
def keys(item):
    xml, names = item
    decoded = dump(f'res/xml/{xml}.xml')
    for name in names:
        assert re.search(rf'android:key\(0x[\da-f]+\)="{re.escape(name)}"', decoded), (xml,name)
with concurrent.futures.ThreadPoolExecutor(max_workers=5) as executor:
    list(executor.map(keys,screens.items()))
print(f'Validated {len(routes)} declared, exported Settings wrappers with XML resources, plus keys on {len(screens)} exact ROM screens.')

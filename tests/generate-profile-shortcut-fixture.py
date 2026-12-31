#!/usr/bin/env python3
"""Disposable Android profile fixture with real publisher XML and visibly distinct recipients."""
from pathlib import Path
import sys
n=int(sys.argv[1]);root=Path(sys.argv[2]);pkg=f'za.co.edgeswitch.profilefixture.p{n}'
icons=['ic_menu_camera','ic_menu_call','ic_menu_compass','ic_menu_day','ic_menu_directions','ic_menu_gallery','ic_menu_help','ic_menu_info_details','ic_menu_manage','ic_menu_mapmode','ic_menu_mylocation','ic_menu_search','ic_menu_send','ic_menu_view']
manifest=[f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{pkg}"><uses-sdk android:minSdkVersion="28" android:targetSdkVersion="36"/><application android:label="Profile owner {n:02d}"><activity android:name=".ProfileActivity" android:exported="true" android:label="Profile owner {n:02d}"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter><meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts"/></activity>']
for i,icon in enumerate(icons,1):
    manifest.append(f'<activity-alias android:name=".Launcher{i}" android:label="Profile application {n:02d}-{i:02d}" android:targetActivity=".ProfileActivity" android:icon="@android:drawable/{icon}" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity-alias>')
manifest.append('</application></manifest>');(root/'AndroidManifest.xml').write_text('\n'.join(manifest))
shortcuts=['<shortcuts xmlns:android="http://schemas.android.com/apk/res/android">'];strings=['<resources>']
for i in range(1,5):
    label=f'Profile shortcut {n:02d}-{i}'
    shortcuts.append(f'<shortcut android:shortcutId="owner-{n}-shortcut-{i}" android:enabled="true" android:shortcutShortLabel="@string/shortcut{i}"><intent android:action="{pkg}.OPEN_{i}" android:targetPackage="{pkg}" android:targetClass="{pkg}.ProfileActivity"/></shortcut>')
    strings.append(f'<string name="shortcut{i}">{label}</string>')
shortcuts.append('</shortcuts>');strings.append('</resources>')
(root/'res/xml/shortcuts.xml').write_text('\n'.join(shortcuts));(root/'res/values/strings.xml').write_text('\n'.join(strings))
(root/'ProfileActivity.java').write_text(f'''package {pkg};
public final class ProfileActivity extends android.app.Activity {{
@Override protected void onCreate(android.os.Bundle b){{super.onCreate(b);show(getIntent());}}
@Override protected void onNewIntent(android.content.Intent i){{super.onNewIntent(i);setIntent(i);show(i);}}
private void show(android.content.Intent i){{android.widget.TextView t=new android.widget.TextView(this); t.setText("Profile recipient {n:02d} action "+i.getAction());t.setTextSize(20);setContentView(t);}}
}}
''')

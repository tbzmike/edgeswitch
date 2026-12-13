#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?}" "${BUILD_TOOLS:?}"
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
cat > "$temp/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="za.co.edgeswitch.linkhostfixture">
  <uses-sdk android:minSdkVersion="28" android:targetSdkVersion="36"/>
  <application android:enabled="false">
    <activity android:name=".Web" android:exported="true">
      <intent-filter>
        <action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/>
        <category android:name="android.intent.category.BROWSABLE"/>
        <data android:scheme="https"/><data android:host="www.jw.org" android:pathPrefix="/finder"/>
        <data android:host="*.shop.example" />
      </intent-filter>
      <intent-filter>
        <action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/>
        <category android:name="android.intent.category.BROWSABLE"/><data android:scheme="https"/>
      </intent-filter>
      <intent-filter>
        <action android:name="android.intent.action.SENDTO"/><category android:name="android.intent.category.DEFAULT"/><data android:scheme="mailto"/>
      </intent-filter>
      <intent-filter>
        <action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/>
        <data android:scheme="https" android:host="missing-category.example"/>
      </intent-filter>
      <intent-filter>
        <action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/>
        <category android:name="android.intent.category.BROWSABLE"/>
        <data android:mimeType="video/mp4" android:host="mime.example"/>
      </intent-filter>
    </activity>
    <activity android:name=".NotPublic" android:exported="false">
      <intent-filter>
        <action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/>
        <category android:name="android.intent.category.BROWSABLE"/>
        <data android:scheme="https" android:host="private.example"/>
      </intent-filter>
    </activity>
  </application>
</manifest>
XML
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$temp/AndroidManifest.xml" -o "$temp/base.apk"
java -m jdk.compiler/com.sun.tools.javac.Main -d "$temp" src/main/java/za/co/edgeswitch/sidebar/ApkLinkManifest.java tests/ApkLinkManifestTest.java
java -cp "$temp" za.co.edgeswitch.sidebar.ApkLinkManifestTest "$temp/base.apk"

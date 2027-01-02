#!/usr/bin/env bash
set -euo pipefail
export LC_ALL=C TZ=UTC
umask 022
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set ANDROID_JAR to the Android API 36 android.jar}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS to Android SDK Build Tools 36.0.0}"
out=build
rm -rf "$out"
mkdir -p "$out"/{java,dex,shizuku,dhizuku}
shizuku_version=13.1.5
shizuku_jars=()
for mod in aidl api provider shared; do
    dest="$out/shizuku/$mod.aar"
    if [[ -n "${SHIZUKU_AAR_DIR:-}" ]]; then
        cp "$SHIZUKU_AAR_DIR/$mod.aar" "$dest"
    else
        path="dev/rikka/shizuku/$mod/$shizuku_version/$mod-$shizuku_version.aar"
        curl -fsSL --retry 4 --retry-max-time 90 --connect-timeout 10 --max-time 25 "https://repo.maven.apache.org/maven2/$path" -o "$dest"
    fi
done
(cd "$out/shizuku" && sha256sum --strict --check "../../third-party/shizuku/$shizuku_version.sha256")
for mod in aidl api provider shared; do
    jar="$out/shizuku/$mod.jar"
    unzip -p "$out/shizuku/$mod.aar" classes.jar > "$jar"
    shizuku_jars+=("$jar")
done
dhizuku_version=2.8.0
if [[ -n "${DHIZUKU_AAR_FILE:-}" ]]; then
    cp "$DHIZUKU_AAR_FILE" "$out/dhizuku/dhizuku.aar"
else
    curl -fsSL --retry 4 --retry-max-time 90 --connect-timeout 10 --max-time 25         "https://repo.maven.apache.org/maven2/io/github/iamr0s/Dhizuku-API/$dhizuku_version/Dhizuku-API-$dhizuku_version.aar"         -o "$out/dhizuku/dhizuku.aar"
fi
(cd "$out/dhizuku" && sha256sum --strict --check "../../third-party/dhizuku/$dhizuku_version.sha256")
unzip -p "$out/dhizuku/dhizuku.aar" classes.jar > "$out/dhizuku/dhizuku.jar"
shizuku_jars+=("$out/dhizuku/dhizuku.jar")
zxing_version=3.5.3
zxing_jar="$out/core-$zxing_version.jar"
if [[ -n "${ZXING_CORE_JAR:-}" ]]; then
    cp "$ZXING_CORE_JAR" "$zxing_jar"
else
    curl -fsSL --retry 4 --retry-max-time 90 --connect-timeout 10 --max-time 25 \
        "https://repo.maven.apache.org/maven2/com/google/zxing/core/$zxing_version/core-$zxing_version.jar" -o "$zxing_jar"
fi
(cd "$out" && sha256sum --strict --check "../third-party/zxing/$zxing_version.sha256")
ort_version=1.22.0
mkdir -p "$out/onnxruntime"
if [[ -n "${ORT_AAR_FILE:-}" ]]; then
    cp "$ORT_AAR_FILE" "$out/onnxruntime/ort.aar"
else
    curl -fsSL --retry 3 --connect-timeout 10 --max-time 120 "https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/$ort_version/onnxruntime-android-$ort_version.aar" -o "$out/onnxruntime/ort.aar"
fi
(cd "$out/onnxruntime" && sha256sum --strict --check "../../third-party/onnxruntime/$ort_version.sha256")
unzip -p "$out/onnxruntime/ort.aar" classes.jar > "$out/onnxruntime/onnxruntime.jar"
shizuku_jars+=("$out/onnxruntime/onnxruntime.jar")
classpath="$ANDROID_JAR:$zxing_jar"
for jar in "${shizuku_jars[@]}"; do classpath="$classpath:$jar"; done
"$BUILD_TOOLS/aapt2" compile --dir src/main/res -o "$out/resources.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest src/main/AndroidManifest.xml \
    --java "$out" -o "$out/resources.apk" "$out/resources.zip"
mapfile -t sources < <(find src/main/java "$out" -name '*.java' \
    ! -name FreeformTestTransport.java ! -name DescriptionDownloadTransport.java | sort)
if [[ "${TEST_WINDOW_ENGINE:-0}" == 1 ]]; then
    [[ -z "${SIGNING_KEYSTORE:-}" ]] || { echo "Release signing is disabled in test builds." >&2; exit 1; }
    sources+=(tests/window-engine/FreeformTestTransport.java)
else
    sources+=(src/main/java/fr/neamar/kiss/freeform/FreeformTestTransport.java)
fi
if [[ "${TEST_DESCRIPTION_DOWNLOAD:-0}" == 1 ]]; then
    [[ -z "${SIGNING_KEYSTORE:-}" ]] || { echo "Release signing is disabled in test builds." >&2; exit 1; }
    sources+=(tests/description-download/DescriptionDownloadTransport.java)
else
    sources+=(src/main/java/za/co/edgeswitch/sidebar/DescriptionDownloadTransport.java)
fi
if [[ "${TEST_SPLIT_THAW:-0}" == 1 ]]; then
    [[ "${TEST_WINDOW_ENGINE:-0}" == 1 && -z "${SIGNING_KEYSTORE:-}" ]] || exit 1
    filtered=()
    for source in "${sources[@]}"; do
        [[ "$source" == src/main/java/za/co/edgeswitch/sidebar/NativeSplitRequest.java ]] || filtered+=("$source")
    done
    sources=("${filtered[@]}" tests/split-thaw/NativeSplitRequest.java)
fi
if [[ -n "${ECJ_JAR:-}" ]]; then
    java -jar "$ECJ_JAR" -source 8 -target 8 -nowarn -classpath "$classpath" -d "$out/java" "${sources[@]}"
else
    java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -classpath "$classpath" -d "$out/java" "${sources[@]}"
fi
mapfile -t classes < <(find "$out/java" -name '*.class' | sort)
"$BUILD_TOOLS/d8" --release --min-api 28 --lib "$ANDROID_JAR" --output "$out/dex" "${classes[@]}" "${shizuku_jars[@]}" "$zxing_jar"
python3 - "$out" <<'PY'
import pathlib, sys, zipfile, shutil
p = pathlib.Path(sys.argv[1])
shutil.copyfile(p/'resources.apk',p/'unsigned-unaligned.apk')
with zipfile.ZipFile(p/'unsigned-unaligned.apk','a',zipfile.ZIP_DEFLATED) as z:
    for dex in sorted((p/'dex').glob('classes*.dex')):
        entry = zipfile.ZipInfo(dex.name, (1980,1,1,0,0,0))
        entry.create_system = 3
        entry.external_attr = 0o100644 << 16
        z.writestr(entry, dex.read_bytes(), compress_type=zipfile.ZIP_STORED)
    with zipfile.ZipFile(p/'onnxruntime/ort.aar') as ort:
        for name in sorted(ort.namelist()):
            if name.startswith('jni/') and name.endswith('.so'):
                entry=zipfile.ZipInfo('lib/'+name[4:],(1980,1,1,0,0,0))
                entry.create_system=3;entry.external_attr=0o100644 <<16
                z.writestr(entry,ort.read(name),compress_type=zipfile.ZIP_STORED)
    entry=zipfile.ZipInfo('assets/edgeswitch-shell-presets-v1.bin',(1980,1,1,0,0,0))
    entry.create_system=3;entry.external_attr=0o100644 << 16
    z.writestr(entry,pathlib.Path('src/main/assets/edgeswitch-shell-presets-v1.bin').read_bytes())
    entry = zipfile.ZipInfo('assets/edgeswitch-releases.md', (1980,1,1,0,0,0))
    entry.create_system = 3
    entry.external_attr = 0o100644 << 16
    z.writestr(entry,pathlib.Path('RELEASES.md').read_bytes())
    entry = zipfile.ZipInfo('assets/edgeswitch-public-releases.md', (1980,1,1,0,0,0))
    entry.create_system = 3
    entry.external_attr = 0o100644 << 16
    z.writestr(entry,pathlib.Path('docs/public-release-history.md').read_bytes())
    for name in ('LICENSE','ThirdPartyNotices.txt'):
        entry=zipfile.ZipInfo('assets/licenses/onnxruntime-'+name,(1980,1,1,0,0,0))
        entry.create_system=3;entry.external_attr=0o100644 <<16
        z.writestr(entry,pathlib.Path('third-party/onnxruntime',name).read_bytes())
    dhizuku = zipfile.ZipInfo('assets/licenses/dhizuku-MIT.txt', (1980,1,1,0,0,0))
    dhizuku.create_system = 3
    dhizuku.external_attr = 0o100644 << 16
    z.writestr(dhizuku, pathlib.Path('third-party/dhizuku/LICENSE').read_bytes())
    notice = zipfile.ZipInfo('assets/licenses/shizuku-MIT.txt', (1980,1,1,0,0,0))
    notice.create_system = 3
    notice.external_attr = 0o100644 << 16
    z.writestr(notice, pathlib.Path('third-party/shizuku/LICENSE').read_bytes())
    zxing = zipfile.ZipInfo('assets/licenses/zxing-Apache-2.0.txt', (1980,1,1,0,0,0))
    zxing.create_system = 3
    zxing.external_attr = 0o100644 << 16
    z.writestr(zxing, pathlib.Path('third-party/zxing/LICENSE').read_bytes())
PY
"$BUILD_TOOLS/zipalign" -P 16 -f 4 "$out/unsigned-unaligned.apk" "$out/unsigned.apk"
if [[ -n "${SIGNING_KEYSTORE:-}" ]]; then
    : "${SIGNING_PASSWORD_FILE:?Set SIGNING_PASSWORD_FILE to a local secret file}"
    version=$(python3 -c 'import xml.etree.ElementTree as ET; print(ET.parse("src/main/AndroidManifest.xml").getroot().get("{http://schemas.android.com/apk/res/android}versionName"))')
    [[ "$version" =~ ^[0-9]+\.[0-9]+(\.[0-9]+)?$ ]]
    "$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "${SIGNING_ALIAS:-edgeswitch}" \
      --ks-pass "file:$SIGNING_PASSWORD_FILE" --out "$out/EdgeSwitch-${version}.apk" "$out/unsigned.apk"
    "$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$out/EdgeSwitch-${version}.apk"
fi

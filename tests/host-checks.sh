#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set the Android API 36 android.jar as for build.sh}"
role="$(mktemp -d)"; out="$role"
trap 'rm -rf "$role"' EXIT
compile() {
 if [[ -n ${ECJ_JAR:-} ]]; then java -jar "$ECJ_JAR" -source 8 -target 8 -nowarn -classpath "$ANDROID_JAR" -d "$out" "$@"
 else java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:-options -classpath "$ANDROID_JAR" -d "$out" "$@"; fi
}
src=src/main/java/za/co/edgeswitch/sidebar
compile "$src/HorizontalSimplePolicy.java" tests/HorizontalSimplePolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.HorizontalSimplePolicyTest
compile "$src/AppLockControlPolicy.java" tests/AppLockControlPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.AppLockControlPolicyTest
compile "$src/AppLockPasswordPolicy.java" tests/AppLockPasswordPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.AppLockPasswordPolicyTest
compile "$src/AppLockPreinstalledPolicy.java" tests/AppLockPreinstalledPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.AppLockPreinstalledPolicyTest
compile "$src/ReleaseLog.java" tests/ReleaseLogTest.java
java -cp "$out" za.co.edgeswitch.sidebar.ReleaseLogTest docs/public-release-history.md RELEASES.md
compile "$src/PanelProfileOrder.java" tests/PanelProfileOrderTest.java
java -cp "$out" za.co.edgeswitch.sidebar.PanelProfileOrderTest
compile "$src/RecentLaunchTime.java" tests/RecentLaunchTimeTest.java
java -cp "$out" za.co.edgeswitch.sidebar.RecentLaunchTimeTest
compile "$src"/{RecentSessionMatch,UsageSessions}.java tests/RecentSessionMatchTest.java
java -cp "$out" za.co.edgeswitch.sidebar.RecentSessionMatchTest
compile "$src/WebSearchPolicy.java" tests/WebSearchPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.WebSearchPolicyTest
compile "$src"/{AutoFreezePolicy,EnableCommand}.java tests/auto-freeze/PolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.PolicyTest
compile "$src/FreezeSelectionGesture.java" tests/auto-freeze/GestureTest.java
java -cp "$out" za.co.edgeswitch.sidebar.GestureTest
compile "$src"/{FreezerViewPolicy,PanelTones}.java tests/auto-freeze/ViewPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.ViewPolicyTest
compile "$src/FreezerSystemPolicy.java" tests/FreezerSystemPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.FreezerSystemPolicyTest
compile "$src/PackageChangePolicy.java" tests/PackageChangePolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.PackageChangePolicyTest
compile "$src/FreezeNotificationKeys.java" tests/auto-freeze/NotificationKeysTest.java
java -cp "$out" za.co.edgeswitch.sidebar.NotificationKeysTest
compile "$src/RecentTaskState.java" tests/RecentTaskStateTest.java
java -cp "$out" za.co.edgeswitch.sidebar.RecentTaskStateTest
compile "$src"/{RecentTaskState,GoogleCachePolicy}.java tests/auto-freeze/GoogleCachePolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.GoogleCachePolicyTest
compile "$src"/{RemovalUndo,AppOrder,RecentLimit,EnableCommand,SearchRank,SettingsSearch,ExpressiveMotion,HandlePosition,SearchSubmit,ContactSearchPolicy,TagRules,SidebarImePolicy,ReleasePolicy,UpdateAlertPolicy,UpdateTransferPolicy,SidebarGeometry}.java tests/{RemovalUndoTest,AppOrderTest,RecentLimitTest,EnableCommandTest,SearchRankTest,SettingsSearchTest,ExpressiveMotionTest,HandlePositionTest,SearchSubmitTest,ExtendedSearchTest,SidebarImeTest,ReleasePolicyTest,UpdateAlertPolicyTest,UpdateTransferPolicyTest}.java tests/landscape/SidebarGeometryTest.java
for t in RemovalUndo AppOrder RecentLimit EnableCommand SearchRank SettingsSearch ExpressiveMotion HandlePosition SearchSubmit ExtendedSearch SidebarIme ReleasePolicy UpdateAlertPolicy UpdateTransferPolicy SidebarGeometry; do java -cp "$out" "za.co.edgeswitch.sidebar.${t}Test"; done
compile $(find tests/router-host -name '*.java') "$src/SearchRank.java" "$src/SettingsSearch.java" "$src/SystemPages.java" tests/SettingsResolverTest.java tests/CatalogActions.java
java -cp "$out" za.co.edgeswitch.sidebar.SettingsResolverTest
java -cp "$out" za.co.edgeswitch.sidebar.CatalogActions verify
java -cp "$out" za.co.edgeswitch.sidebar.CatalogActions > "$out/actions.txt"
python3 - "$out/actions.txt" src/main/AndroidManifest.xml <<'PY2'
import pathlib, sys, xml.etree.ElementTree as ET
actions=set(pathlib.Path(sys.argv[1]).read_text().splitlines())
manifest={n.attrib['{http://schemas.android.com/apk/res/android}name']
          for n in ET.parse(sys.argv[2]).findall('./queries/intent/action')}
assert actions <= manifest, f'Missing package visibility actions: {actions-manifest}'
print(f'All {len(actions)} Settings routes have package-visibility declarations.')
PY2
out="$out/flags"; mkdir "$out"
compile tests/router-host/android/content/pm/{PackageManager,ActivityInfo,ApplicationInfo,ResolveInfo}.java $(find tests/host -name '*.java') "$src/AppLaunch.java" "$src/AppOrder.java" "$src/RecentLaunchTime.java" "$src/RecentLimit.java" tests/LaunchFlagsTest.java
java -cp "$out" za.co.edgeswitch.sidebar.LaunchFlagsTest
native=src/main/java/fr/neamar/kiss/freeform
compile "$native/FreeformTaskPolicy.java" "$native/ActionTaskPolicy.java" tests/ActionTaskPolicyTest.java
java -cp "$out" fr.neamar.kiss.freeform.ActionTaskPolicyTest
compile "$native/FloatingLaunchOrigin.java" tests/FloatingLaunchOriginTest.java
java -cp "$out" fr.neamar.kiss.freeform.FloatingLaunchOriginTest

bash tests/contact-index/host.sh
if [[ -f tests/FreeformRefreshPolicyTest.java ]]; then
    compile "$native/FreeformRefreshPolicy.java" tests/FreeformRefreshPolicyTest.java
    java -cp "$out" fr.neamar.kiss.freeform.FreeformRefreshPolicyTest
fi
compile "$src/HomeDismiss.java" tests/HomeDismissTest.java
java -cp "$out" za.co.edgeswitch.sidebar.HomeDismissTest
compile "$src/LauncherSearchSession.java" tests/LauncherSearchSessionTest.java
java -cp "$out" za.co.edgeswitch.sidebar.LauncherSearchSessionTest
compile "$src/PixelSwipePolicy.java" tests/PixelSwipePolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.PixelSwipePolicyTest
compile "$native/MiniatureVisibilityPolicy.java" tests/window-engine/MiniatureVisibilityPolicyTest.java
java -cp "$out" fr.neamar.kiss.freeform.MiniatureVisibilityPolicyTest
compile "$src/SearchRank.java" "$src/SplitPickerPolicy.java" tests/SplitPickerPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.SplitPickerPolicyTest
compile "$src/SidebarPlacement.java" tests/SidebarPlacementTest.java
java -cp "$out" za.co.edgeswitch.sidebar.SidebarPlacementTest
compile "$src/ShortcutMenuPolicy.java" tests/ShortcutMenuPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.ShortcutMenuPolicyTest
compile "$src/ExpressiveMotion.java" "$src/PanelEntrance.java" "$src/PanelMotion.java" "$src/SidebarIdle.java" "$src/PanelRefreshPolicy.java" "$src/PanelTones.java" tests/PanelAppearanceTest.java
java -cp "$out" za.co.edgeswitch.sidebar.PanelAppearanceTest
compile "$src/PanelPackageState.java" tests/PanelPackageStateTest.java
java -cp "$out" za.co.edgeswitch.sidebar.PanelPackageStateTest
compile "$src"/{AppearanceSpec,PanelTones}.java tests/AppearanceSpecTest.java
java -cp "$out" za.co.edgeswitch.sidebar.AppearanceSpecTest
compile "$src/PickerAppFilter.java" tests/PickerAppFilterTest.java
java -cp "$out" za.co.edgeswitch.sidebar.PickerAppFilterTest
compile "$src"/{PickerAppFilter,DescriptionStores}.java tests/DescriptionStoresTest.java
java -cp "$out" za.co.edgeswitch.sidebar.DescriptionStoresTest
compile "$src/SidebarRecoveryPolicy.java" tests/SidebarRecoveryPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.SidebarRecoveryPolicyTest

compile "$src/WatchdogExitPolicy.java" tests/WatchdogExitPolicyTest.java
java -cp "$out" za.co.edgeswitch.sidebar.WatchdogExitPolicyTest

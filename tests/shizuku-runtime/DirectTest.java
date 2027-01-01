package za.co.edgeswitch.shizukutest;
import java.util.*;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DirectTest extends Instrumentation {
    private static final String EDGE="za.co.edgeswitch.sidebar";
    private static final String FIXTURE="za.co.edgeswitch.testfixture";
    private static final String MANAGER="moe.shizuku.privileged.api";
    private static final String FIXTURE_ACTION="Edge Test App opened";
    private UiAutomation ui;
    private SharedPreferences prefs;
    private String shortcutPhase;
    private boolean argsNotificationPreviews,swipeUpTest,threePanelModesTest,cardRunningTest,floatingCardsTest,embeddedEngineTest;
    private boolean profileFramesTest,openPackageStateTest,idleFrameProfileTest,denseCardTabSwipeTest;
    private int denseCardMode=-1;
    private final java.util.concurrent.atomic.AtomicLong denseStepAt=new java.util.concurrent.atomic.AtomicLong();
    private volatile String denseStep="setup";
    private int profileRepeats=1;
    private boolean profileShortcutRows;
    private boolean keyboardLaunchTest,publisherShortcutTest,panelPerformanceTest,iconSizingTest,strictIconSizing,panelTabSwipeTest;
    private boolean systemAutoFreezeTest,freezerManyAppsTest,autoEnrollTest,autoEnrollCatchup,independentEnrollTest,accessibilityKeepAliveTest,accessibilityRebindDiagnostic,accessibilityRuleTest,accessibilityAutoFreezeTest,accessibilityManualUiTest,accessibilityStagedLossTest,accessibilityRestartTest,accessibilityRestartRevokedTest;
    private boolean accessibilityDemandTest,accessibilityToolboxTest,coldManagerBinderTest,coldDemandTest,legacyWarmDemand;
    private String accessibilityToolboxPhase;
    private boolean freezePauseTest,ruleConflictsTest,barcodeScannerTest,handleSwipeTest,pinnedFoldersTest,freezeReliabilityTest,rootEngineTest;
    private boolean idleAuditTest,quickFreezerLockTest,passiveRuleBudgetTest,browserTest,rulesTest,bluetoothTest,bluetoothManyApps,appShortcutsTest,sleepRadiosTest,keepDataSleepTest,searchPriorityTest;
    private static final String BROWSER="za.co.edgeswitch.filehandler";

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        coldManagerBinderTest=args!=null&&"true".equals(args.getString("coldManagerBinderTest"));
        coldDemandTest=args!=null&&"true".equals(args.getString("coldDemandTest"));
        legacyWarmDemand=args!=null&&"true".equals(args.getString("legacyWarmDemand"));
        accessibilityDemandTest=args!=null&&"true".equals(args.getString("accessibilityDemandTest"));
        accessibilityToolboxTest=args!=null&&"true".equals(args.getString("accessibilityToolboxTest"));
        accessibilityToolboxPhase=args==null?null:args.getString("accessibilityToolboxPhase");
        accessibilityKeepAliveTest=args!=null&&"true".equals(args.getString("accessibilityKeepAliveTest"));
        accessibilityRebindDiagnostic=args!=null&&"true".equals(args.getString("accessibilityRebindDiagnostic"));
        accessibilityRuleTest=args!=null&&"true".equals(args.getString("accessibilityRuleTest"));
        accessibilityAutoFreezeTest=args!=null&&"true".equals(args.getString("accessibilityAutoFreezeTest"));
        accessibilityManualUiTest=args!=null&&"true".equals(args.getString("accessibilityManualUiTest"));
        accessibilityStagedLossTest=args!=null&&"true".equals(args.getString("accessibilityStagedLossTest"));
        accessibilityRestartTest=args!=null&&"true".equals(args.getString("accessibilityRestartTest"));
        accessibilityRestartRevokedTest=args!=null&&"true".equals(args.getString("accessibilityRestartRevokedTest"));
        argsNotificationPreviews=args!=null&&"true".equals(args.getString("notificationPreviewsTest"));
        profileFramesTest=args!=null&&"true".equals(args.getString("profileFramesTest"));
        profileShortcutRows=args!=null&&"true".equals(args.getString("profileShortcutRows"));
        if(args!=null){try{profileRepeats=Math.max(1,Math.min(3,Integer.parseInt(args.getString("profileRepeats","1"))));}catch(NumberFormatException ignored){}}
        openPackageStateTest=args!=null&&"true".equals(args.getString("openPackageStateTest"));
        idleFrameProfileTest=args!=null&&"true".equals(args.getString("idleFrameProfileTest"));
        panelPerformanceTest=args!=null&&"true".equals(args.getString("panelPerformanceTest"));
        panelTabSwipeTest=args!=null&&"true".equals(args.getString("panelTabSwipeTest"));
        denseCardTabSwipeTest=args!=null&&"true".equals(args.getString("denseCardTabSwipeTest"));
        if(denseCardTabSwipeTest&&args.getString("denseCardMode")!=null){
            denseCardMode=Integer.parseInt(args.getString("denseCardMode"));
            if(denseCardMode < -1||denseCardMode>2)throw new IllegalArgumentException("denseCardMode");
        }
        iconSizingTest=args!=null&&"true".equals(args.getString("iconSizingTest"));
        strictIconSizing=args!=null&&"true".equals(args.getString("strictIconSizing"));
        keyboardLaunchTest=args!=null&&"true".equals(args.getString("keyboardLaunchTest"));
        publisherShortcutTest=args!=null&&"true".equals(args.getString("publisherShortcutTest"));
        embeddedEngineTest=args!=null&&"true".equals(args.getString("embeddedEngineTest"));
        rootEngineTest=args!=null&&"true".equals(args.getString("rootEngineTest"));
        threePanelModesTest=args!=null&&"true".equals(args.getString("threePanelModesTest"));
        cardRunningTest=args!=null&&"true".equals(args.getString("cardRunningTest"));
        floatingCardsTest=args!=null&&"true".equals(args.getString("floatingCardsTest"));
        swipeUpTest=args!=null&&"true".equals(args.getString("swipeUpTest"));
        pinnedFoldersTest=args!=null&&"true".equals(args.getString("pinnedFoldersTest"));
        handleSwipeTest=args!=null&&"true".equals(args.getString("handleSwipeTest"));
        barcodeScannerTest=args!=null&&"true".equals(args.getString("barcodeScannerTest"));
        ruleConflictsTest=args!=null&&"true".equals(args.getString("ruleConflictsTest"));
        freezePauseTest=args!=null&&"true".equals(args.getString("freezePauseTest"));
        freezerManyAppsTest=args!=null&&"true".equals(args.getString("freezerManyAppsTest"));
        autoEnrollTest=args!=null&&"true".equals(args.getString("autoEnrollTest"));
        systemAutoFreezeTest=args!=null&&"true".equals(args.getString("systemAutoFreezeTest"));
        autoEnrollCatchup=args!=null&&"true".equals(args.getString("autoEnrollCatchup"));
        independentEnrollTest=args!=null&&"true".equals(args.getString("independentEnrollTest"));
        freezeReliabilityTest=args!=null&&"true".equals(args.getString("freezeReliabilityTest"));
        smartFeaturesTest=args!=null&&"true".equals(args.getString("smartFeaturesTest"));
        batteryOptimizationTest=args!=null&&"true".equals(args.getString("batteryOptimizationTest"));
        defaultBrowserHandoff=args!=null&&"true".equals(args.getString("defaultBrowserHandoff"));
        handoffRulesTest=args!=null&&"true".equals(args.getString("handoffRulesTest"));
        autoSiteTest=args!=null&&"true".equals(args.getString("autoSiteTest"));
        useOnceTest=args!=null&&"true".equals(args.getString("useOnceTest"));
        browserTest=args!=null&&"true".equals(args.getString("browserTest"));
        rulesTest=args!=null&&"true".equals(args.getString("rulesTest"));
        passiveRuleBudgetTest=args!=null&&"true".equals(args.getString("passiveRuleBudgetTest"));
        quickFreezerLockTest=args!=null&&"true".equals(args.getString("quickFreezerLockTest"));
        idleAuditTest=args!=null&&"true".equals(args.getString("idleAuditTest"));
        ruleDiagnosticsTest=args!=null&&"true".equals(args.getString("ruleDiagnosticsTest"));
        bluetoothTest=args!=null&&"true".equals(args.getString("bluetoothTest"));
        bluetoothManyApps=args!=null&&"true".equals(args.getString("bluetoothManyApps"));
        appShortcutsTest=args!=null&&"true".equals(args.getString("appShortcutsTest"));
        sleepRadiosTest=args!=null&&"true".equals(args.getString("sleepRadiosTest"));
        keepDataSleepTest=args!=null&&"true".equals(args.getString("keepDataSleepTest"));
        searchPriorityTest=args!=null&&"true".equals(args.getString("searchPriorityTest"));
        shortcutPhase=args==null?null:args.getString("shortcutPhase");
        start();
    }

    @Override public void onStart() {
        Bundle out = new Bundle();
        try {
            if(coldManagerBinderTest){
                ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
                verifyColdManagerBinder();
                out.putString("stream","\nPASS: actual cold authorized manager and warm production user-service binder.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if("report".equals(accessibilityToolboxPhase)||"preflight".equals(accessibilityToolboxPhase)||"edit".equals(accessibilityToolboxPhase)||"remove".equals(accessibilityToolboxPhase)||"verify-removed".equals(accessibilityToolboxPhase)){
                android.content.Context c=getTargetContext();
                Class<?> keep=c.getClassLoader().loadClass(EDGE+".AccessibilityKeepAlive");
                status("ACTUAL TOOLBOX PERSISTED RULE DIAGNOSTIC "+c.getSharedPreferences("enable_rule_last_run",0).getString(TOOLBOX,"<no recorded rule>"));
                status("ACTUAL TOOLBOX SAVED RULE "+c.getSharedPreferences("launch_enable_rules",0).getString(TOOLBOX,"<absent>"));
                status("ACTUAL TOOLBOX EXACT SAVED RECENT "+c.getSharedPreferences("sidebar",0).getString("recent","").contains(TOOLBOX_ROUTE));
                status("ACTUAL TOOLBOX POST-FAILURE KEEP ALIVE "+keepDiagnostic(keep,c).replace('\n','|'));
                String raw=c.getSharedPreferences("launch_enable_rules",0).getString(TOOLBOX,"");
                if(!"report".equals(accessibilityToolboxPhase)){
                    require(BROWSER.equals(c.getSharedPreferences("launch_enable_rules",0).getString(FIXTURE,"")),"Unrelated ordinary helper rule changed or disappeared");
                    if("verify-removed".equals(accessibilityToolboxPhase)){
                        require(raw.isEmpty(),"Removed accessibility rule survived confirmed disk removal");
                        status("PASS: actual accessibility rule removal persisted across process restart; unrelated ordinary helper intact.");
                    }else{
                        boolean remove="remove".equals(accessibilityToolboxPhase);
                        String expected="@access "+(remove?"off ":"on ")+TOOLBOX_SERVICE;
                        require(raw.startsWith(expected)&&raw.endsWith("c2hvcnRjdXQ6c2VsZWN0X3RleHRfb25fc2NyZWVu"),"Exact selected scope/action not persisted across process restart: "+raw);
                        if("preflight".equals(accessibilityToolboxPhase))status("PASS: confirmed UI accessibility rule persists after fresh process creation, exact route and ordinary helper unchanged.");
                        else {
                            Class<?> rules=c.getClassLoader().loadClass(EDGE+".EnableRules");
                            require(Boolean.FALSE.equals(invokeKeepAlive(rules,"saveIfUnchanged",new Class<?>[]{android.content.Context.class,String.class,String.class,List.class,boolean.class,List.class},c,TOOLBOX,"",Collections.emptyList(),false,Collections.emptyList())),"Stale editor bypassed conflict guard");
                            require(raw.equals(c.getSharedPreferences("launch_enable_rules",0).getString(TOOLBOX,"")),"Stale edit changed previous rule");
                            if(!remove)verifyFailedDurableToolboxSave(c,rules,keep,raw);
                            ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
                            editActualToolboxRule(c,remove?0:2,remove);
                            status(remove?"PASS: actual UI remove confirmed after background checked commit.":"PASS: actual UI edit confirmed after background checked commit; stale editor rejected.");
                        }
                    }
                }
                out.putString("stream","\nPASS: selected native rule persistence diagnostic phase.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            ui=(rulesTest||accessibilityKeepAliveTest||passiveRuleBudgetTest||idleAuditTest)?getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES):getUiAutomation();
            if(idleAuditTest){
                verifyIdleAudit();
                out.putString("stream","\nPASS: actual idle service subscriptions and synthetic event-burst report-write audit.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(independentEnrollTest){
                verifyIndependentEnroll();
                out.putString("stream","\nPASS: independent auto-lock and auto-freezer switches observed real new installations with neither, either or both features enabled.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(autoEnrollCatchup){
                verifyAutoEnrollCatchup();
                out.putString("stream","\nPASS: process-restart catch-up retained prior choices, enrolled a missed install and left it enabled.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(iconSizingTest){
                prefs=getTargetContext().getSharedPreferences("sidebar",0);
                verifyIconSizing();
                out.putString("stream","\nPASS: actual panel icon sizing measurements in Full, Compact and Simple.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(denseCardTabSwipeTest){
                prefs=getTargetContext().getSharedPreferences("sidebar",0);
                verifyDenseCardTabSwipes();
                out.putString("stream","\nPASS: actual dense Recents card body tab swipes, green close, scroll, tap, long press and child controls.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(panelTabSwipeTest){
                prefs=getTargetContext().getSharedPreferences("sidebar",0);
                verifyPanelTabSwipes();
                out.putString("stream","\nPASS: real sparse floating panel blank-body tab swipes, card and scroll isolation.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(openPackageStateTest){
                prefs=getTargetContext().getSharedPreferences("sidebar",0);
                verifyOpenPackageState();
                out.putString("stream","\nPASS: open package state updates, frozen filter, scroll continuity and authoritative native launch.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(idleFrameProfileTest){
                prefs=getTargetContext().getSharedPreferences("sidebar",0);
                verifyPanelFrameProfile(true);
                out.putString("stream","\nPASS: closed panel canceled active entrance callbacks and settled idle CPU/memory was measured.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(profileFramesTest){
                prefs=getTargetContext().getSharedPreferences("sidebar",0);
                verifyPanelFrameProfile(false);
                out.putString("stream","\nPASS: real animated floating panel, scroll, tab and launch frame profile across Full Compact Simple.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(panelPerformanceTest){
                prefs=getTargetContext().getSharedPreferences("sidebar",0);
                verifyPanelPerformance();
                out.putString("stream","\nPASS: actual floating panel stress with 1000 launch and 1000 web history entries.\n");
                finish(Activity.RESULT_OK,out);return;
            }
            if(keyboardLaunchTest){
                prefs=getTargetContext().getSharedPreferences("sidebar",0);
                verifyKeyboardOnLaunch();
                out.putString("stream","\nPASS: actual handle keyboard launch across Full, Compact and Simple.\n");
                finish(Activity.RESULT_OK,out);
                return;
            }
            if(searchPriorityTest){
                verifySearchPriority();
                out.putString("stream","\nPASS: first-letter history and normal fuzzy search in the panel.\n");
                finish(Activity.RESULT_OK,out);
                return;
            }
            if(argsNotificationPreviews){
                prefs=getTargetContext().getSharedPreferences("sidebar",0);
                verifyPanelNotificationPreviews();
                out.putString("stream","\nPASS: notification preview access, badges, app isolation, and Compact and Full modes.\n");
                finish(Activity.RESULT_OK,out);
                return;
            }
            Class<?> bridge=getTargetContext().getClassLoader().loadClass("rikka.shizuku.Shizuku");
            prefs=getTargetContext().getSharedPreferences("sidebar",0);
            if(shortcutPhase==null)prefs.edit().remove("root_app_enable").remove("enable_shizuku").commit();
            if("capture".equals(shortcutPhase)){
                captureDynamicShortcut();
                out.putString("stream","\nPASS: capture phase completed.\n");
                finish(Activity.RESULT_OK,out);
                return;
            }
            long end=SystemClock.elapsedRealtime()+90000;
            int uid=-1;
            do{
                if((Boolean)bridge.getMethod("pingBinder").invoke(null)){
                    uid=(Integer)bridge.getMethod("getUid").invoke(null);
                    if(uid>=0)break;
                }
                SystemClock.sleep(250);
            }while(SystemClock.elapsedRealtime()<end);
            require(uid==(rootEngineTest?0:2000),"Unexpected engine UID "+uid);

            status("EdgeSwitch received Shizuku binder with UID "+uid+".");
            if(shortcutPhase!=null){
                require(prefs.getBoolean("enable_shizuku",false),"Saved Shizuku choice missing");
                if("replay".equals(shortcutPhase))replayDynamicShortcut();
                else throw new AssertionError("Unknown test phase "+shortcutPhase);
                out.putString("stream","\nPASS: "+shortcutPhase+" phase completed.\n");
                finish(Activity.RESULT_OK,out);
                return;
            }
            if(embeddedEngineTest){
                Class<?> provider=getTargetContext().getClassLoader().loadClass(EDGE+".EmbeddedShizukuProvider");
                require(Boolean.TRUE.equals(provider.getMethod("isEmbedded").invoke(null)),"Expected the built-in server, not an external binder");
                String managerPid=shell("pidof "+EDGE+":engine").trim();
                require(!managerPid.isEmpty()&&!managerPid.equals(String.valueOf(android.os.Process.myPid())),"Manager and legacy client must be distinct processes");
                require(!shell("pm list packages").contains("package:"+MANAGER),"External Shizuku or companion is installed in own-only test");
                require((Integer)bridge.getMethod("checkSelfPermission").invoke(null)==PackageManager.PERMISSION_GRANTED,"Built-in manager was not authorized");
                status("PASS: EdgeSwitch received its own built-in engine binder after explicit activation, with no external manager.");
            }else if(batteryOptimizationTest)verifyBatteryWithoutAccess(bridge);
            checkDisabled();
            Activity first=openEnable();
            AtomicBoolean clicked=new AtomicBoolean(false);
            runOnMainSync(() -> {
                View button=findText(first.getWindow().getDecorView(),"Allow one-tap enable with Shizuku");
                if (button!=null) clicked.set(button.performClick());
            });
            require(clicked.get(),"Shizuku button not found or did not click");
            if ((Integer)bridge.getMethod("checkSelfPermission").invoke(null)!=PackageManager.PERMISSION_GRANTED)
                clickGrantOrFail();
            assertOpened("first");
            String disabled=shell("pm disable-user --user 0 "+FIXTURE);
            require(disabled.contains("disabled-user"),"Fixture could not be disabled again");
            checkDisabled();
            Activity automatic=openEnable();
            runOnMainSync(()->{
                ViewGroup content=automatic.findViewById(android.R.id.content);
                require(content==null||content.getChildCount()==0,
                        "Saved Shizuku launch attached a chooser screen");
            });
            status("Verified the second launch never attached a chooser.");
            assertOpened("second");
            if(accessibilityToolboxTest)verifyAccessibilityToolbox();
            else if(accessibilityDemandTest)verifyAccessibilityDemand();
            else if(accessibilityKeepAliveTest)verifyAccessibilityKeepAlive();
            if(browserTest)verifyFrozenSearchBrowser();
            if(autoSiteTest){
                verifyAutomaticSiteRoute();
                // The previous release exercised the preview UI. Run it separately
                // from this end-to-end handoff scenario to avoid competing windows.
                if(!handoffRulesTest)verifyWebLinkTester();
            }
            if(handoffRulesTest){verifyHandoffRules();verifyMailHandoff();}
            if(defaultBrowserHandoff)verifyDefaultBrowserHandoff();
            java.util.List<String> failures=new java.util.ArrayList<>();
            if(smartFeaturesTest){
                if(batteryOptimizationTest)featureCheck("Battery optimization",this::verifyBatteryOptimization,failures);
                featureCheck("Scoped search",this::verifySmartSearch,failures);
                featureCheck("Helper suggestions",this::verifyHelperSuggestions,failures);
            }else if(batteryOptimizationTest)verifyBatteryOptimization();
            if(ruleConflictsTest)featureCheck("Rule conflicts",this::verifyRuleConflicts,failures);
            if(swipeUpTest)featureCheck("Swipe up actions",this::verifySwipeUpActions,failures);
            if(barcodeScannerTest)featureCheck("Handle scanner",this::verifyBarcodeScanner,failures);
            if(freezePauseTest)featureCheck("Freeze pause",this::verifyFreezePause,failures);
            if(freezePauseTest)featureCheck("Instant app freeze",this::verifyInstantFreeze,failures);
            if(systemAutoFreezeTest)featureCheck("Actual timed system Auto Freeze",this::verifySystemAutoFreeze,failures);
            if(freezerManyAppsTest)featureCheck("Large freezer list",this::verifyLargeFreezer,failures);
            if(autoEnrollTest)featureCheck("New app freezer enrollment",this::verifyAutoEnroll,failures);
            if(freezeReliabilityTest)featureCheck("Real manual and bulk Freezer",this::verifyFreezeReliability,failures);
            if(handleSwipeTest)featureCheck("Handle swipe",this::verifyHandleSwipe,failures);
            if(pinnedFoldersTest)featureCheck("Pinned folders",this::verifyPinnedFolders,failures);
            if(publisherShortcutTest)featureCheck("Actual publisher shortcuts",this::verifyPublisherShortcuts,failures);
            if(threePanelModesTest)featureCheck("Three panel modes",this::verifyThreePanelModes,failures);
            if(threePanelModesTest&&!cardRunningTest&&android.os.Build.VERSION.SDK_INT<35)
                featureCheck("Real card scrolling on Android 14",this::verifyScrollAllModes,failures);
            if(cardRunningTest)featureCheck("Card styles and running controls",this::verifyCardRunning,failures);
            if(floatingCardsTest)featureCheck("Floating separate cards",this::verifyFloatingCards,failures);
            if(swipeUpTest)featureCheck("Expanded swipe-up native controls",this::verifyExpandedSwipeUpActions,failures);
            require(failures.isEmpty(),String.join("\n",failures));
            if(useOnceTest)verifyUseOnce();
            if(rulesTest)verifyEnableRule();
            if(passiveRuleBudgetTest)verifyPassiveRulesAndIdle();
            if(quickFreezerLockTest)verifyQuickFreezerLock();
            if(bluetoothTest)verifyBluetoothRules();
            if(appShortcutsTest)verifyAppShortcuts();
            if(keepDataSleepTest)verifyKeepDataSleep();else if(sleepRadiosTest)verifySleepRadios();
            String result="PASS: "+(rootEngineTest?"root engine":"non-root Shizuku")+" enabled and opened the exact disabled app on first use and on the next tap.";
            status(result);
            out.putString("stream","\n"+result+"\n");
            finish(Activity.RESULT_OK,out);
        } catch (Throwable t) {
            android.util.Log.e("EdgeSwitchDirect","Shizuku end-to-end failure",t);
            out.putString("stream","\nFAIL: "+ t + "\n"+android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED,out);
        }
    }

    private interface FeatureCheck { void run() throws Exception; }
    private void featureCheck(String name,FeatureCheck task,java.util.List<String> failures){
        try{task.run();}
        catch(Exception|AssertionError e){
            String summary=name+": "+e;
            status(summary+"\n"+android.util.Log.getStackTraceString(e)+"\n"+summarize(ui.getRootInActiveWindow(),0));
            failures.add(summary);
        }finally{
            try{
                shell("input keyevent KEYCODE_HOME");
                awaitRadio("panel dismissed before next regression",()->!smartPanelVisible(),8000);
                SystemClock.sleep(850);
            }catch(Exception|AssertionError e){failures.add("Could not return Home: "+e);}
        }
    }

    private void verifySearchPriority() throws Exception{
        android.content.Context c=getTargetContext();
        c.getSharedPreferences("sidebar",0).edit().putBoolean("archive_phone_searches",true)
                .putBoolean("archive_web_searches",true).commit();
        ClassLoader loader=c.getClassLoader();
        Class<?> archive=loader.loadClass(EDGE+".SearchArchive");
        Class<?> engine=loader.loadClass(EDGE+".WebSearchPolicy$Engine");
        Object google=java.util.Arrays.stream(engine.getEnumConstants())
                .filter(e->((Enum<?>)e).name().equals("GOOGLE")).findFirst().orElseThrow();
        java.lang.reflect.Method save=archive.getDeclaredMethod("save",android.content.Context.class,engine,CharSequence.class,long.class);
        save.setAccessible(true);
        save.invoke(null,c,null,"ezolderphone",100L);
        save.invoke(null,c,google,"eznewestweb",200L);
        save.invoke(null,c,null,"not starting with e",300L);
        save.invoke(null,c,null,"edge test app troubleshooting",150L);
        java.lang.reflect.Method match=archive.getDeclaredMethod("match",android.content.Context.class,String.class,android.os.CancellationSignal.class);
        match.setAccessible(true);
        awaitRadio("test searches seeded",()->{
            try{return ((java.util.List<?>)match.invoke(null,c,"e",new android.os.CancellationSignal())).size()==3;}
            catch(Exception fail){throw new AssertionError(fail);}
        },8000);
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("wm dismiss-keyguard");
        startActivitySync(new Intent(EDGE+".action.OPEN_SEARCH").setComponent(new ComponentName(EDGE,EDGE+".OpenSearchActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        awaitRadio("overlay search",()->{
            AtomicBoolean shown=new AtomicBoolean(false);
            runOnMainSync(()->shown.set(searchField()!=null));
            return shown.get();
        },10000);
        setSearch("e");
        awaitRadio("history first, newest web before older phone, then local apps",
                ()->{java.util.List<String> labels=resultNames();
                    return labels.size()>=4&&labels.get(0).equals("eznewestweb")
                            &&labels.get(1).equals("edge test app troubleshooting")
                            &&labels.get(2).equals("ezolderphone")&&labels.contains("Edge Test App")
                            &&!labels.contains("not starting with e");},15000);
        setSearch("ed");
        awaitRadio("second letter restores standard results",()->{
            java.util.List<String> labels=resultNames();
            int app=labels.indexOf("Edge Test App"), old=labels.indexOf("edge test app troubleshooting");
            return app>=0&&old>app&&!labels.contains("eznewestweb")&&!labels.contains("ezolderphone");
        },12000);
        setSearch("edge tset app");
        awaitRadio("normal fuzzy still finds the fixture",()->resultNames().contains("Edge Test App"),12000);
        setSearch("e");
        awaitRadio("one-letter ordering restored after editing",
                ()->{java.util.List<String> labels=resultNames();return !labels.isEmpty()&&labels.get(0).equals("eznewestweb");},12000);
        status("PASS: Android panel ranks requested history on one letter, restores regular ranking on two, and finds a typo.");
        require(panelPositions(false,false),"Default search bar and buttons are not in their original positions");
        c.getSharedPreferences("sidebar",0).edit().putBoolean("panel_search_bottom_up",true).apply();
        awaitRadio("reverse only kept controls in their places",()->panelPositions(false,false)
                &&bestIsAtEnd("eznewestweb"),12000);
        c.getSharedPreferences("sidebar",0).edit().putBoolean("panel_search_bar_bottom",true).apply();
        awaitRadio("search moved below the list, buttons stayed below",()->panelPositions(true,false)
                &&bestIsAtEnd("eznewestweb"),12000);
        c.getSharedPreferences("sidebar",0).edit().putBoolean("panel_bottom_buttons_top",true).apply();
        awaitRadio("buttons above list with search below",()->panelPositions(true,true)
                &&bestIsAtEnd("eznewestweb"),12000);
        c.getSharedPreferences("sidebar",0).edit().putBoolean("panel_search_bottom_up",false).apply();
        awaitRadio("top-to-bottom restored without moving controls",()->{
            java.util.List<String> labels=resultNames();
            return panelPositions(true,true)&&labels.size()>3&&labels.get(0).equals("eznewestweb");
        },12000);
        c.getSharedPreferences("sidebar",0).edit().putBoolean("panel_search_bottom_up",true).apply();
        awaitRadio("reverse restored",()->bestIsAtEnd("eznewestweb"),12000);
        setSearch("edge test app");
        awaitRadio("exact app ranked nearest bottom",()->bestIsAtEnd("Edge Test App"),12000);
        runOnMainSync(()->searchField().onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH));
        awaitRadio("keyboard launched the top-ranked app in bottom-up mode",()->{
            try{return shell("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity'").contains(FIXTURE);}
            catch(Exception e){throw new AssertionError(e);}
        },12000);
        status("PASS: panel layout settings are independent, and Enter opens the best result at either edge.");
    }
    private boolean bestIsAtEnd(String label){
        java.util.List<String> rows=resultNames();
        return rows.size()>1&&rows.get(rows.size()-1).equals(label);
    }
    private boolean panelPositions(boolean searchBottom,boolean buttonsTop){
        AtomicBoolean match=new AtomicBoolean(false);
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                android.widget.EditText edit=findSearch(root);
                if(edit==null)continue;
                android.widget.ListView list=panelList(root);
                View close=findText(root,"Close");
                if(list==null||close==null||list.getHeight()<=0||edit.getHeight()<=0)continue;
                int[] p=new int[2];list.getLocationOnScreen(p);int start=p[1],end=start+list.getHeight();
                edit.getLocationOnScreen(p);boolean searchCorrect=searchBottom?p[1]>=end:p[1]<start;
                close.getLocationOnScreen(p);boolean buttonsCorrect=buttonsTop?p[1]<start:p[1]>=end;
                match.set(searchCorrect&&buttonsCorrect);
            }
        });
        return match.get();
    }

    private android.widget.EditText searchField(){
        for(View view:android.view.inspector.WindowInspector.getGlobalWindowViews()){
            android.widget.EditText edit=findSearch(view);
            if(edit!=null)return edit;
        }
        return null;
    }
    private android.widget.EditText findSearch(View view){
        if(view instanceof android.widget.EditText&&("Search phone".equals(String.valueOf(((android.widget.EditText)view).getHint()))||"Search apps".equals(String.valueOf(((android.widget.EditText)view).getHint()))))
            return (android.widget.EditText)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            android.widget.EditText edit=findSearch(((ViewGroup)view).getChildAt(i));
            if(edit!=null)return edit;
        }
        return null;
    }
    private android.widget.ListView panelList(View view){
        if(view instanceof android.widget.ListView&&view.getVisibility()==View.VISIBLE)return (android.widget.ListView)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            android.widget.ListView list=panelList(((ViewGroup)view).getChildAt(i));
            if(list!=null)return list;
        }
        return null;
    }
    private void setSearch(String query){
        // A launcher transition can dismiss the just-observed old panel before
        // this UI thread action. Reopen the genuine panel once, and require
        // the new view to actually receive the full query.
        for(int attempt=0;attempt<2;attempt++){
            AtomicBoolean applied=new AtomicBoolean(false);
            long deadline=SystemClock.elapsedRealtime()+5000;
            do{
                runOnMainSync(()->{
                    android.widget.EditText edit=searchField();
                    if(edit==null||!edit.isAttachedToWindow())return;
                    edit.setText(query);
                    edit.setSelection(query.length());
                    applied.set(query.contentEquals(edit.getText()));
                });
                if(applied.get())return;
                SystemClock.sleep(150);
            }while(SystemClock.elapsedRealtime()<deadline);
            if(attempt==0)try{openSmartPanel();}catch(Exception e){throw new AssertionError("Search panel could not reopen",e);}
        }
        require(false,"Panel search field missing after real reopen");
    }
    private java.util.List<String> resultNames(){
        java.util.List<String> labels=new java.util.ArrayList<>();
        runOnMainSync(()->{
            for(View window:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(window)==null)continue;
                android.widget.ListView list=panelList(window);
                if(list==null||list.getAdapter()==null)continue;
                for(int i=0;i<list.getCount();i++){
                    Object row=list.getItemAtPosition(i);
                    try{
                        java.lang.reflect.Field label=row.getClass().getDeclaredField("label");
                        label.setAccessible(true);
                        labels.add((String)label.get(row));
                    }catch(ReflectiveOperationException fail){throw new AssertionError(fail);}
                }
                break;
            }
        });
        return labels;
    }

    private void verifyKeepDataSleep()throws Exception{
        android.content.Context c=getTargetContext();
        android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
        android.bluetooth.BluetoothAdapter bt=c.getSystemService(android.bluetooth.BluetoothManager.class).getAdapter();
        int sub=android.telephony.SubscriptionManager.getDefaultDataSubscriptionId();
        require(sub>=0,"Fixture default SIM unavailable");
        android.telephony.TelephonyManager phone=c.getSystemService(android.telephony.TelephonyManager.class).createForSubscriptionId(sub);
        shell("cmd battery unplug");shell("cmd phone data enable");shell("cmd bluetooth_manager enable");
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        awaitRadio("Initial data and Bluetooth",()->phone.isDataEnabled()&&bt.isEnabled(),15000);
        Activity guard=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".KeepLocationActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Field field=guard.getClass().getDeclaredField("dataToggle");field.setAccessible(true);
        android.widget.Switch data=(android.widget.Switch)field.get(guard);
        runOnMainSync(()->{require(!data.isChecked()&&data.isEnabled(),"Actual data switch not initially available");data.performClick();require(data.isChecked(),"Actual data switch did not turn on");});
        SharedPreferences keep=c.getSharedPreferences("keep_location_guard",0);
        awaitRadio("Actual data setting saved",()->keep.getBoolean("data_enabled",false),5000);
        runOnMainSync(()->{prefs.edit().putInt("sidebar_idle_sleep",1).putInt("idle_sleep_radios",5).commit();
            c.startForegroundService(new Intent().setComponent(new ComponentName(EDGE,EDGE+".SidebarService")));});
        SharedPreferences recovery=c.getSharedPreferences("sleep_radio_recovery",0);
        try{
            awaitRadio("One-minute real idle sleep",()->{try{return shell("logcat -d -s EdgeSwitch:I").contains("Sidebar entered idle sleep");}catch(Exception e){return false;}},85000);
            shell("input keyevent KEYCODE_SLEEP");
            awaitRadio("Bluetooth sleep, guard preserves mobile data",()->!power.isInteractive()&&phone.isDataEnabled()&&bt.getState()==android.bluetooth.BluetoothAdapter.STATE_OFF,35000);
            require((recovery.getInt("pending",0)&1)==0,"Guard left a data disable recovery journal");
            shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");
            awaitRadio("Bluetooth restored without changing mobile data",()->power.isInteractive()&&phone.isDataEnabled()&&bt.isEnabled(),35000);
            runOnMainSync(()->{require(data.isChecked()&&data.isEnabled(),"Actual data switch not enabled for opt-out");data.performClick();require(!data.isChecked(),"Actual data switch did not turn off");});
            awaitRadio("Data opt-out saved",()->!keep.getBoolean("data_enabled",true),5000);
            // Next normal sleep transition uses the unchanged existing data rule.
            shell("input keyevent KEYCODE_SLEEP");
            awaitRadio("Existing sleep data and Bluetooth disabled after opting out",()->!power.isInteractive()&&!phone.isDataEnabled()&&bt.getState()==android.bluetooth.BluetoothAdapter.STATE_OFF,35000);
            shell("input keyevent KEYCODE_WAKEUP");
            awaitRadio("Ordinary sleep restoration after guard opt-out",()->power.isInteractive()&&phone.isDataEnabled()&&bt.isEnabled(),35000);
            status("PASS: actual keep-data switch overrides only idle-sleep mobile data; existing Bluetooth and normal data sleep/wake after opt-out preserved.");
        }finally{shell("input keyevent KEYCODE_WAKEUP");shell("cmd battery reset");shell("cmd phone data enable");shell("cmd bluetooth_manager enable");}
    }
    private void verifySleepRadios() throws Exception{
        android.content.Context c=getTargetContext();
        android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
        android.net.wifi.WifiManager wifi=c.getSystemService(android.net.wifi.WifiManager.class);
        android.bluetooth.BluetoothAdapter bt=c.getSystemService(android.bluetooth.BluetoothManager.class).getAdapter();
        int sub=android.telephony.SubscriptionManager.getDefaultDataSubscriptionId();
        require(sub>=0,"Test emulator has no default data SIM");
        android.telephony.TelephonyManager phone=c.getSystemService(android.telephony.TelephonyManager.class)
                .createForSubscriptionId(sub);
        SharedPreferences recovery=c.getSharedPreferences("sleep_radio_recovery",0);
        shell("cmd battery unplug");
        shell("svc data enable");
        shell("svc wifi enable");
        shell("cmd bluetooth_manager enable");
        shell("settings put system screen_off_timeout 600000");
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        awaitRadio("initial radios on",()->phone.isDataEnabled()&&wifi.isWifiEnabled()&&bt.isEnabled(),12000);
        Activity main=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".MainActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->{
            View row=findText(main.getWindow().getDecorView(),"Connectivity during idle sleep");
            require(row!=null&&row.performClick(),"Connectivity settings missing");
        });
        runOnMainSync(()->{
            for(View window:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                View mobile=findText(window,"Turn off mobile data");
                if(mobile==null)continue;
                for(String label:new String[]{"Turn off mobile data","Turn off Wi-Fi","Turn off Bluetooth","Turn on Wi-Fi when the screen turns on"}){
                    View option=findText(window,label);
                    require(option instanceof android.widget.CheckBox&&!((android.widget.CheckBox)option).isChecked(),
                            "Expected unchecked option "+label);
                    option.performClick();
                    require(((android.widget.CheckBox)option).isChecked(),"Checkbox did not enable: "+label);
                }
                View save=window.findViewById(android.R.id.button1);
                require(save!=null&&save.performClick(),"Missing Save");
                return;
            }
            throw new AssertionError("Missing connectivity dialog");
        });
        waitForIdleSync();
        awaitRadio("all three options saved (check Bluetooth permission if only data and Wi-Fi saved)",
                ()->prefs.getInt("idle_sleep_radios",0)==7&&prefs.getBoolean("idle_wifi_on_screen_on",false),3000);
        status("All three settings persisted.");
        prefs.edit().putInt("sidebar_idle_sleep",1).commit();
        runOnMainSync(()->c.startForegroundService(new Intent().setComponent(new ComponentName(EDGE,EDGE+".SidebarService"))));
        try{
            awaitRadio("actual one-minute sleep while screen on",
                ()->{try{return shell("logcat -d -s EdgeSwitch:I").contains("Sidebar entered idle sleep");}
                     catch(Exception ex){return false;}},78000);
            require(power.isInteractive()&&phone.isDataEnabled()&&wifi.isWifiEnabled()&&bt.isEnabled(),
                    "Idle panel cut connections while screen was on");
            shell("input keyevent KEYCODE_SLEEP");
            try{awaitRadio("screen off and three radios disabled",()->!power.isInteractive()&&
                    !phone.isDataEnabled()&&wifi.getWifiState()==android.net.wifi.WifiManager.WIFI_STATE_DISABLED&&
                    bt.getState()==android.bluetooth.BluetoothAdapter.STATE_OFF,35000);}
            catch(AssertionError failure){
                throw new AssertionError(failure.getMessage()+"; screen="+power.isInteractive()
                        +" data="+phone.isDataEnabled()+" wifi="+wifi.getWifiState()+" bluetooth="+bt.getState()
                        +" pending="+recovery.getInt("pending",0),failure);
            }
            require(recovery.getInt("pending",0)==7,"Recovery not saved");
            shell("input keyevent KEYCODE_WAKEUP");
            awaitRadio("all radios restored by screen on, without opening panel",
                    ()->power.isInteractive()&&phone.isDataEnabled()&&wifi.isWifiEnabled()&&bt.isEnabled()
                            &&recovery.getInt("pending",-1)==0,35000);
            // Keep Bluetooth unchecked. With Wi-Fi wake off, sleep still turns Wi-Fi off,
            // but only mobile data should be restored by waking the display.
            runOnMainSync(()->prefs.edit().putInt("idle_sleep_radios",3)
                    .putBoolean("idle_wifi_on_screen_on",false).apply());
            shell("input keyevent KEYCODE_SLEEP");
            awaitRadio("data and Wi-Fi sleep",()->!power.isInteractive()&&!phone.isDataEnabled()
                    &&wifi.getWifiState()==android.net.wifi.WifiManager.WIFI_STATE_DISABLED,25000);
            require(bt.isEnabled(),"Unchecked Bluetooth was changed");
            shell("input keyevent KEYCODE_WAKEUP");
            awaitRadio("data wake and no Wi-Fi recovery",()->power.isInteractive()&&phone.isDataEnabled()
                    &&recovery.getInt("pending",-1)==0,25000);
            require(wifi.getWifiState()==android.net.wifi.WifiManager.WIFI_STATE_DISABLED&&bt.isEnabled(),
                    "Wake ignored the Wi-Fi switch or changed unchecked Bluetooth");

            // Screen-on Wi-Fi works independently of sidebar sleep and its radio choices.
            runOnMainSync(()->prefs.edit().putInt("sidebar_idle_sleep",0).putInt("idle_sleep_radios",0)
                    .putBoolean("idle_wifi_on_screen_on",true).apply());
            shell("input keyevent KEYCODE_SLEEP");
            awaitRadio("screen off without idle sleep",()->!power.isInteractive(),10000);
            require(!wifi.isWifiEnabled()&&phone.isDataEnabled(),"No-sleep settings changed the radios");
            shell("input keyevent KEYCODE_WAKEUP");
            awaitRadio("standalone Wi-Fi screen-on",()->power.isInteractive()&&wifi.isWifiEnabled(),25000);
            status("PASS: Wi-Fi wake switch works independently of sleep and leaves Wi-Fi off when unchecked.");
            status("PASS: non-root Shizuku switched off selected radios only during screen-off idle sleep and restored mobile data on screen-on.");
        }finally{
            shell("input keyevent KEYCODE_WAKEUP");
            shell("cmd battery reset");
            shell("svc data enable");
            shell("svc wifi enable");
            shell("cmd bluetooth_manager enable");
        }
    }
    private static void awaitRadio(String label,java.util.function.BooleanSupplier condition,long timeout){
        long deadline=SystemClock.elapsedRealtime()+timeout;
        do{
            if(condition.getAsBoolean())return;
            SystemClock.sleep(250);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Timed out: "+label);
    }

    private void verifyAppShortcuts() throws Exception {
        android.content.Context context=getTargetContext();
        android.content.pm.LauncherApps launcher=context.getSystemService(android.content.pm.LauncherApps.class);
        require(!launcher.hasShortcutHostPermission(),"Static search must start with the usual launcher");
        prefs.edit().remove("user_captured_shortcuts").commit();
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        require(shell("pm disable-user --user 0 "+FIXTURE).contains("disabled-user"),"Fixture not frozen");
        tapShortcutSearch("Vaultmark","Vaultmarker");
        awaitShortcut("static-exact", ".ExactShortcutActivity");
        require(prefs.getString("user_captured_shortcuts","").contains("fixture-vault"),"Static shortcut identity not saved");
        status("PASS: first panel search discovered a frozen app's published shortcut and opened its exact target.");

        context.getPackageManager().setComponentEnabledSetting(new ComponentName(EDGE,EDGE+".ShortcutCaptureHome"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP);
    }

    // Select the actual indexed result, not its identical search-field text.
    private void tapPublishedResult(String label,String exactKey)throws Exception{
        openSmartPanel();setSearch(label);
        tapExactResult(exactKey);
    }
    private void tapExactResult(String exactKey)throws Exception{
        awaitRadio("actual result key "+exactKey,()->{
            AtomicBoolean present=new AtomicBoolean(false);
            runOnMainSync(()->{
                for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                    if(findSearch(root)==null)continue;
                    android.widget.ListView rows=panelList(root);
                    if(rows==null||rows.getAdapter()==null)continue;
                    for(int i=0;i<rows.getCount();i++){
                        Object row=rows.getItemAtPosition(i);
                        try{
                            java.lang.reflect.Field key=row.getClass().getDeclaredField("key");
                            key.setAccessible(true);
                            if(exactKey.equals(key.get(row))){
                                rows.setSelection(i);present.set(true);return;
                            }
                        }catch(ReflectiveOperationException ignored){}
                    }
                }
            });
            return present.get();
        },20000);
        // Tap the exact visible list child (the ordinary search result entry),
        // never the EditText which has the same string as the query.
        awaitRadio("visible row for "+exactKey,()->{
            AtomicBoolean tapped=new AtomicBoolean(false);
            runOnMainSync(()->{
                for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                    if(findSearch(root)==null)continue;
                    android.widget.ListView rows=panelList(root);
                    if(rows==null)continue;
                    for(int i=0;i<rows.getChildCount();i++){
                        int position=rows.getFirstVisiblePosition()+i;
                        Object row=rows.getItemAtPosition(position);
                        try{
                            java.lang.reflect.Field key=row.getClass().getDeclaredField("key");
                            key.setAccessible(true);
                            if(exactKey.equals(key.get(row))&&rows.getChildAt(i).isShown()){
                                tapped.set(rows.performItemClick(rows.getChildAt(i),position,rows.getItemIdAtPosition(position)));return;
                            }
                        }catch(ReflectiveOperationException ignored){}
                    }
                }
            });
            return tapped.get();
        },10000);
    }

    private void verifyPublisherShortcuts()throws Exception{
        android.content.pm.LauncherApps launcher=getTargetContext().getSystemService(android.content.pm.LauncherApps.class);
        require(!launcher.hasShortcutHostPermission(),"Test needs the user's usual launcher");
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("pm enable --user 0 "+FIXTURE);
        shell("am start -W -a "+FIXTURE+".PUBLISH_SHORTCUT -n "+FIXTURE+"/.FixtureActivity");
        awaitHandoffText("Edge Test App opened");
        shell("input keyevent KEYCODE_HOME");
        prefs.edit().putBoolean("compact_panel",false).putBoolean("simple_panel",false)
                .putBoolean("keyboard_on_launch",false).remove("panel_subtab").commit();
        openSmartPanel();
        settleSearchKeyboard();
        // Legacy shell-only metadata must not become an actionable shortcut.
        require(shell("dumpsys shortcut").contains("fixture-feed"),"Publisher did not actually publish its dynamic shortcut");
        org.json.JSONArray cached=new org.json.JSONArray(prefs.getString("user_captured_shortcuts","[]"));
        cached.put(new org.json.JSONObject().put("pkg",FIXTURE).put("id","fixture-feed")
                .put("label","Feedmarker").put("type","shortcut"));
        prefs.edit().putString("user_captured_shortcuts",cached.toString()).commit();
        String visibility=prefs.getBoolean("panel_show_app_shortcuts",true)?"Hide app shortcuts":"Show app shortcuts";
        awaitRadio("dedicated shortcut refresh control",()->{
            AccessibilityNodeInfo node=description(ui.getRootInActiveWindow(),visibility);
            return node!=null&&node.isVisibleToUser()&&node.isLongClickable()&&node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK);
        },25000);
        awaitRadio("current exact static shortcut discovery",
                ()->prefs.getString("user_captured_shortcuts","").contains("fixture-vault"),25000);
        java.util.List<String> ids=publisherCatalogKeys();
        require(ids.contains("shortcut:"+FIXTURE+":fixture-vault"),"Real published shortcut missing");
        require(!ids.contains("shortcut:"+FIXTURE+":fixture-vault-duplicate"),"Duplicate same-label shortcut surfaced");
        require(!ids.contains("shortcut:"+FIXTURE+":fixture-app-home-alias"),"App-name alias surfaced");
        require(!ids.contains("shortcut:"+FIXTURE+":fixture-feed"),"Private shell-metadata shortcut surfaced without launcher access");
        status("PASS: actual publisher catalog deduplicates labels and omits app-home aliases and unauthorized private metadata.");
        leaveSmartPanel();
        for(int i=0;i<3;i++){
            prefs.edit().putBoolean("compact_panel",i==1).putBoolean("simple_panel",i==2).commit();
            if(i>0){
                require(shell("pm disable-user --user 0 "+FIXTURE).contains("disabled-user"),"Publisher not frozen");
                require(shell("pm list packages -d").contains("package:"+FIXTURE),"Frozen state missing");
            }
            long start=SystemClock.elapsedRealtime();
            tapPublishedResult("Vaultmarker","shortcut:"+FIXTURE+":fixture-vault");
            awaitShortcut("static-exact",".ExactShortcutActivity");
            require(!launcher.hasShortcutHostPermission(),"Home role changed without approval");
            require(!prefs.getString("pins","").contains("fixture-vault"),"Publisher shortcut became a pin");
            status("PASS: unpinned published exact exported shortcut, mode "+i
                    +" frozen="+(i>0)+" elapsed including panel/search="+(SystemClock.elapsedRealtime()-start)+"ms");
            leaveSmartPanel();
        }
        // The activity is removed *after* indexing; launching the previously
        // valid exact ID must hide it rather than open a repair page or app home.
        PackageManager fixturePm=getTargetContext().getPackageManager();
        ComponentName exactTarget=new ComponentName(FIXTURE,FIXTURE+".ExactShortcutActivity");
        Intent exactRoute=new Intent(FIXTURE+".OPEN_STATIC").setComponent(exactTarget);
        require(fixturePm.resolveActivity(exactRoute,0)!=null,"Exact target was already unavailable");
        require(prefs.getString("user_captured_shortcuts","").contains("fixture-vault"),
                "Exact ID was not indexed before invalidating the target");
        long previousFailure=prefs.getLong("failed_publisher_shortcuts_v1",0L);
        // Shell may not toggle other packages' individual components on Android.
        // The publisher changes its own component without replacing the package,
        // and the instrumentation verifies actual PackageManager state, not text.
        shell("am broadcast -n "+FIXTURE+"/.NotificationFixture -a "+FIXTURE+
                ".SET_EXACT_TARGET --ez enabled false");
        awaitRadio("publisher disabled its own exact target",()->fixturePm.getComponentEnabledSetting(exactTarget)
                ==PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                &&fixturePm.resolveActivity(exactRoute,0)==null,10000);
        require(fixturePm.getApplicationInfo(FIXTURE,0).enabled,
                "The publisher package must remain enabled for this failure test");
        final String exact="shortcut:"+FIXTURE+":fixture-vault";
        startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".SavedShortcutLaunchActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("saved_shortcut_key",exact));
        awaitRadio("unavailable publisher shortcut suppressed",
                ()->prefs.getLong("failed_publisher_shortcuts_v1",0L)>previousFailure,20000);
        require(!launcher.hasShortcutHostPermission(),"Home role changed without approval");
        require(lookup(ui.getRootInActiveWindow(),EDGE,"App shortcut unavailable",false)==null,
                "Failed publisher opened an obsolete repair screen");
        require(lookup(ui.getRootInActiveWindow(),FIXTURE,"Edge Test App opened",false)==null,
                "Unavailable exact shortcut fell back to its app home");
        shell("am broadcast -n "+FIXTURE+"/.NotificationFixture -a "+FIXTURE+
                ".SET_EXACT_TARGET --ez enabled true");
        awaitRadio("publisher restored its own exact target",()->fixturePm.getComponentEnabledSetting(exactTarget)
                ==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                &&fixturePm.resolveActivity(exactRoute,0)!=null,10000);
        ids=publisherCatalogKeys();
        require(!ids.contains(exact)&&!ids.contains("shortcut:"+FIXTURE+":fixture-vault-duplicate"),
                "Failed shortcut or alias reappeared on refresh");
        status("PASS: actual failed exact shortcut and duplicate alias remain hidden after revalidation refresh.");
        status("PASS: public publisher shortcuts open exact activity in all modes; Android private shortcut permission remains enforced.");
    }

    private void captureDynamicShortcut() throws Exception {
        android.content.Context context=getTargetContext();
        android.content.pm.LauncherApps launcher=context.getSystemService(android.content.pm.LauncherApps.class);
        require(launcher.hasShortcutHostPermission(),"EdgeSwitch did not get temporary Home access");
        shell("am start -W -a "+FIXTURE+".PUBLISH_SHORTCUT -n "+FIXTURE+"/.FixtureActivity");
        ClassLoader cl=context.getClassLoader();
        Class<?> manual=cl.loadClass(EDGE+".ManualData");
        java.lang.reflect.Method collect=manual.getDeclaredMethod("collect",android.content.Context.class,
                boolean.class,android.os.CancellationSignal.class);
        collect.setAccessible(true);
        collect.invoke(null,context,false,new android.os.CancellationSignal());
        require(prefs.getString("user_captured_shortcuts","").contains("fixture-feed"),"Dynamic shortcut identity not saved");
        android.content.pm.LauncherApps.ShortcutQuery q=new android.content.pm.LauncherApps.ShortcutQuery().setPackage(FIXTURE)
                .setQueryFlags(android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
        require(launcher.getShortcuts(q,android.os.Process.myUserHandle()).stream()
                .anyMatch(it->"fixture-feed".equals(it.getId())&&it.isPinned()),"Dynamic shortcut wasn't pinned by discovery");
        startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".SavedShortcutLaunchActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("saved_shortcut_key","shortcut:"+FIXTURE+":fixture-feed"));
        awaitShortcut("dynamic-private",".PrivateShortcutActivity");
        require(shell("pm disable-user --user 0 "+FIXTURE).contains("disabled-user"),"Private shortcut publisher was not frozen");
        startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".SavedShortcutLaunchActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("saved_shortcut_key","shortcut:"+FIXTURE+":fixture-feed"));
        awaitShortcut("dynamic-private",".PrivateShortcutActivity");
        status("PASS: authorized Home opened the exact private shortcut after verified thaw.");
        status("PASS: Android Home access opened the exact private dynamic shortcut.");
    }

    private java.util.List<String> publisherCatalogKeys() throws Exception {
        Class<?> sidebar=getTargetContext().getClassLoader().loadClass(EDGE+".SidebarService");
        java.lang.reflect.Method build=sidebar.getDeclaredMethod("buildCatalog",android.content.Context.class,
                boolean.class,android.os.CancellationSignal.class);
        build.setAccessible(true);
        Object catalog=build.invoke(null,getTargetContext(),false,new android.os.CancellationSignal());
        java.lang.reflect.Field items=catalog.getClass().getDeclaredField("items");
        items.setAccessible(true);
        java.util.List<String> keys=new java.util.ArrayList<>();
        for(Object entry:(java.util.List<?>)items.get(catalog)){
            java.lang.reflect.Field id=entry.getClass().getDeclaredField("key");
            id.setAccessible(true);
            keys.add((String)id.get(entry));
        }
        return keys;
    }

    private void replayDynamicShortcut() throws Exception {
        android.content.pm.LauncherApps launcher=getTargetContext().getSystemService(android.content.pm.LauncherApps.class);
        require(!launcher.hasShortcutHostPermission(),"Usual Home not restored");
        require(shell("pm disable-user --user 0 "+FIXTURE).contains("disabled-user"),"Fixture not re-frozen");
        String key="shortcut:"+FIXTURE+":fixture-feed";
        require(!publisherCatalogKeys().contains(key),"Private shortcut remained searchable without authorized Home");
        require(shell("pm list packages -d").contains("package:"+FIXTURE),
                "Discovery unexpectedly unfroze or opened the publisher");
        status("PASS: restored Home replay hides unauthorized private dynamic shortcut without thawing or changing Home.");
    }

    private void tapShortcutSearch(String query,String keyword) throws Exception{
        shell("am start -W -a "+EDGE+".action.OPEN_SEARCH -n "+EDGE+"/.OpenSearchActivity");
        require(tapText("Search apps & settings"),"Panel search field unavailable");
        // Set the entire query in one operation; sending key events during
        // the IME entrance can duplicate the first character on a busy emulator.
        long entered=SystemClock.elapsedRealtime()+10000;
        boolean typed=false;
        do{
            AccessibilityNodeInfo editor=findEditor(ui.getRootInActiveWindow());
            if(editor!=null){
                if(query.contentEquals(String.valueOf(editor.getText()))){typed=true;break;}
                Bundle value=new Bundle();
                value.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,query);
                editor.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,value);
            }
            SystemClock.sleep(220);
        }while(SystemClock.elapsedRealtime()<entered);
        require(typed,"Could not set the exact panel query "+query);
        long end=SystemClock.elapsedRealtime()+24000;
        boolean clicked=false;
        do{
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            AccessibilityNodeInfo row=lookup(root,EDGE,keyword,false);
            if(row==null&&clicked){
                // The panel was replaced by the actual enable/launch activity.
                return;
            }
            if(row!=null&&row.isVisibleToUser()){
                android.graphics.Rect bounds=new android.graphics.Rect();
                row.getBoundsInScreen(bounds);
                for(AccessibilityNodeInfo node=row;node!=null;node=node.getParent()){
                    if("android.widget.ListView".contentEquals(String.valueOf(node.getClassName())))break;
                    if(node.isClickable()&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                        clicked=true;
                        break;
                    }
                }
                if(!clicked&&!bounds.isEmpty()){
                    SystemClock.sleep(450);
                    AccessibilityNodeInfo latest=lookup(ui.getRootInActiveWindow(),EDGE,keyword,false);
                    if(latest!=null){
                        android.graphics.Rect stable=new android.graphics.Rect();
                        latest.getBoundsInScreen(stable);
                        if(stable.equals(bounds)){
                            shell("input tap "+bounds.centerX()+" "+bounds.centerY());
                            clicked=true;
                        }
                    }
                }
            }
            if(clicked){
                SystemClock.sleep(450);
                AccessibilityNodeInfo after=ui.getRootInActiveWindow();
                if(lookup(after,EDGE,keyword,false)==null&&lookup(after,EDGE,query,false)==null)return;
                // A fast refresh can replace the pressed list row during layout.
                clicked=false;
            } else SystemClock.sleep(180);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("No searchable shortcut "+keyword+": "+summarize(ui.getRootInActiveWindow(),0));
    }

    private AccessibilityNodeInfo findEditor(AccessibilityNodeInfo node){
        if(node==null)return null;
        if(EDGE.contentEquals(String.valueOf(node.getPackageName()))&&
                "android.widget.EditText".contentEquals(String.valueOf(node.getClassName())))return node;
        for(int i=0;i<node.getChildCount();i++){
            AccessibilityNodeInfo editor=findEditor(node.getChild(i));
            if(editor!=null)return editor;
        }
        return null;
    }

    private void awaitShortcut(String marker,String activity) throws Exception{
        long end=SystemClock.elapsedRealtime()+35000;
        do{
            String text=summarize(ui.getRootInActiveWindow(),0);
            if(text.contains("EXACT SHORTCUT: "+marker)
                    &&shell("pm list packages -e").contains("package:"+FIXTURE)
                    &&shell("dumpsys activity activities").contains(FIXTURE+"/"+activity))return;
            SystemClock.sleep(220);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("Exact route "+marker+" did not open: "+summarize(ui.getRootInActiveWindow(),0));
    }

    private void verifyBluetoothRules() throws Exception {
        String id="A0:B1:C2:D3:E4:F5", chrome="com.android.chrome";
        shell("pm grant "+EDGE+" android.permission.BLUETOOTH_CONNECT");
        shell("cmd battery unplug");
        android.content.Context context=getTargetContext();
        SharedPreferences rulePrefs=context.getSharedPreferences("bluetooth_enable_rules",0);
        // Isolate the restore behavior; charging remains protected, and the
        // foreground exception is disabled only in this disposable test.
        context.getSharedPreferences("auto_freeze",0).edit()
                .putBoolean("skip_foreground_apps",false).putBoolean("skip_charging",true).commit();
        Class<?> receiver=context.getClassLoader().loadClass(EDGE+".BluetoothRuleReceiver");
        java.lang.reflect.Constructor<?> ctor=receiver.getDeclaredConstructor(android.content.Context.class,Runnable.class);
        java.lang.reflect.Method event=receiver.getDeclaredMethod("onLink",String.class,int.class,boolean.class);
        java.lang.reflect.Method close=receiver.getDeclaredMethod("close");
        java.lang.reflect.Method adapter=receiver.getDeclaredMethod("setAdapterState",int.class);
        java.lang.reflect.Method blocks=receiver.getDeclaredMethod("blocksSleep");
        java.lang.reflect.Field listening=receiver.getDeclaredField("registered");
        ctor.setAccessible(true);event.setAccessible(true);close.setAccessible(true);
        adapter.setAccessible(true);blocks.setAccessible(true);listening.setAccessible(true);
        Object[] instance=new Object[1];
        runOnMainSync(()->{
            try{instance[0]=ctor.newInstance(context,(Runnable)()->{});}
            catch(ReflectiveOperationException failed){throw new AssertionError(failed);}
        });
        try{
            shell("pm disable-user --user 0 "+BROWSER);
            shell("pm enable --user 0 "+chrome);
            rulePrefs.edit().putString("device:"+id,"1|"+BROWSER+","+chrome+"|").commit();
            waitForIdleSync();
            bluetoothAdapter(adapter,instance[0],android.bluetooth.BluetoothAdapter.STATE_ON);
            require(listening.getBoolean(instance[0]),"Expected an active device listener while Bluetooth is on");
            bluetoothEvent(event,instance[0],"AA:AA:AA:AA:AA:AA",1,true);
            SystemClock.sleep(250);
            require(shell("pm list packages -d").contains("package:"+BROWSER),"Unconfigured address changed an app");
            bluetoothEvent(event,instance[0],id,1,true);
            bluetoothEvent(event,instance[0],id,2,true);
            require((Boolean)blocks.invoke(instance[0]),"Connected rule device should prevent idle sleep");
            awaitBluetooth(rulePrefs,id,"Connected: 1 enabled");
            // Actual production screen-off alarm with one Bluetooth-owned and one unrelated app.
            SharedPreferences freeze=context.getSharedPreferences("auto_freeze",0);
            freeze.edit().putStringSet("apps",new java.util.HashSet<>(java.util.Arrays.asList(BROWSER,FIXTURE)))
                    .putBoolean("skip_active_notifications",false).putBoolean("freezer_root_fallback",false)
                    .putString("freeze_provider","SHIZUKU").putInt("delay",1).commit();
            prefs.edit().putBoolean("freeze_controls_reasons",true).commit();
            // The new control must be on this exact Auto Freeze screen, default on,
            // writable and reversible without modifying the Bluetooth rule.
            Activity exceptionsScreen=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".AutoFreezeActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            java.lang.reflect.Method protectedMethod=receiver.getDeclaredMethod("protects", android.content.Context.class,String.class);
            protectedMethod.setAccessible(true);
            try{
                runOnMainSync(()->{
                    TextView row=ruleView(exceptionsScreen.getWindow().getDecorView(),"Apps enabled by Bluetooth rules",false);
                    require(row instanceof android.widget.Switch,"Missing Auto Freeze Bluetooth exception switch");
                    android.widget.Switch toggle=(android.widget.Switch)row;
                    require(toggle.isChecked(),"Bluetooth exception is not default on");
                    toggle.setChecked(false);
                });
                require(!(Boolean)protectedMethod.invoke(null,context,BROWSER),"Switch off did not release the exception");
                runOnMainSync(()->{
                    android.widget.Switch row=(android.widget.Switch)ruleView(exceptionsScreen.getWindow().getDecorView(),"Apps enabled by Bluetooth rules",false);
                    row.setChecked(true);
                    require(ruleView(exceptionsScreen.getWindow().getDecorView(),"Manage Bluetooth rules",false)!=null,"Manage Bluetooth rules link missing");
                });
                require((Boolean)protectedMethod.invoke(null,context,BROWSER),"Switch on did not restore the exception");
                require(!(Boolean)protectedMethod.invoke(null,context,FIXTURE),"Unrelated app protected");
                status("PASS: Auto Freeze Bluetooth exception switch defaults on and toggles the connected rule only.");
            }finally{runOnMainSync(exceptionsScreen::finish);}
            shell("pm enable --user 0 "+FIXTURE);
            try {
                runDueFreeze(context,freeze,"last_freeze_decisions");
                require(!packageDisabled(BROWSER),"Connected Bluetooth helper was frozen while screen off");
                require(packageDisabled(FIXTURE),"Unrelated app was not automatically frozen");
                org.json.JSONObject report=new org.json.JSONObject(freeze.getString("last_freeze_decisions","{}")).getJSONObject("apps");
                require("BLUETOOTH".equals(report.optString(BROWSER)),"Missing Bluetooth exception reason: "+report);
                require("FROZEN".equals(report.optString(FIXTURE)),"Unexpected unrelated app decision: "+report);
                status("PASS: screen-off Auto Freeze protected the active Bluetooth rule only; unrelated app froze.");
            }finally{
                freeze.edit().remove("apps").putInt("delay",0).remove("last_freeze_decisions").commit();
                shell("pm enable --user 0 "+FIXTURE);
            }
            bluetoothEvent(event,instance[0],id,1,false);
            require(shell("pm list packages -e").contains("package:"+BROWSER),"First transport prematurely refroze app");
            bluetoothEvent(event,instance[0],id,2,false);
            require(!(Boolean)blocks.invoke(instance[0]),"Last disconnect should release the idle sleep exception");
            awaitBluetooth(rulePrefs,id,"Disconnected: 1 refrozen");
            require(shell("pm list packages -d").contains("package:"+BROWSER),"The rule did not refreeze its helper");
            require(shell("pm list packages -e").contains("package:"+chrome),"Already enabled app was frozen");

            bluetoothEvent(event,instance[0],id,1,true);
            awaitBluetooth(rulePrefs,id,"Connected: 1 enabled");
            shell("cmd battery set usb 1");
            // The emulator battery shell command can return before Android's
            // sticky broadcast reaches apps. Wait for the exact state the
            // production charging exception reads, then exercise disconnect.
            awaitRadio("charging sticky broadcast visible to EdgeSwitch",()->{
                Intent battery=context.registerReceiver(null,new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                return battery!=null&&battery.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED,0)!=0;
            },8000);
            bluetoothEvent(event,instance[0],id,1,false);
            awaitBluetooth(rulePrefs,id,"Disconnected: 0 refrozen");
            require(shell("pm list packages -e").contains("package:"+BROWSER),"Charging must prevent refreeze");
            shell("cmd battery unplug");

            shell("pm disable-user --user 0 "+chrome);
            rulePrefs.edit().putString("device:"+id,"2|"+BROWSER+"|"+chrome)
                    .remove("status:"+id).commit();
            waitForIdleSync();
            bluetoothEvent(event,instance[0],id,1,true);
            awaitBluetooth(rulePrefs,id,"Connected: 0 enabled");
            bluetoothAdapter(adapter,instance[0],android.bluetooth.BluetoothAdapter.STATE_OFF);
            require(!listening.getBoolean(instance[0]),"Bluetooth off must remove the device listener");
            require(!(Boolean)blocks.invoke(instance[0]),"Bluetooth off should release the idle sleep exception");
            awaitBluetooth(rulePrefs,id,"Disconnected: 1 enabled");
            require(shell("pm list packages -e").contains("package:"+chrome),"Separate disconnect app was not enabled");
            status("PASS: simulated paired-device events enabled, safely refroze, and enabled a different disconnect app with non-root Shizuku.");
            if(bluetoothManyApps){
                Class<?> rules=context.getClassLoader().loadClass(EDGE+".BluetoothRules");
                java.lang.reflect.Method save=rules.getDeclaredMethod("save",
                        android.content.Context.class,String.class,int.class,java.util.List.class,java.util.List.class);
                java.lang.reflect.Method load=rules.getDeclaredMethod("load",android.content.Context.class,String.class);
                save.setAccessible(true);load.setAccessible(true);
                java.util.List<String> large=new java.util.ArrayList<>();
                for(int n=0;n<250;n++)large.add("za.co.edgeswitch.btfixture.savedpackage"+n);
                require(rulePrefs.getString("device:"+id,"").length()<4200,"Original rule isn't a short legacy rule");
                require((Boolean)save.invoke(null,context,id,2,large,large),"Large rule save failed");
                require(rulePrefs.getString("device:"+id,"").length()>4200,"Large rule did not exceed old size guard");
                Object loaded=load.invoke(null,context,id);
                require(loaded!=null,"Large rule could not reload");
                for(String field:new String[]{"connect","other"}){
                    java.lang.reflect.Field f=loaded.getClass().getDeclaredField(field);
                    f.setAccessible(true);
                    require(large.equals(f.get(loaded)),"Large list changed while saving or loading: "+field);
                }

                java.util.List<String> mixed=new java.util.ArrayList<>();
                for(int n=1;n<=11;n++)mixed.add("za.co.edgeswitch.btfixture.app"+n);
                mixed.add(chrome); // System browser is intentionally last, beyond the old limit.
                PackageManager pm=context.getPackageManager();
                require((pm.getApplicationInfo(chrome,0).flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)!=0,
                        "Chrome is not a system app on this test image");
                require((pm.getApplicationInfo(mixed.get(0),0).flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)==0,
                        "Fixture is not a user app");
                require((Boolean)save.invoke(null,context,id,2,java.util.Collections.emptyList(),mixed),
                        "Disconnect-only rule was rejected");
                waitForIdleSync();
                bluetoothAdapter(adapter,instance[0],android.bluetooth.BluetoothAdapter.STATE_ON);
                disableBluetoothTargets(mixed);
                bluetoothEvent(event,instance[0],id,1,true);
                awaitBluetooth(rulePrefs,id,"Connected: 0 enabled");
                java.util.List<String> disabled=java.util.Arrays.asList(shell("pm list packages -d").split("\\R"));
                for(String pkg:mixed)require(disabled.contains("package:"+pkg),"Connection changed a disconnect-only app: "+pkg);
                bluetoothEvent(event,instance[0],id,1,false);
                awaitBluetooth(rulePrefs,id,"Disconnected: 12 enabled");
                assertBluetoothTargetsEnabled(mixed);
                status("PASS: disconnect-only rule enables all selected apps only on disconnect.");

                require((Boolean)save.invoke(null,context,id,2,mixed,mixed),"Mixed rule save failed");
                rulePrefs.edit().remove("status:"+id).commit();
                waitForIdleSync();
                disableBluetoothTargets(mixed);
                bluetoothEvent(event,instance[0],id,1,true);
                awaitBluetooth(rulePrefs,id,"Connected: 12 enabled");
                assertBluetoothTargetsEnabled(mixed);
                disableBluetoothTargets(mixed);
                bluetoothEvent(event,instance[0],id,1,false);
                awaitBluetooth(rulePrefs,id,"Disconnected: 12 enabled");
                assertBluetoothTargetsEnabled(mixed);
                status("PASS: 12 mixed apps enabled on both Bluetooth events; 250 selections per action survived saving and reloading.");
            }
        }finally{
            runOnMainSync(()->{try{close.invoke(instance[0]);}
                catch(ReflectiveOperationException failed){throw new AssertionError(failed);}});
            shell("cmd battery reset");
        }
    }

    private void disableBluetoothTargets(java.util.List<String> targets) throws Exception{
        for(String pkg:targets)
            require(shell("pm disable-user --user 0 "+pkg).contains("disabled-user"),"Could not disable "+pkg);
    }

    private void assertBluetoothTargetsEnabled(java.util.List<String> targets) throws Exception{
        java.util.List<String> enabled=java.util.Arrays.asList(shell("pm list packages -e").split("\\R"));
        for(String pkg:targets)require(enabled.contains("package:"+pkg),"Rule did not enable "+pkg);
    }

    private void bluetoothAdapter(java.lang.reflect.Method event,Object receiver,int state){
        runOnMainSync(()->{try{event.invoke(receiver,state);}
            catch(ReflectiveOperationException failed){throw new AssertionError(failed);}});
    }

    private void bluetoothEvent(java.lang.reflect.Method event,Object receiver,String id,int transport,boolean connect){
        runOnMainSync(()->{try{event.invoke(receiver,id,transport,connect);}
            catch(ReflectiveOperationException failed){throw new AssertionError(failed);}});
    }

    private void awaitBluetooth(SharedPreferences prefs,String id,String prefix){
        long end=SystemClock.elapsedRealtime()+50_000L;
        while(SystemClock.elapsedRealtime()<end){
            if(prefs.getString("status:"+id,"").startsWith(prefix))return;
            SystemClock.sleep(150);
        }
        throw new AssertionError("Expected "+prefix+", got "+prefs.getString("status:"+id,""));
    }

    private void verifyEnableRule() throws Exception {
        String chrome="com.android.chrome";
        shell("pm disable-user --user 0 "+chrome);
        shell("pm disable-user --user 0 "+BROWSER);
        String disabled=shell("pm list packages -d");
        require(disabled.contains("package:"+chrome)&&disabled.contains("package:"+BROWSER),
                "Both rule helpers must start disabled");
        getTargetContext().getSharedPreferences("launch_enable_rules",0).edit()
                .putString(FIXTURE,chrome+"\n"+BROWSER).commit();
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("am start -W -a "+EDGE+".action.OPEN_SEARCH -n "+EDGE+"/.OpenSearchActivity");
        require(tapText("Search apps & settings"),"Panel search field unavailable");
        shell("input text Edge%sTest%sApp");
        long until=SystemClock.elapsedRealtime()+22000;
        boolean tapped=false;
        while(SystemClock.elapsedRealtime()<until){
            AccessibilityNodeInfo row=lookup(ui.getRootInActiveWindow(),EDGE,"Edge Test App",false);
            if(row!=null){
                android.graphics.Rect bounds=new android.graphics.Rect();
                row.getBoundsInScreen(bounds);
                if(!bounds.isEmpty()){
                    shell("input tap "+bounds.centerX()+" "+bounds.centerY());
                    tapped=true;break;
                }
            }
            SystemClock.sleep(180);
        }
        require(tapped,"Could not tap the visible app row from the panel");
        assertOpened("rule");
        String enabled=shell("pm list packages -e");
        require(enabled.contains("package:"+chrome)&&enabled.contains("package:"+BROWSER),
                "The rule owner opened without both helpers enabled");
        status("PASS: the panel enabled two disabled helpers with non-root Shizuku before launching their rule owner.");

        startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".MainActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        shell("pm disable-user --user 0 "+BROWSER);
        require(shell("pm list packages -d").contains("package:"+BROWSER),"Shortcut helper not frozen");
        Intent pinned=new Intent(Intent.ACTION_VIEW)
                .setComponent(new ComponentName(EDGE,EDGE+".FreezerShortcutActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("target",FIXTURE+"/.FixtureActivity");
        startActivitySync(pinned);
        assertOpened("home shortcut rule");
        require(shell("pm list packages -e").contains("package:"+BROWSER),"Home shortcut skipped the helper rule");
        status("PASS: a pinned shortcut obeyed the helper rule before opening.");

        verifyExternalEnableRule();

        // Check the exact gate used by both entry points without depending on a
        // second translucent Activity or another visit to the same Android task.
        shell("pm disable-user --user 0 "+BROWSER);
        prefs.edit().putBoolean("enable_shizuku",false).putBoolean("root_app_enable",false).commit();
        ClassLoader cl=getTargetContext().getClassLoader();
        Class<?> run=cl.loadClass(EDGE+".EnableRuleRun");
        Class<?> result=cl.loadClass(EDGE+".EnableRuleRun$Result");
        java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger failures=new java.util.concurrent.atomic.AtomicInteger(-1);
        Object callback=java.lang.reflect.Proxy.newProxyInstance(cl,new Class<?>[]{result},(proxy,method,args)->{
            if("finished".equals(method.getName())){failures.set((Integer)args[0]);done.countDown();}
            return null;
        });
        java.lang.reflect.Method create=run.getDeclaredMethod("forLaunch",android.content.Context.class,String.class,result);
        create.setAccessible(true);
        Object gate=create.invoke(null,getTargetContext(),FIXTURE,callback);
        require(gate!=null,"Disabled helper was not seen by the gate");
        java.lang.reflect.Method start=run.getDeclaredMethod("start");
        start.setAccessible(true);
        start.invoke(gate);
        require(done.await(8,java.util.concurrent.TimeUnit.SECONDS)&&failures.get()==1,
                "Rule did not report the unmet helper with both automatic methods off");
        require(shell("pm list packages -d").contains("package:"+BROWSER),"Helper changed without access");
        status("PASS: the rule gate reports failure without changing an app when enable access is off.");
        if(ruleDiagnosticsTest)verifyRuleDiagnostics(prefs);
    }

    private android.widget.TextView ruleView(android.view.View view,String label,boolean button){
        if(view instanceof android.widget.TextView){
            android.widget.TextView text=(android.widget.TextView)view;
            if(button ? label.contentEquals(String.valueOf(text.getContentDescription()))
                    :String.valueOf(text.getText()).contains(label))return text;
        }
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.widget.TextView found=ruleView(group.getChildAt(i),label,button);
                if(found!=null)return found;
            }
        }
        return null;
    }

    private boolean checkRuleView(android.app.Activity activity,String label,boolean click){
        long deadline=SystemClock.elapsedRealtime()+15000;
        while(SystemClock.elapsedRealtime()<deadline){
            boolean[] found={false};
            runOnMainSync(()->{
                android.widget.TextView text=ruleView(activity.getWindow().getDecorView(),label,click);
                found[0]=text!=null&&(!click||(text.isShown()&&text.isEnabled()&&text.performClick()));
            });
            if(found[0])return true;
            SystemClock.sleep(200);
        }
        return false;
    }

    private void confirmRuleTest(android.app.Activity activity) throws Exception {
        java.lang.reflect.Field field=activity.getClass().getDeclaredField("dialog");
        field.setAccessible(true);
        boolean[] clicked={false};
        runOnMainSync(()->{
            try{
                android.app.AlertDialog confirm=(android.app.AlertDialog)field.get(activity);
                if(confirm==null||!confirm.isShowing())return;
                android.widget.Button run=confirm.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
                if(run!=null&&"Run test".equalsIgnoreCase(run.getText().toString())&&run.isEnabled())
                    clicked[0]=run.performClick();
            }catch(IllegalAccessException impossible){throw new AssertionError(impossible);}
        });
        require(clicked[0],"The Settings test did not open its Run test confirmation");
    }

    private void verifyRuleDiagnostics(android.content.SharedPreferences prefs) throws Exception {
        android.content.Intent settings=new Intent()
                .setComponent(new ComponentName(EDGE,EDGE+".EnableRulesActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        android.app.Activity activity=startActivitySync(settings);
        String test="Test rule: Edge Test App · "+FIXTURE;
        require(checkRuleView(activity,"Automatic enable is off.",false),
                "Last-run report did not show the verified access-off result");
        require(checkRuleView(activity,test,true),"Test rule button unavailable");
        confirmRuleTest(activity);
        require(checkRuleView(activity,"Manual test",false),"Manual-test result did not appear");
        require(checkRuleView(activity,"Automatic enable is off.",false),"Manual test lost the failure reason");
        require(shell("pm list packages -d").contains("package:"+BROWSER),"Without access, the test changed the helper");

        prefs.edit().putBoolean("enable_shizuku",true).commit();
        require(checkRuleView(activity,test,true),"Could not retry the rule in Settings");
        confirmRuleTest(activity);
        require(checkRuleView(activity,"1 verified enabled",false),"Manual test did not report the thawed helper");
        require(shell("pm list packages -e").contains("package:"+BROWSER),"Manual test did not enable helper");
        require(EDGE.equals(String.valueOf(ui.getRootInActiveWindow().getPackageName())),"Manual test left the settings screen");
        runOnMainSync(activity::finish);
        android.app.Activity reopened=startActivitySync(settings);
        require(checkRuleView(reopened,"1 verified enabled",false),"Result was not retained after reopening settings");
        status("PASS: the Enable rules screen reports failure, retries successfully, and retains the manual result without launching the trigger.");
    }

    private int ownNamedWakeLocks()throws Exception {
        int count=0;boolean section=false;
        for(String line:shell("dumpsys power").split("\n")){
            if(line.contains("Wake Locks: size=")){section=true;continue;}
            if(!section)continue;
            if(line.trim().isEmpty())break;
            if(line.contains("EdgeSwitch:")||line.contains("za.co.edgeswitch.sidebar"))count++;
        }
        return count;
    }
    private void verifyIdleAudit()throws Exception{
        android.content.Context c=getTargetContext();
        String version=c.getPackageManager().getPackageInfo(EDGE,0).versionName;
        boolean old="1.0.109".equals(version);
        require(old||"1.0.110".equals(version),"unexpected audit version "+version);
        c.getSharedPreferences("edge_update_alerts",0).edit().putBoolean("enabled",false).commit();
        SharedPreferences rules=c.getSharedPreferences("launch_enable_rules",0), reports=c.getSharedPreferences("enable_rule_last_run",0);
        SharedPreferences kp=c.getSharedPreferences("accessibility_keep_alive",0);
        rules.edit().clear().commit();reports.edit().clear().commit();
        kp.edit().clear().putBoolean("master",true).putString("s:"+FIXTURE+"/"+FIXTURE+".MissingAccessibility",
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef|0").commit();
        ClassLoader loader=c.getClassLoader();
        Class<?> f=loader.loadClass(EDGE+".ForegroundEnableService");
        java.lang.reflect.Field connected=f.getDeclaredField("connected");connected.setAccessible(true);
        Class<?> k=loader.loadClass(EDGE+".AccessibilityKeepAlive");
        java.lang.reflect.Field observer=k.getDeclaredField("observer");observer.setAccessible(true);
        java.lang.reflect.Method verify=k.getDeclaredMethod("verify",android.content.Context.class);verify.setAccessible(true);
        final String svc=EDGE+"/.ForegroundEnableService";
        try{
            shell("appops set "+EDGE+" ACCESS_RESTRICTED_SETTINGS allow");
            shell("settings put secure enabled_accessibility_services "+svc);
            shell("settings put secure accessibility_enabled 1");
            awaitRadio("foreground service bound for idle audit",()->{try{return connected.get(null)!=null;}catch(Exception e){return false;}},15000);
            verify.invoke(null,c);
            SystemClock.sleep(1500);
            android.accessibilityservice.AccessibilityService service=(android.accessibilityservice.AccessibilityService)connected.get(null);
            int eventTypes=service.getServiceInfo().eventTypes;
            boolean observing=observer.get(null)!=null;
            int wakeBefore=ownNamedWakeLocks();
            long cpu=android.os.Process.getElapsedCpuTime();
            SystemClock.sleep(8000);
            long cpuDelta=android.os.Process.getElapsedCpuTime()-cpu;
            int wakeAfter=ownNamedWakeLocks();
            require(old?eventTypes!=0:eventTypes==0,"unexpected idle event subscription "+eventTypes);
            require(old==observing,"unexpected unarmed Keep Alive observer "+observing);
            require(wakeAfter<=wakeBefore,"new named idle wake lock appeared");
            rules.edit().putString(FIXTURE,"za.co.edgeswitch.obsoletehelper").commit();
            awaitRadio("foreground service now watches synthetic owner",()->{
                try{return ((android.accessibilityservice.AccessibilityService)connected.get(null)).getServiceInfo().eventTypes!=0;}
                catch(Exception e){return false;}
            },8000);
            java.lang.reflect.Field active=f.getDeclaredField("active");active.setAccessible(true);
            java.util.concurrent.atomic.AtomicInteger writes=new java.util.concurrent.atomic.AtomicInteger();
            SharedPreferences.OnSharedPreferenceChangeListener count=(pref,key)->{if(FIXTURE.equals(key))writes.incrementAndGet();};
            reports.registerOnSharedPreferenceChangeListener(count);
            final int burst=25;
            for(int i=0;i<burst;i++){
                runOnMainSync(()->{
                    android.view.accessibility.AccessibilityEvent e=android.view.accessibility.AccessibilityEvent.obtain(
                        android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
                    try{e.setPackageName(FIXTURE);e.setClassName(FIXTURE+".FixtureActivity");service.onAccessibilityEvent(e);}
                    finally{e.recycle();}
                });
                awaitRadio("synthetic event processed",()->{try{return active.get(service)==null;}catch(Exception e){return false;}},4000);
                SystemClock.sleep(60);
            }
            reports.unregisterOnSharedPreferenceChangeListener(count);
            require(old?writes.get()>=15:writes.get()<=2,"Unexpected passive preference writes: "+writes.get());
            status("IDLE_AUDIT version="+version+" event_types="+eventTypes+" paused_observers="+(observing?1:0)+
                    " quiet_cpu_ms="+cpuDelta+" quiet_named_wakelocks_before="+wakeBefore+" quiet_named_wakelocks_after="+wakeAfter+
                    " synthetic_events="+burst+" passive_report_writes="+writes.get());
            status("PASS: actual idle subscriptions and paused observer state; bounded synthetic event burst, process CPU and named idle wake-lock snapshot recorded.");
        }finally{
            rules.edit().clear().commit();kp.edit().clear().commit();
            shell("settings delete secure enabled_accessibility_services");
            shell("settings put secure accessibility_enabled 0");
        }
    }

    private org.json.JSONObject observedRuleReport(SharedPreferences reports){
        try{return new org.json.JSONObject(reports.getString(FIXTURE,"{}"));}
        catch(org.json.JSONException invalid){throw new AssertionError(invalid);}
    }
    private long helperWarnings()throws Exception{
        return java.util.Arrays.stream(shell("logcat -d -s EdgeSwitchRules:I").split("\n"))
                .filter(s->s.contains("Passive helper warning shown")).count();
    }
    private void openObservedOwner() throws Exception {
        shell("input keyevent KEYCODE_HOME");
        shell("am force-stop "+FIXTURE);
        require(!shell("am start -W -n "+FIXTURE+"/.FixtureActivity").contains("Error:"),"External owner start failed");
    }
    private void verifyPassiveRulesAndIdle()throws Exception{
        final android.content.Context c=getTargetContext();
        SharedPreferences rules=c.getSharedPreferences("launch_enable_rules",0);
        SharedPreferences reports=c.getSharedPreferences("enable_rule_last_run",0);
        final String service=EDGE+"/.ForegroundEnableService";
        final String saved=rules.getString(FIXTURE,"");
        final String prior=shell("settings get secure enabled_accessibility_services").trim();
        final String global=shell("settings get secure accessibility_enabled").trim();
        String chrome="com.android.chrome";
        ClassLoader cl=c.getClassLoader();
        Class<?> foreground=cl.loadClass(EDGE+".ForegroundEnableService");
        java.lang.reflect.Field connected=foreground.getDeclaredField("connected");connected.setAccessible(true);
        java.lang.reflect.Field watched=foreground.getDeclaredField("targets");watched.setAccessible(true);
        try{
            // The generic prelude leaves FIXTURE visible. Do not arm the
            // rule until the owner is actually gone and both helper states
            // are established, or detector startup can legitimately thaw
            // Chrome before the intended external-launch test.
            rules.edit().remove(FIXTURE).commit();
            reports.edit().remove(FIXTURE).commit();
            shell("input keyevent KEYCODE_HOME");
            shell("am force-stop "+FIXTURE);
            shell("appops set "+EDGE+" ACCESS_RESTRICTED_SETTINGS allow");
            shell("settings put secure enabled_accessibility_services "+service);
            shell("settings put secure accessibility_enabled 1");
            require(shell("pm uninstall "+BROWSER).contains("Success"),"Actual helper uninstallation failed");
            require(!shell("pm list packages").contains("package:"+BROWSER),"Uninstalled fixture still present");
            shell("pm disable-user --user 0 "+chrome);
            Class<?> ruleState=cl.loadClass(EDGE+".EnableRules");
            java.lang.reflect.Method stateOf=ruleState.getDeclaredMethod("state",android.content.Context.class,String.class);
            stateOf.setAccessible(true);
            awaitRadio("actual package state visible inside EdgeSwitch",()->{
                try{return "ABSENT".equals(String.valueOf(stateOf.invoke(null,c,BROWSER)))&&
                    "DISABLED".equals(String.valueOf(stateOf.invoke(null,c,chrome)));}
                catch(Exception e){return false;}
            },15000);
            prefs.edit().putBoolean("enable_shizuku",true).putBoolean("root_app_enable",false).commit();
            rules.edit().putString(FIXTURE,BROWSER+"\n"+chrome).commit();
            reports.edit().remove(FIXTURE).commit();
            awaitRadio("actual foreground service watching configured target",()->{
                try{Object live=connected.get(null);return live!=null&&((java.util.List<?>)watched.get(live)).contains(FIXTURE);}
                catch(Exception e){return false;}
            },15000);
            long warnings=helperWarnings();
            openObservedOwner();
            awaitRadio("real installed Chrome helper thawed",()->!packageDisabled(chrome),30000);
            try{
                awaitRadio("missing fixture skipped in real external rule report",()->{
                    org.json.JSONObject r=observedRuleReport(reports);
                    return r.optInt("skipped")==1&&r.optInt("verified")==1&&r.optInt("failures")==0;
                },20000);
            }finally{
                status("Synthetic mixed-rule final report: "+observedRuleReport(reports));
                status("Synthetic current helper states: "+stateOf.invoke(null,c,BROWSER)+" / "+stateOf.invoke(null,c,chrome));
            }
            require(helperWarnings()==warnings,"An uninstalled helper caused a misleading permission warning");
            require((BROWSER+"\n"+chrome).equals(rules.getString(FIXTURE,"")),"Stored rule was silently deleted");
            // A second real external launch with only the missing helper must not start a provider.
            rules.edit().putString(FIXTURE,BROWSER).commit();
            reports.edit().remove(FIXTURE).commit();
            openObservedOwner();
            awaitRadio("missing-only external observation",()->observedRuleReport(reports).optInt("skipped")==1,10000);
            long first=observedRuleReport(reports).optLong("started");
            for(int i=0;i<5;i++)openObservedOwner();
            require(observedRuleReport(reports).optLong("started")==first,"Identical passive report was repeatedly persisted");
            require(helperWarnings()==warnings,"Repeated missing helper generated warning");
            // An explicit launch must not silently bypass a configured dependency.
            Class<?> run=cl.loadClass(EDGE+".EnableRuleRun"),result=cl.loadClass(EDGE+".EnableRuleRun$Result");
            java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.atomic.AtomicInteger failure=new java.util.concurrent.atomic.AtomicInteger(-1);
            Object callback=java.lang.reflect.Proxy.newProxyInstance(cl,new Class<?>[]{result},(proxy,method,aa)->{
                if("finished".equals(method.getName())){failure.set((Integer)aa[0]);done.countDown();}return null;});
            java.lang.reflect.Method create=run.getDeclaredMethod("forLaunch",android.content.Context.class,String.class,result);
            create.setAccessible(true);Object gate=create.invoke(null,c,FIXTURE,callback);
            require(gate!=null,"Explicit launch bypassed absent required dependency");
            java.lang.reflect.Method start=run.getDeclaredMethod("start");start.setAccessible(true);start.invoke(gate);
            require(done.await(8,java.util.concurrent.TimeUnit.SECONDS)&&failure.get()==1,"Explicit missing dependency did not fail closed");
            shell("input keyevent KEYCODE_HOME");shell("am force-stop "+FIXTURE);
            require(shell("pm install -r /data/local/tmp/edgeswitch-passive-helper.apk").contains("Success"),"Restore actual removed fixture failed");
            shell("pm disable-user --user 0 "+BROWSER);
            awaitRadio("reinstalled helper really disabled",()->packageDisabled(BROWSER),10000);
            openObservedOwner();
            awaitRadio("reinstalled helper enabled immediately by real event",()->!packageDisabled(BROWSER),30000);
            awaitRadio("reinstalled helper verified",()->observedRuleReport(reports).optInt("verified")==1,15000);
            shell("input keyevent KEYCODE_HOME");shell("am force-stop "+FIXTURE);
            prefs.edit().putBoolean("enable_shizuku",false).putBoolean("root_app_enable",false).commit();
            shell("pm disable-user --user 0 "+BROWSER);
            awaitRadio("genuine failure helper starts disabled",()->packageDisabled(BROWSER),10000);
            openObservedOwner();
            awaitRadio("genuine disabled helper failure",()->observedRuleReport(reports).optInt("failures")==1,15000);
            awaitRadio("real failure warning shown",()->{
                try{return helperWarnings()==warnings+1;}catch(Exception e){return false;}
            },5000);
            for(int i=0;i<5;i++)openObservedOwner();
            SystemClock.sleep(10000);
            openObservedOwner();SystemClock.sleep(1000);
            require(helperWarnings()==warnings+1,"Repeated genuine failures spammed toasts");
            require(packageDisabled(BROWSER),"A failure enabled helper without authorization");
            status("PASS: actual uninstall, skip, stored rule, repeat suppression, explicit gate, reinstall and genuine disabled warning verified.");
            rules.edit().remove(FIXTURE).commit();
            awaitRadio("unused foreground service disables event delivery",()->{
                try{Object live=connected.get(null);
                    return live instanceof android.accessibilityservice.AccessibilityService&&
                    ((android.accessibilityservice.AccessibilityService)live).getServiceInfo().eventTypes==0;
                }catch(Exception e){return false;}
            },10000);
            // A lazy idle-only exception session must not bind merely because it was constructed.
            Class<?> recents=cl.loadClass(EDGE+".ShizukuRecents");
            java.lang.reflect.Constructor<?> constructor=recents.getDeclaredConstructor(android.content.Context.class,String.class,boolean.class);
            constructor.setAccessible(true);
            Object idle=constructor.newInstance(c,"idle-audit",false);
            java.lang.reflect.Field binding=recents.getDeclaredField("bindingStarted");binding.setAccessible(true);
            require(!((AtomicBoolean)binding.get(idle)).get(),"Idle probe eagerly bound an unused Shizuku process");
            ((AutoCloseable)idle).close();
            status("PASS: no app-launch event delivery with zero rules and lazy idle Shizuku session without binding.");
        }finally{
            rules.edit().remove(FIXTURE).commit();
            if(!saved.isEmpty())rules.edit().putString(FIXTURE,saved).commit();
            if("null".equals(prior)||prior.isEmpty())shell("settings delete secure enabled_accessibility_services");
            else shell("settings put secure enabled_accessibility_services "+prior);
            if("null".equals(global)||global.isEmpty())shell("settings delete secure accessibility_enabled");
            else shell("settings put secure accessibility_enabled "+global);
        }
    }

    private boolean quickCredentialVisible(){
        try{
            String d=shell("dumpsys window");
            for(String line:d.split("\n"))if(line.contains("mCurrentFocus=")&&
                (line.contains("BiometricPrompt")||line.contains("ConfirmDeviceCredentialActivity")||
                 line.contains("ConfirmLockPassword")||line.contains("ConfirmLockPattern")))return true;
        }catch(Exception ignored){}
        return false;
    }
    private boolean quickNativePinEditor(){
        try{
            if(!quickCredentialVisible())return false;
            String[] lines=shell("dumpsys input_method").split("\n");
            for(int i=0;i<lines.length;i++){
                String line=lines[i].trim();
                if(!(line.startsWith("mCurAttribute")||line.startsWith("mCurEditorInfo")||line.startsWith("mCurrentEditorInfo")))continue;
                StringBuilder active=new StringBuilder(line);
                for(int j=i+1;j<Math.min(lines.length,i+14);j++){
                    String next=lines[j].trim();
                    if(next.startsWith("mCur")||next.startsWith("mServed"))break;
                    active.append(' ').append(next);
                }
                String editor=active.toString();
                if(editor.contains("packageName=com.android.systemui")&&java.util.regex.Pattern.compile("\\binputType=(?:0x12|18)(?=\\s|,|\\}|$)").matcher(editor).find())return true;
            }
        }catch(Exception unavailable){}
        return false;
    }
    private void quickPanelAction(String label)throws Exception{
        if(smartPanelVisible())leaveSmartPanel();
        prefs.edit().putBoolean("compact_panel",false).putBoolean("simple_panel",false).putInt("tab",1).commit();
        shell("input keyevent KEYCODE_HOME");
        openSmartPanel();
        if("Freeze all".equals(label)){
            final java.util.concurrent.atomic.AtomicReference<android.widget.ImageView> button=new java.util.concurrent.atomic.AtomicReference<>();
            awaitRadio("Full panel actual Freeze all control present",()->{
                runOnMainSync(()->{
                    android.widget.EditText edit=searchField();if(edit==null)return;
                    android.widget.ImageView image=iconView(edit.getRootView(),label);
                    if(image!=null&&image.isShown()&&image.isEnabled()&&image.getWidth()>0&&image.getHeight()>0)button.set(image);
                });return button.get()!=null;
            },12000);
            // Dispatch the actual visible native ImageView click. Coordinate
            // taps sampled during overlay entrance can miss on API36.
            AtomicBoolean clicked=new AtomicBoolean(false);
            runOnMainSync(()->{android.widget.ImageView v=button.get();
                if(v!=null&&v.isAttachedToWindow()&&v.isShown())clicked.set(v.performClick());});
            require(clicked.get(),"Rendered Freeze all button did not accept actual click");
        }else{
            setSearch(label);
            final java.util.concurrent.atomic.AtomicReference<android.widget.ListView> listRef=new java.util.concurrent.atomic.AtomicReference<>();
            final java.util.concurrent.atomic.AtomicReference<View> rowRef=new java.util.concurrent.atomic.AtomicReference<>();
            final int[] position={-1};
            awaitRadio("rendered Full panel quick result "+label,()->{
                runOnMainSync(()->{
                    android.widget.EditText edit=searchField();if(edit==null)return;
                    android.widget.ListView list=panelList(edit.getRootView());if(list==null)return;
                    for(int i=0;i<list.getChildCount();i++){View row=list.getChildAt(i);
                        if(row.isShown()&&findText(row,label)!=null){
                            listRef.set(list);rowRef.set(row);position[0]=list.getFirstVisiblePosition()+i;break;
                        }
                    }
                });return position[0]>=0;
            },15000);
            AtomicBoolean clicked=new AtomicBoolean(false);
            runOnMainSync(()->{
                android.widget.ListView list=listRef.get();View row=rowRef.get();
                // Use Android's actual rendered item-click dispatch; never tap
                // the search field, which has the same string as the result.
                if(list!=null&&row!=null&&row.isAttachedToWindow()&&row.isShown()&&position[0]<list.getCount())
                    clicked.set(list.performItemClick(row,position[0],list.getItemIdAtPosition(position[0])));
            });
            require(clicked.get(),"Rendered Defrost all row did not accept actual item click");
        }
        awaitRadio("quick panel action dismissed original panel",()->!smartPanelVisible(),12000);
    }
    private void quickWaitNoSettings(){
        try{
            String focus=shell("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity'");
            require(!focus.contains(EDGE+"/.AutoFreezeActivity")&&!focus.contains(EDGE+"/.FreezeAppsActivity"),
                "Quick Freezer unexpectedly opened Settings");
        }catch(Exception e){throw new AssertionError(e);}
    }
    private boolean quickGateBusy() {
        try {Class<?> t=getTargetContext().getClassLoader().loadClass(EDGE+".FreezerQuickActivity");
            java.lang.reflect.Field f=t.getDeclaredField("ACTIVE");f.setAccessible(true);
            return ((AtomicBoolean)f.get(null)).get();
        } catch(Exception e){throw new AssertionError(e);}
    }
    // A credential window may report focus before its input field and the keyboard
    // appear. On API34 a first Back can dismiss the IME rather than return a result.
    // Wait for visible challenge, prefer the actual system Cancel action, otherwise
    // Back only while a live credential UI is shown. Capture failure before cleanup.
    private void quickCancelCredential() throws Exception {
        awaitRadio("native credential challenge stable",this::quickCredentialVisible,12000);
        SystemClock.sleep(1900);
        for(int n=0;n<5&&quickGateBusy();n++){
            if(!quickCredentialVisible()) {SystemClock.sleep(650);continue;}
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            boolean canceled=false;
            if(root!=null)for(AccessibilityNodeInfo node:root.findAccessibilityNodeInfosByText("Cancel")){
                String pkg=String.valueOf(node.getPackageName());
                if(!pkg.equals("com.android.settings")&&!pkg.equals("com.android.systemui"))continue;
                if(!"cancel".equalsIgnoreCase(String.valueOf(node.getText())))continue;
                for(int i=0;node!=null&&i<3;i++,node=node.getParent())
                    if(node.performAction(AccessibilityNodeInfo.ACTION_CLICK)){canceled=true;break;}
                if(canceled)break;
            }
            status("Native credential cancellation attempt "+(n+1)+": "+(canceled?"visible Cancel":"Back while credential focused"));
            if(!canceled)shell("input keyevent KEYCODE_BACK");
            SystemClock.sleep(1200);
        }
        try{quickWaitBatchIdle();}catch(AssertionError failed){
            status("Pre-cleanup credential focus: "+shell("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'"));
            status("Pre-cleanup credential activities: "+shell("dumpsys activity activities | grep -E 'ResumedActivity|FreezerQuickActivity|ConfirmDeviceCredentialActivity|ConfirmLockPassword|ConfirmLockPattern' | tail -15"));
            throw failed;
        }
    }
    private void quickWaitBatchIdle()throws Exception{
        Class<?> type=getTargetContext().getClassLoader().loadClass(EDGE+".FreezerQuickActivity");
        java.lang.reflect.Field f=type.getDeclaredField("ACTIVE");f.setAccessible(true);
        awaitRadio("quick Freezer batch gate released",()->{
            try{return !((AtomicBoolean)f.get(null)).get();}catch(Exception e){return false;}
        },35000);
    }
    private void verifyQuickFreezerLock()throws Exception{
        final android.content.Context c=getTargetContext();
        final android.app.KeyguardManager lock=c.getSystemService(android.app.KeyguardManager.class);
        final String pin="4826", system="com.android.chrome";
        final SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        final SharedPreferences reports=c.getSharedPreferences("freeze_batch_undo",0);
        boolean configuredPin=false;
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("svc power stayon true");shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");
        require(lock!=null&&!lock.isDeviceSecure()&&!lock.isDeviceLocked(),"Fixture must initially be unlocked without credential");
        require((c.getPackageManager().getApplicationInfo(system,0).flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)!=0,"Expected synthetic emulator system witness");
        freeze.edit().putStringSet("apps",new java.util.HashSet<>(java.util.Collections.singletonList(FIXTURE)))
                .putStringSet("manual_system_selection",new java.util.HashSet<>(java.util.Collections.singletonList(system)))
                .putString("freeze_provider","SHIZUKU").putBoolean("freezer_root_fallback",false)
                .putInt("delay",0).putBoolean("lock_freezer_entry",false).commit();
        try{
            shell("pm enable --user 0 "+FIXTURE);shell("pm enable --user 0 "+system);
            quickPanelAction("Freeze all");
            awaitRadio("unsecured OFF real user app frozen",()->packageDisabled(FIXTURE),35000);
            quickWaitBatchIdle();
            require(!packageDisabled(system),"Unsecured bulk changed protected system app");
            require(reports.getString("report","").contains("Protected system app or phone authorization unavailable"),"Missing system skip report");
            require(!quickCredentialVisible(),"Lock OFF unexpectedly prompted");
            quickWaitNoSettings();
            quickPanelAction("Defrost all");
            awaitRadio("unsecured OFF real user app defrosted",()->!packageDisabled(FIXTURE),35000);
            quickWaitBatchIdle();quickWaitNoSettings();
            freeze.edit().putBoolean("lock_freezer_entry",true).putStringSet("manual_system_selection",new java.util.HashSet<>()).commit();
            quickPanelAction("Freeze all");quickWaitBatchIdle();
            require(!packageDisabled(FIXTURE),"Lock ON without credentials froze app unexpectedly");
            quickWaitNoSettings();
            shell("locksettings set-pin "+pin);configuredPin=true;
            awaitRadio("native test PIN configured",lock::isDeviceSecure,10000);
            require(!lock.isDeviceLocked(),"Test PIN unexpectedly locked screen");
            freeze.edit().putBoolean("lock_freezer_entry",false).commit();
            quickPanelAction("Freeze all");
            awaitRadio("credential configured OFF real user app frozen",()->packageDisabled(FIXTURE),35000);
            quickWaitBatchIdle();require(!quickCredentialVisible(),"Lock OFF prompted despite unlocked credentialed phone");quickWaitNoSettings();
            quickPanelAction("Defrost all");
            awaitRadio("credential configured OFF user app defrosted",()->!packageDisabled(FIXTURE),35000);
            quickWaitBatchIdle();
            freeze.edit().putBoolean("lock_freezer_entry",true).commit();
            quickPanelAction("Freeze all");
            awaitRadio("credential configured ON native challenge",this::quickCredentialVisible,12000);
            require(!packageDisabled(FIXTURE),"App froze before challenge approval");
            quickCancelCredential();require(!packageDisabled(FIXTURE),"Canceled authentication froze app");
            if(android.os.Build.VERSION.SDK_INT>=36){
                awaitRadio("native prompt fully absent",()->!quickCredentialVisible(),12000);
                // Android SystemUI can still be finishing the previous native
                // credential dialog transition after the application gate is idle.
                SystemClock.sleep(3500);
            }
            quickPanelAction("Freeze all");
            awaitRadio("second native challenge",this::quickCredentialVisible,12000);
            if(android.os.Build.VERSION.SDK_INT>=36){
                final long[] stable={0};
                awaitRadio("focused native numeric PIN editor stable",()->{
                    long now=SystemClock.elapsedRealtime();
                    if(!quickNativePinEditor()){stable[0]=0;return false;}
                    if(stable[0]==0)stable[0]=now;
                    return now-stable[0]>=1600;
                },20000);
                status("Native SystemUI numeric PIN editor stayed ready before input");
            }else SystemClock.sleep(1900);
            shell("input text "+pin);shell("input keyevent KEYCODE_ENTER");
            awaitRadio("authenticated Lock ON actual user app frozen",()->packageDisabled(FIXTURE),35000);
            quickWaitBatchIdle();
            require(!quickCredentialVisible(),"Native challenge stuck after successful auth");
            quickWaitNoSettings();
            shell("pm enable --user 0 "+FIXTURE);
            // With lock OFF and secure phone mixed system targets still require
            // explicit native auth, unlike an ordinary user-app-only batch.
            freeze.edit().putBoolean("lock_freezer_entry",false).putStringSet("manual_system_selection",
                new java.util.HashSet<>(java.util.Collections.singletonList(system))).commit();
            quickPanelAction("Freeze all");
            awaitRadio("mixed protected system selection still authenticates",this::quickCredentialVisible,12000);
            require(!packageDisabled(FIXTURE)&&!packageDisabled(system),"Mixed protected batch changed app before auth");
            quickCancelCredential();
            status("PASS: actual Full-panel Freeze/Defrost controls respect Freezer Lock OFF with and without device credential, Lock ON rejects missing/canceled auth and accepts native PIN, protected system targets remain gated.");
        }finally{
            if(configuredPin)shell("locksettings clear --old "+pin);
            shell("pm enable --user 0 "+FIXTURE);shell("pm enable --user 0 "+system);
            freeze.edit().remove("lock_freezer_entry").remove("manual_system_selection").remove("apps").commit();
        }
    }

    private void verifyExternalEnableRule() throws Exception {
        final String service=EDGE+"/.ForegroundEnableService";
        String before=shell("settings get secure enabled_accessibility_services").trim();
        String enabledBefore=shell("settings get secure accessibility_enabled").trim();
        try{
            shell("settings put secure enabled_accessibility_services "+service);
            shell("settings put secure accessibility_enabled 1");
            SystemClock.sleep(2000);
            shell("am start -W -n "+EDGE+"/.MainActivity");
            shell("pm disable-user --user 0 "+BROWSER);
            require(shell("pm list packages -d").contains("package:"+BROWSER),"External launch helper not frozen");
            shell("am force-stop "+FIXTURE);
            // No EdgeSwitch panel/shortcut: direct launcher activity, as an external launcher would do.
            shell("am start -W -n "+FIXTURE+"/.FixtureActivity");
            awaitRadio("external launch helper thaw",()->{
                try{return shell("pm list packages -e").contains("package:"+BROWSER);}
                catch(Exception e){throw new AssertionError(e);}
            },35000);
            status("PASS: an external app launch enabled its configured helper through filtered accessibility events.");
        }finally{
            if("null".equals(before)||before.isEmpty())shell("settings delete secure enabled_accessibility_services");
            else shell("settings put secure enabled_accessibility_services "+before);
            if("null".equals(enabledBefore)||enabledBefore.isEmpty())shell("settings delete secure accessibility_enabled");
            else shell("settings put secure accessibility_enabled "+enabledBefore);
        }
    }

    private void verifyFrozenSearchBrowser() throws Exception {
        prefs.edit().putBoolean("web_search_account_session",true)
                .remove("web_search_browser_default").commit();
        require(shell("pm list packages -d").contains("package:"+BROWSER),"Browser fixture must start frozen");
        startPicker("frozen browser first");
        require(tapText("Set as default search browser"),"Remember browser option missing");
        require(tapText("Fixture Text Reader"),"Frozen browser missing from picker");
        assertWebOpened("frozen+browser+first");
        require(BROWSER.equals(prefs.getString("web_search_browser_default",null)),
                "Remembered frozen browser was not saved after opening");
        shell("pm disable-user --user 0 "+BROWSER);

        ClassLoader loader=getTargetContext().getClassLoader();
        Class<?> search=loader.loadClass(EDGE+".WebSearch");
        Class<?> engine=loader.loadClass(EDGE+".WebSearchPolicy$Engine");
        java.lang.reflect.Method launch=search.getDeclaredMethod("launch",android.content.Context.class,
                engine,String.class,boolean.class);
        launch.setAccessible(true);
        Object[] result=new Object[1];
        runOnMainSync(()->{
            try{
                result[0]=launch.invoke(null,getTargetContext(),engine.getEnumConstants()[0],
                        "frozen browser remembered",true);
            }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
        });
        require("ENABLING_BROWSER".equals(String.valueOf(result[0])),
                "Remembered frozen browser should dispatch directly: "+result[0]);
        assertWebOpened("frozen+browser+remembered");
        startPicker(null);
        require(tapText("Clear default browser"),"Clear default option missing");
        require(!prefs.contains("web_search_browser_default"),"Clear default did not clear the search browser");
        status("PASS: frozen browser picked, thawed, opened the exact query, remembered, thawed again, and cleared.");
    }

    private Activity batteryPage(){
        return startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".BatteryOptimizationActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void verifyBatteryWithoutAccess(Class<?> shizuku) throws Exception{
        android.content.Context c=getTargetContext();
        require(c.checkSelfPermission("android.permission.DEVICE_POWER")!=PackageManager.PERMISSION_GRANTED,
                "Fixture unexpectedly had the system-only Android permission");
        if((Integer)shizuku.getMethod("checkSelfPermission").invoke(null)==PackageManager.PERMISSION_GRANTED)
            throw new AssertionError("Shizuku permission must start ungranted for the first battery test");
        shell("cmd deviceidle whitelist -"+FIXTURE);
        android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
        require(!power.isIgnoringBatteryOptimizations(FIXTURE),"Fixture accidentally exempt before test");
        Activity page=batteryPage();
        require(tapText("Don’t optimize any user apps"),"Exempt button missing");
        awaitHandoffText("couldn’t be confirmed");
        require(!power.isIgnoringBatteryOptimizations(FIXTURE),"Battery action wrote without authorization");
        runOnMainSync(page::finish);
        status("PASS: stock Android permission denial without authorized Shizuku caused no unapproved writes.");
    }

    private void verifyBatteryOptimization() throws Exception{
        android.content.Context c=getTargetContext();
        android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
        String held="com.android.settings",normal="com.android.chrome";
        shell("cmd deviceidle whitelist +"+held+" -"+normal+" -"+FIXTURE+" +"+BROWSER);
        require(power.isIgnoringBatteryOptimizations(BROWSER),"Mixed prior state witness unavailable");
        boolean normalWasExempt=power.isIgnoringBatteryOptimizations(normal);
        require(power.isIgnoringBatteryOptimizations(held),"System exemption witness unavailable");
        require(shell("pm disable-user --user 0 "+FIXTURE).contains("disabled-user"),"User fixture not disabled");
        Activity page=batteryPage();
        require(tapText("Don’t optimize any user apps"),"Exempt button missing");
        awaitBatteryStatus("Exempt: ");
        require(power.isIgnoringBatteryOptimizations(FIXTURE),"Frozen user fixture was not exempted through Shizuku");
        require(power.isIgnoringBatteryOptimizations(EDGE),"EdgeSwitch was omitted from installed user apps");
        checkDisabled();
        require(power.isIgnoringBatteryOptimizations(normal)==normalWasExempt,"Exempt mutated the system-app negative witness");
        require(!containsHandoffText(ui.getRootInActiveWindow(),"couldn’t be confirmed",0),"Exempt reported a partial batch");
        runOnMainSync(page::finish);
        Activity reopened=batteryPage();
        require(tapText("Undo last battery change"),"Battery Undo unavailable after reopening Settings");
        awaitBatteryStatus("Restored: ");
        require(!power.isIgnoringBatteryOptimizations(FIXTURE)&&power.isIgnoringBatteryOptimizations(BROWSER),
                "Undo failed to restore the mixed prior state or modified an unchanged exemption");
        require(power.isIgnoringBatteryOptimizations(held),"Undo removed a system-app exemption");
        checkDisabled();
        SharedPreferences undoRecord=c.getSharedPreferences("battery_optimization_undo",0);
        require(!undoRecord.contains("last"),"Undo left unverified packages: "+undoRecord.getString("last",""));
        awaitRadio("completed Undo button disappears",()->!containsHandoffText(ui.getRootInActiveWindow(),
                "Undo last battery change",0),8000);
        status("PASS: Battery Undo restored a mixed state after reopening Settings without touching a frozen app’s freeze state.");
        require(tapText("Don’t optimize any user apps"),"Exempt button missing after Undo");
        awaitBatteryStatus("Exempt: ");
        require(tapText("Optimize all user apps"),"Optimize button missing");
        awaitBatteryStatus("Optimized: ");
        require(!power.isIgnoringBatteryOptimizations(FIXTURE)&&!power.isIgnoringBatteryOptimizations(EDGE),
                "Optimize did not restore the frozen fixture and EdgeSwitch to Android battery management");
        require(power.isIgnoringBatteryOptimizations(held),"Optimize removed a system-app exemption");
        checkDisabled();
        require(!containsHandoffText(ui.getRootInActiveWindow(),"couldn’t be confirmed",0),"Optimize reported a partial batch");
        runOnMainSync(reopened::finish);
        status("PASS: both one-tap battery actions reached verified states through non-root Shizuku, including a frozen app, without touching system apps.");
    }

    private void awaitBatteryStatus(String marker){
        long until=SystemClock.elapsedRealtime()+55_000;
        while(SystemClock.elapsedRealtime()<until){
            if(containsHandoffText(ui.getRootInActiveWindow(),marker,0))return;
            SystemClock.sleep(200);
        }
        throw new AssertionError("Missing battery result: "+summarize(ui.getRootInActiveWindow(),0));
    }

    private boolean smartPanelVisible(){
        AtomicBoolean shown=new AtomicBoolean(false);
        runOnMainSync(()->shown.set(searchField()!=null));
        return shown.get();
    }

    private void openSmartPanel() throws Exception{
        if(smartPanelVisible())return;
        openUseOncePanel();
        try{awaitRadio("search panel opened",this::smartPanelVisible,6000);}
        catch(AssertionError initial){
            // Android can finish the previous transparent launch session just
            // after accepting the next shell request. Wait for Home to settle.
            if(!smartPanelVisible())openUseOncePanel();
            awaitRadio("search panel opened on fresh request",this::smartPanelVisible,12000);
        }
    }

    private void leaveSmartPanel() throws Exception{
        shell("input keyevent KEYCODE_HOME");
        awaitRadio("search panel dismissed",()->!smartPanelVisible(),12000);
        SystemClock.sleep(500);
    }

    private boolean keyboardActuallyVisible(){
        AtomicBoolean match=new AtomicBoolean(false);
        runOnMainSync(()->{
            android.widget.EditText edit=searchField();
            if(edit==null||!edit.isAttachedToWindow()||!edit.isShown()||!edit.hasFocus())return;
            android.view.WindowInsets insets=edit.getRootWindowInsets();
            match.set(insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime()));
        });
        return match.get();
    }

    private void tapNormalHandle()throws Exception{
        // The test just sent HOME. On a busy cold-boot emulator its
        // CLOSE_SYSTEM_DIALOGS delivery can arrive after the next tap and
        // correctly dismiss the newly opened panel. Require a quiet launcher
        // before tapping; do not retry or weaken any keyboard assertion.
        android.content.pm.ResolveInfo home=getTargetContext().getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
        require(home!=null&&home.activityInfo!=null,"No emulator Home activity");
        String homePackage=home.activityInfo.packageName;
        long[] quietSince={0L};
        awaitRadio("Home transition settled with persistent handle",()->{
            AccessibilityNodeInfo active=ui.getRootInActiveWindow();
            boolean ready=active!=null&&homePackage.equals(String.valueOf(active.getPackageName()))
                    &&!smartPanelVisible()&&!scannerHandle().isEmpty();
            if(!ready){quietSince[0]=0;return false;}
            long now=SystemClock.elapsedRealtime();
            if(quietSince[0]==0)quietSince[0]=now;
            return now-quietSince[0]>=4000;
        },25000);
        android.graphics.Rect handle=scannerHandle();
        shell("input tap "+handle.centerX()+" "+handle.centerY());
        awaitRadio("normal handle opened panel, not forced Search",this::smartPanelVisible,12000);
    }

    private android.widget.ImageView iconView(View root,String label){
        if(root instanceof android.widget.ImageView&&label.contentEquals(String.valueOf(root.getContentDescription())))
            return (android.widget.ImageView)root;
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                android.widget.ImageView v=iconView(group.getChildAt(i),label);if(v!=null)return v;
            }
        }
        return null;
    }
    private int[] measuredIcon(){
        int[] answer=new int[6];
        runOnMainSync(()->{
            android.widget.EditText edit=searchField();if(edit==null)return;
            android.widget.ListView rows=panelList(edit.getRootView());if(rows==null)return;
            android.widget.ImageView icon=iconView(rows,"App icon: Edge Test App");
            if(icon==null||!icon.isAttachedToWindow()||icon.getDrawable()==null)return;
            android.graphics.Rect visible=new android.graphics.Rect();
            if(!icon.getGlobalVisibleRect(visible))return;
            android.graphics.RectF drawn=new android.graphics.RectF(icon.getDrawable().getBounds());
            icon.getImageMatrix().mapRect(drawn);
            answer[0]=icon.getWidth();answer[1]=icon.getHeight();
            answer[2]=visible.width();answer[3]=visible.height();
            answer[4]=Math.round(drawn.width());answer[5]=Math.round(drawn.height());
        });
        return answer;
    }
    private int[] waitIcon(int expected)throws Exception{
        long until=SystemClock.elapsedRealtime()+6000L;int[] result;
        do{
            result=measuredIcon();
            if(result[0]==expected&&result[1]==expected&&result[2]==expected&&result[3]==expected
                    &&result[4]>=expected-2&&result[5]>=expected-2)return result;
            SystemClock.sleep(100L);
        }while(SystemClock.elapsedRealtime()<until);
        return result;
    }
    private void verifyIconSizing()throws Exception{
        android.content.Context c=getTargetContext();
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        prefs.edit().putBoolean("sidebar_handle_lock",false).putInt("sidebar_handle_open",0)
                .putInt("sidebar_handle_x",950).putInt("sidebar_handle_y",500)
                .putBoolean("keyboard_on_launch",false).putInt("tab",0)
                .putBoolean("reduce_motion",true).putInt("panel_entrance",5)
                .putBoolean("compact_panel",false).putBoolean("simple_panel",false)
                .putInt("panel_portrait_width",296).putInt("panel_portrait_height",620)
                .putInt("simple_panel_portrait_width",218).putInt("simple_panel_portrait_height",740)
                .putInt("app_icon_size_step",0).remove("panel_subtab").commit();
        startPersistentScannerHandle();
        Class<?> rollback=c.getClassLoader().loadClass(EDGE+".SettingsRollback");
        java.lang.reflect.Method set=rollback.getDeclaredMethod("set",android.content.Context.class,String.class,Object.class);set.setAccessible(true);
        for(int mode=0;mode<3;mode++){
            leaveSmartPanel();
            prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2)
                    .putInt("app_icon_size_step",0).putInt("tab",0).commit();
            tapNormalHandle();setSearch("Edge Test App");
            awaitRadio("actual fixture artwork in panel",()->measuredIcon()[0]>0,30000);
            int dp=Math.round((mode==2?50:34)*c.getResources().getDisplayMetrics().density);
            int previous=0;
            for(int step:new int[]{0,2,5}){
                final int chosen=step;
                runOnMainSync(()->{try{set.invoke(null,c,"app_icon_size_step",chosen);}catch(Exception e){throw new AssertionError(e);}});
                int expected=Math.round(dp*(1f+step*.4f));
                int[] b=waitIcon(expected);
                status("ICON_SIZE mode="+mode+" step="+step+" expected="+expected+" actual="+java.util.Arrays.toString(b));
                require(b[0]>0&&b[1]>0,"Fixture icon not rendered");
                if(strictIconSizing){
                    require(b[0]==expected&&b[1]==expected&&b[2]==expected&&b[3]==expected,
                            "Icon size/clipping mismatch "+java.util.Arrays.toString(b)+" expected "+expected);
                    require(b[4]>=expected-2&&b[5]>=expected-2,"Artwork did not fill scaled ImageView");
                    require(b[0]>previous,"Icon scaling not increasing");
                }
                previous=b[0];
            }
            leaveSmartPanel();tapNormalHandle();setSearch("Edge Test App");
            awaitRadio("actual reopened fixture artwork",()->measuredIcon()[0]>0,30000);
            int expected=Math.round(dp*3f);int[] b=waitIcon(expected);
            status("ICON_REOPEN mode="+mode+" expected="+expected+" actual="+java.util.Arrays.toString(b));
            if(strictIconSizing)require(b[0]==expected&&b[1]==expected&&b[2]==expected&&b[3]==expected,
                    "Icon size not retained after reopening panel");
        }
        leaveSmartPanel();
    }

    private View actualPanelRoot(){
        for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews())
            if(root.isShown()&&root.getClass().getName().equals(EDGE+".SidebarService$Panel"))return root;
        return null;
    }
    private Object value(Object target,String name)throws Exception{
        java.lang.reflect.Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(target);
    }
    private void value(Object target,String name,Object data)throws Exception{
        java.lang.reflect.Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);field.set(target,data);
    }
    private void call(Object target,String name)throws Exception{
        java.lang.reflect.Method method=target.getClass().getDeclaredMethod(name);method.setAccessible(true);method.invoke(target);
    }
    private int actualPanelTab(){
        java.util.concurrent.atomic.AtomicInteger selected=new java.util.concurrent.atomic.AtomicInteger(-99);
        runOnMainSync(()->{try{View root=actualPanelRoot();if(root!=null)selected.set((Integer)value(value(root,"this$0"),"selected"));}
            catch(Exception e){throw new AssertionError(e);}});
        return selected.get();
    }
    private boolean nativeFixtureBackground(){
        AtomicBoolean found=new AtomicBoolean();
        runOnMainSync(()->{try{View root=actualPanelRoot();if(root==null)return;
            Object service=value(root,"this$0");Map<?,?> map=(Map<?,?>)value(service,"recentTasks");
            found.set(Boolean.TRUE.equals(value(service,"recentSnapshotKnown"))&&Integer.valueOf(1).equals(map.get(FIXTURE)));
        }catch(Exception e){throw new AssertionError(e);}});
        return found.get();
    }
    /** Limit the test's rendered catalog to the real installed fixture only.
     * Do not fabricate running-task status: that comes from the real engine. */
    private java.util.List<Object> actualFixtureCatalog(Object service)throws Exception{
        java.util.List<?> installed=(java.util.List<?>)value(service,"catalog");
        java.util.ArrayList<Object> one=new java.util.ArrayList<>();
        if(installed!=null)for(Object item:installed){
            ComponentName name=(ComponentName)value(item,"name");
            if(name!=null&&FIXTURE.equals(name.getPackageName())&&name.getClassName().endsWith(".FixtureActivity")){
                one.add(item);break;
            }
        }
        return one;
    }
    private boolean actualFixtureCatalogReady(){
        AtomicBoolean ready=new AtomicBoolean();
        runOnMainSync(()->{try{View root=actualPanelRoot();
            if(root!=null)ready.set(actualFixtureCatalog(value(root,"this$0")).size()==1);
        }catch(Exception error){status("Catalog inspection unavailable: "+error.getClass().getSimpleName());}});
        return ready.get();
    }
    private void sparseActualPanel()throws Exception{
        // Native task snapshot can arrive before the app catalog scan. Wait
        // for the exact actual installed fixture, never mock readiness.
        awaitRadio("real installed fixture catalog complete",this::actualFixtureCatalogReady,60000);
        java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{
            try{
                View root=actualPanelRoot();require(root!=null,"Actual panel root missing");
                Object service=value(root,"this$0");
                java.util.List<Object> one=actualFixtureCatalog(service);
                require(one.size()==1,"Actual installed fixture catalog changed");
                value(service,"catalog",one);
                call(service,"applyRunningSnapshot");call(service,"renderList");
            }catch(Throwable error){failure.set(error);}
        });
        if(failure.get()!=null)throw new AssertionError(failure.get());
    }
    private void panelTabClick(String field,boolean compact){
        runOnMainSync(()->{try{
            View root=actualPanelRoot();require(root!=null,"Panel absent");
            View tab=(View)value(compact?root:value(root,"this$0"),field);
            require(tab.isShown()&&tab.performClick(),"Actual visible tab could not be clicked: "+field);
        }catch(Exception error){throw new AssertionError(error);}});
    }
    /** Use actual list geometry and ensure the gesture begins outside every
     * rendered card (or inside the first card when explicitly testing close). */
    private int[] panelGestureBounds(boolean card){
        final int[] out={0,0,0,0,0};
        runOnMainSync(()->{
            View root=actualPanelRoot();if(root==null)return;
            android.widget.ListView list=panelList(root);
            if(list==null||list.getHeight()<60||list.getWidth()<60||list.isLayoutRequested())return;
            int[] origin=new int[2];list.getLocationOnScreen(origin);
            View row=list.getChildCount()==0?null:list.getChildAt(0),last=list.getChildCount()==0?null:list.getChildAt(list.getChildCount()-1);
            int low=list.getPaddingTop(),high=list.getHeight()-list.getPaddingBottom();
            int y;
            if(card){
                if(row==null)return;
                y=(Math.max(low,row.getTop())+Math.min(high,row.getBottom()))/2;
            }else{
                if(last!=null)low=Math.max(low,last.getBottom()+list.getDividerHeight()+8);
                if(high-low<48)return;
                y=(low+high)/2;
            }
            int left=list.getPaddingLeft()+Math.max(12,list.getWidth()/7);
            int right=list.getWidth()-list.getPaddingRight()-Math.max(12,list.getWidth()/7);
            if(right-left<50)return;
            if(card){
                // Horizontal swipes on clickable descendants are now reserved;
                // exercise the genuine non-control row body in both directions.
                int top=Math.max(low,row.getTop())+simpleDp(5),bottom=Math.min(high,row.getBottom())-simpleDp(5);
                boolean found=false;
                for(int candidateY=top;candidateY<bottom;candidateY+=Math.max(3,simpleDp(4))){
                    if(list.pointToPosition(left,candidateY)==android.widget.AdapterView.INVALID_POSITION
                            ||list.pointToPosition(right,candidateY)==android.widget.AdapterView.INVALID_POSITION)continue;
                    if(!denseClickableAt(row,origin[0]+left,origin[1]+candidateY)
                            &&!denseClickableAt(row,origin[0]+right,origin[1]+candidateY)){
                        y=candidateY;found=true;break;
                    }
                }
                if(!found)return;
            }
            int position=list.pointToPosition((left+right)/2,y);
            if(card?position==android.widget.AdapterView.INVALID_POSITION:position!=android.widget.AdapterView.INVALID_POSITION)return;
            out[0]=origin[0]+left;out[1]=origin[0]+right;out[2]=origin[1]+y;out[3]=origin[1]+low;out[4]=origin[1]+high;
        });
        return out;
    }
    private int[] waitGestureBounds(boolean card)throws Exception{
        long end=SystemClock.elapsedRealtime()+12000;
        int[] rect=panelGestureBounds(card);
        while(rect[0]==0&&SystemClock.elapsedRealtime()<end){SystemClock.sleep(100);rect=panelGestureBounds(card);}
        require(rect[0]!=0,"No actual blank/card geometry for gesture card="+card);
        status("Actual "+(card?"card":"blank")+" gesture coordinates "+java.util.Arrays.toString(rect));
        return rect;
    }
    private void swipePanel(boolean left,boolean card)throws Exception{
        int[] p=waitGestureBounds(card);
        shell("input swipe "+(left?p[1]:p[0])+" "+p[2]+" "+(left?p[0]:p[1])+" "+p[2]+" 330");
    }
    private void panelVerticalOrMixed(boolean mixed)throws Exception{
        int[] p=waitGestureBounds(false);int x=(p[0]+p[1])/2;
        int range=Math.min(p[2]-p[3],p[4]-p[2]);
        require(range>25,"Insufficient blank space for mixed gesture");
        int dy=Math.min(range-4,90);
        if(!mixed)shell("input swipe "+x+" "+p[2]+" "+x+" "+(p[2]+dy)+" 320");
        else{
            // A real injected vertical-first gesture, then a horizontal move.
            // The first vertical classification must not become a tab swipe.
            long down=SystemClock.uptimeMillis();
            injectPanelMotion(down,MotionEvent.ACTION_DOWN,p[1],p[2]);
            SystemClock.sleep(60);injectPanelMotion(down,MotionEvent.ACTION_MOVE,p[1],p[2]+dy);
            SystemClock.sleep(60);injectPanelMotion(down,MotionEvent.ACTION_MOVE,p[0],p[2]+dy);
            SystemClock.sleep(60);injectPanelMotion(down,MotionEvent.ACTION_UP,p[0],p[2]+dy);
        }
    }
    private void injectPanelMotion(long down,int action,float x,float y){
        MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);
        event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        try{require(ui.injectInputEvent(event,true),"InputDispatcher refused actual panel gesture");}
        finally{event.recycle();}
    }
    private void expectTab(int expected,String description)throws Exception{
        awaitRadio(description,()->actualPanelTab()==expected,10000);
        SystemClock.sleep(220);
        require(actualPanelTab()==expected,description+" changed after release");
    }
    private void preparePanelTabs(int mode)throws Exception{
        if(smartPanelVisible())leaveSmartPanel();
        prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2)
            .putInt("tab",1).remove("panel_subtab").commit();
        tapNormalHandle();
        awaitRadio("actual panel visible",()->smartPanelVisible(),15000);
        if(mode!=2)awaitRadio("real native background fixture state",()->nativeFixtureBackground(),25000);
        else awaitRadio("actual installed fixture list",()->resultNames().size()>0,25000);
        sparseActualPanel();
    }
    private void verifyPanelTabSwipes()throws Exception{
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        prefs.edit().putBoolean("sidebar_handle_lock",false).putInt("sidebar_handle_open",0)
            .putInt("sidebar_handle_x",950).putInt("sidebar_handle_y",500)
            .putBoolean("keyboard_on_launch",false).putBoolean("reduce_motion",true).putInt("panel_entrance",5)
            .putBoolean("live_recents_enabled",true).putBoolean("live_recents_shizuku",true)
            .putBoolean("live_recents_root",false).putBoolean("web_search_recents",false)
            .putString("recent",FIXTURE+"/.FixtureActivity").commit();
        startPersistentScannerHandle();
        require(!shell("am start -W -n "+FIXTURE+"/.FixtureActivity").contains("Error:"),"Real background fixture launch failed");
        shell("input keyevent KEYCODE_HOME");SystemClock.sleep(1800);
        preparePanelTabs(0);
        panelTabClick("runningTab",false);expectTab(7,"Full Running");
        awaitRadio("actual one-card Running panel",()->resultNames().size()==1,15000);
        swipePanel(true,false);expectTab(2,"Blank swipe left Running to All apps");
        sparseActualPanel();
        swipePanel(false,false);expectTab(7,"Blank swipe right All apps to Running");
        swipePanel(false,false);expectTab(1,"Blank swipe right Running to Recent");
        swipePanel(true,false);expectTab(7,"Blank swipe left Recent to Running");
        panelVerticalOrMixed(false);expectTab(7,"Vertical blank swipe does not change tabs");
        panelVerticalOrMixed(true);expectTab(7,"Vertical-first mixed blank swipe does not change tabs");
        int[] q=waitGestureBounds(false);long down=SystemClock.uptimeMillis();
        injectPanelMotion(down,MotionEvent.ACTION_DOWN,q[1],q[2]);
        SystemClock.sleep(50);injectPanelMotion(down,MotionEvent.ACTION_MOVE,q[0],q[2]);
        SystemClock.sleep(50);injectPanelMotion(down,MotionEvent.ACTION_CANCEL,q[0],q[2]);
        expectTab(7,"Canceled blank swipe does not navigate");
        panelTabClick("pinnedTab",false);expectTab(0,"Full Pinned boundary");
        swipePanel(false,false);expectTab(0,"First visible tab does not wrap");
        panelTabClick("runningTab",false);
        // Card close is API35+ only. API34 card gestures must not become tabs.
        if(android.os.Build.VERSION.SDK_INT<35){
            swipePanel(true,true);expectTab(7,"API34 app card does not navigate");
            require(smartPanelVisible()&&nativeFixtureBackground()&&!packageDisabled(FIXTURE),
                    "Non-closable card swipe launched or disabled the background fixture");
            status("PASS: Android14 non-closable card horizontal swipe is a no-op, not an accidental tap.");
        }
        preparePanelTabs(1);
        panelTabClick("compactRunning",true);expectTab(7,"Compact Running");
        swipePanel(false,false);expectTab(1,"Compact blank swipe right to Recent");
        swipePanel(true,false);expectTab(7,"Compact blank swipe left to Running");
        swipePanel(true,false);expectTab(7,"Compact right boundary does not wrap");
        preparePanelTabs(2);
        int simpleBefore=actualPanelTab();
        swipePanel(true,false);expectTab(simpleBefore,"Simple has no hidden tab navigation");
        swipePanel(false,false);expectTab(simpleBefore,"Simple reverse swipe preserves mode");
        // Real close path and package state, not an instrumented close callback.
        if(android.os.Build.VERSION.SDK_INT>=35){
            preparePanelTabs(0);panelTabClick("runningTab",false);expectTab(7,"Full card close setup");
            require(nativeFixtureBackground(),"Fixture not genuinely background before card dismissal");
            swipePanel(true,true);
            awaitRadio("Actual selected background task removed by card swipe",()->{
                try{
                    String actual=shell("dumpsys activity activities");
                    for(String line:actual.split("\n"))if(line.contains("ActivityRecord{")&&line.contains(FIXTURE+"/.FixtureActivity"))return false;
                    return true;
                }catch(Exception e){return false;}
            },20000);
            require(!packageDisabled(FIXTURE),"Card close froze the app");
            require(actualPanelTab()!=2,"Card swipe incorrectly changed to All apps");
            status("PASS: actual card swipe closes only the native background fixture task, not a tab, and does not disable the package.");
        }else{
            // Actual app stops on this disposable test device, not a fabricated
            // snapshot. Hidden Running must be skipped on the next swipe.
            leaveSmartPanel();shell("am force-stop "+FIXTURE);prefs.edit().putBoolean("simple_panel",false).putBoolean("compact_panel",false).putInt("tab",1).commit();tapNormalHandle();
        }
        sparseActualPanel();
        awaitRadio("Running hidden after actual fixture task removal",()->{
            AtomicBoolean hidden=new AtomicBoolean();
            runOnMainSync(()->{try{View root=actualPanelRoot();if(root!=null)hidden.set(!((View)value(value(root,"this$0"),"runningTab")).isShown());}
                catch(Exception e){throw new AssertionError(e);}});
            return hidden.get();
        },15000);
        if(actualPanelTab()!=1)panelTabClick("recentTab",false);
        sparseActualPanel();
        swipePanel(true,false);expectTab(2,"Swipe skips hidden Running tab");
        leaveSmartPanel();
    }

    /** Real dense Recents test: never fabricate running or visible-card state. */
    private static final class DenseGesture {
        final int x,y,endX,position;final String pkg,label;final boolean green;
        DenseGesture(int x,int y,int endX,int position,String pkg,String label,boolean green){
            this.x=x;this.y=y;this.endX=endX;this.position=position;this.pkg=pkg;this.label=label;this.green=green;
        }
        @Override public String toString(){return pkg+" row="+position+" green="+green+" ("+x+","+y+")->"+endX;}
    }
    private boolean denseClickableAt(View root,int x,int y){
        if(!(root instanceof ViewGroup))return false;
        ViewGroup group=(ViewGroup)root;
        for(int i=0;i<group.getChildCount();i++){
            View child=group.getChildAt(i);android.graphics.Rect bounds=screenRect(child);
            if(!child.isShown()||!bounds.contains(x,y))continue;
            if(child.isClickable()||child.isLongClickable()||denseClickableAt(child,x,y))return true;
        }
        return false;
    }
    private DenseGesture actualDensePoint(boolean green,boolean left){
        final java.util.concurrent.atomic.AtomicReference<DenseGesture> result=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{try{
            View panel=actualPanelRoot();if(panel==null)return;
            android.widget.ListView list=panelList(panel);if(list==null||list.isLayoutRequested()||!list.isShown())return;
            android.graphics.Rect viewport=screenRect(list);if(viewport.isEmpty())return;
            int[] origin=new int[2];list.getLocationOnScreen(origin);
            for(int i=0;i<list.getChildCount();i++){
                View row=list.getChildAt(i);int pos=list.getFirstVisiblePosition()+i;
                Object entry=list.getItemAtPosition(pos);ComponentName name=(ComponentName)value(entry,"name");
                if(name==null)continue;String pkg=name.getPackageName();
                if(green?!FIXTURE.equals(pkg):!pkg.startsWith(PROFILE_PKG))continue;
                View dot=(View)value(row,"running");if(dot.isShown()!=green)continue;
                android.graphics.Rect b=screenRect(row);if(!b.intersect(viewport)||b.height()<simpleDp(25))continue;
                int end=left?b.left+simpleDp(12):b.right-simpleDp(12);
                int startMin=left?b.centerX():b.left+simpleDp(10),startMax=left?b.right-simpleDp(10):b.centerX();
                for(int y=b.top+simpleDp(7);y<b.bottom-simpleDp(7);y+=Math.max(3,simpleDp(5))){
                    for(int x=startMin;x<=startMax;x+=Math.max(5,simpleDp(9))){
                        if(Math.abs(end-x)<Math.max(simpleDp(95),list.getWidth()/3))continue;
                        if(list.pointToPosition(x-origin[0],y-origin[1])!=pos||denseClickableAt(row,x,y))continue;
                        String label=String.valueOf(((android.widget.TextView)value(row,"label")).getText());
                        result.set(new DenseGesture(x,y,end,pos,pkg,label,green));return;
                    }
                }
            }
        }catch(Exception e){throw new AssertionError(e);}});
        return result.get();
    }
    private DenseGesture waitDensePoint(boolean green,boolean left)throws Exception{
        final java.util.concurrent.atomic.AtomicReference<DenseGesture> point=new java.util.concurrent.atomic.AtomicReference<>();
        awaitRadio("actual rendered "+(green?"green fixture":"non-green card body")+" with non-control swipe origin",()->{
            point.set(actualDensePoint(green,left));return point.get()!=null;
        },15000);
        status("DENSE_GESTURE "+point.get());return point.get();
    }
    private void denseSelectVisibleOwner(boolean green){
        runOnMainSync(()->{try{
            android.widget.ListView list=panelList(actualPanelRoot());require(list!=null,"Dense list missing");
            for(int i=0;i<list.getCount();i++){
                ComponentName name=(ComponentName)value(list.getItemAtPosition(i),"name");
                if(name!=null&&(green?FIXTURE.equals(name.getPackageName()):name.getPackageName().startsWith(PROFILE_PKG))){
                    list.setSelection(i);return;
                }
            }
            throw new AssertionError("Required fixture not in real recent adapter");
        }catch(Exception e){throw new AssertionError(e);}});
    }
    private boolean nativeDenseTaskPresent(String pkg)throws Exception{
        for(String line:shell("dumpsys activity activities").split("\n"))if(line.contains("ActivityRecord{")&&line.contains(pkg+"/"))return true;
        return false;
    }
    private void denseSwipe(DenseGesture p)throws Exception{
        shell("input swipe "+p.x+" "+p.y+" "+p.endX+" "+p.y+" 330");
    }
    private void denseNoNavigation(int tab,DenseGesture p,boolean taskBefore,String why)throws Exception{
        expectTab(tab,why);require(smartPanelVisible(),why+" closed the actual panel");
        require(!packageDisabled(p.pkg),why+" disabled the app");
        require(nativeDenseTaskPresent(p.pkg)==taskBefore,why+" unexpectedly launched or removed its native task");
    }
    private void reopenDenseRecent(int mode)throws Exception{
        if(smartPanelVisible())leaveSmartPanel();
        prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2)
            .putInt("tab",1).remove("panel_subtab").commit();
        require(!shell("am start -W -n "+FIXTURE+"/.FixtureActivity").contains("Error:"),"Fixture background start failed");
        shell("input keyevent KEYCODE_HOME");SystemClock.sleep(400);
        tapNormalHandle();profileAwaitPanel(100);
        awaitRadio("native fixture runs in background on dense Recents",this::nativeFixtureBackground,25000);
        require(actualPanelTab()==1,"Dense Recent entry not selected");
    }
    private void denseRecentTab(int mode)throws Exception{
        if(actualPanelTab()!=1){
            require(mode!=2,"Simple has no tab to click");panelTabClick(mode==1?"compactRecent":"recentTab",mode==1);expectTab(1,"Actual Recent tab restored");
        }
        profileAwaitPanel(100);denseSelectVisibleOwner(false);
    }
    private void denseMenuAndTap(int mode)throws Exception{
        denseRecentTab(mode);DenseGesture p=waitDensePoint(false,true);boolean existed=nativeDenseTaskPresent(p.pkg);
        shell("input swipe "+p.x+" "+p.y+" "+p.x+" "+p.y+" 720");
        awaitRadio("actual app long-press menu",()->{
            AtomicBoolean found=new AtomicBoolean();runOnMainSync(()->{
                for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                    View b=findText(root,"Rename app");if(b!=null&&b.isShown()){found.set(true);break;}
                }
            });return found.get();
        },10000);
        require(nativeDenseTaskPresent(p.pkg)==existed,"Long press accidentally opened app");
        awaitRadio("dismiss actual app menu",()->clickEdgeText("Cancel"),10000);
        expectTab(1,"Long press menu did not navigate tabs");
        denseSelectVisibleOwner(false);p=waitDensePoint(false,true);
        shell("input tap "+p.x+" "+p.y);
        final String pkg=p.pkg,owner=profileOwnerLabel(pkg.substring(PROFILE_PKG.length()));
        awaitRadio("actual card body tap opened right app",()->{
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();return root!=null&&pkg.contentEquals(root.getPackageName())&&containsHandoffText(root,"Profile recipient "+owner+" action ",0);
        },20000);
        require(!smartPanelVisible(),"Card tap kept panel visible");
        shell("am force-stop "+pkg);shell("input keyevent KEYCODE_HOME");
        status("PASS: dense native long press menu and ordinary body tap mode="+mode);
    }
    private void denseChildControl(int mode)throws Exception{
        denseRecentTab(mode);
        final java.util.concurrent.atomic.AtomicReference<DenseGesture> point=new java.util.concurrent.atomic.AtomicReference<>();
        awaitRadio("actual rendered static shortcut control",()->{
            runOnMainSync(()->{try{
                android.widget.ListView list=panelList(actualPanelRoot());if(list==null)return;
                android.graphics.Rect viewport=screenRect(list);if(viewport.isEmpty())return;
                for(int i=0;i<list.getChildCount();i++){
                    View row=list.getChildAt(i);int pos=list.getFirstVisiblePosition()+i;String owner=profileOwnerAt(list,pos);if(owner==null)continue;
                    View dot=(View)value(row,"running");if(dot.isShown())continue;
                    View b=findText(row,"Profile shortcut "+profileOwnerLabel(owner)+"-1");
                    if(b==null||!b.isShown()||!b.isClickable())continue;
                    android.graphics.Rect r=screenRect(b);if(!r.intersect(viewport)||r.width()<simpleDp(15)||r.height()<simpleDp(16))continue;
                    int x=r.centerX(),y=r.centerY(),end=x<viewport.centerX()?viewport.right-simpleDp(12):viewport.left+simpleDp(12);
                    if(Math.abs(x-end)<Math.max(simpleDp(75),list.getWidth()/4))continue;
                    point.set(new DenseGesture(x,y,end,pos,PROFILE_PKG+owner,"Profile shortcut "+profileOwnerLabel(owner)+"-1",false));return;
                }
            }catch(Exception e){throw new AssertionError(e);}});return point.get()!=null;
        },20000);
        DenseGesture p=point.get();boolean before=nativeDenseTaskPresent(p.pkg);
        denseSwipe(p);denseNoNavigation(1,p,before,"Horizontal shortcut-origin drag reserved for child in mode "+mode);
        // Use actual bound button again, with fresh bounds after release.
        final java.util.concurrent.atomic.AtomicReference<android.graphics.Rect> tap=new java.util.concurrent.atomic.AtomicReference<>();
        awaitRadio("same actual shortcut button after drag",()->{
            runOnMainSync(()->{try{
                android.widget.ListView list=panelList(actualPanelRoot());if(list==null)return;
                for(int i=0;i<list.getChildCount();i++){
                    View row=list.getChildAt(i);String owner=profileOwnerAt(list,list.getFirstVisiblePosition()+i);
                    if(owner==null||!(PROFILE_PKG+owner).equals(p.pkg))continue;
                    View b=findText(row,p.label);
                    if(b!=null&&b.isShown()&&b.isClickable()){
                        android.graphics.Rect r=screenRect(b);if(r.intersect(screenRect(list))&&!r.isEmpty()){tap.set(r);return;}
                    }
                }
            }catch(Exception e){throw new AssertionError(e);}});return tap.get()!=null;
        },10000);
        profileTap(tap.get());final String owner=profileOwnerLabel(p.pkg.substring(PROFILE_PKG.length()));
        awaitRadio("actual child tap opens exact static shortcut action",()->{
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();return root!=null&&p.pkg.contentEquals(root.getPackageName())&&containsHandoffText(root,"Profile recipient "+owner+" action "+p.pkg+".OPEN_1",0);
        },20000);
        require(!smartPanelVisible(),"Shortcut tap kept panel visible");
        shell("am force-stop "+p.pkg);shell("input keyevent KEYCODE_HOME");
        status("PASS: child-origin horizontal drag does not navigate/launch; child tap opens exact action mode="+mode);
    }
    private void denseMark(String phase){denseStep=phase;denseStepAt.set(SystemClock.elapsedRealtime());status("DENSE_PHASE "+phase);}
    private void verifyDenseCardTabSwipes()throws Exception{
        denseMark("initial setup mode="+denseCardMode);
        final java.util.concurrent.atomic.AtomicBoolean done=new java.util.concurrent.atomic.AtomicBoolean();
        Thread watchdog=new Thread(()->{
            long reported=-1;
            while(!done.get()){
                SystemClock.sleep(5000);long mark=denseStepAt.get();
                if(!done.get()&&mark!=reported&&SystemClock.elapsedRealtime()-mark>70000){
                    reported=mark;android.util.Log.e("DenseGestureWatchdog","Stalled phase: "+denseStep);
                    for(java.util.Map.Entry<Thread,StackTraceElement[]> e:Thread.getAllStackTraces().entrySet()){
                        StringBuilder stack=new StringBuilder(e.getKey().getName()).append(" ").append(e.getKey().getState());
                        for(StackTraceElement frame:e.getValue())stack.append("\n  ").append(frame);
                        android.util.Log.e("DenseGestureWatchdog",stack.toString());
                    }
                }
            }
        },"dense-test-watchdog");watchdog.setDaemon(true);watchdog.start();
        try{verifyDenseCardTabSwipesBody();}finally{done.set(true);watchdog.interrupt();}
    }
    private void verifyDenseCardTabSwipesBody()throws Exception{
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        prefs.edit().putBoolean("sidebar_handle_lock",false).putInt("sidebar_handle_open",0)
            .putInt("sidebar_handle_x",950).putInt("sidebar_handle_y",500).putBoolean("keyboard_on_launch",false)
            .putBoolean("reduce_motion",true).putInt("panel_entrance",5).putBoolean("live_recents_enabled",true)
            .putBoolean("live_recents_shizuku",true).putBoolean("live_recents_root",false).putBoolean("web_search_recents",false)
            .putBoolean("panel_show_app_shortcuts",true).putInt("recent_limit",100).putString("pins","").putInt("tab",1).commit();
        denseMark("persistent handle and real publisher catalog");startPersistentScannerHandle();tapNormalHandle();
        final java.util.ArrayList<String> realKeys=new java.util.ArrayList<>();
        awaitRadio("at least 100 genuine launcher routes from eight installed profile publishers",()->{
            runOnMainSync(()->{try{
                View root=actualPanelRoot();if(root==null)return;List<?> catalog=(List<?>)value(value(root,"this$0"),"catalog");if(catalog==null)return;
                for(Object entry:catalog){ComponentName name=(ComponentName)value(entry,"name");String key=(String)value(entry,"key");
                    if(name!=null&&name.getPackageName().startsWith(PROFILE_PKG)&&!realKeys.contains(key))realKeys.add(key);
                }
            }catch(Exception e){throw new AssertionError(e);}});return realKeys.size()>=100;
        },60000);
        leaveSmartPanel();String fixtureKey=new ComponentName(FIXTURE,FIXTURE+".FixtureActivity").flattenToString();
        realKeys.remove(fixtureKey);realKeys.add(0,fixtureKey);int genuine=realKeys.size();
        while(realKeys.size()<1000)realKeys.add("uninstalled.dense.fixture"+realKeys.size()+"/.OldActivity");
        SharedPreferences.Editor edit=prefs.edit().putString("recent",String.join("\n",realKeys));long now=System.currentTimeMillis();
        for(int i=0;i<realKeys.size();i++)edit.putString("recent_time:"+realKeys.get(i),Long.toString(now-2000L*i));edit.commit();
        status("DENSE_HISTORY genuine_launchers="+genuine+" retained=1000 visible=100");
        for(int mode=0;mode<3;mode++){
            if(denseCardMode>=0&&denseCardMode!=mode)continue;
            denseMark("mode="+mode+" dense Recents non-green navigation");
            reopenDenseRecent(mode);denseSelectVisibleOwner(false);
            DenseGesture p=waitDensePoint(false,true);boolean before=nativeDenseTaskPresent(p.pkg);denseSwipe(p);
            if(mode==2)denseNoNavigation(1,p,before,"Simple non-green left swipe has no hidden navigation");
            else{expectTab(7,"Dense non-green left card body swipe moves Recent to Running");require(smartPanelVisible()&&nativeDenseTaskPresent(p.pkg)==before,"Non-green tab swipe opened or removed a task");}
            denseRecentTab(mode);p=waitDensePoint(false,false);before=nativeDenseTaskPresent(p.pkg);denseSwipe(p);
            if(mode==0){expectTab(0,"Dense Full non-green right swipe Recent to Pinned");require(nativeDenseTaskPresent(p.pkg)==before,"Non-green right swipe affected task");}
            else denseNoNavigation(1,p,before,"Compact boundary/Simple reverse card swipe remains on Recent");
            if(mode==0){
                denseMark("Full All apps actual plain-card directions");panelTabClick("allTab",false);expectTab(2,"Full actual All apps selected");
                profileAwaitPanel(100);denseSelectVisibleOwner(false);p=waitDensePoint(false,false);before=nativeDenseTaskPresent(p.pkg);
                denseSwipe(p);expectTab(7,"Full All apps non-green card right swipe moves to visible Running");
                require(nativeDenseTaskPresent(p.pkg)==before,"All apps right swipe affected native task");
                panelTabClick("allTab",false);expectTab(2,"Full All apps restored");
                profileAwaitPanel(100);denseSelectVisibleOwner(false);p=waitDensePoint(false,true);before=nativeDenseTaskPresent(p.pkg);
                denseSwipe(p);expectTab(3,"Full All apps non-green card left swipe moves to Disabled");
                require(nativeDenseTaskPresent(p.pkg)==before,"All apps left swipe affected native task");
                status("PASS: Full All apps actual non-green card swipes reach Running and Disabled.");
            }
            denseRecentTab(mode);p=waitDensePoint(false,true);before=nativeDenseTaskPresent(p.pkg);
            denseMark("mode="+mode+" cancellation, threshold, vertical");
            // Cancellation and below-threshold drags are not navigation, taps or close.
            long down=SystemClock.uptimeMillis();injectPanelMotion(down,MotionEvent.ACTION_DOWN,p.x,p.y);
            SystemClock.sleep(50);injectPanelMotion(down,MotionEvent.ACTION_MOVE,p.endX,p.y);
            SystemClock.sleep(50);injectPanelMotion(down,MotionEvent.ACTION_CANCEL,p.endX,p.y);
            denseNoNavigation(1,p,before,"Canceled dense card swipe");
            int small=p.x+((p.endX<p.x)?-simpleDp(28):simpleDp(28));
            shell("input swipe "+p.x+" "+p.y+" "+small+" "+p.y+" 330");
            denseNoNavigation(1,p,before,"Below-threshold horizontal card drag");
            String old=currentScrollFrame();android.graphics.Rect viewport=scrollViewport();
            int endY=viewport.top+simpleDp(15);
            if(p.y-endY<simpleDp(60)){endY=viewport.bottom-simpleDp(15);}
            require(Math.abs(endY-p.y)>simpleDp(60),"Not enough real viewport for vertical swipe");
            shell("input swipe "+p.x+" "+p.y+" "+p.x+" "+endY+" 340");
            awaitRadio("real dense vertical scroll moved cards",()->{String frame=currentScrollFrame();return frame!=null&&!frame.equals(old);},10000);
            denseNoNavigation(1,p,before,"Vertical card scroll isolation");
            status("PASS: dense non-green swipes, boundary, cancellation and vertical isolation mode="+mode);
            // Green dot path must remain reserved in both directions, including
            // platforms that cannot close that task and Simple without tabs.
            for(boolean left:new boolean[]{true,false}){
                denseMark("mode="+mode+" actual green close left="+left);
                reopenDenseRecent(mode);denseSelectVisibleOwner(true);p=waitDensePoint(true,left);
                require(nativeDenseTaskPresent(FIXTURE)&&nativeFixtureBackground(),"Green dot isn't a real native background task");
                denseSwipe(p);
                if(android.os.Build.VERSION.SDK_INT>=35){
                    awaitRadio("actual swiped green background task removed",()->{try{return !nativeDenseTaskPresent(FIXTURE);}catch(Exception e){return false;}},20000);
                    require(smartPanelVisible()&&actualPanelTab()==1&&!packageDisabled(FIXTURE),"Green close navigated, closed panel or disabled package");
                }else denseNoNavigation(1,p,true,"API34 genuine green task swipe reserved no-op");
                status("PASS: actual green card swipe mode="+mode+" left="+left+" api="+android.os.Build.VERSION.SDK_INT);
            }
            denseMark("mode="+mode+" actual long press and ordinary launch");reopenDenseRecent(mode);denseMenuAndTap(mode);
            denseMark("mode="+mode+" child-control horizontal and exact shortcut tap");reopenDenseRecent(mode);denseChildControl(mode);
            require(prefs.getString("recent","").split("\n").length>=1000,"Dense history truncated by gesture/launch");
        }
        if(smartPanelVisible())leaveSmartPanel();
    }

    // A Choreographer callback observes actual main-looper vsync availability; it
    // is not a presented GPU/compositor frame. Native FrameTimeline is parsed
    // independently on the host. No screenshots or dumpsys calls during a phase.
    private final class FrameProbe implements android.view.Choreographer.FrameCallback,
            android.view.ViewTreeObserver.OnDrawListener {
        final ArrayList<Long> callbacks=new ArrayList<>(),draws=new ArrayList<>(),deadlines=new ArrayList<>();
        final int mode,style,direction,trial;
        final String stage;
        View root;
        android.widget.ListView measuredList;
        java.lang.reflect.Field entranceField,progressField;
        boolean active,hardware,seenEntrance,finishedEntrance;
        int width,height,rows,first,drawN;
        float hz=60f,minProgress=1f,maxProgress=0f;
        long begin,end,beginMono,inputEnd;
        FrameProbe(int mode,int style,int direction,int trial,String stage){
            this.mode=mode;this.style=style;this.direction=direction;this.trial=trial;this.stage=stage;
        }
        void observePanel(){
            if(root==null){
                View candidate=actualPanelRoot();if(candidate==null)return;
                root=candidate;measuredList=panelList(root);
                hardware=root.isHardwareAccelerated();
                if(root.getDisplay()!=null)hz=root.getDisplay().getRefreshRate();
                try {
                    entranceField=root.getClass().getDeclaredField("entrance");entranceField.setAccessible(true);
                    progressField=root.getClass().getDeclaredField("entranceProgress");progressField.setAccessible(true);
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                root.getViewTreeObserver().addOnDrawListener(this);
            }
            if(!root.isAttachedToWindow())return;
            hardware=root.isHardwareAccelerated();
            width=Math.max(width,root.getWidth());height=Math.max(height,root.getHeight());
            if(measuredList==null)measuredList=panelList(root);
            if(measuredList!=null){rows=Math.max(rows,measuredList.getCount());first=measuredList.getFirstVisiblePosition();}
            try{
                if(entranceField.get(root)!=null){
                    seenEntrance=true;float p=progressField.getFloat(root);
                    minProgress=Math.min(minProgress,p);maxProgress=Math.max(maxProgress,p);
                }else if(seenEntrance)finishedEntrance=true;
            }catch(IllegalAccessException e){throw new AssertionError(e);}
        }
        void start(){
            runOnMainSync(()->{
                active=true;begin=SystemClock.elapsedRealtimeNanos();beginMono=System.nanoTime();
                observePanel();
                android.view.Choreographer.getInstance().postFrameCallback(this);
            });
        }
        @Override public void doFrame(long frameTimeNanos){
            if(!active)return;
            long now=System.nanoTime();
            callbacks.add(now);
            // FrameTimeNanos uses MONOTONIC; wall elapsed marker uses BOOTTIME
            // for Perfetto. Callback lateness uses MONOTONIC only.
            deadlines.add(Math.max(0L,now-frameTimeNanos));
            observePanel();
            android.view.Choreographer.getInstance().postFrameCallback(this);
        }
        @Override public void onDraw(){
            if(active){draws.add(System.nanoTime());drawN++;}
        }
        void stop(){
            runOnMainSync(()->{
                observePanel();end=SystemClock.elapsedRealtimeNanos();active=false;
                android.view.Choreographer.getInstance().removeFrameCallback(this);
                if(root!=null){
                    android.view.ViewTreeObserver observer=root.getViewTreeObserver();
                    if(observer.isAlive())observer.removeOnDrawListener(this);
                }
            });
        }
        void report()throws Exception{
            double budget=1000d/Math.max(1f,hz);
            org.json.JSONObject j=new org.json.JSONObject();
            j.put("mode",mode).put("style",style).put("direction",direction).put("speed",2)
                .put("stage",stage).put("trial",trial).put("input",stage.equals("close")?"rendered_control_click":stage.startsWith("simple_")?"real_search_view":"shell_touch")
                .put("begin_ns",begin).put("end_ns",end)
                .put("elapsed_ms",Math.round((end-begin)/1e6)).put("hz",hz)
                .put("hardware",hardware).put("width",width).put("height",height)
                .put("rows",rows).put("first",first).put("entrance_seen",seenEntrance)
                .put("entrance_completed",finishedEntrance).put("min_progress",minProgress)
                .put("max_progress",maxProgress).put("callback_frames",callbacks.size())
                .put("draw_frames",drawN).put("callback",frameGaps(callbacks,budget))
                .put("draw",frameGaps(draws,budget)).put("dispatch_lateness",frameValues(deadlines,budget));
            j.put("repeats",profileRepeats);
            if(stage.startsWith("scroll_")){
                long cap=Math.min(end,begin+500_000_000L),monoCap=beginMono+cap-begin;
                ArrayList<Long> fixedCallbacks=new ArrayList<>(),fixedDraws=new ArrayList<>();
                for(long t:callbacks)if(t<=monoCap)fixedCallbacks.add(t);
                for(long t:draws)if(t<=monoCap)fixedDraws.add(t);
                j.put("fixed_end_ns",cap).put("input_end_ns",inputEnd)
                    .put("fixed_callback",frameGaps(fixedCallbacks,budget)).put("fixed_draw",frameGaps(fixedDraws,budget));
            }
            status("PROFILE_PHASE "+j.toString());
        }
    }
    private org.json.JSONObject frameValues(List<Long> values,double budget)throws Exception{
        org.json.JSONObject j=new org.json.JSONObject();j.put("samples",values.size());
        if(values.isEmpty())return j;
        List<Long> sorted=new ArrayList<>(values);java.util.Collections.sort(sorted);
        long threshold=(long)(1.5*budget*1e6);int slow=0;
        for(long gap:values)if(gap>threshold)slow++;
        j.put("p50_ms",sorted.get((int)Math.ceil(.5*sorted.size())-1)/1e6)
            .put("p95_ms",sorted.get((int)Math.ceil(.95*sorted.size())-1)/1e6)
            .put("max_ms",sorted.get(sorted.size()-1)/1e6)
            .put("over_1_5_refresh",slow).put("budget_ms",budget);
        return j;
    }
    private org.json.JSONObject frameGaps(List<Long> points,double budget)throws Exception{
        List<Long> gaps=new ArrayList<>();
        for(int i=1;i<points.size();i++)if(points.get(i)>points.get(i-1))gaps.add(points.get(i)-points.get(i-1));
        return frameValues(gaps,budget);
    }
    private boolean profilePanelReady(int expectedRows,boolean requireEntranceFinished){
        AtomicBoolean ready=new AtomicBoolean();
        runOnMainSync(()->{
            View root=actualPanelRoot();if(root==null||root.getWidth()<1||root.getHeight()<1)return;
            android.widget.ListView list=panelList(root);
            if(list==null||list.getCount()<expectedRows||list.getChildCount()<1||list.getChildAt(0).getHeight()<1)return;
            try{if(requireEntranceFinished&&value(root,"entrance")!=null)return;}catch(Exception e){throw new AssertionError(e);}
            ready.set(true);
        });
        return ready.get();
    }
    private void profileAwaitPanel(int expectedRows)throws Exception{
        long until=SystemClock.elapsedRealtime()+16000L;
        while(SystemClock.elapsedRealtime()<until){
            if(profilePanelReady(expectedRows,true))return;
            SystemClock.sleep(45);
        }
        throw new AssertionError("Actual animated overlay did not settle with "+expectedRows+" rows");
    }
    private boolean profileScrollIdle(){
        AtomicBoolean idle=new AtomicBoolean();
        runOnMainSync(()->{
            View root=actualPanelRoot();if(root==null)return;
            View list=panelList(root);if(list==null)return;
            try{idle.set(!Boolean.TRUE.equals(value(list,"scrolling"))&&!Boolean.TRUE.equals(value(list,"touching")));}
            catch(Exception e){throw new AssertionError(e);}
        });return idle.get();
    }
    private int profileFirst(){
        java.util.concurrent.atomic.AtomicInteger first=new java.util.concurrent.atomic.AtomicInteger(-1);
        runOnMainSync(()->{
            View root=actualPanelRoot();if(root==null)return;
            android.widget.ListView list=panelList(root);if(list!=null)first.set(list.getFirstVisiblePosition());
        });
        return first.get();
    }
    private void profileTap(android.graphics.Rect target)throws Exception{
        require(target!=null&&!target.isEmpty(),"Missing actual screen click target");
        // AOSP14/16 UiAutomation.injectInputEvent refused some overlay
        // ACTION_DOWN events despite valid geometry, while real shell touch
        // dispatch is the existing validated route. Use the same route for
        // every profile version and still require visible state change.
        String result=shell("input tap "+target.centerX()+" "+target.centerY());
        require(result.trim().isEmpty(),"Shell touch dispatch failed: "+result);
    }
    private void profileClickVisibleClose(){
        runOnMainSync(()->{
            try {
                View root=actualPanelRoot();require(root!=null,"Actual close control panel absent");
                View close=(View)value(root,"dismissButton");
                require(close!=null&&close.isAttachedToWindow()&&close.isShown()&&close.isEnabled()
                    &&close.getWidth()>0&&close.getHeight()>0&&close.performClick(),
                    "Actual rendered footer close control refused click dispatch");
            }catch(Exception e){throw new AssertionError(e);}
        });
    }
    /** Capture geometry outside the timed interval, then send actual touchscreen events. */
    private android.graphics.Rect profileTabBounds(String field,boolean compact)throws Exception{
        final android.graphics.Rect r=new android.graphics.Rect();
        runOnMainSync(()->{
            try{
                View root=actualPanelRoot();if(root==null)return;
                View tab=(View)value(compact?root:value(root,"this$0"),field);
                if(tab!=null&&tab.isShown()&&tab.isEnabled()&&tab.getLocalVisibleRect(r)){
                    int[] xy=new int[2];tab.getLocationOnScreen(xy);r.offset(xy[0],xy[1]);
                }
            }catch(Exception e){throw new AssertionError(e);}
        });
        require(!r.isEmpty(),"Actual visible tab bounds missing "+field);
        return r;
    }
    private android.graphics.Rect profileResultBounds(String label){
        final android.graphics.Rect r=new android.graphics.Rect();
        runOnMainSync(()->{
            View root=actualPanelRoot();if(root==null)return;
            android.widget.ListView lv=panelList(root);if(lv==null)return;
            for(int i=0;i<lv.getChildCount();i++){
                View child=lv.getChildAt(i);View match=findText(child,label);
                if(match!=null&&match.isShown()&&match.getLocalVisibleRect(r)){
                    int[] xy=new int[2];match.getLocationOnScreen(xy);r.offset(xy[0],xy[1]);break;
                }
            }
        });return r;
    }
    private void profileClose(int mode,int style,int direction,int trial)throws Exception{
        // Close via the panel's real footer button, not Home. Closing is
        // immediate by design; do not assert an absent exit animation. This
        // also avoids a delayed HOME broadcast racing the next handle tap.
        FrameProbe p=new FrameProbe(mode,style,direction,trial,"close");
        p.start();try{
            profileClickVisibleClose();
            long end=SystemClock.elapsedRealtime()+8000L;
            while(smartPanelVisible()&&SystemClock.elapsedRealtime()<end)SystemClock.sleep(40);
            require(!smartPanelVisible(),"Actual panel did not close");
        }finally{p.stop();p.report();}
        SystemClock.sleep(350);
    }
    private void profileScroll(int mode,int style,int direction,int trial,boolean down)throws Exception{
        android.graphics.Rect r=scrollViewport();
        require(!r.isEmpty()&&r.height()>simpleDp(100),"Actual view too small for swipe "+r);
        int first=profileFirst();String before=currentScrollFrame();
        int x=r.centerX(),from=r.top+r.height()*(down?4:1)/5,to=r.top+r.height()*(down?1:4)/5;
        FrameProbe p=new FrameProbe(mode,style,direction,trial,down?"scroll_down":"scroll_up");
        p.start();try{
            shell("input swipe "+x+" "+from+" "+x+" "+to+" 340");
            p.inputEnd=SystemClock.elapsedRealtimeNanos();
            long until=SystemClock.elapsedRealtime()+2400;
            SystemClock.sleep(80);
            while(!profileScrollIdle()&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(50);
            require(!java.util.Objects.equals(before,currentScrollFrame())||first!=profileFirst(),"Actual scrolling did not move rows");
        }finally{p.stop();p.report();}
    }
    private void profileTabTransition(int mode,int style,int direction)throws Exception{
        if(mode==2){
            // Simple intentionally has no tab strip. Exercise its real search/
            // clear transition instead and label it accurately.
            FrameProbe search=new FrameProbe(mode,style,direction,0,"simple_search");
            search.start();try{
                setSearch("Edge Test App");
                awaitRadio("Simple search results",()->resultNames().contains("Edge Test App"),12000);
            }finally{search.stop();search.report();}
            FrameProbe clear=new FrameProbe(mode,style,direction,0,"simple_clear");
            clear.start();try{setSearch("");profileAwaitPanel(100);}
            finally{clear.stop();clear.report();}
            return;
        }
        if(mode==0){
            panelTabClick("pinnedTab",false);
            expectTab(0,"Full Pinned");
        }else{
            awaitRadio("Compact actual native running state",this::nativeFixtureBackground,30000);
            panelTabClick("compactRunning",true);expectTab(7,"Compact Running");
        }
        int[] r=waitGestureBounds(false);
        FrameProbe p=new FrameProbe(mode,style,direction,0,"tab_swipe_to_recent");
        p.start();try{
            int from=mode==0?r[1]:r[0],to=mode==0?r[0]:r[1];
            shell("input swipe "+from+" "+r[2]+" "+to+" "+r[2]+" 340");
            long until=SystemClock.elapsedRealtime()+8000L;
            while(actualPanelTab()!=1&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(45);
            require(actualPanelTab()==1,"Actual blank-body tab swipe did not navigate to Recent");
            profileAwaitPanel(100);
        }finally{p.stop();p.report();}
    }
    private void profileLaunch(int mode,int style,int direction,int trial)throws Exception{
        if(profileRepeats>1)shell("am force-stop "+FIXTURE);
        setSearch("Edge Test App");settleSearchKeyboard();
        android.graphics.Rect row=new android.graphics.Rect();
        long until=SystemClock.elapsedRealtime()+15000L;
        while(row.isEmpty()&&SystemClock.elapsedRealtime()<until){row=profileResultBounds("Edge Test App");if(row.isEmpty())SystemClock.sleep(80);}
        require(!row.isEmpty(),"Actual fixture row was not shown for launch");
        FrameProbe p=new FrameProbe(mode,style,direction,trial,"launch");
        p.start();try{
            profileTap(row);
            long deadline=SystemClock.elapsedRealtime()+16000L;
            boolean opened=false;
            while(SystemClock.elapsedRealtime()<deadline){
                AccessibilityNodeInfo active=ui.getRootInActiveWindow();
                if(active!=null&&FIXTURE.contentEquals(active.getPackageName())&&containsHandoffText(active,FIXTURE_ACTION,0)){opened=true;break;}
                SystemClock.sleep(65);
            }
            require(opened,"Actual row tap did not launch foreground test app");
        }finally{p.stop();p.report();}
        require(!smartPanelVisible(),"Panel stayed visible on app launch");
        shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(600);
    }
    private void verifyPanelFrameProfile(boolean idleOnly)throws Exception{
        android.content.Context c=getTargetContext();
        require(android.animation.ValueAnimator.areAnimatorsEnabled(),
                "System animator duration must be enabled for representative frame measurement");
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        prefs.edit().putBoolean("sidebar_handle_lock",false).putInt("sidebar_handle_open",0)
            .putInt("sidebar_handle_x",950).putInt("sidebar_handle_y",500)
            .putBoolean("keyboard_on_launch",false).putInt("tab",1)
            .putBoolean("reduce_motion",false).putInt("panel_entrance",2).putInt("panel_entrance_speed",2)
            .putInt("recent_limit",100).putBoolean("web_search_recents",true)
            .putBoolean("compact_panel",false).putBoolean("simple_panel",false)
            .putBoolean("live_recents_enabled",true).putBoolean("live_recents_shizuku",true)
            .putBoolean("live_recents_root",false).putString("pins","")
            .remove("panel_subtab").commit();
        startPersistentScannerHandle();
        // Create real foreground-then-background fixture state; do not fake
        // Running or force production private fields. The embedded engine was
        // started with its existing real consent/setup fixture.
        shell("am start -W -n "+FIXTURE+"/.FixtureActivity");shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(600);leaveSmartPanel();tapNormalHandle();
        Class<?> manual=c.getClassLoader().loadClass(EDGE+".ManualData");
        java.lang.reflect.Field current=manual.getDeclaredField("current");current.setAccessible(true);
        List<String> identities=new ArrayList<>();
        long until=SystemClock.elapsedRealtime()+45000L;
        while(SystemClock.elapsedRealtime()<until){
            Object snap=current.get(null);Object catalog=value(snap,"catalog");
            if(catalog!=null){
                List<String> real=new ArrayList<>();
                for(Object item:(List<?>)value(catalog,"items")){
                    String id=(String)value(item,"key");
                    if(value(item,"name")!=null&&id!=null&&!real.contains(id))real.add(id);
                }
                if(real.size()>=100){identities.addAll(real);break;}
            }
            SystemClock.sleep(100);
        }
        require(identities.size()>=100,"Need at least 100 real indexed launcher identities; got "+identities.size());
        String fixtureKey=new ComponentName(FIXTURE,FIXTURE+".FixtureActivity").flattenToString();
        identities.remove(fixtureKey);identities.add(0,fixtureKey);
        leaveSmartPanel();long now=System.currentTimeMillis();
        List<String> retained=new ArrayList<>(identities.subList(0,Math.min(1000,identities.size())));
        while(retained.size()<1000)retained.add("stale.profile."+retained.size()+"/.PreviouslyInstalled");
        org.json.JSONArray webs=new org.json.JSONArray();
        SharedPreferences.Editor edit=prefs.edit().putString("recent",String.join("\n",retained));
        for(int i=0;i<1000;i++){
            edit.putString("recent_time:"+retained.get(i),Long.toString(now-2000L*i));
            webs.put(new org.json.JSONObject().put("q","Profile web article "+i).put("engine","google").put("at",now-2000L*i-1000L));
        }
        edit.commit();
        c.getSharedPreferences("edge_web_recents",0).edit().putString("rows",webs.toString()).commit();
        status("PROFILE_HISTORY real_launcher_keys="+identities.size()+" retained_launch=1000 retained_web=1000 visible_limit=100");
        if(idleOnly){
            // One normal representative animation with large retained history
            // in each mode before measuring closed process resource state.
            for(int mode=0;mode<3;mode++){
                prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2)
                    .putInt("tab",1).putInt("panel_entrance",2).putInt("panel_entrance_speed",2)
                    .putString("appearance_v1","2:6:4:#3673AB").commit();
                profileTap(scannerHandle());profileAwaitPanel(100);
                profileClickVisibleClose();
                awaitRadio("closed mode before idle reuse",()->!smartPanelVisible(),8000);
                SystemClock.sleep(350);
            }
            profileIdleResources();return;
        }

        // Three styles in every panel mode: ordinary slide (left), ordinary
        // whole-panel surface fade, separate/floating cards bottom slide.
        int[] styles={0,0,4},directions={2,4,0};
        for(int mode=0;mode<3;mode++){
            for(int scenario=0;scenario<styles.length;scenario++){
                int style=styles[scenario],direction=directions[scenario];
                prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2)
                    .putInt("tab",1).putInt("panel_entrance",direction)
                    .putBoolean("reduce_motion",false).putInt("panel_entrance_speed",2)
                    .putString("appearance_v1","2:6:"+style+":#3673AB").remove("panel_subtab").commit();
                for(int trial=0;trial<3;trial++){
                    if(smartPanelVisible())leaveSmartPanel();
                    android.graphics.Rect handle=scannerHandle();
                    require(!handle.isEmpty(),"Actual persistent handle missing");
                    FrameProbe p=new FrameProbe(mode,style,direction,trial,"open");
                    p.start();try{profileTap(handle);profileAwaitPanel(100);}
                    finally{p.stop();p.report();}
                    require(p.seenEntrance&&p.finishedEntrance,"Selected 1× entrance did not actually animate and finish");
                    require(p.width>0&&p.height>0&&p.rows>=100,"Actual overlay extent/rows unavailable");
                    require(p.callbacks.size()>=2,"No meaningful callback sample for opening");
                    require(prefs.getString("recent","").split("\n").length==1000,"Launch history truncated by panel display");
                    require(new org.json.JSONArray(c.getSharedPreferences("edge_web_recents",0).getString("rows","[]")).length()==1000,"Web history truncated");
                    // Save one settled screenshot outside measurement. Native
                    // present/draw data are independently measured above.
                    if(trial==0)shell("screencap -p /sdcard/edge-profile-"+mode+"-"+style+"-"+direction+".png");
                    if(trial<2)profileClose(mode,style,direction,trial);
                }
                // Start the scroll at top, then measure real input and fling.
                for(int trial=0;trial<profileRepeats;trial++){
                    runOnMainSync(()->{View root=actualPanelRoot();android.widget.ListView lv=root==null?null:panelList(root);require(lv!=null,"Scroll list unavailable");lv.setSelection(0);});
                    SystemClock.sleep(300);
                    profileScroll(mode,style,direction,trial,true);
                    profileScroll(mode,style,direction,trial,false);
                }
                if(scenario==0){
                    profileTabTransition(mode,style,direction);
                    for(int trial=0;trial<profileRepeats;trial++){
                        if(trial>0){profileTap(scannerHandle());awaitRadio("reopen for another actual launch",this::smartPanelVisible,8000);setSearch("");profileAwaitPanel(100);}
                        profileLaunch(mode,style,direction,trial);
                    }
                }
                if(smartPanelVisible())profileClose(mode,style,direction,2);
            }
        }
        if(profileShortcutRows)verifyProfileShortcutRecycling();
        profileIdleResources();
        status("PASS: real animated floating panel, scroll, tab and launch frame profile across Full Compact Simple.");
    }

    private static final String PROFILE_PKG="za.co.edgeswitch.profilefixture.p";
    private String profileOwnerAt(android.widget.ListView list,int pos)throws Exception{
        ComponentName activity=(ComponentName)value(list.getItemAtPosition(pos),"name");
        if(activity==null||!activity.getPackageName().startsWith(PROFILE_PKG))return null;
        return activity.getPackageName().substring(PROFILE_PKG.length());
    }
    private String profileOwnerLabel(String n){return String.format(java.util.Locale.ROOT,"%02d",Integer.parseInt(n));}
    private void verifyProfileShortcutRecycling()throws Exception{
        for(int mode=0;mode<3;mode++){
            prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2)
                .putBoolean("panel_show_app_shortcuts",true).putInt("tab",1).remove("panel_subtab").commit();
            profileTap(scannerHandle());profileAwaitPanel(100);
            // Verify actual static publisher route indexed by normal production
            // discovery. Do not inject shortcut metadata or bypass launch code.
            awaitRadio("profile publishers indexed",()->{
                try{List<String> keys=publisherCatalogKeys();int n=0;
                    for(String k:keys)if(k.startsWith("shortcut:"+PROFILE_PKG))n++;
                    return n>=32;
                }catch(Exception e){throw new AssertionError(e);}
            },45000);
            final int[] positions=new int[8];java.util.Arrays.fill(positions,-1);
            runOnMainSync(()->{try{
                android.widget.ListView list=panelList(actualPanelRoot());
                for(int i=0;i<list.getCount();i++){
                    String owner=profileOwnerAt(list,i);if(owner==null)continue;
                    int index=Integer.parseInt(owner)-1;
                    if(index>=0&&index<positions.length&&positions[index]<0)positions[index]=i;
                }
            }catch(Exception e){throw new AssertionError(e);}});
            final java.util.IdentityHashMap<View,String> seen=new java.util.IdentityHashMap<>();
            final java.util.IdentityHashMap<View,String> icons=new java.util.IdentityHashMap<>();
            final String[] destination={null};final boolean[] reused={false};
            int visited=0;
            for(int target:positions){
                if(target<0)continue;visited++;
                runOnMainSync(()->panelList(actualPanelRoot()).setSelection(target));
                // Only accept actual visible row whose text matches its owner.
                awaitRadio("shortcut-heavy rendered row "+target,()->{
                    AtomicBoolean ok=new AtomicBoolean(false);
                    runOnMainSync(()->{try{
                        android.widget.ListView list=panelList(actualPanelRoot());
                        for(int i=0;i<list.getChildCount();i++){
                            View row=list.getChildAt(i);int pos=list.getFirstVisiblePosition()+i;
                            if(pos!=target)continue;String owner=profileOwnerAt(list,pos);
                            if(owner==null)continue;
                            String formatted=profileOwnerLabel(owner);
                            View button=findText(row,"Profile shortcut "+formatted+"-1");
                            if(button==null||!button.isShown())continue;
                            for(int j=2;j<=4;j++)require(findText(row,"Profile shortcut "+formatted+"-"+j)!=null,"Missing visible shortcut label owner "+formatted);
                            String old=seen.put(row,owner);
                            Object entry=list.getItemAtPosition(pos);
                            String label=(String)value(entry,"label");
                            require(iconView(row,"App icon: "+label)!=null,"Recycled icon accessibility label belongs to another row: "+label);
                            String oldIcon=icons.put(row,label);
                            if(old!=null&&!old.equals(owner)){
                                require(findText(row,"Profile shortcut "+profileOwnerLabel(old)+"-1")==null,"Recycled row retains old shortcut label");
                                require(oldIcon==null||oldIcon.equals(label)||iconView(row,"App icon: "+oldIcon)==null,"Recycled icon retains old owner label");
                                reused[0]=true;
                                // Click the current, real shown child. A stale closure
                                // will navigate to the old recipient and fail below.
                                destination[0]=owner;
                                require(button.performClick(),"Rendered shortcut button did not dispatch");
                            }
                            ok.set(true);return;
                        }
                    }catch(Exception e){throw new AssertionError(e);}});
                    return ok.get();
                },12000);
                if(reused[0])break;
            }
            require(visited>=2&&reused[0]&&destination[0]!=null,"No actual shortcut-bearing row recycled across distinct owners in mode "+mode);
            final String owner=destination[0];
            awaitRadio("correct recycled shortcut destination",()->{
                AccessibilityNodeInfo root=ui.getRootInActiveWindow();
                return root!=null&&(PROFILE_PKG+owner).contentEquals(root.getPackageName())
                    &&containsHandoffText(root,"Profile recipient "+profileOwnerLabel(owner)+" action "+PROFILE_PKG+owner+".OPEN_1",0);
            },20000);
            status("PROFILE_SHORTCUT_RECYCLE_PASS mode="+mode+" owner="+owner+" actual static shortcut recipient and visible shortcut/icon labels matched");
            shell("input keyevent KEYCODE_HOME");SystemClock.sleep(400);
        }
    }

    /** Observe the actual bound image content description and disabled detail,
     * not the production frozen-state cache or private package resolver. */
    private boolean displayedPackageState(String label,boolean frozen){
        AtomicBoolean matches=new AtomicBoolean();
        runOnMainSync(()->{
            View root=actualPanelRoot();if(root==null)return;
            android.widget.ListView lv=panelList(root);if(lv==null)return;
            for(int i=0;i<lv.getChildCount();i++){
                View row=lv.getChildAt(i);if(findText(row,label)==null)continue;
                View icon=iconView(row,(frozen?"Frozen icon: ":"App icon: ")+label);
                if(icon!=null&&icon.isShown()&&icon.isAttachedToWindow()
                        &&(!frozen||findText(row,"Disabled app")!=null)){
                    matches.set(true);return;
                }
            }
        });return matches.get();
    }
    /** Dispatch the actual rendered ListView ItemClick for the exact fixture
     * component after the native mutation. Do not wait for a display-state
     * refresh: on Android16 an earlier coordinate can become stale while a
     * real package broadcast is replacing the row layout. */
    private void clickVisibleExactFixture(String witness){
        AtomicBoolean clicked=new AtomicBoolean();
        runOnMainSync(()->{
            try{
                View root=actualPanelRoot();require(root!=null,"No actual panel at "+witness);
                android.widget.ListView list=panelList(root);require(list!=null&&list.isShown(),"No actual displayed list");
                int first=list.getFirstVisiblePosition();
                ComponentName want=new ComponentName(FIXTURE,FIXTURE+".FixtureActivity");
                for(int i=0;i<list.getChildCount();i++){
                    int pos=first+i;View row=list.getChildAt(i);Object item=list.getItemAtPosition(pos);
                    if(item==null||!want.equals(value(item,"name")))continue;
                    require(row.isAttachedToWindow()&&row.isShown()&&row.getHeight()>0&&
                            findText(row,"Edge Test App")!=null,"Exact fixture row not actually rendered");
                    status("PROFILE_PACKAGE_DISPATCH "+witness+" position="+pos+" bound_cached_disabled="+value(item,"disabled"));
                    clicked.set(list.performItemClick(row,pos,list.getAdapter().getItemId(pos)));
                    break;
                }
            }catch(Exception e){throw new AssertionError(e);}
        });
        require(clicked.get(),"Actual visible exact fixture ListView ItemClick was not dispatched: "+witness);
    }
    private void verifyOpenPackageState()throws Exception{
        android.content.Context c=getTargetContext();
        final String target=FIXTURE, helper=BROWSER, profilePkg="za.co.edgeswitch.profilefixture.p2";
        final String label="Edge Test App", profileLabel="Profile application 02-01";
        SharedPreferences rules=c.getSharedPreferences("launch_enable_rules",0);
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        prefs.edit().putBoolean("enable_shizuku",true).putBoolean("root_app_enable",false)
            .putBoolean("sidebar_handle_lock",false).putInt("sidebar_handle_open",0)
            .putInt("sidebar_handle_x",950).putInt("sidebar_handle_y",500)
            .putBoolean("keyboard_on_launch",false).putInt("tab",1)
            .putBoolean("reduce_motion",false).putInt("panel_entrance",2).putInt("panel_entrance_speed",2)
            .putInt("recent_limit",100).putBoolean("web_search_recents",true).putString("pins","")
            .putBoolean("compact_panel",false).putBoolean("simple_panel",false)
            .putString("appearance_v1","2:6:4:#3673AB").remove("panel_subtab").commit();
        rules.edit().remove(target).commit();
        shell("pm enable --user 0 "+target);shell("pm enable --user 0 "+helper);shell("pm enable --user 0 "+profilePkg);
        startPersistentScannerHandle();
        try{
            leaveSmartPanel();tapNormalHandle();
            // Real platform launcher identities for variable-height icon/card
            // rows. No private state writes used to simulate package changes.
            Class<?> manual=c.getClassLoader().loadClass(EDGE+".ManualData");
            java.lang.reflect.Field current=manual.getDeclaredField("current");current.setAccessible(true);
            List<String> ids=new ArrayList<>();long until=SystemClock.elapsedRealtime()+45000L;
            while(SystemClock.elapsedRealtime()<until){
                Object catalog=value(current.get(null),"catalog");
                if(catalog!=null){
                    List<String> sample=new ArrayList<>();
                    for(Object item:(List<?>)value(catalog,"items")){
                        if(value(item,"name")==null)continue;
                        String key=(String)value(item,"key");if(!sample.contains(key))sample.add(key);
                    }
                    if(sample.size()>=100){ids.addAll(sample);break;}
                }
                SystemClock.sleep(100);
            }
            require(ids.size()>=100,"Real indexed launcher entries missing "+ids.size());
            String primary=new ComponentName(target,target+".FixtureActivity").flattenToString();
            require(ids.remove(primary),"Exact actual target route missing");
            ids.add(0,primary);leaveSmartPanel();
            while(ids.size()<1000)ids.add("stale.packageprofile."+ids.size()+"/.PreviouslyInstalled");
            long now=System.currentTimeMillis();SharedPreferences.Editor history=prefs.edit().putString("recent",String.join("\n",ids));
            org.json.JSONArray webs=new org.json.JSONArray();
            for(int i=0;i<1000;i++){
                history.putString("recent_time:"+ids.get(i),Long.toString(now-2000L*i));
                webs.put(new org.json.JSONObject().put("q","State profile article "+i).put("engine","google").put("at",now-2000L*i-1000L));
            }
            history.commit();c.getSharedPreferences("edge_web_recents",0).edit().putString("rows",webs.toString()).commit();
            for(int mode=0;mode<3;mode++){
                final int m=mode;
                if(smartPanelVisible())leaveSmartPanel();
                prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2)
                    .putInt("tab",1).remove("panel_subtab").commit();
                tapNormalHandle();setSearch(label);settleSearchKeyboard();
                awaitRadio("Actual enabled bound card mode "+m,()->displayedPackageState(label,false),20000);
                Object displayAdapter=currentPanelAdapter();
                require(shell("pm disable-user --user 0 "+target).contains("disabled-user"),"Actual package disable failed");
                require(packageDisabled(target),"Native target remained enabled");
                awaitRadio("Actual on-screen frozen icon/detail mode "+m,()->displayedPackageState(label,true),22000);
                require(smartPanelVisible(),"Package broadcast dismissed open panel");
                require(packageDisabled(target),"Rendering automatically enabled a frozen package");
                require(currentPanelAdapter()==displayAdapter,"Package state-only update replaced same-query adapter");
                require(shell("pm enable --user 0 "+target).contains("enabled"),"Actual package enable failed");
                awaitRadio("Actual on-screen enabled icon mode "+m,()->displayedPackageState(label,false),22000);
                require(currentPanelAdapter()==displayAdapter,"Thaw replaced same-query adapter");
                status("PASS: package broadcasts refreshed actual frozen/enabled card in existing panel mode "+m);
                if(mode==0){
                    // Disabled scope must include newly disabled packages and
                    // remove only actually re-enabled packages, without manual refresh.
                    shell("pm disable-user --user 0 "+profilePkg);shell("pm disable-user --user 0 "+target);
                    panelTabClick("disabledTab",false);expectTab(3,"Actual Disabled scope");
                    awaitRadio("newly disabled target and unrelated disabled package in scope",
                        ()->resultNames().contains(label)&&resultNames().contains(profileLabel),22000);
                    shell("pm enable --user 0 "+target);
                    awaitRadio("enabled target removed but other frozen rows retained",
                        ()->!resultNames().contains(label)&&resultNames().contains(profileLabel),22000);
                    require(actualPanelTab()==3&&packageDisabled(profilePkg),"Disabled scope changed or unrelated package thawed");
                    shell("pm enable --user 0 "+profilePkg);panelTabClick("recentTab",false);expectTab(1,"Back to real Recent scope");
                }else setSearch("");
                profileAwaitPanel(100);
                Object adapter=currentPanelAdapter();
                android.graphics.Rect r=scrollViewport();require(r.height()>simpleDp(100),"Recent viewport too small");
                int x=r.centerX(),y1=r.top+r.height()*4/5,y2=r.top+r.height()/5;
                // Two actual swipes guarantee an off-top anchor before the
                // native package broadcast is delivered during ongoing fling.
                shell("input swipe "+x+" "+y1+" "+x+" "+y2+" 220");
                SystemClock.sleep(250);
                shell("input swipe "+x+" "+y1+" "+x+" "+y2+" 190");
                shell("pm disable-user --user 0 "+profilePkg);
                require(packageDisabled(profilePkg),"Package freeze witness absent");
                SystemClock.sleep(250);verifyScrollTiles(false);
                long deadline=SystemClock.elapsedRealtime()+6000L;
                while(!profileScrollIdle()&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(80);
                verifyScrollTiles(true);
                require(currentPanelAdapter()==adapter,"Frozen snapshot invalidation replaced the scrolling adapter");
                require(profileFirst()>0,"Frozen package update reset scroll anchor to top");
                setSearch(profileLabel);settleSearchKeyboard();
                awaitRadio("actual just-disabled alias shows frozen icon mode "+m,()->displayedPackageState(profileLabel,true),22000);
                shell("pm enable --user 0 "+profilePkg);
                awaitRadio("actual alias thaws on same open panel",()->displayedPackageState(profileLabel,false),22000);
                status("PASS: native package broadcast during actual scrolling retained painted viewport/anchor and accurate row icon mode "+m);
                leaveSmartPanel();
            }
            // Stale display snapshots must NEVER govern actual launch permission.
            // Disable helper AFTER actual visible owner row is rendered then tap
            // its real coordinates without waiting for a UI snapshot refresh.
            prefs.edit().putBoolean("compact_panel",false).putBoolean("simple_panel",false).putInt("tab",1).commit();
            rules.edit().putString(target,helper).commit();
            tapNormalHandle();setSearch(label);settleSearchKeyboard();
            awaitRadio("visible owner launch row",()->!profileResultBounds(label).isEmpty(),15000);
            require(shell("pm disable-user --user 0 "+helper).contains("disabled-user"),"Native helper could not be disabled");
            require(packageDisabled(helper),"Actual helper not disabled before owner tap");
            clickVisibleExactFixture("immediate native helper disabled");
            assertOpened("fresh package state owner launch");
            require(!packageDisabled(helper),"Owner appeared before actual disabled helper thawed");
            require(!packageDisabled(target),"Owner remained disabled");
            status("PASS: actual row launch rechecked native disabled helper and thawed it before the owner opened");
            rules.edit().remove(target).commit();
            shell("input keyevent KEYCODE_HOME");SystemClock.sleep(750);
            shell("pm enable --user 0 "+target);tapNormalHandle();setSearch(label);settleSearchKeyboard();
            awaitRadio("fresh enabled owner row",()->displayedPackageState(label,false),15000);
            require(shell("pm disable-user --user 0 "+target).contains("disabled-user"),"Native owner disable failed");
            require(packageDisabled(target),"Actual owner not disabled before tap");
            clickVisibleExactFixture("immediate native owner disabled");
            assertOpened("fresh disabled owner launch");
            require(!packageDisabled(target),"Actual disabled target didn't thaw first");
            status("PASS: actual row tap checked current native package status, thawed then launched previously-disabled owner");
        }finally{
            rules.edit().remove(target).commit();
            for(String p:new String[]{target,helper,profilePkg})shell("pm enable --user 0 "+p);
            leaveSmartPanel();
        }
    }

    private void profileIdleResources()throws Exception{
        if(smartPanelVisible())leaveSmartPanel();
        prefs.edit().putBoolean("compact_panel",false).putBoolean("simple_panel",false)
            .putInt("tab",1).putInt("panel_entrance",2).putInt("panel_entrance_speed",1)
            .putString("appearance_v1","2:6:4:#3673AB").putBoolean("reduce_motion",false).commit();
        // Exercise close while an actual 0.5× entrance is still progressing.
        // Use the real rendered close control's click dispatch because its
        // surface/card coordinates are moving until motion completes.
        android.graphics.Rect handle=scannerHandle();require(!handle.isEmpty(),"Missing idle fixture handle");
        profileTap(handle);
        java.util.concurrent.atomic.AtomicReference<Object> motion=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<Object> service=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicReference<View> closedRoot=new java.util.concurrent.atomic.AtomicReference<>();
        long wait=SystemClock.elapsedRealtime()+10000L;
        while(motion.get()==null&&SystemClock.elapsedRealtime()<wait){
            runOnMainSync(()->{
                try{
                    View panel=actualPanelRoot();if(panel==null)return;
                    Object candidate=value(panel,"entrance");
                    View dismiss=(View)value(panel,"dismissButton");
                    if(candidate==null||dismiss==null||!dismiss.isAttachedToWindow()||dismiss.getWidth()==0)return;
                    motion.set(candidate);service.set(value(panel,"this$0"));closedRoot.set(panel);
                    require(dismiss.performClick(),"Actual close button refused dispatch during motion");
                }catch(Exception e){throw new AssertionError(e);}
            });
            if(motion.get()==null)SystemClock.sleep(25);
        }
        require(motion.get()!=null,"Did not close live entrance animation");
        awaitRadio("panel removed after live animation close",()->!smartPanelVisible(),10000);
        SystemClock.sleep(2500);
        assertIdleMotionRemoved(service.get(),closedRoot.get(),motion.get());
        // No instrumentation frame callbacks, shell probes, screenshots or
        // UI polling during this ten-second process-CPU interval.
        long t0=SystemClock.elapsedRealtime(),cpu0=android.os.Process.getElapsedCpuTime();
        SystemClock.sleep(10000);
        long cpu1=android.os.Process.getElapsedCpuTime(),t1=SystemClock.elapsedRealtime();
        assertIdleMotionRemoved(service.get(),closedRoot.get(),motion.get());
        android.os.Debug.MemoryInfo mem=new android.os.Debug.MemoryInfo();
        android.os.Debug.getMemoryInfo(mem);
        org.json.JSONObject j=new org.json.JSONObject()
            .put("elapsed_ms",t1-t0).put("process_cpu_ms",cpu1-cpu0)
            .put("pss_kib",mem.getTotalPss()).put("private_dirty_kib",mem.getTotalPrivateDirty())
            .put("native_allocated_bytes",android.os.Debug.getNativeHeapAllocatedSize())
            .put("java_used_bytes",Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())
            .put("panel_closed",true).put("entrance_callback_queued",false);
        status("PROFILE_IDLE "+j.toString());
        // Dump the actual same process—not a service that may have restarted
        // after am instrument returns—after settled dismissal.
        String memory=shell("dumpsys meminfo "+android.os.Process.myPid());
        status("PROFILE_MEMINFO_BEGIN\n"+memory+"\nPROFILE_MEMINFO_END");
        status("PASS: closed panel canceled active entrance callbacks and settled idle CPU/memory was measured.");
    }
    private void assertIdleMotionRemoved(Object service,View root,Object motion){
        require(service!=null&&root!=null&&motion!=null,"Missing actual entrance cancellation witnesses");
        runOnMainSync(()->{
            try{
                require(actualPanelRoot()==null&&!root.isAttachedToWindow(),"Panel remained attached after close");
                require(value(root,"entrance")==null,"Detached overlay retained entrance motion");
                require(Boolean.TRUE.equals(value(motion,"cancelled")),"Live entrance was not canceled");
                Runnable tick=(Runnable)value(motion,"tick");
                android.os.Handler handler=(android.os.Handler)value(service,"main");
                require(!handler.hasCallbacks(tick),"Closed panel's old Handler animation callback remains queued");
                Object clock=value(service,"panelClock");
                try{
                    Map<?,?> queued=(Map<?,?>)value(clock,"queued");
                    require(!queued.containsKey(tick)&&queued.isEmpty(),"Closed panel's Choreographer frame callback remains queued");
                }catch(NoSuchFieldException baselineUsesHandler){ /* Prior version: Handler check above. */ }
            }catch(Exception e){throw new AssertionError(e);}
        });
    }

    private void verifyPanelPerformance()throws Exception{
        android.content.Context c=getTargetContext();
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        prefs.edit().putBoolean("sidebar_handle_lock",false).putInt("sidebar_handle_open",0)
                .putInt("sidebar_handle_x",950).putInt("sidebar_handle_y",500)
                .putBoolean("keyboard_on_launch",false).putInt("tab",1)
                .putBoolean("reduce_motion",true).putInt("panel_entrance",5)
                .putInt("recent_limit",100).putBoolean("web_search_recents",true)
                .putBoolean("compact_panel",false).putBoolean("simple_panel",false)
                .remove("panel_subtab").commit();
        startPersistentScannerHandle();
        leaveSmartPanel();tapNormalHandle();
        // Use real Android-indexed launcher and settings identities, with
        // stale historical identities filling the rest to simulate a long history.
        Class<?> manual=c.getClassLoader().loadClass(EDGE+".ManualData");
        java.lang.reflect.Field current=manual.getDeclaredField("current");current.setAccessible(true);
        final java.util.List<String> identities=new java.util.ArrayList<>();
        long timeout=SystemClock.elapsedRealtime()+45000;
        while(SystemClock.elapsedRealtime()<timeout&&identities.size()<1){
            Object snap=current.get(null);
            java.lang.reflect.Field cat=snap.getClass().getDeclaredField("catalog");cat.setAccessible(true);
            Object catalog=cat.get(snap);
            if(catalog!=null){
                java.lang.reflect.Field items=catalog.getClass().getDeclaredField("items");items.setAccessible(true);
                for(Object item:(java.util.List<?>)items.get(catalog)){
                    java.lang.reflect.Field key=item.getClass().getDeclaredField("key");key.setAccessible(true);
                    String id=(String)key.get(item);
                    if(!identities.contains(id))identities.add(id);
                    if(identities.size()>=1000)break;
                }
            }
            if(identities.isEmpty())SystemClock.sleep(100);
        }
        require(identities.size()>=20,"Catalog did not load enough actual routes");
        leaveSmartPanel();
        // All launch and web rows are retained on disk. Recent cap affects view only.
        java.util.List<String> full=new java.util.ArrayList<>(identities);
        while(full.size()<1000)full.add("stale.fixture."+full.size()+"/.PreviouslyInstalled");
        long now=System.currentTimeMillis();
        org.json.JSONArray webs=new org.json.JSONArray();
        for(int i=0;i<1000;i++)webs.put(new org.json.JSONObject()
                .put("q","Panel stress web "+i).put("engine","google").put("at",now-2000L*i));
        SharedPreferences.Editor edit=prefs.edit().putString("recent",String.join("\n",full));
        for(int i=0;i<full.size();i++)edit.putString("recent_time:"+full.get(i),Long.toString(now-2000L*i-1000));
        edit.commit();
        c.getSharedPreferences("edge_web_recents",0).edit().putString("rows",webs.toString()).commit();
        String retained=prefs.getString("recent","");
        require(retained.split("\n").length==1000,"Expected 1000 launch entries");
        for(int mode=0;mode<3;mode++){
            prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2).putInt("tab",1).commit();
            long[] timings=new long[5];
            for(int trial=0;trial<timings.length;trial++){
                // Ambient system animations disabled only for a comparable measurement.
                // Measure the actual handle tap until the attached list has laid-out rows.
                leaveSmartPanel();
                SystemClock.sleep(650);
                android.graphics.Rect handle=scannerHandle();
                require(!handle.isEmpty(),"Missing handle");
                long start=SystemClock.uptimeMillis();
                shell("input tap "+handle.centerX()+" "+handle.centerY());
                java.util.concurrent.atomic.AtomicBoolean visible=new java.util.concurrent.atomic.AtomicBoolean();
                long until=SystemClock.uptimeMillis()+10000;
                while(SystemClock.uptimeMillis()<until&&!visible.get()){
                    runOnMainSync(()->{
                        android.widget.EditText field=searchField();
                        if(field==null||!field.isAttachedToWindow())return;
                        android.widget.ListView panel=panelList(field.getRootView());
                        if(panel!=null&&panel.getCount()>=100&&panel.getChildCount()>0
                                &&panel.getChildAt(0).getHeight()>0)visible.set(true);
                    });
                    if(!visible.get())SystemClock.sleep(12);
                }
                require(visible.get(),"100 displayed rows did not populate mode "+mode);
                timings[trial]=SystemClock.uptimeMillis()-start;
                java.util.concurrent.atomic.AtomicBoolean correct=new java.util.concurrent.atomic.AtomicBoolean();
                runOnMainSync(()->{
                    android.widget.EditText field=searchField();
                    android.widget.ListView panel=panelList(field.getRootView());
                    // Simple's installed-app shelf is intentionally additional.
                    correct.set(modeCount(panel,100));
                    panel.setSelection(Math.min(70,panel.getCount()-1));
                });
                require(correct.get(),"Display limit not preserved");
                require(prefs.getString("recent","").equals(retained),"History was discarded on open");
                SystemClock.sleep(250);
            }
            long[] sorted=timings.clone();java.util.Arrays.sort(sorted);
            status("PANEL_PERF mode="+mode+" launches=1000 web=1000 visible=100 samples_ms="
                    +java.util.Arrays.toString(timings)+" median_ms="+sorted[sorted.length/2]);
        }
        require(new org.json.JSONArray(c.getSharedPreferences("edge_web_recents",0).getString("rows","[]")).length()==1000,
                "Web history was discarded");
        // Search an older web item not shown in the 100 most recent list.
        setSearch("Panel stress web 999");
        java.util.concurrent.atomic.AtomicBoolean found=new java.util.concurrent.atomic.AtomicBoolean();
        long until=SystemClock.uptimeMillis()+10000;
        while(!found.get()&&SystemClock.uptimeMillis()<until){
            runOnMainSync(()->{
                android.widget.EditText field=searchField();
                if(field==null)return;
                android.widget.ListView panel=panelList(field.getRootView());
                if(panel==null)return;
                for(int i=0;i<panel.getCount();i++)try{
                    Object item=panel.getAdapter().getItem(i);
                    java.lang.reflect.Field key=item.getClass().getDeclaredField("key");key.setAccessible(true);
                    if(("web-recent:google:Panel stress web 999").equals(key.get(item)))found.set(true);
                }catch(ReflectiveOperationException invalid){throw new AssertionError(invalid);}
            });
            if(!found.get())SystemClock.sleep(50);
        }
        require(found.get(),"Older saved web search missing");
        leaveSmartPanel();
    }
    private boolean modeCount(android.widget.ListView list,int count){
        return prefs.getBoolean("simple_panel",false)?list.getCount()>=count:list.getCount()==count;
    }

    private void verifyKeyboardOnLaunch()throws Exception{
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("settings put secure show_ime_with_hard_keyboard 1");
        prefs.edit().putBoolean("sidebar_handle_lock",false).putInt("sidebar_handle_open",0)
                .putInt("sidebar_handle_x",950).putInt("sidebar_handle_y",500).commit();
        startPersistentScannerHandle();
        for(int mode=0;mode<3;mode++){
            leaveSmartPanel();
            prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2)
                    .putBoolean("keyboard_on_launch",false).remove("panel_subtab").putInt("tab",2)
                    .putBoolean("reduce_motion",false).putInt("panel_entrance",mode==0?5:1)
                    .putInt("panel_entrance_speed",2).commit();
            SystemClock.sleep(500);
            tapNormalHandle();
            awaitRadio("manual keyboard control available",()->description(ui.getRootInActiveWindow(),"Show keyboard")!=null,10000);
            SystemClock.sleep(1800);
            require(!keyboardActuallyVisible(),"Keyboard automatically opened with setting OFF in mode "+mode);
            tapCurrentAccessibleControl("Show keyboard");
            awaitRadio("manual keyboard truly visible",this::keyboardActuallyVisible,15000);
            tapCurrentAccessibleControl("Hide keyboard");
            awaitRadio("manual keyboard truly hidden",()->!keyboardActuallyVisible(),15000);
            leaveSmartPanel();

            SharedPreferences.Editor e=prefs.edit().putBoolean("keyboard_on_launch",true);
            if(mode==0)e.putInt("panel_subtab",6); // old saved Pairs tab must not silently suppress search.
            e.commit();SystemClock.sleep(500);
            tapNormalHandle();
            awaitRadio("automatic IME visible and actual focused editor",this::keyboardActuallyVisible,15000);
            shell("input text keyboardlaunch");
            awaitRadio("keyboard input reaches focused search",()->{
                AtomicBoolean typed=new AtomicBoolean(false);
                runOnMainSync(()->{android.widget.EditText edit=searchField();typed.set(edit!=null&&"keyboardlaunch".contentEquals(edit.getText()));});
                return typed.get();
            },8000);
            tapCurrentAccessibleControl("Hide keyboard");
            awaitRadio("manual dismissal of auto keyboard",()->!keyboardActuallyVisible(),15000);
            SystemClock.sleep(3200);
            require(!keyboardActuallyVisible(),"Keyboard reopened after manual dismissal in mode "+mode);
            leaveSmartPanel();
            tapNormalHandle();
            awaitRadio("keyboard opens again on next normal launch",this::keyboardActuallyVisible,15000);
            leaveSmartPanel();
            status("PASS: real handle, keyboard-on-launch OFF/ON, manual hide/reopen, input and repeated opening in mode "+mode);
        }
    }

    private boolean simpleBottomSearch(){
        AtomicBoolean match=new AtomicBoolean(false);
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                android.widget.EditText search=findSearch(root);
                android.widget.ListView rows=panelList(root);
                if(search==null||rows==null||!"Search phone".contentEquals(search.getHint())||rows.getHeight()<=0)continue;
                int[] a=new int[2],b=new int[2];search.getLocationOnScreen(a);rows.getLocationOnScreen(b);
                match.set(a[1]>=b[1]+rows.getHeight()&&root.getWidth()<getTargetContext().getResources().getDisplayMetrics().widthPixels);
            }
        });
        return match.get();
    }

    // OPEN_SEARCH explicitly requests IME after the entrance animation. Wait for
    // its real appearance before dismissing it, otherwise the delayed request can
    // move row coordinates between a test tap and screenshot.
    private void settleSearchKeyboard() throws Exception {
        // These layout/scroll assertions require a stable keyboard-free viewport,
        // not necessarily an IME opening first. The dedicated keyboard test above
        // still asserts a true opening for every enabled launch. Android 14 can
        // legitimately leave the keyboard hidden after clearing a query or Home.
        final long[] quietSince={0L};
        awaitRadio("real panel with keyboard fully hidden and settled",()->{
            if(!smartPanelVisible()){quietSince[0]=0;return false;}
            if(keyboardActuallyVisible()){
                quietSince[0]=0;
                AccessibilityNodeInfo node=description(ui.getRootInActiveWindow(),"Hide keyboard");
                if(node!=null&&node.isVisibleToUser()&&node.isClickable())node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                return false;
            }
            long now=SystemClock.elapsedRealtime();
            if(quietSince[0]==0)quietSince[0]=now;
            return now-quietSince[0]>=3500;
        },22000);
        require(!keyboardActuallyVisible(),"IME remained visible");
    }

    private void tapCurrentAccessibleControl(String label) throws Exception{
        final android.graphics.Rect position=new android.graphics.Rect();
        final android.graphics.Rect previous=new android.graphics.Rect();
        awaitRadio("actual stable visible control "+label,()->{
            AccessibilityNodeInfo node=description(ui.getRootInActiveWindow(),label);
            if(node==null||!node.isVisibleToUser()||!node.isClickable()){previous.setEmpty();return false;}
            node.getBoundsInScreen(position);
            if(position.width()<30||position.height()<30){previous.setEmpty();return false;}
            boolean stable=previous.equals(position);
            previous.set(position);
            // Use the live, visible Android button's click action rather than
            // a coordinate captured before a window-inset/layout transition.
            // The surrounding swipe/resize/fling tests still inject real touches.
            return stable&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        },25000);
    }

    private void tapVisibleInlineShortcut(String label) throws Exception{
        tapCurrentAccessibleControl(label);
    }

    private void verifyThreePanelModes() throws Exception{
        // This test also runs alone on a newly provisioned emulator.
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        boolean oldCompact=prefs.getBoolean("compact_panel",false),oldSimple=prefs.getBoolean("simple_panel",false);
        boolean oldShortcutVisibility=prefs.getBoolean("panel_show_app_shortcuts",true);
        final String shortcut="Vaultmarker · Edge Test App shortcut";
        try{
            leaveSmartPanel();
            prefs.edit().putBoolean("compact_panel",false).putBoolean("simple_panel",false).putBoolean("panel_show_app_shortcuts",true).commit();
            for(int mode=0;mode<3;mode++){
                shell("pm disable-user --user 0 "+FIXTURE);
                require(shell("pm list packages -d").contains("package:"+FIXTURE),"Fixture not frozen for mode "+mode);
                openSmartPanel();
                settleSearchKeyboard();
                if(mode==1){
                    awaitHandoffText("Compact mode");
                    require(tapText("Compact mode"),"Mode switch Full to Compact not accessible");
                    awaitRadio("compact selected",()->prefs.getBoolean("compact_panel",false),8000);
                    awaitHandoffText("Simple mode");
                }else if(mode==2){
                    awaitHandoffText("Simple mode");
                    require(tapText("Simple mode"),"Mode switch Compact to Simple not accessible");
                    awaitRadio("simple selected",()->prefs.getBoolean("simple_panel",false),8000);
                    awaitRadio("narrow Simple panel with bottom search",this::simpleBottomSearch,15000);
                    awaitHandoffText("Full mode");
                }
                setSearch("Edge Test App");
                // Let the forced IME request settle before choosing the exact
                // button. Mode switching preserves the current keyboard state.
                if(description(ui.getRootInActiveWindow(),"Hide keyboard")!=null) {
                    require(tapText("Hide keyboard"),"Could not hide keyboard after mode change");
                    awaitRadio("mode keyboard hidden",()->description(ui.getRootInActiveWindow(),"Show keyboard")!=null,12000);
                    SystemClock.sleep(600);
                }
                awaitRadio("visible publisher shortcut before hiding",()->description(ui.getRootInActiveWindow(),shortcut)!=null,15000);
                tapCurrentAccessibleControl("Hide app shortcuts");
                awaitRadio("shortcut controls hidden in current mode",()->!prefs.getBoolean("panel_show_app_shortcuts",true)
                        &&description(ui.getRootInActiveWindow(),"Show app shortcuts")!=null
                        &&description(ui.getRootInActiveWindow(),shortcut)==null,15000);
                require(shell("pm list packages -d").contains("package:"+FIXTURE),"Display switch changed frozen state");
                if(mode==2){
                    leaveSmartPanel();
                    openSmartPanel();
                    settleSearchKeyboard();
                    setSearch("Edge Test App");
                    awaitRadio("shortcut visibility persists after reopening Simple",()->!prefs.getBoolean("panel_show_app_shortcuts",true)
                            &&description(ui.getRootInActiveWindow(),"Show app shortcuts")!=null
                            &&description(ui.getRootInActiveWindow(),shortcut)==null,15000);
                }
                // Hiding card buttons must not affect the actual searchable result,
                // even when the exact publisher package is still frozen.
                tapPublishedResult("Vaultmarker","shortcut:"+FIXTURE+":fixture-vault");
                awaitShortcut("static-exact",".ExactShortcutActivity");
                require(!prefs.getBoolean("panel_show_app_shortcuts",true),"Launching hidden shortcut toggled visibility");
                status("PASS: hidden card shortcut remained searchable and launched exact frozen target, mode "+mode);
                leaveSmartPanel();
                shell("pm disable-user --user 0 "+FIXTURE);
                require(shell("pm list packages -d").contains("package:"+FIXTURE),"Fixture not frozen again");
                openSmartPanel();
                settleSearchKeyboard();
                setSearch("Edge Test App");
                awaitRadio("hidden controls stay hidden after exact search launch",()->description(ui.getRootInActiveWindow(),"Show app shortcuts")!=null
                        &&description(ui.getRootInActiveWindow(),shortcut)==null,15000);
                tapCurrentAccessibleControl("Show app shortcuts");
                awaitRadio("shortcut controls restored in current mode",()->prefs.getBoolean("panel_show_app_shortcuts",true)
                        &&description(ui.getRootInActiveWindow(),"Hide app shortcuts")!=null
                        &&description(ui.getRootInActiveWindow(),shortcut)!=null,15000);
                status("PASS: actual shortcut visibility toggle, mode "+mode);
                tapVisibleInlineShortcut(shortcut);
                awaitShortcut("static-exact",".ExactShortcutActivity");
                status("PASS: actual tapped frozen inline shortcut in mode "+mode);
                leaveSmartPanel();
            }
            openSmartPanel();
            awaitRadio("Simple persists with bottom search",this::simpleBottomSearch,15000);
            // Wait for the forced IME request to settle. During the initial
            // transition the button can change Show -> Hide between UI reads.
            awaitRadio("Simple initial keyboard shown",()->description(ui.getRootInActiveWindow(),"Hide keyboard")!=null,15000);
            tapCurrentAccessibleControl("Hide keyboard");
            awaitRadio("Simple keyboard hidden",()->description(ui.getRootInActiveWindow(),"Show keyboard")!=null,12000);
            SystemClock.sleep(600);
            tapCurrentAccessibleControl("Show keyboard");
            awaitRadio("Simple keyboard shown again",()->description(ui.getRootInActiveWindow(),"Hide keyboard")!=null,12000);
            status("PASS: Simple keyboard toggle in both directions after actual IME settling");
            verifySimpleUniversalSearch();
            require(tapText("Full mode"),"Mode switch Simple to Full not accessible");
            awaitRadio("Full selected",()->!prefs.getBoolean("simple_panel",false)&&!prefs.getBoolean("compact_panel",false),8000);
            awaitHandoffText("Compact mode");
            leaveSmartPanel();
            verifyUniversalRecentRows();
        }finally{
            prefs.edit().putBoolean("compact_panel",oldCompact).putBoolean("simple_panel",oldSimple).putBoolean("panel_show_app_shortcuts",oldShortcutVisibility).commit();
        }
        status("PASS: actual inline frozen shortcut launched its exact target in Full, Compact and Simple; cyclic mode selection and bottom search verified.");
    }

    private List<String> resultKeys(){
        List<String> keys=new java.util.ArrayList<>();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null)continue;
                android.widget.ListView rows=panelList(root);
                if(rows==null||rows.getAdapter()==null)continue;
                for(int i=0;i<rows.getCount();i++)try{
                    Object row=rows.getItemAtPosition(i);
                    java.lang.reflect.Field field=row.getClass().getDeclaredField("key");
                    field.setAccessible(true);keys.add((String)field.get(row));
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                break;
            }
        });
        return keys;
    }

    private boolean actualPublisherIcon(String exactKey){
        AtomicBoolean present=new AtomicBoolean(false);
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null)continue;
                android.widget.ListView rows=panelList(root);
                if(rows==null||rows.getAdapter()==null)continue;
                for(int i=0;i<rows.getChildCount();i++)try{
                    int at=rows.getFirstVisiblePosition()+i;
                    Object entry=rows.getItemAtPosition(at);
                    java.lang.reflect.Field key=entry.getClass().getDeclaredField("key");
                    key.setAccessible(true);
                    if(!exactKey.equals(key.get(entry)))continue;
                    View view=rows.getChildAt(i);
                    java.lang.reflect.Field icon=view.getClass().getDeclaredField("icon");
                    icon.setAccessible(true);
                    android.graphics.drawable.Drawable d=((android.widget.ImageView)icon.get(view)).getDrawable();
                    if(d instanceof android.graphics.drawable.BitmapDrawable){
                        android.graphics.Bitmap b=((android.graphics.drawable.BitmapDrawable)d).getBitmap();
                        int pixel=b.getPixel(b.getWidth()/2,b.getHeight()/2);
                        present.set(android.graphics.Color.blue(pixel)>200&&android.graphics.Color.red(pixel)<70
                                &&android.graphics.Color.green(pixel)<120);
                    }
                    return;
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                // Scroll the exact recent into the real viewport if needed.
                for(int i=0;i<rows.getCount();i++)try{
                    Object entry=rows.getItemAtPosition(i);
                    java.lang.reflect.Field key=entry.getClass().getDeclaredField("key");key.setAccessible(true);
                    if(exactKey.equals(key.get(entry))){rows.setSelection(i);break;}
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            }
        });
        return present.get();
    }

    private boolean settingsTop(){
        try{
            for(String line:shell("dumpsys activity activities").split("\n"))
                if(line.contains("topResumedActivity")&&line.contains("com.android.settings"))return true;
        }catch(Exception denied){return false;}
        return false;
    }
    private void verifyUniversalRecentRows() throws Exception{
        final String appShortcut="shortcut:"+FIXTURE+":fixture-vault";
        final String setting="settings:display";
        final String previousPins=prefs.getString("pins","");
        final int previousTab=prefs.getInt("tab",2);
        final boolean previousLive=prefs.getBoolean("live_recents_enabled",false);
        final int previousLimit=prefs.getInt("recent_limit",20);
        try{
            prefs.edit().putString("pins","").putInt("tab",1).putInt("recent_limit",100).putBoolean("live_recents_enabled",false)
                    .putBoolean("panel_show_app_shortcuts",false).commit();
            tapPublishedResult("display",setting);
            awaitRadio("actual Android Display settings opened",()->prefs.getString("recent","").startsWith(setting)
                    &&settingsTop(),15000);
            leaveSmartPanel();
            for(int mode=0;mode<3;mode++){
                prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2).commit();
                shell("pm disable-user --user 0 "+FIXTURE);
                openSmartPanel();setSearch("");settleSearchKeyboard();
                awaitRadio("opened setting and shortcut in recent results, mode "+mode,()->{
                    List<String> keys=resultKeys();
                    return keys.contains(setting)&&keys.contains(appShortcut)
                            &&keys.indexOf(setting)<keys.indexOf(appShortcut);
                },20000);
                awaitRadio("actual blue publisher icon instead of green launcher icon",()->actualPublisherIcon(appShortcut),15000);
                tapExactResult(appShortcut);
                awaitShortcut("static-exact",".ExactShortcutActivity");
                require(prefs.getString("recent","").startsWith(appShortcut),"Reopening exact shortcut did not move it to newest");
                leaveSmartPanel();
                openSmartPanel();setSearch("");settleSearchKeyboard();
                awaitRadio("recent chronology changed after actual shortcut launch",()->{
                    List<String> keys=resultKeys();
                    return keys.contains(appShortcut)&&keys.contains(setting)&&keys.indexOf(appShortcut)<keys.indexOf(setting);
                },20000);
                prefs.edit().putInt("recent_limit",1).commit();
                awaitRadio("display cap hides older real setting without throwing history away",()->{
                    List<String> keys=resultKeys();
                    return keys.contains(appShortcut)&&!keys.contains(setting);
                },15000);
                require(java.util.Arrays.asList(prefs.getString("recent","").split("\n")).contains(setting),"Changing Recents display cap deleted retained setting");
                prefs.edit().putInt("recent_limit",100).commit();
                awaitRadio("restoring display cap exposes retained setting",()->{
                    List<String> keys=resultKeys();
                    return keys.contains(setting)&&keys.contains(appShortcut);
                },15000);
                tapExactResult(setting);
                awaitRadio("actual settings route reopened from Recent",()->prefs.getString("recent","").startsWith(setting)
                        &&settingsTop(),15000);
                leaveSmartPanel();
                status("PASS: real opened Settings and frozen exact shortcut in Recents, chronology, native publisher icon, mode "+mode);
            }
        }finally{
            prefs.edit().putString("pins",previousPins).putInt("tab",previousTab).putInt("recent_limit",previousLimit)
                    .putBoolean("live_recents_enabled",previousLive).commit();
        }
    }

    private android.graphics.Rect runningCard(String label,boolean checkStyle){
        android.graphics.Rect bounds=new android.graphics.Rect();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null)continue;
                android.widget.ListView rows=panelList(root);
                if(rows==null)continue;
                for(int i=0;i<rows.getChildCount();i++){
                    View row=rows.getChildAt(i);
                    if(findText(row,label)==null||findText(row,"Running in background")==null)continue;
                    View dot=findText(row,"●");
                    if(dot==null||!dot.isShown())continue;
                    if(checkStyle){
                        require(row.getElevation()>0&&row.getBackground() instanceof android.graphics.drawable.GradientDrawable,
                                "Card not individually rounded/elevated");
                        require(rows.getDividerHeight()>=8,"Missing space between cards");
                    }
                    // View global coordinates are relative to the window root. Simple is
                    // offset to the screen edge; shell input needs physical screen coordinates.
                    if(row.getLocalVisibleRect(bounds)){
                        int[] onScreen=new int[2];row.getLocationOnScreen(onScreen);
                        bounds.offset(onScreen[0],onScreen[1]);
                    }
                    break;
                }
            }
        });
        return bounds;
    }
    private boolean closeAllReady(){
        AtomicBoolean ready=new AtomicBoolean(false);
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                View close=findText(root,"Close all apps");
                if(close!=null&&close.isShown()&&close.isEnabled())ready.set(true);
            }
        });
        return ready.get();
    }
    private java.util.Set<Integer> activeTaskIds(String pkg){
        try{
            // Only task-owned History entries indicate actual tasks. Android
            // also retains diagnostic ActivityRecord references after a task
            // has been removed; those do not mean the app task still exists.
            java.util.regex.Pattern actual=java.util.regex.Pattern.compile(
                    "^\\s*\\* Hist\\s+#\\d+: ActivityRecord\\{[^\\n]*?\\bu\\d+ "
                    +java.util.regex.Pattern.quote(pkg)+"/[^\\s]+ t(\\d+)\\b",
                    java.util.regex.Pattern.MULTILINE);
            java.util.regex.Matcher found=actual.matcher(shell("dumpsys activity activities"));
            java.util.Set<Integer> ids=new java.util.HashSet<>();
            while(found.find())ids.add(Integer.parseInt(found.group(1)));
            return ids;
        }catch(Exception failed){throw new AssertionError(failed);}
    }
    private boolean taskGone(String pkg,java.util.Set<Integer> exact){
        java.util.Set<Integer> now=activeTaskIds(pkg);
        // Keep the package-wide assertion: no task-owned record may remain,
        // and every exact task ID observed before the gesture must disappear.
        return !exact.isEmpty()&&java.util.Collections.disjoint(now,exact)&&now.isEmpty();
    }
    private static android.graphics.Rect screenRect(View v){
        int[] xy=new int[2];v.getLocationOnScreen(xy);
        return new android.graphics.Rect(xy[0],xy[1],xy[0]+v.getWidth(),xy[1]+v.getHeight());
    }
    private View panelControl(View panel,String name){
        try{
            java.lang.reflect.Field field=panel.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (View)field.get(panel);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private void verifySeparateControlSpacing(int mode){
        AtomicBoolean verified=new AtomicBoolean(false);
        runOnMainSync(()->{
            final int minGap=Math.round(4*getTargetContext().getResources().getDisplayMetrics().density);
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null||panelList(root)==null)continue;
                View archive=panelControl(root,"archiveTimestamp"),tabs=panelControl(root,"tabs");
                View quick=panelControl(root,"quickLinks"),running=panelControl(root,"runningControls");
                View toggle=panelControl(root,"autoLinks"),heading=panelControl(root,"compactTitle");
                View refresh=panelControl(root,"simpleRefresh"),footer=panelControl(root,"footer");
                require(quick.isShown()&&running.isShown(),"Missing visible control group");
                require(quick.getBackground()==null,"Auto links still has an enclosing full-width strip");
                if(archive.isShown()&&tabs.isShown()){
                    require(screenRect(tabs).top-screenRect(archive).bottom>=minGap,"Archive touches tabs");
                }
                if(tabs.isShown()){
                    require(screenRect(quick).top-screenRect(tabs).bottom>=minGap,"Tabs touch Auto links");
                }else if(archive.isShown()){
                    require(screenRect(quick).top-screenRect(archive).bottom>=minGap,"Archive touches mode heading");
                }
                require(screenRect(running).top-screenRect(quick).bottom>=minGap,"Mode controls touch running row");
                ViewGroup live=(ViewGroup)running;
                require(screenRect(live.getChildAt(1)).left-screenRect(live.getChildAt(0)).right>=minGap,
                        "Running count touches Close all apps");
                View usage=findText(root,"Allow usage access for durations");
                if(usage!=null&&usage.isShown()){
                    require(screenRect(usage).top-screenRect(running).bottom>=minGap,
                            "Usage permission prompt touches running row");
                    require(screenRect(panelList(root)).top-screenRect(usage).bottom>=minGap,
                            "Usage prompt touches app-card results");
                }
                if(mode==0)require(toggle.isShown()&&toggle.getWidth()<quick.getWidth()*.8f,
                        "Full Auto links is still stretched");
                if(mode==1&&heading.isShown())require(
                        screenRect(toggle).left-screenRect(heading).right>=minGap,
                        "Compact heading touches Auto links");
                if(mode==2)require(heading.isShown()&&refresh.isShown()
                        &&screenRect(refresh).left-screenRect(heading).right>=minGap,
                        "Simple title touches refresh");
                if(footer.isShown()){
                    ViewGroup f=(ViewGroup)footer;
                    for(int x=1;x<f.getChildCount();x++)require(
                        screenRect(f.getChildAt(x)).left-screenRect(f.getChildAt(x-1)).right>=minGap,
                        "Footer controls touch");
                }
                verified.set(true);
            }
        });
        require(verified.get(),"Could not inspect Separate cards controls");
        status("PASS: floating controls have real screen gaps in mode "+mode);
    }

    private int simpleDp(int dp){return Math.round(dp*getTargetContext().getResources().getDisplayMetrics().density);}
    private android.graphics.Rect simpleFrame(){
        android.graphics.Rect bounds=new android.graphics.Rect();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews())
                if(findSearch(root)!=null&&panelList(root)!=null)bounds.set(screenRect(root));
        });
        return bounds;
    }
    private boolean simpleShortcutColumns(int columns){
        AtomicBoolean match=new AtomicBoolean(false);
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null)continue;
                View shortcut=badgeInTree(root,"Vaultmarker · Edge Test App shortcut");
                if(shortcut==null||!shortcut.isShown()||shortcut.getWidth()==0)continue;
                ViewGroup row=(ViewGroup)shortcut.getParent();
                require(shortcut.getHeight()>=simpleDp(44),"Resized shortcut has too small a touch target");
                if(row.getChildCount()!=columns)continue;
                if(columns==2){
                    require(row.getChildAt(1).getLeft()-row.getChildAt(0).getRight()>=simpleDp(6),
                            "Resized shortcut buttons touch");
                }
                match.set(true);
            }
        });
        return match.get();
    }
    private void tapSimpleRunningCount() throws Exception{
        android.graphics.Rect target=new android.graphics.Rect();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null||panelList(root)==null)continue;
                View v=((ViewGroup)panelControl(root,"runningControls")).getChildAt(0);
                if(v.isShown()&&v.isClickable())target.set(screenRect(v));
            }
        });
        require(!target.isEmpty(),"Simple running count is not clickable");
        shell("input tap "+target.centerX()+" "+target.centerY());
    }
    private void simpleDrag(int horizontal,int vertical,int dx,int dy) throws Exception{
        android.graphics.Rect before=simpleFrame();
        require(!before.isEmpty(),"Simple panel missing before resize");
        int rim=simpleDp(5);
        int x=horizontal<0?before.left+rim:horizontal>0?before.right-rim:before.centerX();
        int y=vertical<0?before.top+rim:vertical>0?before.bottom-rim:before.centerY();
        shell("input swipe "+x+" "+y+" "+(x+simpleDp(dx))+" "+(y+simpleDp(dy))+" 550");
        awaitRadio("real Simple panel drag",()->{
            android.graphics.Rect after=simpleFrame();
            int tolerance=simpleDp(4);
            return !after.isEmpty()&&(horizontal==0?Math.abs(after.left-before.left)<=tolerance&&Math.abs(after.right-before.right)<=tolerance:
                    horizontal<0?Math.abs(after.right-before.right)<=tolerance&&Math.abs(after.left-before.left)>tolerance:
                    Math.abs(after.left-before.left)<=tolerance&&Math.abs(after.right-before.right)>tolerance)
                    &&(vertical==0?Math.abs(after.top-before.top)<=tolerance&&Math.abs(after.bottom-before.bottom)<=tolerance:
                    vertical<0?Math.abs(after.bottom-before.bottom)<=tolerance&&Math.abs(after.top-before.top)>tolerance:
                    Math.abs(after.top-before.top)<=tolerance&&Math.abs(after.bottom-before.bottom)>tolerance);
        },9000);
        status("PASS: Simple real edge/corner drag "+horizontal+","+vertical+" from "+before+" to "+simpleFrame());
    }
    private void verifySimpleResizeAndSort() throws Exception{
        final String prefix="simple_panel_portrait_";
        java.util.Map<String,?> previous=prefs.getAll();
        try{
            leaveSmartPanel();
            prefs.edit().remove(prefix+"width").remove(prefix+"height").remove(prefix+"x").remove(prefix+"y")
                    .putBoolean("simple_panel",true).putBoolean("compact_panel",false)
                    .putString("pins",BROWSER+"/"+BROWSER+".Launcher")
                    .putString("recent",FIXTURE+"/"+FIXTURE+".FixtureActivity").commit();
            shell("pm enable --user 0 "+BROWSER);
            shell("am force-stop "+BROWSER);
            shell("am start -W -n "+FIXTURE+"/.FixtureActivity");
            shell("input keyevent KEYCODE_HOME");
            SystemClock.sleep(700);
            openSmartPanel();setSearch("");settleSearchKeyboard();
            awaitRadio("normal pinned app before green-dot app",()->{
                java.util.List<String> a=resultNames();
                return a.indexOf("Fixture Text Reader")>=0&&a.indexOf("Edge Test App")>a.indexOf("Fixture Text Reader");
            },25000);
            awaitRadio("running task snapshot ready",this::closeAllReady,42000);
            tapSimpleRunningCount();
            awaitRadio("Simple running first order",()->{
                java.util.List<String> a=resultNames();
                return a.indexOf("Edge Test App")>=0&&a.indexOf("Fixture Text Reader")>a.indexOf("Edge Test App");
            },12000);
            awaitRadio("green-dot card is now visible",()->!runningCard("Edge Test App",false).isEmpty(),12000);
            tapSimpleRunningCount();
            awaitRadio("Simple original order restored",()->{
                java.util.List<String> a=resultNames();
                return a.indexOf("Fixture Text Reader")>=0&&a.indexOf("Edge Test App")>a.indexOf("Fixture Text Reader");
            },12000);
            status("PASS: Simple running-count tap puts real green-dot app first, second tap restores shelf");
            setSearch("Edge Test App");
            awaitRadio("narrow Simple shortcut stack",()->simpleShortcutColumns(1),20000);
            // Default Simple starts at the handle side; fixture emulator defaults right.
            android.graphics.Rect narrow=simpleFrame();
            int display=getTargetContext().getResources().getDisplayMetrics().widthPixels;
            if(narrow.left>=display-narrow.right){
                simpleDrag(-1,0,-112,0);
            }else simpleDrag(1,0,112,0);
            awaitRadio("wide two-column shortcuts",()->simpleShortcutColumns(2),12000);
            android.graphics.Rect wide=simpleFrame();
            // Exercise both side grips and a corner, preserving the opposite anchors.
            simpleDrag(-1,0,20,0);
            simpleDrag(1,0,-20,0);
            simpleDrag(0,-1,0,30);
            simpleDrag(0,1,0,-30);
            simpleDrag(-1,-1,12,15);
            android.graphics.Rect resized=simpleFrame();
            require(resized.width()<wide.width()&&resized.height()<wide.height(),"Resize dimensions not changed");
            awaitRadio("narrow shortcuts restack",()->simpleShortcutColumns(1),12000);
            require(prefs.getInt(prefix+"width",0)>0&&prefs.getInt(prefix+"height",0)>0,"Simple geometry not saved");
            for(String key:new String[]{"panel_portrait_width","panel_portrait_height","panel_portrait_x","panel_portrait_y"})
                require(java.util.Objects.equals(previous.get(key),prefs.getAll().get(key)),"Simple drag changed Full geometry: "+key);
            leaveSmartPanel();openSmartPanel();settleSearchKeyboard();
            int tolerance=simpleDp(4);
            // The keyboard button changes before the OS finishes applying IME
            // insets. Wait for the actual saved, keyboard-free frame to return.
            awaitRadio("Simple saved geometry restored after IME settles",()->{
                android.graphics.Rect reopened=simpleFrame();
                return Math.abs(resized.left-reopened.left)<=tolerance&&Math.abs(resized.top-reopened.top)<=tolerance
                        &&Math.abs(resized.width()-reopened.width())<=tolerance&&Math.abs(resized.height()-reopened.height())<=tolerance;
            },12000);
            require(simpleBottomSearch(),"Resized Simple lost bottom search");
            leaveSmartPanel();
            status("PASS: Simple resize, adaptive shortcut columns, and independent persisted frame");
        }finally{
            SharedPreferences.Editor edit=prefs.edit();
            for(String k:new String[]{"pins","recent",prefix+"width",prefix+"height",prefix+"x",prefix+"y",prefix+"dock"}){
                Object v=previous.get(k);
                if(v instanceof Integer)edit.putInt(k,(Integer)v);
                else if(v instanceof String)edit.putString(k,(String)v);
                else edit.remove(k);
            }
            edit.commit();
        }
    }

    private List<String> visibleLaunchKeys(){
        List<String> keys=new java.util.ArrayList<>();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null)continue;
                android.widget.ListView lv=panelList(root);
                if(lv==null||lv.getAdapter()==null)continue;
                for(int i=0;i<lv.getCount()&&keys.size()<32;i++){
                    Object entry=lv.getItemAtPosition(i);
                    try{
                        java.lang.reflect.Field name=entry.getClass().getDeclaredField("name");
                        name.setAccessible(true);
                        java.lang.reflect.Field key=entry.getClass().getDeclaredField("key");
                        key.setAccessible(true);
                        if(name.get(entry)!=null)keys.add((String)key.get(entry));
                    }catch(ReflectiveOperationException fail){throw new AssertionError(fail);}
                }
            }
        });
        return keys;
    }
    private android.graphics.Rect scrollViewport(){
        android.graphics.Rect bounds=new android.graphics.Rect();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null)continue;
                android.widget.ListView lv=panelList(root);
                if(lv!=null&&lv.isShown())bounds.set(screenRect(lv));
            }
        });
        return bounds;
    }
    private Object currentPanelAdapter(){
        java.util.concurrent.atomic.AtomicReference<Object> result=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null)continue;
                android.widget.ListView lv=panelList(root);
                if(lv!=null)result.set(lv.getAdapter());
            }
        });
        return result.get();
    }
    private String currentScrollFrame(){
        java.util.concurrent.atomic.AtomicReference<String> value=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null)continue;
                android.widget.ListView lv=panelList(root);
                if(lv==null||!lv.isShown()||lv.isLayoutRequested()||lv.getChildCount()==0)continue;
                StringBuilder signature=new StringBuilder().append(lv.getFirstVisiblePosition()).append(':').append(lv.getCount());
                for(int i=0;i<lv.getChildCount();i++)signature.append(':').append(screenRect(lv.getChildAt(i)));
                value.set(signature.toString());
            }
        });return value.get();
    }
    private void verifyScrollTiles(boolean pixels) throws Exception{
        if(pixels){
            // Geometry is tested while scrolling separately. Screenshots must
            // sample the same painted frame rather than a later fling position.
            final String[] previous={null};
            awaitRadio("card viewport visually settled",()->{
                String now=currentScrollFrame();
                boolean stable=now!=null&&now.equals(previous[0]);
                previous[0]=now;
                return stable;
            },7000);
            SystemClock.sleep(80);
        }
        List<int[]> probes=new java.util.ArrayList<>();
        AtomicBoolean checked=new AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicReference<AssertionError> invalid=new java.util.concurrent.atomic.AtomicReference<>();
        awaitRadio("scroll viewport has completed pending layout",()->{
            runOnMainSync(()->{
                try{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if(findSearch(root)==null)continue;
                android.widget.ListView lv=panelList(root);
                if(lv==null||!lv.isShown()||lv.getChildCount()==0||lv.isLayoutRequested())continue;
                android.graphics.Rect viewport=screenRect(lv);
                int top=viewport.top+lv.getPaddingTop(),bottom=viewport.bottom-lv.getPaddingBottom();
                int gap=lv.getDividerHeight()+simpleDp(4);
                View previous=null;
                for(int i=0;i<lv.getChildCount();i++){
                    View row=lv.getChildAt(i);
                    android.graphics.Rect r=screenRect(row);
                    require(row.getHeight()>0&&row.getVisibility()==View.VISIBLE&&row.getAlpha()==1f,"Invisible recycled card");
                    require(Math.abs(row.getTranslationX())<1&&Math.abs(row.getTranslationY())<1,"Stale swipe transform on card");
                    if(previous!=null)require(row.getTop()-previous.getBottom()<=gap,
                            "Blank space between laid-out cards: "+(row.getTop()-previous.getBottom()));
                    else if(lv.getFirstVisiblePosition()>0)require(r.top<=top+gap,"Blank space above scrolled cards: "+r.top+" > "+top);
                    previous=row;
                    if(pixels&&row.getBackground() instanceof android.graphics.drawable.GradientDrawable){
                        int y=(Math.max(top,r.top)+Math.min(bottom,r.bottom))/2;
                        if(y>=r.top+simpleDp(22)&&y<=r.bottom-simpleDp(22)){
                            int fill=((android.graphics.drawable.GradientDrawable)row.getBackground()).getColor().getDefaultColor();
                            probes.add(new int[]{r.left+simpleDp(5),y,fill});
                        }
                    }
                }
                if(lv.getLastVisiblePosition()<lv.getCount()-1)
                    require(screenRect(previous).bottom>=bottom-gap,"Blank space below scrolled cards: bottom="+screenRect(previous).bottom
                            +" viewport="+bottom+" gap="+gap+" last="+lv.getLastVisiblePosition()+" count="+lv.getCount()+" layout="+lv.isLayoutRequested());
                checked.set(true);
            }
                }catch(AssertionError failure){invalid.set(failure);}
            });
            if(invalid.get()!=null){
                try{shell("screencap -p /sdcard/edgeswitch-scroll-failure.png");}catch(Exception ignored){}
                status("Scroll failure frame: "+currentScrollFrame());
                throw invalid.get();
            }
            return checked.get();
        },4000);
        require(checked.get(),"No visible scrolling cards");
        if(pixels){
            require(!probes.isEmpty(),"No actual card pixels to inspect");
            android.graphics.Bitmap shot=ui.takeScreenshot();
            require(shot!=null,"Could not capture scrolling cards");
            int matching=0;
            for(int[] probe:probes){
                if(probe[0]<0||probe[0]>=shot.getWidth()||probe[1]<0||probe[1]>=shot.getHeight())continue;
                int actual=shot.getPixel(probe[0],probe[1]),fill=probe[2];
                if(Math.abs(android.graphics.Color.red(actual)-android.graphics.Color.red(fill))<=18
                        &&Math.abs(android.graphics.Color.green(actual)-android.graphics.Color.green(fill))<=18
                        &&Math.abs(android.graphics.Color.blue(actual)-android.graphics.Color.blue(fill))<=18)matching++;
            }
            if(matching==0)shell("screencap -p /sdcard/edgeswitch-scroll-failure.png");
            require(matching>0,"Screen pixels did not contain visible app card surfaces; probes="+probes.size()+" frame="+currentScrollFrame());
        }
    }
    private void verifyScrollAllModes() throws Exception{
        leaveSmartPanel();
        prefs.edit().putBoolean("simple_panel",true).putBoolean("compact_panel",false).commit();
        openSmartPanel();setSearch("");settleSearchKeyboard();
        awaitRadio("multiple installed apps to scroll",()->visibleLaunchKeys().size()>=8,25000);
        List<String> keys=visibleLaunchKeys();
        leaveSmartPanel();
        String timeKey="recent_time:"+keys.get(0);
        String oldTime=prefs.getString(timeKey,null);
        try{
            for(int mode=0;mode<3;mode++){
                prefs.edit().putBoolean("simple_panel",mode==2).putBoolean("compact_panel",mode==1)
                        .putString("appearance_v1","2:6:3:#3673AB").putString("pins","")
                        .putString("recent",String.join("\n",keys)).putInt("tab",1).commit();
                openSmartPanel();setSearch("");settleSearchKeyboard();
                awaitRadio("populated scroll list",()->resultNames().size()>=8,20000);
                Object adapter=currentPanelAdapter();
                require(adapter!=null,"Scroll list missing");
                for(int i=0;i<6;i++){
                    android.graphics.Rect r=scrollViewport();
                    require(r.height()>simpleDp(100),"Scroll viewport too short");
                    int x=r.centerX(),y1=r.top+r.height()*4/5,y2=r.top+r.height()/5;
                    if(i>=3){int t=y1;y1=y2;y2=t;}
                    shell("input swipe "+x+" "+y1+" "+x+" "+y2+" 150");
                    // Change the real recent timestamp while the fling is still
                    // running; the production preference listener refreshes rows.
                    prefs.edit().putString(timeKey,Long.toString(System.currentTimeMillis()+i))
                        .putString("pins",i%2==0?keys.get(0):"").commit();
                    SystemClock.sleep(300);
                    verifyScrollTiles(false);
                    SystemClock.sleep(900);
                    verifyScrollTiles(true);
                    require(currentPanelAdapter()==adapter,"Same-scope refresh replaced the scrolling adapter");
                }
                leaveSmartPanel();
                status("PASS: actual scrolling and background timestamp refresh with continuous painted cards, mode "+mode);
            }
        }finally{
            SharedPreferences.Editor edit=prefs.edit();
            if(oldTime==null)edit.remove(timeKey);else edit.putString(timeKey,oldTime);
            edit.commit();
        }
    }

    private void verifyCardRunning() throws Exception{
        java.util.Map<String,?> before=prefs.getAll();
        SharedPreferences freeze=getTargetContext().getSharedPreferences("auto_freeze",0);
        boolean keep=freeze.getBoolean("skip_active_notifications",false);
        freeze.edit().putBoolean("skip_active_notifications",false).commit();
        String key=FIXTURE+"/"+FIXTURE+".FixtureActivity";
        try{
            shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
            for(int mode=0;mode<3;mode++){
                leaveSmartPanel();
                prefs.edit().putBoolean("compact_panel",mode==1).putBoolean("simple_panel",mode==2)
                        .putBoolean("live_recents_enabled",true).putBoolean("live_recents_shizuku",true)
                        .putString("appearance_v1",(mode==0?"2:6:4:#3673AB":"1:6:4:#3673AB"))
                        .putString("recent",key).putString("pins","").putInt("tab",1).commit();
                shell("pm enable --user 0 "+FIXTURE);
                shell("am force-stop "+FIXTURE);
                shell("am start -W -f 0x10008000 -n "+FIXTURE+"/.FixtureActivity");
                awaitHandoffText("Edge Test App opened");
                java.util.Set<Integer> intended=activeTaskIds(FIXTURE);
                require(!intended.isEmpty(),"No task-owned fixture activity before dismissal");
                shell("input keyevent KEYCODE_HOME");
                SystemClock.sleep(700);
                openSmartPanel();
                setSearch("");
                awaitRadio("card layout active",()->resultNames().contains("Edge Test App"),20000);
                settleSearchKeyboard();
                awaitRadio("actual card keyboard hidden",()->!keyboardActuallyVisible(),15000);
                awaitRadio("actual green-dot background card",()->!runningCard("Edge Test App",true).isEmpty(),42000);
                awaitRadio("Close all apps enabled",this::closeAllReady,13000);
                verifySeparateControlSpacing(mode);
                shell("screencap -p /sdcard/edgeswitch-controls-"+mode+".png");
                if(mode==2){
                    android.graphics.Rect r=runningCard("Edge Test App",true);
                    require(r.width()>80&&r.height()>20,"Incomplete Simple card bounds: "+r);
                    status("Simple running card on screen: "+r);
                    shell("input swipe "+(r.left+r.width()/7)+" "+r.centerY()+" "+(r.right-r.width()/7)+" "+r.centerY()+" 360");
                    require(smartPanelVisible(),"Swipe went outside the Simple panel");
                }else require(tapText("Close all apps"),"Close all apps could not be pressed");
                awaitRadio("background task removed",()->taskGone(FIXTURE,intended),25000);
                awaitRadio("green dot removed",()->runningCard("Edge Test App",false).isEmpty(),15000);
                require(shell("pm list packages -e").contains("package:"+FIXTURE),"Closing froze the fixture");
                require(resultNames().contains("Edge Test App"),"Closing removed the app from the panel");
                status("PASS: cards and actual non-freezing background close in mode "+mode);
            }
            // Reopen Simple mode and exercise bulk close there too.
            leaveSmartPanel();
            shell("am start -W -f 0x10008000 -n "+FIXTURE+"/.FixtureActivity");
            awaitHandoffText("Edge Test App opened");
            java.util.Set<Integer> intendedBulk=activeTaskIds(FIXTURE);
            require(!intendedBulk.isEmpty(),"No task-owned fixture activity before Simple Close all");
            shell("input keyevent KEYCODE_HOME");
            SystemClock.sleep(700);
            openSmartPanel();setSearch("");
            awaitRadio("Simple Close all apps enabled",this::closeAllReady,42000);
            require(tapText("Close all apps"),"Simple Close all apps did not accept tap");
            awaitRadio("Simple close all removed background app",()->taskGone(FIXTURE,intendedBulk),25000);
            require(shell("pm list packages -e").contains("package:"+FIXTURE),"Close all froze app");
            leaveSmartPanel();
            verifySimpleResizeAndSort();
            verifyScrollAllModes();
        }finally{
            SharedPreferences.Editor e=prefs.edit();
            for(String k:new String[]{"compact_panel","simple_panel","live_recents_enabled","live_recents_shizuku","appearance_v1","recent","pins","tab"}){
                Object v=before.get(k);
                if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);
                else if(v instanceof Integer)e.putInt(k,(Integer)v);
                else if(v instanceof String)e.putString(k,(String)v);
                else e.remove(k);
            }
            e.commit();freeze.edit().putBoolean("skip_active_notifications",keep).commit();
        }
        status("PASS: separated theme-colored cards, green dots, horizontal dismiss and Close all apps in all three modes.");
    }

    private void verifyFloatingCards() throws Exception{
        java.util.Map<String,?> before=prefs.getAll();
        String fixtureKey=FIXTURE+"/"+FIXTURE+".FixtureActivity";
        String otherKey=BROWSER+"/"+BROWSER+".Launcher";
        try{
            leaveSmartPanel();
            shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
            shell("pm enable --user 0 "+FIXTURE);
            shell("pm enable --user 0 "+BROWSER);
            prefs.edit().putBoolean("compact_panel",false).putBoolean("simple_panel",false)
                    .putBoolean("live_recents_enabled",false).putString("appearance_v1","2:6:4:#3673AB")
                    .putString("recent",fixtureKey+"\n"+otherKey).putString("pins","").putInt("tab",1)
                    .putInt("panel_entrance",1).putInt("panel_entrance_speed",1).commit();
            shell("input keyevent KEYCODE_HOME");
            SystemClock.sleep(1500);
            shell("screencap -p /sdcard/edgeswitch-before-cards.png");
            android.graphics.Bitmap beforePanel=ui.takeScreenshot();
            require(beforePanel!=null,"Could not capture underlying launcher");
            openSmartPanel();setSearch("");
            awaitRadio("two actual recents",()->resultNames().contains("Edge Test App")&&resultNames().contains("Fixture Text Reader"),25000);
            settleSearchKeyboard();
            // Actual visible row gap and actual shortcut bounds, not a screenshot mock-up.
            final android.graphics.Rect gap=new android.graphics.Rect();
            final android.graphics.Rect[] rowBounds={new android.graphics.Rect()};
            awaitRadio("visible floating cards and shortcuts",()->{
                AtomicBoolean ready=new AtomicBoolean(false);
                runOnMainSync(()->{
                    for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                        if(findSearch(root)==null)continue;
                        android.widget.ListView rows=panelList(root);
                        if(rows==null||rows.getChildCount()<2)continue;
                        View first=rows.getChildAt(0),second=rows.getChildAt(1);
                        if(findText(first,"Edge Test App")==null)continue;
                        View shortcut=badgeInTree(first,"Vaultmarker · Edge Test App shortcut");
                        if(shortcut==null||!shortcut.isShown()||shortcut.getWidth()==0)continue;
                        android.graphics.drawable.Drawable outer=root.getBackground();
                        require(outer instanceof android.graphics.drawable.GradientDrawable,"Missing transparent root surface");
                        require(((android.graphics.drawable.GradientDrawable)outer).getColor().getDefaultColor()==0,
                                "Full panel was still painted");
                        require(root.getElevation()==0,"Outer background shadow still present");
                        require(rows.getBackground() instanceof android.graphics.drawable.ColorDrawable
                                &&((android.graphics.drawable.ColorDrawable)rows.getBackground()).getColor()==0,
                                "List was painted behind cards");
                        require(rows.getDividerHeight()>0&&rows.getDividerHeight()<=Math.round(10*getTargetContext().getResources().getDisplayMetrics().density),
                                "Gap is too large or absent");
                        require(first.getBackground() instanceof android.graphics.drawable.GradientDrawable&&first.getElevation()>0,
                                "Individual rounded card missing");
                        require(((android.graphics.drawable.GradientDrawable)first.getBackground()).getColor().getDefaultColor()!=0,
                                "Individual app card is not opaque");
                        float d=getTargetContext().getResources().getDisplayMetrics().density;
                        require(shortcut.getHeight()>=Math.round(44*d),"Shortcut too small");
                        require(shortcut.getParent() instanceof ViewGroup,"Shortcut row missing");
                        ViewGroup line=(ViewGroup)shortcut.getParent();
                        require(line.getChildCount()>=2,"Fixture pair was not visible");
                        View left=line.getChildAt(0),right=line.getChildAt(1);
                        int leftGap=right.getLeft()-left.getRight();
                        require(leftGap>=Math.round(6*d),"Shortcut borders touch or are cramped: "+leftGap);
                        int[] p=new int[2],q=new int[2];
                        first.getLocationOnScreen(p);second.getLocationOnScreen(q);
                        if(q[1]<=p[1]+first.getHeight())continue;
                        gap.set(p[0]+first.getWidth()/4,p[1]+first.getHeight(),p[0]+first.getWidth()*3/4,q[1]);
                        rowBounds[0].set(p[0],p[1],p[0]+first.getWidth(),p[1]+first.getHeight());
                        ready.set(true);
                    }
                });
                return ready.get();
            },20000);
            SystemClock.sleep(700);
            android.graphics.Bitmap afterPanel=ui.takeScreenshot();
            require(afterPanel!=null,"Could not capture separate cards");
            shell("screencap -p /sdcard/edgeswitch-floating-cards.png");
            int equal=0,total=0;
            int yy=gap.centerY();
            require(yy>0&&yy<beforePanel.getHeight(),"Gap outside screenshot: "+gap);
            for(int x=gap.left;x<gap.right;x+=Math.max(1,gap.width()/20)){
                int a=beforePanel.getPixel(x,yy),b=afterPanel.getPixel(x,yy);
                int diff=Math.abs(android.graphics.Color.red(a)-android.graphics.Color.red(b))
                        +Math.abs(android.graphics.Color.green(a)-android.graphics.Color.green(b))
                        +Math.abs(android.graphics.Color.blue(a)-android.graphics.Color.blue(b));
                total++;if(diff<=12)equal++;
            }
            status("Floating gap pixels matching underlying launcher: "+equal+"/"+total+" at "+gap);
            require(equal>=total*3/4,"Wallpaper/app did not show through the app-card gap");
            beforePanel.recycle();afterPanel.recycle();
            shell("screencap -p /sdcard/edgeswitch-floating-cards.png");
            leaveSmartPanel();
            for(int style=0;style<4;style++){
                final int selectedStyle=style;
                prefs.edit().putString("appearance_v1","2:6:"+style+":#3673AB").commit();
                openSmartPanel();setSearch("Edge Test App");
                if(description(ui.getRootInActiveWindow(),"Hide keyboard")!=null)tapText("Hide keyboard");
                awaitRadio("spacious shortcuts in style "+style,()->{
                    AtomicBoolean match=new AtomicBoolean(false);
                    runOnMainSync(()->{
                        for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                            View shortcut=badgeInTree(root,"Vaultmarker · Edge Test App shortcut");
                            if(shortcut==null||!shortcut.isShown()||shortcut.getWidth()==0||!(shortcut.getParent() instanceof ViewGroup))continue;
                            ViewGroup line=(ViewGroup)shortcut.getParent();
                            if(line.getChildCount()<2)continue;
                            float d=getTargetContext().getResources().getDisplayMetrics().density;
                            require(shortcut.getHeight()>=Math.round(44*d),"Small shortcut in style "+selectedStyle);
                            require(line.getChildAt(1).getLeft()-line.getChildAt(0).getRight()>=Math.round(6*d),
                                    "Shortcut borders touch in style "+selectedStyle);
                            match.set(true);
                        }
                    });
                    return match.get();
                },20000);
                status("PASS: full-size spaced shortcut buttons in appearance style "+style);
                leaveSmartPanel();
            }
        }finally{
            SharedPreferences.Editor e=prefs.edit();
            for(String k:new String[]{"compact_panel","simple_panel","live_recents_enabled","appearance_v1","recent","pins","tab","panel_entrance","panel_entrance_speed"}){
                Object v=before.get(k);
                if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);
                else if(v instanceof Integer)e.putInt(k,(Integer)v);
                else if(v instanceof String)e.putString(k,(String)v);
                else e.remove(k);
            }
            e.commit();
        }
        status("PASS: transparent floating card gap shows actual launcher pixels, tile borders remain opaque and shortcuts have full-size separated bounds.");
    }

    private void verifySimpleUniversalSearch() throws Exception {
        java.util.Map<String,?> original=prefs.getAll();
        try {
            prefs.edit().putBoolean("web_search_enabled",true)
                    .putBoolean("web_search_suggestions",false)
                    .putString("web_search_engine","google")
                    .putBoolean("archive_phone_searches",true).commit();
            setSearch("settings display");
            awaitRadio("Simple mode returns real Android settings",()->resultNames().stream()
                    .anyMatch(x->x.equals("Display")||x.equals("Display settings")),15000);
            setSearch("vaultmarker");
            awaitRadio("Simple mode returns shortcut itself",()->resultNames().stream()
                    .anyMatch(x->x.toLowerCase(java.util.Locale.ROOT).contains("vaultmarker")),15000);
            setSearch("edge tset app");
            awaitRadio("Simple mode uses normal fuzzy app ranking",()->resultNames().contains("Edge Test App"),15000);
            // A submitted phone search must appear as a distinct history result in Simple.
            android.content.Context c=getTargetContext();
            ClassLoader loader=c.getClassLoader();
            Class<?> archive=loader.loadClass(EDGE+".SearchArchive");
            Class<?> engine=loader.loadClass(EDGE+".WebSearchPolicy$Engine");
            java.lang.reflect.Method save=archive.getDeclaredMethod("save",android.content.Context.class,engine,CharSequence.class,long.class);
            save.setAccessible(true);
            save.invoke(null,c,null,"persistent search test marker",System.currentTimeMillis());
            java.lang.reflect.Method match=archive.getDeclaredMethod("match",android.content.Context.class,String.class,android.os.CancellationSignal.class);
            match.setAccessible(true);
            awaitRadio("Simple history fixture committed",()->{
                try{return !((java.util.List<?>)match.invoke(null,c,"persistent search test marker",new android.os.CancellationSignal())).isEmpty();}
                catch(Exception fail){throw new AssertionError(fail);}
            },8000);
            setSearch("persistent search test marker");
            awaitRadio("Simple mode finds phone search history",()->resultNames().contains("persistent search test marker"),15000);
            setSearch("zzqsimplefallbackqqzz");
            awaitHandoffText("Search Google");
            setSearch("");
            awaitRadio("Simple shelf and bottom search restored when cleared",this::simpleBottomSearch,15000);
        } finally {
            SharedPreferences.Editor edit=prefs.edit();
            for(String key:new String[]{"web_search_enabled","web_search_suggestions","archive_phone_searches","web_search_engine"}){
                Object old=original.get(key);
                if(old instanceof Boolean)edit.putBoolean(key,(Boolean)old);
                else if(old instanceof String)edit.putString(key,(String)old);
                else edit.remove(key);
            }
            edit.commit();
        }
        status("PASS: Simple mode uses universal search for Android settings, exact shortcut, fuzzy app, phone history, and web fallback.");
    }

    private boolean tapDialogButton(int id,String label){
        AtomicBoolean clicked=new AtomicBoolean(false);
        long until=SystemClock.elapsedRealtime()+14000;
        while(!clicked.get()&&SystemClock.elapsedRealtime()<until){
            runOnMainSync(()->{
                for(View window:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                    View button=window.findViewById(id);
                    if(button instanceof TextView&&button.isShown()&&button.isEnabled()
                            &&label.equalsIgnoreCase(((TextView)button).getText().toString())){
                        clicked.set(button.performClick());
                        if(clicked.get())break;
                    }
                }
            });
            if(!clicked.get())SystemClock.sleep(150);
        }
        return clicked.get();
    }

    private View runningIconStrip(){
        for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
            View strip=runningIconStrip(root);
            if(strip!=null)return strip;
        }
        return null;
    }

    private View runningIconStrip(View view){
        if("Running app icons".contentEquals(view.getAccessibilityPaneTitle()==null?"":view.getAccessibilityPaneTitle()))
            return view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                View found=runningIconStrip(group.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
    }

    private boolean runningStripVisible(){
        AtomicBoolean visible=new AtomicBoolean();
        runOnMainSync(()->visible.set(runningIconStrip()!=null));
        return visible.get();
    }

    private void swipeHandle(int dx,int dy) throws Exception{
        android.graphics.Rect handle=scannerHandle();
        require(!handle.isEmpty(),"No handle to swipe");
        int x=handle.centerX(),y=handle.centerY();
        shell("input swipe "+x+" "+y+" "+(x+dx)+" "+(y+dy)+" 160");
    }

    private void configureSwipeUpInSettings(String... enabled) throws Exception {
        Activity page=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".MainActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        Class<?> settings=getTargetContext().getClassLoader().loadClass(EDGE+".HandleSettings");
        java.lang.reflect.Method show=settings.getDeclaredMethod("show",Activity.class);
        show.setAccessible(true);
        runOnMainSync(()->{
            try{show.invoke(null,page);}
            catch(ReflectiveOperationException failed){throw new AssertionError(failed);}
        });
        require(clickEdgeText("Swipe up actions"),"Missing swipe-up settings in Sidebar handle");
        for(String action:enabled)require(tapSwipeUpChoice(action),"Could not select "+action);
        require(tapDialogButton(android.R.id.button1,"Save actions"),"Could not save swipe-up choices");
        shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(650);
    }

    private AccessibilityNodeInfo actionChoiceList(AccessibilityNodeInfo node){
        if(node==null)return null;
        if(node.isScrollable()&&"android.widget.ListView".contentEquals(String.valueOf(node.getClassName())))return node;
        for(int i=0;i<node.getChildCount();i++){
            AccessibilityNodeInfo found=actionChoiceList(node.getChild(i));
            if(found!=null)return found;
        }
        return null;
    }
    private boolean tapSwipeUpChoice(String label){
        for(int i=0;i<15;i++){
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            AccessibilityNodeInfo node=lookup(root,EDGE,label,false);
            if(node!=null&&node.isVisibleToUser())return tapText(label);
            AccessibilityNodeInfo scroll=actionChoiceList(root);
            if(scroll!=null)scroll.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            SystemClock.sleep(220);
        }
        return false;
    }
    private boolean mediaLogContains(int key){
        try{return shell("logcat -d -s EdgeSwitchMedia:I").contains("key="+key);}
        catch(Exception failure){return false;}
    }
    private void verifyExpandedSwipeUpActions() throws Exception{
        String key="sidebar_handle_swipe_up_actions";
        android.media.AudioManager audio=getTargetContext().getSystemService(android.media.AudioManager.class);
        require(audio!=null,"AudioManager unavailable");
        int stream=android.media.AudioManager.STREAM_MUSIC,oldVolume=audio.getStreamVolume(stream);
        boolean oldMute=audio.isStreamMute(stream);
        try{
            shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
            prefs.edit().remove(key).putInt("sidebar_handle_open",2).putInt("sidebar_handle_x",950)
                    .putInt("sidebar_handle_y",500).commit();
            startPersistentScannerHandle();
            shell("input keyevent KEYCODE_HOME");
            SystemClock.sleep(700);
            configureSwipeUpInSettings("Media volume up");
            awaitRadio("new action saved from real Settings",()->prefs.getInt(key,0)==(1<<9),5000);
            int min=audio.getStreamMinVolume(stream),max=audio.getStreamMaxVolume(stream);
            require(max>min,"Emulator volume fixed");
            int target=Math.max(min,Math.min(max-1,(min+max)/2));
            audio.adjustStreamVolume(stream,android.media.AudioManager.ADJUST_UNMUTE,0);
            audio.setStreamVolume(stream,target,0);
            awaitRadio("fixture media volume baseline",()->audio.getStreamVolume(stream)==target,5000);
            swipeHandle(0,-105);
            awaitRadio("single swipe raised real media volume",()->audio.getStreamVolume(stream)>target,8000);
            SystemClock.sleep(750);
            prefs.edit().putInt(key,1<<10).commit();
            SystemClock.sleep(600);
            swipeHandle(0,-105);
            awaitRadio("single swipe lowered real media volume",()->audio.getStreamVolume(stream)==target,8000);
            SystemClock.sleep(750);
            prefs.edit().putInt(key,1<<11).commit();
            SystemClock.sleep(600);
            swipeHandle(0,-105);
            awaitRadio("single swipe mutes media",()->audio.isStreamMute(stream),8000);
            SystemClock.sleep(750);
            swipeHandle(0,-105);
            awaitRadio("same swipe unmutes media",()->!audio.isStreamMute(stream),8000);
            SystemClock.sleep(750);
            status("PASS: real customizable swipe-up media volume raise/lower/mute/unmute");
            shell("pm enable --user 0 "+FIXTURE);
            shell("am start -W -n "+FIXTURE+"/.FixtureMediaActivity");
            awaitHandoffText("EdgeSwitch media control fixture");
            prefs.edit().putInt(key,(1<<6)|(1<<7)|(1<<8)).commit();
            shell("logcat -c");
            for(int[] item:new int[][]{{1<<6,android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE},
                    {1<<7,android.view.KeyEvent.KEYCODE_MEDIA_NEXT},{1<<8,android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS}}){
                String label=item[0]==(1<<6)?"Play / pause media":item[0]==(1<<7)?"Next track":"Previous track";
                swipeHandle(0,-105);
                awaitHandoffText("Swipe up actions");
                require(waitExact("Play / pause media")&&waitExact("Next track")&&waitExact("Previous track"),
                        "Selected media action menu incomplete");
                require(!containsHandoffText(ui.getRootInActiveWindow(),"Calculator",0),"Unselected Calculator appeared");
                require(tapText(label),"Could not choose "+label);
                awaitRadio("actual media session received "+label,()->mediaLogContains(item[1]),12000);
                awaitHandoffText("EdgeSwitch media control fixture");
            }
            status("PASS: actual media session received play/pause, next and previous from swipe menu (silent fixture)");
            shell("am force-stop "+FIXTURE);
            shell("input keyevent KEYCODE_HOME");
            prefs.edit().putInt(key,1<<23).commit();
            SystemClock.sleep(500);
            swipeHandle(0,-105);
            awaitRadio("native display settings opens",()->{
                AccessibilityNodeInfo root=ui.getRootInActiveWindow();
                return root!=null&&"com.android.settings".contentEquals(root.getPackageName());
            },12000);
            shell("input keyevent KEYCODE_HOME");
            // User-authorized accessibility service is optional; explicitly grant it
            // only on this disposable emulator and test actual Android System UI.
            final String service=EDGE+"/.ForegroundEnableService";
            String before=shell("settings get secure enabled_accessibility_services").trim();
            String enabledBefore=shell("settings get secure accessibility_enabled").trim();
            try{
                shell("settings put secure enabled_accessibility_services "+service);
                shell("settings put secure accessibility_enabled 1");
                SystemClock.sleep(2000);
                prefs.edit().putInt(key,1<<17).commit();
                SystemClock.sleep(600);
                swipeHandle(0,-105);
                awaitRadio("notification shade opened by system action",()->{
                    try{return shell("dumpsys window windows | grep mCurrentFocus").contains("NotificationShade");}
                    catch(Exception failure){return false;}
                },12000);
                shell("input keyevent KEYCODE_BACK");
                status("PASS: optional authorized accessibility action opens real notification shade");
            }finally{
                if("null".equals(before)||before.isEmpty())shell("settings delete secure enabled_accessibility_services");
                else shell("settings put secure enabled_accessibility_services "+before);
                if("null".equals(enabledBefore)||enabledBefore.isEmpty())shell("settings delete secure accessibility_enabled");
                else shell("settings put secure accessibility_enabled "+enabledBefore);
            }
            shell("input keyevent KEYCODE_HOME");
            status("PASS: native display controls and media actions use Android APIs without root or Shizuku");
        }finally{
            audio.adjustStreamVolume(stream,oldMute?android.media.AudioManager.ADJUST_MUTE:android.media.AudioManager.ADJUST_UNMUTE,0);
            if(!oldMute)audio.setStreamVolume(stream,oldVolume,0);
            prefs.edit().putInt(key,1).commit();
            shell("am force-stop "+FIXTURE);
        }
    }

    private long[] latestCalcTimes(int slot)throws Exception{
        try(android.database.sqlite.SQLiteDatabase db=getTargetContext().openOrCreateDatabase("calculator_history.db",0,null);
            android.database.Cursor c=db.rawQuery("SELECT _id,created,updated FROM calculations WHERE slot=? ORDER BY updated DESC,_id DESC LIMIT 1",new String[]{""+slot})){
            require(c.moveToFirst(),"No calculation history in calculator "+(slot+1));
            return new long[]{c.getLong(0),c.getLong(1),c.getLong(2)};
        }
    }
    private int calcHistoryCount(int slot){
        try(android.database.sqlite.SQLiteDatabase db=getTargetContext().openOrCreateDatabase("calculator_history.db",0,null);
            android.database.Cursor c=db.rawQuery("SELECT count(*) FROM calculations WHERE slot=?",new String[]{""+slot})){
            return c.moveToFirst()?c.getInt(0):0;
        }
    }
    private void calculatorSwipe(Activity calc,String direction)throws Exception{
        java.lang.reflect.Field f=calc.getClass().getDeclaredField("screen");f.setAccessible(true);
        final android.graphics.Rect bounds=new android.graphics.Rect();
        runOnMainSync(()->{
            try{View view=(View)f.get(calc);int[] p=new int[2];view.getLocationOnScreen(p);
                bounds.set(p[0],p[1],p[0]+view.getWidth(),p[1]+view.getHeight());}
            catch(Exception ex){throw new AssertionError(ex);}
        });
        require(bounds.width()>80&&bounds.height()>20,"Calculator display missing "+bounds);
        int cx=bounds.centerX(),cy=bounds.centerY();
        int span=Math.round(100*calc.getResources().getDisplayMetrics().density);
        if(direction.equals("down"))shell("input swipe "+cx+" "+cy+" "+cx+" "+(cy+span)+" 400");
        else if(direction.equals("right"))shell("input swipe "+(bounds.left+bounds.width()/8)+" "+cy+" "+(bounds.right-bounds.width()/8)+" "+cy+" 380");
        else shell("input swipe "+(bounds.right-bounds.width()/8)+" "+cy+" "+(bounds.left+bounds.width()/8)+" "+cy+" 380");
    }
    private void tapFirstHistoryRow(Activity activity)throws Exception{
        java.lang.reflect.Field f=activity.getClass().getDeclaredField("historyList");f.setAccessible(true);
        final int[] xy=new int[2];
        awaitRadio("First history row drawn",()->{
            AtomicBoolean ready=new AtomicBoolean();
            runOnMainSync(()->{
                try{
                    android.widget.ListView list=(android.widget.ListView)f.get(activity);
                    if(!list.isShown()||list.getChildCount()==0)return;
                    View row=list.getChildAt(0);
                    if(row.getHeight()==0)return;
                    String stamp=((TextView)((ViewGroup)row).getChildAt(0)).getText().toString();
                    require(stamp.matches("(?s).*\\d{2}:\\d{2}:\\d{2}.*"),"Detailed history timestamp missing: "+stamp);
                    row.getLocationOnScreen(xy);xy[0]+=row.getWidth()/2;xy[1]+=Math.min(row.getHeight()/2,Math.round(40*activity.getResources().getDisplayMetrics().density));ready.set(true);
                }catch(Exception e){throw new AssertionError(e);}
            });return ready.get();
        },10000);
        shell("input tap "+xy[0]+" "+xy[1]);
    }

    // The header switch also displays "1" or "2"; numeric text alone can tap
    // that button instead of the keypad, or mistake a key for the displayed answer.
    private boolean tapCalcControl(String description){
        long end=SystemClock.elapsedRealtime()+10000;
        while(SystemClock.elapsedRealtime()<end){
            AccessibilityNodeInfo target=description(ui.getRootInActiveWindow(),description);
            if(target!=null&&target.isVisibleToUser()&&target.isEnabled()&&target.isClickable()
                    &&target.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                waitForIdleSync();return true;
            }
            SystemClock.sleep(100);
        }
        status("Calculator control not found: "+description+" current "+summarize(ui.getRootInActiveWindow(),0));
        return false;
    }
    private boolean waitCalcDisplay(Activity activity,String expected)throws Exception{
        java.lang.reflect.Field field=activity.getClass().getDeclaredField("display");field.setAccessible(true);
        java.util.concurrent.atomic.AtomicReference<String> actual=new java.util.concurrent.atomic.AtomicReference<>("");
        long until=SystemClock.elapsedRealtime()+4000;
        do{
            runOnMainSync(()->{
                try{actual.set(((TextView)field.get(activity)).getText().toString());}
                catch(Exception failure){throw new AssertionError(failure);}
            });
            if(expected.equals(actual.get()))return true;
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<until);
        status("Calculator display expected "+expected+" actual "+actual.get());
        shell("screencap -p /sdcard/edgeswitch-swipe-failure.png");
        return false;
    }

    private void verifySwipeUpActions() throws Exception {
        final String key="sidebar_handle_swipe_up_actions";
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        prefs.edit().remove(key).putInt("sidebar_handle_open",2).putInt("sidebar_handle_x",950)
                .putInt("sidebar_handle_y",500).commit();
        startPersistentScannerHandle();
        SystemClock.sleep(550);
        swipeHandle(0,-105);
        awaitRadio("unconfigured upward gesture retains the old panel behavior",this::smartPanelVisible,10000);
        leaveSmartPanel();
        configureSwipeUpInSettings("Calculator");
        awaitRadio("settings saved calculator",()->prefs.getInt(key,0)==1,5000);
        android.content.Context calcContext=getTargetContext();
        calcContext.deleteDatabase("calculator_history.db");
        long now=System.currentTimeMillis();
        org.json.JSONArray legacy=new org.json.JSONArray();
        legacy.put(new org.json.JSONObject().put("expression","3+4 =").put("result","7").put("radians",false).put("time",now-90L*86400000L));
        legacy.put(new org.json.JSONObject().put("expression","2+2 =").put("result","4").put("time",now-366L*86400000L));
        calcContext.getSharedPreferences("floating_calculator",0).edit().clear().putString("history",legacy.toString()).commit();
        android.app.Instrumentation.ActivityMonitor calcMonitor=addMonitor(EDGE+".CalculatorActivity",null,false);
        // Settings applies the gesture by rebuilding the handle. Wait for the new
        // attached handle and let any launcher/permission transition settle.
        awaitRadio("configured handle ready",()->!scannerHandle().isEmpty(),15000);
        SystemClock.sleep(1200);
        swipeHandle(0,-105);
        long calculatorDeadline=SystemClock.elapsedRealtime()+5000;
        while(SystemClock.elapsedRealtime()<calculatorDeadline
                &&!containsHandoffText(ui.getRootInActiveWindow(),"Close calculator",0))SystemClock.sleep(150);
        if(!containsHandoffText(ui.getRootInActiveWindow(),"Close calculator",0)){
            require(!smartPanelVisible()&&!runningStripVisible(),"Calculator gesture opened the wrong surface");
            status("Retrying the actual swipe after launcher transition");
            swipeHandle(0,-105);
        }
        awaitHandoffText("Close calculator");
        Activity calc=waitForMonitorWithTimeout(calcMonitor,8000);
        require(calc!=null,"Swipe up did not launch calculator activity");
        AtomicBoolean floating=new AtomicBoolean(false);
        runOnMainSync(()->{
            View decor=calc.getWindow().getDecorView();
            android.graphics.Rect screen=calc.getWindowManager().getMaximumWindowMetrics().getBounds();
            floating.set(decor.getWidth()>0&&decor.getWidth()<screen.width()&&decor.getHeight()>0&&decor.getHeight()<screen.height());
        });
        require(floating.get(),"Calculator is not smaller than the display");
        require(!smartPanelVisible()&&!runningStripVisible(),"Direct swipe opened more than the calculator");
        require(waitExact("Calculator 1"),"Primary calculator did not open first");
        shell("screencap -p /sdcard/edgeswitch-calculator-simple.png");
        require(lookup(ui.getRootInActiveWindow(),EDGE,"sin",false)==null,"Scientific keys visible by default");
        require(calcHistoryCount(0)==1&&calcHistoryCount(1)==0,"Legacy migration or one-year pruning was wrong");
        require(tapCalcControl("7")&&tapCalcControl("Plus")&&tapCalcControl("5")&&tapCalcControl("Equals"),"Calculator keys did not accept 7 + 5");
        require(waitCalcDisplay(calc,"12"),"Calculator did not show 12");
        long[] original=latestCalcTimes(0);
        calculatorSwipe(calc,"down");
        awaitHandoffText("Hide calculation history");
        SystemClock.sleep(350);shell("screencap -p /sdcard/edgeswitch-calculator-history.png");
        tapFirstHistoryRow(calc);
        require(waitCalcDisplay(calc,"7+5"),"History did not restore complete editable expression");
        require(tapCalcControl("Plus")&&tapCalcControl("3")&&tapCalcControl("Equals"),"Could not continue restored expression");
        require(waitCalcDisplay(calc,"15"),"Resumed calculation was not 15");
        long[] updated=latestCalcTimes(0);
        require(calcHistoryCount(0)==2&&original[0]==updated[0]&&original[1]==updated[1]&&updated[2]>original[2],"Resumed entry was duplicated or lost its original date");
        calculatorSwipe(calc,"right");
        awaitHandoffText("Calculator 2");
        require(waitCalcDisplay(calc,"0"),"Second calculator did not open independently");
        require(tapCalcControl("9")&&waitCalcDisplay(calc,"9"),"Second keypad 9 failed");
        require(tapCalcControl("Plus")&&waitCalcDisplay(calc,"9+"),"Second keypad plus failed");
        require(tapCalcControl("1")&&waitCalcDisplay(calc,"9+1"),"Second keypad 1 failed");
        require(waitExact("Calculator 2"),"Second keypad incorrectly switched workspaces");
        require(tapCalcControl("Equals")&&waitCalcDisplay(calc,"10"),"Second calculation failed");
        shell("screencap -p /sdcard/edgeswitch-calculator-second.png");
        calculatorSwipe(calc,"down");awaitHandoffText("Hide calculation history");
        require(calcHistoryCount(1)==1&&calcHistoryCount(0)==2,"Histories mixed across calculators");
        require(tapCalcControl("Hide calculation history"),"Could not dismiss second history");
        calculatorSwipe(calc,"left");awaitHandoffText("Calculator 1");
        require(waitCalcDisplay(calc,"15"),"Switching workspace lost the primary result");
        require(tapCalcControl("Minimize calculator"),"Could not minimize calculator");
        awaitRadio("calculator minimized",()->!containsHandoffText(ui.getRootInActiveWindow(),"Close calculator",0),8000);
        SystemClock.sleep(550);
        android.app.Instrumentation.ActivityMonitor reopenMonitor=addMonitor(EDGE+".CalculatorActivity",null,false);
        swipeHandle(0,-105);
        awaitHandoffText("Close calculator");
        Activity reopened=waitForMonitorWithTimeout(reopenMonitor,8000);
        require(reopened!=null&&waitCalcDisplay(reopened,"15"),"Minimize lost the primary result");
        require(lookup(ui.getRootInActiveWindow(),EDGE,"sin",false)==null,"Scientific view not simple after reopening");
        require(tapCalcControl("Clear all")&&tapCalcControl("1")&&tapCalcControl("Divide")&&tapCalcControl("3")&&tapCalcControl("Equals"),"Fraction input did not work");
        require(tapCalcControl("Fraction or decimal"),"Fraction mode button missing");
        require(waitCalcDisplay(reopened,"1÷3"),"Exact fraction was not displayed");
        require(tapCalcControl("Scientific calculator"),"Scientific mode key missing");
        awaitHandoffText("sin");
        shell("screencap -p /sdcard/edgeswitch-calculator-scientific.png");
        require(tapCalcControl("Clear all")&&tapCalcControl("sin")&&tapCalcControl("9")&&tapCalcControl("0")&&tapCalcControl("Close parenthesis")&&tapCalcControl("Equals"),"Scientific input failed");
        require(waitCalcDisplay(reopened,"1"),"sin(90°) was not 1");
        require(tapCalcControl("Basic calculator"),"Simple mode toggle missing");
        require(waitCalcDisplay(reopened,"1"),"Mode switch lost calculation");
        require(lookup(ui.getRootInActiveWindow(),EDGE,"sin",false)==null,"Scientific keypad visible in basic mode");
        shell("input keyevent KEYCODE_BACK");
        awaitRadio("Back minimized calculator",()->!containsHandoffText(ui.getRootInActiveWindow(),"Close calculator",0),8000);
        SystemClock.sleep(550);
        android.app.Instrumentation.ActivityMonitor historyMonitor=addMonitor(EDGE+".CalculatorActivity",null,false);
        swipeHandle(0,-105);
        awaitHandoffText("Close calculator");
        Activity restored=waitForMonitorWithTimeout(historyMonitor,8000);
        require(restored!=null&&waitCalcDisplay(restored,"1"),"Back dismissal lost calculator result");
        // Exercise over 200 completed calculations through the exact production handler.
        int oldCount=calcHistoryCount(0);
        java.lang.reflect.Method calcKey=restored.getClass().getDeclaredMethod("press",String.class);
        calcKey.setAccessible(true);
        runOnMainSync(()->{
            try{
                for(int i=0;i<205;i++){
                    calcKey.invoke(restored,"AC");
                    for(char ch:Integer.toString(i).toCharArray())calcKey.invoke(restored,String.valueOf(ch));
                    calcKey.invoke(restored,"=");
                }
            }catch(Exception failure){throw new AssertionError(failure);}
        });
        android.content.SharedPreferences calculations=calcContext.getSharedPreferences("floating_calculator",0);
        require(calcHistoryCount(0)==oldCount+205&&calcHistoryCount(1)==1,"Year history truncated at old 200 limit or mixed slots");
        require(tapCalcControl("Close calculator"),"Could not close the calculator");
        awaitRadio("explicit close clears session",()->!calculations.contains("expression"),8000);
        require(calcHistoryCount(0)==oldCount+205&&calcHistoryCount(1)==1,"Explicit close erased history");
        status("PASS: simple default, actual pull-down history, editable timestamped history, separate swipe calculators, scientific expansion, exact fraction, year retention and minimize/close verified.");

        configureSwipeUpInSettings("QR and barcode scanner","Wi-Fi settings");
        awaitRadio("settings saved three actions",()->prefs.getInt(key,0)==(1|2|8),5000);
        swipeHandle(0,-105);
        awaitHandoffText("Swipe up actions");
        require(waitExact("QR and barcode scanner")&&waitExact("Wi-Fi settings"),
                "Menu did not list the selected EdgeSwitch and Android actions");
        require(!containsHandoffText(ui.getRootInActiveWindow(),"Bluetooth settings",0),
                "Menu listed an unselected action");
        android.app.Instrumentation.ActivityMonitor menuMonitor=addMonitor(EDGE+".CalculatorActivity",null,false);
        require(tapText("Calculator"),"Menu did not open the selected calculator");
        awaitHandoffText("Close calculator");
        Activity menuCalc=waitForMonitorWithTimeout(menuMonitor,8000);
        require(menuCalc!=null&&waitCalcDisplay(menuCalc,"0"),"Explicit close did not reset current calculation");
        require(tapText("Calculation history"),"History missing after reopening");
        awaitHandoffText("204 = 204");
        require(tapText("Hide calculation history"),"Could not return from history");
        require(waitCalcDisplay(menuCalc,"0"),"Closing history changed active expression");
        require(tapText("Close calculator"),"Could not close the calculator from the menu");
        SystemClock.sleep(550);
        swipeHandle(-105,5);
        awaitRadio("inward swipe still opens the panel with swipe up on",this::smartPanelVisible,10000);
        leaveSmartPanel();
        prefs.edit().putInt(key,1).commit();
        status("PASS: swipe up is opt-in, opens Calculator directly or from a selected-actions menu, and preserves inward swipe.");
    }

    private void verifyHandleSwipe() throws Exception{
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("pm enable --user 0 "+FIXTURE);
        prefs.edit().putBoolean("live_recents_enabled",true).putBoolean("live_recents_shizuku",true)
                .putBoolean("sidebar_handle_running_on_swipe_down",false).putBoolean("sidebar_handle_lock",false)
                .putInt("sidebar_handle_open",2).putInt("sidebar_handle_x",950)
                .putInt("sidebar_handle_y",500).commit();
        startPersistentScannerHandle();
        SystemClock.sleep(400);
        swipeHandle(0,100);
        awaitRadio("the previous swipe still opens the normal panel when the feature is off",this::smartPanelVisible,10000);
        leaveSmartPanel();
        SharedPreferences.Editor downConfig=prefs.edit().putBoolean("sidebar_handle_running_on_swipe_down",true);
        if(swipeUpTest)downConfig.putInt("sidebar_handle_swipe_up_actions",1);
        downConfig.commit();
        shell("am start -W -n "+FIXTURE+"/.FixtureActivity");
        awaitHandoffText("Edge Test App opened");
        shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(600);
        android.graphics.Rect handle=scannerHandle();
        swipeHandle(0,100);
        awaitRadio("a down-swipe opens the running icon strip",this::runningStripVisible,16000);
        require(!smartPanelVisible(),"The down-swipe also opened the full panel");
        runOnMainSync(()->{
            View strip=runningIconStrip();
            require(strip instanceof android.widget.ScrollView,"Expected a single scrollable strip");
            int[] position=new int[2];strip.getLocationOnScreen(position);
            require(position[0]+strip.getWidth()<=handle.left,"Right handle should have icons on its left side");
            ViewGroup icons=(ViewGroup)((ViewGroup)strip).getChildAt(0);
            require(((android.widget.LinearLayout)icons).getOrientation()==1,"Icons were not vertical");
            int last=-1,fixture=-1;
            for(int i=0;i<icons.getChildCount();i++){
                View item=icons.getChildAt(i);
                require(item instanceof android.widget.ImageButton,"A non-icon control appeared");
                require(((android.widget.ImageButton)item).getDrawable()!=null,"An icon was missing");
                require(item.getTop()>last,"Icons overlap or aren't stacked");
                last=item.getTop();
                if("Open Edge Test App".contentEquals(String.valueOf(item.getContentDescription())))fixture=i;
            }
            require(fixture>=0,"Actually running background fixture wasn't listed");
            View icon=icons.getChildAt(fixture);
            strip.scrollTo(0,icon.getTop());
        });
        tapCurrentAccessibleControl("Open Edge Test App");
        awaitHandoffText("Edge Test App opened");
        awaitRadio("selecting an icon dismisses the strip",()->!runningStripVisible(),5000);
        // The same fixture is now foreground, not a green-dot background app.
        swipeHandle(0,100);
        SystemClock.sleep(1900);
        runOnMainSync(()->{
            View strip=runningIconStrip();
            if(strip==null)return;
            ViewGroup icons=(ViewGroup)((ViewGroup)strip).getChildAt(0);
            for(int i=0;i<icons.getChildCount();i++)
                require(!"Open Edge Test App".contentEquals(String.valueOf(icons.getChildAt(i).getContentDescription())),
                        "Foreground fixture was listed as background");
        });
        shell("input keyevent KEYCODE_BACK");
        awaitRadio("Back closes the icon strip without opening the main panel",()->!runningStripVisible(),6000);
        shell("input keyevent KEYCODE_HOME");
        // Wait for Android's HOME transition to finish; a swipe during that
        // transition can be consumed by the system before reaching the handle.
        SystemClock.sleep(650);
        require(!scannerHandle().isEmpty(),"Handle disappeared after HOME");
        swipeHandle(-105,5);
        try{
            awaitRadio("inward swipe still opens the normal panel with the option on",this::smartPanelVisible,10000);
        }catch(AssertionError failure){
            try{shell("screencap -p /sdcard/edgeswitch-swipe-failure.png");}catch(Exception ignored){}
            throw failure;
        }
        require(!runningStripVisible(),"An inward swipe also opened the icon strip");
        leaveSmartPanel();
        prefs.edit().putBoolean("live_recents_enabled",false).commit();
        SystemClock.sleep(350);
        swipeHandle(0,100);
        SystemClock.sleep(600);
        require(!runningStripVisible()&&!smartPanelVisible(),"Disabled Live Recents opened a surface");
        status("PASS: opted-in down swipe opened only vertical background app icons, an icon launched its app, and the inward swipe still opened the panel.");
    }

    private android.graphics.Rect scannerHandle() {
        android.graphics.Rect result=new android.graphics.Rect();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                View handle=scannerHandleView(root);
                if(handle!=null&&handle.isShown()){
                    int[] xy=new int[2];handle.getLocationOnScreen(xy);
                    result.set(xy[0],xy[1],xy[0]+handle.getWidth(),xy[1]+handle.getHeight());
                    if(!result.isEmpty())return;
                }
            }
        });
        return result;
    }

    private View attachedScannerHandle(){
        java.util.concurrent.atomic.AtomicReference<View> result=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                View candidate=scannerHandleView(root);
                if(candidate!=null&&candidate.isAttachedToWindow()&&candidate.isShown()){
                    result.set(candidate);return;
                }
            }
        });
        return result.get();
    }

    private View scannerHandleView(View view){
        CharSequence name=view.getContentDescription();
        if(name!=null&&name.toString().contains("Hold and release to scan."))return view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                View found=scannerHandleView(group.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
    }

    private void scannerTouch(long down,int action,float x,float y){
        android.view.MotionEvent event=android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);
        event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        try{require(ui.injectInputEvent(event,true),"Could not inject handle gesture");}
        finally{event.recycle();}
    }

    private void startPersistentScannerHandle() throws Exception {
        if(!scannerHandle().isEmpty())return;
        android.content.Context c=getTargetContext();
        c.getSharedPreferences("edge_first_setup",0).edit().putBoolean("seen",true).commit();
        // The preceding swipe-actions scenario may leave its modal over
        // MainActivity. Enter the real Settings page with a fresh task and
        // wait for its status instead of probing a stale dialog after 650 ms.
        shell("am start -W -f 0x10008000 -n "+EDGE+"/.MainActivity");
        awaitRadio("actual sidebar status or first-run setup",()->{
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            if(containsHandoffText(root,"Sidebar is on",0)||containsHandoffText(root,"Sidebar is off",0)
                    ||containsHandoffText(root,"Continue to EdgeSwitch",0))return true;
            for(String onboarding:new String[]{"Continue without sidebar","Skip setup for now","Done","Skip all tutorials"}){
                if(lookup(root,EDGE,onboarding,false)!=null){
                    try{tapText(onboarding);}catch(Exception ignored){}
                    break;
                }
            }
            return false;
        },45000);
        if(containsHandoffText(ui.getRootInActiveWindow(),"Continue to EdgeSwitch",0)){
            require(tapText("Continue to EdgeSwitch"),"Could not dismiss device setup in the test");
            shell("am start -W -f 0x10008000 -n "+EDGE+"/.MainActivity");
        }
        awaitRadio("actual sidebar ON or Start control",()->{
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            return containsHandoffText(root,"Sidebar is on",0)||lookup(root,EDGE,"Start EdgeSwitch",false)!=null;
        },20000);
        if(!containsHandoffText(ui.getRootInActiveWindow(),"Sidebar is on",0))
            require(tapText("Start EdgeSwitch"),"Could not start the persistent sidebar");
        awaitHandoffText("Sidebar is on");
        shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(650);
        awaitRadio("persistent handle present on launcher",()->!scannerHandle().isEmpty(),15000);
    }

    private void verifyBarcodeScanner() throws Exception{
        android.content.Context c=getTargetContext();
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("pm grant "+EDGE+" android.permission.CAMERA");
        prefs.edit().putBoolean("sidebar_handle_lock",false)
                .putBoolean("sidebar_handle_running_on_swipe_down",true)
                .putInt("sidebar_handle_open",1).putInt("sidebar_handle_x",950)
                .putInt("sidebar_handle_y",500).commit();
        startPersistentScannerHandle();
        // Start from the launcher, not the rules dialog left by the preceding scenario.
        leaveSmartPanel();
        View beforeDrag=attachedScannerHandle();
        require(beforeDrag!=null,"No attached handle for the scanner scenario");
        android.graphics.Rect handle=scannerHandle();
        int x=handle.centerX(),y=handle.centerY();
        long down=SystemClock.uptimeMillis();
        scannerTouch(down,android.view.MotionEvent.ACTION_DOWN,x,y);
        SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout()+250);
        require(!containsHandoffText(ui.getRootInActiveWindow(),"QR and barcode scanner",0),
                "Scanner opened before release");
        scannerTouch(down,android.view.MotionEvent.ACTION_MOVE,x-80,y-100);
        scannerTouch(down,android.view.MotionEvent.ACTION_UP,x-80,y-100);
        awaitRadio("hold and drag still repositions the handle",
                ()->{
                    View replacement=attachedScannerHandle();
                    android.graphics.Rect bounds=scannerHandle();
                    return replacement!=null&&replacement!=beforeDrag&&!bounds.isEmpty()&&Math.abs(bounds.centerY()-y)>25;
                },6000);
        // WindowInspector can see the replacement before InputDispatcher has its surface.
        SystemClock.sleep(500);
        require(!containsHandoffText(ui.getRootInActiveWindow(),"QR and barcode scanner",0),
                "Moving the handle opened the scanner");
        handle=scannerHandle();
        shell("input tap "+handle.centerX()+" "+handle.centerY());
        awaitRadio("normal handle tap still opens panel",this::smartPanelVisible,10000);
        leaveSmartPanel();
        // Wait for the Home transition and overlay input region to settle after closing.
        SystemClock.sleep(1600);
        handle=scannerHandle();
        require(!handle.isEmpty(),"Handle disappeared after normal panel dismissal");
        int touchSlop=android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        int holdSlop=Math.round(16*c.getResources().getDisplayMetrics().density);
        require(touchSlop<holdSlop,"Device can't exercise the widened hold threshold");
        int jitter=(touchSlop+holdSlop+1)/2;
        down=SystemClock.uptimeMillis();
        scannerTouch(down,android.view.MotionEvent.ACTION_DOWN,handle.centerX(),handle.centerY());
        SystemClock.sleep(60); // Allow the injected DOWN to be delivered before jitter.
        scannerTouch(down,android.view.MotionEvent.ACTION_MOVE,handle.centerX(),handle.centerY()+jitter);
        SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout()+220);
        require(!containsHandoffText(ui.getRootInActiveWindow(),"QR and barcode scanner",0),
                "Scanner opened before release");
        scannerTouch(down,android.view.MotionEvent.ACTION_MOVE,handle.centerX(),handle.centerY()+jitter);
        scannerTouch(down,android.view.MotionEvent.ACTION_UP,handle.centerX(),handle.centerY()+jitter);
        awaitHandoffText("QR and barcode scanner");
        awaitHandoffText("Point the camera at a code.");
        require(!runningStripVisible(),"Long press was mistaken for the downward running-app gesture");
        status("PASS: scanner hold opened with small downward finger movement and swipe-down enabled.");

        String exact="https://"+HOST+"/product/scan?q=exact&from=qr#details";
        android.net.Uri image=scannerFixtureImage(c,exact);
        android.content.IntentFilter picker=new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.addDataType("image/*");
        Instrumentation.ActivityMonitor monitor=addMonitor(picker,
                new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(image)),true);
        SharedPreferences journal=c.getSharedPreferences("barcode_scan_history",0);
        journal.edit().clear().commit();
        ComponentName web=new ComponentName(EDGE,EDGE+".WebLinkReceiver");
        PackageManager pm=c.getPackageManager();
        int prior=pm.getComponentEnabledSetting(web);
        try{
            pm.setComponentEnabledSetting(web,PackageManager.COMPONENT_ENABLED_STATE_DISABLED,PackageManager.DONT_KILL_APP);
            require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Scanner route target was not frozen");
            require(tapText("Choose image"),"Could not select the scanner image action");
            awaitHandoffText("Scan result");
            require(monitor.getHits()==1,"Scanner did not use Android's document picker contract");
            awaitHandoffText(exact);
            require(!journal.contains("scans"),"History stored a payload while off");
            require(tapText("Scan history"),"History action missing");
            awaitHandoffText("No saved scans.");
            require(tapText("Save future scans on this device"),"History opt-in switch missing");
            awaitRadio("history setting saved",()->journal.getBoolean("enabled",false),4000);
            require(tapText("Back to scanner")&&tapText("Choose image"),"Could not rescan with history on");
            awaitHandoffText(exact);
            require(monitor.getHits()==2,"Second scan did not use the chosen image");
            awaitRadio("retrieved full result stored locally",()->journal.getString("scans","").contains("q=exact&from=qr"),4000);
            require(tapText("Scan history"),"Saved history unavailable");
            require(tapText("Save future scans on this device"),"Could not turn history off");
            awaitRadio("history turned off",()->!journal.getBoolean("enabled",true),4000);
            org.json.JSONArray saved=new org.json.JSONArray(journal.getString("scans","[]"));
            require(saved.length()==1,"History-off deleted the existing result");
            java.util.Date savedAt=new java.util.Date(saved.getJSONObject(0).getLong("at"));
            String when=android.text.format.DateFormat.getMediumDateFormat(c).format(savedAt)+" "
                    +android.text.format.DateFormat.getTimeFormat(c).format(savedAt);
            require(tapText("QR CODE · "+HOST+" · "+when),"Could not reopen the saved result");
            awaitHandoffText(exact);
            require(shell("pm list packages -d").contains("package:"+BROWSER),"Scanning or opening history alone woke the app");
            require(tapText("Scan history")&&tapText("Clear scan history"),"Could not request history clear");
            require(tapDialogButton(android.R.id.button1,"Clear"),"Could not confirm history clear");
            awaitHandoffText("No saved scans.");
            require(!journal.contains("scans"),"Clear did not delete history");
            require(tapText("Back to scanner")&&tapText("Choose image"),"Could not retrieve image after clearing");
            awaitHandoffText(exact);
            require(!journal.contains("scans"),"History no longer honored opt-out");
            require(tapText("Open with EdgeSwitch"),"Explicit open action missing");
            awaitHandoffText("Open "+HOST);
            require(tapText("Fixture Store · Frozen"),"Frozen match missing with external routing disabled");
            assertWebOpened(exact);
            require(pm.getComponentEnabledSetting(web)==PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    "Scanner silently enabled external link handling");
            removeMonitor(monitor);
            verifyScannerAuto(c,picker);

        }finally{
            pm.setComponentEnabledSetting(web,prior,PackageManager.DONT_KILL_APP);
            journal.edit().clear().commit();
            removeMonitor(monitor);
            c.getContentResolver().delete(image,null,null);
        }
        status("PASS: stationary handle hold opened the live scanner, drag and tap still worked, and imported QR opened the exact link in a frozen app without enabling external routing. Opt-in history saved and reopened a result, and clear removed it.");
    }

    private void verifyScannerAuto(android.content.Context c,android.content.IntentFilter picker) throws Exception{
        SharedPreferences route=c.getSharedPreferences("incoming_route_choices",0);
        java.util.Map<String,?> originalRoutes=route.getAll();
        java.util.Map<String,?> originalPrefs=prefs.getAll();
        String key="website:https://"+HOST;
        String exact="https://"+HOST+"/product/automatic?q=selected#keep";
        try{
            route.edit().putString(key,BROWSER+"/.AutoRouteTest").commit();
            shell("pm disable-user --user 0 "+BROWSER);
            Activity scanner=startScannerForAuto();
            require(tapText("Auto-open QR links and search barcodes"),"Scanner auto toggle is missing");
            require(prefs.getBoolean("barcode_auto_open_search",false),"Scanner auto toggle didn't save");
            scanFixture(c,picker,exact,"QR_CODE",()->assertWebOpened(exact));
            runOnMainSync(scanner::finish);

            route.edit().remove(key).remove("browser-fallback").commit();
            java.lang.reflect.Method setter=c.getClassLoader().loadClass(EDGE+".WebSearch")
                    .getDeclaredMethod("setBrowserDefault",android.content.Context.class,String.class);
            setter.setAccessible(true);
            setter.invoke(null,c,BROWSER);
            setter.invoke(null,c,"za.co.edgeswitch.nonexistent");
            require(BROWSER.equals(prefs.getString("scanner_previous_default_browser",null)),
                    "Former browser was lost when a new default was selected");
            String fallback="https://scanner-fallback.example/verify?q=unchanged#keep";
            shell("pm disable-user --user 0 "+BROWSER);
            scanner=startScannerForAuto();
            scanFixture(c,picker,fallback,"QR_CODE",()->assertWebOpened(fallback));
            runOnMainSync(scanner::finish);

            shell("pm disable-user --user 0 "+BROWSER);
            prefs.edit().putBoolean("web_search_account_session",true).putString("web_search_engine","bing").commit();
            scanner=startScannerForAuto();
            String barcode="6009612470649";
            scanFixture(c,picker,barcode,"EAN_13",()->assertWebOpened("https://www.bing.com/search?q="+barcode));
            runOnMainSync(scanner::finish);

            shell("pm disable-user --user 0 "+BROWSER);
            scanner=startScannerForAuto();
            scanFixture(c,picker,"WIFI:T:WPA;S:fixture;P:localonly;;","QR_CODE",()->{
                awaitHandoffText("Scan result");
                require(shell("pm list packages -d").contains("package:"+BROWSER),"Non-web QR thawed the browser");
            });
            require(tapText("Auto-open QR links and search barcodes"),"Scanner result switch could not be disabled");
            require(!prefs.getBoolean("barcode_auto_open_search",true),"Scanner result switch didn't persist off");
            runOnMainSync(scanner::finish);
        }finally{
            for(String p:new String[]{"barcode_auto_open_search","web_search_browser_default",
                    "scanner_last_default_browser","scanner_previous_default_browser","web_search_engine"}){
                Object before=originalPrefs.get(p);
                if(before instanceof String)prefs.edit().putString(p,(String)before).commit();
                else if(before instanceof Boolean)prefs.edit().putBoolean(p,(Boolean)before).commit();
                else prefs.edit().remove(p).commit();
            }
            Object sessions=originalPrefs.get("web_search_account_session");
            if(sessions instanceof Boolean)prefs.edit().putBoolean("web_search_account_session",(Boolean)sessions).commit();
            else prefs.edit().remove("web_search_account_session").commit();
            for(String keyToRestore:new String[]{key,"browser-fallback"}){
                Object before=originalRoutes.get(keyToRestore);
                route.edit().putString(keyToRestore,before instanceof String?(String)before:null).commit();
            }
        }
        status("PASS: scanner auto-open thawed the exact site default and last available browser; barcode used the selected engine, and non-web QR stayed local.");
    }

    private Activity startScannerForAuto() throws Exception{
        Activity a=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".BarcodeScannerActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        awaitHandoffText("QR and barcode scanner");
        return a;
    }

    private interface Scenario {void run() throws Exception;}

    private void scanFixture(android.content.Context c,android.content.IntentFilter picker,String payload,String format,
                             Scenario scenario) throws Exception{
        android.net.Uri image=scannerFixtureImage(c,payload,format);
        Instrumentation.ActivityMonitor monitor=addMonitor(picker,
                new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(image)),true);
        try{
            require(tapText("Choose image"),"Could not select fixture code");
            scenario.run();
            require(monitor.getHits()==1,"Scanner used the image input more than once");
        }finally{
            removeMonitor(monitor);
            c.getContentResolver().delete(image,null,null);
        }
    }

    private android.net.Uri scannerFixtureImage(android.content.Context c,String payload) throws Exception{
        return scannerFixtureImage(c,payload,"QR_CODE");
    }

    private android.net.Uri scannerFixtureImage(android.content.Context c,String payload,String type) throws Exception{
        ClassLoader code=c.getClassLoader();
        Class<?> format=code.loadClass("com.google.zxing.BarcodeFormat");
        Object qr=format.getField(type).get(null);
        Class<?> writer=code.loadClass("com.google.zxing.MultiFormatWriter");
        Object matrix=writer.getMethod("encode",String.class,format,int.class,int.class)
                .invoke(writer.getConstructor().newInstance(),payload,qr,256,256);
        java.lang.reflect.Method get=matrix.getClass().getMethod("get",int.class,int.class);
        int[] pixels=new int[256*256];
        for(int y=0;y<256;y++)for(int x=0;x<256;x++)
            pixels[y*256+x]=(Boolean)get.invoke(matrix,x,y)?0xff000000:0xffffffff;
        android.graphics.Bitmap png=android.graphics.Bitmap.createBitmap(pixels,256,256,
                android.graphics.Bitmap.Config.ARGB_8888);
        android.content.ContentValues row=new android.content.ContentValues();
        row.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,"edgeswitch-scanner-ci-"+SystemClock.uptimeMillis()+".png");
        row.put(android.provider.MediaStore.MediaColumns.MIME_TYPE,"image/png");
        android.net.Uri image=c.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,row);
        require(image!=null,"Could not create disposable QR drawing");
        try(java.io.OutputStream out=c.getContentResolver().openOutputStream(image)){
            require(out!=null&&png.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out),"Could not save QR drawing");
        }finally{png.recycle();}
        return image;
    }

    private void verifyRuleConflicts() throws Exception{
        if(smartFeaturesTest)SystemClock.sleep(900);
        android.content.Context c=getTargetContext();
        SharedPreferences auto=c.getSharedPreferences("auto_freeze",0);
        SharedPreferences helpers=c.getSharedPreferences("launch_enable_rules",0);
        SharedPreferences bt=c.getSharedPreferences("bluetooth_enable_rules",0);
        String address="device:02:11:22:33:44:55", before="2|"+BROWSER+"|"+FIXTURE;
        shell("pm disable-user --user 0 "+BROWSER);
        auto.edit().putInt("delay",5).putStringSet("apps",java.util.Set.of(FIXTURE,BROWSER)).commit();
        helpers.edit().putString(FIXTURE,BROWSER).commit();
        bt.edit().putString(address,before).commit();
        Activity screen=rulesPage();
        try{
            String editApp="Edit rule: Edge Test App · "+FIXTURE;
            require(checkRuleView(screen,editApp,true),"Could not edit an existing helper rule");
            require(tapText("Every detected game"),"Could not change the drafted rule");
            require(tapDialogButton(android.R.id.button1,"Save rule"),"Could not request helper rule save");
            awaitHandoffText("Possible rule conflict");
            awaitHandoffText("Enable before opening the app");
            awaitHandoffText("Fixture Text Reader ("+BROWSER+")");
            require(BROWSER.equals(helpers.getString(FIXTURE,"")),"Warning wrote the changed helper rule");
            require(tapDialogButton(android.R.id.button2,"Back to edit"),"Cannot return to draft");
            require(tapDialogButton(android.R.id.button1,"Save rule"),"Cannot save preserved draft");
            require(tapDialogButton(android.R.id.button1,"Save anyway"),"Cannot confirm helper overlap");
            awaitRadio("helper rule saved only after override",()->("@games\n"+BROWSER).equals(helpers.getString(FIXTURE,"")),9000);
            require(shell("pm list packages -d").contains("package:"+BROWSER),"Helper check or save thawed a package");

            // The seeded paired-device slot models an already saved Bluetooth rule.
            // Click the actual editor button even if it's below the viewport.
            AtomicBoolean editClicked=new AtomicBoolean();
            runOnMainSync(()->{
                TextView action=ruleView(screen.getWindow().getDecorView(),"Edit Bluetooth rule: Saved Bluetooth device",false);
                if(action!=null&&action.isShown()&&action.isEnabled())editClicked.set(action.performClick());
            });
            require(editClicked.get(),"Existing Bluetooth rule editor missing");
            require(tapDialogButton(android.R.id.button1,"Save rule"),"Could not request Bluetooth rule save");
            awaitHandoffText("Enable on Bluetooth connection");
            awaitHandoffText("Enable on Bluetooth disconnection");
            require(before.equals(bt.getString(address,"")),"Bluetooth overlap check wrote rule settings");
            require(tapDialogButton(android.R.id.button2,"Back to edit"),"Could not return to Bluetooth editor");
            awaitRadio("Bluetooth disconnect mode changed",()->{
                AtomicBoolean changedMode=new AtomicBoolean();
                runOnMainSync(()->{
                    for(View window:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                        View mode=window.findViewById(5000);
                        if(mode instanceof android.widget.RadioButton&&mode.isShown()&&mode.isEnabled()){
                            android.widget.RadioButton radio=(android.widget.RadioButton)mode;
                            if(!radio.isChecked())radio.performClick();
                            changedMode.set(radio.isChecked());
                            if(changedMode.get())break;
                        }
                    }
                });
                return changedMode.get();
            },6000);
            require(tapDialogButton(android.R.id.button1,"Save rule"),"Could not request edited Bluetooth save");
            awaitHandoffText("An active Bluetooth rule keeps the EdgeSwitch panel awake");
            require(!containsHandoffText(ui.getRootInActiveWindow(),"Enable on Bluetooth disconnection",0),
                    "Warning included a disabled disconnect action");
            require(before.equals(bt.getString(address,"")),"Warning saved edited Bluetooth rule before override");
            require(tapDialogButton(android.R.id.button1,"Save anyway"),"Cannot confirm Bluetooth overlap");
            awaitRadio("Bluetooth rule override",()->("0|"+BROWSER+"|").equals(bt.getString(address,"")),9000);
            require(shell("pm list packages -d").contains("package:"+BROWSER),"Bluetooth review executed an action");
            status("PASS: helper and Bluetooth conflict warnings were read-only, kept the draft on Back to edit, and Save anyway changed only the rule.");
        }finally{
            runOnMainSync(screen::finish);
            auto.edit().remove("delay").remove("apps").commit();
            helpers.edit().remove(FIXTURE).commit();
            bt.edit().remove(address).commit();
        }
    }

    private boolean openPauseFromList(View root){
        if(root instanceof android.widget.ListView){
            android.widget.ListView list=(android.widget.ListView)root;
            for(int i=0;i<list.getChildCount();i++){
                View row=list.getChildAt(i);
                TextView label=ruleView(row,"Edge Test App",false);
                if(label!=null&&"Edge Test App".contentEquals(label.getText())&&label.isShown()
                        &&list.getOnItemLongClickListener()!=null){
                    int position=list.getFirstVisiblePosition()+i;
                    return list.getOnItemLongClickListener().onItemLongClick(
                            list,row,position,list.getItemIdAtPosition(position));
                }
            }
        }
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++)if(openPauseFromList(group.getChildAt(i)))return true;
        }
        return false;
    }

    private void openFixturePauseMenu() throws Exception {
        openSmartPanel();
        setSearch("Edge Test App");
        awaitRadio("long-press callback for the Edge Test App row",()->{
            AtomicBoolean handled=new AtomicBoolean(false);
            runOnMainSync(()->{
                for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                    if(openPauseFromList(root)){handled.set(true);break;}
                }
            });
            return handled.get();
        },16000);
    }

    private boolean clickEdgeText(String title){
        AtomicBoolean clicked=new AtomicBoolean();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                View button=findText(root,title);
                if(button!=null&&button.isShown()&&button.isEnabled()&&button.performClick()){
                    clicked.set(true);break;
                }
            }
        });
        return clicked.get();
    }

    private void openNotificationPreviewSettings() throws Exception {
        shell("input keyevent KEYCODE_HOME");
        require(shell("timeout 10 am start -W -f 0x10008000 -n "+EDGE+"/.MainActivity").contains("Status: ok"),
                "Could not open EdgeSwitch settings");
        awaitRadio("settings entry for notification previews",()->{
            AtomicBoolean clicked=new AtomicBoolean(false);
            runOnMainSync(()->{
                for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                    View entry=findText(root,"Panel notification previews");
                    if(entry!=null&&entry.isAttachedToWindow()&&entry.performClick()){
                        clicked.set(true);return;
                    }
                }
            });
            return clicked.get();
        },8000);
    }

    private Object countPreviewFixture(android.content.Context context) throws Exception {
        Class<?> listener=context.getClassLoader().loadClass(EDGE+".PanelNotifications");
        java.lang.reflect.Method method=listener.getDeclaredMethod("counts",android.content.Context.class);
        method.setAccessible(true);
        java.util.concurrent.atomic.AtomicReference<Object> result=new java.util.concurrent.atomic.AtomicReference<>();
        runOnMainSync(()->{
            try{result.set(((java.util.Map<?,?>)method.invoke(null,context)).get(FIXTURE));}
            catch(ReflectiveOperationException failed){throw new AssertionError(failed);}
        });
        return result.get();
    }

    private View badgeInTree(View root,String label){
        if(label.contentEquals(String.valueOf(root.getContentDescription())))return root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                View found=badgeInTree(group.getChildAt(i),label);
                if(found!=null)return found;
            }
        }
        return null;
    }

    private String notificationRowsDiagnostic(){
        StringBuilder output=new StringBuilder();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                android.widget.ListView list=panelList(root);
                if(list==null)continue;
                output.append("list count=").append(list.getCount()).append(" visible=").append(list.getChildCount());
                for(int i=0;i<Math.min(4,list.getChildCount());i++){
                    View row=list.getChildAt(i);
                    output.append(" row=").append(row.getClass().getSimpleName());
                    if(!(row instanceof ViewGroup))continue;
                    ViewGroup group=(ViewGroup)row;
                    for(int m=0;m<group.getChildCount();m++){
                        View v=group.getChildAt(m);
                        if(v instanceof TextView)output.append(" [").append(((TextView)v).getText())
                                .append("; ").append(v.getContentDescription()).append("; ").append(v.getVisibility()).append("]");
                    }
                }
            }
        });
        return output.toString();
    }

    private android.graphics.Rect notificationBadgeBounds(String label) {
        android.graphics.Rect bounds=new android.graphics.Rect();
        runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                View v=badgeInTree(root,label);
                if(v==null||!v.isShown()||v.getWidth()==0||v.getHeight()==0)continue;
                int[] location=new int[2];v.getLocationOnScreen(location);
                bounds.set(location[0],location[1],location[0]+v.getWidth(),location[1]+v.getHeight());
                return;
            }
        });
        return bounds;
    }

    private void verifyPanelNotificationPreviews() throws Exception {
        String component=EDGE+"/.PanelNotifications";
        String fixture=FIXTURE+"/.NotificationFixture";
        String badge="Edge Test App: 1 active notification. View notifications.";
        boolean originalMode=prefs.getBoolean("compact_panel",false);
        android.content.Context context=getTargetContext();
        SharedPreferences consent=context.getSharedPreferences("notification_preview_consent",0);
        require(!consent.getBoolean("panel_notification_previews",false),"Previews must default off");
        context.getSharedPreferences("edge_first_setup",0).edit().putBoolean("seen",true).commit();
        status("Notification check: configure emulator fixture.");
        shell("pm enable --user 0 "+FIXTURE);
        shell("pm grant "+FIXTURE+" android.permission.POST_NOTIFICATIONS");
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        try{
            shell("am start -W -n "+FIXTURE+"/.FixtureActivity");
            awaitHandoffText("Edge Test App opened");
            shell("am broadcast --include-stopped-packages -a post -n "+fixture);
            awaitRadio("synthetic notifications present before granting the listener",()->{
                try{return shell("timeout 6 dumpsys notification --noredact").contains("Preview sample title");}
                catch(Exception rejected){return false;}
            },6500);
            status("Notification check: fixture delivered the synthetic notification; open settings.");
            openNotificationPreviewSettings();
            require(tapDialogButton(android.R.id.button3,"Turn on"),"Opt-in setting missing");
            awaitRadio("opt-in saved",()->consent.getBoolean("panel_notification_previews",false),5000);
            // Emulator-only substitute for granting access on Android's settings page.
            status("Notification check: opted in; granting Android permission.");
            shell("timeout 10 cmd notification allow_listener "+component+" 0");
            awaitRadio("Android notification listener access",()->context.getSystemService(android.app.NotificationManager.class)
                    .isNotificationListenerAccessGranted(new ComponentName(EDGE,EDGE+".PanelNotifications")),6000);
            status("Notification check: listener granted; open panel.");
            for(boolean compact:new boolean[]{false,true}){
                leaveSmartPanel();
                prefs.edit().putBoolean("compact_panel",compact).commit();
                openSmartPanel();
                setSearch("Edge Test App");
                SystemClock.sleep(700);
                if(containsHandoffText(ui.getRootInActiveWindow(),"Hide keyboard",0))
                    tapText("Hide keyboard");
                status("Notification check: checking live model for compact="+compact);
                Object liveCount=countPreviewFixture(context);
                status("Notification check: live count="+liveCount);
                require(Integer.valueOf(1).equals(liveCount),"Expected one eligible live fixture notification; count="+liveCount
                        +"; listener bound listing="+shell("timeout 6 dumpsys notification")
                        .lines().filter(line->line.contains("PanelNotifications")).limit(8).collect(java.util.stream.Collectors.joining(" | ")));
                try{
                    awaitRadio("visible app badge in mode "+compact,()->!notificationBadgeBounds(badge).isEmpty(),18000);
                }catch(AssertionError missing){
                    throw new AssertionError(missing+"; "+notificationRowsDiagnostic()+"; results="+resultNames());
                }
                // The Compact relayout and IME animation can still be in flight when the new badge first appears.
                SystemClock.sleep(900);
                android.graphics.Rect badgeArea=notificationBadgeBounds(badge);
                require(!badgeArea.isEmpty(),"Badge disappeared after the panel settled");
                status("Notification check: settled badge bounds "+badgeArea+"; tap it.");
                shell("input tap "+badgeArea.centerX()+" "+badgeArea.centerY());
                try{
                    awaitRadio("preview body",()->containsHandoffText(ui.getRootInActiveWindow(),"Preview sample body",0),10000);
                }catch(AssertionError missing){
                    throw new AssertionError(missing+"; tap="+badgeArea+"; current="+notificationBadgeBounds(badge)
                            +"; "+notificationRowsDiagnostic()+"; ui="+summarize(ui.getRootInActiveWindow(),0));
                }
                require(!containsHandoffText(ui.getRootInActiveWindow(),"Secret test title",0),"Exposed a secret notification");
                require(!containsHandoffText(ui.getRootInActiveWindow(),"Group summary test title",0),"Listed a duplicate summary");
                require(tapText("Back to app actions"),"Existing app actions did not open");
                awaitRadio("existing Rename app action after the dialog transition",
                        ()->containsHandoffText(ui.getRootInActiveWindow(),"Rename app",0),8000);
                require(tapText("View notifications"),"App menu entry could not open preview");
                shell("am broadcast -a cancel -n "+fixture);
                awaitRadio("preview clears when dismissed",()->containsHandoffText(ui.getRootInActiveWindow(),"No active notifications.",0),8000);
                require(!containsHandoffText(ui.getRootInActiveWindow(),"Preview sample body",0),"Held dismissed text in the UI");
                require(tapText("Done"),"Preview could not be dismissed");
                awaitRadio("badge cleared",()->description(ui.getRootInActiveWindow(),badge)==null,8000);
                shell("am broadcast --include-stopped-packages -a post -n "+fixture);
            }
            awaitRadio("badge updates when a notification is posted",()->description(ui.getRootInActiveWindow(),badge)!=null,8000);
            shell("cmd notification disallow_listener "+component+" 0");
            awaitRadio("revocation clears badge",()->description(ui.getRootInActiveWindow(),badge)==null,8000);
            leaveSmartPanel();
            openNotificationPreviewSettings();
            require(tapDialogButton(android.R.id.button3,"Turn off"),"Could not disable previews");
            awaitRadio("opt-out saved",()->!consent.getBoolean("panel_notification_previews",true),5000);
        }finally{
            shell("cmd notification disallow_listener "+component+" 0");
            shell("am broadcast -a cancel -n "+fixture);
            prefs.edit().putBoolean("compact_panel",originalMode).commit();
        }
    }

    private void verifyPinnedFolders() throws Exception {
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("pm disable-user --user 0 "+FIXTURE);
        String originalPins=prefs.getString("pins","");
        prefs.edit().remove("pinned_folders_v1").commit();
        try{
            leaveSmartPanel();
            openFixturePauseMenu();
            require(clickEdgeText("Add to pinned folder"),"Folder command missing from the app menu");
            require(tapText("New folder"),"New folder command missing");
            awaitRadio("folder name editor",()->{
                AtomicBoolean typed=new AtomicBoolean(false);
                runOnMainSync(()->{
                    for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                        java.util.ArrayList<View> editors=new java.util.ArrayList<>();
                        root.findViewsWithText(editors,"Folder name",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
                        for(View view:editors){
                            if(view instanceof android.widget.EditText&&view.isShown()
                                    &&"Folder name".contentEquals(view.getContentDescription())){
                                ((android.widget.EditText)view).setText("Road Trip");
                                typed.set(true);return;
                            }
                        }
                    }
                });
                return typed.get();
            },6000);
            require(clickEdgeText("Save folder"),"Save folder action failed");
            awaitRadio("folder saved",()->!prefs.getString("pinned_folders_v1","").isEmpty(),6000);
            require(prefs.getString("pins","").equals(originalPins),"Adding to a folder changed ordinary pins");
            require(tapText("Pinned"),"Pinned tab unavailable");
            require(tapText("Pinned folders"),"Folders entry unavailable");
            require(tapText("Road Trip"),"Named folder unavailable");
            checkDisabled();
            awaitRadio("frozen app present in the selected folder model",()->resultNames().contains("Edge Test App"),15000);
            require(tapText("Edge Test App"),"Could not activate the frozen app from its folder");
            assertOpened("Pinned folder");
            status("PASS: pinned folder saved without changing ordinary pins and thawed the exact app.");
        }finally{
            prefs.edit().remove("pinned_folders_v1").commit();
        }
    }

    private void verifyFreezePause() throws Exception {
        android.content.Context c=getTargetContext();
        SharedPreferences pauses=c.getSharedPreferences("auto_freeze_pauses",0);
        SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        final String report="last_freeze_decisions";
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("pm enable --user 0 "+FIXTURE);
        shell("pm enable --user 0 "+BROWSER);
        prefs.edit().putBoolean("freeze_controls_reasons",true).commit();
        pauses.edit().clear().commit();
        freeze.edit().putStringSet("apps",new java.util.HashSet<>(java.util.Arrays.asList(FIXTURE,BROWSER)))
                .putBoolean("skip_charging",false).putBoolean("skip_foreground_apps",false)
                .putBoolean("skip_active_notifications",false).putString("freeze_provider","SHIZUKU")
                .putBoolean("freezer_root_fallback",false).putInt("delay",1).commit();
        try{
            leaveSmartPanel();
            openFixturePauseMenu();
            require(tapText("Pause Auto Freeze"),"Missing Pause Auto Freeze");
            long before=System.currentTimeMillis();
            require(tapText("15 minutes"),"Missing 15-minute pause");
            awaitRadio("15-minute pause saved",()->pauses.getLong(FIXTURE,0)>0,4000);
            long until=pauses.getLong(FIXTURE,0);
            require(until>=before+900_000&&until<=System.currentTimeMillis()+900_000,
                    "15-minute timer was wrong: "+until);
            require(!pauses.contains(BROWSER),"Pause leaked into the second app");
            require(c.getPackageManager().getApplicationInfo(FIXTURE,0).enabled,"Pause changed enabled state");
            require(tapText("Resume Auto Freeze")&&tapText("Resume now"),"Resume action missing");
            awaitRadio("pause removed",()->!pauses.contains(FIXTURE),4000);
            require(tapText("Pause Auto Freeze"),"Pause missing after resume");
            before=System.currentTimeMillis();
            require(tapText("1 hour"),"Missing one-hour pause");
            awaitRadio("one-hour pause saved",()->pauses.getLong(FIXTURE,0)>0,4000);
            until=pauses.getLong(FIXTURE,0);
            require(until>=before+3_600_000&&until<=System.currentTimeMillis()+3_600_000,
                    "One-hour timer was wrong: "+until);
            require(tapText("Resume Auto Freeze")&&tapText("Resume now"),"Resume action missing for hourly pause");
            require(tapText("Pause Auto Freeze")&&tapText("Until I resume it"),"Missing indefinite pause");
            awaitRadio("indefinite pause saved",()->pauses.getLong(FIXTURE,0)==Long.MAX_VALUE,4000);
            leaveSmartPanel();

            // Run the production receiver under a real screen-off condition;
            // backdate its already-due token instead of waiting for an inexact emulator alarm.
            runDueFreeze(c,freeze,report);
            org.json.JSONObject result=new org.json.JSONObject(freeze.getString(report,"{}")).getJSONObject("apps");
            require("PAUSED".equals(result.optString(FIXTURE))&&"FROZEN".equals(result.optString(BROWSER)),
                    "Expected the scheduled run to skip only the paused package: "+result);
            String disabled=shell("pm list packages -d");
            require(!disabled.contains("package:"+FIXTURE)&&disabled.contains("package:"+BROWSER),
                    "Paused and unpaused package states did not match the report");

            // A second due run with an expired timestamp confirms Auto Freeze resumes naturally.
            shell("pm enable --user 0 "+BROWSER);
            pauses.edit().putLong(FIXTURE,System.currentTimeMillis()-1).commit();
            runDueFreeze(c,freeze,report);
            result=new org.json.JSONObject(freeze.getString(report,"{}")).getJSONObject("apps");
            require("FROZEN".equals(result.optString(FIXTURE))&&"FROZEN".equals(result.optString(BROWSER)),
                    "Expired pause still blocked Auto Freeze: "+result);
            checkDisabled();

            // After waking, the transparent launch activity and old panel can
            // still be closing. Wait for Home to settle before the new panel.
            leaveSmartPanel();
            openFixturePauseMenu();
            boolean paused=tapText("Pause Auto Freeze")&&tapText("15 minutes");
            if(!paused&&pauses.getLong(FIXTURE,0)<=System.currentTimeMillis()){
                leaveSmartPanel();
                openFixturePauseMenu();
                paused=tapText("Pause Auto Freeze")&&tapText("15 minutes");
            }
            require(paused,"Paused a previously frozen app");
            awaitRadio("previously frozen app pause saved",()->pauses.getLong(FIXTURE,0)>System.currentTimeMillis(),4000);
            checkDisabled();
            status("PASS: app long-press sets each Auto Freeze pause, Resume clears it, and the scheduled run skips only active pauses.");
        }finally{
            freeze.edit().putInt("delay",0).remove("apps").commit();
            pauses.edit().clear().commit();
            shell("input keyevent KEYCODE_WAKEUP");
            shell("pm enable --user 0 "+FIXTURE);
            shell("pm enable --user 0 "+BROWSER);
        }
    }

    private boolean packageDisabled(String pkg) {
        try{return shell("pm list packages -d").contains("package:"+pkg);}
        catch(Exception ignored){return false;}
    }
    private java.util.Set<String> disabledPackages() throws Exception {
        java.util.Set<String> result=new java.util.HashSet<>();
        for(String line:shell("pm list packages -d").split("\n"))
            if(line.trim().startsWith("package:"))result.add(line.trim().substring(8));
        return result;
    }
    private static final String NEW_ENROLL="za.co.edgeswitch.enrollfixture.";
    private static final String AUTO_ENROLL_LABEL="Automatically add new apps to Freezer";
    private java.util.Set<String> enrolled(SharedPreferences freeze) {
        return freeze.getStringSet("apps",java.util.Collections.emptySet());
    }
    private Activity openAutoEnrollSettings(){
        return startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".AutoFreezeActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    private void setAutoEnroll(Activity screen,SharedPreferences freeze,boolean enabled) throws Exception {
        runOnMainSync(()->{
            TextView row=ruleView(screen.getWindow().getDecorView(),AUTO_ENROLL_LABEL,false);
            require(row instanceof android.widget.Switch,"Auto Freeze new-app switch missing");
            require(((android.widget.Switch)row).isChecked()!=enabled,"Auto-enrollment unexpected initial state");
            ((android.widget.Switch)row).setChecked(enabled);
        });
        awaitRadio("new app opt-in switched "+enabled,()->freeze.getBoolean("auto_add_new_apps",false)==enabled,10000);
        awaitRadio("new app option ready",()->{
            AtomicBoolean done=new AtomicBoolean(false);
            runOnMainSync(()->{
                TextView row=ruleView(screen.getWindow().getDecorView(),AUTO_ENROLL_LABEL,false);
                done.set(row instanceof android.widget.Switch&&row.isEnabled()&&((android.widget.Switch)row).isChecked()==enabled);
            });
            return done.get();
        },10000);
    }
    private void installNewFixture(String name,boolean upgrade) throws Exception {
        String outcome=shell("pm install "+(upgrade?"-r ":"")+
                "/data/local/tmp/edgeswitch-enroll-"+name+".apk");
        require(outcome.contains("Success"),"Install failed for "+name+": "+outcome);
    }
    private void verifyAutoEnroll() throws Exception {
        android.content.Context c=getTargetContext();
        SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        freeze.edit().putStringSet("apps",java.util.Collections.emptySet()).putInt("delay",0)
                .putBoolean("skip_charging",false).putBoolean("skip_foreground_apps",false)
                .putBoolean("skip_active_notifications",false).putBoolean("freezer_root_fallback",false)
                .putString("freeze_provider","SHIZUKU").commit();
        prefs.edit().putBoolean("freeze_controls_reasons",true).commit();
        require(!freeze.getBoolean("auto_add_new_apps",false),"Opt-in must default to off");
        Activity screen=openAutoEnrollSettings();
        try{
            setAutoEnroll(screen,freeze,true);
            require(enrolled(freeze).isEmpty(),"Existing packages were enrolled");
            installNewFixture("live",false);
            awaitRadio("live PACKAGE_ADDED enrolled",()->enrolled(freeze).contains(NEW_ENROLL+"live"),10000);
            require(!packageDisabled(NEW_ENROLL+"live"),"Install immediately froze new app");
            installNewFixture("home",false);
            awaitRadio("home addition was observed and rejected",()->{
                for(String item:freeze.getStringSet("auto_add_seen",java.util.Collections.emptySet()))
                    if(item.startsWith(NEW_ENROLL+"home@"))return true;
                return false;
            },10000);
            require(!enrolled(freeze).contains(NEW_ENROLL+"home"),"Candidate launcher auto-enrolled");
            require(enrolled(freeze).equals(java.util.Collections.singleton(NEW_ENROLL+"live")),
                    "Other packages selected unexpectedly: "+enrolled(freeze));
            freeze.edit().putInt("delay",1).commit();
            Activity firstScreen=screen;
            runOnMainSync(firstScreen::finish);
            runDueFreeze(c,freeze,"last_freeze_decisions");
            require(packageDisabled(NEW_ENROLL+"live"),"Normal scheduled freeze did not freeze enrolled target");
            require(!packageDisabled(NEW_ENROLL+"home"),"Home candidate got frozen");
            shell("pm enable --user 0 "+NEW_ENROLL+"live");
            freeze.edit().putInt("delay",0).commit();
            // Apply the same atomic row-selection operation used by the UI
            // after the user unchecks an auto-enrolled app.
            java.lang.reflect.Method select=c.getClassLoader().loadClass(EDGE+".AutoFreeze")
                    .getDeclaredMethod("selectRows",android.content.Context.class,java.util.Collection.class,java.util.Set.class,boolean.class);
            select.setAccessible(true);
            select.invoke(null,c,java.util.Collections.singleton(NEW_ENROLL+"live"),java.util.Collections.emptySet(),false);
            installNewFixture("live",true);
            SystemClock.sleep(1200);
            require(enrolled(freeze).isEmpty(),"Update reselected an unchecked app");
            screen=openAutoEnrollSettings();
            setAutoEnroll(screen,freeze,false);
            installNewFixture("after",false);
            SystemClock.sleep(1200);
            require(enrolled(freeze).isEmpty(),"Disabled option enrolled a package");
            setAutoEnroll(screen,freeze,true);
            require(enrolled(freeze).isEmpty(),"Re-enable selected preexisting apps");
            status("PASS: Auto Freeze new app opt-in, real installs, home exclusion, ordinary scheduled freeze and upgrade/deselection verified.");
        }finally{
            Activity finalScreen=screen;
            runOnMainSync(finalScreen::finish);
            freeze.edit().putInt("delay",0).commit();
        }
    }
    private void verifyAutoEnrollCatchup() throws Exception {
        android.content.Context c=getTargetContext();
        SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        require(freeze.getBoolean("auto_add_new_apps",false),"Opt-in lost across process death");
        Activity screen=openAutoEnrollSettings();
        try{
            awaitRadio("missed install reconciled",()->enrolled(freeze).contains(NEW_ENROLL+"offline"),10000);
            require(enrolled(freeze).equals(java.util.Collections.singleton(NEW_ENROLL+"offline")),
                    "Restart reselected previously seen or protected packages: "+enrolled(freeze));
            require(!packageDisabled(NEW_ENROLL+"offline"),"Reconciliation froze app immediately");
            setAutoEnroll(screen,freeze,false);
            require(enrolled(freeze).contains(NEW_ENROLL+"offline"),"Toggle off removed existing enrollment");
        }finally{runOnMainSync(screen::finish);}
    }

    private void verifyIndependentEnroll() throws Exception {
        android.content.Context c=getTargetContext();
        SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        SharedPreferences lock=c.getSharedPreferences("private_app_lock",0);
        require(!freeze.getBoolean("auto_add_new_apps",false)&&!lock.getBoolean("auto_add_new_apps",false),
                "Auto-enrollment switches not initially off");
        java.lang.reflect.Method toggle=c.getClassLoader().loadClass(EDGE+".AppLockConfig")
                .getDeclaredMethod("setNewAppsEnabled",android.content.Context.class,boolean.class);
        toggle.setAccessible(true);
        Activity screen=openAutoEnrollSettings();
        try{
            // Authentication and UI lock-toggle flow are verified separately
            // by the App Lock runtime suite. This isolates independent settings
            // and the actual shared PACKAGE_ADDED path with no mock broadcast.
            toggle.invoke(null,c,true);
            require(lock.getBoolean("auto_add_new_apps",false),"App Lock auto opt-in did not persist");
            installNewFixture("lockonly",false);
            awaitRadio("lock-only enrollment",()->lock.getStringSet("whole_apps",java.util.Collections.emptySet())
                    .contains(NEW_ENROLL+"lockonly"),10000);
            require(!enrolled(freeze).contains(NEW_ENROLL+"lockonly"),"Lock option modified freezer selection");
            setAutoEnroll(screen,freeze,true);
            installNewFixture("both",false);
            awaitRadio("both independent enrollments",()->enrolled(freeze).contains(NEW_ENROLL+"both")
                    &&lock.getStringSet("whole_apps",java.util.Collections.emptySet()).contains(NEW_ENROLL+"both"),10000);
            toggle.invoke(null,c,false);
            require(!lock.getBoolean("auto_add_new_apps",true),"App Lock opt-out did not persist");
            installNewFixture("freezeronly",false);
            awaitRadio("freezer-only enrollment",()->enrolled(freeze).contains(NEW_ENROLL+"freezeronly"),10000);
            require(!lock.getStringSet("whole_apps",java.util.Collections.emptySet()).contains(NEW_ENROLL+"freezeronly"),
                    "Freezer option modified lock selection");
            setAutoEnroll(screen,freeze,false);
            installNewFixture("neither",false);
            SystemClock.sleep(1200);
            require(!enrolled(freeze).contains(NEW_ENROLL+"neither")
                    &&!lock.getStringSet("whole_apps",java.util.Collections.emptySet()).contains(NEW_ENROLL+"neither"),
                    "An opt-out package was auto-added");
            require(enrolled(freeze).contains(NEW_ENROLL+"both")
                    &&lock.getStringSet("whole_apps",java.util.Collections.emptySet()).contains(NEW_ENROLL+"lockonly"),
                    "An opt-out removed prior selections");
        }finally{
            runOnMainSync(screen::finish);
            if(lock.getBoolean("auto_add_new_apps",false))toggle.invoke(null,c,false);
        }
    }
    private Activity authenticatedSystemFreezer(String pin) throws Exception {
        Activity page=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".FreezeAppsActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        require(tapText("System apps"),"Missing System apps tab");
        awaitRadio("Native system-app credential",this::quickCredentialVisible,20000);
        SystemClock.sleep(1800);
        if(android.os.Build.VERSION.SDK_INT>=35)
            awaitRadio("Native PIN editor",this::quickNativePinEditor,20000);
        shell("input text "+pin);shell("input keyevent KEYCODE_ENTER");
        awaitRadio("Authenticated system selector",()->containsHandoffText(ui.getRootInActiveWindow(),
                "Checked system apps are included in Auto Freeze",0),20000);
        return page;
    }
    private void searchExactSystemFreezer(Activity page,String pkg) throws Exception {
        java.lang.reflect.Field search=page.getClass().getDeclaredField("search");search.setAccessible(true);
        runOnMainSync(()->{try{((android.widget.EditText)search.get(page)).setText(pkg);}
            catch(Exception error){throw new AssertionError(error);}});
    }
    private void verifySystemAutoFreeze() throws Exception {
        final android.content.Context c=getTargetContext();
        final String target="za.co.edgeswitch.dragfixture",pin="4826";
        final android.app.KeyguardManager lock=c.getSystemService(android.app.KeyguardManager.class);
        final PackageManager pm=c.getPackageManager();
        final android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
        final SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        final ClassLoader cl=c.getClassLoader();
        final Class<?> freezer=cl.loadClass(EDGE+".AutoFreeze"),roles=cl.loadClass(EDGE+".FreezerSystemTargets");
        final java.lang.reflect.Field sidebar=cl.loadClass(EDGE+".SidebarService").getDeclaredField("running");
        final java.lang.reflect.Field token=freezer.getDeclaredField("ARMED");
        sidebar.setAccessible(true);token.setAccessible(true);
        final java.util.concurrent.atomic.AtomicLong armed=(java.util.concurrent.atomic.AtomicLong)token.get(null);
        final java.lang.reflect.Method eligible=roles.getDeclaredMethod("canAutoFreeze",android.content.Context.class,String.class);
        eligible.setAccessible(true);
        require((pm.getApplicationInfo(target,0).flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)!=0,
                "Fixture must really be a preinstalled system app");
        require(!packageDisabled(target),"Synthetic system fixture unexpectedly disabled");
        require(lock!=null&&!lock.isDeviceSecure(),"Disposable emulator unexpectedly configured with credential");
        java.util.Set<String> critical=new java.util.HashSet<>();
        android.telecom.TelecomManager telecom=c.getSystemService(android.telecom.TelecomManager.class);
        if(telecom!=null){
            if(telecom.getDefaultDialerPackage()!=null)critical.add(telecom.getDefaultDialerPackage());
            if(telecom.getSystemDialerPackage()!=null)critical.add(telecom.getSystemDialerPackage());
        }
        String sms=android.provider.Telephony.Sms.getDefaultSmsPackage(c);
        if(sms!=null)critical.add(sms);
        critical.removeIf(name->{try{return (pm.getApplicationInfo(name,0).flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)==0;}
            catch(PackageManager.NameNotFoundException missing){return true;}});
        require(!critical.isEmpty(),"No genuine system phone-role packages on emulator");
        freeze.edit().putStringSet("apps",Collections.emptySet()).putStringSet("manual_system_selection",Collections.emptySet())
                .putString("freeze_provider","SHIZUKU").putBoolean("freezer_root_fallback",false)
                .putBoolean("skip_charging",false).putBoolean("skip_foreground_apps",false)
                .putBoolean("skip_active_notifications",false).putInt("delay",0).commit();
        prefs.edit().putBoolean("freeze_controls_reasons",true).putInt("sidebar_idle_sleep",0).commit();
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("locksettings set-pin "+pin);
        try{
            awaitRadio("Native secure screen lock configured",lock::isDeviceSecure,10000);
            require(!lock.isDeviceLocked(),"PIN setup unexpectedly locked device");
            require(Boolean.TRUE.equals(eligible.invoke(null,c,target)),"Harmless system fixture rejected");
            for(String protectedName:critical){
                require(Boolean.FALSE.equals(eligible.invoke(null,c,protectedName)),"Critical role not protected: "+protectedName);
                require(!packageDisabled(protectedName),"Protected role already disabled: "+protectedName);
            }
            // Use the authenticated real System Apps selector. No target action
            // is allowed before the credential gate; no synthetic time travel.
            Activity page=authenticatedSystemFreezer(pin);
            try{
                searchExactSystemFreezer(page,target);
                awaitRadio("Harmless system fixture visible",()->containsHandoffText(ui.getRootInActiveWindow(),"Edge Test Companion",0),20000);
                require(tapText("Select for Auto Freeze: Edge Test Companion"),"Could not check harmless system fixture");
                awaitRadio("Actual system selection stored",()->freeze.getStringSet("manual_system_selection",Collections.emptySet()).contains(target),8000);
            }finally{runOnMainSync(page::finish);}
            // Simulate a stale earlier selection of a package that is now a
            // protected role holder. Only include roles already proven blocked.
            java.util.Set<String> saved=new java.util.HashSet<>(critical);saved.add(target);
            freeze.edit().putStringSet("manual_system_selection",saved).putInt("delay",1)
                    .remove("last_freeze_decisions").commit();
            runOnMainSync(()->c.startForegroundService(new Intent().setComponent(new ComponentName(EDGE,EDGE+".SidebarService"))));
            awaitRadio("Actual persistent sidebar running",()->{try{return sidebar.getBoolean(null);}catch(Exception e){return false;}},15000);
            shell("input keyevent KEYCODE_HOME");shell("input keyevent KEYCODE_SLEEP");
            awaitRadio("Actual screen-off timer armed",()->!power.isInteractive()&&armed.get()>=0,15000);
            long from=SystemClock.elapsedRealtime();
            awaitRadio("Actual inexact one-minute system freeze alarm result",()->packageDisabled(target)&&freeze.contains("last_freeze_decisions"),240000);
            require(SystemClock.elapsedRealtime()-from>=55000,"System freeze occurred before the actual configured delay");
            org.json.JSONObject report=new org.json.JSONObject(freeze.getString("last_freeze_decisions","{}")).getJSONObject("apps");
            require("FROZEN".equals(report.optString(target)),"System fixture not verified in report "+report);
            for(String essential:critical){
                require(!packageDisabled(essential)&&"PROTECTED_SYSTEM".equals(report.optString(essential)),
                        "Previously selected protected role not skipped: "+essential+" "+report);
            }
            freeze.edit().putInt("delay",0).commit();
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
            if(lock.isDeviceLocked()){
                String size=shell("wm size").trim();
                java.util.regex.Matcher dims=java.util.regex.Pattern.compile("(\\d+)x(\\d+)").matcher(size);
                int w=1080,h=2400;while(dims.find()){w=Integer.parseInt(dims.group(1));h=Integer.parseInt(dims.group(2));}
                shell("input swipe "+(w/2)+" "+(h*4/5)+" "+(w/2)+" "+(h/4)+" 400");
                SystemClock.sleep(700);
                shell("input text "+pin);shell("input keyevent KEYCODE_ENTER");
            }
            awaitRadio("Native phone unlocked for system thaw",()->power.isInteractive()&&!lock.isDeviceLocked(),15000);
            // Re-enter the actual authenticated selector after the screen was
            // locked; thaw from rendered Defrost confirmation, not shell.
            Activity thaw=authenticatedSystemFreezer(pin);
            try{
                searchExactSystemFreezer(thaw,target);
                awaitRadio("Frozen synthetic system row",()->containsHandoffText(ui.getRootInActiveWindow(),"Edge Test Companion",0),20000);
                require(tapText("Edge Test Companion"),"Could not open frozen system row");
                require(tapText("Defrost"),"Missing actual system Defrost action");
                awaitRadio("Defrost confirmation",()->containsHandoffText(ui.getRootInActiveWindow(),"Defrost Edge Test Companion?",0),8000);
                require(tapText("Defrost"),"Could not confirm actual system Defrost");
                awaitRadio("Verified native system package enabled",()->!packageDisabled(target),20000);
                // A stale protected selection is displayed as skipped and can
                // be explicitly removed, but never newly selected.
                String old=critical.iterator().next();
                String label=pm.getApplicationInfo(old,0).loadLabel(pm).toString();
                searchExactSystemFreezer(thaw,old);
                awaitRadio("Protected saved selection visible",()->containsHandoffText(ui.getRootInActiveWindow(),"Saved selection skipped",0),20000);
                require(tapText(label),"Could not inspect protected saved entry");
                require(tapText("Remove from Auto Freeze list"),"Protected saved entry not removable");
                awaitRadio("Protected selection removed",()->!freeze.getStringSet("manual_system_selection",Collections.emptySet()).contains(old),10000);
                require(!packageDisabled(old),"Removing protected saved selection changed package state");
                status("PASS: protected saved system selection visibly skipped and individually removable without changing phone-role state.");
            }finally{runOnMainSync(thaw::finish);}
            status("PASS: actual one-minute system Auto Freeze alarm, essential phone roles unchanged, scheduled verified freeze and authenticated thaw.");
        }finally{
            freeze.edit().putInt("delay",0).putStringSet("manual_system_selection",Collections.emptySet()).commit();
            shell("locksettings clear --old "+pin);
            shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");
            shell("pm enable --user 0 "+target);
        }
    }
    private void verifyLargeFreezer() throws Exception {
        android.content.Context c=getTargetContext();
        SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        java.util.Set<String> all=new java.util.TreeSet<>(), initial=new java.util.TreeSet<>();
        for(int n=1;n<=132;n++){
            String pkg=String.format(java.util.Locale.ROOT,"za.co.edgeswitch.largefixture.app%03d",n);
            require(c.getPackageManager().getApplicationInfo(pkg,0)!=null,"Missing installed fixture "+pkg);
            all.add(pkg);if(n<=128)initial.add(pkg);
        }
        Class<?> auto=c.getClassLoader().loadClass(EDGE+".AutoFreeze");
        java.lang.reflect.Method save=auto.getDeclaredMethod("save",android.content.Context.class,java.util.Set.class,boolean.class);
        save.setAccessible(true);
        java.util.Set<String> systems=new java.util.HashSet<>();
        for(int n=0;n<300;n++)systems.add("test.synthetic.system"+n);
        save.invoke(null,c,systems,true);
        require(freeze.getStringSet("manual_system_selection",java.util.Collections.emptySet()).equals(systems),"System selection storage truncated.");
        save.invoke(null,c,java.util.Collections.emptySet(),true);
        prefs.edit().putBoolean("freeze_controls_reasons",true).commit();
        Class<?> journal=c.getClassLoader().loadClass(EDGE+".FreezeRunReport$Run");
        java.lang.reflect.Constructor<?> construct=journal.getDeclaredConstructor(android.content.Context.class,Iterable.class);
        construct.setAccessible(true);
        Object sample=construct.newInstance(c,systems);
        java.lang.reflect.Method saveJournal=journal.getDeclaredMethod("save",android.content.Context.class);
        saveJournal.setAccessible(true);saveJournal.invoke(sample,c);
        require(new org.json.JSONObject(freeze.getString("last_freeze_decisions","{}")).getJSONObject("apps").length()==300,
                "Decision report truncated above the old 256-app cap");
        freeze.edit().remove("last_freeze_decisions").commit();
        save.invoke(null,c,initial,false);
        freeze.edit().putString("freeze_provider","SHIZUKU").putBoolean("freezer_root_fallback",false)
                .putBoolean("skip_charging",false).putBoolean("skip_foreground_apps",false)
                .putBoolean("skip_active_notifications",false).putInt("delay",0).commit();
        prefs.edit().putBoolean("freeze_controls_reasons",true).commit();
        Activity freezer=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".FreezeAppsActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Field search=freezer.getClass().getDeclaredField("search");
        search.setAccessible(true);
        try{
            for(int n=129;n<=132;n++){
                String label=String.format(java.util.Locale.ROOT,"Large freezer %03d",n);
                runOnMainSync(()->{try{((android.widget.EditText)search.get(freezer)).setText(label);}
                    catch(Exception fail){throw new AssertionError(fail);}});
                awaitRadio("Fixture visible "+label,()->containsHandoffText(ui.getRootInActiveWindow(),label,0),15000);
                require(tapText("Auto Freeze "+label),"Could not check "+label);
                int number=n;
                awaitRadio("Selection saved "+n,()->freeze.getStringSet("apps",java.util.Collections.emptySet()).size()==number,10000);
            }
            require(freeze.getStringSet("apps",java.util.Collections.emptySet()).equals(all),"Selection lost beyond old cap");
            runOnMainSync(()->{try{((android.widget.EditText)search.get(freezer)).setText("");}
                catch(Exception fail){throw new AssertionError(fail);}});
            require(tapText("Bulk actions")&&tapText("Freeze all checked apps")&&tapText("Freeze 132"),"132-app bulk freeze not offered");
            awaitRadio("Every real package frozen",()->{try{return disabledPackages().containsAll(all);}catch(Exception e){return false;}},240000);
            awaitRadio("132 verified frozen in report",()->containsHandoffText(ui.getRootInActiveWindow(),"Frozen: 132",0),30000);
            require(new org.json.JSONObject(c.getSharedPreferences("freeze_batch_undo",0).getString("records","{}")).length()==132,
                    "Manual batch did not retain all Undo records");
            require(tapText("Done"),"Missing freeze report Done");
            require(tapText("Bulk actions")&&tapText("Unfreeze all checked apps")&&tapText("Unfreeze 132"),"132-app bulk defrost not offered");
            awaitRadio("Every real package defrosted",()->{try{return java.util.Collections.disjoint(disabledPackages(),all);}catch(Exception e){return false;}},240000);
            awaitRadio("132 verified defrosts in report",()->containsHandoffText(ui.getRootInActiveWindow(),"Unfrozen: 132",0),30000);
            require(tapText("Done"),"Missing unfreeze report Done");
            require(freeze.getStringSet("apps",java.util.Collections.emptySet()).equals(all),"Manual batch changed selection");
            runOnMainSync(freezer::finish);
            freeze.edit().putInt("delay",1).remove("last_freeze_decisions").commit();
            android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
            java.lang.reflect.Field token=auto.getDeclaredField("ARMED"),busy=auto.getDeclaredField("busy"),
                    running=c.getClassLoader().loadClass(EDGE+".SidebarService").getDeclaredField("running");
            token.setAccessible(true);busy.setAccessible(true);running.setAccessible(true);
            java.util.concurrent.atomic.AtomicLong armed=(java.util.concurrent.atomic.AtomicLong)token.get(null);
            boolean before=running.getBoolean(null);
            try{
                armed.set(-1);shell("input keyevent KEYCODE_SLEEP");
                awaitRadio("Screen off",()->!power.isInteractive(),5000);
                if(before)awaitRadio("Sidebar armed",()->armed.get()>=0,8000);
                running.setBoolean(null,true);
                long now=SystemClock.elapsedRealtime();
                require(now>61_000,"Emulator uptime too short");
                armed.set(now-61_000);
                int passes=0;
                while(armed.get()>=0){
                    ++passes;require(passes<=120,"Too many continuation passes");
                    int prior=disabledPackages().size();
                    c.sendBroadcast(new Intent(EDGE+".AUTO_FREEZE").setComponent(new ComponentName(c,auto)));
                    awaitRadio("Auto Freeze report and chunk completion",()->{
                        try{return !busy.getBoolean(null)&&(armed.get()<0||disabledPackages().size()>prior);}
                        catch(Exception e){return false;}
                    },20000);
                }
                require(passes>1,"Expected the background batch to use multiple finite passes");
                require(disabledPackages().containsAll(all),"Auto Freeze lost real selected apps after continuation");
                org.json.JSONObject report=new org.json.JSONObject(freeze.getString("last_freeze_decisions","{}")).getJSONObject("apps");
                require(report.length()==132,"Incomplete decision report "+report.length());
                for(String pkg:all)require("FROZEN".equals(report.optString(pkg)),"Wrong Auto Freeze result "+pkg+": "+report.optString(pkg));
                status("PASS: 132 actual installed apps selected, frozen, defrosted, and auto-frozen across continuations.");
            }finally{
                armed.set(-1);running.setBoolean(null,before);shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");
            }
        }finally{
            runOnMainSync(freezer::finish);
            freeze.edit().remove("apps").remove("manual_system_selection").putInt("delay",0).commit();
        }
    }

    private static final String A11Y="za.co.edgeswitch.a11yfixture",KEEPER="za.co.edgeswitch.a11ykeeper/za.co.edgeswitch.a11yfixture.First";
    private static final String FIRST=A11Y+"/"+A11Y+".First",SECOND=A11Y+"/"+A11Y+".Second",OTHER=A11Y+"/"+A11Y+".Unselected";
    private Set<String> a11yAllowed() throws Exception {
        Set<String> out=new HashSet<>();
        for(String raw:shell("settings get secure enabled_accessibility_services").trim().split(":")){
            ComponentName c=ComponentName.unflattenFromString(raw);if(c!=null)out.add(c.flattenToString());
        }
        return out;
    }
    private boolean a11yContains(String... names){try{return a11yAllowed().containsAll(Arrays.asList(names));}catch(Exception e){return false;}}
    private int serviceConnections(String component){
        try{
            int count=0;
            for(String line:shell("logcat -d -s EdgeKeepAliveFixture:I").split("\n"))if(line.contains("Bound "+component))count++;
            return count;
        }catch(Exception e){return 0;}
    }
    /** Direct privileged bridge policy test only. This synthetic fixture was explicitly
     * authorized above; the missing permission is deliberately simulated, not claimed
     * to be a real AOSP freeze-caused loss. The production monitor is off throughout. */
    private void verifyAccessibilityBridge(Class<?> keep,Class<?> sessionClass,Object session,android.content.Context c)throws Exception{
        Class<?> ctx=android.content.Context.class;
        java.lang.reflect.Method restore=sessionClass.getDeclaredMethod("restoreAccessibility",String.class,String.class,String.class,String[].class,long.class,java.util.function.BooleanSupplier.class);
        restore.setAccessible(true);
        String identity=(String)invokeKeepAlive(keep,"signer",new Class<?>[]{ctx,String.class},c,A11Y);
        require(identity!=null,"Fixture signer unavailable");
        invokeKeepAlive(keep,"master",new Class<?>[]{ctx,boolean.class},c,false);
        Set<String> before=a11yAllowed();require(before.containsAll(Arrays.asList(FIRST,SECOND,KEEPER)),"Fixture authorization missing before bridge trial");
        String original=shell("settings get secure enabled_accessibility_services").trim();
        ArrayList<String> kept=new ArrayList<>();
        for(String item:original.split(":")){ComponentName name=ComponentName.unflattenFromString(item);if(name!=null&&!FIRST.equals(name.flattenToString()))kept.add(item);}
        String expected=String.join(":",kept);
        shell("settings put secure enabled_accessibility_services "+expected);
        awaitRadio("synthetic controlled bridge loss",()->!a11yContains(FIRST)&&a11yContains(SECOND,KEEPER),8000);
        Set<String> expectedSet=new HashSet<>(before);expectedSet.remove(FIRST);
        require(expectedSet.equals(a11yAllowed()),"Synthetic loss modified unrelated fixture state");
        expected=shell("settings get secure enabled_accessibility_services").trim();
        String[] add={FIRST};java.util.function.BooleanSupplier allow=()->true;
        String fake=String.join("",Collections.nCopies(64,"0"));
        require(Boolean.FALSE.equals(restore.invoke(session,A11Y,expected,fake,add,10000L,allow)),"Wrong signer accepted");
        require(expected.equals(shell("settings get secure enabled_accessibility_services").trim()),"Wrong signer modified settings");
        shell("appops set "+A11Y+" ACCESS_RESTRICTED_SETTINGS ignore");
        require(Boolean.FALSE.equals(restore.invoke(session,A11Y,expected,identity,add,10000L,allow)),"Restricted target accepted");
        require(expected.equals(shell("settings get secure enabled_accessibility_services").trim()),"Restricted target modified settings");
        // Real policy exercise for the synthetic previously authorized
        // target. DEFAULT is never assumed to be unrestricted: the actual
        // current platform must verify its native legacy or ECM decision.
        try{
            java.lang.reflect.Method detailed=sessionClass.getDeclaredMethod("restoreAccessibilityDetailed",String.class,String.class,String.class,String[].class,long.class,java.util.function.BooleanSupplier.class);
            detailed.setAccessible(true);
            shell("appops set "+A11Y+" ACCESS_RESTRICTED_SETTINGS default");
            int defaultResult=(Integer)detailed.invoke(session,A11Y,expected,identity,add,10000L,allow);
            status("Actual native restricted-settings DEFAULT result: "+defaultResult+" on API "+android.os.Build.VERSION.SDK_INT);
            if(defaultResult==1){
                require(android.os.Build.VERSION.SDK_INT>=35||a11yAllowed().contains(FIRST),"Invalid default restore");
                require(a11yAllowed().equals(before),"Default policy restoration modified unrelated state");
                status("PASS: native Android policy permits DEFAULT for the synthetic prior-authorized service; only that authorization restored.");
                shell("settings put secure enabled_accessibility_services "+expected);
                awaitRadio("reset synthetic target for explicit allowed policy",()->!a11yContains(FIRST)&&a11yContains(SECOND,KEEPER),8000);
                expected=shell("settings get secure enabled_accessibility_services").trim();
            }else{
                require(defaultResult==5||defaultResult==6,"Unexpected default policy outcome "+defaultResult);
                require(expected.equals(shell("settings get secure enabled_accessibility_services").trim()),"Restricted or unverifiable DEFAULT changed Android authorization");
                status("PASS: native restricted or unverifiable DEFAULT failed closed with no authorization write.");
            }
        }catch(NoSuchMethodException earlier){
            shell("appops set "+A11Y+" ACCESS_RESTRICTED_SETTINGS default");
            require(Boolean.FALSE.equals(restore.invoke(session,A11Y,expected,identity,add,10000L,allow)),"Old bridge unexpectedly accepted DEFAULT");
            require(expected.equals(shell("settings get secure enabled_accessibility_services").trim()),"Old default refusal modified settings");
            status("BASELINE: actual old bridge always refused DEFAULT; no native ECM verdict was queried.");
        }
        shell("appops set "+A11Y+" ACCESS_RESTRICTED_SETTINGS allow");
        require(Boolean.TRUE.equals(restore.invoke(session,A11Y,expected,identity,add,10000L,allow)),"Authorized exact prior-service bridge restore denied");
        require(a11yAllowed().equals(before),"Exact bridge restore modified unrelated or unselected state");
        status("PASS: real authorized Shizuku bridge refused wrong signer and restricted policy; restored only one synthetic explicitly prior-authorized missing service.");
        invokeKeepAlive(keep,"master",new Class<?>[]{ctx,boolean.class},c,true);
    }
    private Object invokeKeepAlive(Class<?> klass,String method,Class<?>[] sig,Object... args)throws Exception{
        java.lang.reflect.Method m=klass.getDeclaredMethod(method,sig);m.setAccessible(true);return m.invoke(null,args);
    }
    private boolean hasActualView(Activity activity,String text){
        AtomicBoolean found=new AtomicBoolean();
        runOnMainSync(()->found.set(findText(activity.getWindow().getDecorView(),text)!=null));
        return found.get();
    }
    private AccessibilityNodeInfo consentNode(AccessibilityNodeInfo root,String label){
        if(root==null)return null;
        if(label.equalsIgnoreCase(String.valueOf(root.getText())))return root;
        for(int i=0;i<root.getChildCount();i++){AccessibilityNodeInfo found=consentNode(root.getChild(i),label);if(found!=null)return found;}
        return null;
    }
    private void logConsentNodes(AccessibilityNodeInfo root){
        if(root==null)return;
        if(root.getText()!=null)status("Synthetic consent node: "+root.getPackageName()+" · "+root.getText());
        for(int i=0;i<root.getChildCount();i++)logConsentNodes(root.getChild(i));
    }
    private boolean tapConsent(){
        long until=SystemClock.elapsedRealtime()+12000;
        while(SystemClock.elapsedRealtime()<until){
            AccessibilityNodeInfo found=consentNode(ui.getRootInActiveWindow(),"Allow");
            for(int j=0;found!=null&&j<5;j++,found=found.getParent())if(found.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
            SystemClock.sleep(250);
        }
        logConsentNodes(ui.getRootInActiveWindow());
        return false;
    }
    private void actualClick(Activity activity,String text)throws Exception{
        AtomicBoolean clicked=new AtomicBoolean();
        runOnMainSync(()->{View v=findText(activity.getWindow().getDecorView(),text);if(v!=null)clicked.set(v.performClick());});
        require(clicked.get(),"Could not click exact app UI control "+text);
    }
    private String keepDiagnostic(Class<?> keep,android.content.Context c){
        try{return (String)invokeKeepAlive(keep,"diagnostics",new Class<?>[]{android.content.Context.class},c);}
        catch(Exception e){return "";}
    }
    private View actualFreezerCell(Activity freezer)throws Exception{
        java.lang.reflect.Field listField=freezer.getClass().getDeclaredField("list");listField.setAccessible(true);
        android.widget.ListView rows=(android.widget.ListView)listField.get(freezer);
        for(int i=0;i<rows.getChildCount();i++){
            View cell=rows.getChildAt(i);
            int position=rows.getPositionForView(cell);
            if(position<0)continue;
            Object data=rows.getItemAtPosition(position);
            java.lang.reflect.Field app=data.getClass().getDeclaredField("app");app.setAccessible(true);
            android.content.pm.ApplicationInfo info=(android.content.pm.ApplicationInfo)app.get(data);
            if(A11Y.equals(info.packageName)&&cell.isShown())return cell;
        }
        return null;
    }
    /** Actual Freezer UI row and confirmation, no shell package mutation. */
    private void freezeAccessibilityFromUi(android.content.Context c)throws Exception{
        Activity freezer=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".FreezeAppsActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            java.lang.reflect.Field search=freezer.getClass().getDeclaredField("search");search.setAccessible(true);
            runOnMainSync(()->{try{((android.widget.EditText)search.get(freezer)).setText(A11Y);}
                catch(Exception e){throw new AssertionError(e);}});
            // Searching immediately after onCreate initially shows "No matching
            // apps" while the real asynchronous catalog loads. Never match the
            // text field itself; wait for a rendered actual package row.
            awaitRadio("selected accessibility app's real loaded Freezer cell",()->{
                AtomicBoolean ready=new AtomicBoolean();
                runOnMainSync(()->{try{ready.set(actualFreezerCell(freezer)!=null);}
                    catch(Exception e){throw new AssertionError(e);}});
                return ready.get();
            },25000);
            AtomicBoolean clicked=new AtomicBoolean();
            runOnMainSync(()->{try{
                View cell=actualFreezerCell(freezer);
                if(cell!=null)clicked.set(cell.performClick());
            }catch(Exception error){throw new AssertionError(error);}});
            require(clicked.get(),"Exact loaded Freezer package cell did not accept click: "+summarize(ui.getRootInActiveWindow(),0));
            require(clickActualDialogLabel("Freeze"),"Actual Freezer menu item not clicked: "+summarize(ui.getRootInActiveWindow(),0));
            awaitRadio("actual Freeze confirmation visible",()->containsHandoffText(ui.getRootInActiveWindow(),"Freeze Keep Alive Test App?",0)||actualDialogLabel("Freeze Keep Alive Test App?",false),12000);
            require(clickActualDialogLabel("Freeze"),"Actual manual freeze confirmation not clicked: "+summarize(ui.getRootInActiveWindow(),0));
            awaitRadio("manual UI freeze selected accessibility app",()->packageDisabled(A11Y),35000);
        }finally{runOnMainSync(freezer::finish);}
    }
    /** Actual screen-off Auto Freeze receiver. Only the clock is accelerated; */
    private void autoFreezeAccessibility(android.content.Context c,Class<?> freezer,Class<?> keep,String reason,boolean expectedFrozen)throws Exception{
        SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
        java.lang.reflect.Field token=freezer.getDeclaredField("ARMED"),busy=freezer.getDeclaredField("busy"),running=c.getClassLoader().loadClass(EDGE+".SidebarService").getDeclaredField("running");
        token.setAccessible(true);busy.setAccessible(true);running.setAccessible(true);
        java.util.concurrent.atomic.AtomicLong armed=(java.util.concurrent.atomic.AtomicLong)token.get(null);
        boolean prior=running.getBoolean(null);
        try{
            freeze.edit().putInt("delay",1).commit();
            armed.set(-1);shell("input keyevent KEYCODE_SLEEP");
            awaitRadio("Screen off for real Auto Freeze",()->!power.isInteractive(),5000);
            running.setBoolean(null,true);
            long now=SystemClock.elapsedRealtime();require(now>61000,"Emulator uptime too short");
            armed.set(now-61000);
            c.sendBroadcast(new Intent(EDGE+".AUTO_FREEZE").setComponent(new ComponentName(c,freezer)));
            awaitRadio("actual selected-app Auto Freeze decision: "+reason,()->{
                try{return !busy.getBoolean(null)&&keepDiagnostic(keep,c).contains(reason);}
                catch(Exception e){return false;}
            },35000);
            require(packageDisabled(A11Y)==expectedFrozen,"Unexpected selected accessibility app state after Auto Freeze");
            status("PASS: actual Auto Freeze selected accessibility app decision: "+reason);
        }finally{
            armed.set(-1);running.setBoolean(null,prior);freeze.edit().putInt("delay",0).commit();
            shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");
            awaitRadio("Screen awake after real Auto Freeze",power::isInteractive,8000);
        }
    }
    private void awaitDemandUiIdle(Activity a)throws Exception{
        java.lang.reflect.Field busy=a.getClass().getDeclaredField("actionRunning"),loading=a.getClass().getDeclaredField("loading");
        busy.setAccessible(true);loading.setAccessible(true);
        awaitRadio("Selected accessibility control and catalog settled",()->{
            AtomicBoolean idle=new AtomicBoolean();
            runOnMainSync(()->{try{idle.set(!busy.getBoolean(a)&&!loading.getBoolean(a));}catch(Exception ignored){}});
            return idle.get();
        },20000);
    }
    private static final String TOOLBOX="za.co.tebza.toolbox";
    private static final String TOOLBOX_SERVICE=TOOLBOX+"/"+TOOLBOX+".SmartSelectService";
    private static final String TOOLBOX_LABEL="Toolbox Smart Select (optional)";
    private static final String TOOLBOX_ROUTE="shortcut:"+TOOLBOX+":select_text_on_screen";
    private boolean foreignClick(String pkg,String label){
        AccessibilityNodeInfo node=lookup(ui.getRootInActiveWindow(),pkg,label,false);
        for(int n=0;node!=null&&n<5;n++){if(node.isEnabled()&&node.isClickable()&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;node=node.getParent();}
        return false;
    }
    private boolean scrollNativeSettings(AccessibilityNodeInfo node){
        if(node==null)return false;
        if(node.isScrollable()&&node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))return true;
        for(int i=0;i<node.getChildCount();i++)if(scrollNativeSettings(node.getChild(i)))return true;return false;
    }
    private boolean toolboxConnected(Class<?> keep,android.content.Context c){
        try{
            java.util.Set<?> bound=(java.util.Set<?>)invokeKeepAlive(keep,"boundSnapshot",new Class<?>[]{android.content.Context.class},c);
            return bound!=null&&bound.contains(TOOLBOX_SERVICE);
        }catch(Exception e){return false;}
    }
    private void openToolboxSyntheticSource()throws Exception{
        if(smartPanelVisible())leaveSmartPanel();
        require(!shell("am start -W -n za.co.tebza.smartfixture/.Source --ez secure false").contains("Error:"),"Synthetic source start failed");
        awaitHandoffText("TEBZA TEST");
        SystemClock.sleep(400);
    }
    private void awaitToolboxTarget(Class<?> keep,android.content.Context c)throws Exception{
        awaitRadio("Android reports exact Toolbox SmartSelectActivity resumed",()->{
            try{String tasks=shell("dumpsys activity activities");
                for(String line:tasks.split("\n"))if((line.contains("mResumedActivity")||line.contains("topResumedActivity"))&&line.contains(TOOLBOX)&&line.contains("SmartSelectActivity"))return true;
                return false;
            }catch(Exception e){return false;}
        },35000);
        require(a11yContains(TOOLBOX_SERVICE,KEEPER)&&toolboxConnected(keep,c),"Exact target opened without connected service");
        String report=c.getSharedPreferences("enable_rule_last_run",0).getString(TOOLBOX,"");
        org.json.JSONObject q=new org.json.JSONObject(report);
        require(q.optInt("accessibilityVerified")==1&&q.optInt("failures")==0&&!q.optBoolean("cancelled"),"Exact scoped rule was not verified: "+report);
    }
    private void assertToolboxRegion(Class<?> keep,android.content.Context c)throws Exception{
        awaitToolboxTarget(keep,c);
        // The standalone native Toolbox test waits 8 seconds without a
        // competing UIAutomation tree request while its one-shot screenshot
        // is in progress. Observe the same boundary in the joint test.
        SystemClock.sleep(8500);
        status("Toolbox actual post-capture UI: "+summarize(ui.getRootInActiveWindow(),0));
        try{awaitRadio("Real Toolbox native region selector",()->containsHandoffText(ui.getRootInActiveWindow(),"Screen region selector",0)&&containsHandoffText(ui.getRootInActiveWindow(),"Read text",0),12000);}
        catch(AssertionError error){
            status("Toolbox selector root: "+summarize(ui.getRootInActiveWindow(),0));
            try{status("Toolbox active windows: "+shell("dumpsys window windows").replace('\n','|').replaceAll("(?s).*?(mCurrentFocus=[^|]*).*","$1"));}catch(Exception ignored){}
            try{android.accessibilityservice.AccessibilityServiceInfo info=ui.getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;ui.setServiceInfo(info);
                for(android.view.accessibility.AccessibilityWindowInfo w:ui.getWindows()){AccessibilityNodeInfo node=w.getRoot();status("Toolbox diagnostic window type="+w.getType()+" active="+w.isActive()+" focus="+w.isFocused()+" : "+summarize(node,0));if(node!=null)node.recycle();w.recycle();}
            }catch(Exception ignored){}
            throw error;
        }
        require(a11yContains(TOOLBOX_SERVICE,KEEPER)&&toolboxConnected(keep,c),"Actual Toolbox service not connected at region selector");
        // Source fixture is deliberately non-secure and contains two exact
        // colors. Explicitly opt into screenshots of the Toolbox result
        // only; this setting never alters another app's protection.
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();
        AccessibilityNodeInfo toggle=lookup(root,TOOLBOX,"Allow screenshots of results",false);
        require(toggle!=null,"Toolbox own-result screenshot preference unavailable");
        if(!toggle.isChecked()){
            require(foreignClick(TOOLBOX,"Allow screenshots of results"),"Could not opt into synthetic result screenshot");
            SystemClock.sleep(1000);
        }
        android.graphics.Bitmap bm=ui.takeScreenshot();require(bm!=null,"Synthetic result screenshot not available after opt-in");
        int red=0,green=0;for(int y=0;y<bm.getHeight();y+=2)for(int x=0;x<bm.getWidth();x+=2){int p=bm.getPixel(x,y);if((p&0xffffff)==0xe31841)red++;if((p&0xffffff)==0x16a168)green++;}
        bm.recycle();require(red>100&&green>100,"Native selector did not contain original synthetic source pixels: "+red+"/"+green);
        status("PASS: actual Toolbox Smart Select native selector contains the prior synthetic source pixels.");
        require(foreignClick(TOOLBOX,"Close"),"Could not close actual Smart Select selector");
        SystemClock.sleep(300);
    }
    private void verifyFailedDurableToolboxSave(android.content.Context c,Class<?> rules,Class<?> keep,String old)throws Exception{
        // Fault-inject only the test fixture pref editor's first commit.
        // The real writer sees a false result after an in-memory mutation;
        // its rollback must restore the previous confirmed exact rule.
        SharedPreferences real=c.getSharedPreferences("launch_enable_rules",0);
        AtomicBoolean failedCommit=new AtomicBoolean();
        SharedPreferences wrapped=(SharedPreferences)java.lang.reflect.Proxy.newProxyInstance(
                SharedPreferences.class.getClassLoader(),new Class<?>[]{SharedPreferences.class},(proxy,method,args)->{
            if(!"edit".equals(method.getName()))return method.invoke(real,args);
            SharedPreferences.Editor target=real.edit();
            return java.lang.reflect.Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),new Class<?>[]{SharedPreferences.Editor.class},(editor,m,a)->{
                if("commit".equals(m.getName())&&failedCommit.compareAndSet(false,true)){target.apply();return false;}
                Object result=m.invoke(target,a);return result==target?editor:result;
            });
        });
        android.content.Context fake=new android.content.ContextWrapper(c){
            @Override public SharedPreferences getSharedPreferences(String name,int mode){return "launch_enable_rules".equals(name)?wrapped:super.getSharedPreferences(name,mode);}
        };
        Class<?> rule=c.getClassLoader().loadClass(EDGE+".AccessibilityDemand$Rule");
        String signer=(String)invokeKeepAlive(keep,"signer",new Class<?>[]{android.content.Context.class,String.class},c,TOOLBOX);
        java.lang.reflect.Constructor<?> ctor=rule.getDeclaredConstructor(String.class,String.class,boolean.class,String.class,String.class);ctor.setAccessible(true);
        Object off=ctor.newInstance(TOOLBOX_SERVICE,signer,false,"shortcut:select_text_on_screen",signer);
        require(Boolean.FALSE.equals(invokeKeepAlive(rules,"saveIfUnchanged",new Class<?>[]{android.content.Context.class,String.class,String.class,List.class,boolean.class,List.class},fake,TOOLBOX,old,Collections.emptyList(),false,Collections.singletonList(off))),"Fault-injected failed disk commit reported success");
        require(failedCommit.get()&&old.equals(real.getString(TOOLBOX,"")),"Failed commit did not restore the previous confirmed rule");
        status("PASS: simulated disk commit failure restores previous confirmed rule and reports false, no service action executed.");
    }
    private void editActualToolboxRule(android.content.Context c,int mode,boolean remove)throws Exception{
        Activity ruleUi=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".EnableRulesActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Method pick=ruleUi.getClass().getDeclaredMethod("pick",String.class);pick.setAccessible(true);
        java.lang.reflect.Field dialogField=ruleUi.getClass().getDeclaredField("dialog");dialogField.setAccessible(true);
        runOnMainSync(()->{try{pick.invoke(ruleUi,TOOLBOX);}catch(Exception e){throw new AssertionError(e);}});
        awaitRadio("Actual Toolbox rule editor visible",()->{try{AtomicBoolean ok=new AtomicBoolean();runOnMainSync(()->{try{Object x=dialogField.get(ruleUi);ok.set(x instanceof android.app.AlertDialog&&((android.app.AlertDialog)x).isShowing());}catch(Exception ignored){}});return ok.get();}catch(Exception e){return false;}},12000);
        if(remove){require(tapDialogButton(android.R.id.button3,"Remove rule"),"Actual remove rule button missing");}
        else{
            String raw=c.getSharedPreferences("launch_enable_rules",0).getString(TOOLBOX,"");
            String button="Accessibility actions ("+(raw.isEmpty()?0:1)+")";
            require(tapText(button),"Actual Toolbox accessibility action picker missing");
            awaitRadio("Exact Toolbox action and published route spinners",()->{
                AtomicBoolean actionChosen=new AtomicBoolean(),scopeChosen=new AtomicBoolean();
                runOnMainSync(()->{
                    for(View window:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                        java.util.ArrayDeque<View> queue=new java.util.ArrayDeque<>();queue.add(window);
                        while(!queue.isEmpty()){
                            View view=queue.removeFirst();
                            if(view instanceof android.widget.Spinner){
                                android.widget.Spinner spinner=(android.widget.Spinner)view;
                                android.widget.SpinnerAdapter adapter=spinner.getAdapter();
                                if(adapter==null)continue;
                                if(adapter.getCount()==3&&"Enable accessibility".equals(String.valueOf(adapter.getItem(1)))){spinner.setSelection(mode);actionChosen.set(true);}
                                else if(("Trigger exact route for "+TOOLBOX_SERVICE).equals(String.valueOf(spinner.getContentDescription()))){
                                    for(int i=0;i<adapter.getCount();i++)if(String.valueOf(adapter.getItem(i)).contains("(shortcut:select_text_on_screen)")){spinner.setSelection(i);scopeChosen.set(true);break;}
                                }
                            }
                            if(view instanceof ViewGroup){ViewGroup g=(ViewGroup)view;for(int j=0;j<g.getChildCount();j++)queue.add(g.getChildAt(j));}
                        }
                    }
                });
                return actionChosen.get()&&scopeChosen.get();
            },12000);
            require(tapDialogButton(android.R.id.button1,"Done"),"Actual exact action picker Done missing");
            require(tapDialogButton(android.R.id.button1,"Save rule"),"Actual rule Save missing");
        }
        // Only the successful durable save/remove dismisses this editor.
        awaitRadio("Actual rule editor dismissed after durable confirmation",()->{
            AtomicBoolean closed=new AtomicBoolean();runOnMainSync(()->{try{Object x=dialogField.get(ruleUi);closed.set(x==null||!((android.app.AlertDialog)x).isShowing());}catch(Exception ignored){}});return closed.get();
        },16000);
        String raw=c.getSharedPreferences("launch_enable_rules",0).getString(TOOLBOX,"");
        require(remove?raw.isEmpty():raw.startsWith("@access "+(mode==1?"on ":"off ")+TOOLBOX_SERVICE)&&raw.endsWith("c2hvcnRjdXQ6c2VsZWN0X3RleHRfb25fc2NyZWVu"),"Actual confirmed rule did not match requested exact action: "+raw);
        runOnMainSync(ruleUi::finish);
    }
    private void verifyAccessibilityToolbox()throws Exception{
        android.content.Context c=getTargetContext();Class<?> ctx=android.content.Context.class;
        ClassLoader cl=c.getClassLoader();Class<?> keep=cl.loadClass(EDGE+".AccessibilityKeepAlive");
        Class<?> rule=cl.loadClass(EDGE+".AccessibilityDemand$Rule"),rules=cl.loadClass(EDGE+".EnableRules");
        Class<?> freezer=cl.loadClass(EDGE+".AutoFreeze"),sessionType=cl.loadClass(EDGE+".ShizukuRecents");
        SharedPreferences kp=c.getSharedPreferences("accessibility_keep_alive",0),dp=c.getSharedPreferences("accessibility_demand",0);
        if("recents".equals(accessibilityToolboxPhase)){
            require(dp.contains("scope-only:"+TOOLBOX_SERVICE)&&kp.getString("s:"+TOOLBOX_SERVICE,"").endsWith("|1"),"Original user-consented scoped policy not retained across test process");
            require(c.getSharedPreferences("launch_enable_rules",0).getString(TOOLBOX,"").contains("@access on "+TOOLBOX_SERVICE),"Exact saved rule lost");
            awaitRadio("Prior confirmed Toolbox connection after test UiAutomation reconnect",()->a11yContains(TOOLBOX_SERVICE,KEEPER)&&toolboxConnected(keep,c),25000);
            openSmartPanel();leaveSmartPanel(); // real production sidebar entry and monitor
            awaitRadio("Toolbox Keep Alive monitoring restored on normal panel start",()->keepDiagnostic(keep,c).contains("Continuous observation registered: true"),12000);
            Set<String> other=a11yAllowed();
            verifyToolboxTimerRecents(c,keep,freezer,kp,c.getSharedPreferences("auto_freeze",0),other,true);
            return;
        }
        require(!a11yContains(TOOLBOX_SERVICE),"Toolbox native accessibility was granted before explicit test-owner UI authorization");
        Set<String> other=a11yAllowed();
        shell("am start -W -a android.settings.ACCESSIBILITY_SETTINGS");
        awaitRadio("Actual native Toolbox accessibility service listing",()->{
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            if(lookup(root,"com.android.settings",TOOLBOX_LABEL,false)!=null||lookup(root,"com.android.settings","Tebza Toolbox",false)!=null)return true;
            scrollNativeSettings(root);return false;
        },20000);
        require(foreignClick("com.android.settings",TOOLBOX_LABEL)||foreignClick("com.android.settings","Tebza Toolbox"),"Native service detail did not open");
        awaitRadio("Native Toolbox use-service switch",()->lookup(ui.getRootInActiveWindow(),"com.android.settings","Use "+TOOLBOX_LABEL,false)!=null||lookup(ui.getRootInActiveWindow(),"com.android.settings","Use service",false)!=null,15000);
        require(foreignClick("com.android.settings","Use "+TOOLBOX_LABEL)||foreignClick("com.android.settings","Use service"),"Could not turn on exact native service switch");
        awaitRadio("Native confirmation dialog",()->lookup(ui.getRootInActiveWindow(),"com.android.settings","Allow",false)!=null,15000);
        require(foreignClick("com.android.settings","Allow"),"Native service authorization not explicitly accepted");
        awaitRadio("Actual native Toolbox authorization and bind",()->a11yContains(TOOLBOX_SERVICE)&&toolboxConnected(keep,c),20000);
        status("PASS: actual Toolbox Smart Select first authorized using Android Settings consent UI.");
        // Do not send asynchronous HOME immediately before starting EdgeSwitch:
        // the launcher transition can overtake the fresh Activity and make
        // Instrumentation wait forever. Start directly above native Settings.
        SystemClock.sleep(500);
        status("Toolbox fixture: opening EdgeSwitch settings after native consent.");
        Activity a=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".AccessibilityKeepAliveActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        status("Toolbox fixture: fresh EdgeSwitch settings Activity returned.");
        java.lang.reflect.Field search=a.getClass().getDeclaredField("search");search.setAccessible(true);
        runOnMainSync(()->{try{((android.widget.EditText)search.get(a)).setText("Toolbox Smart Select");}catch(Exception e){throw new AssertionError(e);}});
        awaitRadio("Toolbox Keep Alive consent and controls",()->hasActualView(a,TOOLBOX_LABEL)&&hasActualView(a,"Allow on-demand controls for "+TOOLBOX_LABEL),20000);
        runOnMainSync(()->{java.util.ArrayDeque<View> queue=new java.util.ArrayDeque<>();queue.add(a.getWindow().getDecorView());
            while(!queue.isEmpty()){View v=queue.removeFirst();if(v instanceof android.widget.Switch&&"Accessibility Keep Alive".contentEquals(((android.widget.Switch)v).getText())){((android.widget.Switch)v).setChecked(true);break;}
                if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)queue.add(g.getChildAt(i));}}
        });
        actualClick(a,TOOLBOX_LABEL);require(tapConsent(),"Toolbox Keep Alive consent absent");
        awaitRadio("Toolbox selected armed",()->kp.getString("s:"+TOOLBOX_SERVICE,"").endsWith("|1"),12000);
        awaitDemandUiIdle(a);
        actualClick(a,"Allow on-demand controls for "+TOOLBOX_LABEL);require(tapConsent(),"Toolbox exact demand consent absent");
        awaitRadio("Toolbox exact on-demand grant",()->dp.contains("grant:"+TOOLBOX_SERVICE),12000);awaitDemandUiIdle(a);
        actualClick(a,"Revoke "+TOOLBOX_LABEL+" when actually frozen");require(tapConsent(),"Toolbox revoke-on-freeze consent absent");
        awaitRadio("Toolbox revoke-on-freeze configured",()->dp.contains("suspend:"+TOOLBOX_SERVICE),12000);awaitDemandUiIdle(a);
        actualClick(a,"Restore "+TOOLBOX_LABEL+" only through matching exact rules");require(tapConsent(),"Toolbox exact scope consent absent");
        awaitRadio("Toolbox exact scope configured",()->dp.contains("scope-only:"+TOOLBOX_SERVICE),12000);awaitDemandUiIdle(a);
        actualClick(a,"Restart "+TOOLBOX_LABEL+" once if disconnected after verified thaw");require(tapConsent(),"Toolbox one-time verified-thaw restart consent absent");
        awaitRadio("Toolbox one-time restart opted in",()->kp.contains("restart:"+TOOLBOX_SERVICE),12000);awaitDemandUiIdle(a);
        String signer=dp.getString("grant:"+TOOLBOX_SERVICE,"");
        Class<?> demand=cl.loadClass(EDGE+".AccessibilityDemand");
        List<?> routeChoices=(List<?>)invokeKeepAlive(demand,"routes",new Class<?>[]{ctx,String.class},c,TOOLBOX);
        boolean found=false;for(Object item:routeChoices){java.lang.reflect.Field route=item.getClass().getDeclaredField("route");route.setAccessible(true);if("shortcut:select_text_on_screen".equals(route.get(item)))found=true;}
        require(found,"Actual published Toolbox shortcut absent from EdgeSwitch's exact-rule route picker");
        require(Boolean.TRUE.equals(invokeKeepAlive(rules,"save",new Class<?>[]{ctx,String.class,List.class,boolean.class,List.class},c,FIXTURE,Collections.singletonList(BROWSER),false,Collections.emptyList())),"Unrelated ordinary helper rule save failed");
        editActualToolboxRule(c,1,false);
        status("PASS: selected exact real Toolbox shortcut in actual EdgeSwitch editor, saved and waited for durable UI confirmation.");
        runOnMainSync(a::finish);
        SharedPreferences fp=c.getSharedPreferences("auto_freeze",0);
        fp.edit().putString("freeze_provider","SHIZUKU").putBoolean("freezer_root_fallback",false).putStringSet("apps",Collections.singleton(TOOLBOX))
                .putBoolean("skip_foreground_apps",false).putBoolean("skip_active_notifications",false).putBoolean("skip_charging",false).commit();
        if("configure".equals(accessibilityToolboxPhase)){
            // Finish instrumentation BEFORE any freeze/thaw or capture. The
            // next shell-only phase uses actual published freezer/panel
            // entry points with normal UiAutomation-disconnected interaction.
            fp.edit().putBoolean("lock_freezer_entry",false).putInt("delay",1).commit();
            prefs.edit().putBoolean("compact_panel",false).putBoolean("simple_panel",false).putBoolean("keyboard_on_launch",false)
                    .putBoolean("enable_shizuku",true).putInt("tab",1).putInt("recent_limit",100).putBoolean("live_recents_enabled",false).commit();
            shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
            require(a11yContains(TOOLBOX_SERVICE)&&toolboxConnected(keep,c),"Configured Toolbox already disconnected");
            status("PASS: actual native Toolbox consent and exact scoped rule configured; finish instrumentation before normal freeze and capture.");
            return;
        }
        java.lang.reflect.Constructor<?> constructor=sessionType.getDeclaredConstructor(ctx,String.class);constructor.setAccessible(true);
        java.lang.reflect.Method manual=freezer.getDeclaredMethod("manual",ctx,String.class,boolean.class,boolean.class,sessionType);manual.setAccessible(true);
        Object session=constructor.newInstance(c,"actual_toolbox_scope");
        try{
            java.lang.reflect.Method live=sessionType.getDeclaredMethod("connected",long.class);live.setAccessible(true);
            require(Boolean.TRUE.equals(live.invoke(session,25000L)),"Real Toolbox engine unavailable");
            awaitRadio("Toolbox observer armed",()->keepDiagnostic(keep,c).contains("Continuous observation registered: true"),12000);
            require(Boolean.TRUE.equals(manual.invoke(null,c,TOOLBOX,true,false,session)),"Actual Toolbox first freeze failed");
            awaitRadio("Toolbox genuinely frozen and selected actual service revoked",()->packageDisabled(TOOLBOX)&&!a11yContains(TOOLBOX_SERVICE),20000);
            awaitRadio("Actual scoped Toolbox proof transferred",()->kp.getString("s:"+TOOLBOX_SERVICE,"").endsWith("|0"),15000);
            prefs.edit().putBoolean("compact_panel",false).putBoolean("simple_panel",false).putBoolean("keyboard_on_launch",false).putBoolean("enable_shizuku",true).putInt("tab",1).putInt("recent_limit",100).putBoolean("live_recents_enabled",false).commit();
            shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
            tapPublishedResult("Calculator","shortcut:"+TOOLBOX+":calculator");
            awaitRadio("Actual ordinary Toolbox utility launched",()->containsHandoffText(ui.getRootInActiveWindow(),"Calculator",0)&&!packageDisabled(TOOLBOX),20000);
            require(!a11yContains(TOOLBOX_SERVICE),"Unrelated actual Toolbox utility obtained scoped accessibility");
            status("PASS: actual unrelated Toolbox Calculator shortcut thawed without restoring selected service.");
            openToolboxSyntheticSource();
            openSmartPanel();setSearch("Smart Select");
            awaitRadio("Smart Select exact search key",()->resultKeys().contains(TOOLBOX_ROUTE),22000);
            setSearch("Select Text");
            awaitRadio("Select Text exact search key",()->resultKeys().contains(TOOLBOX_ROUTE),22000);
            tapExactResult(TOOLBOX_ROUTE);
            if("search".equals(accessibilityToolboxPhase)){
                awaitToolboxTarget(keep,c);
                awaitRadio("Actual exact Toolbox Recents saved",()->prefs.getString("recent","").contains(TOOLBOX_ROUTE),12000);
                awaitRadio("Actual Toolbox observer rearmed",()->kp.getString("s:"+TOOLBOX_SERVICE,"").endsWith("|1")&&keepDiagnostic(keep,c).contains("Continuous observation registered: true"),12000);
                // End only this test process so the standalone shell
                // UiAutomation can examine the protected result UI.
                status("PASS: actual Toolbox scoped search connected and exact native target resumed; shell result verification next.");
                return;
            }
            try{assertToolboxRegion(keep,c);}
            catch(AssertionError blocked){status("ACTUAL TOOLBOX RULE DIAGNOSTIC "+c.getSharedPreferences("enable_rule_last_run",0).getString(TOOLBOX,"")+" | "+keepDiagnostic(keep,c).replace('\n','|'));throw blocked;}
            awaitRadio("Actual exact Toolbox Recents saved",()->prefs.getString("recent","").contains(TOOLBOX_ROUTE),12000);
            awaitRadio("Actual Toolbox observer rearmed",()->kp.getString("s:"+TOOLBOX_SERVICE,"").endsWith("|1")&&keepDiagnostic(keep,c).contains("Continuous observation registered: true"),12000);
            verifyToolboxTimerRecents(c,keep,freezer,kp,fp,other,false);
        }finally{((AutoCloseable)session).close();}
    }
    private void verifyToolboxTimerRecents(android.content.Context c,Class<?> keep,Class<?> freezer,SharedPreferences kp,SharedPreferences fp,Set<String> other,boolean split)throws Exception{
            // Actual screen-off receiver, test clock accelerated only.
            java.lang.reflect.Field token=freezer.getDeclaredField("ARMED"),busy=freezer.getDeclaredField("busy"),running=c.getClassLoader().loadClass(EDGE+".SidebarService").getDeclaredField("running");
            token.setAccessible(true);busy.setAccessible(true);running.setAccessible(true);
            java.util.concurrent.atomic.AtomicLong armed=(java.util.concurrent.atomic.AtomicLong)token.get(null);
            android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);boolean prior=running.getBoolean(null);
            try{
                fp.edit().putInt("delay",1).commit();armed.set(-1);shell("input keyevent KEYCODE_SLEEP");
                awaitRadio("Screen off for real Toolbox Auto Freeze",()->!power.isInteractive(),6000);running.setBoolean(null,true);
                long now=SystemClock.elapsedRealtime();require(now>61000,"Emulator uptime too short");armed.set(now-61000);
                c.sendBroadcast(new Intent(EDGE+".AUTO_FREEZE").setComponent(new ComponentName(c,freezer)));
                awaitRadio("Real Toolbox timed freeze and service revoke",()->packageDisabled(TOOLBOX)&&!a11yContains(TOOLBOX_SERVICE),35000);
            }finally{armed.set(-1);running.setBoolean(null,prior);fp.edit().putInt("delay",0).commit();shell("input keyevent KEYCODE_WAKEUP");shell("wm dismiss-keyguard");awaitRadio("Screen awake",power::isInteractive,8000);}
            awaitRadio("Real scheduled scope proof transferred",()->kp.getString("s:"+TOOLBOX_SERVICE,"").endsWith("|0"),15000);
            openToolboxSyntheticSource();openSmartPanel();setSearch("");settleSearchKeyboard();
            awaitRadio("Real Toolbox exact recent row",()->resultKeys().contains(TOOLBOX_ROUTE),22000);
            tapExactResult(TOOLBOX_ROUTE);
            if(split){
                awaitToolboxTarget(keep,c);
                require(!packageDisabled(TOOLBOX)&&a11yAllowed().containsAll(other),"Actual Toolbox Recents restore changed unrelated services");
                status("PASS: actual Toolbox timed revoke and exact frozen Recents rebind/target; shell result verification next.");
                return;
            }
            try{assertToolboxRegion(keep,c);}
            catch(AssertionError blocked){status("ACTUAL TOOLBOX RULE DIAGNOSTIC "+c.getSharedPreferences("enable_rule_last_run",0).getString(TOOLBOX,"")+" | "+keepDiagnostic(keep,c).replace('\n','|'));throw blocked;}
            require(!packageDisabled(TOOLBOX)&&a11yAllowed().containsAll(other),"Actual Toolbox Recents restore changed unrelated services");
            status("PASS: actual Toolbox search aliases, exact service-scoped launch, timed revoke, and exact frozen Recents route.");
    }
    /** Native demand controls: real rendered consent, actual settings and
     * AccessibilityService callbacks. Shell writes below represent synthetic
     * owner changes only on the disposable emulator. */
    private void verifyAccessibilityDemand()throws Exception{
        android.content.Context c=getTargetContext();Class<?> ctx=android.content.Context.class;
        ClassLoader cl=c.getClassLoader();Class<?> keep=cl.loadClass(EDGE+".AccessibilityKeepAlive");
        Class<?> demand=cl.loadClass(EDGE+".AccessibilityDemand"),rule=cl.loadClass(EDGE+".AccessibilityDemand$Rule");
        Class<?> freezer=cl.loadClass(EDGE+".AutoFreeze"),sessionType=cl.loadClass(EDGE+".ShizukuRecents");
        SharedPreferences kp=c.getSharedPreferences("accessibility_keep_alive",0),dp=c.getSharedPreferences("accessibility_demand",0);
        require(dp.getAll().isEmpty(),"On-demand controls did not default off");
        awaitRadio("Synthetic native services bound",()->a11yContains(FIRST,SECOND,KEEPER,OTHER),15000);
        Activity a=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".AccessibilityKeepAliveActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Field search=a.getClass().getDeclaredField("search");search.setAccessible(true);
        runOnMainSync(()->{try{((android.widget.EditText)search.get(a)).setText("First test");}catch(Exception e){throw new AssertionError(e);}});
        awaitRadio("First service controls",()->hasActualView(a,"First test service")&&hasActualView(a,"Allow on-demand controls for First test service"),15000);
        runOnMainSync(()->{java.util.ArrayDeque<View> queue=new java.util.ArrayDeque<>();queue.add(a.getWindow().getDecorView());
            while(!queue.isEmpty()){View v=queue.removeFirst();if(v instanceof android.widget.Switch&&"Accessibility Keep Alive".contentEquals(((android.widget.Switch)v).getText())){((android.widget.Switch)v).setChecked(true);break;}
                if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)queue.add(g.getChildAt(i));}}
        });
        require(kp.getBoolean("master",false),"Master was not enabled from UI");
        if(coldDemandTest||legacyWarmDemand)awaitDemandUiIdle(a);
        actualClick(a,"First test service");require((coldDemandTest||legacyWarmDemand)?tapDialogButton(android.R.id.button1,"Allow"):tapConsent(),"Missing Keep Alive consent");
        awaitRadio("Selected and armed",()->kp.getString("s:"+FIRST,"").endsWith("|1"),12000);
        awaitRadio("On-demand grant control",()->hasActualView(a,"Allow on-demand controls for First test service"),12000);
        if(coldDemandTest||legacyWarmDemand)awaitDemandUiIdle(a);
        actualClick(a,"Allow on-demand controls for First test service");require((coldDemandTest||legacyWarmDemand)?tapDialogButton(android.R.id.button1,"Allow"):tapConsent(),"Missing demand consent");
        awaitRadio("Exact grant recorded",()->dp.contains("grant:"+FIRST),12000);
        awaitDemandUiIdle(a);
        String signer=dp.getString("grant:"+FIRST,"");
        require(!dp.contains("grant:"+SECOND)&&!dp.contains("grant:"+OTHER),"Other services opted in");
        int initial=serviceConnections(FIRST);
        awaitRadio("Direct disable control",()->hasActualView(a,"Disable accessibility now: First test service"),12000);
        String coldShell="",coldMain="",previousManager="";
        if(coldDemandTest){
            coldShell=shell("pidof edgeswitch_engine_server").trim();coldMain=String.valueOf(android.os.Process.myPid());
            previousManager=shell("pidof "+EDGE+":engine").trim();
            require(coldShell.matches("[0-9]+"),"Authorized shell missing before real accessibility action");
            if(previousManager.matches("[0-9]+")){
                require("0".equals(shell("su 0 id -u").trim()),"Disposable emulator cannot isolate manager process death");
                shell("su 0 kill -9 "+previousManager);
            }
            long expiry=SystemClock.elapsedRealtime()+15000;
            while(!shell("pidof "+EDGE+":engine").trim().isEmpty()&&SystemClock.elapsedRealtime()<expiry)SystemClock.sleep(100);
            require(shell("pidof "+EDGE+":engine").trim().isEmpty(),"Manager not actually cold before direct accessibility action");
            require(coldMain.equals(shell("pidof "+EDGE).trim())&&coldShell.equals(shell("pidof edgeswitch_engine_server").trim()),"Test killed main or authorized shell");
            status("COLD actual accessibility settings: only isolated manager removed, existing main/shell alive.");
        }
        actualClick(a,"Disable accessibility now: First test service");require(tapDialogButton(android.R.id.button1,"Disable"),"Missing exact stop confirmation");
        awaitRadio("Actually stopped selected service",()->!a11yContains(FIRST)&&a11yContains(SECOND,OTHER,KEEPER),16000);
        if(coldDemandTest||legacyWarmDemand)awaitRadio("Exact selected service unbound",()->{try{java.util.Set<?> bound=(java.util.Set<?>)invokeKeepAlive(keep,"boundSnapshot",new Class<?>[]{ctx},c);return bound!=null&&!bound.contains(FIRST)&&bound.containsAll(java.util.Arrays.asList(SECOND,OTHER,KEEPER));}catch(Exception e){return false;}},45000);
        awaitRadio("Keep Alive intentionally paused",()->kp.getString("s:"+FIRST,"").endsWith("|0"),10000);
        invokeKeepAlive(keep,"verifyNow",new Class<?>[]{ctx},c);
        require(!a11yContains(FIRST)&&!packageDisabled(A11Y),"Keep Alive regranted explicit stop or changed package");
        awaitDemandUiIdle(a);
        awaitRadio("Direct enable control",()->hasActualView(a,"Enable accessibility now: First test service"),12000);
        actualClick(a,"Enable accessibility now: First test service");require(tapDialogButton(android.R.id.button1,"Enable"),"Missing exact start confirmation");
        if(coldDemandTest||legacyWarmDemand){
            try{
                awaitRadio("Exact native settings re-enabled",()->a11yContains(FIRST,SECOND,OTHER,KEEPER),25000);
                awaitRadio("Actual native rebound and new callback",()->{try{java.util.Set<?> bound=(java.util.Set<?>)invokeKeepAlive(keep,"boundSnapshot",new Class<?>[]{ctx},c);return bound!=null&&bound.containsAll(java.util.Arrays.asList(FIRST,SECOND,OTHER,KEEPER))&&serviceConnections(FIRST)>initial;}catch(Exception e){return false;}},45000);
            }catch(AssertionError blocked){status("Legacy exact rebind diagnostics: "+keepDiagnostic(keep,c)+"\nNative settings: "+shell("settings get secure enabled_accessibility_services")+"\n"+shell("dumpsys accessibility"));throw blocked;}
        }else awaitRadio("Actual service re-enabled",()->a11yContains(FIRST,SECOND,OTHER,KEEPER)&&serviceConnections(FIRST)>initial,16000);
        awaitRadio("Selected service rearmed",()->kp.getString("s:"+FIRST,"").endsWith("|1"),12000);
        awaitDemandUiIdle(a);
        status("PASS: actual on-demand stop/start UI, exact prior consent, unrelated services intact and real rebind.");
        if(legacyWarmDemand){status("PASS: legacy warm direct exact service rebind.");return;}
        if(coldDemandTest){
            String nowManager=shell("pidof "+EDGE+":engine").trim();
            require(nowManager.matches("[0-9]+")&&(previousManager.isEmpty()||!nowManager.equals(previousManager)),"Cold manager did not recreate for actual user action");
            require(coldMain.equals(shell("pidof "+EDGE).trim())&&coldShell.equals(shell("pidof edgeswitch_engine_server").trim()),"Cold action replaced main or authorized shell");
            status("PASS: actual authorized cold manager direct service UI; genuine disable and rebind with unrelated services preserved.");
            return;
        }

        Class<?> rules=cl.loadClass(EDGE+".EnableRules");
        java.lang.reflect.Constructor<?> rc=rule.getDeclaredConstructor(String.class,String.class,boolean.class);rc.setAccessible(true);
        Object off=rc.newInstance(FIRST,signer,false),on=rc.newInstance(FIRST,signer,true);
        Object ungranted=rc.newInstance(SECOND,signer,true);
        Object denied=invokeKeepAlive(demand,"execute",new Class<?>[]{ctx,rule,java.util.function.BooleanSupplier.class},c,ungranted,(java.util.function.BooleanSupplier)()->true);
        require(denied!=null&&a11yContains(FIRST,SECOND,KEEPER),"No-consent action accepted");
        Object wrong=rc.newInstance(FIRST,String.join("",Collections.nCopies(64,"0")),false);
        require(invokeKeepAlive(demand,"execute",new Class<?>[]{ctx,rule,java.util.function.BooleanSupplier.class},c,wrong,(java.util.function.BooleanSupplier)()->true)!=null,"wrong signer accepted");

        Activity ruleUi=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".EnableRulesActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        require(Boolean.TRUE.equals(invokeKeepAlive(rules,"save",new Class<?>[]{ctx,String.class,List.class,boolean.class,List.class},c,FIXTURE,Collections.emptyList(),false,Collections.singletonList(off))),"Accessibility-only rule save failed");
        runOnMainSync(()->{try{java.lang.reflect.Method render=ruleUi.getClass().getDeclaredMethod("render");render.setAccessible(true);render.invoke(ruleUi);}catch(Exception e){throw new AssertionError(e);}});
        awaitRadio("Accessibility rule shown",()->hasActualView(ruleUi,"Disable accessibility: "+FIRST),15000);
        actualClick(ruleUi,"Test rule");require(tapDialogButton(android.R.id.button1,"Run test"),"Rule confirmation missing");
        awaitRadio("Real stop rule complete",()->!a11yContains(FIRST)&&a11yContains(SECOND,OTHER,KEEPER),16000);
        awaitRadio("Rule report finished",()->{try{return new org.json.JSONObject(c.getSharedPreferences("enable_rule_last_run",0).getString(FIXTURE,"{}")).optInt("accessibilityVerified")==1;}catch(Exception e){return false;}},16000);
        require(!packageDisabled(A11Y),"Rule disabled package instead of service");
        // Edit the saved rule through the real nested accessibility-action
        // dialog; changing the Spinner is an actual UI selection, not a
        // synthetic preference write.
        require(checkRuleView(ruleUi,"Edit rule: Edge Test App · "+FIXTURE,true),"Could not open rule editor");
        require(tapText("Accessibility actions (1)"),"Accessibility actions picker missing");
        awaitRadio("Exact service spinner",()->{
            AtomicBoolean chosen=new AtomicBoolean();
            runOnMainSync(()->{
                for(View window:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                    java.util.ArrayDeque<View> queue=new java.util.ArrayDeque<>();queue.add(window);
                    while(!queue.isEmpty()){
                        View view=queue.removeFirst();
                        if(view instanceof android.widget.Spinner){
                            android.widget.Spinner spinner=(android.widget.Spinner)view;
                            if(spinner.getAdapter()!=null&&spinner.getAdapter().getCount()==3&&"Enable accessibility".equals(String.valueOf(spinner.getAdapter().getItem(1)))){
                                spinner.setSelection(1);chosen.set(true);return;
                            }
                        }
                        if(view instanceof ViewGroup){ViewGroup g=(ViewGroup)view;for(int j=0;j<g.getChildCount();j++)queue.add(g.getChildAt(j));}
                    }
                }
            });
            return chosen.get();
        },12000);
        require(tapDialogButton(android.R.id.button1,"Done"),"Accessibility picker Done missing");
        require(tapDialogButton(android.R.id.button1,"Save rule"),"Rule save button missing");
        awaitRadio("Rule editor saved actual enable action",()->c.getSharedPreferences("launch_enable_rules",0).getString(FIXTURE,"").contains("@access on "+FIRST),12000);
        awaitRadio("Start rule shown",()->hasActualView(ruleUi,"Enable accessibility: "+FIRST),12000);
        int ruleBefore=serviceConnections(FIRST);
        actualClick(ruleUi,"Test rule");require(tapDialogButton(android.R.id.button1,"Run test"),"Rule confirmation missing");
        awaitRadio("Real start rule completed",()->a11yContains(FIRST,SECOND,OTHER,KEEPER)&&serviceConnections(FIRST)>ruleBefore,18000);
        status("PASS: real accessibility-only enable/disable rules executed per service without opening or freezing the helper.");
        runOnMainSync(ruleUi::finish);
        c.getSharedPreferences("launch_enable_rules",0).edit().remove(FIXTURE).commit();

        // Restore actual native selected-service UI after rule completion.
        awaitRadio("Freeze-revoke opt-in visible",()->hasActualView(a,"Revoke First test service when actually frozen"),12000);
        actualClick(a,"Revoke First test service when actually frozen");require(tapConsent(),"Missing exact freeze revoke consent");
        awaitRadio("Freeze revoke opt-in saved",()->dp.contains("suspend:"+FIRST),12000);
        awaitDemandUiIdle(a);
        String restartLabel="Restart First test service once if disconnected after verified thaw";
        awaitRadio("Exact verified-thaw restart opt-in visible",()->hasActualView(a,restartLabel),12000);
        actualClick(a,restartLabel);require(tapConsent(),"Optional exact one-time restart consent missing");
        awaitRadio("One restart selected",()->kp.contains("restart:"+FIRST),12000);
        awaitDemandUiIdle(a);
        // Existing same-task Activity must finish before a fresh
        // Instrumentation.startActivitySync; Android can otherwise return
        // START_DELIVERED_TO_TOP and Instrumentation waits indefinitely.
        runOnMainSync(a::finish);
        awaitRadio("First Keep Alive settings instance finished",a::isFinishing,8000);
        status("Demand fixture: exact revoke configured, first UI finished.");
        SharedPreferences fp=c.getSharedPreferences("auto_freeze",0);
        fp.edit().putString("freeze_provider","SHIZUKU").putBoolean("freezer_root_fallback",false)
                .putStringSet("apps",Collections.singleton(A11Y)).putBoolean("skip_foreground_apps",false)
                .putBoolean("skip_active_notifications",true).putBoolean("skip_charging",false).commit();
        java.lang.reflect.Constructor<?> ctor=sessionType.getDeclaredConstructor(ctx,String.class);ctor.setAccessible(true);
        java.lang.reflect.Method manual=freezer.getDeclaredMethod("manual",ctx,String.class,boolean.class,boolean.class,sessionType);manual.setAccessible(true);
        Object session=ctor.newInstance(c,"accessibility_demand_fixture");
        try{
            java.lang.reflect.Method connected=sessionType.getDeclaredMethod("connected",long.class);connected.setAccessible(true);
            require(Boolean.TRUE.equals(connected.invoke(session,25000L)),"Fixture authorized engine unavailable");
            if(android.os.Build.VERSION.SDK_INT>=33)shell("pm grant "+A11Y+" android.permission.POST_NOTIFICATIONS");
            require(!shell("am start -W -n "+A11Y+"/.FixtureActivity --es fixture_notification post").contains("Error:"),"Fixture notification failed");
            awaitRadio("Active notification",()->{try{return shell("cmd notification list").contains(A11Y);}catch(Exception e){return false;}},8000);
            autoFreezeAccessibility(c,freezer,keep,"Protected by an active notification.",false);
            require(!packageDisabled(A11Y)&&a11yContains(FIRST,SECOND,KEEPER),"Notification exception was overridden by revoke");
            require(!shell("am start -W -n "+A11Y+"/.FixtureActivity --es fixture_notification cancel").contains("Error:"),"Cancel fixture notification failed");
            awaitRadio("Notification cleared",()->{try{return !shell("cmd notification list").contains(A11Y);}catch(Exception e){return false;}},8000);
            // Simulate monitor not initialized in the fresh freezer process.
            // The actual screen-off receiver, exception logic and PM freeze are
            // unchanged; no authorization or proof is injected by the fixture.
            java.lang.reflect.Method stopObserver=keep.getDeclaredMethod("stopObserver");stopObserver.setAccessible(true);
            java.lang.reflect.Field observerReady=keep.getDeclaredField("observerReady");observerReady.setAccessible(true);
            runOnMainSync(()->{try{stopObserver.invoke(null);}catch(Exception e){throw new IllegalStateException(e);}});
            require(!observerReady.getBoolean(null)&&a11yContains(FIRST,KEEPER),"Cold observation fixture must retain prior native grant without monitor");
            autoFreezeAccessibility(c,freezer,keep,"Auto Freeze confirmed that this app was frozen.",true);
            require(observerReady.getBoolean(null),"Actual automatic freezer did not reinitialize selected-service observation");
            status("PASS: actual Auto Freeze enters with monitor initially stopped, observes prior native authorization and starts it before selected freeze (simulated cold monitor state).");
            awaitRadio("Actually frozen and selected service revoked",()->packageDisabled(A11Y)&&!a11yContains(FIRST)&&a11yContains(KEEPER),16000);
            Set<String> afterFreeze=a11yAllowed();
            require(invokeKeepAlive(demand,"execute",new Class<?>[]{ctx,rule,java.util.function.BooleanSupplier.class},c,on,(java.util.function.BooleanSupplier)()->true)!=null&&packageDisabled(A11Y),"Demand start woke frozen package");
            status("PASS: real Auto Freeze honors active-notification exception and revokes only opted selected service on confirmed freeze.");
            require(Boolean.TRUE.equals(manual.invoke(null,c,A11Y,false,false,session)),"Real thaw failed");
            awaitRadio("Verified thaw re-authorized",()->!packageDisabled(A11Y)&&a11yContains(FIRST,KEEPER),25000);
            require(a11yAllowed().contains(SECOND)==afterFreeze.contains(SECOND)&&a11yAllowed().contains(OTHER)==afterFreeze.contains(OTHER),"Unselected service rewritten on thaw");
            status("PASS: verified lifecycle restoration after actual thaw, unrelated and unselected authorizations preserved.");
        }finally{((AutoCloseable)session).close();}
        // The accessibility fixture publishes two real tools with distinct
        // IDs that share the same app and Activity. Opt into demand-only
        // restoration and expect unrelated thaw to leave this service off.
        status("Demand fixture: open a fresh scope-only settings instance.");
        Activity scopeUi=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".AccessibilityKeepAliveActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Field scopeSearch=scopeUi.getClass().getDeclaredField("search");scopeSearch.setAccessible(true);
        runOnMainSync(()->{try{((android.widget.EditText)scopeSearch.get(scopeUi)).setText("First test");}catch(Exception e){throw new AssertionError(e);}});
        String scopeLabel="Restore First test service only through matching exact rules";
        awaitRadio("Scope-only recovery control",()->hasActualView(scopeUi,scopeLabel),15000);
        actualClick(scopeUi,scopeLabel);require(tapConsent(),"Missing scoped-only recovery consent");
        awaitRadio("Exact scope-only consent saved",()->dp.contains("scope-only:"+FIRST),12000);
        awaitDemandUiIdle(scopeUi);
        java.lang.reflect.Constructor<?> scoped=rule.getDeclaredConstructor(String.class,String.class,boolean.class,String.class,String.class);scoped.setAccessible(true);
        Object exactRule=scoped.newInstance(FIRST,signer,true,"shortcut:smart-select",signer);
        require(!Boolean.TRUE.equals(invokeKeepAlive(rules,"save",new Class<?>[]{ctx,String.class,List.class,boolean.class,List.class},c,A11Y,Collections.emptyList(),false,Collections.singletonList(on))),"Unscoped enable saved despite scoped-only consent");
        require(Boolean.TRUE.equals(invokeKeepAlive(rules,"save",new Class<?>[]{ctx,String.class,List.class,boolean.class,List.class},c,A11Y,Collections.emptyList(),false,Collections.singletonList(exactRule))),"Exact shortcut rule save failed");
        runOnMainSync(scopeUi::finish);
        status("Demand fixture: scope and exact route saved; starting actual frozen search tests.");
        Object scopedSession=ctor.newInstance(c,"scoped_accessibility_fixture");
        try{
            java.lang.reflect.Method live=sessionType.getDeclaredMethod("connected",long.class);live.setAccessible(true);
            require(Boolean.TRUE.equals(live.invoke(scopedSession,25000L)),"Scope fixture provider unavailable");
            awaitRadio("Selected monitor active before scoped freeze",()->keepDiagnostic(keep,c).contains("Continuous observation registered: true"),12000);
            require(Boolean.TRUE.equals(manual.invoke(null,c,A11Y,true,false,scopedSession)),"Scoped freeze failed");
            awaitRadio("Scoped service revoked and package frozen",()->packageDisabled(A11Y)&&!a11yContains(FIRST)&&a11yContains(KEEPER),18000);
            awaitRadio("Scoped-only proof transferred and not armed",()->kp.getString("s:"+FIRST,"").endsWith("|0"),12000);
            shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
            prefs.edit().putBoolean("compact_panel",false).putBoolean("simple_panel",false).putBoolean("keyboard_on_launch",false)
                    .putBoolean("enable_shizuku",true).putInt("tab",1).putInt("recent_limit",100).putBoolean("live_recents_enabled",false).commit();
            tapPublishedResult("Ordinary tool fixture","shortcut:"+A11Y+":ordinary-tool");
            awaitHandoffText("Ordinary tool fixture opened · service disconnected");
            require(!packageDisabled(A11Y)&&!a11yContains(FIRST),"Unrelated tool thaw restored scoped service");
            SystemClock.sleep(1200);
            require(!a11yContains(FIRST),"Delayed Keep Alive incorrectly restored scoped service for unrelated tool");
            status("PASS: actual unrelated publisher shortcut thawed app without granting Smart Select accessibility.");
            leaveSmartPanel();
            int bindsBefore=serviceConnections(FIRST);
            tapPublishedResult("Smart Select fixture","shortcut:"+A11Y+":smart-select");
            try{awaitHandoffText("Smart Select fixture opened · service connected");}
            catch(AssertionError blocked){status("SCOPED RULE DIAGNOSTIC "+c.getSharedPreferences("enable_rule_last_run",0).getString(A11Y,"")+" | "+keepDiagnostic(keep,c).replace('\n','|'));throw blocked;}
            require(a11yContains(FIRST,KEEPER)&&serviceConnections(FIRST)>bindsBefore,"Scoped search launch did not bind selected service before opening");
            status("PASS: exact published Smart Select search launch restored selected service before target activity opened.");
            leaveSmartPanel();
            awaitRadio("Recent exact shortcut recorded",()->prefs.getString("recent","").contains("shortcut:"+A11Y+":smart-select"),12000);
            awaitRadio("Scoped monitor rearmed after search",()->kp.getString("s:"+FIRST,"").endsWith("|1")&&keepDiagnostic(keep,c).contains("Continuous observation registered: true"),12000);
            require(Boolean.TRUE.equals(manual.invoke(null,c,A11Y,true,false,scopedSession)),"Second scoped freeze failed");
            awaitRadio("Second scoped freeze revoked service",()->packageDisabled(A11Y)&&!a11yContains(FIRST),18000);
            awaitRadio("Second scoped proof transferred",()->kp.getString("s:"+FIRST,"").endsWith("|0"),12000);
            openSmartPanel();setSearch("");settleSearchKeyboard();
            awaitRadio("Actual recent Smart Select row",()->resultKeys().contains("shortcut:"+A11Y+":smart-select"),20000);
            int recentBefore=serviceConnections(FIRST);
            tapExactResult("shortcut:"+A11Y+":smart-select");
            try{awaitHandoffText("Smart Select fixture opened · service connected");}
            catch(AssertionError blocked){status("SCOPED RULE DIAGNOSTIC "+c.getSharedPreferences("enable_rule_last_run",0).getString(A11Y,"")+" | "+keepDiagnostic(keep,c).replace('\n','|'));throw blocked;}
            require(!packageDisabled(A11Y)&&a11yContains(FIRST,KEEPER)&&serviceConnections(FIRST)>recentBefore,
                    "Frozen scoped Recents launch did not follow thaw → bind → open");
            status("PASS: actual frozen exact scoped shortcut in Recents thawed and bound before launch.");
            leaveSmartPanel();
        }finally{((AutoCloseable)scopedSession).close();c.getSharedPreferences("launch_enable_rules",0).edit().remove(A11Y).commit();}
        // Return to ordinary Keep Alive scope for subsequent native revocation
        // and sole-service safety cases.
        Activity resetScope=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".AccessibilityKeepAliveActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Field resetSearch=resetScope.getClass().getDeclaredField("search");resetSearch.setAccessible(true);
        runOnMainSync(()->{try{((android.widget.EditText)resetSearch.get(resetScope)).setText("First test");}catch(Exception e){throw new AssertionError(e);}});
        awaitRadio("Disable explicit scope-only option",()->hasActualView(resetScope,scopeLabel),12000);
        actualClick(resetScope,scopeLabel);
        awaitRadio("Ordinary scope restored",()->!dp.contains("scope-only:"+FIRST),12000);
        runOnMainSync(resetScope::finish);

        // Model an actual Android user revocation while enabled. No trusted
        // EdgeSwitch stop proof exists; previous consent alone is insufficient.
        List<String> retain=new ArrayList<>();
        for(String raw:shell("settings get secure enabled_accessibility_services").trim().split(":")){
            ComponentName id=ComponentName.unflattenFromString(raw);if(id!=null&&!FIRST.equals(id.flattenToString()))retain.add(raw);}
        shell("settings put secure enabled_accessibility_services "+String.join(":",retain));
        awaitRadio("Native stop observed",()->!a11yContains(FIRST)&&kp.getString("s:"+FIRST,"").endsWith("|0"),10000);
        require(invokeKeepAlive(demand,"execute",new Class<?>[]{ctx,rule,java.util.function.BooleanSupplier.class},c,on,(java.util.function.BooleanSupplier)()->true)!=null&&!a11yContains(FIRST),"Native revoke overwritten");
        status("PASS: separate native user revocation not overwritten by prior on-demand consent.");

        // Sole-service case: disposable emulator synthetic Android owner
        // consent. Capture actual framework global behavior, never force it
        // from production code. A ROM may refuse reconnection, which must be
        // disclosed rather than claimed as a pass.
        shell("settings put secure enabled_accessibility_services "+FIRST);shell("settings put secure accessibility_enabled 1");
        awaitRadio("Sole authorized service",()->{try{return a11yAllowed().equals(Collections.singleton(FIRST));}catch(Exception e){return false;}},10000);
        Object stopped=invokeKeepAlive(demand,"execute",new Class<?>[]{ctx,rule,java.util.function.BooleanSupplier.class},c,off,(java.util.function.BooleanSupplier)()->true);
        awaitRadio("Sole service removed",()->!a11yContains(FIRST),12000);
        String globalAfterStop=shell("settings get secure accessibility_enabled").trim();
        status("SOLE SERVICE: actual Android global after exact stop="+globalAfterStop+"; outcome="+stopped);
        Object started=invokeKeepAlive(demand,"execute",new Class<?>[]{ctx,rule,java.util.function.BooleanSupplier.class},c,on,(java.util.function.BooleanSupplier)()->true);
        String globalAfterStart=shell("settings get secure accessibility_enabled").trim();
        status("SOLE SERVICE: actual Android global after on-demand enable="+globalAfterStart+"; outcome="+started);
        awaitRadio("Sole authorized service restored or safe refusal",()->{try{return a11yAllowed().isEmpty()||a11yAllowed().equals(Collections.singleton(FIRST));}catch(Exception e){return false;}},12000);
        require(!a11yContains(SECOND)&&!a11yContains(KEEPER),"Sole-service action re-enabled unrelated authorization");
        if(started==null&&a11yContains(FIRST)&&"1".equals(globalAfterStart))status("PASS: sole-service stop and re-enable succeeded using Android-derived global state.");
        else status("LIMITATION: sole-service restore not confirmed on this Android framework; Android settings may be required.");
        if(started==null&&a11yContains(FIRST)&&kp.getString("s:"+FIRST,"").endsWith("|1")){
            Object lastSession=ctor.newInstance(c,"sole_freeze_a11y");
            try{
                java.lang.reflect.Method live=sessionType.getDeclaredMethod("connected",long.class);live.setAccessible(true);
                require(Boolean.TRUE.equals(live.invoke(lastSession,25000L)),"Sole freeze provider unavailable");
                require(Boolean.TRUE.equals(manual.invoke(null,c,A11Y,true,false,lastSession)),"Sole fixture freeze failed");
                awaitRadio("Sole frozen service absent",()->packageDisabled(A11Y)&&!a11yContains(FIRST),15000);
                String soleDiag=keepDiagnostic(keep,c);String soleGlobal=shell("settings get secure accessibility_enabled").trim();
                status("SOLE FREEZE: native global="+soleGlobal+" · "+soleDiag.replace('\n','|'));
                require(Boolean.TRUE.equals(manual.invoke(null,c,A11Y,false,false,lastSession)),"Sole thaw failed");
                awaitRadio("Sole fixture thawed",()->!packageDisabled(A11Y),12000);
                // If Android removed the last service itself and switched the
                // master state off, attribution is ambiguous. No global
                // switch override; report a limitation instead.
                if(soleDiag.contains("Selected exact authorizations removed after confirmed freeze.")||"1".equals(soleGlobal)){
                    try{awaitRadio("Proven sole thaw authorization",()->a11yContains(FIRST),22000);status("PASS: sole proven freeze-revoke authorization restored after real thaw.");}
                    catch(AssertionError unavailable){status("LIMITATION: sole thaw did not verify an authorization restoration on this framework.");}
                }else status("LIMITATION: Android initiated sole global-off transition; manual reauthorization is required.");
                require(!a11yContains(SECOND)&&!a11yContains(KEEPER),"Sole freeze or thaw restored unrelated authorizations");
            }finally{((AutoCloseable)lastSession).close();}
        }
        // An unavailable engine without separately authorized root must not
        // perform a native write. The synthetic fixture may support direct
        // root in root-mode; verify fallback only if the app's existing su
        // command is actually usable, never assume root-mode Shizuku proves it.
        if(rootEngineTest){
            boolean rootAvailable=false;
            try{Process proc=new ProcessBuilder("su","-c","id").redirectErrorStream(true).start();
                if(proc.waitFor(5,java.util.concurrent.TimeUnit.SECONDS)&&proc.exitValue()==0){
                    byte[] data=new byte[256];int n=proc.getInputStream().read(data);
                    rootAvailable=n>0&&new String(data,0,n).contains("uid=0");
                }
                proc.destroyForcibly();
            }catch(Exception unavailable){}
            if(rootAvailable){
                shell("settings put secure enabled_accessibility_services "+KEEPER+":"+FIRST);shell("settings put secure accessibility_enabled 1");
                awaitRadio("Root fallback fixture services present",()->a11yContains(FIRST,KEEPER),12000);
                Class<?> engine=cl.loadClass(EDGE+".EmbeddedEngineEntry");
                runOnMainSync(()->{try{java.lang.reflect.Method disable=engine.getDeclaredMethod("disable",Activity.class);disable.setAccessible(true);disable.invoke(null,a);}catch(Exception e){throw new AssertionError(e);}});
                require(tapDialogButton(android.R.id.button1,"Disable"),"Built-in engine stop consent failed");
                Class<?> shizuku=cl.loadClass(EDGE+".ShizukuEnable");
                awaitRadio("Engine genuinely unavailable",()->{try{return Boolean.FALSE.equals(invokeKeepAlive(shizuku,"allowed",new Class<?>[0]));}catch(Exception e){return false;}},25000);
                fp.edit().putBoolean("freezer_root_fallback",false).commit();prefs.edit().putBoolean("root_app_enable",false).commit();
                require(invokeKeepAlive(demand,"execute",new Class<?>[]{ctx,rule,java.util.function.BooleanSupplier.class},c,off,(java.util.function.BooleanSupplier)()->true)!=null&&a11yContains(FIRST),"No-authority action changed service");
                fp.edit().putBoolean("freezer_root_fallback",true).commit();
                Object rootOff=invokeKeepAlive(demand,"execute",new Class<?>[]{ctx,rule,java.util.function.BooleanSupplier.class},c,off,(java.util.function.BooleanSupplier)()->true);
                require(rootOff==null&&!a11yContains(FIRST)&&a11yContains(KEEPER),"Actual direct root fallback did not stop exact service: "+rootOff);
                Object rootOn=invokeKeepAlive(demand,"execute",new Class<?>[]{ctx,rule,java.util.function.BooleanSupplier.class},c,on,(java.util.function.BooleanSupplier)()->true);
                require(rootOn==null&&a11yContains(FIRST,KEEPER),"Actual direct root fallback did not start exact service: "+rootOn);
                status("PASS: actual engine unavailable, no-root refusal and opted-in direct root fallback.");
            }else status("LIMITATION: direct su unavailable to app process; root-mode Shizuku tested, not direct root fallback.");
        }
        status("PASS: selected accessibility action and confirmed-freeze safeguards.");
        runOnMainSync(a::finish);
    }

    private void verifyAccessibilityKeepAlive() throws Exception {
        android.content.Context c=getTargetContext();
        Class<?> keep=c.getClassLoader().loadClass(EDGE+".AccessibilityKeepAlive");
        Class<?> sessionClass=c.getClassLoader().loadClass(EDGE+".ShizukuRecents");
        Class<?> freezerClass=c.getClassLoader().loadClass(EDGE+".AutoFreeze");
        Class<?> ctx=android.content.Context.class;
        SharedPreferences kp=c.getSharedPreferences("accessibility_keep_alive",0);
        require(!kp.getBoolean("master",false),"Master must default off");
        awaitRadio("Synthetic accessibility authorizations",()->a11yContains(FIRST,SECOND,OTHER,KEEPER),15000);
        awaitRadio("actual initial first and second AccessibilityService bind",()->serviceConnections(FIRST)>0&&serviceConnections(SECOND)>0,20000);
        if(accessibilityRuleTest){
            // Fixture-specific authorization of the actual ForegroundEnableService
            // after instrumentation starts, before any production consent/proof.
            // Pre-instrumentation authorization could leave the instrumented
            // EdgeSwitch process marked stopped and not connected.
            String own=EDGE+"/.ForegroundEnableService";
            String existing=shell("settings get secure enabled_accessibility_services").trim();
            if(!a11yAllowed().contains(EDGE+"/"+EDGE+".ForegroundEnableService"))
                shell("settings put secure enabled_accessibility_services "+existing+":"+own);
            shell("settings put secure accessibility_enabled 1");
            Class<?> f=c.getClassLoader().loadClass(EDGE+".ForegroundEnableService");
            java.lang.reflect.Field connection=f.getDeclaredField("connected");connection.setAccessible(true);
            awaitRadio("real foreground service connected before selecting helpers",()->{
                try{return connection.get(null)!=null;}catch(Exception e){return false;}
            },25000);
            require(a11yContains(FIRST,SECOND,OTHER,KEEPER),"Foreground authorization setup removed target consent");
        }
        SharedPreferences keepFreezer=c.getSharedPreferences("auto_freeze",0);
        java.util.Set<String> exactSelection=java.util.Collections.singleton(A11Y);
        keepFreezer.edit().putString("freeze_provider","SHIZUKU").putBoolean("freezer_root_fallback",false).putStringSet("apps",exactSelection).commit();
        // Native settings screen and real app search/consent controls.
        Activity a=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".AccessibilityKeepAliveActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Field search=a.getClass().getDeclaredField("search");search.setAccessible(true);
        runOnMainSync(()->{
            try{((android.widget.EditText)search.get(a)).setText("Keep Alive Test App");}
            catch(Exception e){throw new AssertionError(e);}
        });
        awaitRadio("visible test service catalogue",()->hasActualView(a,"First test service")&&hasActualView(a,"Second test service"),15000);
        require(Boolean.TRUE.equals(invokeKeepAlive(keep,"declared",new Class<?>[]{ctx,String.class},c,SECOND)),"Non-exported Android-recognized service not verified");
        require(Boolean.FALSE.equals(invokeKeepAlive(keep,"declared",new Class<?>[]{ctx,String.class},c,A11Y+"/"+A11Y+".NotDeclared")),"Permission-only service without accessibility declaration accepted");
        require(Boolean.FALSE.equals(invokeKeepAlive(keep,"declared",new Class<?>[]{ctx,String.class},c,A11Y+"/"+A11Y+".NoPermission")),"Service without required bind permission accepted");
        status("PASS: real Android-connected non-exported Second service visible and selectable; malformed service declarations rejected.");
        if(!kp.getBoolean("master",false)){
            runOnMainSync(()->{
                ViewGroup root=(ViewGroup)a.getWindow().getDecorView();
                java.util.ArrayDeque<View> stack=new java.util.ArrayDeque<>();stack.add(root);
                while(!stack.isEmpty()){
                    View v=stack.removeFirst();if(v instanceof android.widget.Switch&&"Accessibility Keep Alive".contentEquals(((android.widget.Switch)v).getText())){
                        ((android.widget.Switch)v).setChecked(true);break;}
                    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)stack.add(g.getChildAt(i));}
                }
            });
        }
        require(kp.getBoolean("master",false),"Master UI not enabled");
        actualClick(a,"First test service");require(tapConsent(),"First exact consent missing");
        awaitRadio("first consent persisted",()->kp.contains("s:"+FIRST)&&kp.getString("s:"+FIRST,"").endsWith("|1"),12000);
        awaitRadio("catalogue reloaded",()->hasActualView(a,"First test service"),12000);
        actualClick(a,"Second test service");require(tapConsent(),"Second exact consent missing");
        awaitRadio("second consent persisted",()->kp.contains("s:"+SECOND)&&kp.getString("s:"+SECOND,"").endsWith("|1"),12000);
        require(!kp.contains("s:"+OTHER),"Unselected service was enrolled");
        if(accessibilityRestartTest){
            require(!kp.contains("restart:"+FIRST)&&!kp.contains("restart:"+SECOND),"Restart must default off per-service");
            String label="Restart First test service once if disconnected after verified thaw";
            awaitRadio("actual selected restart control",()->hasActualView(a,label),12000);
            actualClick(a,label);require(tapConsent(),"Selected restart consent missing");
            awaitRadio("selected exact restart consent",()->kp.contains("restart:"+FIRST),12000);
            require(!kp.contains("restart:"+SECOND),"Unselected restart enabled");
            status("PASS: actual rendered per-service restart consent default off and enabled only for First.");
        }
        SystemClock.sleep(800);
        require(a11yContains(FIRST,SECOND,OTHER,KEEPER),"Selecting changed Android authorization");
        require(keepFreezer.getStringSet("apps",java.util.Collections.emptySet()).equals(exactSelection),"Keep Alive changed selected freezer list");
        if(accessibilityManualUiTest){
            // Genuine app-initiated loss of authorization while package stays enabled.
            // Android does not identify whether a service self-disable is intentional.
            String oldRaw=shell("settings get secure enabled_accessibility_services").trim();
            require(!shell("am start -W -n "+A11Y+"/.FixtureActivity --es fixture_notification disable_self").contains("Error:"),"Fixture self-disable launch failed");
            // Some emulator instances leave the fixture authorization enabled
            // without a connected service instance. Do not claim self-disable
            // succeeded in that case; independently model explicit native
            // owner revocation while package remains enabled.
            try{
                awaitRadio("actual self-deactivation while app enabled",()->!a11yContains(FIRST)&&!packageDisabled(A11Y),5000);
                status("GENUINE synthetic service self-disable observed.");
            }catch(AssertionError notConnected){
                ArrayList<String> keepRaw=new ArrayList<>();
                for(String entry:oldRaw.split(":")){
                    ComponentName component=ComponentName.unflattenFromString(entry);
                    if(component!=null&&!FIRST.equals(component.flattenToString()))keepRaw.add(entry);
                }
                require(!packageDisabled(A11Y),"Fixture unexpectedly frozen");
                shell("settings put secure enabled_accessibility_services "+String.join(":",keepRaw));
                awaitRadio("actual controlled native revocation while package enabled",()->!a11yContains(FIRST)&&!packageDisabled(A11Y),10000);
                status("FIXTURE LIMIT: self-disable did not remove authorization; tested controlled native owner revocation instead.");
            }
            awaitRadio("missing authorization disarmed rather than regranted",()->kp.getString("s:"+FIRST,"").endsWith("|0"),12000);
            require(!a11yContains(FIRST)&&a11yContains(SECOND,KEEPER),"Ambiguous loss regranted or unrelated authorization changed");
            status("PASS: native authorization loss while app enabled is not silently reauthorized.");
            // Model explicit owner Android authorization again, then actual Resume.
            shell("settings put secure enabled_accessibility_services "+oldRaw);
            awaitRadio("owner fixture authorization restored",()->a11yContains(FIRST,SECOND,KEEPER),12000);
            require(kp.getString("s:"+FIRST,"").endsWith("|0"),"Unarmed service was silently armed without explicit Resume");
            actualClick(a,"Refresh services and verify now");
            awaitRadio("Resume service action visible",()->hasActualView(a,"Resume First test service"),12000);
            actualClick(a,"Resume First test service");require(tapConsent(),"Explicit Resume consent missing");
            awaitRadio("rearmed after user authorization and Resume",()->kp.getString("s:"+FIRST,"").endsWith("|1"),12000);
            status("PASS: actual user Resume re-arms a previously paused service after native authorization.");
        }
        // Disable unrelated report persistence for the automatic route. The copy
        // diagnostics must still record the selected service's real decision.
        if(accessibilityAutoFreezeTest){
            prefs.edit().putBoolean("freeze_controls_reasons",false).commit();
            keepFreezer.edit().putBoolean("skip_foreground_apps",false).putBoolean("skip_active_notifications",true)
                .putBoolean("skip_charging",false).remove("last_freeze_decisions").commit();
        }
        java.lang.reflect.Constructor<?> ctor=sessionClass.getDeclaredConstructor(ctx,String.class);ctor.setAccessible(true);
        java.lang.reflect.Method manual=freezerClass.getDeclaredMethod("manual",ctx,String.class,boolean.class,boolean.class,sessionClass);manual.setAccessible(true);
        Object session=ctor.newInstance(c,"keep_alive_fixture");
        try {
            java.lang.reflect.Method connected=sessionClass.getDeclaredMethod("connected",long.class);connected.setAccessible(true);
            require(Boolean.TRUE.equals(connected.invoke(session,25000L)),"Already authorized Shizuku fixture session not connected");
            int firstBefore=serviceConnections(FIRST),secondBefore=serviceConnections(SECOND);
            if(accessibilityAutoFreezeTest){
                // Independent real notification exception is not a Keep Alive exclusion.
                if(android.os.Build.VERSION.SDK_INT>=33)shell("pm grant "+A11Y+" android.permission.POST_NOTIFICATIONS");
                require(!shell("am start -W -n "+A11Y+"/.FixtureActivity --es fixture_notification post").contains("Error:"),"Fixture notification post failed");
                awaitRadio("synthetic app active notification",()->{try{return shell("cmd notification list").contains(A11Y);}catch(Exception e){return false;}},8000);
                autoFreezeAccessibility(c,freezerClass,keep,"Protected by an active notification.",false);
                require(a11yContains(FIRST,SECOND,KEEPER),"Independent exception lost authorizations");
                require(!shell("am start -W -n "+A11Y+"/.FixtureActivity --es fixture_notification cancel").contains("Error:"),"Fixture notification cancel failed");
                awaitRadio("fixture notification removed",()->{try{return !shell("cmd notification list").contains(A11Y);}catch(Exception e){return false;}},8000);
                autoFreezeAccessibility(c,freezerClass,keep,"Auto Freeze confirmed that this app was frozen.",true);
                require(!keepFreezer.contains("last_freeze_decisions"),"General disabled reason report was written");
                require(keepFreezer.getBoolean("skip_active_notifications",false),"Keep Alive changed independent notification protection");
                require(keepDiagnostic(keep,c).contains("Last automatic freeze:"),"Selected local Auto Freeze diagnostic absent");
            }else if(accessibilityManualUiTest){
                freezeAccessibilityFromUi(c);
                awaitRadio("confirmed manual decision diagnostic",()->keepDiagnostic(keep,c).contains("Manual freeze confirmed."),8000);
            }else require(Boolean.TRUE.equals(manual.invoke(null,c,A11Y,true,false,session)),"Actual EdgeSwitch freeze failed");
            require(keepFreezer.getStringSet("apps",java.util.Collections.emptySet()).equals(exactSelection),"Freeze modified the selected list");
            awaitRadio("fixture frozen",()->packageDisabled(A11Y),12000);
            if(accessibilityStagedLossTest&&a11yContains(FIRST,SECOND)){
                // Synthetic Android14 test-only model of staggered native
                // package-disable cleanup, while actual package is frozen.
                // This never claims Android14 itself removed the services.
                String before=shell("settings get secure enabled_accessibility_services").trim();
                ArrayList<String> first=new ArrayList<>(),second=new ArrayList<>();
                for(String entry:before.split(":")){
                    ComponentName n=ComponentName.unflattenFromString(entry);
                    if(n==null||FIRST.equals(n.flattenToString()))continue;
                    first.add(entry);if(!SECOND.equals(n.flattenToString()))second.add(entry);
                }
                shell("settings put secure enabled_accessibility_services "+String.join(":",first));
                awaitRadio("first target-only loss collected",()->keepDiagnostic(keep,c).contains("1 of 2 selected prior service(s)"),2500);
                shell("settings put secure enabled_accessibility_services "+String.join(":",second));
                awaitRadio("second staggered target-only loss collected",()->keepDiagnostic(keep,c).contains("2 of 2 selected prior service(s)"),2500);
                require(packageDisabled(A11Y)&&!a11yContains(FIRST)&&!a11yContains(SECOND)&&a11yContains(OTHER,KEEPER),
                        "Synthetic staggered removal changed unrelated service or thawed target");
                status("PASS: actual verified frozen package accepted synthetic two-step selected authorization loss, preserved other authorizations, without waking package.");
            }else if(accessibilityStagedLossTest)
                status("Native freeze already removed selected authorization; no artificial staged removal applied.");
            else SystemClock.sleep(1900);
            Set<String> frozen=a11yAllowed();
            require(frozen.contains(KEEPER),"Unrelated authorization changed on freeze");
            require(packageDisabled(A11Y),"Keep Alive woke frozen app");
            status("Frozen fixture prior-authorized selected count "+((frozen.contains(FIRST)?1:0)+(frozen.contains(SECOND)?1:0)));
            status("Frozen selected fixture diagnostics: "+keepDiagnostic(keep,c).replace('\n','|'));
            if(accessibilityRuleTest){
                // Actual external foreground accessibility event, not a direct
                // call to thaw/restore or launch of the helper itself.
                c.getSharedPreferences("sidebar",0).edit().putBoolean("enable_shizuku",true).commit();
                prefs.edit().putBoolean("enable_shizuku",true).commit();
                c.getSharedPreferences("launch_enable_rules",0).edit().putString(FIXTURE,A11Y).commit();
                c.getSharedPreferences("enable_rule_last_run",0).edit().remove(FIXTURE).commit();
                Class<?> foreground=c.getClassLoader().loadClass(EDGE+".ForegroundEnableService");
                java.lang.reflect.Field service=foreground.getDeclaredField("connected");service.setAccessible(true);
                java.lang.reflect.Field watched=foreground.getDeclaredField("targets");watched.setAccessible(true);
                awaitRadio("real foreground-enable service connected and watching owner",()->{
                    try{Object live=service.get(null);return live!=null&&((java.util.List<?>)watched.get(live)).contains(FIXTURE);}
                    catch(Exception e){return false;}
                },15000);
                shell("pm enable --user 0 "+FIXTURE);
                shell("am force-stop "+FIXTURE);
                require(!shell("am start -W -n "+FIXTURE+"/.FixtureActivity").contains("Error:"),"External rule owner launch failed");
                awaitRadio("actual external rule enabled helper",()->!packageDisabled(A11Y),35000);
                awaitRadio("actual detection report verified helper",()->{
                    try{org.json.JSONObject r=new org.json.JSONObject(c.getSharedPreferences("enable_rule_last_run",0).getString(FIXTURE,"{}"));
                    return "App-launch detection".equals(r.optString("source"))&&r.optInt("failures")==0&&!r.optBoolean("cancelled");}
                    catch(Exception e){return false;}
                },12000);
                status("Actual external detection report: "+c.getSharedPreferences("enable_rule_last_run",0).getString(FIXTURE,"{}"));
                String actual=shell("dumpsys activity activities");
                require(!actual.contains(A11Y+"/.FixtureActivity"),"Rule opened its helper rather than only enabling it");
                status("PASS: external launch detection enabled only the frozen accessibility helper; did not open its launcher.");
            }else require(Boolean.TRUE.equals(manual.invoke(null,c,A11Y,false,false,session)),"Actual EdgeSwitch defrost failed");
            awaitRadio("fixture thawed",()->!packageDisabled(A11Y),12000);
            if(frozen.contains(FIRST)&&frozen.contains(SECOND)){
                require(a11yContains(FIRST,SECOND,KEEPER),"Retained OS authorization unexpectedly lost");
                status("PASS: AOSP retained selected authorization while disabled; thaw left it intact (no artificial loss or rewrite).");
            }else{
                try{awaitRadio("selected prior authorizations restored",()->a11yContains(FIRST,SECOND,KEEPER),22000);}
                catch(AssertionError failed){
                    try{
                        String diagnosis=(String)invokeKeepAlive(keep,"diagnostics",new Class<?>[]{ctx},c);
                        status("RECOVERY FAILURE DIAGNOSTICS (SYNTHETIC): "+diagnosis.replace('\n','|'));
                        status("SYNTHETIC native settings authorization: "+shell("settings get secure enabled_accessibility_services").trim());
                        status("SYNTHETIC restricted AppOps: "+shell("appops get "+A11Y+" ACCESS_RESTRICTED_SETTINGS").trim());
                    }catch(Exception absent){status("Recovery diagnostics unavailable: "+absent.getClass().getSimpleName());}
                    throw failed;
                }
                require(a11yAllowed().contains(OTHER)==frozen.contains(OTHER),"Unselected service authorization rewritten");
                status("PASS: real freeze-caused selected authorization loss restored after thaw; unrelated and unselected state unchanged.");
            }
            if(accessibilityRestartRevokedTest){
                // Model an explicit native user revoke after the proven restore,
                // before the one-shot timer fires. This is disposable AOSP only.
                String raw=shell("settings get secure enabled_accessibility_services").trim();
                ArrayList<String> remain=new ArrayList<>();
                for(String token:raw.split(":")){
                    ComponentName component=ComponentName.unflattenFromString(token);
                    if(component!=null&&!FIRST.equals(component.flattenToString()))remain.add(token);
                }
                shell("settings put secure enabled_accessibility_services "+String.join(":",remain));
                awaitRadio("explicit user revoke before restart disarms",()->!a11yContains(FIRST)&&kp.getString("s:"+FIRST,"").endsWith("|0"),10000);
                SystemClock.sleep(8000);
                require(!a11yContains(FIRST)&&a11yContains(SECOND,KEEPER)&&!packageDisabled(A11Y),"Pending restart overwrote explicit user revocation");
                require(!keepDiagnostic(keep,c).contains("Android reports connected after restart"),"Pending restart reconnected an explicitly revoked service");
                status("PASS: pending opt-in restart respects actual native revocation after verified restoration; other service authorization unchanged.");
                status("PASS: Keep Alive real freezer lifecycle and intentional-disable safeguards.");
                return;
            }
            if(accessibilityRestartTest){
                require(!frozen.contains(FIRST),"Native Android did not lose selected authorization; fixture cannot prove real restart after recovery");
                awaitRadio("one restart actual outcome",()->{
                    String diag=keepDiagnostic(keep,c);
                    return diag.contains("Android reports connected after restart")||diag.contains("Still disconnected after one restart")||diag.contains("Already connected; no change")||diag.contains("Restart not confirmed")||diag.contains("Skipped: connection");
                },25000);
                String trace=keepDiagnostic(keep,c);
                status("ONE-SHOT RESTART DIAGNOSTICS: "+trace.replace('\n','|'));
                require(trace.contains("Android reports connected after restart"),"Did not prove actual selected-service rebind");
                require(serviceConnections(FIRST)>firstBefore,"No real new connection callback from selected service");
                Set<?> connectedAfter=(Set<?>)invokeKeepAlive(keep,"bound",new Class<?>[]{ctx},c);
                require(connectedAfter.contains(FIRST),"Android active-service list missing selected service");
                require(a11yContains(FIRST,SECOND,KEEPER)&&a11yAllowed().contains(OTHER)==frozen.contains(OTHER),"Restart changed unrelated authorization");
                require(!packageDisabled(A11Y),"Restart changed package state");
                status("PASS: one explicitly opted-in restart after real verified freeze/rule thaw produced actual service connection; other authorization unchanged.");
            }
            if(accessibilityRuleTest){
                try{
                    String diagnosis=(String)invokeKeepAlive(keep,"diagnostics",new Class<?>[]{ctx},c);
                    if(!frozen.contains(FIRST)||!frozen.contains(SECOND)){
                        awaitRadio("completed selected-service recovery trace",()->{
                            try{return ((String)invokeKeepAlive(keep,"diagnostics",new Class<?>[]{ctx},c))
                                    .contains("After / latest Android observation: authorized true");}
                            catch(Exception e){return false;}
                        },10000);
                        diagnosis=(String)invokeKeepAlive(keep,"diagnostics",new Class<?>[]{ctx},c);
                    }
                    require(diagnosis.contains(FIRST)&&diagnosis.contains(SECOND)&&!diagnosis.contains(OTHER)&&!diagnosis.contains(KEEPER),
                            "Recovery diagnostics included unrelated/unselected service identities");
                    require(diagnosis.contains("Native authorization: true")&&diagnosis.contains("Android reports connected:"),"Missing separate native authorization/connection diagnostic");
                    if(!frozen.contains(FIRST)||!frozen.contains(SECOND)){
                        require(diagnosis.contains("Last recovery provider: Built-in Shizuku")&&diagnosis.contains("Before recovery: authorized false")
                                &&diagnosis.contains("After / latest Android observation: authorized true"),"Missing actual before/after restoration trace");
                    }
                    status("SYNTHETIC SELECTED-SERVICE RECOVERY DIAGNOSTICS: "+diagnosis.replace('\n','|'));
                }catch(NoSuchMethodException baseline){status("Exact baseline has no copyable selected-service diagnostics yet.");}
            }
            long bindDeadline=SystemClock.elapsedRealtime()+8000;
            while(SystemClock.elapsedRealtime()<bindDeadline&&!(serviceConnections(FIRST)>firstBefore&&serviceConnections(SECOND)>secondBefore))SystemClock.sleep(250);
            boolean reconnected=serviceConnections(FIRST)>firstBefore&&serviceConnections(SECOND)>secondBefore;
            status("Observed new AccessibilityService callbacks without launcher: "+reconnected);
            Set<?> reported=(Set<?>)invokeKeepAlive(keep,"bound",new Class<?>[]{ctx},c);
            status("Android-reported active synthetic first/second: "+reported.contains(FIRST)+"/"+reported.contains(SECOND));
            status("Synthetic app PID after thaw: "+shell("pidof "+A11Y).trim());
            String dump=shell("dumpsys accessibility");
            for(String line:dump.split("\n"))if(line.contains("crashed")||line.contains("Crashed")||line.contains(A11Y)||line.contains("bindingServices")||line.contains("boundServices")||line.contains("suppressingAccessibilityServices"))status("A11Y STATE: "+line.trim());
            if(accessibilityRuleTest){
                require(!shell("am start -W -n "+A11Y+"/.FixtureActivity").contains("Error:"),"Manual helper launch after rule thaw failed");
                awaitRadio("manual helper launch left selected authorization intact",()->a11yContains(FIRST,SECOND,KEEPER),15000);
                status("PASS: manual helper launch after external rule did not remove or regrant selected authorizations.");
                c.getSharedPreferences("launch_enable_rules",0).edit().remove(FIXTURE).commit();
            }
            if(accessibilityRebindDiagnostic){
                status("PASS: authorization lifecycle verified; leave restored services untouched for post-UiAutomation binding check.");
                return;
            }
            verifyAccessibilityBridge(keep,sessionClass,session,c);
            // Actual shell fixture authorizations model Android user settings changes; no app code changes them.
            shell("settings put secure enabled_accessibility_services "+KEEPER+":"+SECOND);
            awaitRadio("manual disable paused",()->kp.getString("s:"+FIRST,"").endsWith("|0"),12000);
            require(!a11yContains(FIRST)&&a11yContains(SECOND,KEEPER),"Intentional disable overwritten");
            invokeKeepAlive(keep,"verifyNow",new Class<?>[]{ctx},c);
            require(!a11yContains(FIRST),"Launch/update verification regranted absent service");
            shell("pm disable-user --user 0 "+A11Y);
            awaitRadio("externally frozen fixture",()->packageDisabled(A11Y),12000);
            SystemClock.sleep(1000);
            require(packageDisabled(A11Y),"External freeze was reversed automatically");
            // Catalogue must retain disabled-app services.
            List<?> entries=(List<?>)invokeKeepAlive(keep,"catalogue",new Class<?>[]{ctx},c);
            boolean listed=false,privateListed=false;
            for(Object choice:entries){
                java.lang.reflect.Field id=choice.getClass().getDeclaredField("component");id.setAccessible(true);
                if(FIRST.equals(id.get(choice)))listed=true;
                if(SECOND.equals(id.get(choice)))privateListed=true;
            }
            require(listed&&privateListed,"Disabled exported or non-exported service missing from catalogue");
            shell("pm enable --user 0 "+A11Y);
            SystemClock.sleep(1200);
            require(!a11yContains(FIRST),"External enable regranted intentionally disabled service");
            // Remove all synthetic authorizations before global off. UiAutomation
            // may temporarily cause Android itself to report accessibility enabled.
            shell("settings delete secure enabled_accessibility_services");
            shell("settings put secure accessibility_enabled 0");
            awaitRadio("global disabled pauses second",()->kp.getString("s:"+SECOND,"").endsWith("|0"),12000);
            invokeKeepAlive(keep,"verifyNow",new Class<?>[]{ctx},c);
            require(a11yAllowed().isEmpty(),"Global disable restored absent authorizations");
            awaitRadio("all paused keep alive selections suspend passive observation",()->
                    keepDiagnostic(keep,c).contains("Continuous observation registered: false"),10000);
            status("PASS: paused Keep Alive selections remain saved without a passive observer.");
            status("Framework global setting during UiAutomation: "+shell("settings get secure accessibility_enabled").trim());
            invokeKeepAlive(keep,"master",new Class<?>[]{ctx,boolean.class},c,false);
            require(!kp.getBoolean("master",true),"Master off was ignored");
            require(!a11yContains(FIRST),"Master off restored missing permission");
            status("PASS: Keep Alive real freezer lifecycle and intentional-disable safeguards.");
        } finally {
            ((AutoCloseable)session).close();
            runOnMainSync(a::finish);
        }
    }

    private void verifyFreezeReliability() throws Exception {
        android.content.Context c=getTargetContext();
        SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        java.util.Set<String> selected=new java.util.HashSet<>(java.util.Arrays.asList(FIXTURE,BROWSER));
        freeze.edit().putStringSet("apps",selected).putString("freeze_provider","SHIZUKU")
                .putBoolean("freezer_root_fallback",false).putInt("delay",0).commit();
        shell("pm enable --user 0 "+FIXTURE);
        shell("pm enable --user 0 "+BROWSER);
        shell("wm dismiss-keyguard");
        Activity freezer=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".FreezeAppsActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            java.lang.reflect.Field search=freezer.getClass().getDeclaredField("search");
            search.setAccessible(true);
            runOnMainSync(()->{
                try{((android.widget.EditText)search.get(freezer)).setText("Edge Test App");}
                catch(Exception error){throw new AssertionError(error);}
            });
            awaitRadio("Freezer list loaded",()->containsHandoffText(ui.getRootInActiveWindow(),"Edge Test App",0),15000);
            // Real row/menu and confirmation; no shell command changes the fixture in these cycles.
            for(int i=0;i<3;i++){
                require(tapText("Edge Test App")&&tapText("Freeze"),"Manual Freeze action missing");
                long start=SystemClock.elapsedRealtime();
                require(tapText("Freeze"),"Manual Freeze confirmation missing");
                awaitRadio("manual frozen package state",()->packageDisabled(FIXTURE),35000);
                long ms=SystemClock.elapsedRealtime()-start;
                if(embeddedEngineTest)require(ms<7000,"Built-in manual freeze slow: "+ms+" ms");
                status("PASS: real manual freeze cycle "+i+" confirmed in "+ms+" ms.");
                awaitRadio("Freezer reload after manual freeze",()->containsHandoffText(ui.getRootInActiveWindow(),"Frozen",0),8000);
                require(tapText("Edge Test App")&&tapText("Defrost"),"Manual Defrost action missing");
                start=SystemClock.elapsedRealtime();
                require(tapText("Defrost"),"Manual Defrost confirmation missing");
                awaitRadio("manual defrost verified",()->!packageDisabled(FIXTURE),35000);
                ms=SystemClock.elapsedRealtime()-start;
                if(embeddedEngineTest)require(ms<7000,"Built-in manual defrost slow: "+ms+" ms");
                status("PASS: real manual defrost cycle "+i+" confirmed in "+ms+" ms.");
                awaitRadio("Freezer fixture reloaded",()->containsHandoffText(ui.getRootInActiveWindow(),"Edge Test App",0)
                        &&!containsHandoffText(ui.getRootInActiveWindow(),FIXTURE+"  ·  Frozen",0),8000);
            }
            runOnMainSync(()->{
                try{((android.widget.EditText)search.get(freezer)).setText("");}
                catch(Exception error){throw new AssertionError(error);}
            });
            require(tapText("Bulk actions")&&tapText("Freeze all checked apps"),"Bulk Freeze picker missing");
            long start=SystemClock.elapsedRealtime();
            require(tapText("Freeze 2"),"Two-app Freeze confirmation missing");
            awaitRadio("bulk both package states frozen",()->packageDisabled(FIXTURE)&&packageDisabled(BROWSER),45000);
            if(embeddedEngineTest)require(SystemClock.elapsedRealtime()-start<10000,"Built-in bulk freeze slow");
            awaitRadio("bulk report shows two confirmed changes",()->containsHandoffText(ui.getRootInActiveWindow(),"Frozen: 2",0),15000);
            require(tapText("Done"),"Bulk report Done missing");
            require(tapText("Bulk actions")&&tapText("Unfreeze all checked apps"),"Bulk Unfreeze picker missing");
            start=SystemClock.elapsedRealtime();
            require(tapText("Unfreeze 2"),"Two-app Unfreeze confirmation missing");
            awaitRadio("bulk both package states defrosted",()->!packageDisabled(FIXTURE)&&!packageDisabled(BROWSER),45000);
            if(embeddedEngineTest)require(SystemClock.elapsedRealtime()-start<10000,"Built-in bulk defrost slow");
            awaitRadio("bulk report shows two confirmed defrosts",()->containsHandoffText(ui.getRootInActiveWindow(),"Unfrozen: 2",0),15000);
            require(tapText("Done"),"Bulk unfreeze report Done missing");
            require(freeze.getStringSet("apps",java.util.Collections.emptySet()).equals(selected),"Bulk changed selection");
            status("PASS: real Freezer UI manual freeze/defrost cycles and Freeze All/Unfreeze All confirmed exact package states.");
            if(embeddedEngineTest&&!rootEngineTest)verifyBuiltInWifiProtection();
        }finally{
            runOnMainSync(freezer::finish);
            freeze.edit().remove("apps").putInt("delay",0).commit();
            shell("pm enable --user 0 "+FIXTURE);
            shell("pm enable --user 0 "+BROWSER);
        }
    }

    private void verifyBuiltInWifiProtection() throws Exception {
        android.content.Context c=getTargetContext();
        android.net.wifi.WifiManager wifi=c.getSystemService(android.net.wifi.WifiManager.class);
        android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
        shell("svc wifi enable");
        awaitRadio("Wi-Fi enabled before idle",wifi::isWifiEnabled,15000);
        Class<?> radios=c.getClassLoader().loadClass(EDGE+".SleepRadios");
        java.lang.reflect.Method get=radios.getDeclaredMethod("get",android.content.Context.class);
        java.lang.reflect.Method changed=radios.getDeclaredMethod("screenOrSleepChanged",boolean.class);
        java.lang.reflect.Field mask=radios.getDeclaredField("disableMask");
        get.setAccessible(true);changed.setAccessible(true);mask.setAccessible(true);
        Object live=get.invoke(null,c);
        prefs.edit().putInt("idle_sleep_radios",2).commit();
        try{
            shell("input keyevent KEYCODE_SLEEP");
            awaitRadio("screen off",()->!power.isInteractive(),5000);
            runOnMainSync(()->{
                try{changed.invoke(live,true);require(mask.getInt(live)==0,"Built-in Wi-Fi cut was queued");}
                catch(Exception fail){throw new AssertionError(fail);}
            });
            SystemClock.sleep(3000);
            require(wifi.isWifiEnabled(),"EdgeSwitch disabled Wi-Fi during built-in shell engine idle");
            status("PASS: built-in shell idle sleep does not queue a Wi-Fi cut or turn Wi-Fi off.");
        }finally{
            prefs.edit().remove("idle_sleep_radios").commit();
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
        }
    }

    private void verifyInstantFreeze() throws Exception {
        android.content.Context c=getTargetContext();
        SharedPreferences freeze=c.getSharedPreferences("auto_freeze",0);
        java.util.Set<String> selected=new java.util.HashSet<>(java.util.Arrays.asList(BROWSER));
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("pm enable --user 0 "+FIXTURE);
        shell("pm enable --user 0 "+BROWSER);
        freeze.edit().putStringSet("apps",selected).putString("freeze_provider","SHIZUKU")
                .putBoolean("freezer_root_fallback",false).putInt("delay",0).commit();
        try{
            leaveSmartPanel();
            openFixturePauseMenu();
            require(clickEdgeText("Freeze app"),"Instant Freeze app action missing");
            awaitRadio("selected app frozen from long press",()->{
                try{return shell("pm list packages -d").contains("package:"+FIXTURE);}
                catch(Exception ignored){return false;}
            },40000);
            require(smartPanelVisible(),"Single-app freeze opened another screen instead of retaining panel");
            require(shell("pm list packages -e").contains("package:"+BROWSER),
                    "Instant freeze changed a different app");
            require(freeze.getStringSet("apps",java.util.Collections.emptySet()).equals(selected),
                    "Instant freeze altered the scheduled selection");
            openFixturePauseMenu();
            require(!containsHandoffText(ui.getRootInActiveWindow(),"Freeze app",0),
                    "Already-frozen app still offers Freeze app");
            require(clickEdgeText("Cancel"),"Could not dismiss app menu");
            status("PASS: app long-press Freeze app immediately froze only the chosen unselected app, retained the sidebar (no Freezer list), and preserved Auto Freeze selection.");
        }finally{
            freeze.edit().remove("apps").commit();
            leaveSmartPanel();
            shell("pm enable --user 0 "+FIXTURE);
            shell("pm enable --user 0 "+BROWSER);
        }
    }

    private void runDueFreeze(android.content.Context c,SharedPreferences freeze,String report) throws Exception {
        android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
        ClassLoader loader=c.getClassLoader();
        Class<?> auto=loader.loadClass(EDGE+".AutoFreeze");
        java.lang.reflect.Field token=auto.getDeclaredField("ARMED");
        java.lang.reflect.Field running=loader.loadClass(EDGE+".SidebarService").getDeclaredField("running");
        token.setAccessible(true);
        running.setAccessible(true);
        boolean before=running.getBoolean(null);
        java.util.concurrent.atomic.AtomicLong armed=(java.util.concurrent.atomic.AtomicLong)token.get(null);
        try{
            freeze.edit().remove(report).commit();
            armed.set(-1);
            shell("input keyevent KEYCODE_SLEEP");
            awaitRadio("test screen is off",()->!power.isInteractive(),5000);
            // The persistent sidebar arms its production schedule from SCREEN_OFF.
            // Wait for that asynchronous broadcast before making its token due.
            if(before)awaitRadio("sidebar armed Auto Freeze on screen off",()->armed.get()>=0,8000);
            long now=SystemClock.elapsedRealtime();
            require(now>61_000,"Emulator uptime too short for backdating a one-minute Auto Freeze token");
            running.setBoolean(null,true);
            armed.set(now-61_000);
            c.sendBroadcast(new Intent(EDGE+".AUTO_FREEZE").setComponent(new ComponentName(c,auto)));
            awaitRadio("Auto Freeze receiver completed with a report",
                    ()->armed.get()<0&&freeze.contains(report),16000);
        }finally{
            ((java.util.concurrent.atomic.AtomicLong)token.get(null)).set(-1);
            running.setBoolean(null,before);
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
            awaitRadio("test screen awake",power::isInteractive,5000);
        }
    }

    private void verifySmartSearch() throws Exception{
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("pm disable-user --user 0 "+FIXTURE);
        shell("pm enable --user 0 "+BROWSER);
        prefs.edit().putBoolean("live_recents_enabled",true).putBoolean("live_recents_shizuku",true).commit();
        openSmartPanel();
        setSearch("frozen edge tset app");
        awaitRadio("fuzzy result limited to frozen apps",()->resultNames().contains("Edge Test App"),16000);
        setSearch("settings display");
        awaitRadio("scoped Display setting",()->{
            java.util.List<String> labels=resultNames();
            return labels.stream().anyMatch(x->x.equals("Display")||x.equals("Display settings"))
                    &&!labels.contains("Edge Test App");
        },15000);
        setSearch("edge tset app");
        awaitRadio("unscoped fuzzy retained",()->resultNames().contains("Edge Test App"),15000);
        leaveSmartPanel();
        shell("pm enable --user 0 "+FIXTURE);
        shell("am start -W -n "+FIXTURE+"/.FixtureActivity");
        awaitRadio("fixture visibly launched",()->containsHandoffText(ui.getRootInActiveWindow(),"Edge Test App opened",0),9000);
        leaveSmartPanel();
        openSmartPanel();
        setSearch("running edge test app");
        awaitRadio("genuine live task in scoped search",()->resultNames().contains("Edge Test App"),42000);
        prefs.edit().putBoolean("live_recents_enabled",false).commit();
        setSearch("running edge tset app");
        awaitRadio("Live Recents disabled gives no running results",()->!resultNames().contains("Edge Test App"),15000);
        shell("input keyevent KEYCODE_HOME");
        status("PASS: frozen fuzzy search, Settings scope, real running scope, and normal fuzzy search verified in the panel.");
    }

    private Activity rulesPage(){
        return startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".EnableRulesActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void launchFromSmartPanel(String label,String pkg) throws Exception{
        openSmartPanel();
        setSearch(label);
        awaitRadio("app in panel: "+label,()->resultNames().contains(label),15000);
        runOnMainSync(()->searchField().onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH));
        awaitRadio("foreground package: "+pkg,()->{
            try{return shell("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity'").contains(pkg);}
            catch(Exception bad){throw new AssertionError(bad);}
        },15000);
    }

    private void useSuggestionSwitch(Activity activity,boolean enabled) throws Exception {
        awaitRadio("helper suggestions switch set to "+enabled,()->{
            AtomicBoolean state=new AtomicBoolean(false);
            runOnMainSync(()->{
                TextView view=ruleView(activity.getWindow().getDecorView(),"Suggest helper rules",false);
                if(view instanceof android.widget.CompoundButton&&view.isShown()&&view.isEnabled()){
                    android.widget.CompoundButton toggle=(android.widget.CompoundButton)view;
                    if(toggle.isChecked()!=enabled)toggle.performClick();
                    state.set(toggle.isChecked()==enabled);
                }
            });
            return state.get();
        },12000);
    }

    private void verifyHelperSuggestions() throws Exception{
        android.content.Context c=getTargetContext();
        SharedPreferences learned=c.getSharedPreferences("local_helper_suggestions",0);
        SharedPreferences rules=c.getSharedPreferences("launch_enable_rules",0);
        learned.edit().clear().commit();rules.edit().remove(FIXTURE).remove(BROWSER).commit();
        shell("pm enable --user 0 "+FIXTURE);shell("pm enable --user 0 "+BROWSER);
        Activity first=rulesPage();
        useSuggestionSwitch(first,true);
        awaitRadio("helper suggestions opt-in applied",()->learned.getBoolean("opt_in",false),6000);
        runOnMainSync(first::finish);
        shell("am start -W -n "+FIXTURE+"/.FixtureActivity");
        shell("am start -W -n "+BROWSER+"/.Launcher");
        require(!learned.contains("pairs"),"App launches outside EdgeSwitch were learned");
        for(int repeat=0;repeat<3;repeat++){
            launchFromSmartPanel("Edge Test App",FIXTURE);
            launchFromSmartPanel("Fixture Text Reader",BROWSER);
        }
        require(!rules.contains(FIXTURE)&&!rules.contains(BROWSER),"An unapproved suggestion became a rule");
        shell("pm disable-user --user 0 "+BROWSER);
        Activity review=rulesPage();
        String suggestion="Review suggestion: Edge Test App → Fixture Text Reader";
        awaitHandoffText(suggestion);
        require(tapText(suggestion),"Cannot review suggested rule");
        awaitHandoffText("Suggested helper rule");
        require(tapDialogButton(android.R.id.button2,"Cancel"),"Cannot cancel suggested rule");
        require(!rules.contains(FIXTURE),"Cancel did not prevent saving");
        require(tapText(suggestion)&&tapDialogButton(android.R.id.button1,"Save rule"),"Cannot explicitly save suggested rule");
        // Android's AlertDialog dispatches its listener through a Handler after performClick.
        awaitRadio("saved rule has the exact package pair",()->BROWSER.equals(rules.getString(FIXTURE,"")),9000);
        require(shell("pm list packages -d").contains("package:"+BROWSER),"Saving the suggestion enabled the helper unexpectedly");
        useSuggestionSwitch(review,false);
        awaitRadio("opt-out cleared learned pairs",()->!learned.getBoolean("opt_in",true)&&!learned.contains("pairs"),9000);
        require(BROWSER.equals(rules.getString(FIXTURE,"")),"Opt-out incorrectly deleted an approved rule");
        runOnMainSync(review::finish);
        status("PASS: opted-in EdgeSwitch launches suggested an exact helper rule; outside launches, cancel, and opt-out had the required effects.");
    }

    private boolean useOnceTest;

    private void verifyUseOnce() throws Exception {
        String alreadyEnabled="com.android.chrome";
        android.content.Context c=getTargetContext();
        c.getSharedPreferences("use_once_session",0).edit().clear().commit();
        c.getSharedPreferences("auto_freeze",0).edit()
                .putBoolean("skip_charging",false)
                .putBoolean("skip_foreground_apps",false)
                .putBoolean("skip_active_notifications",false).commit();
        c.getSharedPreferences("launch_enable_rules",0).edit()
                .putString(FIXTURE,BROWSER+"\n"+alreadyEnabled).commit();
        shell("appops set "+EDGE+" SYSTEM_ALERT_WINDOW allow");
        shell("appops set "+EDGE+" GET_USAGE_STATS allow");
        shell("pm enable --user 0 "+alreadyEnabled);
        shell("pm disable-user --user 0 "+BROWSER);
        shell("pm disable-user --user 0 "+FIXTURE);
        require(shell("pm list packages -e").contains("package:"+alreadyEnabled),"Enabled witness was unavailable");
        require(shell("pm list packages -d").contains("package:"+BROWSER),"Use once helper did not start frozen");
        openUseOncePanel();
        require(tapText("Search apps & settings"),"Use once search field unavailable");
        shell("input text Edge%sTest%sApp");
        long until=SystemClock.elapsedRealtime()+20000;
        boolean longPressed=false;
        while(SystemClock.elapsedRealtime()<until){
            AccessibilityNodeInfo row=lookup(ui.getRootInActiveWindow(),EDGE,"Edge Test App",false);
            if(row!=null){
                android.graphics.Rect b=new android.graphics.Rect();
                row.getBoundsInScreen(b);
                if(!b.isEmpty()){
                    shell("input swipe "+b.centerX()+" "+b.centerY()+" "+b.centerX()+" "+b.centerY()+" 700");
                    longPressed=true;break;
                }
            }
            SystemClock.sleep(200);
        }
        require(longPressed&&tapText("Use once"),"Use once option not found: "+summarize(ui.getRootInActiveWindow(),0));
        assertOpened("Use once");
        SharedPreferences ownership=c.getSharedPreferences("use_once_session",0);
        require(ownership.getAll().keySet().equals(new java.util.HashSet<>(java.util.Arrays.asList(FIXTURE,BROWSER))),
                "Session must own only the owner/helper it woke: "+ownership.getAll().keySet());
        require(shell("pm list packages -e").contains("package:"+BROWSER),"Use once helper was not thawed");
        shell("input keyevent KEYCODE_HOME");
        SystemClock.sleep(1200);
        openUseOncePanel();
        // Disable starting new sessions mid-session; the existing session still must be endable.
        runOnMainSync(()->prefs.edit().putBoolean("freeze_controls_use_once",false).commit());
        require(tapText("End Use once session"),"End session action not visible: "+summarize(ui.getRootInActiveWindow(),0));
        require(waitExact("Review End session"),"End session did not open a read-only review");
        require(positionReviewControl("Refreeze 2 apps")!=null,"Review did not find the two eligible owned apps: "+summarize(ui.getRootInActiveWindow(),0));
        require(shell("pm list packages -e").contains("package:"+FIXTURE)
                        &&shell("pm list packages -e").contains("package:"+BROWSER),
                "Preview changed package state before confirmation");
        require(tapReviewControl("Cancel"),"Could not cancel the End session review");
        require(ownership.getAll().size()==2,"Cancel changed the active session");
        require(tapText("End Use once session")&&tapReviewControl("Refreeze 2 apps"),
                "Could not review and confirm ending a session after Use once was disabled");
        until=SystemClock.elapsedRealtime()+26000;
        while(!ownership.getAll().isEmpty()&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(200);
        String disabled=shell("pm list packages -d");
        require(ownership.getAll().isEmpty()&&disabled.contains("package:"+FIXTURE)
                &&disabled.contains("package:"+BROWSER)&&!disabled.contains("package:"+alreadyEnabled),
                "End session did not restore only its own changes: "+ownership.getAll().keySet());
        prefs.edit().putBoolean("freeze_controls_use_once",true).commit();
        status("PASS: Use once and End session restored the original freeze state through the floating panel.");
        status("PASS: End session preview was read-only and cancel-safe; existing sessions can end after disabling Use once.");
    }

    private boolean waitExact(String label){
        long until=SystemClock.elapsedRealtime()+22000;
        do{
            if(lookup(ui.getRootInActiveWindow(),EDGE,label,false)!=null)return true;
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<until);
        return false;
    }

    private boolean tapReviewControl(String label){
        AccessibilityNodeInfo node=positionReviewControl(label);
        return node!=null&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private AccessibilityNodeInfo positionReviewControl(String label){
        long until=SystemClock.elapsedRealtime()+30000;
        do{
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            AccessibilityNodeInfo target=lookup(root,EDGE,label,false);
            if(target!=null&&target.isVisibleToUser())return target;
            AccessibilityNodeInfo sheet=findReviewScroll(root);
            if(sheet!=null)sheet.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            SystemClock.sleep(240);
        }while(SystemClock.elapsedRealtime()<until);
        return null;
    }

    private AccessibilityNodeInfo findReviewScroll(AccessibilityNodeInfo node){
        if(node==null)return null;
        if(node.isScrollable()&&"android.widget.ScrollView".contentEquals(String.valueOf(node.getClassName())))return node;
        for(int i=0;i<node.getChildCount();i++){
            AccessibilityNodeInfo result=findReviewScroll(node.getChild(i));
            if(result!=null)return result;
        }
        return null;
    }

    private void openUseOncePanel() throws Exception{
        shell("am start -W -a "+EDGE+".action.OPEN_SEARCH -n "+EDGE+"/.OpenSearchActivity");
    }

    private static final String AUTO_SITE="incoming_route_open_supported_sites";
    private static final String HOST="store.edgeswitch.example";

    // Exercise the actual manifest fallback with an empty PM result map, as
    // on a ROM that suppresses frozen activity filters. Then check normal
    // external routing with the same installed fixture and exact link.
    private java.util.Map<?,?> frozenDeclarations(String url) throws Exception {
        android.content.Context c=getTargetContext();
        PackageManager pm=c.getPackageManager();
        android.content.pm.PackageInfo app=pm.getPackageInfo(BROWSER,
                PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS);
        Class<?> resolver=c.getClassLoader().loadClass(EDGE+".WebLinkRouting");
        java.lang.reflect.Method method=resolver.getDeclaredMethod("collectFrozenDeclarations",
                android.content.Context.class,PackageManager.class,java.net.URI.class,
                android.content.pm.PackageInfo.class,java.util.Map.class);
        method.setAccessible(true);
        java.util.Map<ComponentName,Object> found=new java.util.LinkedHashMap<>();
        method.invoke(null,c,pm,java.net.URI.create(url),app,found);
        return found;
    }

    private void verifyFrozenDeclarationRecovery(String exact)throws Exception {
        require(frozenDeclarations(exact).isEmpty(),"Manifest fallback must not replace the enabled app resolver");
        require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Target not frozen");
        try{
            require(frozenDeclarations(exact).containsKey(new ComponentName(BROWSER,BROWSER+".AutoRouteTest")),
                    "Frozen APK exact site was omitted when the PM result map was empty");
            require(frozenDeclarations("https://www.jw.org/finder?docid=123#entry")
                    .containsKey(new ComponentName(BROWSER,BROWSER+".JwLinks")),
                    "Generic recovery failed for another site's frozen handler");
            require(frozenDeclarations("https://"+HOST+"/no-matching-path").isEmpty(),"Wrong path matched");
            require(frozenDeclarations("http://"+HOST+"/product/456").isEmpty(),"Wrong scheme matched");
            require(frozenDeclarations("https://"+HOST+".attacker.example/product/456").isEmpty(),"Wrong host matched");
            require(frozenDeclarations("https://www.example.org/").isEmpty(),"Generic browser was treated as site app");
        }finally{shell("pm enable --user 0 "+BROWSER);}
        status("PASS: missing frozen resolver results recovered exact declarations for two sites without accepting unrelated paths, schemes, or hosts.");
    }

    private void verifyAutomaticSiteRoute() throws Exception {
        android.content.Context c=getTargetContext();
        c.getSharedPreferences("incoming_route_choices",0).edit().clear().commit();
        prefs.edit().remove(AUTO_SITE).remove("incoming_route_open_remembered_directly").commit();
        runOnMainSync(()->c.getPackageManager().setComponentEnabledSetting(
                new ComponentName(EDGE,EDGE+".WebLinkReceiver"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP));
        String exact="https://"+HOST+"/product/123?q=one%20two&x=3#details";
        verifyFrozenDeclarationRecovery(exact);
        requestSite(exact);
        typeRouteSearch("Fixture Stor");
        awaitHandoffText("Fixture Store");
        require(!containsHandoffText(ui.getRootInActiveWindow(),"Fixture Browser",0)
                &&containsHandoffText(ui.getRootInActiveWindow(),"Remember app for this site",0),
                "Chooser search did not filter rows or hid the Remember action");
        require(tapText("Fixture Store"),"Default-off should present a choice: "+summarize(ui.getRootInActiveWindow(),0));
        assertWebOpened(exact);
        status("PASS: incoming link chooser search filters compatible apps and keeps Remember available.");

        shell("pm set-app-links --package "+BROWSER+" 2 "+HOST);
        shell("pm set-app-links-allowed --user 0 --package "+BROWSER+" true");
        status(shell("pm get-app-links --user 0 "+BROWSER));
        // Android trust must not serve as a site fallback for URLs outside the exact path filter.
        prefs.edit().putBoolean(AUTO_SITE,true).commit();
        requestSite("https://"+HOST+"/no-matching-path?q=wrong-path");
        require(tapText("Fixture Browser"),"Out-of-path URL should fall back to the browser chooser");
        assertWebOpened("wrong-path");

        requestSite(exact);
        assertWebOpened(exact);
        require(!c.getSharedPreferences("incoming_route_choices",0).getAll().containsValue(BROWSER+"/.AutoRouteTest"),
                "An automatic choice must not create a remembered default");
        require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Fixture did not freeze");
        String frozen="https://"+HOST+"/product/456?keep=frozen%20item#exact";
        requestSite(frozen);
        assertWebOpened(frozen);
        require(c.getSharedPreferences("incoming_route_choices",0).getAll().isEmpty(),
                "Automatic site launches must not save default choices");

        status("PASS: Android-approved site opened directly after frozen app thaw, with its complete URL.");
        // Exercise the real router with a domain-owned activity that disappears
        // from the BROWSABLE resolver entirely, including the Gmail-style
        // account query and fragment. The APK fallback cannot guess this filter.
        String associated="https://"+HOST+"/mail/u/?authuser=test%40example.org#all/abcdef";
        require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Associated package not frozen");
        requestSite("https://"+HOST+"/no-matching-path?must-stay-frozen");
        awaitHandoffText("No site app found");
        require(shell("pm list packages -d").contains("package:"+BROWSER),"Unrelated path woke an associated app");
        require(tapText("Cancel"),"Missing browser chooser Cancel");
        requestSite(associated);
        assertWebOpened(associated);
        require(summarize(ui.getRootInActiveWindow(),0).contains("BROWSABLE=false"),
                "DEFAULT-only association was launched with a mismatched category");
        requestSite(associated);
        assertWebOpened(associated);
        // An ordinary ACTION_VIEW without BROWSABLE must stay that way if
        // Android can resolve the destination; a browser-originating link
        // must preserve BROWSABLE. Exercise both on a real frozen handler.
        require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Fixture did not freeze");
        requestSite(frozen,false);
        assertWebOpened(frozen);
        require(summarize(ui.getRootInActiveWindow(),0).contains("BROWSABLE=false"),
                "Original plain VIEW category was changed");
        require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Fixture did not refreeze");
        requestSite(frozen,true);
        assertWebOpened(frozen);
        require(summarize(ui.getRootInActiveWindow(),0).contains("BROWSABLE=true"),
                "Original BROWSABLE category was dropped");
        status("PASS: native site handoff preserved both original VIEW category forms, exact query and fragment after thaw.");
        require(c.getSharedPreferences("incoming_route_choices",0).getAll().isEmpty(),
                "Association auto-routing must not save defaults");
        status("PASS: frozen verified-domain package recovered from an absent BROWSABLE filter and delivered the full inbox URL.");
        shell("pm set-app-links --package "+BROWSER+" 3 "+HOST);
        status(shell("pm get-app-links --user 0 "+BROWSER));
        requestSite(exact);
        require(tapText("Remember app for this site (or browser fallback)"),"Unverified app should require an explicit pick: "+summarize(ui.getRootInActiveWindow(),0));
        typeRouteSearch("Fixture Stor");
        require(tapText("Fixture Store"),"Unverified app should remain available in the chooser");
        assertWebOpened(exact);
        requestSite(frozen);
        assertWebOpened(frozen);
        prefs.edit().putBoolean(AUTO_SITE,false).commit();
        requestSite(frozen);
        require(tapText("Clear default for this site"),"Turning automatic mode off should restore Clear default");
        require(c.getSharedPreferences("incoming_route_choices",0).getAll().isEmpty(),"Clear default did not clear the saved site");
        status("PASS: automatic site routing is opt-in, exact, works frozen through Shizuku, and preserves the chooser and defaults.");
    }

    private void verifyDefaultBrowserHandoff() throws Exception {
        android.content.Context c=getTargetContext();
        SharedPreferences defaults=c.getSharedPreferences("incoming_route_choices",0);
        defaults.edit().clear().commit();
        prefs.edit().remove(AUTO_SITE).remove("incoming_route_open_remembered_directly").commit();
        runOnMainSync(()->c.getPackageManager().setComponentEnabledSetting(
                new ComponentName(EDGE,EDGE+".WebLinkReceiver"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP));
        shell("cmd role add-role-holder --user 0 android.app.role.BROWSER "+EDGE);
        long until=SystemClock.elapsedRealtime()+10000;
        android.app.role.RoleManager roles=c.getSystemService(android.app.role.RoleManager.class);
        while(roles!=null&&!roles.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)
                &&SystemClock.elapsedRealtime()<until)SystemClock.sleep(150);
        require(roles!=null&&roles.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER),"EdgeSwitch did not hold the Android browser role.");
        shell("pm set-app-links-allowed --user 0 --package "+BROWSER+" false");
        String exact="https://"+HOST+"/product/default-browser?q=exact&second=value#details";
        require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Target not frozen");
        // An ordinary source app starts an implicit, unaddressed browser intent.
        shell("am start -W -n "+FIXTURE+"/.FixtureFileSender --es mode external-web");
        status(shell("cmd package resolve-activity --brief -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d https://"+HOST+"/product/default-browser"));
        awaitHandoffText("Open "+HOST);
        require(tapText("Remember app for this site (or browser fallback)"),"Android did not route to the EdgeSwitch chooser");
        require(tapText("Fixture Store · Frozen"),"Frozen supported app didn't appear");
        assertWebOpened(exact);
        require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Target not refrozen");
        prefs.edit().putBoolean(AUTO_SITE,true).commit();
        shell("am start -W -n "+FIXTURE+"/.FixtureFileSender --es mode external-web");
        assertWebOpened(exact);
        status("PASS: Android default browser received a normal external link and thawed the remembered site app with the full URL.");
        // Real external link, but this time Android owns a verified association.
        // The first frozen tap should go through EdgeSwitch and the eventual
        // handoff should be an unscoped Android VIEW just like the next tap.
        shell("pm set-app-links --package "+BROWSER+" 2 "+HOST);
        shell("pm set-app-links-allowed --user 0 --package "+BROWSER+" true");
        require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Native fixture not frozen");
        long started=SystemClock.elapsedRealtime();
        shell("am start -W -n "+FIXTURE+"/.FixtureFileSender --es mode external-web");
        assertWebOpened(exact);
        require(SystemClock.elapsedRealtime()-started>=1500,"Cold link was sent before enable settled");
        String nativeScreen=summarize(ui.getRootInActiveWindow(),0);
        require(nativeScreen.contains("SCOPED=false"),"Verified native handoff was still forced to a package: "+nativeScreen);
        SharedPreferences handoff=c.getSharedPreferences("last_handoff_result",0);
        long deadline=SystemClock.elapsedRealtime()+4000;
        while(!"Android native link".equals(handoff.getString("delivery",""))&&SystemClock.elapsedRealtime()<deadline)
            SystemClock.sleep(100);
        require("Android native link".equals(handoff.getString("delivery",""))&&
                handoff.getString("activity","").endsWith(".AutoRouteTest"),"Native delivery diagnostic absent");
        shell("am start -W -n "+FIXTURE+"/.FixtureFileSender --es mode external-web");
        assertWebOpened(exact);
        require(summarize(ui.getRootInActiveWindow(),0).contains("SCOPED=false"),"Second native tap changed delivery");
        status("PASS: cold verified website app opened on first external tap using the same native unscoped link as the next tap, with exact URI preserved.");
        shell("pm set-app-links-allowed --user 0 --package "+BROWSER+" false");
        SharedPreferences exceptions=c.getSharedPreferences("incoming_site_exceptions",0);
        String origin="website:https://"+HOST;
        exceptions.edit().putString(origin,"ASK").commit();
        requestSite(exact);
        awaitHandoffText("Choose an app that supports this exact link.");
        require(tapText("Cancel"),"Always ask ignored the saved app or picker did not appear");
        exceptions.edit().putString(origin,"BROWSER").commit();
        requestSite(exact);
        awaitHandoffText("This site is set to open in a browser.");
        require(!containsHandoffText(ui.getRootInActiveWindow(),"Fixture Store",0),"Browser-only offered a site app");
        require(tapText("Fixture Browser"),"Browser-only picker did not offer the fixture browser");
        assertWebOpened(exact);
        exceptions.edit().clear().commit();
        requestSite(exact);
        assertWebOpened(exact);
        status("PASS: Always ask and browser-only rules override a remembered site; removing the rule restores it.");
    }

    private void verifyHandoffRules() throws Exception {
        android.content.Context c=getTargetContext();
        SharedPreferences rules=c.getSharedPreferences("launch_enable_rules",0);
        SharedPreferences reports=c.getSharedPreferences("enable_rule_last_run",0);
        String helper="za.co.edgeswitch.handoffhelper";
        rules.edit().putString(BROWSER,helper).commit();
        c.getSharedPreferences("incoming_route_choices",0).edit().clear().commit();
        prefs.edit().remove(AUTO_SITE).remove("incoming_route_open_remembered_directly").commit();
        runOnMainSync(()->c.getPackageManager().setComponentEnabledSetting(
                new ComponentName(EDGE,EDGE+".WebLinkReceiver"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP));
        String exact="https://"+HOST+"/product/conversation?q=unmodified%20handoff#thread";
        freezeHandoff(helper,true);
        requestSite(exact);
        require(tapText("Fixture Store · Frozen"),"Frozen website handler wasn't offered");
        assertWebOpened(exact);
        assertHandoffHelper(reports,helper);

        // The sender must stay enabled; each test re-freezes the destination and helper.
        freezeHandoff(helper,true);
        shell("am start -W -n "+FIXTURE+"/.FixtureShareSender --es mode resolved");
        require(tapText("Fixture Text Reader, frozen"),"Frozen share target wasn't offered");
        awaitHandoffText("SHARE_OK 1");
        awaitHandoffText("EdgeSwitch routed the same file.");
        assertHandoffHelper(reports,helper);

        // An already-enabled viewer must run the same rule and retain read-only URI delivery.
        freezeHandoff(helper,false);
        shell("am start -W -n "+FIXTURE+"/.FixtureFileSender");
        require(tapText("Fixture Text Reader"),"File viewer wasn't offered");
        awaitHandoffText("READ_ONLY_OK");
        awaitHandoffText("EdgeSwitch routed the same file.");
        assertHandoffHelper(reports,helper);
        status("PASS: link, Share and Open with enabled their configured helpers and delivered the exact original request.");

        rules.edit().putString(BROWSER,"za.co.edgeswitch.missinghelper").commit();
        reports.edit().remove(BROWSER).commit();
        requestSite(exact);
        require(tapText("Fixture Store"),"Enabled website handler wasn't offered");
        long until=SystemClock.elapsedRealtime()+12000;
        while(SystemClock.elapsedRealtime()<until&&!reports.getString(BROWSER,"").contains("wasn’t found"))
            SystemClock.sleep(100);
        require(reports.getString(BROWSER,"").contains("wasn’t found"),"Uninstalled helper failure was not reported");
        awaitHandoffText("Choose an app that supports this exact link.");
        require(!containsHandoffText(ui.getRootInActiveWindow(),"WEB_OPEN_OK",0),"Opened despite incomplete enable rule");
        SharedPreferences last=c.getSharedPreferences("last_handoff_result",0);
        require("HELPER_BLOCKED".equals(last.getString("outcome",""))&&BROWSER.equals(last.getString("package","")),
                "Last handoff missed the blocked helper");
        require(last.getAll().keySet().equals(new java.util.HashSet<>(java.util.Arrays.asList("kind","outcome","package","frozen","time"))),
                "Last handoff stored data beyond the approved fields");
        awaitHandoffText("Choose another app");
        rules.edit().remove(BROWSER).commit();
        require(tapText("Retry"),"Retry missing from original link chooser");
        assertWebOpened(exact);
        require("OPENED".equals(last.getString("outcome","")),"Successful retry did not replace the last failure");
        status("PASS: an unavailable helper blocked the link before delivery.");
        status("PASS: last handoff stores only result metadata; Retry kept the exact URL without the source resending it.");
    }

    private void freezeHandoff(String helper,boolean freezeDestination) throws Exception {
        shell("am force-stop "+BROWSER);
        require(shell("pm disable-user --user 0 "+helper).contains("disabled-user"),"Fixture helper did not freeze");
        if(freezeDestination)
            require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Fixture destination did not freeze");
        getTargetContext().getSharedPreferences("enable_rule_last_run",0).edit().remove(BROWSER).commit();
    }

    private void assertHandoffHelper(SharedPreferences reports,String helper) throws Exception {
        require(shell("pm list packages -e").contains("package:"+helper),"Destination opened without its helper");
        org.json.JSONObject last=new org.json.JSONObject(reports.getString(BROWSER,"{}"));
        require("Incoming handoff".equals(last.optString("source"))&&last.optInt("verified")==1
                &&last.optInt("failures")==0,"Wrong handoff report: "+last);
    }

    private void awaitHandoffText(String wanted) {
        long until=SystemClock.elapsedRealtime()+18000;
        while(SystemClock.elapsedRealtime()<until){
            if(containsHandoffText(ui.getRootInActiveWindow(),wanted,0))return;
            SystemClock.sleep(150);
        }
        throw new AssertionError("Missing "+wanted+": "+summarize(ui.getRootInActiveWindow(),0));
    }

    private boolean containsHandoffText(AccessibilityNodeInfo node,String wanted,int depth) {
        if(node==null||depth>32)return false;
        if(String.valueOf(node.getText()).contains(wanted)
                ||String.valueOf(node.getContentDescription()).contains(wanted))return true;
        for(int i=0;i<node.getChildCount();i++)
            if(containsHandoffText(node.getChild(i),wanted,depth+1))return true;
        return false;
    }

    private void verifyMailHandoff() throws Exception{
        android.content.Context c=getTargetContext();
        SharedPreferences rules=c.getSharedPreferences("launch_enable_rules",0);
        SharedPreferences reports=c.getSharedPreferences("enable_rule_last_run",0);
        String helper="za.co.edgeswitch.handoffhelper";
        rules.edit().putString(BROWSER,"za.co.edgeswitch.missinghelper").commit();
        freezeHandoff(helper,true);
        runOnMainSync(()->c.getPackageManager().setComponentEnabledSetting(
                new ComponentName(EDGE,EDGE+".MailLinkReceiver"),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP));
        String draft="mailto:sample@example.com?body=hello%20world";
        startActivitySync(new Intent(Intent.ACTION_SENDTO,android.net.Uri.parse(draft))
                .setComponent(new ComponentName(EDGE,EDGE+".MailLinkReceiver"))
                .putExtra(Intent.EXTRA_SUBJECT,"Draft test").putExtra("untrusted","discard this")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        require(tapText("Fixture Email · Frozen"),"Frozen mail client wasn't offered");
        awaitHandoffText("A configured helper app could not be enabled.");
        require("EMAIL".equals(c.getSharedPreferences("last_handoff_result",0).getString("kind","")),"Last report did not record mail");
        rules.edit().putString(BROWSER,helper).commit();
        require(tapText("Retry"),"Retry missing from original email chooser");
        awaitHandoffText("COMPOSE_OK "+draft+" | Draft test");
        assertHandoffHelper(reports,helper);
        rules.edit().remove(BROWSER).commit();
        status("PASS: mailto woke the frozen mail app and its helper, preserved the draft, and stripped unrelated data.");
    }

    private void verifyWebLinkTester() throws Exception{
        android.content.Context c=getTargetContext();
        // Android domain approval and Shizuku come from the disposable fixture emulator.
        // The tester itself must not unfreeze this browser or change incoming defaults.
        shell("pm set-app-links --package "+BROWSER+" 2 "+HOST);
        require(shell("pm disable-user --user 0 "+BROWSER).contains("disabled-user"),"Tester fixture did not freeze");
        prefs.edit().putBoolean(AUTO_SITE,true).commit();
        try{
            Activity settings=startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".MainActivity"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Class<?> routing=c.getClassLoader().loadClass(EDGE+".RouteSettings");
            java.lang.reflect.Method show=routing.getDeclaredMethod("show",Activity.class);
            show.setAccessible(true);
            runOnMainSync(()->{
                try{show.invoke(null,settings);}
                catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            });
            android.content.SharedPreferences defaults=c.getSharedPreferences("incoming_route_choices",0);
            java.util.Map<String,?> before=new java.util.HashMap<>(defaults.getAll());
            require(tapText("Test a web link"),"No web link tester action in routing settings");

            typeWebLink("https://"+HOST+"/product/123?only-in-tester=1#exact");
            require(findPreview("Would open in Fixture Store",12000),"Tester did not select approved site handler.");
            require(findPreview("Frozen; requires waking",3000),"Tester omitted frozen-state explanation.");
            require(findPreview("Android approves this app",3000),"Tester omitted Android approval reason.");
            require(shell("pm list packages -d").contains("package:"+BROWSER),"A read-only test thawed the fixture.");

            typeWebLink("https://"+HOST+"/no-matching-path?q=chooser");
            require(findPreview("Would ask you to choose a browser",12000),"Tester ignored exact manifest path matching.");
            require(findPreview("Fixture Browser",3000),"Tester omitted browser choices.");

            typeWebLink("file:///sdcard/invalid-test.txt");
            require(findPreview("Enter one complete HTTP or HTTPS URL",3000),"Tester accepted an unsupported scheme.");
            require(before.equals(defaults.getAll()),"A read-only test changed remembered destinations.");
            require(shell("pm list packages -d").contains("package:"+BROWSER),"Browser was no longer frozen after testing.");
            // BACK can close the IME before it closes the private tester dialog.
            // Verify that dismissal returns to the exact routing settings, not a browser.
            boolean returned=false;
            for(int i=0;i<2&&!returned;i++){
                shell("input keyevent KEYCODE_BACK");
                returned=findPreview("Offer EdgeSwitch for web links",2500);
            }
            require(returned,"Tester did not return to EdgeSwitch routing settings: "+summarize(ui.getRootInActiveWindow(),0));
            status("PASS: web link tester checks the same exact route, explains frozen state and chooser, and never opens, thaws or changes defaults.");
        }finally{
            prefs.edit().putBoolean(AUTO_SITE,false).commit();
            shell("pm enable --user 0 "+BROWSER);
        }
    }

    private void typeRouteSearch(String query){
        long deadline=SystemClock.elapsedRealtime()+12000;
        do{
            AccessibilityNodeInfo field=description(ui.getRootInActiveWindow(),"Search apps or descriptions");
            if(field!=null){
                Bundle args=new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,query);
                if(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args)){
                    SystemClock.sleep(350);
                    return;
                }
            }
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Link chooser search input unavailable.");
    }
    private void typeWebLink(String url){
        long deadline=SystemClock.elapsedRealtime()+8000;
        do{
            AccessibilityNodeInfo field=description(ui.getRootInActiveWindow(),"Web link to test");
            if(field!=null){
                Bundle args=new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,url);
                if(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args)){
                    require(tapText("Check link"),"Tester did not let the user check a URL.");
                    return;
                }
            }
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Web link input unavailable.");
    }

    private boolean findPreview(String text,long timeout){
        long deadline=SystemClock.elapsedRealtime()+timeout;
        do{
            if(hasPreviewText(ui.getRootInActiveWindow(),text))return true;
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<deadline);
        return false;
    }

    private boolean hasPreviewText(AccessibilityNodeInfo node,String text){
        if(node==null)return false;
        if(EDGE.contentEquals(String.valueOf(node.getPackageName()))
                &&String.valueOf(node.getText()).contains(text))return true;
        for(int i=0;i<node.getChildCount();i++)if(hasPreviewText(node.getChild(i),text))return true;
        return false;
    }

    private void requestSite(String url) throws Exception{requestSite(url,true);}
    private void requestSite(String url,boolean browsable) throws Exception{
        shell("am force-stop "+BROWSER);
        Intent request=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url))
                .setComponent(new ComponentName(EDGE,EDGE+".WebLinkReceiver"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(browsable)request.addCategory(Intent.CATEGORY_BROWSABLE);
        startActivitySync(request);
    }

    private void startPicker(String query){
        Intent request=new Intent().setComponent(new ComponentName(EDGE,EDGE+".WebBrowserPickerActivity"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(query!=null)request.putExtra("browser_search_query",query).putExtra("browser_search_engine","google");
        startActivitySync(request);
    }

    private boolean ruleDiagnosticsTest, autoSiteTest, handoffRulesTest, defaultBrowserHandoff,batteryOptimizationTest,smartFeaturesTest;

    private boolean actualDialogLabel(String label,boolean click){
        AtomicBoolean result=new AtomicBoolean();
        runOnMainSync(()->{
            java.util.List<View> windows=android.view.inspector.WindowInspector.getGlobalWindowViews();
            for(int i=windows.size()-1;i>=0;i--){
                View root=windows.get(i);if(!root.isShown())continue;
                View v=findText(root,label);
                if(v==null)v=findText(root,label.toUpperCase(java.util.Locale.ROOT));
                if(v==null||!v.isShown())continue;
                if(!click){result.set(true);return;}
                // Native AlertDialog list item and confirmation button. Use the
                // actual visible row's normal adapter click callback.
                for(View node=v;node!=null;){
                    if(node.isEnabled()&&node.isClickable()&&node.performClick()){result.set(true);return;}
                    android.view.ViewParent parent=node.getParent();
                    if(parent instanceof android.widget.AdapterView){
                        android.widget.AdapterView<?> list=(android.widget.AdapterView<?>)parent;
                        int pos=list.getPositionForView(node);
                        if(pos>=0&&list.performItemClick(node,pos,list.getItemIdAtPosition(pos))){result.set(true);return;}
                    }
                    node=parent instanceof View?(View)parent:null;
                }
            }
        });return result.get();
    }
    private boolean clickActualDialogLabel(String label){
        long until=SystemClock.elapsedRealtime()+12000;
        while(SystemClock.elapsedRealtime()<until){
            if(actualDialogLabel(label,true))return true;
            SystemClock.sleep(200);
        }
        return false;
    }
    private boolean tapText(String label){
        long until=SystemClock.elapsedRealtime()+14000;
        while(SystemClock.elapsedRealtime()<until){
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            AccessibilityNodeInfo node=lookup(root,EDGE,label,false);
            if(node==null&&label.matches("(Freeze|Defrost|Done|Freeze [0-9]+|Unfreeze [0-9]+)"))
                node=lookup(root,EDGE,label.toUpperCase(java.util.Locale.ROOT),false);
            if(node==null)for(int j=0;root!=null&&j<root.getChildCount();j++){
                node=description(root.getChild(j),label);
                if(node!=null)break;
            }
            // A full-width shortcut group adds one identity container above the row.
            // Walk to the real clickable ListView item, not merely its title container.
            for(int i=0;i<6&&node!=null;i++,node=node.getParent())
                if(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;
            SystemClock.sleep(150);
        }
        return false;
    }

    private AccessibilityNodeInfo description(AccessibilityNodeInfo node,String label){
        if(node==null)return null;
        if(EDGE.contentEquals(String.valueOf(node.getPackageName()))
                &&label.contentEquals(String.valueOf(node.getContentDescription())))return node;
        for(int j=0;j<node.getChildCount();j++){
            AccessibilityNodeInfo nested=description(node.getChild(j),label);
            if(nested!=null)return nested;
        }
        return null;
    }

    private void assertWebOpened(String encodedQuery) throws Exception {
        long until=SystemClock.elapsedRealtime()+22000;
        while(SystemClock.elapsedRealtime()<until){
            String current=summarize(ui.getRootInActiveWindow(),0);
            if(current.contains("WEB_OPEN_OK")&&(current.contains(encodedQuery)
                    ||current.contains(encodedQuery.replace("+","%20")))
                    &&shell("pm list packages -e").contains("package:"+BROWSER))return;
            SystemClock.sleep(200);
        }
        throw new AssertionError("Search did not reach the thawed browser with the same query: "
                +summarize(ui.getRootInActiveWindow(),0));
    }

    private Activity openEnable() {
        return startActivitySync(new Intent().setComponent(new ComponentName(EDGE,EDGE+".EnableActivity"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("target",FIXTURE+"/.FixtureActivity"));
    }

    private void checkDisabled() throws Exception {
        require(shell("pm list packages -d").contains("package:"+FIXTURE),"Fixture is not disabled before test");
        require(!prefs.getBoolean("root_app_enable",false),"Root fallback must remain off");
    }

    private void assertOpened(String step) throws Exception {
        long end=SystemClock.elapsedRealtime()+90000;
        while (SystemClock.elapsedRealtime()<end) {
            boolean resumed=false;
            for (String line:shell("dumpsys activity activities").split("\n"))
                if ((line.contains("topResumedActivity")||line.contains("mResumedActivity"))
                        &&line.contains(FIXTURE+"/.FixtureActivity"))
                    resumed=true;
            if (resumed && shell("pm list packages -e").contains("package:"+FIXTURE)) {
                require(prefs.getBoolean("enable_shizuku",false),"Shizuku preference was not saved");
                require(!prefs.getBoolean("root_app_enable",false),"Root fallback was enabled");
                status("Verified "+step+" exact fixture launch and enabled state.");
                return;
            }
            SystemClock.sleep(350);
        }
        throw new AssertionError("No exact fixture launch after "+step+" enable; enabled="+
                shell("pm list packages -e").contains("package:"+FIXTURE)+
                ", opt-in="+prefs.getBoolean("enable_shizuku",false));
    }

    private void clickGrantOrFail() throws Exception {
        long end=SystemClock.elapsedRealtime()+35000;
        while (SystemClock.elapsedRealtime()<end) {
            AccessibilityNodeInfo root=ui.getRootInActiveWindow();
            for(String label:new String[]{"Allow all the time","Always allow","Allow","Allow only this time"}){
                AccessibilityNodeInfo grant=lookup(root,MANAGER,label,false);
                if(grant!=null&&grant.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                    status("Accepted Shizuku authorization in fixture emulator: "+label);
                    return;
                }
            }
            SystemClock.sleep(150);
        }
        throw new AssertionError("Shizuku authorization did not appear. Current screen: "+summarize(ui.getRootInActiveWindow(),0));
    }

    private AccessibilityNodeInfo lookup(AccessibilityNodeInfo n,String pkg,String text,boolean partial) {
        if (n==null) return null;
        String value=String.valueOf(n.getText());
        if (pkg.contentEquals(String.valueOf(n.getPackageName())) &&
            !("Edge Test App".equals(text)&&"android.widget.EditText".contentEquals(String.valueOf(n.getClassName()))) &&
            ((!partial && value.equals(text)) || (partial && n.isClickable() && value.startsWith(text))))
            return n;
        for(int j=0;j<n.getChildCount();j++){
            AccessibilityNodeInfo found=lookup(n.getChild(j),pkg,text,partial);
            if(found!=null) return found;
        }
        return null;
    }

    private String summarize(AccessibilityNodeInfo n,int depth) {
        if(n==null || depth>4) return "";
        String s=n.getPackageName()+":"+String.valueOf(n.getText());
        for(int i=0;i<n.getChildCount();i++){ s+=" "+summarize(n.getChild(i),depth+1); if(s.length()>450) break; }
        return s;
    }
    private View findText(View tree,String text) {
        if(tree instanceof TextView && text.contentEquals(((TextView)tree).getText())) return tree;
        if(tree instanceof ViewGroup) for(int j=0;j<((ViewGroup)tree).getChildCount();j++){
            View v=findText(((ViewGroup)tree).getChildAt(j),text);
            if(v!=null) return v;
        }
        return null;
    }
    private void verifyColdManagerBinder()throws Exception{
        android.content.Context ctx=getTargetContext();
        ClassLoader loader=ctx.getClassLoader();
        Class<?> shizuku=loader.loadClass("rikka.shizuku.Shizuku");
        Class<?> argsClass=loader.loadClass("rikka.shizuku.Shizuku$UserServiceArgs");
        Class<?> enable=loader.loadClass(EDGE+".ShizukuEnable");
        java.lang.reflect.Method allowed=enable.getDeclaredMethod("allowed");allowed.setAccessible(true);
        awaitRadio("Existing built-in Shizuku shell authority",()->{
            try{return Boolean.TRUE.equals(allowed.invoke(null))&&((Integer)shizuku.getMethod("getUid").invoke(null))==2000;}catch(Exception ex){return false;}
        },90000);
        String main=String.valueOf(android.os.Process.myPid());
        String engine=shell("pidof edgeswitch_engine_server").trim();
        String oldManager=shell("pidof "+EDGE+":engine").trim();
        require(engine.matches("[0-9]+"),"Live authorized native engine missing");
        if(oldManager.matches("[0-9]+")){
            require("0".equals(shell("su 0 id -u").trim()),"Disposable emulator shell cannot isolate manager death");
            shell("su 0 kill -9 "+oldManager);
            long expired=SystemClock.elapsedRealtime()+20000L;
            while(!shell("pidof "+EDGE+":engine").trim().isEmpty()&&SystemClock.elapsedRealtime()<expired)SystemClock.sleep(150);
        }
        require(shell("pidof "+EDGE+":engine").trim().isEmpty(),"Prior :engine is not actually cold");
        require(main.equals(shell("pidof "+EDGE).trim())&&engine.equals(shell("pidof edgeswitch_engine_server").trim()),"Main/authorized shell was lost before actual service launch");
        status("COLD manager confirmed, exact main and shell native PIDs retained.");
        if(android.os.Build.VERSION.SDK_INT<33){
            Class<?> serviceClass=loader.loadClass(EDGE+".KeepLocationService");
            android.content.SharedPreferences guard=ctx.getSharedPreferences("keep_location_guard",0);
            boolean prior=guard.getBoolean("data_enabled",false);
            require(guard.edit().putBoolean("data_enabled",true).commit(),"Could not create synthetic pre-upgrade opt-in");
            try{
                java.lang.reflect.Method effective=serviceClass.getDeclaredMethod("dataEnabled",android.content.Context.class);effective.setAccessible(true);
                java.lang.reflect.Method start=serviceClass.getDeclaredMethod("startIfEnabled",android.content.Context.class);start.setAccessible(true);
                require(Boolean.FALSE.equals(effective.invoke(null,ctx)),"Old saved mobile data opt-in remains active on unsupported Android");
                require(Boolean.FALSE.equals(start.invoke(null,ctx)),"Unsupported data-only opt-in started guard service");
                status("PASS: pre-existing saved mobile-data opt-in inert on Android 11–12L, with no data-only guard started.");
            }finally{guard.edit().putBoolean("data_enabled",prior).commit();}
        }
        Class<?> bridgeClass=loader.loadClass(EDGE+".KeepDataBridge");
        for(int pass=0;pass<2;pass++){
            Object args=argsClass.getConstructor(ComponentName.class).newInstance(new ComponentName(ctx,bridgeClass));
            String tag="cold_native_bind_"+pass+"_"+SystemClock.elapsedRealtime();
            argsClass.getMethod("tag",String.class).invoke(args,tag);
            argsClass.getMethod("processNameSuffix",String.class).invoke(args,tag);
            argsClass.getMethod("version",int.class).invoke(args,1);
            argsClass.getMethod("daemon",boolean.class).invoke(args,false);
            java.util.concurrent.CountDownLatch bound=new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.atomic.AtomicReference<android.os.IBinder> actual=new java.util.concurrent.atomic.AtomicReference<>();
            java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
            android.content.ServiceConnection connection=new android.content.ServiceConnection(){
                public void onServiceConnected(ComponentName name,android.os.IBinder remote){actual.set(remote);bound.countDown();}
                public void onServiceDisconnected(ComponentName name){bound.countDown();}
            };
            try{
                runOnMainSync(()->{try{shizuku.getMethod("bindUserService",argsClass,android.content.ServiceConnection.class).invoke(null,args,connection);}
                    catch(Throwable e){failure.set(e);bound.countDown();}});
                require(bound.await(35,java.util.concurrent.TimeUnit.SECONDS),"Native user-service callback not received");
                require(failure.get()==null,"Native user-service launch refused: "+failure.get());
                android.os.IBinder remote=actual.get();
                require(remote!=null&&remote.pingBinder(),"Real privileged callback not connected");
                if(android.os.Build.VERSION.SDK_INT<33){
                    java.lang.reflect.Method restore=bridgeClass.getDeclaredMethod("restore",android.os.IBinder.class,int.class);restore.setAccessible(true);
                    require(((Integer)restore.invoke(null,remote,0))==8,"Legacy bridge did not refuse before a possible radio write");
                }
                String manager=shell("pidof "+EDGE+":engine").trim();
                require(manager.matches("[0-9]+")&&(oldManager.isEmpty()||!manager.equals(oldManager)),"Actual manager did not recreate");
                require(main.equals(shell("pidof "+EDGE).trim())&&engine.equals(shell("pidof edgeswitch_engine_server").trim()),"Actual cold service launch changed main or server identity");
                status("PASS: actual authorized production user-service callback "+(pass==0?"cold":"warm")+" and live binder"+(android.os.Build.VERSION.SDK_INT<33?"; legacy bridge refuses writes.":"."));
                if(pass==0){
                    boolean prepared=shell("logcat -d").contains("Prepared native manager binder for a live authorized user-service launch");
                    status("Native authorized preflight redelivery observed="+prepared+"; independently verified actual connected Binder.");
                }
            }finally{
                runOnMainSync(()->{try{shizuku.getMethod("unbindUserService",argsClass,android.content.ServiceConnection.class,boolean.class).invoke(null,args,connection,true);}
                catch(Throwable e){failure.set(e);}});
            }
        }
    }

    private String shell(String command) throws Exception {
        if(!denseCardTabSwipeTest)return shellRaw(command);
        // UiAutomation executes command arguments directly: preserve the
        // original command syntax, bound the Java wait instead of embedding
        // shell metacharacters, and report the exact blocked operation.
        java.util.concurrent.FutureTask<String> work=new java.util.concurrent.FutureTask<>(()->shellRaw(command));
        Thread worker=new Thread(work,"dense-shell-command");worker.setDaemon(true);worker.start();
        try{return work.get(45,java.util.concurrent.TimeUnit.SECONDS);}
        catch(java.util.concurrent.TimeoutException stalled){
            work.cancel(true);
            throw new AssertionError("Bounded dense shell timed out: "+command+" phase="+denseStep,stalled);
        }catch(java.util.concurrent.ExecutionException failed){
            Throwable cause=failed.getCause();if(cause instanceof Exception)throw (Exception)cause;
            throw new AssertionError(cause);
        }
    }
    private String shellRaw(String command) throws Exception {
        try (ParcelFileDescriptor fd=ui.executeShellCommand(command);
             java.io.InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] b=new byte[4096];
            for(int n;(n=in.read(b))!=-1;) out.write(b,0,n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
    private void status(String s) { Bundle b=new Bundle(); b.putString("stream","\n"+s+"\n");sendStatus(1,b); }
    private static void require(boolean ok,String why) { if(!ok) throw new AssertionError(why); }
}

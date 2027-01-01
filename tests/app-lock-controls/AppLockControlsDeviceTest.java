package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/** Emulator only. The fixture models an available detector; core service auth/gating tests run separately. */
public final class AppLockControlsDeviceTest extends Instrumentation {
    private static final String PIN="4826";
    private static final String PKG="za.co.edgeswitch.sidebar";
    private UiAutomation ui;
    private boolean backupTest,backupOnly,passwordOnly,styleGroupOnly,catalogueOnly;
    private Context context;
    @Override public void onCreate(Bundle args){super.onCreate(args);backupTest=args!=null&&"true".equals(args.getString("backupTest"));backupOnly=args!=null&&"true".equals(args.getString("backupOnly"));passwordOnly=args!=null&&"true".equals(args.getString("passwordOnly"));styleGroupOnly=args!=null&&"true".equals(args.getString("styleGroupOnly"));catalogueOnly=args!=null&&"true".equals(args.getString("catalogueOnly"));start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            context=getTargetContext();ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            android.accessibilityservice.AccessibilityServiceInfo info=ui.getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                |android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
            ui.setServiceInfo(info);
            check("1".equals(shell("getprop ro.kernel.qemu").trim())||"1".equals(shell("getprop ro.boot.qemu").trim()),"Emulator only");
            // Setup is confined to the disposable emulator, never a physical device.
            shell("svc power stayon true");
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
            shell("locksettings set-pin "+PIN);
            android.app.KeyguardManager km=context.getSystemService(android.app.KeyguardManager.class);
            check(km!=null&&km.isDeviceSecure(),"emulator PIN setup failed");
            verifyComponents();
            if(catalogueOnly){
                verifyCatalogue();result.putString("stream","\nPASS: Advanced installed package and declared activity catalogue, search, disabled apps, protected read-only, ordinary rule selection.\nPASS: parent expansion, long-press and checkbox multi-selection, no target launch, actual exact selected activity authentication and cancellation.\n");finish(Activity.RESULT_OK,result);return;
            }
            if(styleGroupOnly){
                verifyStyleAndGroup();result.putString("stream","\nPASS: local lock-screen theme and user-selected background, authenticated exact group unlock and screen-off relock.\n");finish(Activity.RESULT_OK,result);return;
            }
            if(passwordOnly){
                verifyPassword();result.putString("stream","\nPASS: custom App Lock password setup, wrong password refusal, controls authentication and return to phone credentials; Advanced browser navigation verified.\n");finish(Activity.RESULT_OK,result);return;
            }
            if(backupOnly){
                verifyBackup();
                result.putString("stream","\nPASS: native-authenticated SAF export and validated merge, cancellation, invalid rules and preserved settings.\n");
                finish(Activity.RESULT_OK,result);return;
            }
            AtomicInteger changes=new AtomicInteger();
            runOnMainSync(()->{
                AppLockControls.clearHistory(context);
                AppLockControls.setProtectionAvailable(true);
                AppLockControls.setStateListener(changes::incrementAndGet);
            });
            Intent intent=AppLockControlsActivity.intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity activity=startActivitySync(intent);
            waitVisible("Authenticate");
            check(find("Security history")==null,"history visible before owner authentication");
            tap("Authenticate");awaitCredential();cancelNative();
            waitVisible("Authenticate");
            check(find("Protection diagnostics")==null,"cancelled auth disclosed protection status");
            tap("Authenticate");authenticate();
            waitVisible("Protection");waitVisible("Suspend for 5 minutes");
            check((activity.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0,"sensitive controls did not set FLAG_SECURE");
            tap("Suspend for 5 minutes");authenticate();
            waitVisible("Resume protection now");
            check(AppLockControls.suspended(context),"successful native auth did not suspend");
            check(changes.get()>0,"detector did not receive state-change callback");
            int prior=changes.get();
            shell("input keyevent KEYCODE_SLEEP");
            await(()->changes.get()>prior,"screen-off receiver did not trigger resume callback");
            check(!AppLockControls.suspended(context),"screen-off did not clear suspension");
            shell("input keyevent KEYCODE_WAKEUP");unlockDevice();
            check(!AppLockControls.suspended(context),"suspension restored after unlock");
            runOnMainSync(()->{
                for(int i=0;i<105;i++)AppLockControls.record(context,"com.example.fixture_"+i,"success");
                AppLockControls.record(context,"com.example.fixture/PrivateChat","success");
                AppLockControls.record(context,"com.example.fixture","private message");
            });
            java.util.List<AppLockControls.Event> rows=AppLockControls.history(context);
            check(rows.size()==100&&"com.example.fixture_104".equals(rows.get(0).pkg),"history cap, order, or validation");
            check(rows.stream().allMatch(r->"success".equals(r.outcome)),"history includes free-form content");
            verifyTile();
            verifyWidget(activity);
            if(backupTest)verifyBackup();
            runOnMainSync(()->{
                AppLockControls.setProtectionAvailable(false);
                AppLockControls.setStateListener(null);
                AppLockControls.clearHistory(context);
            });
            check(AppLockControls.history(context).isEmpty(),"history clear");
            result.putString("stream","\nPASS: actual native PIN, auth cancellation, temporary screen-off suspension, bounded local history, protected tile and launcher widget.\n"+(backupTest?"PASS: native-authenticated SAF export and validated merge, cancellation, invalid rules and preserved settings.\n":""));
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            String diagnostic="";
            try{
                StringBuilder brief=new StringBuilder();
                for(String line:shell("dumpsys window").split("\\n"))
                    if(line.contains("mCurrentFocus")||line.contains("mFocusedApp")||line.contains("BiometricPrompt"))brief.append(line.trim()).append("\\n");
                diagnostic=brief.toString();
            }
            catch(Exception ignored){}
            result.putString("stream","\nERROR: "+failure+"\n"+android.util.Log.getStackTraceString(failure)+"\n"+diagnostic+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }finally{
            try{shell("locksettings clear --old "+PIN);}catch(Throwable ignored){}
        }
    }
    private void verifyStyleAndGroup() throws Exception{
        final String fixture="za.co.edgeswitch.testfixture";
        android.content.SharedPreferences prefs=context.getSharedPreferences("private_app_lock",Context.MODE_PRIVATE);
        Activity settings=startActivitySync(new Intent().setClassName(PKG,PKG+".AppLockSettingsActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        tap("Unlock App Lock settings");authenticate();scrollTo("Theme · Follow EdgeSwitch");tap("Theme · Follow EdgeSwitch");tap("Ocean");
        check(prefs.getInt("lock_screen_theme",0)==2,"theme was not saved");
        // Generate our own harmless fixture image; no personal photos or screen content.
        android.graphics.Bitmap sample=android.graphics.Bitmap.createBitmap(32,24,android.graphics.Bitmap.Config.ARGB_8888);
        sample.eraseColor(0xff3c709a);ByteArrayOutputStream bytes=new ByteArrayOutputStream();sample.compress(android.graphics.Bitmap.CompressFormat.PNG,100,bytes);sample.recycle();
        String name="EdgeSwitch-lock-test.png";
        // Register the actual synthetic image in the media provider instead of relying
        // on delayed shell media scans of a raw file in Downloads.
        android.content.ContentValues values=new android.content.ContentValues();
        values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,name);
        values.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/png");
        values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,"Pictures/EdgeSwitchTest");
        values.put(android.provider.MediaStore.Images.Media.IS_PENDING,1);
        android.net.Uri media=context.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
        check(media!=null,"could not create fixture image");
        try(java.io.OutputStream out=context.getContentResolver().openOutputStream(media)){check(out!=null,"missing media output");out.write(bytes.toByteArray());}
        values.clear();values.put(android.provider.MediaStore.Images.Media.IS_PENDING,0);
        check(context.getContentResolver().update(media,values,null,null)==1,"fixture image not published");
        scrollTo("Choose lock-screen background");tap("Choose lock-screen background");chooseExactImage(name);authenticate();
        java.io.File image=new java.io.File(context.getNoBackupFilesDir(),"app_lock_background.png");
        await(()->image.isFile()&&image.length()>0,"background not saved");
        android.graphics.Bitmap decoded=android.graphics.BitmapFactory.decodeFile(image.getAbsolutePath());
        check(decoded!=null&&decoded.getWidth()==32&&decoded.getHeight()==24,"background is invalid");check(decoded.getPixel(16,12)==0xff3c709a,"wrong fixture image selected");decoded.recycle();
        waitVisible("Unlock App Lock settings");tap("Unlock App Lock settings");authenticate();
        scrollTo("Remove lock-screen background");tap("Remove lock-screen background");check(!image.exists(),"background not removed");
        runOnMainSync(settings::finish);context.getContentResolver().delete(media,null,null);
        // Exercise group relock last so no subsequent test relies on unlocking the sleeping emulator.
        prefs.edit().putStringSet("whole_apps",new java.util.HashSet<>(java.util.Collections.singleton(fixture))).commit();
        runOnMainSync(()->AppLockControls.setProtectionAvailable(true));
        Activity controls=startActivitySync(AppLockControlsActivity.intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        tap("Authenticate");authenticate();waitVisible("Unlock selected apps together");tap("Unlock selected apps together");
        String label=context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(fixture,0)).toString();
        tap(label+" · "+fixture);tap("Continue");tap("5 minutes");authenticate();
        waitVisible("Resume protection now");
        check(AppLockControls.groupCount(context)==1,"group was not granted");
        check(AppLockControls.unlockedFor(context,fixture),"selected app remained locked");
        check(!AppLockControls.unlockedFor(context,"com.example.other")&&!AppLockControls.suspended(context),"group unlocked unrelated apps");
        shell("input keyevent KEYCODE_SLEEP");await(()->AppLockControls.groupCount(context)==0,"group did not relock at screen off");
    }
    private void chooseExactImage(String name) throws Exception{
        // Use the native DocumentsUI Images root when available, then the unique synthetic
        // media album. A mounted provider may rearrange Recents between coordinate reads.
        for(int i=0;i<20;i++){
            // DocumentsUI grid rows may deliberately be marked non-clickable even
            // though a touch selects them. Only touch a validated file rectangle
            // in the uniquely named media album, stable across two observations.
            if(find("EdgeSwitchTest")!=null){
                Rect first=imageBounds(ui.getRootInActiveWindow(),name);
                if(first!=null){
                    SystemClock.sleep(450);
                    Rect current=imageBounds(ui.getRootInActiveWindow(),name);
                    if(current!=null&&current.equals(first)){
                        shell("input tap "+current.centerX()+" "+current.centerY());
                        return;
                    }
                    continue;
                }
                tap("EdgeSwitchTest");SystemClock.sleep(350);continue;
            }
            for(String item:new String[]{"Show roots","Open navigation drawer","Navigate up"})if(find(item)!=null){
                tap(item);
                if(find("Images")!=null){tap("Images");break;}
                if(find("Recent")!=null){tap("Recent");break;}
                shell("input keyevent KEYCODE_BACK");
            }
            SystemClock.sleep(400);
        }
        throw new AssertionError("Exact synthetic image missing from DocumentsUI");
    }
    private Rect imageBounds(AccessibilityNodeInfo node,String name){
        if(node==null)return null;
        try{
            if(node.isVisibleToUser()&&node.getPackageName()!=null
                    &&node.getPackageName().toString().endsWith(".documentsui")){
                String title=node.getText()==null?"":node.getText().toString();
                String description=node.getContentDescription()==null?"":node.getContentDescription().toString();
                if(name.equals(title)||name.equals(description)||description.startsWith(name+", ")){
                    Rect bounds=new Rect();node.getBoundsInScreen(bounds);
                    if(!bounds.isEmpty())return bounds;
                }
            }
            for(int i=0;i<node.getChildCount();i++){
                Rect result=imageBounds(node.getChild(i),name);
                if(result!=null)return result;
            }
            return null;
        }finally{node.recycle();}
    }
    private void verifyPassword() throws Exception{
        String separate="SeparatePass42";
        Activity settings=startActivitySync(new Intent().setClassName(PKG,PKG+".AppLockSettingsActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        tap("Unlock App Lock settings");authenticate();scrollTo("Set custom App Lock password");tap("Set custom App Lock password");
        tap("New password (6–128 characters)");shell("input text "+separate);
        tap("Confirm password");shell("input text "+separate);
        tap("Save");waitVisible("Unlock App Lock settings");
        check(context.getSharedPreferences("private_app_lock",Context.MODE_PRIVATE).contains("custom_password_verifier"),"custom verifier was not stored");
        check(!context.getSharedPreferences("private_app_lock",Context.MODE_PRIVATE).getString("custom_password_verifier","").contains(separate),"plaintext password persisted");
        tap("Unlock App Lock settings");waitVisible("App Lock password");check(!nativeFocused(),"native credential was offered in password mode");
        tap("App Lock password");shell("input text "+PIN);tap("Unlock");
        waitVisible("App Lock password");check(find("Enable App Lock")==null,"phone PIN accepted as custom password");
        SystemClock.sleep(2300);tap("App Lock password");shell("input text "+separate);tap("Unlock");
        waitVisible("Enable App Lock");scrollTo("Return to phone authentication");
        // Separate management entry point must use the same local password.
        Activity controls=startActivitySync(AppLockControlsActivity.intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        tap("Authenticate");waitVisible("App Lock password");check(!nativeFocused(),"controls fell back to phone credential");
        tap("App Lock password");shell("input text "+separate);tap("Unlock");waitVisible("Protection");
        runOnMainSync(controls::finish);
        waitVisible("Unlock App Lock settings");tap("Unlock App Lock settings");waitVisible("App Lock password");
        tap("App Lock password");shell("input text "+separate);tap("Unlock");
        waitVisible("Enable App Lock");scrollTo("Return to phone authentication");tap("Return to phone authentication");tap("Remove");
        waitVisible("Unlock App Lock settings");check(!context.getSharedPreferences("private_app_lock",Context.MODE_PRIVATE).contains("custom_password_verifier"),"custom verifier not removed");
        tap("Unlock App Lock settings");authenticate();waitVisible("Enable App Lock");
        verifyAdvancedBrowser();
        runOnMainSync(settings::finish);
    }
    private void queryCatalogue(String hint,String value) throws Exception{
        waitVisible(hint);
        AccessibilityNodeInfo entry=find(hint);
        Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
        check(entry!=null&&entry.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args),"cannot set catalogue search text");
        entry.recycle();SystemClock.sleep(400);
    }
    private android.widget.ListView catalogueList(android.view.View v){
        if(v instanceof android.widget.ListView)return (android.widget.ListView)v;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){android.widget.ListView child=catalogueList(g.getChildAt(i));if(child!=null)return child;}
        }
        return null;
    }
    private boolean exactRowText(android.view.View v,String caption){
        if(v instanceof android.widget.TextView&&caption.contentEquals(((android.widget.TextView)v).getText()))return true;
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)if(exactRowText(g.getChildAt(i),caption))return true;
        }
        return false;
    }
    private void exposeCatalogueRow(Activity activity,String subtitle){
        // Broad queries can produce more matches than one screen. Inspect actual
        // rendered adapter rows, then scroll the real ListView to the exact match.
        final java.util.concurrent.atomic.AtomicBoolean present=new java.util.concurrent.atomic.AtomicBoolean();
        final AtomicInteger count=new AtomicInteger();
        await(()->{
            runOnMainSync(()->{
                android.widget.ListView list=catalogueList(activity.getWindow().getDecorView());
                if(list==null)return;
                android.widget.ListAdapter adapter=list.getAdapter();
                if(adapter==null)return;
                count.set(adapter.getCount());
                for(int i=0;i<adapter.getCount();i++){
                    android.view.View row=adapter.getView(i,null,list);
                    if(exactRowText(row,subtitle)){list.setSelection(i);present.set(true);break;}
                }
            });
            return present.get();
        },"Filtered catalogue lacks "+subtitle+" (check matched list, not viewport)");
        waitVisible(subtitle);
    }
    private boolean rowHasCheckbox(String subtitle) throws Exception{
        waitVisible(subtitle);
        AccessibilityNodeInfo node=find(subtitle),parent=null;
        try{
            parent=node.getParent();AccessibilityNodeInfo cell=parent.getParent();
            if(cell==null)return false;
            try{for(int i=0;i<cell.getChildCount();i++){
                AccessibilityNodeInfo child=cell.getChild(i);
                if(child==null)continue;
                try{if("android.widget.CheckBox".contentEquals(child.getClassName()))return true;}
                finally{child.recycle();}
            }}finally{cell.recycle();}
            return false;
        }finally{node.recycle();if(parent!=null)parent.recycle();}
    }
    private void hold(String label)throws Exception{
        waitVisible(label);AccessibilityNodeInfo n=find(label);Rect b=new Rect();n.getBoundsInScreen(b);n.recycle();
        shell("input swipe "+b.centerX()+" "+b.centerY()+" "+b.centerX()+" "+b.centerY()+" 1000");
        SystemClock.sleep(500);
    }
    private void exactCheck(String subtitle,boolean checked)throws Exception{
        waitVisible(subtitle);AccessibilityNodeInfo label=find(subtitle),parent=label.getParent(),row=parent.getParent();
        boolean matched=false;
        try{
            for(int i=0;i<row.getChildCount();i++){
                AccessibilityNodeInfo child=row.getChild(i);
                if(child!=null){try{
                    if("android.widget.CheckBox".contentEquals(child.getClassName())){
                        check(child.isChecked()==checked,"Checkmark did not reflect persisted rule: "+subtitle);matched=true;
                    }
                }finally{child.recycle();}}
            }
        }finally{row.recycle();parent.recycle();label.recycle();}
        check(matched,"No checkbox for "+subtitle);
    }
    private void verifyCatalogue() throws Exception{
        final String fixture="za.co.edgeswitch.testfixture",settingsPkg="com.android.settings";
        final String fixtureActivity=fixture+".FixtureActivity",vault=fixture+".ExactShortcutActivity",alias=fixture+".SameSourceLink";
        Activity settings=startActivitySync(new Intent().setClassName(PKG,PKG+".AppLockSettingsActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            check((settings.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0,"locked setup lost screenshot protection");
            tap("Unlock App Lock settings");authenticate();
            scrollTo("Advanced mode");tap("Advanced mode");
            scrollTo("Choose whole apps (0)");tap("Choose whole apps (0)");
            check((settings.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)==0,"authenticated own catalogue cannot be captured");
            PackageManager pm=context.getPackageManager();
            queryCatalogue("Search app or package",settingsPkg);
            String protectedSubtitle=settingsPkg+" · Built-in app · Enabled · Read-only · System-managed or protected";
            check(!rowHasCheckbox(protectedSubtitle),"Settings exposed a whole-app lock selector");
            tap(protectedSubtitle);check(!AppLockConfig.apps(context).contains(settingsPkg),"protected package rule saved");
            queryCatalogue("Search app or package",fixture);
            String ordinarySubtitle=fixture+" · User app · Enabled";
            check(rowHasCheckbox(ordinarySubtitle),"ordinary app not selectable");
            tap(ordinarySubtitle);check(AppLockConfig.apps(context).contains(fixture),"ordinary whole-app rule not saved");
            tap(ordinarySubtitle);check(!AppLockConfig.apps(context).contains(fixture),"ordinary rule could not be removed");
            tap("Back");
            // Real disabled application metadata, not a mocked package list.
            shell("pm disable-user --user 0 "+fixture);
            scrollTo("Choose whole apps (0)");tap("Choose whole apps (0)");
            queryCatalogue("Search app or package",fixture);
            check(rowHasCheckbox(fixture+" · User app · Disabled/frozen"),"disabled ordinary package missing or not selectable");
            tap("Back");
            scrollTo("Activity Browser (0 rules)");tap("Activity Browser (0 rules)");
            queryCatalogue("Search app or package","Accessibility");exposeCatalogueRow(settings,protectedSubtitle);
            // Searching an activity name also discovers its parent Settings package.
            // Exact narrowing by package is then used for reliable UI inspection.
            queryCatalogue("Search app or package",settingsPkg);tap(protectedSubtitle);
            android.content.pm.PackageInfo settingsInfo=pm.getPackageInfo(settingsPkg,PackageManager.GET_ACTIVITIES|AppLaunch.MATCH_INACTIVE);
            android.content.pm.ActivityInfo found=null;
            for(android.content.pm.ActivityInfo item:settingsInfo.activities){
                if(item.targetActivity==null&&item.name.toLowerCase(java.util.Locale.ROOT).contains("accessibility")&&AppLaunch.isLauncherComponentEnabled(pm,item)){found=item;break;}
            }
            check(found!=null,"emulator Settings lacks observable accessibility activity metadata");
            queryCatalogue("Search activity name or class",found.name);
            String protectedActivity=settingsPkg+" · "+found.name+(found.exported?" · Exported":" · Internal")+" · Read-only · Package not eligible for protection";
            check(!rowHasCheckbox(protectedActivity),"protected Settings feature exposed selector");
            java.util.concurrent.atomic.AtomicInteger warningToasts=new java.util.concurrent.atomic.AtomicInteger();
            ui.setOnAccessibilityEventListener(event->{
                if(event.getEventType()==android.view.accessibility.AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED&&event.getText().toString().contains("This entry cannot be protected"))warningToasts.incrementAndGet();
            });
            try{tap(protectedActivity);hold(protectedActivity);SystemClock.sleep(1200);}
            finally{ui.setOnAccessibilityEventListener(null);}
            check(warningToasts.get()==0,"read-only warning toast still appeared");
            check(!AppLockConfig.features(context).contains(settingsPkg+"/"+found.name),"protected feature rule saved");
            tap("Back");queryCatalogue("Search app or package",fixture);
            String disabledSubtitle=fixture+" · User app · Disabled/frozen";
            check(rowHasCheckbox(disabledSubtitle),"parent app lacks checkmark in Activity Browser");
            hold(disabledSubtitle);
            check(AppLockConfig.apps(context).contains(fixture),"parent long press did not save whole-app rule");
            exactCheck(disabledSubtitle,true);hold(disabledSubtitle);exactCheck(disabledSubtitle,true);
            tap("Protect Edge Test App "+disabledSubtitle);
            check(!AppLockConfig.apps(context).contains(fixture),"parent checkbox failed to remove protection");
            tap(disabledSubtitle);
            check(!AppLockConfig.apps(context).contains(fixture),"single parent tap selected rather than expanded");
            queryCatalogue("Search activity name or class",fixtureActivity);
            String activitySubtitle=fixture+" · "+fixtureActivity+" · Exported";
            check(rowHasCheckbox(activitySubtitle),"declared activity in disabled app missing selector");
            hold(activitySubtitle);check(AppLockConfig.features(context).contains(fixture+"/"+fixtureActivity),"leaf long press did not save exact rule");
            exactCheck(activitySubtitle,true);
            queryCatalogue("Search activity name or class",vault);
            android.content.pm.ActivityInfo va=pm.getActivityInfo(new ComponentName(fixture,vault),AppLaunch.MATCH_INACTIVE);
            String vaultSubtitle=fixture+" · "+vault+(va.exported?" · Exported":" · Internal");
            tap(vaultSubtitle);exactCheck(vaultSubtitle,true);
            check(AppLockConfig.features(context).containsAll(java.util.Arrays.asList(fixture+"/"+fixtureActivity,fixture+"/"+vault)),"multiple selected activities did not persist");
            queryCatalogue("Search activity name or class",fixtureActivity);exactCheck(activitySubtitle,true);
            tap(activitySubtitle);exactCheck(activitySubtitle,false);
            check(!AppLockConfig.features(context).contains(fixture+"/"+fixtureActivity)&&AppLockConfig.features(context).contains(fixture+"/"+vault),"removing one leaf changed another rule");
            queryCatalogue("Search activity name or class",alias);
            String aliasSubtitle=fixture+" · "+alias+" · Exported · Read-only · Alias of "+fixture+".WindowSourceActivity";
            check(!rowHasCheckbox(aliasSubtitle),"alias exposed an ambiguous selector");
            tap("Back");
            // A real installed non-launcher package can be explored but not protected.
            java.util.HashSet<String> launchers=new java.util.HashSet<>();
            for(android.content.pm.ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),AppLaunch.MATCH_INACTIVE))
                if(r.activityInfo!=null)launchers.add(r.activityInfo.packageName);
            String nonLauncher=null;
            for(android.content.pm.PackageInfo p:pm.getInstalledPackages(AppLaunch.MATCH_INACTIVE)){
                if(p.applicationInfo!=null&&AppLockConfig.preinstalled(p.applicationInfo)&&(p.applicationInfo.flags&android.content.pm.ApplicationInfo.FLAG_INSTALLED)!=0&&p.packageName.length()>20&&!launchers.contains(p.packageName)&&!AppLaunch.isDisabled(pm,p.applicationInfo)){nonLauncher=p.packageName;break;}
            }
            check(nonLauncher!=null,"emulator lacks non-launcher package");
            queryCatalogue("Search app or package",nonLauncher);
            waitVisible(nonLauncher+" · Built-in app · Enabled · No launcher · Read-only · System-managed or protected");
            queryCatalogue("Search app or package","Device admin");
            waitVisible("Android security · System-managed, not lockable");
            check(!rowHasCheckbox("Android security · System-managed, not lockable"),"admin entry acquired a checkbox");
            tap("Device admin apps");hold("Device admin apps");
            waitVisible("Activity Browser · Choose app");
            check(!AppLockConfig.apps(context).contains("@system-managed-device-admin"),"admin entry stored a rule");
            tap("Back");
            check((settings.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0,"main App Lock settings lost screenshot protection");
        }finally{
            shell("pm enable --user 0 "+fixture);
            runOnMainSync(settings::finish);
        }
        // The actual rule above came from authenticated UI selection, not injected prefs.
        // Grant only the disposable emulator's App Lock detector and test the real
        // known static shortcut route, cancellation and PIN challenge.
        try{
            runOnMainSync(()->AppLockConfig.prefs(context).edit()
                .putBoolean(AppLockConfig.ENABLED,true).putBoolean(AppLockConfig.USE_BIOMETRICS,false).commit());
            shell("settings put secure enabled_accessibility_services "+PKG+"/.AppLockService");
            shell("settings put secure accessibility_enabled 1");
            await(()->AppLockService.ready(context)&&AppLockControls.protectionAvailable(),"detector not ready");
            check(AppLockConfig.match(context,fixture,fixtureActivity)==null,"unselected launcher protected");
            check(AppLockConfig.match(context,fixture,vault)!=null,"selected activity not protected");
            SearchAction route=ShortcutSearch.staticAction(context,fixture,"fixture-vault",false);
            check(route!=null,"fixture exact static shortcut unavailable");
            runOnMainSync(()->SavedShortcuts.rememberDurable(context,java.util.Collections.singletonMap(route.key,route)));
            startActivitySync(SavedShortcutLaunchActivity.intent(context,route.key).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            awaitCredential();
            check(find("EXACT SHORTCUT: static-exact")==null,"selected activity exposed before authentication");
            // A cancelled launch returns to the previous system launcher, not
            // the App Lock settings owner UI. Require real cancellation history,
            // dismissed native challenge, no foreground fixture and no grant.
            SystemClock.sleep(1000);
            shell("input keyevent KEYCODE_BACK");
            for(int i=0;i<20&&nativeFocused();i++)SystemClock.sleep(350);
            if(nativeFocused()){
                // On Android 14 the first Back can dismiss the input panel.
                // Only send another while the native credential still has focus.
                if(find("Cancel")!=null)tap("Cancel");
                else shell("input keyevent KEYCODE_BACK");
            }
            await(()->AppLockControls.history(context).stream().anyMatch(e->fixture.equals(e.pkg)&&"cancel".equals(e.outcome)),
                    "preflight cancellation not recorded");
            check(!nativeFocused(),"credential still focused after cancellation");
            check(find("EXACT SHORTCUT: static-exact")==null&&!AppLockService.hasActiveGrant(fixture+"/"+vault),
                    "cancelled authentication opened or authorized protected activity");
            shell("input keyevent KEYCODE_HOME");SystemClock.sleep(1000);
            startActivitySync(SavedShortcutLaunchActivity.intent(context,route.key).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            authenticate();waitVisible("EXACT SHORTCUT: static-exact");
            // Foreground accessibility events arrive asynchronously after the
            // native activity is drawn; require the real exact grant to settle.
            await(()->AppLockService.hasActiveGrant(fixture+"/"+vault),"exact activity grant not established");
            check(!nativeFocused()&&!AppLockService.hasActiveGrant(fixture),"exact activity authentication scope wrong");
            SystemClock.sleep(1200);
            check(AppLockService.hasActiveGrant(fixture+"/"+vault)&&find("EXACT SHORTCUT: static-exact")!=null&&!nativeFocused(),
                    "exact grant did not persist while selected activity remained foreground");
        }finally{
            runOnMainSync(()->AppLockConfig.prefs(context).edit().putBoolean(AppLockConfig.ENABLED,false).commit());
        }
    }
    private void verifyAdvancedBrowser() throws Exception{
        scrollTo("Advanced mode");tap("Advanced mode");
        scrollTo("Activity Browser (0 rules)");tap("Activity Browser (0 rules)");
        waitVisible("Search app or package");
        // Verify an ordinary built-in app when the emulator ships one. No synthetic system package is installed.
        String found=null;
        PackageManager pm=context.getPackageManager();
        for(String pkg:new String[]{"com.android.calculator2","com.google.android.calculator","com.google.android.apps.photos","com.android.gallery3d"}){
            try{
                android.content.pm.ApplicationInfo info=pm.getApplicationInfo(pkg,0);
                if((info.flags&(android.content.pm.ApplicationInfo.FLAG_SYSTEM|android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0
                    &&pm.getLaunchIntentForPackage(pkg)!=null){found=pkg;break;}
            }catch(PackageManager.NameNotFoundException unavailable){}
        }
        if(found!=null){
            tap("Search app or package");shell("input text "+found);waitVisible(found+" · Built-in app · Enabled");tap(found+" · Built-in app · Enabled");
            waitVisible("Search activity name or class");tap("Back");
        }else android.util.Log.i("EdgeSwitchTest","No supported built-in app present in this emulator image.");
        queryCatalogue("Search app or package","Device admin");
        waitVisible("Device admin apps");
        check(find("Protect Device admin apps Android security · System-managed, not lockable")==null,"device admin presented as a lock rule");
        waitVisible("Android security · System-managed, not lockable");tap("Device admin apps");
        waitVisible("Activity Browser · Choose app");
        check(!context.getSharedPreferences("private_app_lock",Context.MODE_PRIVATE).getStringSet("whole_apps",java.util.Collections.emptySet()).contains("@system-managed-device-admin"),"device-admin sentinel saved as a rule");
    }
    private void verifyComponents() throws Exception{
        PackageManager pm=context.getPackageManager();
        check(!pm.getActivityInfo(new ComponentName(context,AppLockControlsActivity.class),0).exported,"controls activity exported");
        android.content.pm.ServiceInfo tile=pm.getServiceInfo(new ComponentName(context,AppLockTileService.class),0);
        check(tile.exported&&"android.permission.BIND_QUICK_SETTINGS_TILE".equals(tile.permission),"tile lacks system bind protection");
        check(!pm.getReceiverInfo(new ComponentName(context,AppLockWidget.class),0).exported,"widget provider exported");
        boolean widget=false;
        for(AppWidgetProviderInfo info:AppWidgetManager.getInstance(context).getInstalledProviders()){
            if(info.provider.equals(new ComponentName(context,AppLockWidget.class))){
                check(info.updatePeriodMillis==0,"widget polls in background");widget=true;
            }
        }
        check(widget,"non-exported AppWidget provider not discovered by Android");
    }
    private void verifyTile() throws Exception{
        shell("input keyevent KEYCODE_HOME");
        String name=PKG+"/.AppLockTileService";
        shell("cmd statusbar add-tile "+name);
        SystemClock.sleep(800);shell("cmd statusbar expand-settings");SystemClock.sleep(600);
        shell("cmd statusbar click-tile "+name);
        waitVisible("Authenticate");
        check(find("Security history")==null,"tile bypassed authentication");
        shell("cmd statusbar remove-tile "+name);
    }
    private void verifyWidget(Activity origin) throws Exception{
        if(!AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported())
            throw new AssertionError("Test launcher lacks widget pinning; cannot claim widget flow passed");
        waitVisible("Authenticate");tap("Authenticate");authenticate();
        waitVisible("Protection");
        scrollTo("Add secure home screen widget");tap("Add secure home screen widget");authenticate();
        String[] labels={"Add automatically","Add to Home screen","Add to home screen","Add"};
        String chosen=awaitOne(labels);
        tap(chosen);
        ComponentName widget=new ComponentName(context,AppLockWidget.class);
        AppWidgetManager manager=AppWidgetManager.getInstance(context);
        // Give the launcher time to bind the actual widget. HOME immediately after confirmation
        // can cancel a still-running launcher placement. Retry only if the original confirmation remains.
        SystemClock.sleep(1100);
        if(manager.getAppWidgetIds(widget).length==0&&find(chosen)!=null)tap(chosen);
        await(()->manager.getAppWidgetIds(widget).length>0,"launcher never bound requested App Lock widget");
        shell("input keyevent KEYCODE_HOME");
        // Launcher may bind the widget immediately but queue workspace add until its UI
        // is idle. Android 16 diagnostics showed the host view added ~20 seconds after
        // binding during repeated page swipes; wait for placement before any gestures.
        String widgetLabel=waitWidgetLabel(25_000);
        if(widgetLabel==null){
            shell("input keyevent KEYCODE_HOME");SystemClock.sleep(900);
            widgetLabel=waitWidgetLabel(3_000);
            // Move through later pages slowly. Do not enter the MinusOne/Discover feed.
            for(int i=0;i<4&&widgetLabel==null;i++){
                shell("input swipe 900 1200 160 1200 450");
                widgetLabel=waitWidgetLabel(4_000);
            }
        }
        check(widgetLabel!=null,"bound App Lock widget not visible in launcher workspace");
        tap(widgetLabel);
        waitVisible("Authenticate");
        check(find("Security history")==null,"widget bypassed authentication");
    }
    // Optional integrated-build path. Uses string component name so the standalone controls fixture
    // remains compilable independently of the backup source.
    private void verifyBackup() throws Exception{
        String fixture="za.co.edgeswitch.testfixture", existing=fixture+"/"+fixture+".SecondActivity";
        String added=fixture+"/"+fixture+".PrivateShortcutActivity";
        android.content.SharedPreferences p=context.getSharedPreferences("private_app_lock",Context.MODE_PRIVATE);
        p.edit().putBoolean("enabled",false).putBoolean("advanced",true)
            .putStringSet("whole_apps",new java.util.HashSet<>())
            .putStringSet("activity_features",new java.util.HashSet<>(java.util.Collections.singleton(existing)))
            .putInt("auth:"+existing,2).putInt("relock:"+existing,300).apply();
        ComponentName backup=new ComponentName(PKG,PKG+".AppLockBackupActivity");
        check(!context.getPackageManager().getActivityInfo(backup,0).exported,"backup activity exported");
        Activity target=startActivitySync(new Intent().setComponent(backup).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitVisible("Export protection rules");waitVisible("Restore protection rules");
        check((target.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0,"backup screenshots not protected");
        check(find(existing)==null,"backup UI disclosed private rules before auth");
        tap("Export protection rules");awaitCredential();cancelNative();
        waitVisible("Export protection rules");
        check(find("Save")==null,"cancelled export opened document picker");
        final String output="/sdcard/Download/EdgeSwitch-AppLock-rules.json";
        shell("mkdir -p /sdcard/Download");shell("rm -f "+output);
        tap("Export protection rules");authenticate();
        openDownloads("Save");tap("Save");
        awaitCredential();authenticate();
        await(()->{
            try{return shell("cat "+output).contains("edgeswitch-applock-rules");}
            catch(Exception e){return false;}
        },"authenticated SAF export missing expected document");
        org.json.JSONObject exported=new org.json.JSONObject(shell("cat "+output));
        check("edgeswitch-applock-rules".equals(exported.getString("format"))&&exported.getInt("schema")==1,"unexpected export schema");
        org.json.JSONArray exportedActivities=exported.getJSONArray("activities");
        check(exportedActivities.length()==1&&existing.equals(exportedActivities.getString(0)),"missing or unexpected existing activity in export");
        org.json.JSONArray exportedOptions=exported.getJSONArray("options");
        check(exportedOptions.length()==1,"unexpected export rule options");
        org.json.JSONObject exportedOption=exportedOptions.getJSONObject(0);
        check(existing.equals(exportedOption.getString("key"))&&exportedOption.getInt("auth")==2&&exportedOption.getInt("relock")==300,"export did not preserve exact rule options");
        check(exported.length()==5&&exported.has("apps")&&exported.has("options"),"export unexpectedly included other fields");
        check(!exported.toString().contains("private_app_lock_history"),"security history exported");

        org.json.JSONObject incoming=new org.json.JSONObject().put("format","edgeswitch-applock-rules").put("schema",1)
            .put("apps",new org.json.JSONArray().put(fixture).put("com.android.settings").put(PKG).put("absent.test.package"))
            .put("activities",new org.json.JSONArray().put(added).put(fixture+"/NoSuchActivity"))
            .put("options",new org.json.JSONArray().put(new org.json.JSONObject().put("key",fixture).put("auth",2).put("relock",60))
                .put(new org.json.JSONObject().put("key",added).put("auth",1).put("relock",30)));
        // Reuse the actual SAF-exported document as import input so DocumentsUI already
        // knows the file. The fixture intentionally injects valid+invalid synthetic rules.
        String fileName="EdgeSwitch-AppLock-rules.json";
        String file="/sdcard/Download/"+fileName;
        writeShellFile(file,incoming.toString().getBytes(StandardCharsets.UTF_8));
        check(shell("cat "+file).contains("PrivateShortcutActivity"),"import fixture creation failed");
        // Import picker and confirmation must separately authenticate. Cancel final authentication once.
        restoreUntilConfirm(fileName);tap("Authenticate & restore");awaitCredential();cancelNative();
        waitVisible("Restore protection rules");
        check(p.getStringSet("whole_apps",java.util.Collections.emptySet()).isEmpty(),"cancelled final auth merged rules");
        restoreUntilConfirm(fileName);tap("Authenticate & restore");authenticate();
        await(()->p.getStringSet("whole_apps",java.util.Collections.emptySet()).contains(fixture),"authenticated merge did not persist valid app");
        check(p.getStringSet("whole_apps",java.util.Collections.emptySet()).equals(java.util.Collections.singleton(fixture)),"ineligible apps imported");
        java.util.Set<String> expected=new java.util.HashSet<>(java.util.Arrays.asList(existing,added));
        check(p.getStringSet("activity_features",java.util.Collections.emptySet()).equals(expected),"existing rule lost or invalid activity imported");
        check(!p.getBoolean("enabled",true)&&p.getBoolean("advanced",false),"import changed master or mode");
        check(p.getInt("auth:"+fixture,0)==2&&p.getInt("relock:"+fixture,0)==60&&p.getInt("auth:"+added,0)==1&&p.getInt("relock:"+added,0)==30,"validated rule options not imported");
        check(p.getInt("auth:"+existing,0)==2&&p.getInt("relock:"+existing,0)==300,"existing options overwritten");
        android.util.Log.i("EdgeSwitchTest","PASS: native-authenticated SAF export and validated merge, cancellation, invalid rules and preserved settings.");
    }
    private void restoreUntilConfirm(String name) throws Exception{
        waitVisible("Restore protection rules");tap("Restore protection rules");authenticate();
        openDownloads(name);tap(name);authenticate();
        waitVisible("Merge protection rules?");
    }
    private void openDownloads(String expected) throws Exception{
        // The system picker typically opens Downloads by default, but select its actual navigation root.
        for(int i=0;i<15;i++){
            if(find(expected)!=null&&(!"Save".equals(expected)||find("Downloads")!=null))return;
            String[] drawer={"Show roots","Open navigation drawer","Navigate up"};
            for(String item:drawer)if(find(item)!=null){
                tap(item);
                if(find("Downloads")!=null){tap("Downloads");break;}
                shell("input keyevent KEYCODE_BACK");
            }
            if(find(expected)!=null)return;
            SystemClock.sleep(400);
        }
        waitVisible(expected);
    }
    private String waitWidgetLabel(long maximum){
        long end=SystemClock.uptimeMillis()+maximum;
        do{
            if(find("Open secure App Lock controls")!=null)return "Open secure App Lock controls";
            if(find("App Lock")!=null)return "App Lock";
            SystemClock.sleep(350);
        }while(SystemClock.uptimeMillis()<end);
        return null;
    }
    private void awaitCredential() throws Exception{
        // Android 14+ credential-only prompt may be a protected SystemUI window with no
        // accessible title/field. Verify the actual focused native window through emulator
        // system diagnostics; the subsequent successful UI/Callback remains mandatory.
        for(int i=0;i<50;i++){
            if(find("PIN area")!=null||find("Use PIN")!=null||find("Confirm your PIN")!=null||find("Enter PIN")!=null)return;
            if(nativeFocused())return;
            SystemClock.sleep(300);
        }
        throw new AssertionError("native credential prompt missing");
    }
    private boolean nativeFocused() throws Exception{
        // UiAutomation executes argv directly; do not use pipes or shell syntax in commands.
        String windows=shell("dumpsys window");
        for(String line:windows.split("\\n"))if(line.contains("mCurrentFocus=")&&
                (line.contains("BiometricPrompt")||line.contains("ConfirmLockPassword")||line.contains("ConfirmLockPattern")))return true;
        return false;
    }
    private void cancelNative() throws Exception{
        // Send only one native cancellation. A second Back queued while the SystemUI
        // prompt is exiting can close EdgeSwitch itself after its input focus recovers.
        // Wait for the owner app's actual focused window to be stable before proceeding.
        SystemClock.sleep(1000);
        shell("input keyevent KEYCODE_BACK");
        int stable=0;
        for(int i=0;i<50;i++){
            boolean own=false;
            for(String line:shell("dumpsys window").split("\\n"))if(line.contains("mCurrentFocus=")&&line.contains(PKG+"/"))own=true;
            stable=own?stable+1:0;
            if(stable>=3)return;
            SystemClock.sleep(350);
        }
        throw new AssertionError("Native cancellation did not return to the owner UI");
    }
    private void authenticate() throws Exception{
        awaitCredential();
        // Wait for Android's native PIN field to be ready, not merely for the
        // first transient credential window. Use the emulator-only test PIN.
        for(int i=0;i<30;i++){
            if(find("Use PIN")!=null){tap("Use PIN");SystemClock.sleep(400);}
            else if(find("Use screen lock")!=null){tap("Use screen lock");SystemClock.sleep(400);}
            AccessibilityNodeInfo area=find("PIN area");
            if(area!=null){
                Rect b=new Rect();area.getBoundsInScreen(b);area.recycle();
                shell("input tap "+b.centerX()+" "+b.centerY());SystemClock.sleep(900);
                break;
            }
            if(find("Confirm your PIN")!=null||find("Enter PIN")!=null)break;
            SystemClock.sleep(400);
        }
        shell("input text "+PIN);SystemClock.sleep(350);shell("input keyevent KEYCODE_ENTER");
        for(int i=0;i<35;i++){if(!nativeFocused()){SystemClock.sleep(700);return;}SystemClock.sleep(350);}
        throw new AssertionError("Native authentication did not complete");
    }
    private void unlockDevice() throws Exception{
        android.app.KeyguardManager kg=context.getSystemService(android.app.KeyguardManager.class);
        check(kg!=null,"keyguard unavailable");
        shell("input keyevent KEYCODE_WAKEUP");SystemClock.sleep(1200);
        if(!kg.isDeviceLocked())return;
        shell("wm dismiss-keyguard");SystemClock.sleep(900);
        // A secure keyguard still requires the genuine, known emulator PIN.
        if(kg.isDeviceLocked()){
            android.util.DisplayMetrics dm=new android.util.DisplayMetrics();
            ((android.view.WindowManager)context.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
            if(find("PIN area")==null&&find("Enter PIN")==null&&find("Confirm your PIN")==null){
                shell("input swipe "+(dm.widthPixels/2)+" "+(dm.heightPixels*4/5)+" "+(dm.widthPixels/2)+" "+(dm.heightPixels/4)+" 500");
                SystemClock.sleep(1200);
            }
            for(int i=0;i<15&&find("PIN area")==null&&find("Enter PIN")==null&&kg.isDeviceLocked();i++)SystemClock.sleep(350);
            if(kg.isDeviceLocked()){
                AccessibilityNodeInfo area=find("PIN area");
                if(area!=null){Rect r=new Rect();area.getBoundsInScreen(r);area.recycle();shell("input tap "+r.centerX()+" "+r.centerY());SystemClock.sleep(400);}
                shell("input text "+PIN);SystemClock.sleep(350);shell("input keyevent KEYCODE_ENTER");
                await(()->!kg.isDeviceLocked(),"Emulator keyguard did not unlock");
            }
        }
        SystemClock.sleep(800);
        String focus=shell("dumpsys window");
        boolean shade=false;for(String line:focus.split("\n"))if(line.contains("mCurrentFocus=")&&line.contains("NotificationShade"))shade=true;
        if(shade){
            shell("input keyevent KEYCODE_BACK");SystemClock.sleep(600);
        }
    }
    private interface Condition{boolean ready();}
    private void await(Condition condition,String message){
        for(int i=0;i<35;i++){if(condition.ready())return;SystemClock.sleep(300);}
        throw new AssertionError(message);
    }
    private void waitVisible(String label){await(()->find(label)!=null,"Missing element "+label);}
    private String awaitOne(String[] labels){
        for(int i=0;i<35;i++){
            for(String label:labels)if(find(label)!=null)return label;
            SystemClock.sleep(300);
        }throw new AssertionError("Missing widget pin confirmation");
    }
    private void scrollTo(String label) throws Exception{
        for(int i=0;i<8&&find(label)==null;i++){
            android.util.DisplayMetrics dm=context.getResources().getDisplayMetrics();
            shell("input swipe "+(dm.widthPixels/2)+" "+(dm.heightPixels*4/5)+" "+(dm.widthPixels/2)+" "+(dm.heightPixels/3)+" 450");SystemClock.sleep(250);
        }
        waitVisible(label);
    }
    private AccessibilityNodeInfo find(String label){
        AccessibilityNodeInfo root=ui.getRootInActiveWindow();
        if(root==null)return null;
        return find(root,label);
    }
    private AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){
        if(n==null)return null;
        String text=n.getText()==null?"":n.getText().toString();
        String desc=n.getContentDescription()==null?"":n.getContentDescription().toString();
        if(n.isVisibleToUser()&&(label.equalsIgnoreCase(text)||label.equalsIgnoreCase(desc)))return n;
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo child=find(n.getChild(i),label);
            if(child!=null){n.recycle();return child;}
        }
        n.recycle();return null;
    }
    private void tap(String label) throws Exception{
        waitVisible(label);
        // A node may be reported before the Activity input channel or its final layout is
        // ready, or an IME can temporarily cover a DocumentsUI button. Allow the native UI
        // to settle, then invoke its real accessible click action where possible.
        try{ui.waitForIdle(500,2500);}catch(java.util.concurrent.TimeoutException busy){}
        SystemClock.sleep(1200);
        waitVisible(label);AccessibilityNodeInfo n=find(label);
        check(n!=null,"missing tap target "+label);Rect b=new Rect();n.getBoundsInScreen(b);
        boolean clicked=false;
        AccessibilityNodeInfo target=n;
        for(int i=0;i<4&&target!=null;i++){
            if(target.isVisibleToUser()&&target.isEnabled()&&target.isClickable()&&target.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                clicked=true;target.recycle();break;
            }
            AccessibilityNodeInfo parent=target.getParent();target.recycle();target=parent;
        }
        if(!clicked){
            if(target!=null)target.recycle();
            shell("input tap "+b.centerX()+" "+b.centerY());
        }
        SystemClock.sleep(650);
    }
    private void writeShellFile(String path,byte[] bytes)throws Exception{
        // Android UiAutomation's shell executor does not interpret redirection. tee uses
        // the emulator shell UID's real stdin, writing only this synthetic test document.
        ParcelFileDescriptor[] pipes=ui.executeShellCommandRw("tee "+path);
        try(java.io.OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pipes[1])){
            out.write(bytes);
        }
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(pipes[0])){
            byte[] buf=new byte[4096];while(in.read(buf)>=0){}
        }
    }
    private String shell(String command) throws Exception{
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command));
               ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] bytes=new byte[4096];int count;while((count=in.read(bytes))>=0)out.write(bytes,0,count);
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
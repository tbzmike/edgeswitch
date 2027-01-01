package fr.neamar.kiss.freeform;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import za.co.edgeswitch.sidebar.MainActivity;
import za.co.edgeswitch.sidebar.R;

/** Test-only transport using adb's root capability on disposable Android emulators. */
public final class WindowEngineInstrumentation extends Instrumentation {
    private static final String FIXTURE = "za.co.edgeswitch.testfixture";
    private static final int FIRST_COLOR = 0xffbd24d6, FIRST_PULSE = 0xffd68f24, SECOND_COLOR = 0xff106f65;
    private Context app;
    private UiAutomation ui;
    private boolean actionOnly, miniatureOnly, screenOnly, rowActionsOnly, handleOnly, splitThawOnly, managedChooserOnly, linkCopyOnly;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        actionOnly=arguments!=null&&"true".equals(arguments.getString("actionOnly"));
        miniatureOnly=arguments!=null&&"true".equals(arguments.getString("miniatureOnly"));
        screenOnly=arguments!=null&&"true".equals(arguments.getString("screenOnly"));
        rowActionsOnly=arguments!=null&&"true".equals(arguments.getString("rowActionsOnly"));
        handleOnly=arguments!=null&&"true".equals(arguments.getString("handleOnly"));
        splitThawOnly=arguments!=null&&"true".equals(arguments.getString("splitThawOnly"));
        managedChooserOnly=arguments!=null&&"true".equals(arguments.getString("managedChooserOnly"));
        linkCopyOnly=arguments!=null&&"true".equals(arguments.getString("linkCopyOnly"));
        start();
    }

    @Override public void onStart() {
        super.onStart();
        Bundle result = new Bundle();
        app = getTargetContext().getApplicationContext();
        ui = getUiAutomation();
        android.accessibilityservice.AccessibilityServiceInfo accessibility = ui.getServiceInfo();
        accessibility.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        ui.setServiceInfo(accessibility);
        try {
            require("0".equals(shell("su 0 id -u").trim()), "A root-enabled emulator is required");
            installTransport();
            if(linkCopyOnly) exerciseLinkCopy();
            else if(managedChooserOnly) exerciseManagedChooser();
            else if(splitThawOnly) exerciseSplitThaw();
            else if(handleOnly) exerciseHandle();
            else if(rowActionsOnly) exerciseRowActions();
            else if(screenOnly) exerciseScreenSleep();
            else if (miniatureOnly) exerciseHiddenMiniatures();
            else if (actionOnly) exerciseAction();
            else {
                exerciseMiniaturePlacement();
                exerciseNativeChildLaunch();
                exerciseWindows();
            }
            result.putString("stream",linkCopyOnly?"\nExact original URL copied in VIEW, share and private QR choosers.\n":managedChooserOnly?"\nExact managed chooser controls and ordinary panel preference passed.\n":splitThawOnly?"\nEdgeSwitch split picker enabled both frozen apps via Shizuku before handoff.\n":handleOnly?"\nEdgeSwitch free handle and keyboard clearance passed.\n":rowActionsOnly?"\nEdgeSwitch row quick actions passed.\n":screenOnly?"\nScreen-off miniature, floating and playback checks passed.\n":miniatureOnly?"\nEdgeSwitch hidden miniature checks passed.\n":
                    actionOnly?"\nExact action miniature runtime check passed.\n":"\nEdgeSwitch live window checks passed.\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "\n" + android.util.Log.getStackTraceString(failure) + "\n");
            finish(Activity.RESULT_CANCELED, result);
        } finally {
            FreeformTestTransport.install(null);
        }
    }

    private void exerciseLinkCopy(){
        final String direct="https://www.jw.org/finder?wtlocale=E&docid=123#section";
        final String shared="HTTPS://www.jw.org/finder?wtlocale=E&docid=123%2F4#section!";
        app.startActivity(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->app.getPackageManager().setComponentEnabledSetting(
                new ComponentName(app.getPackageName(),app.getPackageName()+".WebLinkReceiver"),
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,android.content.pm.PackageManager.DONT_KILL_APP));
        shell("am start -W -n "+FIXTURE+"/.WindowSourceActivity --es page copy_page");
        tapVisible("Open exact link");verifyCopy(direct);
        require(findBounds("Open split screen: Fixture JW Library")==null||findBounds("Copy link")!=null,"Copy changed chooser");
        cancelCopiedChooser();boundsFor("Original source page: copy_page");
        tapVisible("Share exact web link");verifyCopy(shared);
        cancelCopiedChooser();boundsFor("Original source page: copy_page");
        Intent qr=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.jw.org/finder?wtlocale=E&docid=123%2F4#section!"))
                .setComponent(new ComponentName(app.getPackageName(),app.getPackageName()+".ScannedRouteActivity"))
                .putExtra("scanner_original_link",shared).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        app.startActivity(qr);verifyCopy(shared);cancelCopiedChooser();
    }

    private void cancelCopiedChooser(){
        waitFor("chooser Cancel action",()->{
            for(android.view.accessibility.AccessibilityWindowInfo w:ui.getWindows()){
                if(clickChooserCancel(w.getRoot()))return true;
            }
            return false;
        });
        waitFor("chooser closed",()->findBounds("Copy link")==null);
    }

    private boolean clickChooserCancel(android.view.accessibility.AccessibilityNodeInfo node){
        if(node==null)return false;
        if(app.getPackageName().contentEquals(node.getPackageName()==null?"":node.getPackageName())
                &&"Cancel".contentEquals(node.getText()==null?"":node.getText())
                &&node.isClickable()&&node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))return true;
        for(int i=0;i<node.getChildCount();i++)if(clickChooserCancel(node.getChild(i)))return true;
        return false;
    }

    private void verifyCopy(String expected){
        waitFor("inert exact original URL shown",()->findBounds(expected)!=null);
        tapVisible("Copy link");
        waitFor("clipboard contains exact original URL with sensitive marker",()->{
            final boolean[] copied={false};
            runOnMainSync(()->{
                android.content.ClipboardManager manager=app.getSystemService(android.content.ClipboardManager.class);
                android.content.ClipData clip=manager.getPrimaryClip();
                copied[0]=clip!=null&&clip.getItemCount()==1&&expected.contentEquals(clip.getItemAt(0).getText())
                    &&clip.getDescription().getExtras()!=null
                    &&clip.getDescription().getExtras().getBoolean("android.content.extra.IS_SENSITIVE");
            });
            return copied[0];
        });
        require(findBounds("Copy link")!=null&&findBounds(expected)!=null,"Copy dismissed or changed the chooser");
    }

    private void exerciseManagedChooser() throws Exception {
        ComponentName target=new ComponentName("za.co.edgeswitch.filehandler","za.co.edgeswitch.filehandler.SocialActivity");
        android.content.SharedPreferences prefs=app.getSharedPreferences("sidebar",Context.MODE_PRIVATE);
        // Reproduce the affected preference state: native compatibility is marked
        // verified, while the existing separate managed root consent remains on.
        prefs.edit().putString("verified_native_popup_firmware",android.os.Build.FINGERPRINT).commit();
        app.startActivity(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->{
            EdgeWindowRoot.saveConsent(app);
            FreeformMinimizeStyle.set(app,true);
            app.getPackageManager().setComponentEnabledSetting(new ComponentName(app.getPackageName(),app.getPackageName()+".WebLinkReceiver"),
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,android.content.pm.PackageManager.DONT_KILL_APP);
        });
        // External Shizuku on a disposable emulator, real authorization dialogue.
        Class<?> shizuku=Class.forName("rikka.shizuku.Shizuku");
        java.lang.reflect.Method ping=shizuku.getMethod("pingBinder"),permission=shizuku.getMethod("checkSelfPermission");
        waitFor("external Shizuku binder",()->(Boolean)reflect(ping));
        if((Integer)reflect(permission)!=0){
            java.lang.reflect.Method request=shizuku.getMethod("requestPermission",int.class);
            runOnMainSync(()->reflect(request,739));
            waitFor("Shizuku permission granted",()->{
                if((Integer)reflect(permission)==0)return true;
                for(String label:new String[]{"Allow all the time","Always allow","Allow","Allow only this time"}){
                    Rect ok=findBounds(label);if(ok!=null){tap(ok.centerX(),ok.centerY());break;}
                }return false;
            });
        }
        Class<?> controls=Class.forName("za.co.edgeswitch.sidebar.WindowControls");
        java.lang.reflect.Method nativePopup=controls.getDeclaredMethod("popup",Context.class),managed=controls.getDeclaredMethod("managedPopup",Context.class);
        nativePopup.setAccessible(true);managed.setAccessible(true);
        require((Boolean)reflect(nativePopup,app)&&(Boolean)reflect(managed,app),"Both native and managed paths must really be eligible");
        // Exercise external exact VIEW from its actual source page. Prelaunch
        // singleTask destination so the existing Android task has to be reused.
        shell("am start -W -n "+target.flattenToString());
        NativeTaskClient.Task old=waitTask(target,0);
        shell("am start -W -n "+FIXTURE+"/.WindowSourceActivity --es page controls");
        tapVisible("Open single-task link");
        tapVisible("Open in popup: Fixture Social");
        waitFor("exact Social VIEW content",()->findBounds("SOCIAL_OK https://social.edgeswitch.example/post?id=84#reply")!=null);
        Rect expanded=nativeWindow(old.id);
        Rect display=FreeformOverlayService.displayArea(app);
        require(expanded.width()<display.width()&&expanded.height()<display.height()&&Math.abs(expanded.centerX()-display.centerX())<=dp(25),"Managed popup is not centered: "+expanded);
        waitFor("actual EdgeSwitch title and corner attachment",()->frame("EdgeSwitch freeform title "+old.id)!=null&&frame("EdgeSwitch freeform corner "+old.id)!=null);
        require(FreeformSession.managedIds(app).contains(old.id),"Exact task not registered in managed journal");
        Rect title=frame("EdgeSwitch freeform title "+old.id);
        swipe(title.left+dp(12),title.centerY(),-dp(31),dp(60));
        waitFor("managed exact popup dragged",()->{Rect f=sampleNativeWindow(old.id);return f!=null&&Math.abs(f.top-expanded.top)>dp(20);});
        waitFor("previous drag fully completed",()->controlFrame(old.id,R.string.freeform_close)!=null);
        Rect moved=nativeWindow(old.id);
        waitFor("resize grip follows moved native window",()->{
            Rect f=frame("EdgeSwitch freeform corner "+old.id);
            return f!=null&&Math.abs(f.centerX()-moved.right)<dp(35)&&Math.abs(f.centerY()-moved.bottom)<dp(35);
        });
        Rect grip=frame("EdgeSwitch freeform corner "+old.id);
        android.util.Log.i("Edge103Test","native before-resize="+moved+" actual grip="+grip);
        swipe(grip.centerX(),grip.centerY(),-dp(48),-dp(48));
        waitFor("managed exact popup resized",()->{Rect f=sampleNativeWindow(old.id);
            if(f!=null)android.util.Log.i("Edge103Test","native resize observed="+f);
            return f!=null&&f.height()<moved.height()-dp(10)&&f.width()<moved.width()-dp(10);
        });
        Rect minimize=control(old.id,R.string.freeform_miniaturize);tap(minimize.centerX(),minimize.centerY());
        NativeTaskClient.Task live=waitTask(target,-1);
        require(live.id==old.id,"Minimize replaced exact destination task");
        Rect mini=window(old.id,true);tap(mini.centerX(),mini.centerY());
        waitFor("managed exact window restored",()->frame("EdgeSwitch freeform title "+old.id)!=null);
        Rect close=control(old.id,R.string.freeform_close);tap(close.centerX(),close.centerY());
        waitFor("exact task closed and controls removed",()->!FreeformSession.managedIds(app).contains(old.id)&&frame("EdgeSwitch freeform title "+old.id)==null);
        // Opening from the ordinary panel must retain the managed path even
        // after the native compatibility preference was true before chooser.
        app.startActivity(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        tapVisible("Start EdgeSwitch");openSidebarHandle();tapVisible("Show keyboard");shell("input text Edge%sTest%sApp");
        tapVisible("Open Edge Test App in floating window");
        ComponentName normal=new ComponentName(FIXTURE,FIXTURE+".FixtureActivity");
        NativeTaskClient.Task t=waitTask(normal,0);
        waitFor("ordinary panel still attaches managed title",()->frame("EdgeSwitch freeform title "+t.id)!=null);
        require(FreeformSession.managedIds(app).contains(t.id),"Ordinary panel silently selected native-only window");
        runOnMainSync(()->FreeformOverlayService.restoreAndStop(app));
    }

    private void exerciseHandle() {
        app.startActivity(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        tapVisible("Start EdgeSwitch");
        Rect start=handleFrame();
        android.view.WindowManager wm=app.getSystemService(android.view.WindowManager.class);
        android.view.WindowMetrics metrics=wm.getMaximumWindowMetrics();
        android.graphics.Insets bars=metrics.getWindowInsets().getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
        Rect screen=metrics.getBounds();
        int navTop=screen.bottom-bars.bottom;
        int bottomY=navTop-start.height()/2;
        holdDrag(start.centerX(),start.centerY(),screen.centerX(),bottomY);
        waitFor("handle stays bottom centre after release",()->{
            Rect f=frame("EdgeSwitch handle");
            return f!=null&&Math.abs(f.centerX()-screen.centerX())<=dp(8)
                    &&f.bottom<=navTop+dp(2)&&f.bottom>=navTop-dp(8);
        });
        Rect centre=handleFrame();
        holdDrag(centre.centerX(),centre.centerY(),screen.left+bars.left+start.width()/2,bottomY);
        waitFor("handle stays bottom left after release",()->{
            Rect f=frame("EdgeSwitch handle");
            return f!=null&&Math.abs(f.left-(screen.left+bars.left))<=dp(8)
                    &&Math.abs(f.bottom-navTop)<=dp(8);
        });
        Rect left=handleFrame();
        holdDrag(left.centerX(),left.centerY(),screen.right-bars.right-start.width()/2,bottomY);
        waitFor("handle stays bottom right after release",()->{
            Rect f=frame("EdgeSwitch handle");
            return f!=null&&Math.abs(f.right-(screen.right-bars.right))<=dp(8)
                    &&Math.abs(f.bottom-navTop)<=dp(8);
        });

        // Persisted appearance/behaviour updates are rebound without restarting the service.
        android.content.SharedPreferences prefs=app.getSharedPreferences("sidebar",Context.MODE_PRIVATE);
        prefs.edit().putBoolean("sidebar_handle_horizontal",true).putInt("sidebar_handle_length",86)
                .putInt("sidebar_handle_thickness",12).putInt("sidebar_handle_style",1)
                .putInt("sidebar_handle_color",0xffe85a17).putBoolean("sidebar_handle_lock",true).commit();
        waitFor("handle switches to requested horizontal size",()->{
            Rect f=frame("EdgeSwitch handle");
            return f!=null&&Math.abs(f.width()-dp(106))<=dp(2)&&f.height()==dp(32);
        });
        Rect right=handleFrame();
        holdDrag(right.centerX(),right.centerY(),screen.centerX(),bottomY);
        require(right.equals(handleFrame()),"Locked handle moved");
        // A hold with drag lock must not activate tap mode on release.
        if(findBounds("Close EdgeSwitch panel")!=null)tapVisible("Close EdgeSwitch panel");
        openSidebarHandle();
        tapVisible("Show keyboard");
        waitFor("handle above visible keyboard",()->{
            Rect f=frame("EdgeSwitch handle");
            for(android.view.accessibility.AccessibilityWindowInfo window:ui.getWindows()) {
                if(window.getType()!=android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD)continue;
                Rect ime=new Rect();window.getBoundsInScreen(ime);
                if(!ime.isEmpty()&&ime.top>screen.top&&f!=null&&f.bottom<=ime.top+dp(2))return true;
            }
            return false;
        });
        tapVisible("Hide keyboard");
        waitFor("keyboard dismissal restores saved bottom position",()->right.equals(frame("EdgeSwitch handle")));
        tapVisible("Close EdgeSwitch panel");
    }

    private Rect handleFrame() {
        Rect[] handle={null};
        waitFor("sidebar handle frame",()->(handle[0]=frame("EdgeSwitch handle"))!=null);
        return handle[0];
    }

    private void holdDrag(int x,int y,int endX,int endY) {
        long down=SystemClock.uptimeMillis();
        pointer(down,android.view.MotionEvent.ACTION_DOWN,x,y);
        SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout()+170);
        for(int i=1;i<=12;i++){
            pointer(down,android.view.MotionEvent.ACTION_MOVE,x+(endX-x)*i/12,y+(endY-y)*i/12);
            SystemClock.sleep(25);
        }
        pointer(down,android.view.MotionEvent.ACTION_UP,endX,endY);
        SystemClock.sleep(300);
    }

    private void pointer(long down,int action,int x,int y) {
        android.view.MotionEvent event=android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);
        event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        try{require(ui.injectInputEvent(event,true),"Could not inject test gesture");}finally{event.recycle();}
    }

    private void exerciseSplitThaw() throws Exception {
        final String reader="za.co.edgeswitch.filehandler";
        final String first="Edge Test App", second="Fixture Text Reader";
        // Use real ADB-started Shizuku. The test substitutes only the native launcher receiver.
        Class<?> shizuku=Class.forName("rikka.shizuku.Shizuku");
        java.lang.reflect.Method ping=shizuku.getMethod("pingBinder");
        app.startActivity(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitFor("Shizuku binder",()->Boolean.TRUE.equals(reflect(ping)));
        require(Integer.valueOf(2000).equals(reflect(shizuku.getMethod("getUid"))),"Shizuku must be non-root");
        java.lang.reflect.Method permission=shizuku.getMethod("checkSelfPermission");
        if(!Integer.valueOf(0).equals(reflect(permission))) {
            java.lang.reflect.Method ask=shizuku.getMethod("requestPermission",int.class);
            runOnMainSync(()->reflect(ask,602));
            waitFor("Shizuku permission",()->{
                for(String label:new String[]{"Allow all the time","Always allow","Allow","Allow only this time"}){
                    Rect button=findBounds(label);
                    if(button!=null){tap(button.centerX(),button.centerY());break;}
                }
                return Integer.valueOf(0).equals(reflect(permission));
            });
        }
        app.getSharedPreferences("sidebar",Context.MODE_PRIVATE).edit()
                .putBoolean("enable_shizuku",true).putBoolean("root_app_enable",false).commit();
        shell("pm disable-user --user 0 "+FIXTURE);
        shell("pm disable-user --user 0 "+reader);
        require(packageDisabled(FIXTURE)&&packageDisabled(reader),"Both fixtures must begin frozen");
        tapVisible("Start EdgeSwitch");
        openSidebarHandle();
        if(findBounds("Hide keyboard")==null) tapVisible("Show keyboard");
        shell("input text Edge%sTest");
        tapVisible("Split screen with "+first);
        boundsFor("Choose second app");
        require(packageDisabled(FIXTURE),"Picking the first app thawed it before pair confirmation");
        Class<?> transport=Class.forName("za.co.edgeswitch.sidebar.NativeSplitRequest");
        java.lang.reflect.Method current=transport.getDeclaredMethod("currentSidebar");
        current.setAccessible(true);
        Object sidebar=reflect(current);
        require(sidebar!=null,"No live sidebar was registered by the test transport");
        java.lang.reflect.Field listField=sidebar.getClass().getDeclaredField("list");
        java.lang.reflect.Field searchField=sidebar.getClass().getDeclaredField("search");
        java.lang.reflect.Field firstField=sidebar.getClass().getDeclaredField("splitFirst");
        java.lang.reflect.Field appsField=sidebar.getClass().getDeclaredField("splitApps");
        appsField.setAccessible(true);
        waitFor("asynchronous installed-app list loaded",()->{
            boolean[] loaded={false};
            runOnMainSync(()->{
                try {loaded[0]=appsField.get(sidebar)!=null;}
                catch(IllegalAccessException ex){throw new AssertionError(ex);}
            });
            return loaded[0];
        });
        listField.setAccessible(true);
        searchField.setAccessible(true);
        firstField.setAccessible(true);
        ComponentName readerComponent=new ComponentName(reader,reader+".Launcher");
        ComponentName firstComponent=new ComponentName(FIXTURE,FIXTURE+".FixtureActivity");
        String[] selectionError={null};
        runOnMainSync(()->{
            try {
                Object target=firstField.get(sidebar);
                java.lang.reflect.Field exact=target.getClass().getDeclaredField("name");
                exact.setAccessible(true);
                if(!firstComponent.equals(exact.get(target))) {
                    selectionError[0]="Wrong first selection: "+exact.get(target);
                    return;
                }
                ((android.widget.EditText)searchField.get(sidebar)).setText(reader);
                android.widget.ListView list=(android.widget.ListView)listField.get(sidebar);
                for(int pos=0;pos<list.getCount();pos++){
                    if(!readerComponent.equals(exact.get(list.getItemAtPosition(pos)))) continue;
                    if(!list.performItemClick(null,pos,list.getItemIdAtPosition(pos)))
                        selectionError[0]="No registered row callback";
                    return;
                }
                List<?> all=(List<?>)appsField.get(sidebar);
                boolean found=false;
                for(Object entry:all) if(readerComponent.equals(exact.get(entry))) {found=true;break;}
                selectionError[0]="No exact reader result; row count="+list.getCount()
                        +"; indexed="+found+"; installed launcher count="+all.size();
            } catch (Throwable ex) {selectionError[0]=android.util.Log.getStackTraceString(ex);}
        });
        require(selectionError[0]==null,selectionError[0]);
        java.lang.reflect.Method recorded=transport.getDeclaredMethod("recorded");
        recorded.setAccessible(true);
        String expected=FIXTURE+"/.FixtureActivity + "+reader+"/.Launcher ready=true";
        long end=SystemClock.elapsedRealtime()+90000;
        String received;
        while((received=(String)reflect(recorded)).isEmpty()&&SystemClock.elapsedRealtime()<end)
            SystemClock.sleep(250);
        require(expected.equals(received),"Split handoff: expected "+expected+"; got "+received
                +"; first frozen="+packageDisabled(FIXTURE)+"; second frozen="+packageDisabled(reader));
        require(!packageDisabled(FIXTURE)&&!packageDisabled(reader),"Both fixtures must end enabled");
    }

    private boolean packageDisabled(String pkg) {
        return java.util.Arrays.asList(shell("pm list packages -d --user 0 "+pkg).split("\\R"))
                .contains("package:"+pkg);
    }

    private static Object reflect(java.lang.reflect.Method method,Object... args) {
        try{return method.invoke(null,args);}
        catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
    }

    private void exerciseRowActions() {
        ComponentName target=new ComponentName(FIXTURE,FIXTURE+".FixtureActivity");
        String label="Edge Test App";
        // Simulate an old shortcut ID whose published replacement has the same label.
        app.getSharedPreferences("sidebar",Context.MODE_PRIVATE).edit().putString("user_captured_shortcuts",
                "[{\"pkg\":\"za.co.edgeswitch.testfixture\",\"id\":\"old-fixture-search\","
                +"\"label\":\"Fixture quick search\",\"type\":\"shortcut\"}]").commit();
        app.startActivity(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->EdgeWindowRoot.saveConsent(app));
        tapVisible("Start EdgeSwitch");
        openSidebarHandle();
        tapVisible("Show keyboard");
        shell("input text Edge%sTest");
        boundsFor("Hide keyboard");
        Rect split=boundsFor("Split screen with "+label);
        Rect floating=boundsFor("Open "+label+" in floating window");
        Rect row=boundsFor(label);
        require(split.right<=floating.left && floating.right<=row.left,
                "Search row actions must be left of the app: "+split+" "+floating+" "+row);
        tap(split.centerX(),split.centerY());
        boundsFor("Choose second app");
        boundsFor("Show keyboard");
        require(findBounds("Split screen with "+label)==null,"Split picker recursively shows quick actions");
        tapVisible("Show keyboard");
        boundsFor("Hide keyboard");
        shell("input text com.android.settings");
        boundsFor("Settings");
        tapVisible("Hide keyboard");
        tapVisible("Back to EdgeSwitch");
        boundsFor("Split screen with "+label);
        Rect launch=boundsFor(label);
        tap(launch.centerX(),launch.centerY());
        NativeTaskClient.Task full=waitTask(target,0);
        require(full.mode==1,"Normal app tap did not launch fullscreen");
        openSidebarHandle();
        tapVisible("Recent");
        boundsFor("Split screen with "+label);
        Rect recentLabel=boundsFor(label);
        int x=recentLabel.centerX(),y=recentLabel.centerY();
        shell("input swipe "+x+" "+y+" "+x+" "+y+" 750");
        boundsFor("App shortcuts");
        waitFor("only one visible shortcut alias",()->countVisible("Fixture quick search · "+label+" shortcut")==1);
        tapVisible("Close EdgeSwitch panel");
        waitFor("item menu closed",()->findBounds("App shortcuts")==null);
        openSidebarHandle();
        tapVisible("Open "+label+" in floating window");
        NativeTaskClient.Task floated = waitTask(target, 0);
        waitFor("native popup after row launch", () -> {
            List<NativeTaskClient.Task> rows = new NativeTaskClient(app).list();
            if (rows == null) return false;
            for (NativeTaskClient.Task task : rows) {
                if (task.id == floated.id && task.mode == 5 && !task.frame.isEmpty()) return true;
            }
            return false;
        });
        runOnMainSync(()->FreeformOverlayService.restoreAndStop(app));
        waitFor("row test window cleanup",()->!FreeformOverlayService.hasManaged(app));
    }

    private void openSidebarHandle() {
        Rect[] handle={null};
        waitFor("sidebar handle",()->(handle[0]=frame("EdgeSwitch handle"))!=null);
        tap(handle[0].centerX(),handle[0].centerY());
    }

    private void tapVisible(String name) {
        Rect rect=boundsFor(name);
        tap(rect.centerX(),rect.centerY());
    }

    private Rect boundsFor(String name) {
        Rect[] bounds={null};
        waitFor(name,()->(bounds[0]=findBounds(name))!=null);
        return bounds[0];
    }

    private Rect findBounds(String name) {
        for(android.view.accessibility.AccessibilityWindowInfo window:ui.getWindows()) {
            Rect match=findBounds(window.getRoot(),name);
            if(match!=null)return match;
        }
        return null;
    }

    private int countVisible(String description) {
        int count=0;
        for(android.view.accessibility.AccessibilityWindowInfo window:ui.getWindows())
            count+=countVisible(window.getRoot(),description);
        return count;
    }

    private static int countVisible(android.view.accessibility.AccessibilityNodeInfo node,String description) {
        if(node==null)return 0;
        int count=node.isVisibleToUser()&&description.contentEquals(node.getContentDescription()==null
                ?"":node.getContentDescription())?1:0;
        for(int i=0;i<node.getChildCount();i++)count+=countVisible(node.getChild(i),description);
        return count;
    }

    private static Rect findBounds(android.view.accessibility.AccessibilityNodeInfo node,String name) {
        if(node==null)return null;
        if(node.isVisibleToUser()&&(name.contentEquals(node.getText()==null?"":node.getText())
                ||name.contentEquals(node.getContentDescription()==null?"":node.getContentDescription()))) {
            Rect bounds=new Rect();node.getBoundsInScreen(bounds);
            if(!bounds.isEmpty())return bounds;
        }
        for(int i=0;i<node.getChildCount();i++){
            Rect bounds=findBounds(node.getChild(i),name);
            if(bounds!=null)return bounds;
        }
        return null;
    }

    private void exerciseScreenSleep(){
        ComponentName first=new ComponentName(FIXTURE,FIXTURE+".FixtureActivity");
        ComponentName second=new ComponentName(FIXTURE,FIXTURE+".SecondActivity");
        android.content.SharedPreferences settings=app.getSharedPreferences("sidebar",Context.MODE_PRIVATE);
        app.startActivity(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->EdgeWindowRoot.saveConsent(app));
        shell("locksettings set-disabled false");
        settings.edit().remove(FreeformOverlayService.KEEP_LIVE_SCREEN_OFF).commit();
        shell("am start -W --display 0 -n "+first.flattenToString()+" --ez screen_off_audio true");
        open(first,true);
        NativeTaskClient.Task mini=waitTask(first,-1);
        String miniInstance=instance(mini.id,mini.display,0);
        Rect miniFrame=window(mini.id,true);
        waitPixels(miniFrame,FIRST_COLOR);
        require(!FreeformOverlayService.keepLiveScreenOff(app),"Locked previews must be opt-in");
        sleepCycle(mini,miniInstance,false,true);
        sameLiveTask(mini,first);
        Rect restoredMini=window(mini.id,true);
        require(miniFrame.equals(restoredMini),"Miniature moved after wake");
        waitPixels(restoredMini,FIRST_COLOR);
        require(miniInstance.equals(instance(mini.id,mini.display,0)),"Miniature recreated the app");
        shell("am start -W --display 0 -n "+second.flattenToString());
        open(second, false);
        NativeTaskClient.Task floating = waitTask(second, 0);
        Rect expanded = nativeWindow(floating.id);
        waitPixels(expanded, SECOND_COLOR);
        Rect screenArea = FreeformOverlayService.displayArea(app);
        Rect protectedArea = new Rect(expanded);
        protectedArea.union(FreeformGeometry.caption(expanded, screenArea, dp(40)));
        waitFor("miniature clears native app content and title bar", () -> {
            Rect preview = frame("EdgeSwitch live window " + mini.id);
            return preview != null && !Rect.intersects(protectedArea, preview);
        });
        settings.edit().putBoolean(FreeformOverlayService.KEEP_LIVE_SCREEN_OFF,true).commit();
        sleepCycle(mini, miniInstance, true, false);
        require(expanded.equals(nativeWindow(floating.id)), "Floating bounds changed after wake");
        sameLiveTask(mini, first);
        settings.edit().putBoolean(FreeformOverlayService.KEEP_LIVE_SCREEN_OFF,false).commit();
        sleepCycle(mini, miniInstance, false, false);
        sameLiveTask(mini, first);
        waitPixels(nativeWindow(floating.id), SECOND_COLOR);
        runOnMainSync(()->FreeformOverlayService.restoreAndStop(app));
        waitFor("cleanup clears the window journal",()->!FreeformOverlayService.hasManaged(app));
    }

    private void sleepCycle(NativeTaskClient.Task task,String audioInstance,boolean keep,boolean dropUserPresent){
        android.os.PowerManager power=app.getSystemService(android.os.PowerManager.class);
        Object view=previewObject(task.id);
        require(view!=null,"Expected a live preview before sleep");
        shell("input keyevent KEYCODE_SLEEP");
        try{
            waitFor("screen off",()->!power.isInteractive());
            // Check the actual virtual display output, not just a preference.
            waitFor("locked preview retains its display with correct output",()->sleepOutput(task.id,keep));
            require(previewObject(task.id)==view,"Screen-off replaced the live preview");
            if(keep){
                long from=SystemClock.elapsedRealtime();
                long head=audioPosition(audioInstance,0);
                waitFor("audio playback head advances while the screen is off",
                        ()->!power.isInteractive()&&audioPosition(audioInstance,from+700)>head);
            }
        }finally{
            if (dropUserPresent) registerScreenEvents(false);
            shell("input keyevent KEYCODE_WAKEUP");
            if (dropUserPresent) {
                android.app.KeyguardManager keyguard=app.getSystemService(android.app.KeyguardManager.class);
                waitFor("interactive display still locked",()->power.isInteractive()&&keyguard.isKeyguardLocked());
                SystemClock.sleep(1600);
                require(!previewShown(task.id),"Miniature became visible before unlock");
            }
            shell("wm dismiss-keyguard");
        }
        waitFor("screen interactive after wake",power::isInteractive);
        try {
            waitFor("same visible preview after unlock",()->previewObject(task.id)==view&&previewShown(task.id));
        } finally {
            if (dropUserPresent) registerScreenEvents(true);
        }
    }

    private void registerScreenEvents(boolean includeUserPresent) {
        runOnMainSync(()->{
            try{
                java.lang.reflect.Field active=FreeformOverlayService.class.getDeclaredField("active");
                active.setAccessible(true);
                FreeformOverlayService service=(FreeformOverlayService)((java.lang.ref.Reference<?>)active.get(null)).get();
                require(service!=null,"Expected active window service");
                java.lang.reflect.Field field=FreeformOverlayService.class.getDeclaredField("screen");
                field.setAccessible(true);
                android.content.BroadcastReceiver receiver=(android.content.BroadcastReceiver)field.get(service);
                service.unregisterReceiver(receiver);
                android.content.IntentFilter filter=new android.content.IntentFilter(Intent.ACTION_SCREEN_ON);
                filter.addAction(Intent.ACTION_SCREEN_OFF);
                if(includeUserPresent)filter.addAction(Intent.ACTION_USER_PRESENT);
                filter.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
                service.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
            }catch(ReflectiveOperationException problem){throw new AssertionError(problem);}
        });
    }

    private boolean previewShown(int id) {
        Object mini=previewObject(id);
        if(mini==null)return false;
        boolean[] shown={false};
        runOnMainSync(()->{
            try{
                java.lang.reflect.Field field=mini.getClass().getDeclaredField("view");
                field.setAccessible(true);
                shown[0]=TemporaryFloatingVisibility.isShown((android.view.View)field.get(mini));
            }catch(ReflectiveOperationException problem){throw new AssertionError(problem);}
        });
        return shown[0];
    }

    private long audioPosition(String token,long after){
        long result=-1;
        Matcher m=Pattern.compile("audio "+Pattern.quote(token)+" ([0-9]+) ([0-9]+)")
                .matcher(shell("logcat -d -s EdgeSwitchFixture:I"));
        while(m.find())if(Long.parseLong(m.group(2))>=after)result=Long.parseLong(m.group(1));
        return result;
    }

    private Object previewObject(int id){
        Object[] result={null};
        runOnMainSync(()->{
            try{
                java.lang.reflect.Field active=FreeformOverlayService.class.getDeclaredField("active");
                active.setAccessible(true);
                Object service=((java.lang.ref.Reference<?>)active.get(null)).get();
                if(service==null)return;
                java.lang.reflect.Field minis=service.getClass().getDeclaredField("miniatures");
                minis.setAccessible(true);
                result[0]=((java.util.Map<?,?>)minis.get(service)).get(id);
            }catch(ReflectiveOperationException problem){throw new AssertionError(problem);}
        });
        return result[0];
    }

    private boolean sleepOutput(int id,boolean keep){
        try{
            synchronized(LiveBubbleDisplays.class){
                java.lang.reflect.Field field=LiveBubbleDisplays.class.getDeclaredField("active");
                field.setAccessible(true);
                Object lease=((java.util.Map<?,?>)field.get(null)).get(id);
                if(lease==null)return false;
                java.lang.reflect.Field displayField=lease.getClass().getDeclaredField("display");
                java.lang.reflect.Field fallbackField=lease.getClass().getDeclaredField("surface");
                displayField.setAccessible(true);fallbackField.setAccessible(true);
                android.hardware.display.VirtualDisplay display=
                        (android.hardware.display.VirtualDisplay)displayField.get(lease);
                android.media.ImageReader fallback=(android.media.ImageReader)fallbackField.get(lease);
                return display.getSurface()==(keep?fallback.getSurface():null);
            }
        }catch(ReflectiveOperationException problem){throw new AssertionError(problem);}
    }

    private void exerciseAction() {
        ComponentName target=new ComponentName(FIXTURE,FIXTURE+".SecondActivity");
        Intent edge=new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        app.startActivity(edge);
        waitFor("EdgeSwitch visible",()->shell("dumpsys activity activities").contains("za.co.edgeswitch.sidebar/.MainActivity"));
        runOnMainSync(()->{
            EdgeWindowRoot.saveConsent(app);
            require(FreeformOverlayService.prepare(app),"Could not prepare controls");
        });
        Intent deep=new Intent("za.co.edgeswitch.testfixture.EXACT_ACTION",
                android.net.Uri.parse("edge-test://conversation/17")).setComponent(target)
                .putExtra("marker","original-data").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int result=FreeformOverlayService.openManagedAction(app,FIXTURE,true,()->{
            runOnMainSync(()->app.startActivity(deep));
            return true;
        });
        require(result==FreeformOverlayService.OPEN_VERIFIED,"Exact action window status "+result);
        NativeTaskClient.Task task=waitTask(target,-1);
        waitFor("the original URI and extras arrived",()->shell("logcat -d -s EdgeSwitchFixture:I")
                .contains("exact-action:edge-test://conversation/17:original-data"));
        Rect miniature=window(task.id,true);
        waitPixels(miniature,SECOND_COLOR);
    }

    /** Two real displays: hide one, use the sidebar to restore it, then reopen by normal selection. */
    private void exerciseHiddenMiniatures() {
        ComponentName first = new ComponentName(FIXTURE, FIXTURE + ".FixtureActivity");
        ComponentName second = new ComponentName(FIXTURE, FIXTURE + ".SecondActivity");
        app.startActivity(new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Rect startSidebar = labeledNode("Start EdgeSwitch");
        tap(startSidebar.centerX(), startSidebar.centerY());
        waitFor("sidebar handle", () -> frame("EdgeSwitch handle") != null);
        runOnMainSync(() -> EdgeWindowRoot.saveConsent(app));

        shell("am start -W --display 0 -n " + first.flattenToString());
        open(first, true);
        NativeTaskClient.Task original = waitTask(first, -1);
        String originalInstance = instance(original.id,original.display,0);
        Rect firstFrame = window(original.id, true);
        waitPixels(firstFrame, FIRST_COLOR);
        shell("am start -W --display 0 -n " + second.flattenToString());
        open(second, true);
        NativeTaskClient.Task peer = waitTask(second, -1);
        Rect peerFrame = window(peer.id,true);
        waitPixels(peerFrame, SECOND_COLOR);

        hideBySwipe(original.id);
        waitFor("the swiped thumbnail alone is hidden", () -> hiddenCount() == 1);
        waitPixels(peerFrame, SECOND_COLOR);
        runOnMainSync(TemporaryFloatingVisibility::restoreOnHome);
        require(hiddenCount() == 1, "Home restored an intentionally hidden thumbnail");

        Rect handle = frame("EdgeSwitch handle");
        require(handle != null, "Expected sidebar handle");
        tap(handle.centerX(), handle.centerY());
        labeledNode(app.getString(R.string.hidden_miniatures));
        Rect show = labeledNode(app.getString(R.string.hidden_miniature_show));
        tap(show.centerX(), show.centerY());
        waitFor("per-row Show restores the requested thumbnail", () -> hiddenCount() == 0);
        Rect restored = window(original.id,true);
        waitPixels(restored,FIRST_COLOR);
        require(restored.equals(firstFrame), "After Show the thumbnail did not return to its unoccupied position");
        require(waitTask(first,-1).id == original.id, "Show launched a replacement task");

        hideBySwipe(original.id);
        waitFor("thumbnail can be hidden again", () -> hiddenCount() == 1);
        require(FreeformOverlayService.launcherSelected(app, first) == 1, "Normal search route failed");
        waitFor("normal search reveals the same miniature", () -> hiddenCount() == 0);
        sameLiveTask(original, first);
        Rect selected = window(original.id,true);
        waitPixels(selected,FIRST_COLOR);
        require(originalInstance.equals(instance(original.id,original.display,0)), "Search recreation changed the app instance");

        // This hold exceeds the configured long-press interval, but never invokes a global hide.
        shell("input swipe " + selected.centerX() + " " + selected.centerY() + " " +
                selected.centerX() + " " + selected.centerY() + " " + (FloatingHoldTimes.read(app).menuMillis()+250));
        Rect close = labeledNode("Close window");
        tap(close.centerX(),close.centerY());
        waitFor("long-press Close removes only the selected miniature", () -> frame("EdgeSwitch live window " + original.id) == null);
        sameLiveTask(peer,second);
        waitPixels(peerFrame,SECOND_COLOR);
        runOnMainSync(() -> FreeformOverlayService.restoreAndStop(app));
        waitFor("cleanup clears the window journal", () -> !FreeformOverlayService.hasManaged(app));
    }

    private void hideBySwipe(int taskId) {
        Rect p = window(taskId,true);
        int y = p.bottom - dp(9);
        shell("input swipe " + p.centerX() + " " + y + " " + p.centerX() + " " + Math.max(0,y-dp(94)) + " 130");
    }

    private int hiddenCount() {
        int[] n = new int[1];
        runOnMainSync(() -> n[0] = FreeformOverlayService.listHiddenMiniatures().size());
        return n[0];
    }

    private void sameLiveTask(NativeTaskClient.Task expected, ComponentName component) {
        NativeTaskClient.Task actual = waitTask(component,-1);
        require(actual.id == expected.id && actual.display == expected.display,
                "The same local app task and live display must be retained");
    }

    private Rect labeledNode(String label) {
        Rect[] result = {null};
        waitFor(label, () -> {
            for (android.view.accessibility.AccessibilityWindowInfo win : ui.getWindows()) {
                Rect match = nodeLabel(win.getRoot(),label);
                if (match != null) { result[0] = match; return true; }
            }
            return false;
        });
        return result[0];
    }

    private static Rect nodeLabel(android.view.accessibility.AccessibilityNodeInfo node, String label) {
        if (node == null) return null;
        if (node.isVisibleToUser() && (label.contentEquals(String.valueOf(node.getText()))
                || label.contentEquals(String.valueOf(node.getContentDescription())))) {
            Rect r = new Rect();
            node.getBoundsInScreen(r);
            if (!r.isEmpty()) return r;
        }
        for (int n=0; n<node.getChildCount(); n++) {
            Rect r = nodeLabel(node.getChild(n),label);
            if (r!=null) return r;
        }
        return null;
    }

    private void exerciseMiniaturePlacement() {
        Rect screen = new Rect(0, 0, 400, 800);
        Rect saved = new Rect(260, 24, 380, 324);
        Rect narrowPopup = new Rect(300, 0, 400, 550);
        Rect moved = FreeformGeometry.miniaturePosition(saved, screen,
                java.util.Collections.singletonList(narrowPopup), 48);
        require(moved.equals(new Rect(180, 24, 300, 324)), "Miniature should move to the nearest full-size slot");
        Rect widePopup = new Rect(28, 130, 360, 760);
        Rect compact = FreeformGeometry.miniaturePosition(saved, screen,
                java.util.Collections.singletonList(widePopup), 48);
        require(compact.width() == 48 && compact.height() == 48 && !Rect.intersects(compact, widePopup),
                "Compact preview should fit without covering the popup");
        require(saved.equals(FreeformGeometry.miniaturePosition(saved, screen, java.util.Collections.emptyList(), 48)),
                "The miniature should return to its saved position");
    }

    private void exerciseNativeChildLaunch() {
        ComponentName parent = new ComponentName(FIXTURE, FIXTURE + ".FixtureActivity");
        ComponentName child = new ComponentName(FIXTURE, FIXTURE + ".SecondActivity");
        app.startActivity(new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(() -> EdgeWindowRoot.saveConsent(app));
        shell("am force-stop " + FIXTURE);
        open(parent, false);
        NativeTaskClient.Task original = waitTask(parent, 0);
        require(original.mode == 5, "The cold launch did not open directly in native freeform");
        Rect minimize = control(original.id, R.string.freeform_miniaturize);
        tap(minimize.centerX(), minimize.centerY());
        NativeTaskClient.Task parked = waitTask(parent, -1);
        require(parked.id == original.id, "Minimize replaced the original task");
        Rect miniature = window(parked.id, true);
        waitPixels(miniature, FIRST_COLOR);
        Rect[] ready={null};
        waitFor("attached live miniature content is ready to restore",()->(ready[0]=readyMiniatureTexture(parked.id))!=null);
        require(miniature.contains(ready[0].centerX(),ready[0].centerY()),"Preview content escaped the actual miniature");
        tap(ready[0].centerX(),ready[0].centerY());
        nativeWindow(original.id);
        waitFor("miniature overlay removed after native restore", () -> previewObject(original.id) == null);
        // Android may publish the native task before its managed controls finish returning.
        // Wait for the attached and operable parent, just as the other gesture tests do.
        control(original.id, R.string.freeform_close);
        tapVisible("Open child window");
        waitFor("child opened as a separate floating task", () -> {
            List<NativeTaskClient.Task> rows = new NativeTaskClient(app).list(false);
            if (rows == null) return false;
            for (NativeTaskClient.Task row : rows) {
                if (row.id != original.id && child.flattenToString().equals(row.component)
                        && row.display == 0 && row.mode == 5 && row.visible) return true;
            }
            return false;
        });
        require(waitTask(parent, 0).id == original.id, "The child launch replaced the parent task");
        runOnMainSync(() -> FreeformOverlayService.restoreAndStop(app));
        waitFor("native launch test cleanup", () -> !FreeformOverlayService.hasManaged(app));
        shell("am force-stop " + FIXTURE);
    }

    private void exerciseWindows() {
        ComponentName first = new ComponentName(FIXTURE, FIXTURE + ".FixtureActivity");
        ComponentName second = new ComponentName(FIXTURE, FIXTURE + ".SecondActivity");
        Intent edge = new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        app.startActivity(edge);
        runOnMainSync(() -> EdgeWindowRoot.saveConsent(app));
        // Android 16 overlays its legacy ActionBar over the default fixture editor
        // under enforced edge-to-edge. The existing padded, actionbar-free keyboard
        // fixture puts the actual EditText in visible content, not beneath the caption.
        shell("am start -W --display 0 -n " + first.flattenToString() + " --ez keyboard_fixture true");
        NativeTaskClient.Task start = waitTask(first, 0);
        open(first, false);
        Rect expanded = nativeWindow(start.id);
        waitPixels(expanded, FIRST_COLOR);

        Rect[] title = {null};
        waitFor("native title bar", () -> (title[0] = frame("EdgeSwitch freeform title " + start.id)) != null);
        android.view.View[] retainedGrip={null};
        waitFor("initial attached native resize control",()->(retainedGrip[0]=settledNativeGrip(start.id))!=null);
        swipe(title[0].left + dp(12), title[0].centerY(), -dp(31), dp(60));
        waitFor("native window moved", () -> {
            Rect moved = sampleNativeWindow(start.id);
            return moved != null && Math.abs(moved.top - expanded.top) > dp(20);
        });
        // The native surface can move before the final gesture has been acknowledged
        // and saved. Wait for the actual visible, operable control and its current frame.
        // A prior gesture in flight rejects new input; do not inject into a stale grip.
        control(start.id, R.string.freeform_close);
        Rect moved = nativeWindow(start.id);
        Rect[] grip = {null};
        waitFor("native resize handle follows completed move", () -> {
            Rect actual = frame("EdgeSwitch freeform corner " + start.id);
            if (actual == null || Math.abs(actual.centerX() - moved.right) >= dp(35)
                    || Math.abs(actual.centerY() - moved.bottom) >= dp(35)) return false;
            grip[0] = actual;
            return true;
        });
        android.view.View[] afterMove={null};
        waitFor("completed move reconciled its controls",()->(afterMove[0]=settledNativeGrip(start.id))!=null);
        require(afterMove[0]==retainedGrip[0], "Verified single-window move recreated its resize control");
        swipe(grip[0].centerX(), grip[0].centerY(), -dp(48), -dp(48));
        waitFor("native window resized", () -> {
            Rect resized = sampleNativeWindow(start.id);
            return resized != null && resized.height() < moved.height() - dp(10)
                    && resized.width() < moved.width() - dp(10);
        });
        control(start.id, R.string.freeform_close);
        Rect resized = nativeWindow(start.id);
        android.view.View[] afterResize={null};
        waitFor("completed resize reconciled its controls",()->(afterResize[0]=settledNativeGrip(start.id))!=null);
        require(afterResize[0]==retainedGrip[0], "Verified single-window resize recreated its control");
        Rect minimize = control(start.id, R.string.freeform_miniaturize);
        tap(minimize.centerX(), minimize.centerY());
        NativeTaskClient.Task live = waitTask(first, -1);
        require(live.id == start.id, "Minimize replaced the Android task");
        Rect miniature = window(live.id, true);
        require(controlFrame(live.id, R.string.freeform_miniaturize) == null, "Miniature kept a minimize button");
        require(controlFrame(live.id, R.string.freeform_close) == null, "Miniature kept a close button");
        waitPixels(miniature, FIRST_COLOR);
        waitPixels(miniature, FIRST_PULSE);
        require(live.display == waitTask(first, -1).display, "Minimize allocated another display");
        for (String control : new String[]{"title", "corner", "restore"})
            require(frame("EdgeSwitch freeform " + control + " " + live.id) == null, "Miniature kept a control");

        shell("am start -W --display 0 -n " + second.flattenToString());
        int secondId = waitTask(second, 0).id;
        open(second, true);
        NativeTaskClient.Task secondLive = waitTask(second, -1);
        Rect secondMiniature = window(secondLive.id, true);
        require(secondLive.id == secondId && secondLive.display != live.display, "Two miniatures shared an identity or display");
        require(!Rect.intersects(window(live.id, true), secondMiniature), "Initial miniatures overlap");
        waitPixels(secondMiniature, SECOND_COLOR);

        miniature = window(live.id, true);
        int oldX = miniature.centerX(), oldY = miniature.centerY();
        shell("input draganddrop " + oldX + " " + oldY + " " + (oldX - dp(62)) + " " + (oldY + dp(20)) + " 850");
        waitFor("hold and drag moved the miniature", () -> {
            Rect frame = frame("EdgeSwitch live window " + live.id);
            return frame != null && Math.abs(frame.centerX() - oldX) > dp(20);
        });
        Rect dragged = window(live.id, true);
        tap(dragged.centerX(), dragged.centerY());
        Rect restored = nativeWindow(live.id);
        require(waitTask(first, 0).id == live.id, "Restore replaced the Android task");
        require(FreeformGeometry.near(restored, resized, dp(10)), "Restore changed the saved popup bounds");
        waitPixels(restored, FIRST_COLOR);

        secondMiniature = window(secondLive.id, true);
        tap(secondMiniature.centerX(), secondMiniature.centerY());
        nativeWindow(secondId);
        Rect maximize = control(secondId, R.string.freeform_maximize);
        tap(maximize.centerX(), maximize.centerY());
        waitFor("the same second task reached fullscreen", () -> {
            List<NativeTaskClient.Task> rows = new NativeTaskClient(app).list(false);
            if (rows == null) return false;
            for (NativeTaskClient.Task row : rows) {
                if (row.id == secondId && row.display == 0 && row.mode == 1 && row.visible) return true;
            }
            return false;
        });

        // Fullscreen publication can precede its final control transition.
        // Do not press the exposed editor while the previous operation is still committing.
        control(live.id, R.string.freeform_close);
        Rect target = nativeWindow(live.id);
        Rect[] input = {null};
        waitFor("fixture text field in its native window", () -> (input[0]=nativeEditor(target))!=null);
        android.util.Log.i("Edge103Test","Native editor tap "+input[0]+" within "+target);
        tap(input[0].centerX(), input[0].centerY());
        // A first tap on an inactive freeform task can be consumed by Android's focus
        // transition. Re-observe the actual editor and make a second genuine touch
        // only if the keyboard has not appeared; never request IME through app internals.
        long keyboardDeadline=SystemClock.elapsedRealtime()+3500;
        while(!nativeImeShown()&&SystemClock.elapsedRealtime()<keyboardDeadline) SystemClock.sleep(200);
        if(!nativeImeShown()){
            Rect secondTarget=nativeWindow(live.id);
            waitFor("editor visible after native focus change",()->(input[0]=nativeEditor(secondTarget))!=null);
            android.util.Log.i("Edge103Test","Retry actual native editor tap "+input[0]+" within "+secondTarget);
            tap(input[0].centerX(),input[0].centerY());
        }
        try{
            waitFor("native keyboard visible", this::nativeImeShown);
        }catch(AssertionError failure){
            android.util.Log.i("Edge103Test",shell("dumpsys input_method"));
            android.util.Log.i("Edge103Test",java.util.Arrays.stream(shell("dumpsys window").split("\\n")).filter(line->line.contains("mCurrentFocus")||line.contains("mFocusedApp")||line.contains("imeInputTarget")).collect(java.util.stream.Collectors.joining("\n")));
            throw failure;
        }
        shell("input text EdgeSwitchKeyboard");
        waitFor("fixture received keyboard input", () ->
                shell("logcat -d -s EdgeSwitchFixture:I").contains("typed EdgeSwitchKeyboard"));
        shell("input keyevent KEYCODE_BACK");

        runOnMainSync(() -> FreeformOverlayService.restoreAndStop(app));
        waitFor("recovery cleared the journal", () -> !FreeformOverlayService.hasManaged(app));
    }

    private Rect readyMiniatureTexture(int id){
        Rect[] result={null};
        runOnMainSync(()->{
            try{
                java.lang.reflect.Field active=FreeformOverlayService.class.getDeclaredField("active");
                active.setAccessible(true);Object service=((java.lang.ref.Reference<?>)active.get(null)).get();
                if(service==null)return;
                java.lang.reflect.Field busy=service.getClass().getDeclaredField("busy");
                java.lang.reflect.Field dragging=service.getClass().getDeclaredField("dragging");
                java.lang.reflect.Field minis=service.getClass().getDeclaredField("miniatures");
                for(java.lang.reflect.Field f:new java.lang.reflect.Field[]{busy,dragging,minis})f.setAccessible(true);
                if(busy.getBoolean(service)||dragging.getInt(service)>0)return;
                Object mini=((java.util.Map<?,?>)minis.get(service)).get(id);
                if(mini==null)return;
                java.lang.reflect.Field small=mini.getClass().getDeclaredField("miniature");
                java.lang.reflect.Field texture=mini.getClass().getDeclaredField("texture");
                java.lang.reflect.Field placeholder=mini.getClass().getDeclaredField("previewPlaceholder");
                for(java.lang.reflect.Field f:new java.lang.reflect.Field[]{small,texture,placeholder})f.setAccessible(true);
                android.view.TextureView v=(android.view.TextureView)texture.get(mini);
                android.view.View overlay=(android.view.View)placeholder.get(mini);
                if(!small.getBoolean(mini)||!v.isShown()||!v.isLaidOut()||!v.isAvailable()||overlay.isShown())return;
                int[] at=new int[2];v.getLocationOnScreen(at);
                result[0]=new Rect(at[0],at[1],at[0]+v.getWidth(),at[1]+v.getHeight());
            }catch(ReflectiveOperationException e){throw new AssertionError("Miniature observation failed",e);}
        });
        return result[0];
    }

    private boolean nativeImeShown(){
        return shell("dumpsys input_method").matches("(?s).*(mInputShown=true|mIsInputViewShown=true|mShowRequested=true).*");
    }

    private Rect nativeEditor(Rect target){
        for(android.view.accessibility.AccessibilityWindowInfo window:ui.getWindows()){
            Rect field=editableBounds(window.getRoot(),target);
            if(field!=null)return field;
        }
        return null;
    }

    /** The real attached control after its final render, not an intermediate task frame. */
    private android.view.View settledNativeGrip(int task) {
        android.view.View[] found={null};
        runOnMainSync(()->{
            try {
                java.lang.reflect.Field active=FreeformOverlayService.class.getDeclaredField("active");
                active.setAccessible(true);
                Object service=((java.lang.ref.Reference<?>)active.get(null)).get();
                if(service==null)return;
                java.lang.reflect.Field busy=service.getClass().getDeclaredField("busy");
                java.lang.reflect.Field refreshing=service.getClass().getDeclaredField("refreshing");
                java.lang.reflect.Field signature=service.getClass().getDeclaredField("signature");
                java.lang.reflect.Field decorations=service.getClass().getDeclaredField("decorations");
                for(java.lang.reflect.Field f:new java.lang.reflect.Field[]{busy,refreshing,signature,decorations})f.setAccessible(true);
                if(busy.getBoolean(service)||refreshing.getBoolean(service)||((String)signature.get(service)).isEmpty())return;
                Object d=((java.util.Map<?,?>)decorations.get(service)).get(task);
                if(d==null)return;
                java.lang.reflect.Field corner=d.getClass().getDeclaredField("corner");
                corner.setAccessible(true);
                android.view.View v=(android.view.View)corner.get(d);
                if(v!=null&&v.isAttachedToWindow()&&v.isShown()&&v.isLaidOut())found[0]=v;
            }catch(ReflectiveOperationException e){throw new AssertionError("Native control observation failed",e);}
        });
        return found[0];
    }

    private Rect sampleNativeWindow(int id) {
        List<NativeTaskClient.Task> rows = new NativeTaskClient(app).list();
        if (rows == null) return null;
        for (NativeTaskClient.Task task : rows) {
            if (task.id == id && task.mode == 5 && task.display == 0 && task.visible && !task.frame.isEmpty())
                return task.frame;
        }
        return null;
    }

    private Rect nativeWindow(int id) {
        Rect[] found = {null};
        waitFor("native popup frame for task " + id, () -> (found[0] = sampleNativeWindow(id)) != null);
        return found[0];
    }

    private void open(ComponentName component, boolean miniature) {
        runOnMainSync(() -> require(FreeformOverlayService.prepare(app), "Could not start controls"));
        require(FreeformOverlayService.openManaged(app, component, miniature) == FreeformOverlayService.OPEN_VERIFIED,
                "Window engine could not open " + component);
    }

    private NativeTaskClient.Task waitTask(ComponentName name, int display) {
        NativeTaskClient.Task[] match = {null};
        waitFor("task " + name + " on display " + display, () -> {
            List<NativeTaskClient.Task> tasks = new NativeTaskClient(app).list(false);
            if (tasks == null) return false;
            for (NativeTaskClient.Task task : tasks) {
                if (task.component.equals(name.flattenToString()) && (display < 0 ? task.display > 0 : display == task.display)) {
                    match[0] = task;
                    return true;
                }
            }
            return false;
        });
        return match[0];
    }

    private String instance(int task, int display, long after) {
        Pattern state = Pattern.compile("state " + task + " " + display + " ([a-z0-9-]+) (\\d+)");
        String[] token = {null};
        waitFor("fixture activity instance on display " + display, () -> {
            Matcher records = state.matcher(shell("logcat -d -s EdgeSwitchFixture:I"));
            while (records.find()) {
                if (Long.parseLong(records.group(2)) >= after) token[0] = records.group(1);
            }
            return token[0] != null;
        });
        return token[0];
    }

    private Rect window(int id, boolean small) {
        Rect[] match = {null};
        waitFor((small ? "miniature " : "expanded ") + id, () -> {
            Rect bounds = frame("EdgeSwitch live window " + id);
            if (bounds == null || (small ? bounds.width() > dp(124) : bounds.width() < dp(150))) return false;
            match[0] = bounds;
            return true;
        });
        return match[0];
    }

    private Rect frame(String name) {
        Rect found = null;
        for (WindowFrameLookup.Window window : WindowFrameLookup.parse(shell("dumpsys window -a windows"))) {
            if (window.valid() && window.name.equals(name)) {
                require(found == null, "Duplicate overlay " + name);
                found = new Rect(window.frame[0], window.frame[1], window.frame[2], window.frame[3]);
            }
        }
        return found;
    }

    private void waitPixels(Rect bounds, int expected) {
        int[] last = {0};
        try {
            waitFor("fixture pixels inside " + bounds, () -> {
            Bitmap screen = ui.takeScreenshot();
            if (screen == null) return false;
            try {
                int pixel = screen.getPixel(bounds.centerX(), bounds.centerY());
                last[0] = pixel;
                return Math.abs(Color.red(pixel) - Color.red(expected)) < 25
                        && Math.abs(Color.green(pixel) - Color.green(expected)) < 25
                        && Math.abs(Color.blue(pixel) - Color.blue(expected)) < 25;
            } finally { screen.recycle(); }
            });
        } catch (AssertionError failure) {
            throw new AssertionError(failure.getMessage() + " expected "
                    + Integer.toHexString(expected) + " last observed " + Integer.toHexString(last[0]), failure);
        }
    }

    private void swipe(int x, int y, int dx, int dy) {
        shell("input swipe " + x + " " + y + " " + (x + dx) + " " + (y + dy) + " 450");
    }

    private static Rect editableBounds(android.view.accessibility.AccessibilityNodeInfo node, Rect target) {
        if (node == null) return null;
        if (node.isEditable() && node.isVisibleToUser() && FIXTURE.equals(String.valueOf(node.getPackageName()))) {
            Rect field = new Rect();
            node.getBoundsInScreen(field);
            if (field.intersect(target) && !field.isEmpty()) return field;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            Rect field = editableBounds(node.getChild(i), target);
            if (field != null) return field;
        }
        return null;
    }

    private Rect control(int task, int resource) {
        Rect[] found = {null};
        waitFor(app.getString(resource), () -> (found[0] = controlFrame(task, resource)) != null);
        return found[0];
    }

    /** Find the visible control's actual coordinates, then inject the same tap or drag as a user. */
    private Rect controlFrame(int task, int resource) {
        Rect[] found = {null};
        runOnMainSync(() -> {
            try {
                java.lang.reflect.Field active = FreeformOverlayService.class.getDeclaredField("active");
                active.setAccessible(true);
                Object service = ((java.lang.ref.Reference<?>) active.get(null)).get();
                if (service == null) return;
                java.lang.reflect.Field displayWindows = service.getClass().getDeclaredField("miniatures");
                java.lang.reflect.Field busy = service.getClass().getDeclaredField("busy");
                displayWindows.setAccessible(true);
                busy.setAccessible(true);
                if (busy.getBoolean(service)) return;
                Object window = ((java.util.Map<?, ?>) displayWindows.get(service)).get(task);
                android.view.View view;
                if (window == null) {
                    java.lang.reflect.Field decorations = service.getClass().getDeclaredField("decorations");
                    decorations.setAccessible(true);
                    Object decor = ((java.util.Map<?, ?>) decorations.get(service)).get(task);
                    if (decor == null) return;
                    java.lang.reflect.Field title = decor.getClass().getDeclaredField("title");
                    title.setAccessible(true);
                    view = (android.view.View) title.get(decor);
                } else {
                    java.lang.reflect.Field content = window.getClass().getDeclaredField("view");
                    content.setAccessible(true);
                    view = (android.view.View) content.get(window);
                }
                if (view == null) return;
                java.util.ArrayList<android.view.View> children = new java.util.ArrayList<>();
                view.findViewsWithText(children, app.getText(resource),
                        android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
                for (android.view.View child : children) {
                    if (!child.isShown() || !child.isLaidOut()) continue;
                    int[] coords = new int[2];
                    child.getLocationOnScreen(coords);
                    found[0] = new Rect(coords[0], coords[1],
                            coords[0] + child.getWidth(), coords[1] + child.getHeight());
                    break;
                }
            } catch (ReflectiveOperationException failure) {
                throw new AssertionError("Could not locate the attached window control", failure);
            }
        });
        return found[0];
    }

    private int dp(int n) { return Math.round(n * app.getResources().getDisplayMetrics().density); }
    private void tap(int x, int y) { shell("input tap " + x + " " + y); }

    private String shell(String command) {
        try (InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command));
             ByteArrayOutputStream result = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = input.read(buffer)) != -1) result.write(buffer, 0, n);
            return new String(result.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Emulator command failed", ex);
        }
    }

    private static String root(String command) {
        // UiAutomation splits argv itself. The fixed test components and APK path have no spaces.
        return "su 0 " + command.replace("'", "").replace(" 2>&1", "");
    }

    private void installTransport() {
        FreeformTestTransport.install(new NativeTaskClient.Transport() {
            @Override public String read(String command) { return shell(root(command)); }
            @Override public NativeTaskClient.Pipe open(String command) {
                ParcelFileDescriptor[] pipes = ui.executeShellCommandRw(root(command));
                InputStream output = new ParcelFileDescriptor.AutoCloseInputStream(pipes[0]);
                OutputStream input = new ParcelFileDescriptor.AutoCloseOutputStream(pipes[1]);
                return new NativeTaskClient.Pipe() {
                    @Override public InputStream output() { return output; }
                    @Override public OutputStream input() { return input; }
                    @Override public boolean alive() { return pipes[0].getFileDescriptor().valid(); }
                    @Override public void close() {
                        try { input.close(); } catch (IOException ignored) {}
                        try { output.close(); } catch (IOException ignored) {}
                    }
                };
            }
        });
    }

    private static void waitFor(String description, BooleanSupplier check) {
        long deadline = SystemClock.elapsedRealtime() + 30000;
        do {
            if (check.getAsBoolean()) return;
            SystemClock.sleep(200);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Timed out waiting for " + description);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}

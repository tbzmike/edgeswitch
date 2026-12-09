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
    private boolean actionOnly, miniatureOnly, screenOnly, videoOnly;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        actionOnly=arguments!=null&&"true".equals(arguments.getString("actionOnly"));
        miniatureOnly=arguments!=null&&"true".equals(arguments.getString("miniatureOnly"));
        screenOnly=arguments!=null&&"true".equals(arguments.getString("screenOnly"));
        videoOnly=arguments!=null&&"true".equals(arguments.getString("videoOnly"));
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
            if(videoOnly) exerciseScreenVideo();
            else if(screenOnly) exerciseScreenSleep();
            else if (miniatureOnly) exerciseHiddenMiniatures();
            else if (actionOnly) exerciseAction();
            else exerciseWindows();
            result.putString("stream",videoOnly?"\nScreen-off miniature video frames and audio both advanced.\n":screenOnly?"\nScreen-off miniature, floating and playback checks passed.\n":miniatureOnly?"\nEdgeSwitch hidden miniature checks passed.\n":
                    actionOnly?"\nExact action miniature runtime check passed.\n":"\nEdgeSwitch live window checks passed.\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "\n" + android.util.Log.getStackTraceString(failure) + "\n");
            finish(Activity.RESULT_CANCELED, result);
        } finally {
            FreeformTestTransport.install(null);
        }
    }

    private void exerciseScreenVideo(){
        ComponentName first=new ComponentName(FIXTURE,FIXTURE+".FixtureActivity");
        android.content.SharedPreferences settings=app.getSharedPreferences("sidebar",Context.MODE_PRIVATE);
        app.startActivity(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->EdgeWindowRoot.saveConsent(app));
        settings.edit().putBoolean(FreeformOverlayService.KEEP_LIVE_SCREEN_OFF,true).commit();
        shell("am start -W --display 0 -n "+first.flattenToString()+" --ez screen_off_audio true --ez screen_off_video true");
        open(first,true);
        NativeTaskClient.Task mini=waitTask(first,-1);
        String token=instance(mini.id,mini.display,0);
        Rect initial=window(mini.id,true);
        waitFor("decoded video frames in miniature while awake",()->mediaPosition("video",token,0)>=6);
        android.os.PowerManager power=app.getSystemService(android.os.PowerManager.class);
        shell("input keyevent KEYCODE_SLEEP");
        try{
            waitFor("physical screen off",()->!power.isInteractive());
            waitFor("virtual display retained with non-recording output",()->sleepOutput(mini.id,true));
            long since=SystemClock.elapsedRealtime();
            android.util.Log.i("EdgeSwitchFixture","confirmed physical screen off at "+since);
            waitFor("a decoded frame and audio after physical screen off",()->!power.isInteractive()
                    &&mediaPosition("video",token,since)>=0&&mediaPosition("audio",token,since)>=0);
            // Establish a new baseline after sleep, so a queued pre-sleep
            // frame, or advancing media time without rendered images, cannot pass.
            long frames=mediaPosition("video",token,since),audio=mediaPosition("audio",token,since);
            long later=SystemClock.elapsedRealtime()+1000;
            waitFor("newly rendered video frames and audio advance together while off",()->!power.isInteractive()
                    &&mediaPosition("video",token,later)>=frames+3
                    &&mediaPosition("audio",token,later)>audio);
        }catch(AssertionError missing){
            String wm=shell("dumpsys window windows");
            int k=wm.indexOf(FIXTURE);
            if(k>=0)android.util.Log.i("EdgeSwitchFixture","window evidence after off: "
                    +wm.substring(Math.max(0,k-80),Math.min(wm.length(),k+2100)));
            String tasks=shell("dumpsys activity activities");
            for(String line:tasks.split("\\n")){
                if(line.contains(FIXTURE)||line.contains("mDisplayId="))android.util.Log.i("EdgeSwitchFixture",line.trim());
            }
            throw missing;
        }finally{
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
        }
        sameLiveTask(mini,first);
        require(initial.equals(window(mini.id,true)),"Miniature changed position after wake");
        require(token.equals(instance(mini.id,mini.display,0)),"Screen-off playback recreated the app");
        runOnMainSync(()->FreeformOverlayService.restoreAndStop(app));
        waitFor("cleanup clears the window journal",()->!FreeformOverlayService.hasManaged(app));
    }

    private void exerciseScreenSleep(){
        ComponentName first=new ComponentName(FIXTURE,FIXTURE+".FixtureActivity");
        ComponentName second=new ComponentName(FIXTURE,FIXTURE+".SecondActivity");
        android.content.SharedPreferences settings=app.getSharedPreferences("sidebar",Context.MODE_PRIVATE);
        app.startActivity(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->EdgeWindowRoot.saveConsent(app));
        settings.edit().remove(FreeformOverlayService.KEEP_LIVE_SCREEN_OFF).commit();
        shell("am start -W --display 0 -n "+first.flattenToString()+" --ez screen_off_audio true");
        open(first,true);
        NativeTaskClient.Task mini=waitTask(first,-1);
        String miniInstance=instance(mini.id,mini.display,0);
        Rect miniFrame=window(mini.id,true);
        waitPixels(miniFrame,FIRST_COLOR);
        sleepCycle(mini,miniInstance,true);
        sameLiveTask(mini,first);
        Rect restoredMini=window(mini.id,true);
        require(miniFrame.equals(restoredMini),"Miniature moved after wake");
        waitPixels(restoredMini,FIRST_COLOR);
        require(miniInstance.equals(instance(mini.id,mini.display,0)),"Miniature recreated the app");
        shell("am start -W --display 0 -n "+second.flattenToString());
        open(second,false);
        NativeTaskClient.Task floating=waitTask(second,-1);
        String floatingInstance=instance(floating.id,floating.display,0);
        Rect expanded=window(floating.id,false);
        waitPixels(expanded,SECOND_COLOR);
        sleepCycle(floating,miniInstance,true);
        sameLiveTask(floating,second);
        Rect restored=window(floating.id,false);
        require(expanded.equals(restored),"Floating bounds changed after wake");
        waitPixels(restored,SECOND_COLOR);
        require(floatingInstance.equals(instance(floating.id,floating.display,0)),"Floating app recreated");
        sameLiveTask(mini,first);
        settings.edit().putBoolean(FreeformOverlayService.KEEP_LIVE_SCREEN_OFF,false).commit();
        sleepCycle(floating,miniInstance,false);
        sameLiveTask(floating,second);
        sameLiveTask(mini,first);
        waitPixels(window(floating.id,false),SECOND_COLOR);
        runOnMainSync(()->FreeformOverlayService.restoreAndStop(app));
        waitFor("cleanup clears the window journal",()->!FreeformOverlayService.hasManaged(app));
    }

    private void sleepCycle(NativeTaskClient.Task task,String audioInstance,boolean keep){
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
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
        }
        waitFor("screen interactive after wake",power::isInteractive);
        waitFor("same preview after unlock",()->previewObject(task.id)==view);
    }

    private long audioPosition(String token,long after){return mediaPosition("audio",token,after);}
    private long mediaPosition(String type,String token,long after){
        long result=-1;
        Matcher m=Pattern.compile(type+" "+Pattern.quote(token)+" ([0-9]+) ([0-9]+)")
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
        Rect startSidebar = labeledNode("Start sidebar");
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

    private void exerciseWindows() {
        ComponentName first = new ComponentName(FIXTURE, FIXTURE + ".FixtureActivity");
        ComponentName second = new ComponentName(FIXTURE, FIXTURE + ".SecondActivity");
        Intent edge = new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        app.startActivity(edge);
        runOnMainSync(() -> EdgeWindowRoot.saveConsent(app));
        shell("am start -W --display 0 -n " + first.flattenToString());
        NativeTaskClient.Task start = waitTask(first, 0);
        String instance = instance(start.id, 0, 0);
        long beforeFloat = SystemClock.elapsedRealtime();
        open(first, false);
        NativeTaskClient.Task live = waitTask(first, -1);
        require(start.id == live.id, "Floating changed the Android task");
        require(instance.equals(instance(start.id, live.display, beforeFloat)), "Floating recreated the fixture activity");
        Rect expanded = window(live.id, false);
        waitPixels(expanded, FIRST_COLOR);

        Rect move = control(live.id, R.string.freeform_move);
        swipe(move.centerX(), move.centerY(), -dp(31), dp(60));
        waitFor("expanded window moved", () -> {
            Rect moved = frame("EdgeSwitch live window " + live.id);
            return moved != null && Math.abs(moved.top - expanded.top) > dp(20);
        });
        Rect moved = window(live.id, false);
        Rect grip = control(live.id, R.string.freeform_resize);
        swipe(grip.centerX(), grip.centerY(), -dp(48), -dp(48));
        waitFor("expanded window resized", () -> {
            Rect resized = frame("EdgeSwitch live window " + live.id);
            return resized != null && resized.height() < moved.height() - dp(10);
        });
        Rect minimize = control(live.id, R.string.freeform_miniaturize);
        tap(minimize.centerX(), minimize.centerY());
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
        Rect restored = window(live.id, false);
        require(live.display == waitTask(first, -1).display, "Restore moved the task off its existing live display");
        waitPixels(restored, FIRST_COLOR);

        secondMiniature = window(secondLive.id, true);
        tap(secondMiniature.centerX(), secondMiniature.centerY());
        Rect maximize = control(secondLive.id, R.string.freeform_maximize);
        tap(maximize.centerX(), maximize.centerY());
        NativeTaskClient.Task fullscreen = waitTask(second, 0);
        require(fullscreen.id == secondId && fullscreen.mode == 1, "Maximize changed task or did not reach fullscreen");

        // The keyboard button returns the exact task to native freeform input.
        Rect keyboard = control(live.id, R.string.freeform_keyboard);
        tap(keyboard.centerX(), keyboard.centerY());
        require(waitTask(first, 0).id == live.id, "Keyboard handoff replaced the task");
        Rect[] nativeFrame = {null};
        waitFor("native floating app frame", () -> {
            List<NativeTaskClient.Task> rows = new NativeTaskClient(app).list();
            if (rows == null) return false;
            for (NativeTaskClient.Task row : rows) {
                if (row.id == live.id && row.mode == 5 && row.display == 0 && !row.frame.isEmpty()) {
                    nativeFrame[0] = row.frame;
                    return true;
                }
            }
            return false;
        });
        Rect target = nativeFrame[0];
        Rect[] input = {null};
        waitFor("fixture text field in its native window", () -> {
            for (android.view.accessibility.AccessibilityWindowInfo window : ui.getWindows()) {
                Rect field = editableBounds(window.getRoot(), target);
                if (field != null) {
                    input[0] = field;
                    return true;
                }
            }
            return false;
        });
        tap(input[0].centerX(), input[0].centerY());
        waitFor("native keyboard visible", () -> shell("dumpsys input_method")
                .matches("(?s).*(mInputShown=true|mIsInputViewShown=true|mShowRequested=true).*"));
        shell("input text EdgeSwitchKeyboard");
        waitFor("fixture received keyboard input", () ->
                shell("logcat -d -s EdgeSwitchFixture:I").contains("typed EdgeSwitchKeyboard"));
        shell("input keyevent KEYCODE_BACK");

        require(instance.equals(instance(start.id, 0, beforeFloat)), "Native input handoff recreated the fixture activity");
        runOnMainSync(() -> FreeformOverlayService.restoreAndStop(app));
        waitFor("recovery cleared the journal", () -> !FreeformOverlayService.hasManaged(app));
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
                if (window == null) return;
                java.lang.reflect.Field content = window.getClass().getDeclaredField("view");
                content.setAccessible(true);
                android.view.View view = (android.view.View) content.get(window);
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

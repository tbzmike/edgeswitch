package za.co.edgeswitch.iconstest;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

public final class IconPackDeviceTest extends Instrumentation {
    private static final String EDGE = "za.co.edgeswitch.sidebar";
    private static final String FIXTURE = "za.co.edgeswitch.iconfixture";
    @Override public void onCreate(Bundle b) { super.onCreate(b); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        SharedPreferences prefs = getTargetContext().getSharedPreferences("sidebar",0);
        String prior = prefs.getString("icon_pack",null);
        int code = Activity.RESULT_CANCELED;
        try {
            prefs.edit().remove("icon_pack").commit();
            Activity settings = startActivitySync(new Intent().setComponent(new ComponentName(EDGE, EDGE+".MainActivity"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Class<?> packs=settings.getClassLoader().loadClass(EDGE+".IconPacks");
            Method installed=packs.getDeclaredMethod("installed",Context.class);
            installed.setAccessible(true);
            java.util.Map<?,?> discovered=(java.util.Map<?,?>)installed.invoke(null,settings);
            require(discovered.containsKey(FIXTURE),"No visible fixture pack: "+discovered.keySet());
            openPicker(settings);
            choose("EdgeSwitch Test Icons");
            require(FIXTURE.equals(prefs.getString("icon_pack",null)), "Tap did not save selected icon pack");

            ClassLoader loader = settings.getClassLoader();
            Method load = loader.loadClass(EDGE+".IconPacks").getDeclaredMethod("load",Context.class,String.class);
            load.setAccessible(true);
            Object map = load.invoke(null,settings,FIXTURE);
            require(map != null,"Could not parse local appfilter");
            Method resolve = map.getClass().getDeclaredMethod("resolve",String.class,String.class);
            resolve.setAccessible(true);
            require(color((Drawable)resolve.invoke(map,"com.android.settings","com.android.settings.Settings")) == 0xffe0a316,
                    "Exact launcher component did not resolve to fixture drawable");
            require(color((Drawable)resolve.invoke(map,"com.android.settings","com.android.settings.SettingsAlias")) == 0xff125aa4,
                    "Distinct launcher alias did not receive distinct icon");
            require(color((Drawable)resolve.invoke(map,"com.android.settings",null)) == 0xffe0a316,
                    "Shortcut package fallback did not resolve");
            require(resolve.invoke(map,"com.example.missing","com.example.missing.Missing") == null,
                    "Missing pack drawable did not permit original icon fallback");
            require(load.invoke(null,settings,"za.co.edgeswitch.missing") == null,"Unavailable pack did not fall back");

            openPicker(settings);
            choose("System icons");
            require(!prefs.contains("icon_pack"), "System icons reset did not clear pack");
            result.putString("stream","\nPASS: chose installed icon pack in EdgeSwitch settings, resolved exact and fallback icons, and reset to System icons.\n");
            code = Activity.RESULT_OK;
        } catch (Throwable error) {
            result.putString("stream","\nFAIL: "+android.util.Log.getStackTraceString(error));
        } finally {
            if (prior == null) prefs.edit().remove("icon_pack").commit();
            else prefs.edit().putString("icon_pack",prior).commit();
        }
        finish(code,result);
    }

    private void openPicker(Activity settings) {
        AtomicBoolean clicked = new AtomicBoolean();
        runOnMainSync(() -> {
            View row = findRow(settings.getWindow().getDecorView());
            if (row != null) clicked.set(row.performClick());
        });
        require(clicked.get(),"No Icon pack entry in settings");
    }

    private void choose(String label) {
        long end = SystemClock.elapsedRealtime()+60000;
        do {
            AtomicBoolean clicked=new AtomicBoolean();
            runOnMainSync(()->{
                for(View window:android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                    android.widget.ListView list=optionList(window,label);
                    if(list==null) continue;
                    for(int i=0;i<list.getChildCount();i++) {
                        View option=list.getChildAt(i);
                        if(hasLabel(option,label)) {
                            int position=list.getPositionForView(option);
                            clicked.set(list.performItemClick(option,position,list.getItemIdAtPosition(position)));
                            return;
                        }
                    }
                }
            });
            if(clicked.get()) return;
            SystemClock.sleep(250);
        } while (SystemClock.elapsedRealtime()<end);
        throw new AssertionError("No tappable chooser option: "+label);
    }

    private static android.widget.ListView optionList(View root,String label) {
        if(root instanceof android.widget.ListView&&hasLabel(root,label)) return (android.widget.ListView)root;
        if(root instanceof ViewGroup) for(int i=0;i<((ViewGroup)root).getChildCount();i++) {
            android.widget.ListView list=optionList(((ViewGroup)root).getChildAt(i),label);
            if(list!=null) return list;
        }
        return null;
    }
    private static boolean hasLabel(View root,String label) {
        if(root instanceof TextView&&label.contentEquals(((TextView)root).getText())) return true;
        if(root instanceof ViewGroup) for(int i=0;i<((ViewGroup)root).getChildCount();i++)
            if(hasLabel(((ViewGroup)root).getChildAt(i),label)) return true;
        return false;
    }

    private static View findRow(View v) {
        if (v instanceof TextView && v.isClickable()
                && String.valueOf(((TextView)v).getText()).startsWith("Icon pack")) return v;
        if (v instanceof ViewGroup) for (int i=0;i<((ViewGroup)v).getChildCount();i++) {
            View result = findRow(((ViewGroup)v).getChildAt(i));
            if (result != null) return result;
        }
        return null;
    }

    private static AccessibilityNodeInfo findOption(AccessibilityNodeInfo node,String text) {
        if (node == null) return null;
        if (text.contentEquals(String.valueOf(node.getText())) && node.isClickable()) return node;
        for (int i=0;i<node.getChildCount();i++) {
            AccessibilityNodeInfo found = findOption(node.getChild(i),text);
            if (found != null) return found;
        }
        return null;
    }

    private static int color(Drawable icon) {
        require(icon != null,"Expected a pack drawable");
        Bitmap b = Bitmap.createBitmap(10,10,Bitmap.Config.ARGB_8888);
        icon.setBounds(0,0,10,10);
        icon.draw(new Canvas(b));
        int c = b.getPixel(5,5);
        b.recycle();
        return c;
    }
    private static void require(boolean pass,String message) { if (!pass) throw new AssertionError(message); }
}

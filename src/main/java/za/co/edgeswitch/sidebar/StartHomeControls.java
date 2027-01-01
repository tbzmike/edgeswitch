package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.widget.Toast;

final class StartHomeControls {
    static final String LABEL="Home-screen Start controls";
    static final String SHORTCUT_ID="start_edgeswitch";
    private StartHomeControls(){}
    static void show(Activity a){
        new AlertDialog.Builder(a).setTitle(LABEL)
                .setItems(new String[]{"Add Start widget","Add Start shortcut"},(d,i)->{
                    if(i==0)pinWidget(a);else pinShortcut(a);
                })
                .setNegativeButton("Close",null).show();
    }
    private static void pinWidget(Activity a){
        try{
            AppWidgetManager m=AppWidgetManager.getInstance(a);
            if(m!=null&&m.isRequestPinAppWidgetSupported()
                    &&m.requestPinAppWidget(new ComponentName(a,StartSidebarWidget.class),null,null))return;
        }catch(RuntimeException unsupported){}
        note(a,"Long-press your Home screen, open Widgets, then choose EdgeSwitch → Start EdgeSwitch.");
    }
    private static void pinShortcut(Activity a){
        try{
            ShortcutManager m=a.getSystemService(ShortcutManager.class);
            if(m!=null&&m.isRequestPinShortcutSupported()
                    &&m.requestPinShortcut(new ShortcutInfo.Builder(a,SHORTCUT_ID).build(),null))return;
        }catch(RuntimeException unsupported){}
        note(a,"Long-press the EdgeSwitch app icon and drag Start EdgeSwitch to Home.");
    }
    private static void note(Activity a,String text){
        new AlertDialog.Builder(a).setTitle("Add to Home screen").setMessage(text)
                .setPositiveButton("OK",null).show();
    }
}

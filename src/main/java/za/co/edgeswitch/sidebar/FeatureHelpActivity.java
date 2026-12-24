package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** Read-only, offline tutorials. Never opens itself or changes permissions or preferences. */
public final class FeatureHelpActivity extends Activity {
    private static final String[][] TOPICS={
        {"Sidebar handle","edge swipe move gestures overlay",
            "1. In Settings → Getting started, allow display over other apps, then start the sidebar.\n"
            +"2. Tap or swipe inward from the handle. The exact gesture is selectable in Settings → Sidebar handle.\n"
            +"3. Hold and move your finger to reposition the handle. Hold still and release to open the scanner.\n\n"
            +"If the handle is missing in an Android system screen, return to Home before checking it. Some system screens hide overlays."},
        {"Search phone","apps shortcuts tags search settings fuzzy",
            "1. Open the sidebar and type an app, shortcut, tag or Android setting in Search phone.\n"
            +"2. Tap a result to open it. Hold an app for its available actions.\n"
            +"3. For EdgeSwitch’s own controls, use the search box in EdgeSwitch Settings."},
        {"Recents and running apps","green dots usage access duration history live recents",
            "Recents shows recent items. Optional Android Usage Access provides app activity and durations.\n\n"
            +"Turn on Live Recents and connect a supported backend such as Shizuku to see green dots. The Running tab shows only when background apps are detected.\n\n"
            +"If you prefer a shortcut, turn on Swipe down for running apps in Settings → Sidebar handle."},
        {"Frozen apps and Enable rules","freezer disabled thaw unfreeze shizuku dhizuku helpers",
            "1. Open Settings → Device setup to connect Shizuku, or choose a supported enable method in Settings.\n"
            +"2. In the panel, choose a frozen app to enable and open it. You can also manage selected apps under Auto Freeze.\n"
            +"3. If one app needs another, open Settings → Enable rules, choose the trigger and its helper, then use Test rule to check the result."},
        {"Web links and default apps","browser auto links clear defaults mailto takealot",
            "Use Settings → Web and email link routing to choose the supported Android roles and manage remembered choices.\n\n"
            +"When a chooser appears, you can remember a compatible app or browser. Auto links opens verified matches directly when enabled. Use Clear default to choose again.\n\n"
            +"EdgeSwitch can handle links Android delivers to it. Links a browser or app opens internally may stay there."},
        {"QR and barcode scanner","camera scan history image barcode links",
            "1. Hold the handle still, then lift your finger. Allow camera access for live scanning or choose an image instead.\n"
            +"2. Open web links, search product barcodes or copy a result. Auto-open QR links and search barcodes is optional.\n"
            +"3. Open Scan history to choose whether future scans are saved on this device."},
        {"Notifications","archive live capture history notification access",
            "Open Settings → Live notification capture and turn it on, then grant Notification Access if you want new notifications captured.\n\n"
            +"Message previews can be included. Live capture does not bring back notifications already dismissed. You can turn it off and remove Android access any time."},
        {"Swipe up actions","gesture handle calculator qr search wifi bluetooth quick settings media volume flashlight lock screenshot",
            "Find Swipe up actions in Settings → Sidebar handle, or search EdgeSwitch settings. Choose EdgeSwitch tools, media transport and volume, dialer, alarms, flashlight, Home, and system settings. Android Recents, notification shade, Quick settings, lock screen and screenshot require optional Android Accessibility access. Flashlight needs camera permission and compatible hardware. Internet and network actions use Android controls rather than bypass radio restrictions.\n\n"
            +"One selected action opens directly. Several open a menu. Choose Turn off to restore the previous behavior. Swiping inward, swiping down, holding to scan, and holding to move are unchanged.\n\nThe floating Calculator supports scientific functions, DEG/RAD and exact fractions: divide to enter a fraction and tap Decimal/Fraction to change its result format. History keeps the latest 200 completed calculations on this phone. Tap − or dismiss to minimize, then use swipe up again to resume. Tap × to close the current calculation without deleting history."},
        {"Panel notification previews","badge alerts current unread notification access",
            "In Settings, search for Panel notification previews, turn it on, and allow EdgeSwitch notification previews in Android’s Notification Access settings.\n\n"
            +"Tap a badge beside an app in Compact or Full mode, or hold the app and choose View notifications. This does not save notifications or turn on the archive. Dismissed notifications disappear."},
        {"Appearance and panel layout","theme light dark colors compact text handle",
            "Open Settings → Appearance for light and dark modes, colors, and panel styles.\n\n"
            +"Use Compact panel for a simpler view. Use Panel arrangement to change list direction and where the search bar or action buttons appear."},
        {"Pinned folders and widgets","groups favorites pins calendar widget",
            "In the full floating panel, tap Pinned → Pinned folders to create a group. Hold an app or shortcut and choose Add to pinned folder.\n\n"
            +"Tap Widgets on the same tab, or use Settings → Sidebar widgets. Android may ask you to approve the widget. Android widgets normally require their provider app to stay enabled."},
        {"Bluetooth rules","car connect disconnect device automation",
            "Open Settings → Enable rules and select the Bluetooth rule option. Pick a paired device, then choose what happens when it connects and disconnects.\n\n"
            +"Choose only apps you want the rule to change. EdgeSwitch needs Bluetooth permission and an enable method for frozen apps."}
    };
    private Ui.Palette colors;
    private LinearLayout results;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Ui.themedContext(base));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        colors=new Ui.Palette(this);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(colors.bg);
        int pad=Ui.dp(this,18);
        root.setPadding(pad,pad,pad,pad);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            root.setPadding(pad+safe.left,pad+safe.top,pad+safe.right,pad+safe.bottom);
            return insets;
        });else root.setFitsSystemWindows(true);
        TextView back=Ui.action(this,"Back",false,colors);
        back.setOnClickListener(v->finish());
        Ui.place(this,root,back,0);
        TextView header=Ui.label(this,"Help & tutorials",26,colors.text);
        Ui.emphasize(header);header.setAccessibilityHeading(true);
        Ui.place(this,root,header,10);
        EditText query=new EditText(this);
        query.setHint("Find a tutorial");
        query.setSingleLine(true);
        query.setTextColor(colors.text);
        query.setHintTextColor(colors.sub);
        Ui.place(this,root,query,6);
        ScrollView scroll=new ScrollView(this);
        results=new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(results);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        query.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){render(s.toString());}
            @Override public void afterTextChanged(Editable s){}
        });
        render("");
        root.setFocusableInTouchMode(true);root.requestFocus();
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                |android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setContentView(root);
        root.requestApplyInsets();
    }
    private void render(String query){
        results.removeAllViews();
        String[] terms=query.trim().toLowerCase(Locale.ROOT).split("\\s+");
        for(String[] topic:TOPICS){
            String searchable=(topic[0]+" "+topic[1]).toLowerCase(Locale.ROOT);
            boolean match=true;
            for(String term:terms)if(!searchable.contains(term)){match=false;break;}
            if(!match)continue;
            TextView button=Ui.action(this,topic[0],false,colors);
            TextView text=Ui.label(this,topic[2],15,colors.text);
            text.setTextIsSelectable(true);
            text.setPadding(Ui.dp(this,6),Ui.dp(this,4),Ui.dp(this,6),Ui.dp(this,8));
            text.setVisibility(android.view.View.GONE);
            button.setOnClickListener(v->{
                boolean show=text.getVisibility()!=android.view.View.VISIBLE;
                text.setVisibility(show?android.view.View.VISIBLE:android.view.View.GONE);
                if(Build.VERSION.SDK_INT>=30)button.setStateDescription(show?"Expanded":"Collapsed");
                if(show){
                    android.view.inputmethod.InputMethodManager keyboard=getSystemService(android.view.inputmethod.InputMethodManager.class);
                    if(keyboard!=null)keyboard.hideSoftInputFromWindow(button.getWindowToken(),0);
                }
            });
            if(Build.VERSION.SDK_INT>=30)button.setStateDescription("Collapsed");
            Ui.place(this,results,button,8);
            Ui.place(this,results,text,1);
        }
        if(results.getChildCount()==0)Ui.place(this,results,Ui.label(this,"No tutorial found. Try sidebar, scanner or Bluetooth.",14,colors.sub),8);
    }
}

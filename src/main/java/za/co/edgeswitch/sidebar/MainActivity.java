package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private TextView summary, enable, edge, notifications, rootOff, windows;
    private TextView motion;
    private final BroadcastReceiver state = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.Palette colors = new Ui.Palette(this);
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(colors.bg);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int inset = Ui.dp(this,24);
        content.setPadding(inset,inset,inset,inset);
        page.addView(content);
        page.setOnApplyWindowInsetsListener((v, wi) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = wi.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                content.setPadding(inset+bars.left,inset+bars.top,inset+bars.right,inset+bars.bottom);
            }
            return wi;
        });
        if (Build.VERSION.SDK_INT < 35) page.setFitsSystemWindows(true);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(Ui.shape(this,colors.container,36));
        int pad = Ui.dp(this,22);
        hero.setPadding(pad,pad,pad,pad);
        TextView eyebrow = Ui.label(this,"MULTITASKING   /   0.1.10",12,colors.onContainer);
        eyebrow.setLetterSpacing(.08f);
        Ui.emphasize(eyebrow);
        Ui.place(this,hero,eyebrow,0);
        TextView title = Ui.label(this,"EdgeSwitch",38,colors.onContainer);
        title.setAccessibilityHeading(true);
        Ui.emphasize(title);
        Ui.place(this,hero,title,8);
        Ui.place(this,hero,Ui.label(this,"Apps and Android settings, one tap from the edge.",16,colors.onContainer),4);
        Ui.place(this,content,hero,4);
        summary = Ui.label(this,"",14,colors.accent);
        Ui.emphasize(summary);
        Ui.place(this,content,summary,22);
        enable = Ui.action(this,"",true,colors);
        enable.setOnClickListener(this::toggle);
        Ui.place(this,content,enable,8);
        edge = Ui.action(this,"",false,colors);
        edge.setOnClickListener(v -> {
            boolean left = !Ui.prefs(this).getBoolean("left",false);
            Ui.prefs(this).edit().putBoolean("left",left).apply();
            refresh();
        });
        Ui.place(this,content,edge,8);
        notifications = Ui.action(this,"Allow sidebar notification (optional)",false,colors);
        notifications.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 33)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},101);
        });
        Ui.place(this,content,notifications,8);
        rootOff = Ui.action(this,"Turn off automatic enable with root",false,colors);
        rootOff.setOnClickListener(v -> {
            Ui.prefs(this).edit().remove(AppLaunch.ROOT_OPT_IN).apply();
            refresh();
        });
        Ui.place(this,content,rootOff,8);
        motion = Ui.action(this,"",false,colors);
        motion.setOnClickListener(v -> {
            boolean reduce = !Ui.prefs(this).getBoolean(Ui.REDUCE_MOTION,false);
            Ui.prefs(this).edit().putBoolean(Ui.REDUCE_MOTION,reduce).apply();
            refreshMotion();
        });
        Ui.place(this,content,motion,8);
        windows = Ui.action(this,"Recover floating windows",false,colors);
        windows.setOnClickListener(v -> FloatActivity.recoverWindows(this));
        Ui.place(this,content,windows,8);
        refreshMotion();
        Ui.place(this,content,Ui.label(this,"How to use it",19,colors.text),26);
        Ui.place(this,content,Ui.label(this,
                "• Tap the handle over any app. Hold and drag it to move it.\n• Search for apps or settings. Press Enter to open the top match, or hold a result for options.\n• Recent shows apps and settings opened through EdgeSwitch.\n• Tap an app under Disabled to enable and open it.\n• Stop the sidebar here or from its notification.",15,colors.sub),8);
        Ui.place(this,content,Ui.label(this,
                "No internet access, accessibility service, or usage-history permission. Some secure screens hide overlays.",13,colors.sub),18);
        setContentView(page);
    }

    @Override public void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(SidebarService.STATE);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(state,filter,RECEIVER_NOT_EXPORTED);
        else registerReceiver(state,filter);
    }

    @Override public void onResume() { super.onResume(); FloatActivity.resumeWindows(this); refresh(); }
    @Override public void onStop() { unregisterReceiver(state); super.onStop(); }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(request,permissions,grants);
        refresh();
    }

    private void refreshMotion() {
        boolean reduce = Ui.prefs(this).getBoolean(Ui.REDUCE_MOTION,false);
        motion.setText(reduce ? "Reduce motion: On" : "Reduce motion: Off");
        for (TextView view : new TextView[]{enable,edge,notifications,rootOff,motion,windows}) Ui.pressMotion(view);
    }

    private void refresh() {
        boolean allowed = Settings.canDrawOverlays(this);
        windows.setVisibility(FloatActivity.hasWindows(this) ? View.VISIBLE : View.GONE);
        summary.setText(SidebarService.running ? "Sidebar is on" : "Sidebar is off");
        enable.setText(SidebarService.running ? "Stop sidebar" : allowed ? "Start sidebar" : "Allow display over other apps");
        edge.setText(Ui.prefs(this).getBoolean("left",false) ? "Handle: Left  •  Tap for right" : "Handle: Right  •  Tap for left");
        rootOff.setVisibility(Ui.prefs(this).getBoolean(AppLaunch.ROOT_OPT_IN,false) ? View.VISIBLE : View.GONE);
        notifications.setVisibility(Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ? View.VISIBLE : View.GONE);
    }

    private void toggle(View unused) {
        Intent service = new Intent(this,SidebarService.class);
        if (SidebarService.running) { stopService(service); return; }
        try {
            if (!Settings.canDrawOverlays(this)) {
                Intent settings = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:" + getPackageName()));
                if (settings.resolveActivity(getPackageManager()) == null) settings.setData(null);
                startActivity(settings);
                return;
            }
            startForegroundService(service);
        } catch (RuntimeException ex) {
            Toast.makeText(this,"Could not start. Check Android’s display-over-apps setting.",Toast.LENGTH_LONG).show();
        }
    }
}

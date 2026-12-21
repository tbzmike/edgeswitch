package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;

/** User-selected home widgets. The platform owns widget content and consent. */
public final class SidebarWidgetsActivity extends Activity {
    private static final int HOST = 4871;
    private static final int BIND = 71, CONFIGURE = 72;
    private static final int MAX_WIDGETS = 12;
    private static final String IDS = "widgets", PENDING = "pending", PROVIDER = "provider";
    private static final String FULL = "fullscreen", PHASE = "phase";
    private final List<Integer> widgets = new ArrayList<>();
    private Ui.Palette colors;
    private AppWidgetManager manager;
    private Host host;
    private SharedPreferences prefs;
    private PickerWindow window;
    private TextView expand, add, status;
    private LinearLayout rows;
    private boolean listening, started;
    private int pending = AppWidgetManager.INVALID_APPWIDGET_ID;
    private ComponentName provider;
    private int phase;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(Ui.themedContext(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        colors = new Ui.Palette(this);
        manager = AppWidgetManager.getInstance(this);
        host = new Host();
        prefs = getSharedPreferences("edge_widgets", MODE_PRIVATE);
        for (String raw : prefs.getString(IDS, "").split(",")) {
            try {
                int id = Integer.parseInt(raw);
                if (id > 0 && !widgets.contains(id) && widgets.size() < MAX_WIDGETS) widgets.add(id);
            } catch (NumberFormatException ignored) { }
        }
        int durablePending = prefs.getInt(PENDING, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (state != null && durablePending > 0 && state.getInt(PENDING) == durablePending) {
            pending = durablePending;
            phase = state.getInt(PHASE);
            provider = ComponentName.unflattenFromString(prefs.getString(PROVIDER, ""));
        }
        if (pending > 0 && (provider == null || widgets.contains(pending) || (phase != BIND && phase != CONFIGURE))) pending = AppWidgetManager.INVALID_APPWIDGET_ID;
        if (pending <= 0) {
            if (durablePending > 0 && !widgets.contains(durablePending)) deleteId(durablePending);
            clearPending();
        }
        // Recover allocations stranded by a process death between allocate and save.
        try {
            for (int id : host.getAppWidgetIds()) {
                if (id != pending && !widgets.contains(id)) deleteId(id);
            }
        } catch (RuntimeException ignored) { }

        LinearLayout root = column();
        int pad = Ui.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            boolean fullscreen = window != null && window.fullscreen();
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                root.setPadding(pad + (fullscreen ? safe.left : 0), pad + (fullscreen ? safe.top : 0),
                        pad + (fullscreen ? safe.right : 0), pad + (fullscreen ? safe.bottom : 0));
            } else {
                root.setPadding(pad + (fullscreen ? insets.getSystemWindowInsetLeft() : 0),
                        pad + (fullscreen ? insets.getSystemWindowInsetTop() : 0),
                        pad + (fullscreen ? insets.getSystemWindowInsetRight() : 0),
                        pad + (fullscreen ? insets.getSystemWindowInsetBottom() : 0));
            }
            return insets;
        });
        TextView title = Ui.label(this, "Widgets", 25, colors.text);
        Ui.emphasize(title);
        title.setAccessibilityHeading(true);
        Ui.place(this,root,title,0);
        LinearLayout buttons = new LinearLayout(this);
        add = Ui.action(this, "Add widget", true, colors);
        add.setOnClickListener(v -> chooseProvider());
        expand = Ui.action(this, "Full screen", false, colors);
        expand.setOnClickListener(v -> { window.toggle(); updateExpandLabel(); });
        buttons.addView(add, new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams other = new LinearLayout.LayoutParams(0,-2,1);
        other.setMarginStart(Ui.dp(this,6));
        buttons.addView(expand,other);
        Ui.place(this,root,buttons,8);
        status = Ui.label(this, "", 14, colors.sub);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setVisibility(View.GONE);
        Ui.place(this,root,status,5);
        ScrollView scroll = new ScrollView(this);
        rows = column();
        scroll.addView(rows);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView close = Ui.action(this, "Close widgets", false, colors);
        close.setOnClickListener(v -> finish());
        Ui.place(this,root,close,6);
        window = PickerWindow.attach(this, root);
        if (state != null) window.setFullscreen(state.getBoolean(FULL));
        updateExpandLabel();
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        try {
            host.startListening();
            listening = true;
        } catch (RuntimeException e) {
            showStatus("Android’s widget service is unavailable.");
        }
        render();
    }

    @Override protected void onStop() {
        started = false;
        if (listening) {
            try { host.stopListening(); } catch (RuntimeException ignored) { }
            listening = false;
        }
        rows.removeAllViews();
        host.releaseViews();
        if (isFinishing()) cancelPending();
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (isFinishing()) cancelPending();
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(PENDING,pending);
        out.putInt(PHASE,phase);
        out.putBoolean(FULL,window.fullscreen());
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void updateExpandLabel() {
        expand.setText(window.fullscreen() ? "Floating view" : "Full screen");
    }

    private void showStatus(String message) {
        status.setText(message);
        status.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private String label(AppWidgetProviderInfo info) {
        String name;
        try { name = info.loadLabel(getPackageManager()); }
        catch (RuntimeException ignored) { name = ""; }
        return name == null || name.isEmpty() ? info.provider.getPackageName() : name;
    }

    private AppWidgetProviderInfo info(int id) {
        try { return manager == null ? null : manager.getAppWidgetInfo(id); }
        catch (RuntimeException ignored) { return null; }
    }

    private void render() {
        if (!started) return;
        rows.removeAllViews();
        host.releaseViews();
        add.setEnabled(manager != null && listening && pending <= 0 && widgets.size() < MAX_WIDGETS);
        if (widgets.size() >= MAX_WIDGETS) showStatus("Remove a widget before adding another.");
        if (widgets.isEmpty()) {
            Ui.place(this,rows,Ui.label(this,"No widgets yet. Add one from an installed app.",15,colors.sub),8);
            return;
        }
        for (int id : widgets) {
            AppWidgetProviderInfo info = info(id);
            String name = info == null ? "Unavailable widget" : label(info);
            TextView heading = Ui.label(this,name,16,colors.text);
            Ui.emphasize(heading);
            Ui.place(this,rows,heading,9);
            boolean shown = false;
            if (info != null && listening) {
                try {
                    AppWidgetHostView view = host.createView(this,id,info);
                    float density = getResources().getDisplayMetrics().density;
                    int dpHeight = Math.max(72, Math.min(420, Math.round(info.minHeight/density)));
                    rows.addView(view,new LinearLayout.LayoutParams(-1,Ui.dp(this,dpHeight)));
                    view.addOnLayoutChangeListener((v,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom) -> {
                        if (!listening || right <= left || bottom <= top
                                || (right-left == oldRight-oldLeft && bottom-top == oldBottom-oldTop)) return;
                        int width = Math.max(1,Math.round((right-left)/density));
                        int height = Math.max(1,Math.round((bottom-top)/density));
                        try { view.updateAppWidgetSize(null,width,height,width,height); }
                        catch (RuntimeException ignored) { }
                    });
                    shown = true;
                } catch (RuntimeException ignored) { }
            }
            if (!shown) {
                Ui.place(this,rows,Ui.label(this,"The app may have been removed or frozen. Widgets don’t wake frozen apps.",
                        14,colors.sub),3);
            }
            TextView remove = Ui.action(this,"Remove widget",false,colors);
            remove.setContentDescription("Remove widget: " + name);
            remove.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Remove " + name + "?")
                    .setMessage("This only removes the widget from EdgeSwitch.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w) -> remove(id)).show());
            Ui.place(this,rows,remove,4);
        }
    }

    private void chooseProvider() {
        if (manager == null || pending > 0 || widgets.size() >= MAX_WIDGETS) return;
        List<AppWidgetProviderInfo> providers = new ArrayList<>();
        try {
            for (AppWidgetProviderInfo info : manager.getInstalledProvidersForProfile(Process.myUserHandle())) {
                if (info.provider != null && (info.widgetCategory & AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) != 0) {
                    providers.add(info);
                }
            }
        } catch (RuntimeException e) { showStatus("Android couldn’t list installed widgets."); return; }
        if (providers.isEmpty()) { showStatus("Android didn’t report any compatible widgets."); return; }
        Collator order = Collator.getInstance();
        providers.sort((a,b) -> {
            int labelComparison = order.compare(label(a),label(b));
            return labelComparison == 0 ? a.provider.flattenToString().compareTo(b.provider.flattenToString()) : labelComparison;
        });
        CharSequence[] captions = new CharSequence[providers.size()];
        for (int i = 0; i < captions.length; i++) {
            AppWidgetProviderInfo candidate = providers.get(i);
            captions[i] = label(candidate) + "\n" + candidate.provider.getPackageName();
        }
        new AlertDialog.Builder(this).setTitle("Choose a widget")
                .setItems(captions,(d,p) -> begin(providers.get(p).provider)).setNegativeButton("Cancel",null).show();
    }

    private void begin(ComponentName selected) {
        if (!started || pending > 0 || widgets.size() >= MAX_WIDGETS) return;
        showStatus("");
        try {
            pending = host.allocateAppWidgetId();
            if (pending <= 0) { fail("Android couldn’t allocate a widget."); return; }
            provider = selected;
            if (!prefs.edit().putInt(PENDING,pending).putString(PROVIDER,provider.flattenToString()).commit()) {
                fail("Couldn’t save widget setup.");
                return;
            }
            add.setEnabled(false);
            if (manager.bindAppWidgetIdIfAllowed(pending,Process.myUserHandle(),provider,null)) {
                configureOrSave();
            } else {
                Intent consent = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
                consent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pending);
                consent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,provider);
                consent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE,Process.myUserHandle());
                phase = BIND;
                startActivityForResult(consent,BIND);
            }
        } catch (RuntimeException e) { fail("Android couldn’t start widget setup."); }
    }

    private boolean matches(AppWidgetProviderInfo actual) {
        return actual != null && provider != null && provider.equals(actual.provider)
                && Process.myUserHandle().equals(actual.getProfile());
    }

    private void configureOrSave() {
        AppWidgetProviderInfo actual = info(pending);
        if (!matches(actual)) { fail("Android didn’t bind the selected widget."); return; }
        boolean optional = Build.VERSION.SDK_INT >= 31
                && (actual.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0;
        if (actual.configure != null && !optional) {
            try {
                phase = CONFIGURE;
                host.startAppWidgetConfigureActivityForResult(this,pending,0,CONFIGURE,null);
            }
            catch (RuntimeException e) { fail("This app’s widget setup couldn’t open."); }
        } else save();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if ((request != BIND && request != CONFIGURE) || request != phase || pending <= 0) return;
        if (result != RESULT_OK) { fail("Widget not added."); return; }
        if (data != null) {
            try {
                if (data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pending) != pending) {
                    fail("Android returned a different widget.");
                    return;
                }
            } catch (RuntimeException e) { fail("Couldn’t read the widget setup result."); return; }
        }
        if (request == BIND) configureOrSave(); else save();
    }

    private String encode() {
        StringBuilder result = new StringBuilder();
        for (int id : widgets) {
            if (result.length() > 0) result.append(',');
            result.append(id);
        }
        return result.toString();
    }

    private void save() {
        if (!matches(info(pending))) { fail("The selected widget is no longer available."); return; }
        int id = pending;
        widgets.add(id);
        if (!prefs.edit().putString(IDS,encode()).remove(PENDING).remove(PROVIDER).commit()) {
            widgets.remove(Integer.valueOf(id));
            fail("Couldn’t save the widget.");
            return;
        }
        pending = AppWidgetManager.INVALID_APPWIDGET_ID;
        provider = null;
        phase = 0;
        showStatus("Widget added.");
        render();
    }

    private void remove(int id) {
        int at = widgets.indexOf(id);
        if (at < 0) return;
        widgets.remove(at);
        if (!prefs.edit().putString(IDS,encode()).commit()) {
            widgets.add(at,id);
            showStatus("Couldn’t remove the widget.");
            return;
        }
        deleteId(id);
        showStatus("Widget removed.");
        render();
    }

    private void fail(String message) {
        cancelPending();
        showStatus(message);
        render();
    }

    private void cancelPending() {
        if (pending <= 0) return;
        if (!widgets.contains(pending)) deleteId(pending);
        pending = AppWidgetManager.INVALID_APPWIDGET_ID;
        provider = null;
        phase = 0;
        clearPending();
    }

    private void clearPending() {
        if (prefs.contains(PENDING) || prefs.contains(PROVIDER)) prefs.edit().remove(PENDING).remove(PROVIDER).commit();
    }

    private void deleteId(int id) {
        try { host.deleteAppWidgetId(id); } catch (RuntimeException ignored) { }
    }

    private final class Host extends AppWidgetHost {
        Host() { super(SidebarWidgetsActivity.this, HOST); }
        void releaseViews() { clearViews(); }
    }
}

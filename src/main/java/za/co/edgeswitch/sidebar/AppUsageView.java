/* SPDX-License-Identifier: GPL-3.0-only
 * Viewer UI adapted from Smart S Launcher (tbzmike/smart-s-launcher), commit 29cb8ca.
 * Android-only data retrieval and platform widget integration by EdgeSwitch contributors.
 */
package za.co.edgeswitch.sidebar;

import android.app.usage.UsageEvents;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;


import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;


/** The Smart S usage-history UI, backed solely by a foreground refresh of Android's data. */
final class AppUsageView extends LinearLayout {
    interface Host {
        void closeUsage();
        void fullscreenUsage(Bundle state);
        void requestUsageAccess();
        default void externalOpened() {}
        default boolean returnsToFloating(){return false;}
    }
    static final String STATE="app_usage_panel_state";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final long HANDOFF_MS=15000;
    private static Transfer transfer;
    private static long sequence;
    private static final class Transfer {
        final long token,expires;
        final AndroidUsageSnapshot snapshot;
        final String filter;
        Transfer(long token,AndroidUsageSnapshot snapshot,String filter) {
            this.token=token;this.expires=SystemClock.elapsedRealtime()+HANDOFF_MS;
            this.snapshot=snapshot;this.filter=filter;
        }
    }
    private final Context context;
    private final Host host;
    private final boolean full;
    private final FrameLayout body;
    private ScrollView page;
    private EditText pageEditor;
    private boolean closed;
    private static final String KIND_DEVICE_BOOT = "DEVICE_BOOT";

    private static final int VIEW_OVERVIEW = 0;
    private static final int VIEW_HEATMAP = 1;
    private static final int VIEW_TIMELINE = 2;
    private static final int VIEW_DETAILED = 3;
    private static final int VIEW_INSTALLS = 4;

    private static final int BG = Color.rgb(31, 33, 36);
    private static final int BG_DARK = Color.BLACK;
    private static final int BG_HEADER = Color.rgb(46, 48, 51);
    private static final int TEXT = Color.rgb(245, 245, 245);
    private static final int TEXT_SECONDARY = Color.rgb(205, 205, 205);
    private static final int TEXT_MUTED = Color.rgb(155, 155, 155);
    private static final int ACCENT = Color.rgb(255, 234, 226);
    private static final int TIMELINE_RAIL = Color.rgb(112, 46, 4);

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "edgeswitch-usage-refresh");
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });
    private final AtomicInteger loadGeneration = new AtomicInteger();
    private final List<TextView> tabLabels = new ArrayList<>();
    private final List<View> tabUnderlines = new ArrayList<>();
    private final LruCache<String, Drawable.ConstantState> iconCache = new LruCache<>(96);

    private TextView subtitle;
    private TextView status;
    private View accessBar;
    private Button grantAccess;
    private Button rangeButton;
    private ProgressBar progress;
    private ListView list;
    private AndroidUsageSnapshot collected;
    private boolean loading;
    private Future<?> refreshTask;
    private boolean readFailed;
    private int activeView = VIEW_TIMELINE;
    private int rangeDays = 1;
    private boolean showUserApps = true;
    private boolean showSystemApps = true;
    private boolean showScreenEvents = true;
    private boolean showInteractionEvents = false;
    private boolean showPackageEvents = true;
    private String appFilter = "";

    private Snapshot snapshot;

    AppUsageView(Context context,Host host,Bundle state,boolean full) {
        super(context);
        this.context=context;this.host=host;this.full=full;
        body=new FrameLayout(context);
        if(state!=null) {
            int range=state.getInt("range",1),view=state.getInt("view",VIEW_TIMELINE);
            if(range==1||range==7||range==30||range==365)rangeDays=range;
            if(view>=VIEW_OVERVIEW&&view<=VIEW_INSTALLS)activeView=view;
            showUserApps=state.getBoolean("user",true);
            showSystemApps=state.getBoolean("system",true);
            showScreenEvents=state.getBoolean("screen",true);
            showInteractionEvents=state.getBoolean("interaction",false);
            showPackageEvents=state.getBoolean("install",true);
            long token=state.getLong("token");
            if(transfer!=null&&token==transfer.token) {
                Transfer accepted=transfer;
                transfer=null;
                if(SystemClock.elapsedRealtime()<=accepted.expires&&AndroidUsageSnapshot.allowed(context)) {
                    collected=accepted.snapshot;
                    appFilter=accepted.filter;
                }
            }
        }
        buildUi();
        updateRangeLabel();
        updateSnapshot();
        if(state!=null && collected!=null) {
            int position=Math.max(0,state.getInt("row")),offset=state.getInt("rowOffset");
            list.setSelectionFromTop(position,offset);
        }
    }

    /** Only view options and an opaque one-use key travel in an Activity intent/state. */
    Bundle handoff() {
        Bundle state=new Bundle();
        state.putInt("range",rangeDays);
        state.putInt("view",activeView);
        state.putBoolean("user",showUserApps);
        state.putBoolean("system",showSystemApps);
        state.putBoolean("screen",showScreenEvents);
        state.putBoolean("interaction",showInteractionEvents);
        state.putBoolean("install",showPackageEvents);
        View first=list.getChildAt(0);
        state.putInt("row",list.getFirstVisiblePosition());
        state.putInt("rowOffset",first==null?0:first.getTop());
        if(!closed&&(collected!=null||!appFilter.isEmpty())&&AndroidUsageSnapshot.allowed(context)) {
            final long token=++sequence;
            transfer=new Transfer(token,collected,appFilter);
            state.putLong("token",token);
            // A cancelled handoff must not retain personal usage data indefinitely.
            MAIN.postDelayed(()->{if(transfer!=null&&transfer.token==token)transfer=null;},HANDOFF_MS);
        }
        return state;
    }

    Bundle state(){return handoff();}

    void onHostResumed() {
        if(closed)return;
        if(!AndroidUsageSnapshot.allowed(context)) {
            onHostStopped();
            if(transfer!=null) transfer=null;
            collected=null;
            snapshot=null;
            list.setAdapter(null);
            endPage();
        }
        status();
    }

    void onHostStopped() {
        loadGeneration.incrementAndGet();
        if(refreshTask!=null) { refreshTask.cancel(true);refreshTask=null; }
        loading=false;
        progress.setVisibility(View.GONE);
    }

    void close() {
        if(closed)return;
        onHostStopped();
        closed=true;
        executor.shutdownNow();
        collected=null;
        snapshot=null;
        appFilter="";
        endPage();
        list.setAdapter(null);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(focused)onHostResumed();
    }

    boolean back() {
        if(page==null)return false;
        endPage();
        return true;
    }

    EditText editor(){return pageEditor;}

    private void buildUi() {
        LinearLayout root = this;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        View topBar = buildTopBar();
        root.addView(topBar);
        root.addView(buildTabs());

        LinearLayout access = new LinearLayout(context);
        accessBar = access;
        access.setOrientation(LinearLayout.HORIZONTAL);
        access.setGravity(Gravity.CENTER_VERTICAL);
        access.setPadding(dp(12), dp(3), dp(8), dp(3));
        access.setBackgroundColor(Color.rgb(25, 25, 25));

        status = new TextView(context);
        status.setTextColor(TEXT_MUTED);
        status.setTextSize(11f);
        access.addView(status, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        grantAccess = new Button(context);
        grantAccess.setText("Usage access");
        grantAccess.setAllCaps(false);
        grantAccess.setTextSize(11f);
        grantAccess.setOnClickListener(v -> host.requestUsageAccess());
        access.addView(grantAccess, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, buttonPixels(34)));
        root.addView(access);

        progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        root.addView(progress, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));

        list = new ListView(context);
        list.setBackgroundColor(BG);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        progress.setVisibility(View.GONE);
        body.addView(list,new FrameLayout.LayoutParams(-1,-1));
        root.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(4), dp(3), dp(4), dp(3));
        bar.setBackgroundColor(BG_DARK);

        int control=full?44:35;
        ImageButton back = toolbarButton(android.R.drawable.ic_media_previous,
                full&&host.returnsToFloating()?"Back to floating App usage":"Back from App usage");
        back.setOnClickListener(v -> { if(!back())host.closeUsage(); });
        bar.addView(back, new LinearLayout.LayoutParams(buttonPixels(control), buttonPixels(44)));

        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(context);
        title.setText("Usage history");
        title.setTextColor(TEXT);
        title.setTextSize(full?22f:17f);
        title.setSingleLine(true);
        titles.addView(title);
        subtitle = new TextView(context);
        subtitle.setText("Daily");
        subtitle.setTextColor(TEXT_SECONDARY);
        subtitle.setTextSize(12f);
        titles.addView(subtitle);
        bar.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        rangeButton = new Button(context);
        rangeButton.setAllCaps(false);
        rangeButton.setText("Daily ▾");
        rangeButton.setTextColor(TEXT);
        rangeButton.setTextSize(12f);
        rangeButton.setBackgroundColor(Color.TRANSPARENT);
        rangeButton.setMinWidth(0);
        rangeButton.setMinimumWidth(0);
        rangeButton.setPadding(dp(3), 0, dp(3), 0);
        rangeButton.setOnClickListener(this::showRangeMenu);
        bar.addView(rangeButton, new LinearLayout.LayoutParams(dp(full?76:57), buttonPixels(44)));

        ImageButton filter = toolbarButton(android.R.drawable.ic_menu_search, "Filter usage");
        filter.setOnClickListener(v -> showFilterDialog());
        bar.addView(filter, new LinearLayout.LayoutParams(buttonPixels(control), buttonPixels(44)));

        ImageButton refresh = toolbarButton(android.R.drawable.ic_popup_sync, "Refresh usage");
        refresh.setOnClickListener(v -> refreshUsage());
        bar.addView(refresh, new LinearLayout.LayoutParams(buttonPixels(control), buttonPixels(44)));
        if(!full) {
            ImageButton expand=toolbarButton(android.R.drawable.ic_menu_zoom,"Full screen");
            expand.setOnClickListener(v->host.fullscreenUsage(handoff()));
            bar.addView(expand,new LayoutParams(buttonPixels(control),buttonPixels(44)));
        }
        return bar;
    }

    private int buttonPixels(int usualDp) {
        return full?dp(usualDp):PanelButtonSize.pixels(context,usualDp);
    }

    private ImageButton toolbarButton(int icon, String description) {
        ImageButton button = new ImageButton(context);
        button.setImageResource(icon);
        button.setColorFilter(Color.WHITE);
        button.setContentDescription(description);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setPadding(dp(7), dp(7), dp(7), dp(7));
        return button;
    }

    private View buildTabs() {
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(false);
        scroll.setBackgroundColor(BG_DARK);

        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"OVERVIEW", "HEATMAP VIEW", "TIMELINE VIEW", "DETAILED VIEW", "INSTALLS HISTORY"};
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            LinearLayout tab = new LinearLayout(context);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(8), 0, dp(8), 0);

            TextView label = new TextView(context);
            label.setText(names[i]);
            label.setTextColor(TEXT);
            label.setTextSize(15f);
            label.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setPadding(dp(3), dp(8), dp(3), dp(8));
            label.setOnClickListener(v -> selectView(index));
            tab.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View underline = new View(context);
            underline.setBackgroundColor(index == activeView ? ACCENT : Color.TRANSPARENT);
            tab.addView(underline, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
            tab.setOnClickListener(v -> selectView(index));
            tabs.addView(tab, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tabLabels.add(label);
            tabUnderlines.add(underline);
        }
        scroll.addView(tabs);
        return scroll;
    }

    private void selectView(int view) {
        if (activeView == view && snapshot != null) return;
        endPage();
        activeView = view;
        for (int i = 0; i < tabLabels.size(); i++) {
            tabLabels.get(i).setTypeface(Typeface.DEFAULT,
                    i == activeView ? Typeface.BOLD : Typeface.NORMAL);
            tabUnderlines.get(i).setBackgroundColor(i == activeView ? ACCENT : Color.TRANSPARENT);
        }
        render();
    }

    private void endPage() {
        if(page==null)return;
        if(pageEditor!=null){
            android.view.inputmethod.InputMethodManager keyboard=context.getSystemService(
                    android.view.inputmethod.InputMethodManager.class);
            if(keyboard!=null && pageEditor.getWindowToken()!=null)
                keyboard.hideSoftInputFromWindow(pageEditor.getWindowToken(),0);
            pageEditor=null;
        }
        body.removeView(page);
        page=null;
        list.setVisibility(VISIBLE);
    }

    private LinearLayout showPage(String title) {
        endPage();
        list.setVisibility(GONE);
        page=new ScrollView(context);
        page.setFillViewport(false);
        LinearLayout content=new LinearLayout(context);
        content.setOrientation(VERTICAL);
        content.setPadding(dp(12),dp(5),dp(12),dp(8));
        TextView heading=new TextView(context);
        heading.setText(title);heading.setTextColor(TEXT);heading.setTextSize(17f);
        content.addView(heading,new LayoutParams(-1,-2));
        page.addView(content,new ScrollView.LayoutParams(-1,-2));
        body.addView(page,new FrameLayout.LayoutParams(-1,-1));
        return content;
    }

    private void pageButton(LinearLayout parent,String label,Runnable action) {
        Button b=new Button(context);
        b.setAllCaps(false);b.setText(label);
        b.setOnClickListener(v->action.run());
        parent.addView(b,new LayoutParams(-1,buttonPixels(41)));
    }

    private void showRangeMenu(View unused) {
        LinearLayout content=showPage("Usage period");
        String[] names={"Today · Daily","Last 7 days","Last 30 days","Last 365 days"};
        int[] options={1,7,30,365};
        for(int i=0;i<options.length;i++) {
            int days=options[i];
            pageButton(content,names[i],()->{
                rangeDays=days;
                endPage();
                updateRangeLabel();
                updateSnapshot();
            });
        }
        pageButton(content,"Cancel",this::endPage);
    }

    private void updateRangeLabel() {
        String label;
        if (rangeDays == 1) label = "Daily";
        else if (rangeDays == 7) label = "7 days";
        else if (rangeDays == 30) label = "30 days";
        else label = "365 days";
        subtitle.setText(label);
        rangeButton.setText(label + " ▾");
    }

    private void showFilterDialog() {
        LinearLayout box=showPage("Filter usage history");

        EditText query = new EditText(context);
        pageEditor=query;
        query.setTextColor(TEXT);
        query.setHintTextColor(TEXT_MUTED);
        query.setHint("App or package name");
        query.setSingleLine(true);
        query.setText(appFilter);
        box.addView(query, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        CheckBox user = check("User-installed apps", showUserApps);
        CheckBox system = check("System apps explicitly used", showSystemApps);
        CheckBox screen = check("Screen / lock / unlock / boot events", showScreenEvents);
        CheckBox interaction = check("User interaction & shortcut events", showInteractionEvents);
        CheckBox packages = check("Install & last update records", showPackageEvents);
        box.addView(user);
        box.addView(system);
        box.addView(screen);
        box.addView(interaction);
        box.addView(packages);

        LinearLayout actions=new LinearLayout(context);
        actions.setOrientation(HORIZONTAL);
        filterButton(actions,"Clear",()->{
            appFilter="";showUserApps=true;showSystemApps=true;showScreenEvents=true;
            showInteractionEvents=false;showPackageEvents=true;
            endPage();render();
        });
        filterButton(actions,"Cancel",this::endPage);
        filterButton(actions,"Apply",()->{
            appFilter=query.getText().toString().trim();
            showUserApps=user.isChecked();showSystemApps=system.isChecked();
            showScreenEvents=screen.isChecked();showInteractionEvents=interaction.isChecked();
            showPackageEvents=packages.isChecked();
            endPage();render();
        });
        // Keep Apply and Cancel reachable even in a short floating window.
        box.addView(actions,2);
    }

    private void filterButton(LinearLayout row,String title,Runnable action) {
        Button b=new Button(context);
        b.setAllCaps(false);b.setText(title);b.setPadding(0,0,0,0);
        b.setOnClickListener(v->action.run());
        row.addView(b,new LayoutParams(0,buttonPixels(42),1));
    }

    private CheckBox check(String text, boolean checked) {
        CheckBox box = new CheckBox(context);
        box.setText(text);
        box.setTextColor(TEXT);
        box.setChecked(checked);
        return box;
    }

    private void status() {
        boolean allowed=AndroidUsageSnapshot.allowed(context);
        grantAccess.setVisibility(allowed?View.GONE:View.VISIBLE);
        accessBar.setVisibility(View.VISIBLE);
        status.setText(!allowed?"Grant Usage access, then tap Refresh. No background tracking."
                :loading?"Reading Android usage history…"
                :readFailed?"Couldn't refresh Android usage. Tap Refresh to retry."
                :collected==null?"Tap Refresh to load usage from Android. No background tracking."
                :"Android snapshot · "+dateTime(collected.now)
                    +(collected.limited?" · Some records omitted":"")
                    +(activeView==VIEW_INSTALLS?" · Currently installed apps only"
                    : activeView==VIEW_TIMELINE||activeView==VIEW_HEATMAP
                    ?" · Detailed usage is limited to recent Android events":" · Android daily totals"));
    }

    private void refreshUsage() {
        if(loading||closed) return;
        endPage();
        if(!AndroidUsageSnapshot.allowed(context)) { status(); return; }
        final int generation=loadGeneration.incrementAndGet();
        loading=true;
        readFailed=false;
        progress.setVisibility(View.VISIBLE);
        status();
        refreshTask=executor.submit(()->{
            AndroidUsageSnapshot value=null;
            try { value=AndroidUsageSnapshot.read(context.getApplicationContext()); }
            catch (InterruptedException cancelled) { Thread.currentThread().interrupt(); return; }
            catch (RuntimeException unavailable) { /* Preserve the last permitted snapshot after a transient error. */ }
            AndroidUsageSnapshot next=value;
            MAIN.post(()->{
                if(generation!=loadGeneration.get()||closed)return;
                loading=false;
                refreshTask=null;
                boolean allowed=AndroidUsageSnapshot.allowed(context);
                if(!allowed) collected=null;
                else if(next!=null) collected=next;
                readFailed=next==null;
                progress.setVisibility(View.GONE);
                updateSnapshot();
            });
        });
    }

    private void updateSnapshot() {
        AndroidUsageSnapshot data=collected;
        if(data==null) {
            snapshot=null;
            list.setAdapter(null);
            status();
            return;
        }
        long since=AndroidUsageSnapshot.dayAt(data.now,rangeDays-1);
        List<AndroidUsageSnapshot.TimelineEntry> exact=new ArrayList<>(),daily=new ArrayList<>(),installs=new ArrayList<>();
        for(AndroidUsageSnapshot.TimelineEntry e:data.exact) {
            if(e.startMs>=since) exact.add(e);
            else if(e.endMs>since && AndroidUsageSnapshot.KIND_APP_USAGE.equals(e.kind))
                exact.add(data.entry(e.kind,e.packageName,since,e.endMs));
        }
        for(AndroidUsageSnapshot.TimelineEntry e:data.daily) if(e.startMs>=since) daily.add(e);
        for(AndroidUsageSnapshot.TimelineEntry e:data.installs) if(e.startMs>=since) installs.add(e);
        AndroidUsageSnapshot.Summary summary=new AndroidUsageSnapshot.Summary();
        for(AndroidUsageSnapshot.ScreenTotal state:data.screens) if(state.day>=since) {
            if(state.type==UsageEvents.Event.SCREEN_INTERACTIVE) summary.screenOnMs+=state.time;
            if(state.type==UsageEvents.Event.SCREEN_NON_INTERACTIVE) summary.screenOffMs+=state.time;
            if(state.type==UsageEvents.Event.KEYGUARD_HIDDEN) summary.unlockCount+=state.count;
        }
        snapshot=new Snapshot(exact,daily,installs,summary);
        render();
    }

    private void render() {
        status();
        Snapshot data = snapshot;
        if (data == null || list == null) return;
        switch (activeView) {
            case VIEW_OVERVIEW: list.setAdapter(new OverviewAdapter(data)); break;
            case VIEW_HEATMAP: list.setAdapter(new HeatmapAdapter(buildHeatmap(data))); break;
            case VIEW_DETAILED: list.setAdapter(new DetailedAdapter(buildAggregates(data))); break;
            case VIEW_INSTALLS:
                list.setAdapter(new InstallGrid(new InstallAdapter(buildInstallRows(data))));
                break;
            case VIEW_TIMELINE:
            default: list.setAdapter(new TimelineAdapter(buildTimelineRows(data))); break;
        }
    }

    private List<AndroidUsageSnapshot.TimelineEntry> filteredExact(Snapshot data) {
        List<AndroidUsageSnapshot.TimelineEntry> out = new ArrayList<>();
        String q = appFilter.toLowerCase(Locale.ROOT);
        List<AndroidUsageSnapshot.TimelineEntry> timeline=new ArrayList<>(data.exact);
        if(showPackageEvents) timeline.addAll(data.installs);
        for (AndroidUsageSnapshot.TimelineEntry e : timeline) {
            boolean packageBacked = !TextUtils.isEmpty(e.packageName);
            if (packageBacked) {
                if (e.systemApp && !showSystemApps) continue;
                if (!e.systemApp && !showUserApps) continue;
                if (!q.isEmpty()) {
                    String label = TextUtils.isEmpty(e.appLabel) ? "" : e.appLabel.toLowerCase(Locale.ROOT);
                    String pkg = e.packageName.toLowerCase(Locale.ROOT);
                    if (!label.contains(q) && !pkg.contains(q)) continue;
                }
            } else if (!q.isEmpty()) {
                continue;
            }

            if (isScreenKind(e.kind) && !showScreenEvents) continue;
            if (isInteractionKind(e.kind) && !showInteractionEvents) continue;
            if (isPackageKind(e.kind) && !showPackageEvents) continue;
            out.add(e);
        }
        out.sort(Comparator.comparingLong((AndroidUsageSnapshot.TimelineEntry e) -> e.startMs).reversed());
        return out;
    }

    private boolean isScreenKind(String kind) {
        return AndroidUsageSnapshot.KIND_SCREEN_ON.equals(kind)
                || AndroidUsageSnapshot.KIND_SCREEN_OFF.equals(kind)
                || AndroidUsageSnapshot.KIND_LOCKED.equals(kind)
                || AndroidUsageSnapshot.KIND_UNLOCKED.equals(kind)
                || KIND_DEVICE_BOOT.equals(kind);
    }

    private boolean isInteractionKind(String kind) {
        return AndroidUsageSnapshot.KIND_APP_INTERACTION.equals(kind)
                || AndroidUsageSnapshot.KIND_SHORTCUT.equals(kind);
    }

    private boolean isPackageKind(String kind) {
        return AndroidUsageSnapshot.KIND_INSTALLED.equals(kind)
                || AndroidUsageSnapshot.KIND_UPDATED.equals(kind)
                || AndroidUsageSnapshot.KIND_UNINSTALLED.equals(kind);
    }

    private List<TimelineRow> buildTimelineRows(Snapshot data) {
        List<AndroidUsageSnapshot.TimelineEntry> entries =
                AppUsageTimelineCompactor.compact(filteredExact(data));
        if (entries.isEmpty()) return Collections.singletonList(TimelineRow.empty());
        List<TimelineRow> rows = new ArrayList<>();
        SimpleDateFormat day = new SimpleDateFormat("MMMM d, yyyy", Locale.getDefault());
        String previous = null;
        for (AndroidUsageSnapshot.TimelineEntry e : entries) {
            String current = day.format(new Date(e.startMs));
            if (!TextUtils.equals(previous, current)) {
                rows.add(TimelineRow.header(current));
                previous = current;
            }
            rows.add(TimelineRow.event(e));
        }
        return rows;
    }

    private List<InstallRow> buildInstallRows(Snapshot data) {
        List<AndroidUsageSnapshot.TimelineEntry> events = new ArrayList<>();
        if(showPackageEvents) {
            String q=appFilter.toLowerCase(Locale.ROOT);
            for(AndroidUsageSnapshot.TimelineEntry e:data.installs)
                if((e.systemApp?showSystemApps:showUserApps) && (q.isEmpty()||matches(e,q))) events.add(e);
        }
        if (events.isEmpty()) return Collections.singletonList(InstallRow.empty());
        events.sort(Comparator.comparingLong((AndroidUsageSnapshot.TimelineEntry e) -> e.startMs).reversed());
        List<InstallRow> rows = new ArrayList<>();
        SimpleDateFormat day = new SimpleDateFormat("MMM d", Locale.getDefault());
        String previous = null;
        for (AndroidUsageSnapshot.TimelineEntry e : events) {
            String current = day.format(new Date(e.startMs)).toUpperCase(Locale.getDefault());
            if (!TextUtils.equals(previous, current)) {
                rows.add(InstallRow.header(current));
                previous = current;
            }
            rows.add(InstallRow.event(e));
        }
        return rows;
    }

    private List<AppAggregate> buildAggregates(Snapshot data) {
        Map<String, AppAggregate> map = new LinkedHashMap<>();
        String q = appFilter.toLowerCase(Locale.ROOT);
        for (AndroidUsageSnapshot.TimelineEntry e : data.daily) {
            if (TextUtils.isEmpty(e.packageName)) continue;
            if (e.systemApp && !showSystemApps) continue;
            if (!e.systemApp && !showUserApps) continue;
            if (!q.isEmpty() && !matches(e, q)) continue;
            AppAggregate a = aggregate(map, e);
            a.dailyUsageMs += e.durationMs;
            a.lastUsedMs=Math.max(a.lastUsedMs,e.lastUsedMs);
        }
        for (AndroidUsageSnapshot.TimelineEntry e : data.exact) {
            if (TextUtils.isEmpty(e.packageName)) continue;
            if (e.systemApp && !showSystemApps) continue;
            if (!e.systemApp && !showUserApps) continue;
            if (!q.isEmpty() && !matches(e, q)) continue;
            AppAggregate a = aggregate(map, e);
            if (AndroidUsageSnapshot.KIND_APP_USAGE.equals(e.kind)) {
                a.exactUsageMs += e.durationMs;
                a.sessions++;
                a.longestSessionMs = Math.max(a.longestSessionMs, e.durationMs);
                a.firstUsedMs = Math.min(a.firstUsedMs, e.startMs);
                a.lastUsedMs = Math.max(a.lastUsedMs, e.endMs > 0L ? e.endMs : e.startMs);
            } else if (AndroidUsageSnapshot.KIND_APP_INTERACTION.equals(e.kind)) {
                a.interactions++;
            } else if (AndroidUsageSnapshot.KIND_SHORTCUT.equals(e.kind)) {
                a.shortcuts++;
            }
        }
        List<AppAggregate> out = new ArrayList<>(map.values());
        out.sort(Comparator.comparingLong(AppAggregate::displayUsageMs).reversed()
                .thenComparing(a -> a.label == null ? "" : a.label, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    private AppAggregate aggregate(Map<String, AppAggregate> map, AndroidUsageSnapshot.TimelineEntry e) {
        AppAggregate current = map.get(e.packageName);
        if (current != null) return current;
        String label = TextUtils.isEmpty(e.appLabel) ? e.packageName : e.appLabel;
        current = new AppAggregate(e.packageName, label, e.systemApp);
        map.put(e.packageName, current);
        return current;
    }

    private boolean matches(AndroidUsageSnapshot.TimelineEntry e, String queryLower) {
        String label = TextUtils.isEmpty(e.appLabel) ? "" : e.appLabel.toLowerCase(Locale.ROOT);
        String pkg = e.packageName == null ? "" : e.packageName.toLowerCase(Locale.ROOT);
        return label.contains(queryLower) || pkg.contains(queryLower);
    }

    private List<HeatmapDay> buildHeatmap(Snapshot data) {
        Map<Long, HeatmapDay> days = new HashMap<>();
        for (AndroidUsageSnapshot.TimelineEntry e : filteredExact(data)) {
            if (!AndroidUsageSnapshot.KIND_APP_USAGE.equals(e.kind) || e.durationMs <= 0L) continue;
            long cursor = e.startMs;
            long end = e.endMs > cursor ? e.endMs : cursor + e.durationMs;
            while (cursor < end) {
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(cursor);
                int hour = cal.get(Calendar.HOUR_OF_DAY);
                long day = AndroidUsageSnapshot.startOfDay(cursor);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                cal.add(Calendar.HOUR_OF_DAY, 1);
                long segmentEnd = Math.min(end, cal.getTimeInMillis());
                long ms = Math.max(0L, segmentEnd - cursor);
                HeatmapDay heat = days.computeIfAbsent(day, HeatmapDay::new);
                heat.hours[hour] += ms;
                heat.totalMs += ms;
                cursor = segmentEnd;
            }
        }
        List<HeatmapDay> out = new ArrayList<>(days.values());
        out.sort(Comparator.comparingLong((HeatmapDay d) -> d.dayMs).reversed());
        return out;
    }

    private Drawable appIcon(String packageName) {
        if (TextUtils.isEmpty(packageName)) {
            return context.getDrawable(android.R.drawable.sym_def_app_icon);
        }
        Drawable.ConstantState state = iconCache.get(packageName);
        if (state != null) return state.newDrawable(getResources());
        try {
            Drawable icon = context.getPackageManager().getApplicationIcon(packageName);
            Drawable.ConstantState constant = icon.getConstantState();
            if (constant != null) iconCache.put(packageName, constant);
            return icon;
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            Drawable fallback = context.getDrawable(android.R.drawable.sym_def_app_icon);
            return fallback == null ? new GradientDrawable() : fallback;
        }
    }

    private void showAppDetails(String packageName) {
        Snapshot data = snapshot;
        if (data == null || TextUtils.isEmpty(packageName)) return;
        AppAggregate target = null;
        for (AppAggregate a : buildAggregates(data)) {
            if (packageName.equals(a.packageName)) {
                target = a;
                break;
            }
        }
        if (target == null) {
            target = new AppAggregate(packageName, packageName, false);
        }
        final AppAggregate a = target;
        AndroidUsageSnapshot.PackageState state=collected==null?null:collected.packages.get(packageName);

        String currentVersion = "Not currently installed";
        try {
            PackageInfo info;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                info = context.getPackageManager().getPackageInfo(packageName,
                        PackageManager.PackageInfoFlags.of(0L));
            } else {
                //noinspection deprecation
                info = context.getPackageManager().getPackageInfo(packageName, 0);
            }
            long code = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? info.getLongVersionCode() : info.versionCode;
            currentVersion = (TextUtils.isEmpty(info.versionName) ? "version" : "v" + info.versionName)
                    + " · code " + code;
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) { }

        StringBuilder details = new StringBuilder();
        details.append(state==null||state.firstInstallMs<=0 ? "App details not exposed by Android"
                : a.systemApp ? "System app explicitly used" : "User-installed app")
                .append("\n\nPackage\n").append(packageName)
                .append("\n\nUsage in selected period\n").append(verboseDuration(a.displayUsageMs()))
                .append("\nExact sessions retained\n").append(a.sessions)
                .append("\nExact session time retained\n").append(verboseDuration(a.exactUsageMs));
        if (a.sessions > 0) {
            details.append("\nAverage exact session\n")
                    .append(verboseDuration(a.exactUsageMs / a.sessions))
                    .append("\nLongest exact session\n")
                    .append(verboseDuration(a.longestSessionMs));
        }
        details.append("\nInteractions recorded\n").append(a.interactions)
                .append("\nShortcut invocations\n").append(a.shortcuts);
        if (a.firstUsedMs != Long.MAX_VALUE) {
            details.append("\nFirst exact use in period\n").append(dateTime(a.firstUsedMs))
                    .append("\nLast used\n").append(dateTime(a.lastUsedMs));
        } else if(a.lastUsedMs>0) {
            details.append("\nLast used (Android usage totals)\n").append(dateTime(a.lastUsedMs));
        }
        details.append("\n\nCurrent package version\n").append(currentVersion);
        if (state != null) {
            if (state.firstInstallMs > 0L) {
                details.append("\nFirst install time Android exposes\n")
                        .append(dateTime(state.firstInstallMs));
            }
            if (state.lastUpdateMs > 0L) {
                details.append("\nLast update time Android exposes\n")
                        .append(dateTime(state.lastUpdateMs));
            }
            details.append("\nInstall source\n")
                    .append(TextUtils.isEmpty(state.source) ? "Not exposed by Android" : state.source);
        }

        LinearLayout content=showPage(a.label);
        TextView text=new TextView(context);
        text.setText(details.toString());
        text.setTextColor(TEXT);
        text.setTextSize(14f);
        text.setTextIsSelectable(true);
        text.setPadding(dp(4),dp(8),dp(4),dp(8));
        LinearLayout actions=new LinearLayout(context);
        filterButton(actions,"Close",this::endPage);
        filterButton(actions,"App info",()->openAppInfo(packageName));
        Intent launch=context.getPackageManager().getLaunchIntentForPackage(packageName);
        if(launch!=null)filterButton(actions,"Open",()->external(launch));
        content.addView(actions);
        content.addView(text,new LayoutParams(-1,-2));
    }

    private void external(Intent intent) {
        try {
            if(!full)intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            host.externalOpened();
        } catch (RuntimeException unavailable) {
            Toast.makeText(context,"Couldn’t open this app.",Toast.LENGTH_SHORT).show();
        }
    }

    private void openAppInfo(String packageName) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + packageName));
            external(intent);
        } catch (RuntimeException ignored) { }
    }

    private String eventTitle(AndroidUsageSnapshot.TimelineEntry e) {
        String app = TextUtils.isEmpty(e.appLabel) ? e.packageName : e.appLabel;
        switch (e.kind) {
            case AndroidUsageSnapshot.KIND_APP_USAGE: return app;
            case AndroidUsageSnapshot.KIND_SCREEN_ON: return "Screen on";
            case AndroidUsageSnapshot.KIND_SCREEN_OFF: return "Screen off";
            case AndroidUsageSnapshot.KIND_LOCKED: return "Phone locked";
            case AndroidUsageSnapshot.KIND_UNLOCKED: return "Phone unlocked";
            case AndroidUsageSnapshot.KIND_INSTALLED: return "Installed · " + app;
            case AndroidUsageSnapshot.KIND_UPDATED: return "Updated · " + app;
            case AndroidUsageSnapshot.KIND_UNINSTALLED: return "Uninstalled · " + app;
            case AndroidUsageSnapshot.KIND_APP_INTERACTION: return "Interaction · " + app;
            case AndroidUsageSnapshot.KIND_SHORTCUT: return "Shortcut · " + app;
            case KIND_DEVICE_BOOT: return "Device boot";
            default: return TextUtils.isEmpty(app) ? e.kind : app;
        }
    }

    private String eventSubtitle(AndroidUsageSnapshot.TimelineEntry e) {
        switch (e.kind) {
            case AndroidUsageSnapshot.KIND_APP_USAGE:
                return verboseDuration(e.durationMs);
            case AndroidUsageSnapshot.KIND_SCREEN_ON:
                return e.durationMs > 0L ? verboseDuration(e.durationMs) : "Screen became interactive";
            case AndroidUsageSnapshot.KIND_SCREEN_OFF:
                return e.durationMs > 0L ? verboseDuration(e.durationMs) : "Screen became non-interactive";
            case AndroidUsageSnapshot.KIND_LOCKED:
            case AndroidUsageSnapshot.KIND_UNLOCKED:
            case KIND_DEVICE_BOOT:
                return "";
            case AndroidUsageSnapshot.KIND_INSTALLED:
                return installActionDetail("installed", e);
            case AndroidUsageSnapshot.KIND_UPDATED:
                return installActionDetail("updated", e);
            case AndroidUsageSnapshot.KIND_UNINSTALLED:
                return installActionDetail("uninstalled", e);
            default:
                return TextUtils.isEmpty(e.detail) ? "" : e.detail;
        }
    }

    private String installActionDetail(String action, AndroidUsageSnapshot.TimelineEntry e) {
        if (!TextUtils.isEmpty(e.detail)
                && !"Package installed".equals(e.detail)
                && !"Package updated".equals(e.detail)
                && !"Package removed".equals(e.detail)) {
            return e.detail;
        }
        return action;
    }

    private String eventGlyph(AndroidUsageSnapshot.TimelineEntry e) {
        switch (e.kind) {
            case AndroidUsageSnapshot.KIND_SCREEN_ON: return "☀";
            case AndroidUsageSnapshot.KIND_SCREEN_OFF: return "☾";
            case AndroidUsageSnapshot.KIND_LOCKED: return "🔒";
            case AndroidUsageSnapshot.KIND_UNLOCKED: return "✓";
            case AndroidUsageSnapshot.KIND_INSTALLED: return "↓";
            case AndroidUsageSnapshot.KIND_UPDATED: return "↻";
            case AndroidUsageSnapshot.KIND_UNINSTALLED: return "×";
            case KIND_DEVICE_BOOT: return "●";
            case AndroidUsageSnapshot.KIND_APP_INTERACTION: return "•";
            case AndroidUsageSnapshot.KIND_SHORTCUT: return "↗";
            default: return "";
        }
    }

    private static String verboseDuration(long ms) {
        if (ms <= 0L) return "0 seconds";
        long seconds = Math.max(0L, ms / 1000L);
        if (seconds < 60L) return seconds + (seconds == 1L ? " second" : " seconds");
        long minutes = seconds / 60L;
        long remainingSeconds = seconds % 60L;
        if (minutes < 60L) {
            return minutes + "m" + (remainingSeconds == 0L ? "" : " " + remainingSeconds + "s");
        }
        long hours = minutes / 60L;
        long remainingMinutes = minutes % 60L;
        if (hours < 24L) return hours + "h" + (remainingMinutes == 0L ? "" : " " + remainingMinutes + "m");
        long days = hours / 24L;
        return days + "d " + (hours % 24L) + "h";
    }

    private String time(long ms) {
        return new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date(ms));
    }

    private String dateTime(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(ms));
    }

    private GradientDrawable oval(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(color);
        return shape;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radiusDp));
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class TimelineAdapter extends RowsAdapter<Holder> {
        private static final int TYPE_EVENT = 0;
        private static final int TYPE_HEADER = 1;
        private static final int TYPE_EMPTY = 2;
        private final List<TimelineRow> rows;

        TimelineAdapter(List<TimelineRow> rows) { this.rows = rows; }

        @Override public int getItemViewType(int position) {
            TimelineRow row = rows.get(position);
            return row.empty ? TYPE_EMPTY : row.header ? TYPE_HEADER : TYPE_EVENT;
        }

        @Override
        public Holder onCreateViewHolder(ViewGroup parent, int type) {
            if (type == TYPE_HEADER) return new HeaderHolder(headerView(parent));
            if (type == TYPE_EMPTY) return new TextHolder(emptyView(parent));
            return new EventHolder(buildTimelineEventView(parent));
        }

        @Override public void onBindViewHolder(Holder raw, int position) {
            TimelineRow row = rows.get(position);
            if (raw instanceof HeaderHolder) {
                ((HeaderHolder) raw).text.setText(row.label);
                return;
            }
            if (raw instanceof TextHolder) {
                ((TextHolder) raw).text.setText("Android has no retained events for this period.");
                return;
            }
            EventHolder holder = (EventHolder) raw;
            AndroidUsageSnapshot.TimelineEntry e = row.entry;
            holder.time.setText(time(e.startMs));
            holder.title.setText(eventTitle(e));
            String sub = eventSubtitle(e);
            holder.subtitle.setText(sub);
            holder.subtitle.setVisibility(TextUtils.isEmpty(sub) ? View.GONE : View.VISIBLE);
            if (!TextUtils.isEmpty(e.packageName)) {
                holder.icon.setImageDrawable(appIcon(e.packageName));
                holder.icon.setVisibility(View.VISIBLE);
                holder.glyph.setVisibility(View.GONE);
            } else {
                holder.icon.setVisibility(View.GONE);
                holder.glyph.setVisibility(View.VISIBLE);
                holder.glyph.setText(eventGlyph(e));
            }
            holder.itemView.setOnClickListener(TextUtils.isEmpty(e.packageName)
                    ? null : v -> showAppDetails(e.packageName));
        }

        @Override public int getItemCount() { return rows.size(); }
    }

    private View buildTimelineEventView(ViewGroup parent) {
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int iconSize=AppIconSize.pixels(getContext(),40);
        row.setMinimumHeight(Math.max(dp(64),iconSize+dp(2)));
        row.setPadding(0, dp(1), dp(6), dp(1));

        TextView time = new TextView(parent.getContext());
        time.setId(View.generateViewId());
        time.setTextColor(TEXT);
        time.setTextSize(12f);
        time.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        time.setPadding(dp(2), 0, dp(4), 0);
        row.addView(time, new LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout marker = new FrameLayout(parent.getContext());
        marker.setId(View.generateViewId());
        LinearLayout.LayoutParams markerLp = new LinearLayout.LayoutParams(
                iconSize+dp(10), ViewGroup.LayoutParams.MATCH_PARENT);
        row.addView(marker, markerLp);

        View rail = new View(parent.getContext());
        rail.setBackgroundColor(TIMELINE_RAIL);
        FrameLayout.LayoutParams railLp = new FrameLayout.LayoutParams(
                dp(2), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL);
        marker.addView(rail, railLp);

        ImageView icon = new ImageView(parent.getContext());
        icon.setId(View.generateViewId());
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setBackground(oval(Color.WHITE));
        int inset=AppIconSize.pixels(getContext(),3);
        icon.setPadding(inset,inset,inset,inset);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(
                iconSize, iconSize, Gravity.CENTER);
        marker.addView(icon, iconLp);

        TextView glyph = new TextView(parent.getContext());
        glyph.setId(View.generateViewId());
        glyph.setGravity(Gravity.CENTER);
        glyph.setTextColor(Color.WHITE);
        glyph.setTextSize(20f);
        glyph.setTypeface(Typeface.DEFAULT_BOLD);
        glyph.setBackground(oval(TIMELINE_RAIL));
        FrameLayout.LayoutParams glyphLp = new FrameLayout.LayoutParams(
                dp(32), dp(32), Gravity.CENTER);
        marker.addView(glyph, glyphLp);

        LinearLayout body = new LinearLayout(parent.getContext());
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_VERTICAL);
        body.setPadding(dp(3), dp(4), 0, dp(4));
        TextView title = new TextView(parent.getContext());
        title.setId(View.generateViewId());
        title.setTextColor(TEXT);
        title.setTextSize(16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(title);
        TextView sub = new TextView(parent.getContext());
        sub.setId(View.generateViewId());
        sub.setTextColor(TEXT);
        sub.setTextSize(13f);
        body.addView(sub);
        row.addView(body, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setTag(new int[]{time.getId(), icon.getId(), glyph.getId(),
                title.getId(), sub.getId()});
        return row;
    }

    private final class EventHolder extends Holder {
        final TextView time;
        final ImageView icon;
        final TextView glyph;
        final TextView title;
        final TextView subtitle;
        EventHolder(View item) {
            super(item);
            int[] ids = (int[]) item.getTag();
            time = item.findViewById(ids[0]);
            icon = item.findViewById(ids[1]);
            glyph = item.findViewById(ids[2]);
            title = item.findViewById(ids[3]);
            subtitle = item.findViewById(ids[4]);
        }
    }

    private View headerView(ViewGroup parent) {
        TextView text = new TextView(parent.getContext());
        text.setTextColor(TEXT);
        text.setTextSize(15f);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setMinHeight(buttonPixels(34));
        text.setPadding(dp(117), dp(5), dp(10), dp(5));
        text.setBackgroundColor(BG_HEADER);
        return text;
    }

    private View emptyView(ViewGroup parent) {
        TextView text = new TextView(parent.getContext());
        text.setTextColor(TEXT_SECONDARY);
        text.setTextSize(15f);
        text.setGravity(Gravity.CENTER);
        text.setPadding(dp(24), dp(50), dp(24), dp(50));
        return text;
    }

    private static final class HeaderHolder extends Holder {
        final TextView text;
        HeaderHolder(View item) { super(item); text = (TextView) item; }
    }

    private static final class TextHolder extends Holder {
        final TextView text;
        TextHolder(View item) { super(item); text = (TextView) item; }
    }

    private final class OverviewAdapter extends RowsAdapter<Holder> {
        private final Snapshot data;
        private final List<AppAggregate> apps;
        OverviewAdapter(Snapshot data) {
            this.data = data;
            this.apps = buildAggregates(data);
            data.summary.appUsageMs=0;
            data.summary.appsUsed=0;
            for(AppAggregate app:apps) if(app.displayUsageMs()>0) {
                data.summary.appUsageMs+=app.displayUsageMs();
                data.summary.appsUsed++;
            }
            if (apps.size() > 25) apps.subList(25, apps.size()).clear();
        }
        @Override public int getItemViewType(int p) { return p == 0 ? 0 : 1; }
        @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
            return type == 0 ? new TextHolder(buildOverviewSummary(parent)) : new AppHolder(buildAppRow(parent));
        }
        @Override public void onBindViewHolder(Holder holder, int position) {
            if (position == 0) {
                AndroidUsageSnapshot.Summary s = data.summary;
                ((TextHolder) holder).text.setText(
                        "TODAY / SELECTED PERIOD\n\n"
                                + "Screen on   " + verboseDuration(s.screenOnMs)
                                + "\nScreen off  " + verboseDuration(s.screenOffMs)
                                + "\nApp usage   " + verboseDuration(s.appUsageMs)
                                + "\nUnlocks     " + s.unlockCount
                                + "\nApps used   " + s.appsUsed
                                + "\n\nMOST USED APPS");
                return;
            }
            bindAppHolder((AppHolder) holder, apps.get(position - 1), true);
        }
        @Override public int getItemCount() { return 1 + apps.size(); }
    }

    private View buildOverviewSummary(ViewGroup parent) {
        TextView text = new TextView(parent.getContext());
        text.setTextColor(TEXT);
        text.setTextSize(16f);
        text.setLineSpacing(dp(3), 1f);
        text.setPadding(dp(22), dp(22), dp(22), dp(18));
        text.setBackground(rounded(Color.rgb(38, 40, 43), 0));
        return text;
    }

    private final class DetailedAdapter extends RowsAdapter<AppHolder> {
        private final List<AppAggregate> apps;
        DetailedAdapter(List<AppAggregate> apps) { this.apps = apps; }
        @Override public AppHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new AppHolder(buildAppRow(parent));
        }
        @Override public void onBindViewHolder(AppHolder holder, int position) {
            bindAppHolder(holder, apps.get(position), false);
        }
        @Override public int getItemCount() { return apps.size(); }
    }

    private View buildAppRow(ViewGroup parent) {
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(14), dp(10));
        row.setMinimumHeight(dp(84));

        ImageView icon = new ImageView(parent.getContext());
        icon.setId(View.generateViewId());
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iconSize=AppIconSize.pixels(getContext(),52);
        row.addView(icon, new LinearLayout.LayoutParams(iconSize,iconSize));

        LinearLayout body = new LinearLayout(parent.getContext());
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), 0, 0, 0);
        TextView title = new TextView(parent.getContext());
        title.setId(View.generateViewId());
        title.setTextColor(TEXT);
        title.setTextSize(17f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(title);
        TextView usage = new TextView(parent.getContext());
        usage.setId(View.generateViewId());
        usage.setTextColor(TEXT);
        usage.setTextSize(14f);
        body.addView(usage);
        TextView meta = new TextView(parent.getContext());
        meta.setId(View.generateViewId());
        meta.setTextColor(TEXT_MUTED);
        meta.setTextSize(11f);
        meta.setMaxLines(2);
        body.addView(meta);
        row.addView(body, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setTag(new int[]{icon.getId(), title.getId(), usage.getId(), meta.getId()});
        return row;
    }

    private void bindAppHolder(AppHolder holder, AppAggregate a, boolean compact) {
        holder.icon.setImageDrawable(appIcon(a.packageName));
        holder.title.setText(a.label);
        holder.usage.setText(verboseDuration(a.displayUsageMs()));
        AndroidUsageSnapshot.PackageState state=collected==null?null:collected.packages.get(a.packageName);
        String type=state==null||state.firstInstallMs<=0?"unknown":a.systemApp?"system":"user";
        if (compact) {
            holder.meta.setText(a.sessions + " exact sessions · " + type);
        } else {
            String last = a.lastUsedMs > 0L ? time(a.lastUsedMs) : "not retained";
            holder.meta.setText(a.sessions + " sessions · longest "
                    + verboseDuration(a.longestSessionMs) + " · last " + last + " · " + type);
        }
        holder.itemView.setOnClickListener(v -> showAppDetails(a.packageName));
    }

    private static final class AppHolder extends Holder {
        final ImageView icon;
        final TextView title;
        final TextView usage;
        final TextView meta;
        AppHolder(View item) {
            super(item);
            int[] ids = (int[]) item.getTag();
            icon = item.findViewById(ids[0]);
            title = item.findViewById(ids[1]);
            usage = item.findViewById(ids[2]);
            meta = item.findViewById(ids[3]);
        }
    }

    private final class InstallAdapter extends RowsAdapter<Holder> {
        private static final int HEADER = 1;
        private static final int EVENT = 0;
        private static final int EMPTY = 2;
        private final List<InstallRow> rows;
        InstallAdapter(List<InstallRow> rows) { this.rows = rows; }
        boolean isHeader(int position) { return rows.get(position).header || rows.get(position).empty; }
        @Override public int getItemViewType(int position) {
            InstallRow row = rows.get(position);
            return row.empty ? EMPTY : row.header ? HEADER : EVENT;
        }
        @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
            if (type == HEADER) return new HeaderHolder(buildInstallHeader(parent));
            if (type == EMPTY) return new TextHolder(emptyView(parent));
            return new InstallHolder(buildInstallCard(parent));
        }
        @Override public void onBindViewHolder(Holder raw, int position) {
            InstallRow row = rows.get(position);
            if (raw instanceof HeaderHolder) {
                ((HeaderHolder) raw).text.setText(row.label);
                return;
            }
            if (raw instanceof TextHolder) {
                ((TextHolder) raw).text.setText("No current apps have an install or last update in this period.");
                return;
            }
            InstallHolder holder = (InstallHolder) raw;
            AndroidUsageSnapshot.TimelineEntry e = row.entry;
            holder.icon.setImageDrawable(appIcon(e.packageName));
            holder.title.setText(TextUtils.isEmpty(e.appLabel) ? e.packageName : e.appLabel);
            String action = AndroidUsageSnapshot.KIND_INSTALLED.equals(e.kind) ? "↓ installed"
                    : AndroidUsageSnapshot.KIND_UPDATED.equals(e.kind) ? "↻ updated" : "× uninstalled";
            String detail = installActionDetail(action, e);
            holder.detail.setText(detail.startsWith(action) ? detail : action + " · " + detail);
            holder.time.setText(time(e.startMs));
            holder.source.setText(TextUtils.isEmpty(e.source) ? "Source not exposed" : e.source);
            holder.itemView.setOnClickListener(TextUtils.isEmpty(e.packageName)
                    ? null : v -> showAppDetails(e.packageName));
        }
        @Override public int getItemCount() { return rows.size(); }
    }

    private View buildInstallHeader(ViewGroup parent) {
        TextView text = new TextView(parent.getContext());
        text.setTextColor(ACCENT);
        text.setTextSize(17f);
        text.setPadding(dp(14), dp(16), dp(8), dp(8));
        text.setBackgroundColor(BG);
        return text;
    }

    private View buildInstallCard(ViewGroup parent) {
        LinearLayout root = new LinearLayout(parent.getContext());
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.TOP);
        root.setPadding(dp(12), dp(10), dp(10), dp(10));
        root.setMinimumHeight(dp(120));

        ImageView icon = new ImageView(parent.getContext());
        icon.setId(View.generateViewId());
        int iconSize=AppIconSize.pixels(getContext(),44);
        root.addView(icon, new LinearLayout.LayoutParams(iconSize,iconSize));

        LinearLayout body = new LinearLayout(parent.getContext());
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(10), 0, 0, 0);
        TextView title = new TextView(parent.getContext());
        title.setId(View.generateViewId());
        title.setTextColor(TEXT);
        title.setTextSize(16f);
        body.addView(title);
        TextView detail = new TextView(parent.getContext());
        detail.setId(View.generateViewId());
        detail.setTextColor(TEXT_SECONDARY);
        detail.setTextSize(12f);
        body.addView(detail);
        TextView time = new TextView(parent.getContext());
        time.setId(View.generateViewId());
        time.setTextColor(TEXT);
        time.setTextSize(13f);
        body.addView(time);
        TextView source = new TextView(parent.getContext());
        source.setId(View.generateViewId());
        source.setTextColor(TEXT_MUTED);
        source.setTextSize(10f);
        body.addView(source);
        root.addView(body, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.setTag(new int[]{icon.getId(), title.getId(), detail.getId(), time.getId(), source.getId()});
        return root;
    }

    private static final class InstallHolder extends Holder {
        final ImageView icon;
        final TextView title;
        final TextView detail;
        final TextView time;
        final TextView source;
        InstallHolder(View item) {
            super(item);
            int[] ids = (int[]) item.getTag();
            icon = item.findViewById(ids[0]);
            title = item.findViewById(ids[1]);
            detail = item.findViewById(ids[2]);
            time = item.findViewById(ids[3]);
            source = item.findViewById(ids[4]);
        }
    }

    private final class HeatmapAdapter extends RowsAdapter<HeatmapHolder> {
        private final List<HeatmapDay> days;
        private long maxHourMs = 1L;
        HeatmapAdapter(List<HeatmapDay> days) {
            this.days = days;
            for (HeatmapDay day : days) for (long value : day.hours) maxHourMs = Math.max(maxHourMs, value);
        }
        @Override public HeatmapHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            return new HeatmapHolder(buildHeatmapRow(parent));
        }
        @Override public void onBindViewHolder(HeatmapHolder holder, int position) {
            HeatmapDay day = days.get(position);
            holder.date.setText(new SimpleDateFormat("MMM dd", Locale.getDefault()).format(new Date(day.dayMs)));
            holder.total.setText(verboseDuration(day.totalMs));
            for (int hour = 0; hour < 24; hour++) {
                long value = day.hours[hour];
                float ratio = Math.min(1f, value / (float) maxHourMs);
                int alpha = value <= 0L ? 24 : 45 + Math.round(210f * ratio);
                TextView cell = holder.cells[hour];
                cell.setBackgroundColor(Color.argb(alpha, 255, 92, 42));
                final int h = hour;
                cell.setOnClickListener(v -> Toast.makeText(context,
                        String.format(Locale.getDefault(), "%02d:00–%02d:59 · %s", h, h,
                                verboseDuration(day.hours[h])), Toast.LENGTH_SHORT).show());
            }
        }
        @Override public int getItemCount() { return days.size(); }
    }

    private View buildHeatmapRow(ViewGroup parent) {
        LinearLayout root = new LinearLayout(parent.getContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(12), dp(10), dp(10));

        LinearLayout heading = new LinearLayout(parent.getContext());
        heading.setOrientation(LinearLayout.HORIZONTAL);
        TextView date = new TextView(parent.getContext());
        date.setId(View.generateViewId());
        date.setTextColor(TEXT);
        date.setTextSize(15f);
        date.setTypeface(Typeface.DEFAULT_BOLD);
        heading.addView(date, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView total = new TextView(parent.getContext());
        total.setId(View.generateViewId());
        total.setTextColor(TEXT_SECONDARY);
        total.setTextSize(12f);
        heading.addView(total);
        root.addView(heading);

        LinearLayout heat = new LinearLayout(parent.getContext());
        heat.setOrientation(LinearLayout.HORIZONTAL);
        heat.setPadding(0, dp(7), 0, 0);
        int[] ids = new int[26];
        ids[0] = date.getId();
        ids[1] = total.getId();
        for (int i = 0; i < 24; i++) {
            TextView cell = new TextView(parent.getContext());
            cell.setId(View.generateViewId());
            cell.setGravity(Gravity.CENTER);
            cell.setText(i % 6 == 0 ? Integer.toString(i) : "");
            cell.setTextSize(7f);
            cell.setTextColor(Color.WHITE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(30), 1f);
            lp.setMargins(dp(1), 0, dp(1), 0);
            heat.addView(cell, lp);
            ids[i + 2] = cell.getId();
        }
        root.addView(heat, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.setTag(ids);
        return root;
    }

    private static final class HeatmapHolder extends Holder {
        final TextView date;
        final TextView total;
        final TextView[] cells = new TextView[24];
        HeatmapHolder(View item) {
            super(item);
            int[] ids = (int[]) item.getTag();
            date = item.findViewById(ids[0]);
            total = item.findViewById(ids[1]);
            for (int i = 0; i < 24; i++) cells[i] = item.findViewById(ids[i + 2]);
        }
    }

    private static class Holder {
        final View itemView;
        Holder(View item) { itemView=item; }
    }

    private abstract static class RowsAdapter<H extends Holder> extends BaseAdapter {
        abstract H onCreateViewHolder(ViewGroup parent,int type);
        abstract void onBindViewHolder(H holder,int position);
        abstract int getItemCount();
        @Override public final int getCount(){return getItemCount();}
        @Override public final Object getItem(int position){return position;}
        @Override public final long getItemId(int position){return position;}
        @Override public int getViewTypeCount(){return 3;}
        @SuppressWarnings("unchecked")
        @Override public View getView(int position,View recycled,ViewGroup parent) {
            H holder=recycled==null?onCreateViewHolder(parent,getItemViewType(position))
                    :(H)recycled.getTag(R.id.usage_row_holder);
            View item=holder.itemView;
            item.setTag(R.id.usage_row_holder,holder);
            item.setLayoutParams(new AbsListView.LayoutParams(-1,-2));
            onBindViewHolder(holder,position);
            return item;
        }
    }

    /** Date headers span both columns, just as in Smart S Launcher's install grid. */
    private final class InstallGrid extends BaseAdapter {
        final InstallAdapter items;
        final List<int[]> rows=new ArrayList<>();
        InstallGrid(InstallAdapter items) {
            this.items=items;
            for(int i=0;i<items.getCount();i++){
                if(items.isHeader(i)) rows.add(new int[]{i});
                else if(i+1<items.getCount()&&!items.isHeader(i+1)) {
                    rows.add(new int[]{i,i+1}); i++;
                } else rows.add(new int[]{i,-1});
            }
        }
        @Override public int getCount(){return rows.size();}
        @Override public Object getItem(int n){return rows.get(n);}
        @Override public long getItemId(int n){return n;}
        @Override public View getView(int n,View old,ViewGroup parent) {
            int[] row=rows.get(n);
            LinearLayout group=old instanceof LinearLayout?(LinearLayout)old:new LinearLayout(parent.getContext());
            group.removeAllViews();
            for(int index:row) {
                View v=index>=0?items.getView(index,null,group):new View(group.getContext());
                group.addView(v,new LinearLayout.LayoutParams(0,-2,1));
            }
            return group;
        }
    }

    private static final class Snapshot {
        final List<AndroidUsageSnapshot.TimelineEntry> exact,daily,installs;
        final AndroidUsageSnapshot.Summary summary;
        Snapshot(List<AndroidUsageSnapshot.TimelineEntry> exact,List<AndroidUsageSnapshot.TimelineEntry> daily,
                 List<AndroidUsageSnapshot.TimelineEntry> installs,AndroidUsageSnapshot.Summary summary) {
            this.exact=exact;this.daily=daily;this.installs=installs;this.summary=summary;
        }
    }

    private static final class TimelineRow {
        final boolean header;
        final boolean empty;
        final String label;
        final AndroidUsageSnapshot.TimelineEntry entry;
        private TimelineRow(boolean header, boolean empty, String label,
                            AndroidUsageSnapshot.TimelineEntry entry) {
            this.header = header;
            this.empty = empty;
            this.label = label;
            this.entry = entry;
        }
        static TimelineRow header(String label) { return new TimelineRow(true, false, label, null); }
        static TimelineRow event(AndroidUsageSnapshot.TimelineEntry e) { return new TimelineRow(false, false, null, e); }
        static TimelineRow empty() { return new TimelineRow(false, true, null, null); }
    }

    private static final class InstallRow {
        final boolean header;
        final boolean empty;
        final String label;
        final AndroidUsageSnapshot.TimelineEntry entry;
        private InstallRow(boolean header, boolean empty, String label,
                           AndroidUsageSnapshot.TimelineEntry entry) {
            this.header = header;
            this.empty = empty;
            this.label = label;
            this.entry = entry;
        }
        static InstallRow header(String label) { return new InstallRow(true, false, label, null); }
        static InstallRow event(AndroidUsageSnapshot.TimelineEntry e) { return new InstallRow(false, false, null, e); }
        static InstallRow empty() { return new InstallRow(false, true, null, null); }
    }

    private static final class AppAggregate {
        final String packageName;
        final String label;
        final boolean systemApp;
        long dailyUsageMs;
        long exactUsageMs;
        long longestSessionMs;
        long firstUsedMs = Long.MAX_VALUE;
        long lastUsedMs;
        int sessions;
        int interactions;
        int shortcuts;
        AppAggregate(String packageName, String label, boolean systemApp) {
            this.packageName = packageName;
            this.label = label;
            this.systemApp = systemApp;
        }
        long displayUsageMs() { return dailyUsageMs > 0L ? dailyUsageMs : exactUsageMs; }
    }

    private static final class HeatmapDay {
        final long dayMs;
        final long[] hours = new long[24];
        long totalMs;
        HeatmapDay(long dayMs) { this.dayMs = dayMs; }
    }
}

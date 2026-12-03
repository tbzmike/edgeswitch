package za.co.edgeswitch.sidebar;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.view.HapticFeedbackConstants;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class SidebarService extends Service {
    static final String STATE = "za.co.edgeswitch.sidebar.STATE";
    private static final String STOP = "za.co.edgeswitch.sidebar.STOP";
    private static final String CHANNEL = "sidebar";
    private static final String HANDLE_Y = "handle_y";
    static boolean running;
    private Context windowContext;
    private SharedPreferences prefs;
    private WindowManager wm;
    private AppOpsManager ops;
    private View handle;
    private Panel panel;
    private Ui.Palette colors;
    private ListView list;
    private EditText search;
    private String searchKey = "";
    private LinearLayout itemMenu;
    private TextView empty, allTab, recentTab, pinnedTab, disabledTab, settingsTab;
    private List<Entry> catalog;
    private Boolean lastDeveloperState;
    private int selected, generation;
    private boolean screenRegistered, packageRegistered, watching, destroyed;
    private ExecutorService worker;
    private Future<?> query;
    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener = (p,key) -> {
        if ("left".equals(key) && running) replaceHandle();
    };
    private final AppOpsManager.OnOpChangedListener opListener = (op,pkg) -> {
        if (getPackageName().equals(pkg)) getMainExecutorCompat(() -> {
            if (!destroyed && !Settings.canDrawOverlays(this)) stopSelf();
        });
    };
    private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) closePanel();
        }
    };
    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            catalog = null;
            if (panel != null) loadApps();
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        prefs = Ui.prefs(this);
        if (Build.VERSION.SDK_INT >= 30) {
            android.hardware.display.DisplayManager displayManager = getSystemService(android.hardware.display.DisplayManager.class);
            android.view.Display display = displayManager.getDisplay(android.view.Display.DEFAULT_DISPLAY);
            windowContext = display == null ? this
                    : createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
        } else windowContext = this;
        wm = windowContext.getSystemService(WindowManager.class);
        worker = Executors.newSingleThreadExecutor(r -> new Thread(r,"EdgeSwitch catalog"));
        prefs.registerOnSharedPreferenceChangeListener(prefListener);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (running) return START_NOT_STICKY;
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Sidebar control",NotificationManager.IMPORTANCE_LOW));
            PendingIntent settings = PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);
            PendingIntent stop = PendingIntent.getService(this,2,new Intent(this,SidebarService.class).setAction(STOP),
                    PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new Notification.Builder(this,CHANNEL)
                    .setSmallIcon(R.drawable.ic_status).setContentTitle("EdgeSwitch is on")
                    .setContentText("Tap for settings or stop the sidebar.").setContentIntent(settings)
                    .addAction(new Notification.Action.Builder(null,"Stop",stop).build())
                    .setOnlyAlertOnce(true).setOngoing(true).setVisibility(Notification.VISIBILITY_SECRET).build();
            if (Build.VERSION.SDK_INT >= 34) startForeground(10,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(10,notification);
            if (!Settings.canDrawOverlays(this) || !addHandle()) { stopSelf(); return START_NOT_STICKY; }
            IntentFilter screen = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            registerLocal(screenReceiver,screen);
            screenRegistered = true;
            IntentFilter packages = new IntentFilter();
            packages.addAction(Intent.ACTION_PACKAGE_ADDED);
            packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
            packages.addAction(Intent.ACTION_PACKAGE_CHANGED);
            packages.addDataScheme("package");
            registerLocal(packageReceiver,packages);
            packageRegistered = true;
            ops = getSystemService(AppOpsManager.class);
            if (ops != null) {
                ops.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,getPackageName(),opListener);
                watching = true;
            }
            running = true;
            announce();
        } catch (RuntimeException ex) {
            Log.w("EdgeSwitch","Cannot start sidebar",ex);
            Toast.makeText(this,"Could not show the sidebar on this device.",Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void registerLocal(BroadcastReceiver receiver,IntentFilter filter) {
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver,filter,RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver,filter);
    }
    private void getMainExecutorCompat(Runnable r) { new android.os.Handler(getMainLooper()).post(r); }
    private void announce() { sendBroadcast(new Intent(STATE).setPackage(getPackageName())); }
    private boolean left() { return prefs.getBoolean("left",false); }
    private int dp(int pixels) { return Ui.dp(windowContext,pixels); }

    private WindowManager.LayoutParams params(int width,int height,boolean isPanel) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        if (isPanel) flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        else flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(width,height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.CENTER_VERTICAL | (left() ? Gravity.LEFT : Gravity.RIGHT);
        p.x = dp(9);
        if (!isPanel) p.y = HandlePosition.offset(prefs.getInt(HANDLE_Y,0),
                HandlePosition.travel(safeSize().y,height));
        if (isPanel) p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED;
        p.setTitle(isPanel ? "EdgeSwitch panel" : "EdgeSwitch handle");
        return p;
    }

    private boolean addHandle() {
        if (handle != null) return true;
        if (!Settings.canDrawOverlays(this)) return false;
        LinearLayout tap = new LinearLayout(windowContext);
        tap.setGravity(Gravity.CENTER);
        View stripe = new View(windowContext);
        stripe.setBackground(Ui.bordered(windowContext,new Ui.Palette(windowContext).accent,6,0x55333333));
        tap.addView(stripe,new LinearLayout.LayoutParams(dp(7),dp(52)));
        tap.setContentDescription("Open EdgeSwitch sidebar");
        tap.setFocusable(true);
        tap.setOnClickListener(v -> {
            KeyguardManager locks = getSystemService(KeyguardManager.class);
            if (locks != null && locks.isKeyguardLocked()) return;
            if (panel == null) showPanel(); else closePanel();
        });
        WindowManager.LayoutParams layout=params(dp(32),dp(72),false);
        tap.setOnTouchListener(new HandleDrag(tap,layout));
        tap.setOnLongClickListener(v -> {
            Toast.makeText(this,"Hold the handle, then drag it to either edge.",Toast.LENGTH_SHORT).show();
            return true;
        });
        try {
            wm.addView(tap,layout);
            handle = tap;
            return true;
        } catch (RuntimeException ex) {
            Log.w("EdgeSwitch","Overlay handle rejected",ex);
            return false;
        }
    }

    private android.graphics.Point safeSize() {
        if (Build.VERSION.SDK_INT>=30) {
            android.view.WindowMetrics metrics=wm.getCurrentWindowMetrics();
            android.graphics.Insets insets=metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
            return new android.graphics.Point(metrics.getBounds().width()-insets.left-insets.right,
                    metrics.getBounds().height()-insets.top-insets.bottom);
        }
        android.util.DisplayMetrics m=windowContext.getResources().getDisplayMetrics();
        return new android.graphics.Point(m.widthPixels,m.heightPixels);
    }

    private final class HandleDrag implements View.OnTouchListener,View.OnAttachStateChangeListener {
        private final View view;
        private final WindowManager.LayoutParams layout;
        private final int slop;
        private float downX,downY;
        private int width,travel,originalX,originalY,currentX,currentY;
        private boolean active,armed,originalLeft;
        private final Runnable hold = this::beginDrag;
        private void beginDrag() {
            if (!active || !view.isAttachedToWindow()) return;
            KeyguardManager locks=getSystemService(KeyguardManager.class);
            if(locks!=null && locks.isKeyguardLocked()) {active=false;return;}
            armed=true;
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            if (panel!=null) closePanel();
        }

        HandleDrag(View view,WindowManager.LayoutParams layout) {
            this.view=view;this.layout=layout;
            slop=ViewConfiguration.get(windowContext).getScaledTouchSlop();
            view.addOnAttachStateChangeListener(this);
        }
        @Override public void onViewAttachedToWindow(View v) {}
        @Override public void onViewDetachedFromWindow(View v) {active=armed=false;v.removeCallbacks(hold);}

        @Override public boolean onTouch(View v,MotionEvent e) {
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX=e.getRawX();downY=e.getRawY();
                    android.graphics.Point size=safeSize();
                    width=size.x;travel=HandlePosition.travel(size.y,layout.height);
                    originalLeft=left();originalY=layout.y;
                    originalX=originalLeft?dp(9):width-layout.width-dp(9);
                    currentX=originalX;currentY=originalY;
                    active=true;armed=false;
                    view.postDelayed(hold,ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!active) return true;
                    int dx=Math.round(e.getRawX()-downX),dy=Math.round(e.getRawY()-downY);
                    if (!armed) {
                        if (Math.abs(dx)>slop||Math.abs(dy)>slop) {active=false;view.removeCallbacks(hold);}
                    } else {
                        currentX=HandlePosition.bound(originalX+dx,0,Math.max(0,width-layout.width));
                        currentY=HandlePosition.bound(originalY+dy,-travel,travel);
                        move(Gravity.LEFT,currentX,currentY);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    view.removeCallbacks(hold);
                    if (armed) {
                        boolean dockLeft=HandlePosition.docksLeft(currentX,width,layout.width);
                        move(dockLeft?Gravity.LEFT:Gravity.RIGHT,dp(9),currentY);
                        prefs.edit().putBoolean("left",dockLeft).putInt(HANDLE_Y,HandlePosition.save(currentY,travel)).apply();
                    } else if (active) view.performClick();
                    active=armed=false;
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_CANCEL:
                    view.removeCallbacks(hold);
                    if(armed)move(originalLeft?Gravity.LEFT:Gravity.RIGHT,dp(9),originalY);
                    active=armed=false;
                    return true;
                default: return true;
            }
        }
        private void move(int side,int x,int y) {
            if (!view.isAttachedToWindow()) return;
            layout.gravity=side|Gravity.CENTER_VERTICAL;
            layout.x=x;layout.y=y;
            try {wm.updateViewLayout(view,layout);}
            catch (IllegalArgumentException removed) {active=armed=false;}
        }
    }

    private void replaceHandle() {
        closePanel();
        detach(handle);
        handle = null;
        if (!addHandle()) stopSelf();
    }

    private void showPanel() {
        if (panel != null || !Settings.canDrawOverlays(this)) return;
        colors = new Ui.Palette(windowContext);
        Panel frame = new Panel(windowContext);
        frame.setOrientation(LinearLayout.VERTICAL);
        frame.setFocusableInTouchMode(true);
        frame.setBackground(Ui.shape(windowContext,colors.panel,30));
        frame.setElevation(dp(8));
        frame.setPadding(dp(12),dp(10),dp(12),dp(12));
        LinearLayout bar = new LinearLayout(windowContext);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView badge = new ImageView(windowContext);
        badge.setImageResource(R.drawable.ic_edge_glyph);
        badge.setImageTintList(android.content.res.ColorStateList.valueOf(colors.onContainer));
        badge.setBackground(Ui.shape(windowContext,colors.container,16));
        badge.setPadding(dp(9),dp(9),dp(9),dp(9));
        LinearLayout.LayoutParams badgeSize = new LinearLayout.LayoutParams(dp(39),dp(39));
        badgeSize.rightMargin = dp(10);
        bar.addView(badge,badgeSize);
        TextView title = Ui.label(windowContext,"EdgeSwitch",22,colors.text);
        Ui.emphasize(title);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        title.setGravity(Gravity.CENTER_VERTICAL);
        TextView close = Ui.action(windowContext,"Close",false,colors);
        close.setOnClickListener(v -> closePanel());
        Ui.pressMotion(close);
        bar.addView(close,new LinearLayout.LayoutParams(dp(64),dp(48)));
        Ui.place(windowContext,frame,bar,0);
        LinearLayout searchBar = new LinearLayout(windowContext);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        search = new EditText(windowContext);
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setTextColor(colors.text);
        search.setHintTextColor(colors.sub);
        search.setHint("Search apps & settings");
        search.setContentDescription("Search apps & settings");
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        search.setPadding(dp(14),0,dp(10),0);
        search.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search,0,0,0);
        search.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(colors.sub));
        search.setCompoundDrawablePadding(dp(8));
        search.setBackground(Ui.shape(windowContext,colors.surface,28));
        search.setOnFocusChangeListener((v, focused) -> v.setBackground(focused
                ? Ui.bordered(windowContext,colors.surface,28,colors.outline)
                : Ui.shape(windowContext,colors.surface,28)));
        if (Build.VERSION.SDK_INT >= 29 && search.getTextCursorDrawable() != null) {
            Drawable cursor = search.getTextCursorDrawable().mutate();
            cursor.setTint(colors.accent);
            search.setTextCursorDrawable(cursor);
        }
        searchBar.addView(search,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView clear = Ui.action(windowContext,"Clear",false,colors);
        clear.setContentDescription("Clear search");
        Ui.pressMotion(clear);
        clear.setVisibility(View.GONE);
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(dp(63),dp(48));
        clearLp.leftMargin = dp(5);
        searchBar.addView(clear,clearLp);
        clear.setOnClickListener(v -> { if (search != null) search.setText(""); });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) { }
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {
                clear.setVisibility(s.length()==0 ? View.GONE : View.VISIBLE);
                String normalized = SearchRank.key(s.toString());
                if (!normalized.equals(searchKey)) {
                    dismissItemMenu();
                    searchKey = normalized;
                    renderList();
                }
            }
            @Override public void afterTextChanged(Editable e) { }
        });
        search.setOnEditorActionListener((v,id,event) -> {
            int decision=SearchSubmit.keyboard(id,event!=null,event==null?0:event.getKeyCode(),
                    event==null?0:event.getAction(),event!=null && event.isCanceled());
            if(decision==SearchSubmit.IGNORE) return false;
            if(decision==SearchSubmit.CONSUME) return true;
            int index=SearchSubmit.resultIndex(searchKey,list==null?0:list.getCount());
            if(index>=0) open((Entry)list.getItemAtPosition(index));
            else if (!searchKey.isEmpty() && catalog!=null)
                Toast.makeText(this,"No matching apps or settings.",Toast.LENGTH_SHORT).show();
            return true;
        });
        Ui.place(windowContext,frame,searchBar,7);
        itemMenu=new LinearLayout(windowContext);
        itemMenu.setOrientation(LinearLayout.VERTICAL);
        itemMenu.setVisibility(View.GONE);
        Ui.place(windowContext,frame,itemMenu,4);

        LinearLayout tabs = new LinearLayout(windowContext);
        pinnedTab = tab(tabs,"Pinned",0);
        recentTab = tab(tabs,"Recent",1);
        allTab = tab(tabs,"All apps",2);
        disabledTab = tab(tabs,"Disabled",3);
        settingsTab = tab(tabs,"Settings",4);
        Ui.place(windowContext,frame,tabs,7);
        empty = Ui.label(windowContext,"Loading apps…",14,colors.sub);
        empty.setPadding(dp(8),dp(14),dp(8),dp(8));
        Ui.place(windowContext,frame,empty,0);
        list = new ListView(windowContext);
        list.setDivider(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        list.setDividerHeight(dp(3));
        list.setDrawSelectorOnTop(true);
        list.setSelector(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf((colors.text & 0x00ffffff) | 0x25000000),
                null,Ui.shape(windowContext,android.graphics.Color.WHITE,16)));
        list.setVerticalScrollBarEnabled(true);
        list.setOnItemClickListener((p,item,pos,id) -> open((Entry)p.getItemAtPosition(pos)));
        list.setOnItemLongClickListener((p,item,pos,id) -> {
            showItemMenu((Entry)p.getItemAtPosition(pos));
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,0,1);
        lp.topMargin = dp(6);
        frame.addView(list,lp);
        int width = windowContext.getResources().getDisplayMetrics().widthPixels;
        int height = windowContext.getResources().getDisplayMetrics().heightPixels;
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowMetrics metrics = wm.getCurrentWindowMetrics();
            android.graphics.Insets insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            width = metrics.getBounds().width() - insets.left - insets.right;
            height = metrics.getBounds().height() - insets.top - insets.bottom;
        }
        try {
            wm.addView(frame,params(Math.max(1,Math.min(dp(348),width-dp(25))),
                    Math.max(1,Math.min(dp(610),height-dp(28))),true));
        } catch (RuntimeException ex) {
            Log.w("EdgeSwitch","Overlay panel rejected",ex);
            closePanel();
            return;
        }
        panel = frame;
        frame.requestFocus();
        Ui.panelIn(frame,left());
        selected = AppOrder.safeTab(prefs.getInt("tab",2));
        boolean developer = DeveloperState.enabled(this);
        if (lastDeveloperState == null || lastDeveloperState != developer) {
            catalog = null;
            lastDeveloperState = developer;
        }
        renderList();
        if (catalog == null) loadApps();
    }

    private TextView tab(LinearLayout tabs,String label,int id) {
        TextView button = Ui.action(windowContext,label,false,colors);
        button.setTextSize(12);
        button.setMaxLines(2);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setPadding(dp(3),dp(5),dp(3),dp(5));
        button.setOnClickListener(v -> {
            if (selected == id && searchKey.isEmpty()) return;
            selected = id;
            dismissItemMenu();
            if (search != null && search.length() != 0) search.setText("");
            hideKeyboard();
            if (panel != null) panel.requestFocus();
            prefs.edit().putInt("tab",id).apply();
            renderList();
            Ui.selectPulse(v);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
        if (id > 0) lp.leftMargin = dp(3);
        tabs.addView(button,lp);
        return button;
    }

    private void loadApps() {
        if (query != null) query.cancel(true);
        int ticket = ++generation;
        query = worker.submit(() -> {
            List<Entry> apps = new ArrayList<>();
            try {
                PackageManager pm = getPackageManager();
                Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                Map<String,Entry> unique = new HashMap<>();
                for (ResolveInfo match : pm.queryIntentActivities(launcher,AppLaunch.MATCH_INACTIVE)) {
                    if (Thread.currentThread().isInterrupted()) return;
                    if (match.activityInfo == null || !match.activityInfo.exported
                            || getPackageName().equals(match.activityInfo.packageName)) continue;
                    ComponentName name = new ComponentName(match.activityInfo.packageName,match.activityInfo.name);
                    String label;
                    try { label = String.valueOf(match.loadLabel(pm)); }
                    catch (RuntimeException ignored) { label = match.activityInfo.packageName; }
                    try {
                        // List disabled applications, not individual launcher aliases disabled by apps.
                        if (!AppLaunch.isLauncherComponentEnabled(pm,match.activityInfo)) continue;
                        boolean disabled = AppLaunch.isDisabled(pm,match.activityInfo.applicationInfo);
                        unique.put(name.flattenToString(),new Entry(name,label,disabled));
                    } catch (IllegalArgumentException | SecurityException ignored) {
                        // Package or activity changed during this snapshot; next query will refresh it.
                    }
                }
                Collator collator = Collator.getInstance();
                apps.addAll(unique.values());
                apps.sort((a,b) -> {
                    int cmp = collator.compare(a.label,b.label);
                    return cmp == 0 ? a.key.compareTo(b.key) : cmp;
                });
                Map<String,Boolean> supportedPages=new HashMap<>();
                for (SystemPages.Page page : SystemPages.ALL) {
                    if (Thread.currentThread().isInterrupted()) return;
                    try {
                        if (!SystemPages.available(this,page)) continue;
                        String action=page.actions[0];
                        Boolean usable=supportedPages.get(action);
                        if(usable==null) {
                            usable=SystemPages.resolve(this,page)!=null;
                            supportedPages.put(action,usable);
                        }
                        if(usable) apps.add(new Entry(page));
                    } catch (RuntimeException unavailable) {
                        Log.i("EdgeSwitch","Skipping unavailable Settings route "+page.id);
                    }
                }
                java.util.Set<String> seen = new java.util.HashSet<>();
                List<Entry> details = new ArrayList<>();
                List<SettingsSearch.AppPage> supportedAppPages = new ArrayList<>();
                for (SettingsSearch.AppPage appPage:SettingsSearch.AppPage.values()) {
                    try { if (SystemPages.appSettings(this,getPackageName(),appPage)!=null) supportedAppPages.add(appPage); }
                    catch (RuntimeException ignored) { /* Route not exposed by the device. */ }
                }
                for (Entry app : apps) if (app.name != null && seen.add(app.name.getPackageName()))
                    for (SettingsSearch.AppPage appPage:supportedAppPages)
                        details.add(new Entry(app.label,app.name.getPackageName(),appPage));
                apps.addAll(details);
                apps.sort((a,b) -> {
                    int cmp = collator.compare(a.label,b.label);
                    return cmp == 0 ? a.key.compareTo(b.key) : cmp;
                });
            } catch (RuntimeException ex) {
                Log.w("EdgeSwitch","Could not list launchable apps",ex);
            }
            getMainExecutorCompat(() -> {
                if (destroyed || ticket != generation || panel == null) return;
                query = null;
                catalog = apps;
                renderList();
            });
        });
    }

    private void renderList() {
        if (panel == null) return;
        TextView[] tabs = {pinnedTab,recentTab,allTab,disabledTab,settingsTab};
        for (int i = 0; i < tabs.length; i++) {
            boolean active = searchKey.isEmpty() && i == selected;
            TextView tab = tabs[i];
            if (tab.getTag() != null && tab.isSelected() == active) continue;
            tab.setTag(Boolean.TRUE);
            tab.setSelected(active);
            tab.setTextColor(active ? colors.onAccent : colors.text);
            Ui.ripple(tab,active ? Ui.shape(windowContext,colors.accent,23)
                    : Ui.segmented(windowContext,colors.surface,23,8,i==0,i==tabs.length-1),
                    active ? colors.onAccent : colors.text);
            tab.setPadding(dp(2),dp(5),dp(2),dp(5));
        }
        List<String> pins = AppOrder.decode(prefs.getString("pins",""));
        List<Entry> visible = new ArrayList<>();
        if (catalog != null) {
            if (!searchKey.isEmpty()) {
                // One local pass over the existing catalog; no rescan, timers, or extra sources.
                List<List<Entry>> ranked = new ArrayList<>();
                for (int i=0;i<=6;i++) ranked.add(new ArrayList<>());
                java.util.EnumMap<SettingsSearch.AppPage,String> appQueries=new java.util.EnumMap<>(SettingsSearch.AppPage.class);
                for(SettingsSearch.AppPage appPage:SettingsSearch.AppPage.values())
                    appQueries.put(appPage,SettingsSearch.appTarget(searchKey,appPage));
                for (Entry app : catalog) {
                    int rank = app.match(searchKey,app.appPage==null?"":appQueries.get(app.appPage));
                    if (rank != SearchRank.NO_MATCH) ranked.get(rank).add(app);
                }
                for (List<Entry> matches : ranked) visible.addAll(matches);
            } else if (selected == 2) {
                for (Entry app : catalog) if (app.name != null) visible.add(app);
            } else if (selected == 3) {
                for (Entry app : catalog) if (app.disabled) visible.add(app);
            } else if (selected == 4) {
                for (Entry app : catalog) if (app.page != null) visible.add(app);
            } else {
                List<String> order = selected == 0 ? pins : AppOrder.decode(prefs.getString("recent",""));
                Map<String,Entry> byKey = new HashMap<>();
                for (Entry a : catalog) byKey.put(a.key,a);
                for (String key : order) {
                    Entry app = byKey.get(key);
                    if (app != null) visible.add(app);
                }
            }
        }
        empty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(catalog == null ? "Loading apps…" : !searchKey.isEmpty() ? "No matching apps or settings." : selected == 0 ? "Open All apps and hold an app to pin it."
                : selected == 1 ? "Apps and settings you open here appear in Recent." : selected == 3 ? "No disabled apps with a launcher screen." : selected == 4 ? "No supported Android Settings shortcuts found." : "No launchable apps found.");
        list.setAdapter(new Rows(visible,pins));
    }

    private void dismissItemMenu(){
        if(itemMenu!=null){itemMenu.removeAllViews();itemMenu.setVisibility(View.GONE);}
    }

    private void showItemMenu(Entry app){
        if(app==null||itemMenu==null)return;
        hideKeyboard();
        if(panel!=null)panel.requestFocus();
        dismissItemMenu();
        itemMenu.setVisibility(View.VISIBLE);
        TextView title=Ui.label(windowContext,app.label,15,colors.text);
        Ui.emphasize(title);
        Ui.place(windowContext,itemMenu,title,3);
        if(app.name!=null){
            boolean floating=FloatActivity.supported(this);
            menuButton("Open in floating window",()->open(app,FloatActivity.FLOATING),floating);
            menuButton("Open as miniature",()->open(app,FloatActivity.MINIATURE),floating);
            if(!floating) Ui.place(windowContext,itemMenu,
                    Ui.label(windowContext,"Floating requires Android 15 or newer and device support for freeform windows.",12,colors.sub),4);
        }
        boolean pinned=AppOrder.decode(prefs.getString("pins","")).contains(app.key);
        menuButton(pinned?"Unpin":"Pin",()->togglePin(app),true);
        menuButton("Cancel",this::dismissItemMenu,true);
    }

    private void menuButton(String title,Runnable action,boolean enabled){
        TextView button=Ui.action(windowContext,title,false,colors);
        button.setEnabled(enabled);
        if(!enabled)button.setAlpha(.45f);
        button.setOnClickListener(v->action.run());
        button.setEnabled(enabled);
        Ui.place(windowContext,itemMenu,button,3);
    }

    private void togglePin(Entry app){
        List<String> pins=AppOrder.toggle(AppOrder.decode(prefs.getString("pins","")),app.key);
        prefs.edit().putString("pins",AppOrder.encode(pins)).apply();
        dismissItemMenu();
        Toast.makeText(this,pins.contains(app.key)?"Pinned "+app.label:"Unpinned "+app.label,Toast.LENGTH_SHORT).show();
        if(selected==0&&searchKey.isEmpty()) renderList();
        else if(list!=null&&list.getAdapter() instanceof Rows) ((Rows)list.getAdapter()).updatePins(pins);
    }

    private void open(Entry app) { open(app,FloatActivity.NORMAL); }

    private void open(Entry app,int mode) {
        if (app == null || panel == null) return;
        try {
            if (app.name == null) {
                Intent shortcut = app.page != null ? SystemPages.resolve(this,app.page) : SystemPages.appSettings(this,app.infoPackage,app.appPage);
                if (shortcut == null) {
                    Toast.makeText(this,"This Android screen is not available on this device.",Toast.LENGTH_SHORT).show();
                    catalog = null;
                    loadApps();
                    return;
                }
                startActivity(shortcut);
                AppLaunch.remember(this,app.key);
                closePanel();
                return;
            }
            PackageManager pm = getPackageManager();
            android.content.pm.ApplicationInfo current = pm.getApplicationInfo(
                    app.name.getPackageName(),AppLaunch.MATCH_INACTIVE);
            // The overlay remains attached during both explicit user-initiated launches.
            if (AppLaunch.isDisabled(pm,current)) {
                Intent recovery = new Intent(this,EnableActivity.class)
                        .putExtra(EnableActivity.TARGET,app.key).putExtra(FloatActivity.MODE,mode)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(recovery);
            } else {
                Intent intent = AppLaunch.enabledIntent(pm,app.name);
                if (intent == null) throw new android.content.ActivityNotFoundException("No launcher activity");
                if(mode!=FloatActivity.NORMAL || FloatActivity.manages(intent.getComponent()))
                    startActivity(FloatActivity.intent(this,intent.getComponent(),mode));
                else {
                    startActivity(intent);
                    AppLaunch.remember(this,intent.getComponent());
                }
            }
            closePanel();
        } catch (RuntimeException | PackageManager.NameNotFoundException ex) {
            Log.w("EdgeSwitch","Could not open a chosen launcher activity",ex);
            Toast.makeText(this,"Could not open " + app.label,Toast.LENGTH_SHORT).show();
            catalog = null;
            loadApps();
        }
    }

    private void hideKeyboard() {
        if (search == null || search.getWindowToken() == null) return;
        InputMethodManager ime = windowContext.getSystemService(InputMethodManager.class);
        if (ime != null) ime.hideSoftInputFromWindow(search.getWindowToken(),0);
    }

    private void closePanel() {
        hideKeyboard();
        if (query != null) { query.cancel(true); query = null; }
        ++generation;
        Panel old = panel;
        panel = null;
        detach(old);
        if (list != null) list.setAdapter(null);
        list = null;
        search = null;
        searchKey = "";
        itemMenu = null;
        empty = null;
        pinnedTab = recentTab = allTab = disabledTab = settingsTab = null;
    }

    private void detach(View v) {
        if (v == null) return;
        try { wm.removeViewImmediate(v); }
        catch (IllegalArgumentException ignored) { /* Window already removed by Android. */ }
    }

    @Override public void onConfigurationChanged(Configuration change) {
        super.onConfigurationChanged(change);
        catalog = null;
        if (running) replaceHandle();
    }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (panel == null) catalog = null;
    }
    @Override public void onDestroy() {
        destroyed = true;
        running = false;
        closePanel();
        detach(handle);
        handle = null;
        if (watching) ops.stopWatchingMode(opListener);
        if (screenRegistered) unregisterReceiver(screenReceiver);
        if (packageRegistered) unregisterReceiver(packageReceiver);
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        worker.shutdownNow();
        stopForeground(STOP_FOREGROUND_REMOVE);
        announce();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }

    private final class Panel extends LinearLayout {
        Panel(Context context) { super(context); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                // Let WindowManager finish dispatch before removing its input window.
                post(SidebarService.this::closePanel);
                return true;
            }
            return super.onTouchEvent(e);
        }
        @Override public boolean dispatchKeyEvent(KeyEvent e) {
            if (e.getKeyCode() == KeyEvent.KEYCODE_BACK || e.getKeyCode() == KeyEvent.KEYCODE_ESCAPE) {
                if (e.getAction() == KeyEvent.ACTION_UP) post(SidebarService.this::closePanel);
                return true;
            }
            return super.dispatchKeyEvent(e);
        }
    }
    private static final class Entry {
        final ComponentName name;
        final String label,key,searchLabel,searchPackage,infoPackage;
        final SystemPages.Page page;
        final SettingsSearch.AppPage appPage;
        final String[] aliases;
        final String settingsPath;
        final boolean disabled;
        Entry(ComponentName n,String s,boolean d) {
            name=n; label=s; key=n.flattenToString(); disabled=d; page=null; infoPackage=null; aliases=null; appPage=null;
            searchLabel=SearchRank.key(s);
            searchPackage=SearchRank.key(n.getPackageName());settingsPath="";
        }
        Entry(SystemPages.Page p) {
            name=null;page=p;infoPackage=null;appPage=null;label=p.title;key="settings:"+p.id;disabled=false;
            searchLabel=SearchRank.key(label);searchPackage="";
            settingsPath=p.parent==null?"":SearchRank.key(p.parent+" "+label);
            aliases=new String[p.aliases.length];
            for(int i=0;i<aliases.length;i++) aliases[i]=SearchRank.key(p.aliases[i]);
        }
        Entry(String appLabel,String pkg,SettingsSearch.AppPage destination) {
            name=null;page=null;infoPackage=pkg;appPage=destination;label=appLabel+" · "+destination.title;
            key=destination==SettingsSearch.AppPage.INFO?"info:"+pkg:"app-settings:"+destination.name()+":"+pkg;
            disabled=false;
            searchLabel=SearchRank.key(appLabel);searchPackage=SearchRank.key(pkg);aliases=null;settingsPath="";
        }
        int match(String query,String infoQuery) {
            if(page!=null) return SettingsSearch.withParent(query,searchLabel,aliases,settingsPath);
            if(infoPackage!=null) return infoQuery.isEmpty()?SearchRank.NO_MATCH:SearchRank.score(infoQuery,searchLabel,searchPackage);
            return SearchRank.score(query,searchLabel,searchPackage);
        }
    }
    private final class Rows extends BaseAdapter {
        private final List<Entry> entries;
        private List<String> pins;
        Rows(List<Entry> e,List<String> p) { entries=e; pins=p; }
        void updatePins(List<String> p) { pins=p; notifyDataSetChanged(); }
        @Override public int getCount() { return entries.size(); }
        @Override public Entry getItem(int index) { return entries.get(index); }
        @Override public long getItemId(int index) { return index; }
        @Override public View getView(int index,View recycled,ViewGroup parent) {
            Row row = recycled instanceof Row ? (Row)recycled : new Row();
            Entry e = getItem(index);
            row.label.setText(e.label);
            String kind = e.disabled ? "Disabled app" : e.page != null && e.page.parent != null
                    ? "Opens "+e.page.parent : e.page != null || e.infoPackage != null ? "Android Settings" : "";
            boolean pin = pins.contains(e.key);
            row.detail.setText(pin ? kind.isEmpty() ? "Pinned" : kind + " · Pinned" : kind);
            row.detail.setVisibility(!pin && kind.isEmpty() ? View.GONE : View.VISIBLE);
            row.mark.setText(pin ? "●" : "");
            boolean first = index == 0, last = index == getCount()-1;
            int position = (first ? 1 : 0) | (last ? 2 : 0);
            if (!Integer.valueOf(position).equals(row.getTag())) {
                row.setTag(position);
                row.setBackground(Ui.segmented(windowContext,colors.bg,22,8,first,last));
            }
            Drawable d;
            try {
                if (e.name != null) d = getPackageManager().getActivityIcon(e.name);
                else if (e.infoPackage != null) d = getPackageManager().getApplicationIcon(e.infoPackage);
                else {
                    d = windowContext.getDrawable(R.drawable.ic_tune).mutate();
                    d.setTint(colors.onContainer);
                }
            }
            catch (PackageManager.NameNotFoundException | RuntimeException ex) {
                d = getPackageManager().getDefaultActivityIcon();
            }
            row.icon.setImageDrawable(d);
            boolean setting = e.page != null;
            row.icon.setBackground(setting ? Ui.shape(windowContext,colors.container,13) : null);
            int inset = setting ? dp(8) : 0;
            row.icon.setPadding(inset,inset,inset,inset);
            return row;
        }
    }
    private final class Row extends LinearLayout {
        final TextView label,detail,mark;
        final ImageView icon;
        Row() {
            super(windowContext);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(12),dp(6),dp(12),dp(6));
            setMinimumHeight(dp(56));
            icon = new ImageView(windowContext);
            addView(icon,new LayoutParams(dp(34),dp(34)));
            LinearLayout copy = new LinearLayout(windowContext);
            copy.setOrientation(LinearLayout.VERTICAL);
            label = Ui.label(windowContext,"",15,colors.text);
            Ui.emphasize(label);
            label.setMaxLines(2);
            label.setEllipsize(TextUtils.TruncateAt.END);
            LayoutParams text = new LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
            text.leftMargin = dp(10);
            copy.addView(label);
            detail = Ui.label(windowContext,"",12,colors.sub);
            copy.addView(detail);
            addView(copy,text);
            mark = Ui.label(windowContext,"",11,colors.accent);
            addView(mark,new LayoutParams(dp(14),ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }
}

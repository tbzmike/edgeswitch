package za.co.edgeswitch.sidebar;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.InputFilter;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** The same archive surface is hosted in the sidebar overlay and optional full-screen task. */
final class NotificationArchiveView extends LinearLayout {
    interface Host {
        void switchMode(Bundle state);
        void closeArchive();
        void launchExternal(Intent intent);
        void launchExternal(android.content.IntentSender sender) throws android.content.IntentSender.SendIntentException;
    }

    private final Host host;
    private final boolean floating;
    private final LinearLayout content,selectionTools;
    private InlineSelection selection;
    private View inline;

    private final Handler main=new Handler();
    private final LruCache<String,Brand> brands=new LruCache<>(80);
    private Ui.Palette palette;
    private TextView status,liveStatus,importButton,autoImport,options,previous,next,pageText,empty;
    private EditText search;
    private ListView list;
    private CardAdapter adapter;
    private int page;
    private volatile int request;
    private boolean working,browsing,disposed;
    private int restoreFirst,restoreTop;
    private Runnable pending;
    private final Runnable liveRefresh=()->{if(!disposed&&isAttachedToWindow()){
        showStatus();
        if(page==0&&inline==null&&selection==null&&!working)browse();
    }};
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener liveChanged=(prefs,key)->{
        if(NotificationArchiveStore.LIVE_LAST.equals(key)||NotificationArchiveStore.LIVE.equals(key)){
            main.removeCallbacks(liveRefresh);main.postDelayed(liveRefresh,300);
        }
    };
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener lockChanged=(prefs,key)->{
        if(disposed)return;
        if(selection!=null)selection.finish();
        if(inline!=null)closeInline();
        if(adapter!=null)adapter.notifyDataSetChanged();
        page=0;browse();
    };
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        NotificationArchiveStore.prefs(getContext()).registerOnSharedPreferenceChangeListener(liveChanged);
        AppLockController.observe(getContext(),lockChanged);
    }
    @Override protected void onDetachedFromWindow(){
        NotificationArchiveStore.prefs(getContext()).unregisterOnSharedPreferenceChangeListener(liveChanged);
        AppLockController.forget(getContext(),lockChanged);
        main.removeCallbacks(liveRefresh);
        super.onDetachedFromWindow();
    }
    private final DateFormat day=DateFormat.getDateInstance(DateFormat.FULL);
    private final DateFormat time=DateFormat.getTimeInstance(DateFormat.SHORT);
    private List<Card> cards=new ArrayList<>();
    private String[] highlightTerms=new String[0];

    NotificationArchiveView(Context context,boolean floating, Bundle state,Host host) {
        super(context);
        this.host=host;
        this.floating=floating;
        setOrientation(VERTICAL);
        palette=new Ui.Palette(context);
        setBackgroundColor(palette.bg);
        setFocusableInTouchMode(true);
        int pad=Ui.dp(context,floating?4:12);
        setPadding(pad,0,pad,0);
        if(!floating){
            if(Build.VERSION.SDK_INT>=30)setOnApplyWindowInsetsListener((v,i)->{
                android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                int keyboard=i.getInsets(WindowInsets.Type.ime()).bottom;
                setPadding(pad+bars.left,bars.top,pad+bars.right,Math.max(bars.bottom,keyboard));
                return i;
            });
            else setFitsSystemWindows(true);
        }
        selectionTools=horizontal();
        selectionTools.setVisibility(GONE);
        addView(selectionTools);
        content=vertical();
        addView(content,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout header=horizontal();
        LinearLayout controls=horizontal();
        content.addView(header);
        content.addView(controls);
        TextView heading=label("Notification archive",22,palette.text);
        heading.setTypeface(null,Typeface.BOLD);
        heading.setTextSize(floating?18:22);
        if(floating){
            TextView back=action("‹",()->{if(!consumeBack())host.closeArchive();});
            back.setContentDescription("Back to EdgeSwitch panel");
            back.setMinWidth(Ui.dp(context,48));
            header.addView(back);
        }
        header.addView(heading,weight());
        TextView mode=action(floating?"Full screen":"Float",()->host.switchMode(saveState()));
        mode.setContentDescription(floating?"Open notification archive fullscreen":"Return to floating notification archive");
        header.addView(mode);
        importButton=action("Import",this::askImport);
        importButton.setContentDescription("Import saved Android notifications");
        controls.addView(importButton,weight());
        autoImport=action("Auto-import: Off",this::toggleAutomaticImport);
        controls.addView(autoImport,weight());
        options=action("⋮",this::openOptions);
        options.setContentDescription("Archive options");
        controls.addView(options);
        search=new EditText(context);
        search.setSingleLine(true);
        search.setSaveEnabled(false);
        search.setTextSize(16);
        search.setHint("Search notification text");
        search.setTextColor(palette.text);
        search.setHintTextColor(palette.sub);
        search.setBackground(Ui.shape(getContext(),palette.panel,18));
        search.setPadding(Ui.dp(getContext(),14),0,Ui.dp(getContext(),14),0);
        search.setMinimumHeight(Ui.dp(getContext(),46));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                |EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_FULLSCREEN);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(NotificationArchivePresentation.QUERY_LIMIT)});
        content.addView(search,new LinearLayout.LayoutParams(-1,-2));
        if(state!=null) {
            search.setText(state.getString("q",""));
            page=Math.max(0,state.getInt("page",0));
            restoreFirst=Math.max(0,state.getInt("first",0));
            restoreTop=state.getInt("top",0);
        }
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){fromSearch(false);}
            @Override public void afterTextChanged(Editable text){}
        });
        search.setOnEditorActionListener((v,id,event)->{
            if(id!=EditorInfo.IME_ACTION_SEARCH)return false;
            InputMethodManager ime=getContext().getSystemService(InputMethodManager.class);
            if(ime!=null)ime.hideSoftInputFromWindow(search.getWindowToken(),0);
            fromSearch(true);
            return true;
        });
        status=label("",13,palette.sub);
        status.setPadding(Ui.dp(getContext(),4),Ui.dp(getContext(),4),0,Ui.dp(getContext(),4));
        content.addView(status);
        liveStatus=action("Live capture: Off",this::openLive);
        liveStatus.setContentDescription("Live notification capture");
        content.addView(liveStatus,new LinearLayout.LayoutParams(-1,-2));
        empty=label("",16,palette.sub);
        empty.setGravity(Gravity.CENTER);
        content.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
        list=new ListView(context);
        list.setDivider(null);
        list.setItemsCanFocus(true);
        list.setClipToPadding(false);
        list.setPadding(0,Ui.dp(getContext(),2),0,Ui.dp(getContext(),4));
        adapter=new CardAdapter();
        list.setAdapter(adapter);
        content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout pages=horizontal();
        previous=action("Newer",()->turnPage(-1));
        next=action("Older",()->turnPage(1));
        pageText=label("",13,palette.sub);pageText.setGravity(Gravity.CENTER);
        pages.addView(previous);
        pages.addView(pageText,weight());
        pages.addView(next);
        content.addView(pages);
        if(floating&&Build.VERSION.SDK_INT>=30)setOnApplyWindowInsetsListener((v,i)->{
            boolean keyboard=i.isVisible(WindowInsets.Type.ime());
            controls.setVisibility(keyboard?GONE:VISIBLE);
            status.setVisibility(keyboard?GONE:VISIBLE);
            liveStatus.setVisibility(keyboard?GONE:VISIBLE);
            pages.setVisibility(keyboard?GONE:VISIBLE);
            return i;
        });
        requestFocus();
        highlightTerms=NotificationArchivePresentation.terms(search.getText().toString());
        browse();
    }

    Bundle saveState(){
        Bundle state=new Bundle();
        state.putInt("page",page);
        state.putString("q",search.getText().toString());
        state.putInt("first",list.getFirstVisiblePosition());
        View first=list.getChildAt(0);
        state.putInt("top",first==null?0:first.getTop());
        return state;
    }

    /** Close surface-local UI before handing Back to the containing panel/activity. */
    boolean consumeBack(){
        if (selection!=null) {
            selection.finish();
            return true;
        }
        if(Build.VERSION.SDK_INT>=30){
            WindowInsets insets=getRootWindowInsets();
            WindowInsetsController controller=getWindowInsetsController();
            if(insets!=null&&controller!=null&&insets.isVisible(WindowInsets.Type.ime())){
                controller.hide(WindowInsets.Type.ime());
                return true;
            }
        }
        if(inline!=null){
            closeInline();
            return true;
        }
        return false;
    }

    void dispose(){
        if(disposed)return;
        disposed=true;
        if(selection!=null)selection.finish();
        request++;
        if(pending!=null)main.removeCallbacks(pending);
        pending=null;
    }

    private void fromSearch(boolean immediate){
        highlightTerms=NotificationArchivePresentation.terms(search.getText().toString());
        if(adapter!=null)adapter.notifyDataSetChanged();
        page=0;
        request++;
        if(pending!=null)main.removeCallbacks(pending);
        pending=null;
        if(immediate)browse();
        else{
            pending=()->{pending=null;browse();};
            main.postDelayed(pending,170);
        }
    }

    private void turnPage(int delta){
        if(browsing||working||pending!=null)return;
        if(delta<0&&page==0)return;
        page+=delta;
        browse();
    }

    private void browse(){
        final int generation=++request, at=page;
        final String query=search.getText().toString();
        browsing=true;
        previous.setEnabled(false);
        next.setEnabled(false);
        showStatus();
        NotificationArchiveStore.WORK.execute(()->{
            if(generation!=currentRequest())return;
            List<Card> result=new ArrayList<>();
            String error=null;
            boolean hasMore=false;
            try{
                List<NotificationArchiveWire.Row> data=NotificationArchiveStore.page(getContext().getApplicationContext(),at,query);
                hasMore=data.size()>NotificationArchiveStore.PAGE;
                for(int i=0;i<Math.min(data.size(),NotificationArchiveStore.PAGE);i++){
                    if(generation!=currentRequest())return;
                    NotificationArchiveWire.Row row=data.get(i);
                    result.add(new Card(row,brand(row.pkg)));
                }
            } catch(RuntimeException e){error=NotificationArchiveStore.storageCode(e);}
            final String failure=error;
            final boolean more=hasMore;
            main.post(()->{
                if(disposed||generation!=request)return;
                browsing=false;cards=result;adapter.notifyDataSetChanged();
                if(restoreFirst>0||restoreTop!=0){
                    list.setSelectionFromTop(Math.min(restoreFirst,Math.max(0,result.size()-1)),restoreTop);
                    restoreFirst=restoreTop=0;
                }else list.setSelection(0);
                previous.setEnabled(at>0);
                next.setEnabled(more);
                pageText.setText(at==0&&!more?"":"Page "+(at+1));
                empty.setVisibility(result.isEmpty()?View.VISIBLE:View.GONE);
                list.setVisibility(result.isEmpty()?View.GONE:View.VISIBLE);
                if(failure!=null)empty.setText("Couldn’t open the archive ["+failure+"].");
                else if(query.trim().isEmpty())empty.setText("No saved notifications yet.");
                else empty.setText("No notifications match your search.");
                showStatus();
            });
        });
    }

    private int currentRequest(){return request;}

    private void askImport() {
        if(working)return;
        if(!NotificationArchiveImport.supported()){openLive();return;}
        if(NotificationArchiveStore.last(getContext())==0)
            confirm("Import from Android history?",
                    "EdgeSwitch will ask Magisk for read-only access to Android’s saved notifications. "
                    +"Imported text stays in EdgeSwitch unless you copy, share, or manually back it up.",
                    "Import",()->archiveWork(false));
        else archiveWork(false);
    }

    private void openLive(){
        try{host.launchExternal(new Intent(getContext(),LiveArchiveSettingsActivity.class));}
        catch(RuntimeException unavailable){toast("Open Live notification capture in EdgeSwitch Settings.");}
    }

    private void toggleAutomaticImport(){
        if(working)return;
        Context context=getContext();
        if(NotificationArchiveStore.automaticEnabled(context)){
            if(!NotificationArchiveStore.setAutomaticEnabled(context,false))
                toast("Couldn’t turn off automatic imports.");
            showStatus();
            return;
        }
        if(!NotificationArchiveImport.supported()||NotificationArchiveStore.last(context)==0){
            toast("Timed history needs a successful import. For new notifications, use Live capture.");
            return;
        }
        confirm("Turn on auto-import?",
                "This resumes your selected timer or power schedule using read-only root access. "
                +"If neither was selected, it uses the saved timer interval. Your archive is kept either way.",
                "Turn on",()->{
                    if(!NotificationArchiveStore.setAutomaticEnabled(context,true))
                        toast("Couldn’t turn on automatic imports.");
                    showStatus();
                });
    }

    void revealSetting(String target){
        if(target==null)return;
        if("Auto-import".equals(target)){SettingsFinder.reveal(this,target);return;}
        if("Timed imports".equals(target)||"Import interval".equals(target)||"Import on power connection".equals(target)){
            post(()->{if(isAttachedToWindow()){openOptions();SettingsFinder.reveal(this,target);}});
        }
    }

    private void openOptions(){
        boolean on=NotificationArchiveStore.prefs(getContext()).getBoolean(NotificationArchiveStore.AUTO,false);
        boolean power=NotificationArchiveStore.prefs(getContext()).getBoolean(NotificationArchiveStore.POWER,false);
        boolean ready=NotificationArchiveImport.supported()&&NotificationArchiveStore.last(getContext())>0;
        boolean paused=NotificationArchiveStore.prefs(getContext()).getBoolean(NotificationArchiveStore.PAUSED,false);
        LinearLayout choices=vertical();
        if(paused) choices.addView(label("Auto-import is off. These choices are saved for when you turn it back on.",14,palette.sub));
        TextView automatic=action(on?"Turn off timed imports":"Turn on timed imports",()->{
            if(on){NotificationArchiveStore.setAutomatic(getContext(),false);closeInline();showStatus();}
            else confirm("Enable automatic imports?",
                    "EdgeSwitch checks about every "+NotificationArchiveInterval.label(NotificationArchiveStore.intervalHours(getContext()))
                    +" with read-only root access. Android may delay checks. Entries that expire before import can be missed.",
                    "Enable",()->{
                        if(!NotificationArchiveStore.setAutomatic(getContext(),true))toast("Import a test notification first.");
                        showStatus();
                    });
        });
        automatic.setEnabled(!working&&(on||ready));
        if(ready)choices.addView(automatic);
        TextView interval=action("Import interval: "+NotificationArchiveInterval.label(
                NotificationArchiveStore.intervalHours(getContext())),this::chooseInterval);
        interval.setEnabled(!working);
        if(ready)choices.addView(interval);
        TextView onPower=action(power?"Turn off import on power connection":"Import on power connection",()->{
            if(power){NotificationArchiveStore.setPower(getContext(),false);closeInline();showStatus();}
            else confirm("Import when power connects?",
                    "With the EdgeSwitch sidebar running, connect any power source to trigger one read-only import. "
                    +"It won’t start a service or poll the battery. Timed imports are separate.",
                    "Enable",()->{
                        if(!NotificationArchiveStore.setPower(getContext(),true))toast("Import a test notification first.");
                        showStatus();
                    });
        });
        onPower.setEnabled(!working&&(power||ready));
        if(ready)choices.addView(onPower);
        TextView clear=action("Clear local archive",()->confirm("Clear EdgeSwitch archive?",
                "This turns off auto-imports and Live capture. It doesn’t clear Android’s own history.",
                "Clear",()->archiveWork(true)));
        clear.setEnabled(!working);
        choices.addView(clear);
        showInline("Archive options",choices,null);
    }

    private void chooseInterval(){
        LinearLayout choices=vertical();
        int selected=NotificationArchiveStore.intervalHours(getContext());
        for(int hours=NotificationArchiveInterval.FIRST;hours<=NotificationArchiveInterval.LAST;hours++){
            final int interval=hours;
            TextView choice=action((selected==hours?"✓  ":"")+"Every "+NotificationArchiveInterval.label(hours),()->{
                boolean saved=NotificationArchiveStore.setIntervalHours(getContext(),interval);
                closeInline();showStatus();
                toast(saved?"Interval set to "+NotificationArchiveInterval.label(interval)
                        :"Couldn’t change the interval. The previous setting was kept.");
            });
            choices.addView(choice);
        }
        showInline("Automatic import interval",choices,null);
    }

    private void confirm(String title,String message,String label,Runnable confirmed){
        LinearLayout body=vertical();
        TextView explanation=label(message,15,palette.text);
        int pad=Ui.dp(getContext(),10);
        explanation.setPadding(pad,pad,pad,pad);
        body.addView(explanation);
        showInline(title,body,action(label,()->{closeInline();confirmed.run();}));
    }

    private void showInline(String title,View body,View footer){
        closeInline();
        InputMethodManager ime=getContext().getSystemService(InputMethodManager.class);
        if(ime!=null&&search.getWindowToken()!=null)ime.hideSoftInputFromWindow(search.getWindowToken(),0);
        content.setVisibility(GONE);
        LinearLayout panel=vertical();
        panel.setFocusableInTouchMode(true);
        LinearLayout header=horizontal();
        TextView back=action("Back",this::closeInline);
        header.addView(back);
        TextView heading=label(title,18,palette.text);
        heading.setTypeface(null,Typeface.BOLD);
        header.addView(heading,weight());
        panel.addView(header);
        ScrollView scroll=new ScrollView(getContext());
        scroll.addView(body);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(footer!=null)panel.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        inline=panel;
        addView(panel,new LinearLayout.LayoutParams(-1,0,1));
        panel.requestFocus();
    }

    private void closeInline(){
        if(inline==null)return;
        if(selection!=null)selection.finish();
        removeView(inline);
        inline=null;
        content.setVisibility(VISIBLE);
        requestFocus();
    }

    private void archiveWork(boolean clear){
        if(working)return;
        working=true;showStatus();
        NotificationArchiveStore.WORK.execute(()->{
            try{
                if(clear)NotificationArchiveStore.clear(getContext().getApplicationContext());
                else NotificationArchiveStore.readAndSave(getContext().getApplicationContext(),false);
            } catch(RuntimeException e){
                NotificationArchiveStore.prefs(getContext().getApplicationContext()).edit()
                        .putString(NotificationArchiveStore.STATUS,"Archive error ["+NotificationArchiveStore.storageCode(e)+"].").apply();
            }
            main.post(()->{
                if(disposed)return;
                working=false;page=0;browse();
            });
        });
    }

    private void showStatus(){
        boolean capable=WindowControls.archiveImport(getContext());
        long stamp=NotificationArchiveStore.last(getContext());
        boolean on=NotificationArchiveStore.timedEnabled(getContext());
        String message=NotificationArchiveStore.prefs(getContext()).getString(NotificationArchiveStore.STATUS,"No imports yet");
        if(!capable)message="Saved Android history isn’t available here. Use Live capture for new notifications.";
        else if(stamp>0&&NotificationArchivePolicy.mayHaveGap(stamp,System.currentTimeMillis()))
            message+=" • Some entries may have expired before import";
        boolean power=NotificationArchiveStore.powerEnabled(getContext());
        autoImport.setText(on||power?"Auto-import: On":"Auto-import: Off");
        boolean showTimers=capable&&NotificationArchiveStore.last(getContext())>0;
        autoImport.setVisibility(showTimers?VISIBLE:GONE);
        autoImport.setEnabled(showTimers&&!working);
        status.setText(working?"Working…":message+(on?" • Auto: every "+NotificationArchiveInterval.label(
                NotificationArchiveStore.intervalHours(getContext())):(power?"":" • Auto off"))+(power?" • Power on":""));
        importButton.setVisibility(capable?VISIBLE:GONE);
        importButton.setEnabled(capable&&!working);
        importButton.setText("Import");
        boolean live=NotificationArchiveStore.liveEnabled(getContext());
        long last=NotificationArchiveStore.lastLive(getContext());
        liveStatus.setText("Live capture: "+(!live?"Off":LiveNotificationArchive.granted(getContext())?"On":"Needs access")
                +(last>0?" • "+DateFormat.getDateTimeInstance().format(new Date(last)):""));
    }

    private Brand brand(String pkg){
        Brand cached=brands.get(pkg);
        if(cached!=null)return cached;
        String name=pkg;
        Bitmap bitmap=null;
        int[] pixels=null;
        try{
            ApplicationInfo app=getContext().getPackageManager().getApplicationInfo(pkg,0);
            CharSequence label=getContext().getPackageManager().getApplicationLabel(app);
            if(label!=null&&label.length()>0)name=label.toString();
            Drawable icon=getContext().getPackageManager().getApplicationIcon(app);
            if(icon!=null){
                int size=Math.max(24,Ui.dp(getContext(),38));
                bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
                icon.setBounds(0,0,size,size);
                icon.draw(new Canvas(bitmap));
                pixels=new int[size*size];
                bitmap.getPixels(pixels,0,size,0,0,size,size);
            }
        }catch(android.content.pm.PackageManager.NameNotFoundException | RuntimeException ignored){}
        Brand found=new Brand(name,bitmap,NotificationArchivePresentation.appAccent(pixels,pkg));
        brands.put(pkg,found);
        return found;
    }

    private boolean hidden(Card card){return AppLockController.suppressNotification(getContext(),card.row.pkg);}
    private void copy(Card card){
        if(hidden(card))return;
        ArchiveSelectableText.copySensitive(getContext(),NotificationArchivePresentation.copyText(card.row.title,card.row.body));
    }

    private void share(Card card){
        if(hidden(card))return;
        String text=NotificationArchivePresentation.copyText(card.row.title,card.row.body);
        if(text.isEmpty())return;
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text);
        try{host.launchExternal(Intent.createChooser(send,"Share notification"));}
        catch(ActivityNotFoundException | SecurityException e){toast("No app can share this text.");}
    }

    private void openApp(Card card){
        try{
            Intent launch=getContext().getPackageManager().getLaunchIntentForPackage(card.row.pkg);
            if(launch!=null&&launch.getComponent()!=null&&card.row.pkg.equals(launch.getComponent().getPackageName())){
                android.content.ComponentName exact=launch.getComponent();
                if(AppLockController.intercept(getContext(),exact.getPackageName(),exact.getClassName(),
                        ()->openApp(card)))return;
                host.launchExternal(launch);return;
            }
            if(Build.VERSION.SDK_INT>=33 && launch==null){
                if(AppLockController.intercept(getContext(),card.row.pkg,null,()->openApp(card)))return;
                host.launchExternal(getContext().getPackageManager().getLaunchIntentSenderForPackage(card.row.pkg));
                return;
            }
        } catch(ActivityNotFoundException | android.content.IntentSender.SendIntentException
                | SecurityException ignored){}
        toast("This app isn’t installed, enabled or launchable here.");
    }

    private void detail(Card card){
        LinearLayout inside=vertical();
        int pad=Ui.dp(getContext(),12);
        inside.setPadding(pad,pad,pad,pad);
        inside.addView(label(card.brand.name+" • "+card.row.pkg,14,palette.sub));
        inside.addView(label(day.format(new Date(card.row.time))+" • "+time.format(new Date(card.row.time)),13,palette.sub));
        boolean redacted=hidden(card);
        String text=redacted?"":NotificationArchivePresentation.copyText(card.row.title,card.row.body);
        TextView raw=selectable(16);
        raw.setTextIsSelectable(!redacted);
        raw.setText(redacted?"Notification content hidden by App Lock.":text.isEmpty()?"No notification text":highlight(text));
        raw.setPadding(0,Ui.dp(getContext(),12),0,0);
        inside.addView(raw);
        LinearLayout actions=horizontal();
        actions.addView(action("Open app",()->openApp(card)),weight());
        TextView copy=action("Copy",()->copy(card));
        copy.setEnabled(!text.isEmpty());
        actions.addView(copy,weight());
        TextView share=action("Share",()->share(card));
        share.setEnabled(!text.isEmpty());
        actions.addView(share,weight());
        showInline("Saved notification",inside,actions);
    }

    @Override public ActionMode startActionModeForChild(View original, ActionMode.Callback callback, int type){
        if(!floating||type!=ActionMode.TYPE_FLOATING||!(original instanceof TextView))
            return super.startActionModeForChild(original,callback,type);
        if(selection!=null)selection.finish();
        InlineSelection mode=new InlineSelection(original,callback);
        if(!callback.onCreateActionMode(mode,mode.getMenu()))return null;
        selection=mode;
        mode.invalidate();
        return mode;
    }

    /** A raw WindowManager overlay has no decor ActionMode. Keep its text toolbar local. */
    private final class InlineSelection extends ActionMode {
        private final ActionMode.Callback callback;
        private final Menu menu;
        private boolean finished;
        private CharSequence title,subtitle;
        private View custom;

        InlineSelection(View original, ActionMode.Callback callback){
            this.callback=callback;
            menu=new PopupMenu(getContext(),original).getMenu();
            setType(ActionMode.TYPE_FLOATING);
        }
        @Override public void finish(){
            if(finished)return;
            finished=true;
            if(selection==this){
                selection=null;
                selectionTools.removeAllViews();
                selectionTools.setVisibility(GONE);
            }
            callback.onDestroyActionMode(this);
        }
        @Override public void invalidate(){
            if(finished)return;
            callback.onPrepareActionMode(this,menu);
            selectionTools.removeAllViews();
            for(int i=0;i<menu.size();i++){
                android.view.MenuItem item=menu.getItem(i);
                if(!item.isVisible())continue;
                TextView button=action(String.valueOf(item.getTitle()),()->callback.onActionItemClicked(this,item));
                button.setFocusable(false);
                button.setEnabled(item.isEnabled());
                selectionTools.addView(button,weight());
            }
            selectionTools.setVisibility(selectionTools.getChildCount()>0?VISIBLE:GONE);
        }
        @Override public Menu getMenu(){return menu;}
        @Override public MenuInflater getMenuInflater(){return new MenuInflater(getContext());}
        @Override public void setTitle(CharSequence t){title=t;}
        @Override public void setSubtitle(CharSequence t){subtitle=t;}
        @Override public void setTitle(int t){setTitle(getContext().getText(t));}
        @Override public void setSubtitle(int t){setSubtitle(getContext().getText(t));}
        @Override public CharSequence getTitle(){return title;}
        @Override public CharSequence getSubtitle(){return subtitle;}
        @Override public void setCustomView(View view){custom=view;}
        @Override public View getCustomView(){return custom;}
    }

    private final class CardAdapter extends BaseAdapter {
        @Override public int getCount(){return cards.size();}
        @Override public Object getItem(int index){return cards.get(index);}
        @Override public long getItemId(int index){return index;}
        @Override public View getView(int index,View view,ViewGroup parent){
            CardView row=view instanceof CardView?(CardView)view:new CardView();
            String date=day.format(new Date(cards.get(index).row.time));
            boolean first=index==0||!date.equals(day.format(new Date(cards.get(index-1).row.time)));
            row.bind(cards.get(index),first?date:null);
            return row;
        }
    }

    private final class CardView extends LinearLayout {
        final TextView group,name,title,body,copy,share,open;
        final ImageView icon;
        final LinearLayout shell;
        final View bar;
        CardView(){
            super(NotificationArchiveView.this.getContext());
            setOrientation(VERTICAL);
            setPadding(0,0,0,Ui.dp(getContext(),8));
            group=label("",14,palette.sub);
            group.setPadding(Ui.dp(getContext(),4),Ui.dp(getContext(),8),0,Ui.dp(getContext(),6));
            group.setTypeface(null,Typeface.BOLD);
            if(Build.VERSION.SDK_INT>=28)group.setAccessibilityHeading(true);
            addView(group);
            shell=horizontal();
            shell.setClipToOutline(true);
            bar=new View(getContext());
            shell.addView(bar,new LinearLayout.LayoutParams(Ui.dp(getContext(),5),-1));
            LinearLayout box=vertical();
            int pad=Ui.dp(getContext(),10);
            box.setPadding(pad,pad,pad,0);
            shell.addView(box,new LinearLayout.LayoutParams(0,-2,1));
            addView(shell,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout top=horizontal();
            icon=new ImageView(getContext());
            int w=AppIconSize.pixels(getContext(),28);
            top.addView(icon,new LinearLayout.LayoutParams(w,w));
            name=label("",14,palette.sub);
            name.setPadding(Ui.dp(getContext(),8),0,0,0);
            top.addView(name,weight());
            box.addView(top);
            title=selectable(17);title.setTypeface(null,Typeface.BOLD);
            title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
            box.addView(title);
            body=selectable(15);
            body.setMaxLines(4);body.setEllipsize(TextUtils.TruncateAt.END);
            box.addView(body);
            LinearLayout buttons=horizontal();
            open=action("Open app",null);copy=action("Copy",null);share=action("Share",null);
            buttons.addView(open,weight());buttons.addView(copy,weight());buttons.addView(share,weight());
            box.addView(buttons);
        }
        void bind(Card c,String date){
            group.setVisibility(date==null?View.GONE:View.VISIBLE);group.setText(date);
            int fill=PanelTones.tint(palette.panel,c.brand.accent,.12,palette.text,palette.sub);
            shell.setBackground(Ui.shape(getContext(),fill,19));bar.setBackgroundColor(c.brand.accent);
            icon.setImageBitmap(c.brand.icon);
            icon.setVisibility(c.brand.icon==null?View.GONE:View.VISIBLE);
            name.setText(c.brand.name+" • "+time.format(new Date(c.row.time))+"   ›");
            name.setContentDescription("Read full notification from "+c.brand.name);
            boolean redacted=hidden(c);
            title.setVisibility(!redacted&&TextUtils.isEmpty(c.row.title)?View.GONE:View.VISIBLE);
            title.setText(redacted?"Notification content hidden by App Lock.":highlight(c.row.title));
            title.setTextIsSelectable(!redacted);
            body.setVisibility(redacted||TextUtils.isEmpty(c.row.body)?View.GONE:View.VISIBLE);
            body.setText(redacted?"":highlight(c.row.body));
            name.setOnClickListener(v->detail(c));
            open.setContentDescription("Open "+c.brand.name);
            open.setOnClickListener(v->openApp(c));
            boolean hasText=!redacted&&!NotificationArchivePresentation.copyText(c.row.title,c.row.body).isEmpty();
            copy.setEnabled(hasText);share.setEnabled(hasText);
            copy.setOnClickListener(v->copy(c));
            share.setOnClickListener(v->share(c));
        }
    }

    private static final class Brand {
        final String name;
        final Bitmap icon;
        final int accent;
        Brand(String n,Bitmap i,int a){name=n;icon=i;accent=a;}
    }
    private static final class Card {
        final NotificationArchiveWire.Row row;
        final Brand brand;
        Card(NotificationArchiveWire.Row r,Brand b){row=r;brand=b;}
    }

    private TextView selectable(int size){
        ArchiveSelectableText view=new ArchiveSelectableText(getContext());
        view.setTextColor(palette.text);
        view.setTextSize(size);
        return view;
    }

    private CharSequence highlight(String value){
        if(value==null)return "";
        List<int[]> ranges=NotificationArchiveMatch.ranges(value,highlightTerms);
        if(ranges.isEmpty())return value;
        SpannableString text=new SpannableString(value);
        for(int[] range:ranges){
            text.setSpan(new BackgroundColorSpan(palette.container),range[0],range[1],Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new ForegroundColorSpan(palette.onContainer),range[0],range[1],Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return text;
    }

    private LinearLayout horizontal(){
        LinearLayout v=new LinearLayout(getContext());v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    private LinearLayout vertical(){
        LinearLayout v=new LinearLayout(getContext());v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView label(String text,int size,int color){
        TextView view=new TextView(getContext());
        view.setTextColor(color);view.setTextSize(size);view.setText(text);return view;
    }
    private TextView action(String text,Runnable action){
        TextView v=Ui.action(getContext(),text,false,palette);
        v.setGravity(Gravity.CENTER);
        v.setPadding(Ui.dp(getContext(),6),0,Ui.dp(getContext(),6),0);
        v.setMinHeight(floating?PanelButtonSize.pixels(getContext(),48):Ui.dp(getContext(),48));
        v.setTextSize(floating?12+PanelButtonSize.selected(getContext()):13);
        if(action!=null)v.setOnClickListener(view->action.run());
        return v;
    }
    private void toast(String t){Toast.makeText(getContext(),t,Toast.LENGTH_SHORT).show();}
}

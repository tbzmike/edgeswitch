package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.provider.Settings;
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
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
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

public final class NotificationArchiveActivity extends Activity {
    private final Handler main=new Handler();
    private final LruCache<String,Brand> brands=new LruCache<>(80);
    private Ui.Palette palette;
    private TextView status,importButton,options,previous,next,pageText,empty;
    private EditText search;
    private ListView list;
    private CardAdapter adapter;
    private int page;
    private volatile int request;
    private boolean working,browsing,returning;
    private ActionMode selection;
    private OnBackInvokedCallback archiveBack;
    private Runnable pending;
    private final DateFormat day=DateFormat.getDateInstance(DateFormat.FULL);
    private final DateFormat time=DateFormat.getTimeInstance(DateFormat.SHORT);
    private List<Card> cards=new ArrayList<>();
    private String[] highlightTerms=new String[0];

    static Intent panelTaskIntent(Context context) {
        return new Intent(context,NotificationArchiveActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 33) {
            archiveBack=this::returnToPanel;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,archiveBack);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        palette=new Ui.Palette(this);
        LinearLayout container=vertical();
        container.setBackgroundColor(palette.bg);
        container.setFocusableInTouchMode(true);
        int pad=Ui.dp(this,12);
        container.setPadding(pad,0,pad,0);
        if(Build.VERSION.SDK_INT>=30)container.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            int keyboard=i.getInsets(WindowInsets.Type.ime()).bottom;
            container.setPadding(pad+bars.left,bars.top,pad+bars.right,Math.max(bars.bottom,keyboard));
            return i;
        });
        else container.setFitsSystemWindows(true);
        LinearLayout header=horizontal();
        TextView heading=label("Notification archive",22,palette.text);
        heading.setTypeface(null,Typeface.BOLD);
        header.addView(heading,weight());
        importButton=action("Import",this::askImport);
        importButton.setContentDescription("Import saved Android notifications");
        header.addView(importButton);
        options=action("⋮",this::openOptions);
        options.setContentDescription("Archive options");
        header.addView(options);
        container.addView(header);
        search=new EditText(this);
        search.setSingleLine(true);
        search.setSaveEnabled(false);
        search.setTextSize(16);
        search.setHint("Search notification text");
        search.setTextColor(palette.text);
        search.setHintTextColor(palette.sub);
        search.setBackground(Ui.shape(this,palette.panel,18));
        search.setPadding(Ui.dp(this,14),0,Ui.dp(this,14),0);
        search.setMinimumHeight(Ui.dp(this,46));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(NotificationArchivePresentation.QUERY_LIMIT)});
        container.addView(search,new LinearLayout.LayoutParams(-1,-2));
        if(state!=null) {
            search.setText(state.getString("q",""));
            page=Math.max(0,state.getInt("page",0));
        }
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){fromSearch(false);}
            @Override public void afterTextChanged(Editable text){}
        });
        search.setOnEditorActionListener((v,id,event)->{
            if(id!=EditorInfo.IME_ACTION_SEARCH)return false;
            InputMethodManager ime=getSystemService(InputMethodManager.class);
            if(ime!=null)ime.hideSoftInputFromWindow(search.getWindowToken(),0);
            fromSearch(true);
            return true;
        });
        status=label("",13,palette.sub);
        status.setPadding(Ui.dp(this,4),Ui.dp(this,4),0,Ui.dp(this,4));
        container.addView(status);
        empty=label("",16,palette.sub);
        empty.setGravity(Gravity.CENTER);
        container.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
        list=new ListView(this);
        list.setDivider(null);
        list.setItemsCanFocus(true);
        list.setClipToPadding(false);
        list.setPadding(0,Ui.dp(this,2),0,Ui.dp(this,4));
        adapter=new CardAdapter();
        list.setAdapter(adapter);
        container.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout pages=horizontal();
        previous=action("Newer",()->turnPage(-1));
        next=action("Older",()->turnPage(1));
        pageText=label("",13,palette.sub);pageText.setGravity(Gravity.CENTER);
        pages.addView(previous);
        pages.addView(pageText,weight());
        pages.addView(next);
        container.addView(pages);
        setContentView(container);
        container.requestFocus();
        highlightTerms=NotificationArchivePresentation.terms(search.getText().toString());
        browse();
    }

    @Override public void onBackPressed(){
        returnToPanel();
    }

    @Override public void onActionModeStarted(ActionMode mode){
        super.onActionModeStarted(mode);
        selection=mode;
    }

    @Override public void onActionModeFinished(ActionMode mode){
        if (selection==mode) selection=null;
        super.onActionModeFinished(mode);
    }

    private void returnToPanel() {
        if (returning || isFinishing()) return;
        if (selection != null) {
            selection.finish();
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            View decor=getWindow().getDecorView();
            WindowInsets insets=decor.getRootWindowInsets();
            WindowInsetsController controller=decor.getWindowInsetsController();
            if (insets!=null&&controller!=null&&insets.isVisible(WindowInsets.Type.ime())) {
                controller.hide(WindowInsets.Type.ime());
                return;
            }
        }
        if (!Settings.canDrawOverlays(this)) {
            toast("Allow display over other apps to return to the EdgeSwitch panel.");
            finish();
            return;
        }
        returning=true;
        try {
            // Start while the archive is visibly foreground. A stopped sidebar opens a
            // temporary panel, without creating or enabling the persistent edge handle.
            startForegroundService(new Intent(this,SidebarService.class)
                    .setAction(SidebarService.OPEN_FROM_ARCHIVE));
        } catch (RuntimeException blocked) {
            toast("Couldn’t reopen the EdgeSwitch panel.");
        }
        finish();
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putInt("page",page);
        state.putString("q",search.getText().toString());
    }

    @Override protected void onDestroy(){
        if (Build.VERSION.SDK_INT>=33 && archiveBack!=null)
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(archiveBack);
        request++;
        if(pending!=null)main.removeCallbacks(pending);
        super.onDestroy();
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
                List<NotificationArchiveWire.Row> data=NotificationArchiveStore.page(getApplicationContext(),at,query);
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
                if(isFinishing()||isDestroyed()||generation!=request)return;
                browsing=false;cards=result;adapter.notifyDataSetChanged();list.setSelection(0);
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
        if(working||!NotificationArchiveImport.supported())return;
        if(NotificationArchiveStore.last(this)==0) new AlertDialog.Builder(this)
                .setTitle("Import from Android history?")
                .setMessage("EdgeSwitch will ask Magisk for read-only access to Android’s saved notifications. Imported text stays on your phone and is excluded from backups.")
                .setNegativeButton("Cancel",null).setPositiveButton("Import",(d,w)->archiveWork(false)).show();
        else archiveWork(false);
    }

    private void openOptions(){
        PopupMenu menu=new PopupMenu(this,options);
        boolean on=NotificationArchiveStore.prefs(this).getBoolean(NotificationArchiveStore.AUTO,false);
        menu.getMenu().add(0,1,0,on?"Turn off automatic imports":"Turn on automatic imports")
                .setEnabled(!working&&(on||(NotificationArchiveImport.supported()&&NotificationArchiveStore.last(this)>0)));
        menu.getMenu().add(0,3,1,"Import interval: "+NotificationArchiveInterval.label(
                NotificationArchiveStore.intervalHours(this))).setEnabled(!working);
        boolean power=NotificationArchiveStore.prefs(this).getBoolean(NotificationArchiveStore.POWER,false);
        menu.getMenu().add(0,4,2,power?"Turn off import on power connection":"Import on power connection")
                .setEnabled(!working&&(power||(NotificationArchiveImport.supported()&&NotificationArchiveStore.last(this)>0)));
        menu.getMenu().add(0,2,3,"Clear local archive").setEnabled(!working);
        menu.setOnMenuItemClickListener(item->{
            if(item.getItemId()==1){
                if(on){NotificationArchiveStore.setAutomatic(this,false);showStatus();}
                else new AlertDialog.Builder(this).setTitle("Enable automatic imports?")
                        .setMessage("EdgeSwitch checks about every "+NotificationArchiveInterval.label(
                                NotificationArchiveStore.intervalHours(this))
                                +" with read-only root access. Android may delay checks. Entries that expire before import can be missed.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Enable",(d,w)->{
                            if(!NotificationArchiveStore.setAutomatic(this,true))toast("Import a test notification first.");
                            showStatus();
                        }).show();
            }else if(item.getItemId()==3)chooseInterval();
            else if(item.getItemId()==4){
                if(power){NotificationArchiveStore.setPower(this,false);showStatus();}
                else new AlertDialog.Builder(this).setTitle("Import when power connects?")
                        .setMessage("With the EdgeSwitch sidebar running, connect any power source to trigger one read-only import. It won’t start a service or poll the battery. Timed imports are separate.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Enable",(d,w)->{
                            if(!NotificationArchiveStore.setPower(this,true))toast("Import a test notification first.");
                            showStatus();
                        }).show();
            }
            else new AlertDialog.Builder(this).setTitle("Clear EdgeSwitch archive?")
                    .setMessage("This also turns off automatic imports. It doesn’t clear Android’s own history.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->archiveWork(true)).show();
            return true;
        });
        menu.show();
    }

    private void chooseInterval(){
        String[] values=new String[NotificationArchiveInterval.LAST];
        for(int hours=NotificationArchiveInterval.FIRST;hours<=NotificationArchiveInterval.LAST;hours++)
            values[hours-1]="Every "+NotificationArchiveInterval.label(hours);
        int selected=NotificationArchiveStore.intervalHours(this);
        new AlertDialog.Builder(this).setTitle("Automatic import interval")
                .setSingleChoiceItems(values,selected-1,(dialog,index)->{
                    boolean saved=NotificationArchiveStore.setIntervalHours(this,index+1);
                    dialog.dismiss();showStatus();
                    toast(saved?"Interval set to "+NotificationArchiveInterval.label(index+1)
                            :"Couldn’t change the interval. The previous setting was kept.");
                }).setNegativeButton("Cancel",null).show();
    }

    private void archiveWork(boolean clear){
        if(working)return;
        working=true;showStatus();
        NotificationArchiveStore.WORK.execute(()->{
            try{
                if(clear)NotificationArchiveStore.clear(getApplicationContext());
                else NotificationArchiveStore.readAndSave(getApplicationContext(),false);
            } catch(RuntimeException e){
                NotificationArchiveStore.prefs(getApplicationContext()).edit()
                        .putString(NotificationArchiveStore.STATUS,"Archive error ["+NotificationArchiveStore.storageCode(e)+"].").apply();
            }
            main.post(()->{
                if(isFinishing()||isDestroyed())return;
                working=false;page=0;browse();
            });
        });
    }

    private void showStatus(){
        boolean capable=NotificationArchiveImport.supported();
        long stamp=NotificationArchiveStore.last(this);
        boolean on=NotificationArchiveStore.prefs(this).getBoolean(NotificationArchiveStore.AUTO,false);
        String message=NotificationArchiveStore.prefs(this).getString(NotificationArchiveStore.STATUS,"No imports yet");
        if(!capable)message="Import needs rooted Android 16 in the phone owner’s profile";
        else if(stamp>0&&NotificationArchivePolicy.mayHaveGap(stamp,System.currentTimeMillis()))
            message+=" • Some entries may have expired before import";
        boolean power=NotificationArchiveStore.prefs(this).getBoolean(NotificationArchiveStore.POWER,false);
        status.setText(working?"Working…":message+(on?" • Auto: every "+NotificationArchiveInterval.label(
                NotificationArchiveStore.intervalHours(this)):" • Auto off")+(power?" • Power on":""));
        importButton.setEnabled(capable&&!working);
    }

    private Brand brand(String pkg){
        Brand cached=brands.get(pkg);
        if(cached!=null)return cached;
        String name=pkg;
        Bitmap bitmap=null;
        int[] pixels=null;
        try{
            ApplicationInfo app=getPackageManager().getApplicationInfo(pkg,0);
            CharSequence label=getPackageManager().getApplicationLabel(app);
            if(label!=null&&label.length()>0)name=label.toString();
            Drawable icon=getPackageManager().getApplicationIcon(app);
            if(icon!=null){
                int size=Math.max(24,Ui.dp(this,38));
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

    private void copy(Card card){
        ArchiveSelectableText.copySensitive(this,NotificationArchivePresentation.copyText(card.row.title,card.row.body));
    }

    private void share(Card card){
        String text=NotificationArchivePresentation.copyText(card.row.title,card.row.body);
        if(text.isEmpty())return;
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text);
        try{startActivity(Intent.createChooser(send,"Share notification"));}
        catch(ActivityNotFoundException | SecurityException e){toast("No app can share this text.");}
    }

    private void openApp(Card card){
        try{
            Intent launch=getPackageManager().getLaunchIntentForPackage(card.row.pkg);
            if(launch!=null&&launch.getComponent()!=null&&card.row.pkg.equals(launch.getComponent().getPackageName())){
                startActivity(launch);return;
            }
            if(Build.VERSION.SDK_INT>=33 && launch==null){
                startIntentSender(getPackageManager().getLaunchIntentSenderForPackage(card.row.pkg),null,0,0,0);
                return;
            }
        } catch(ActivityNotFoundException | android.content.IntentSender.SendIntentException
                | SecurityException ignored){}
        toast("This app isn’t installed, enabled or launchable here.");
    }

    private void detail(Card card){
        ScrollView scroll=new ScrollView(this);
        LinearLayout inside=vertical();
        int pad=Ui.dp(this,20);
        inside.setPadding(pad,pad,pad,pad);
        scroll.addView(inside);
        inside.addView(label(card.brand.name+" • "+card.row.pkg,14,palette.sub));
        inside.addView(label(day.format(new Date(card.row.time))+" • "+time.format(new Date(card.row.time)),13,palette.sub));
        String text=NotificationArchivePresentation.copyText(card.row.title,card.row.body);
        TextView raw=selectable(16);
        raw.setText(text.isEmpty()?"No notification text":highlight(text));
        raw.setPadding(0,Ui.dp(this,12),0,0);
        inside.addView(raw);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Saved notification").setView(scroll)
                .setNeutralButton("Open app",(d,w)->openApp(card))
                .setNegativeButton("Copy",(d,w)->copy(card)).setPositiveButton("Share",(d,w)->share(card)).create();
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(!text.isEmpty());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!text.isEmpty());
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
            super(NotificationArchiveActivity.this);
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
            int w=Ui.dp(getContext(),28);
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
            title.setVisibility(TextUtils.isEmpty(c.row.title)?View.GONE:View.VISIBLE);
            title.setText(highlight(c.row.title));
            body.setVisibility(TextUtils.isEmpty(c.row.body)?View.GONE:View.VISIBLE);
            body.setText(highlight(c.row.body));
            name.setOnClickListener(v->detail(c));
            open.setContentDescription("Open "+c.brand.name);
            open.setOnClickListener(v->openApp(c));
            boolean hasText=!NotificationArchivePresentation.copyText(c.row.title,c.row.body).isEmpty();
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
        ArchiveSelectableText view=new ArchiveSelectableText(this);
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
        LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);return v;
    }
    private LinearLayout vertical(){
        LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    private LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView label(String text,int size,int color){
        TextView view=new TextView(this);
        view.setTextColor(color);view.setTextSize(size);view.setText(text);return view;
    }
    private TextView action(String text,Runnable action){
        TextView v=Ui.action(this,text,false,palette);
        v.setGravity(Gravity.CENTER);
        v.setPadding(Ui.dp(this,6),0,Ui.dp(this,6),0);
        v.setMinHeight(Ui.dp(this,48));
        v.setTextSize(13);
        if(action!=null)v.setOnClickListener(view->action.run());
        return v;
    }
    private void toast(String t){Toast.makeText(this,t,Toast.LENGTH_SHORT).show();}
}

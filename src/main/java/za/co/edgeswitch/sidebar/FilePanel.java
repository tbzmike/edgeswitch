package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.LeadingMarginSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** One view for both the size-adjustable sidebar and the optional full-screen window. */
final class FilePanel extends LinearLayout {
    interface Host {
        void pickFolder();
        default void pickFolder(String volume){pickFolder();}
        void storagePermission();
        void fullscreen(Bundle state);
        default void floating(Bundle state) {}
        void externalOpened();
    }
    static final String STATE="file_panel_state";
    private static final int BROWSER=0, MENU=1, PREVIEW=2, CHOOSER=3;
    private final Context ctx;
    private final Ui.Palette colors;
    private final Host host;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->new Thread(r,"EdgeSwitch-files"));
    private final java.util.concurrent.ThreadPoolExecutor rowWorker=new java.util.concurrent.ThreadPoolExecutor(2,2,15,java.util.concurrent.TimeUnit.SECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(24),r->new Thread(r,"EdgeSwitch-file-rows"),new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());
    private final java.util.Set<CancellationSignal> rowSignals=new java.util.HashSet<>();
    private final FileRowDetails rowDetails;
    private final ArrayList<Uri> folders=new ArrayList<>();
    private final ArrayList<String> names=new ArrayList<>();
    private Future<?> work;
    private ShizukuEnable fileEnable;
    private CancellationSignal cancellation;
    private long revision;
    private boolean closed,storageMenu;
    private android.content.BroadcastReceiver mediaChanges;
    private Uri tree;
    private String term="";
    private FilesCatalog.Kind kind=FilesCatalog.Kind.ALL;
    private FilesCatalog.Order order=FilesCatalog.Order.NAME;
    private boolean ascending=true,favorites,recents,openedHistory,checkingSavedFolder,searchExpanded;
    private final LinearLayout controls,queryRow,recentOptions,selectionRow,transferRow;
    private final CheckBox selectAll;
    private final TextView selectionActions,pasteButton;
    private final ScopedFileSelection<Uri,FileFavorites.Favorite> selection=new ScopedFileSelection<>();
    private List<FileFavorites.Favorite> pendingTransfer=java.util.Collections.emptyList();
    private boolean listReady,pendingMove;
    private final ListView list;
    private final UndoBanner favoriteUndo;
    private final ScrollView detail;
    private final LinearLayout detailContent;
    private final EditText field;
    private EditText chooserEditor;
    private final TextView location,status,browseButton,favoritesButton,recentsButton,historyMode,clearRecents,moreButton,searchButton,countCaption;
    private final boolean full;
    private int view=BROWSER;
    private FilesOpener.File openFile;
    private CheckBox chooserRemember;
    private ChooserWindows fileWindows;
    private Uri cacheDir;
    private String cacheTerm;
    private FilesCatalog.Result cached;

    FilePanel(Context c,Ui.Palette colors,Host host,boolean full,Bundle state) {
        super(c);ctx=c;this.colors=colors;this.host=host;this.full=full;rowDetails=new FileRowDetails(c);rowWorker.allowCoreThreadTimeOut(true);
        setOrientation(VERTICAL);
        Bundle saved=FilesViewMemory.load(c);
        Uri wanted=Uri.parse((state==null?saved:state).getString("tree",""));
        Uri selected=FilesFolders.current(c);
        tree=wanted!=null&&(wanted.equals(selected)||SharedFiles.own(wanted))&&FilesFolders.allowed(c,wanted)
                ?wanted:SharedFiles.main(c);
        if(tree==null)tree=selected;
        if(tree!=null) {
            folders.add(rootOf(tree)); names.add(storageTitle(tree));
        }
        restoreOptions(saved);
        restore(state==null?saved:state);
        checkingSavedFolder=state==null&&folders.size()>1;
        searchExpanded=!term.isEmpty();
        LinearLayout top=row();
        top.setPadding(dp(2),dp(3),dp(2),dp(3));
        top.setBackground(Ui.shape(c,colors.panel,14));
        TextView folder=toolbarIcon("☰","Storage",this::storage);
        top.addView(folder,new LayoutParams(dp(42),dp(46)));
        TextView title=Ui.label(c,"Files",20,colors.text);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout titleBox=new LinearLayout(c);titleBox.setOrientation(VERTICAL);titleBox.setPadding(dp(8),0,0,0);
        countCaption=Ui.label(c,"",11,colors.sub);countCaption.setSingleLine(true);countCaption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleBox.addView(title,new LayoutParams(-1,-2));titleBox.addView(countCaption,new LayoutParams(-1,-2));
        top.addView(titleBox,new LayoutParams(0,-2,1));
        searchButton=toolbarIcon("⌕","Search files",this::toggleSearch);
        top.addView(searchButton,new LayoutParams(dp(44),dp(46)));
        moreButton=toolbarIcon("⋮","Files options",this::fileOptions);
        top.addView(moreButton,new LayoutParams(dp(42),dp(46)));
        addView(top,new LayoutParams(-1,-2));
        controls=new LinearLayout(c);
        controls.setOrientation(VERTICAL);
        addView(controls,new LayoutParams(-1,-2));
        queryRow=row();
        LinearLayout query=queryRow;
        field=new EditText(c);
        field.setSingleLine(true);
        field.setTextColor(colors.text);
        field.setHintTextColor(colors.sub);
        field.setTextSize(14);
        field.setHint("Search files and folders");
        field.setContentDescription("Search files and folders");
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        field.setText(term);
        field.setOnEditorActionListener((v,id,event)->{
            if(id!=EditorInfo.IME_ACTION_SEARCH && (event==null||event.getKeyCode()!=KeyEvent.KEYCODE_ENTER))
                return false;
            if(event==null || (event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())) submitSearch();
            return true;
        });
        query.addView(field,new LayoutParams(0,dp(42),1));
        add(query,"Search",this::submitSearch);
        controls.addView(query);
        LinearLayout path=row();
        TextView home=toolbarIcon("⌂","Storage home",this::storageHome);
        home.setTextSize(20);
        home.setContentDescription("Storage home");
        home.setTooltipText("Storage home");
        path.addView(home,new LayoutParams(buttonPixels(38),buttonPixels(38)));
        TextView up=toolbarIcon("‹","Up",this::navigateUp);
        path.addView(up,new LayoutParams(dp(38),dp(40)));
        browseButton=action("Browse",()->{hideIme();favorites=false;recents=false;openedHistory=false;browse();});
        favoritesButton=action("Favorites",()->{
            hideIme(); favorites=true;recents=false;openedHistory=false;browse();
        });
        // Keep the breadcrumb free of wide controls on narrow or resized windows.
        recentsButton=action("Recents",()->{hideIme(); recents=true; favorites=false;openedHistory=false;browse();});
        historyMode=action("Opened history",()->{hideIme();openedHistory=!openedHistory;browse();});
        clearRecents=action("Clear history",()->{
            showDetail(MENU,"Clear opened-file history? Files are not deleted.");
            option("Clear recent history",()->{FileRecents.clear(ctx);browse();});
            option("Cancel",this::browse);
        });
        LinearLayout history=row();
        history.addView(browseButton,new LayoutParams(0,buttonPixels(38),1));
        LayoutParams favoriteParams=new LayoutParams(0,buttonPixels(38),1);favoriteParams.setMarginStart(dp(4));
        history.addView(favoritesButton,favoriteParams);
        LayoutParams recentParams=new LayoutParams(0,buttonPixels(38),1);recentParams.setMarginStart(dp(4));
        history.addView(recentsButton,recentParams);
        controls.addView(history,new LayoutParams(-1,-2));
        recentOptions=row();
        recentOptions.addView(historyMode,new LayoutParams(0,buttonPixels(38),1));
        LayoutParams clearParams=new LayoutParams(0,buttonPixels(38),1);clearParams.setMarginStart(dp(4));
        recentOptions.addView(clearRecents,clearParams);
        controls.addView(recentOptions,new LayoutParams(-1,-2));

        location=Ui.label(c,"",12,colors.sub);
        location.setSingleLine(true);
        location.setEllipsize(android.text.TextUtils.TruncateAt.START);
        location.setPadding(dp(7),0,0,0);
        path.addView(location,new LayoutParams(0,-2,1));
        controls.addView(path);
        selectionRow=row();
        selectAll=new CheckBox(c);selectAll.setText("Select all");selectAll.setTextColor(colors.text);selectAll.setTextSize(12);
        tintSelectionCheck(selectAll);selectAll.setContentDescription("Select all files in this list");selectAll.setOnClickListener(v->toggleAll());
        selectionRow.addView(selectAll,new LayoutParams(0,dp(44),1));
        selectionActions=action("0 selected",this::selectionMenu);selectionActions.setTextSize(13);
        selectionRow.addView(selectionActions,new LayoutParams(0,dp(44),1));
        controls.addView(selectionRow,new LayoutParams(-1,-2));selectionRow.setVisibility(GONE);
        transferRow=row();pasteButton=action("Paste",this::pasteTransfer);pasteButton.setTextSize(12);
        transferRow.addView(pasteButton,new LayoutParams(0,dp(44),2));
        TextView discard=action("Clear paste",()->{pendingTransfer=java.util.Collections.emptyList();updatePendingTransfer();});discard.setTextSize(12);
        transferRow.addView(discard,new LayoutParams(0,dp(44),1));controls.addView(transferRow,new LayoutParams(-1,-2));transferRow.setVisibility(GONE);
        status=Ui.label(c,"",12,colors.sub);
        status.setPadding(dp(4),dp(2),dp(4),dp(3));
        addView(status,new LayoutParams(-1,-2));
        favoriteUndo=new UndoBanner(c,colors);
        addView(favoriteUndo,new LayoutParams(-1,-2));
        list=new ListView(c);
        list.setDivider(null);
        list.setVerticalScrollBarEnabled(true);
        list.setOnItemClickListener((parent,v,pos,id)->{
            Object row=parent.getItemAtPosition(pos);
            if(selectionCount()>0){toggleSelection(selectionItem(row));return;}
            if(row instanceof FileRecents.Recent)openRecent((FileRecents.Recent)row,false);
            else if(row instanceof FileFavorites.Favorite)openFavorite((FileFavorites.Favorite)row,false);
            else if(row instanceof FilesCatalog.Entry)openEntry((FilesCatalog.Entry)row,false);
        });
        list.setOnItemLongClickListener((parent,v,pos,id)->{
            Object row=parent.getItemAtPosition(pos);
            if(selectionCount()>0){toggleSelection(selectionItem(row));return true;}
            if(row instanceof FileRecents.Recent) {
                recentActions((FileRecents.Recent)row);
            } else if(row instanceof FileFavorites.Favorite) {
                FileFavorites.Favorite favorite=(FileFavorites.Favorite)row;
                favoriteActions(favorite,null);
            } else if(row instanceof FilesCatalog.Entry && tree!=null) {
                FilesCatalog.Entry entry=(FilesCatalog.Entry)row;
                favoriteActions(FileFavorites.from(tree,entry),entry);
            } else return false;
            return true;
        });
        addView(list,new LayoutParams(-1,0,1));
        detail=new ScrollView(c);
        detail.setFillViewport(false);
        detailContent=new LinearLayout(c);
        detailContent.setOrientation(VERTICAL);
        detail.addView(detailContent,new ScrollView.LayoutParams(-1,-2));
        addView(detail,new LayoutParams(-1,0,1));
        browse();
        observeStorage();
        if(state!=null && tree!=null && tree.toString().equals(state.getString("tree"))) {
            boolean chooser=state.getBoolean("chooser");
            String uri=state.getString("preview");
            if(uri!=null) {
                Uri document=Uri.parse(uri);
                if(sameTree(document)) {
                    showDetail(chooser?CHOOSER:PREVIEW,chooser?"Finding apps…":"Restoring preview…");
                    final long token=revision;
                    work=worker.submit(()->{
                        FilesOpener.File file=FilesOpener.inspect(ctx,document,state.getString("preview_name"),
                                state.getString("preview_mime"));
                        post(()->{
                            if(closed||token!=revision)return;
                            if(file!=null&&chooser)choose(file,state.getBoolean("remember_type"));
                            else if(file!=null&&file.preview)preview(file);
                            else browse();
                        });
                    });
                }
            }
        }
    }

    private static Uri rootOf(Uri tree) {
        return SharedFiles.own(tree)
                ?android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,"/")
                :FilesCatalog.root(tree);
    }

    private boolean sameTree(Uri value){
        try {
            return value!=null && "content".equals(value.getScheme())
                    && java.util.Objects.equals(tree.getAuthority(),value.getAuthority())
                    && android.provider.DocumentsContract.getTreeDocumentId(tree).equals(
                            android.provider.DocumentsContract.getTreeDocumentId(value));
        } catch(IllegalArgumentException invalid) { return false; }
    }

    Bundle state() {
        Bundle b=new Bundle();
        b.putBoolean("favorites",favorites);
        b.putBoolean("recents",recents);
        b.putBoolean("opened_history",openedHistory);
        if(tree!=null) {
            b.putString("tree",tree.toString());
            ArrayList<String> paths=new ArrayList<>();
            for(Uri uri:folders) paths.add(uri.toString());
            b.putStringArrayList("paths",paths);
            b.putStringArrayList("names",new ArrayList<>(names));
            b.putString("q",term);
            if(openFile!=null&&(view==PREVIEW||view==CHOOSER&&chooserRemember!=null)) {
                b.putString("preview",openFile.uri.toString());
                b.putString("preview_name",openFile.title);
                b.putString("preview_mime",openFile.mime);
                b.putBoolean("chooser",view==CHOOSER);
                b.putBoolean("remember_type",view==CHOOSER&&chooserRemember.isChecked());
            }
            b.putString("type",kind.name()); b.putString("sort",order.name()); b.putBoolean("asc",ascending);
        }
        return b;
    }
    private void restore(Bundle b) {
        if(b==null)return;
        favorites=b.getBoolean("favorites");
        recents=!favorites&&b.getBoolean("recents");
        openedHistory=recents&&b.getBoolean("opened_history");
        if(tree==null || !tree.toString().equals(b.getString("tree"))) return;
        ArrayList<String> paths=b.getStringArrayList("paths"),labels=b.getStringArrayList("names");
        if(paths!=null && labels!=null && paths.size()==labels.size()&&paths.size()<=100) {
            for(int i=1;i<paths.size();i++) {
                Uri item=Uri.parse(paths.get(i));
                if(!sameTree(item)) break;
                folders.add(item);names.add(labels.get(i));
            }
        }
        term=b.getString("q","");
        restoreOptions(b);
    }
    private void restoreOptions(Bundle b) {
        try {if(b.containsKey("type"))kind=FilesCatalog.Kind.valueOf(b.getString("type"));}
        catch (IllegalArgumentException ignored) { }
        try {if(b.containsKey("sort"))order=FilesCatalog.Order.valueOf(b.getString("sort"));}
        catch (IllegalArgumentException ignored) { }
        if(b.containsKey("asc"))ascending=b.getBoolean("asc",true);
    }
    EditText editor(){ return view==CHOOSER?chooserEditor:view==BROWSER&&!favorites&&!recents&&searchExpanded?field:null; }
    void refresh(){cached=null;rowDetails.discard();browse();}
    boolean back() {
        if(storageMenu&&(tree==null||!FilesFolders.allowed(ctx,tree)))return false;
        if(view==PREVIEW || view==CHOOSER || view==MENU) { browse(); return true; }
        if(selectionCount()>0){clearSelection();return true;}
        if(favorites||recents){favorites=false;recents=false;openedHistory=false;browse();return true;}
        if(!term.isEmpty()||searchExpanded){ term="";field.setText("");searchExpanded=false;hideIme();browse();return true; }
        if(folders.size()>1){navigateUp();return true;}
        return false;
    }
    private void observeStorage(){
        if(mediaChanges!=null||closed)return;
        android.content.IntentFilter filter=new android.content.IntentFilter();
        for(String event:new String[]{Intent.ACTION_MEDIA_MOUNTED,Intent.ACTION_MEDIA_UNMOUNTED,
                Intent.ACTION_MEDIA_EJECT,Intent.ACTION_MEDIA_REMOVED,Intent.ACTION_MEDIA_BAD_REMOVAL,
                Intent.ACTION_MEDIA_CHECKING,Intent.ACTION_MEDIA_UNMOUNTABLE,Intent.ACTION_MEDIA_NOFS})
            filter.addAction(event);
        filter.addDataScheme("file");
        android.content.BroadcastReceiver receiver=new android.content.BroadcastReceiver(){
            @Override public void onReceive(Context c,Intent event){
                if(closed)return;
                cached=null;cacheDir=null;rowDetails.discard();
                // The alert is event driven and only while this file panel exists.
                // A storage change invalidates hidden selections/results, but does
                // not interrupt an unrelated visible confirmation or preview.
                if(storageMenu){storage();return;}
                if(view==BROWSER){browse();return;}
                if(tree!=null&&SharedFiles.own(tree)&&!FilesFolders.allowed(ctx,tree))storage();
            }
        };
        try{
            if(android.os.Build.VERSION.SDK_INT>=33)ctx.registerReceiver(receiver,filter,Context.RECEIVER_EXPORTED);
            else ctx.registerReceiver(receiver,filter);
            mediaChanges=receiver;
        }catch(RuntimeException unavailable){}
    }
    void close() {
        closed=true;
        if(mediaChanges!=null){try{ctx.unregisterReceiver(mediaChanges);}catch(RuntimeException ignored){}mediaChanges=null;}
        if(fileWindows!=null){fileWindows.close();fileWindows=null;}
        cached=null;
        cancel();
        worker.shutdownNow();
        rowWorker.shutdownNow();rowDetails.discard();
    }
    private int dp(int n){return Ui.dp(ctx,n);}
    private LinearLayout row(){
        LinearLayout r=new LinearLayout(ctx);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }
    private int buttonPixels(int usualDp){return PanelButtonSize.pixels(ctx,usualDp);}
    private TextView action(String label,Runnable task){
        TextView b=PanelButtonSize.action(ctx,label,false,colors);
        b.setMinHeight(0);b.setPadding(dp(5),0,dp(5),0);
        b.setSingleLine(true);
        b.setOnClickListener(v->task.run());
        return b;
    }
    private TextView toolbarIcon(String glyph,String description,Runnable task){
        TextView icon=action(glyph,task);
        icon.setTextSize(24);icon.setContentDescription(description);icon.setTooltipText(description);
        icon.setGravity(Gravity.CENTER);icon.setBackground(Ui.shape(ctx,android.graphics.Color.TRANSPARENT,12));
        return icon;
    }
    private void toggleSearch(){
        if(view!=BROWSER||favorites||recents){
            favorites=false;recents=false;openedHistory=false;searchExpanded=true;browse();
        }else{
            searchExpanded=!searchExpanded;
            if(!searchExpanded){hideIme();term="";field.setText("");browse();return;}
            queryRow.setVisibility(VISIBLE);
        }
        field.requestFocus();
        field.post(()->{
            if(!closed&&field.isShown()){
                InputMethodManager manager=ctx.getSystemService(InputMethodManager.class);
                if(manager!=null)manager.showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }
    private void fileOptions(){
        android.widget.PopupMenu menu=new android.widget.PopupMenu(ctx,moreButton);
        java.util.Map<Integer,Runnable> commands=new java.util.LinkedHashMap<>();
        java.util.function.BiConsumer<String,Runnable> add=(label,task)->{
            int id=commands.size()+1;commands.put(id,task);
            menu.getMenu().add(0,id,id,label);
        };
        add.accept("Storage",this::storage);
        add.accept("Refresh files",this::refresh);
        if(view==BROWSER&&!favorites&&!recents){
            add.accept("Type: "+kindLabel(kind),this::types);
            add.accept("Sort: "+orderLabel(order),this::sorts);
            add.accept(ascending?"Ascending; switch to descending":"Descending; switch to ascending",()->{ascending=!ascending;browse();});
        }
        add.accept("Defaults",this::defaults);
        if(!full){
            add.accept("Full screen",()->host.fullscreen(state()));
            add.accept("Floating window",()->host.floating(state()));
        }
        menu.setOnMenuItemClickListener(item->{Runnable run=commands.get(item.getItemId());if(run!=null)run.run();return run!=null;});
        menu.show();
    }
    private void add(LinearLayout parent,String label,Runnable task) {
        LayoutParams p=new LayoutParams(-2,buttonPixels(38));p.setMarginStart(dp(3));
        parent.addView(action(label,task),p);
    }
    private String backLabel(){return recents?"Back to recents":favorites?"Back to favorites":"Back to files";}
    private void option(String label,Runnable task) {
        LayoutParams p=new LayoutParams(-1,buttonPixels(48));p.topMargin=dp(4);
        detailContent.addView(action(label,task),p);
    }
    private void hideIme() {
        InputMethodManager manager=ctx.getSystemService(InputMethodManager.class);
        if(manager!=null && field.getWindowToken()!=null) manager.hideSoftInputFromWindow(field.getWindowToken(),0);
        field.clearFocus();
        if(chooserEditor!=null)chooserEditor.clearFocus();
    }
    private void submitSearch(){
        term=field.getText().toString().trim();searchExpanded=!term.isEmpty();
        hideIme(); browse();
    }
    private void storageHome(){
        hideIme();
        switchStorage(tree,storageTitle(tree));
        browse();
    }
    private void navigateUp(){
        hideIme();
        checkingSavedFolder=false;
        if(favorites||recents) {favorites=false;recents=false;openedHistory=false;}
        else if(!term.isEmpty()){term="";field.setText("");}
        else if(folders.size()>1){folders.remove(folders.size()-1);names.remove(names.size()-1);}
        browse();
    }
    private void styleTab(TextView tab,boolean active){
        tab.setBackground(Ui.shape(ctx,active?colors.accent:colors.surface,14));
        tab.setTextColor(active?colors.onAccent:colors.text);
    }
    private void cancel(){
        ++revision;
        for(CancellationSignal rowSignal:rowSignals)rowSignal.cancel();
        rowSignals.clear();rowWorker.getQueue().clear();
        if(cancellation!=null) { cancellation.cancel();cancellation=null; }
        if(work!=null) {work.cancel(true);work=null;}
        if(fileEnable!=null){fileEnable.close();fileEnable=null;}
    }
    private void browse() {
        if(fileWindows!=null){fileWindows.close();fileWindows=null;}
        if(closed)return;
        cancel();
        if(chooserEditor!=null)hideIme();
        storageMenu=false;view=BROWSER;openFile=null;chooserRemember=null;chooserEditor=null;
        favoriteUndo.setAvailable(true);
        controls.setVisibility(VISIBLE);
        detail.setVisibility(GONE);
        detailContent.removeAllViews();
        list.setVisibility(VISIBLE);
        list.setAdapter(null);listReady=false;selection.clear();refreshSelection();
        countCaption.setText("");
        browseButton.setSelected(!favorites&&!recents);
        favoritesButton.setSelected(favorites);
        recentsButton.setSelected(recents);
        styleTab(browseButton,!favorites&&!recents);styleTab(favoritesButton,favorites);styleTab(recentsButton,recents);
        recentOptions.setVisibility(recents?VISIBLE:GONE);
        historyMode.setText(openedHistory?"Latest files & folders":"Opened history");
        clearRecents.setVisibility(recents&&openedHistory?VISIBLE:GONE);
        location.setText(recents?(openedHistory?"Opened history":"Latest files & folders"):favorites?"Favorites":String.join(" / ",names));
        queryRow.setVisibility(!favorites&&!recents&&searchExpanded?VISIBLE:GONE);
        if(recents){ browseRecents();return; }
        if(favorites){
            List<FileFavorites.Favorite> saved=FileFavorites.list(ctx);
            list.setAdapter(new FavoriteRows(saved));listReady=true;refreshSelection();
            int dirs=0;for(FileFavorites.Favorite item:saved)if(item.directory)dirs++;
            countCaption.setText(counts(dirs,saved.size()-dirs));
            status.setText(saved.isEmpty()?"No favorites. Select or hold files and folders to add them."
                    :saved.size()+(saved.size()==1?" favorite":" favorites"));
            return;
        }
        if(tree==null || folders.isEmpty() || !FilesFolders.allowed(ctx,tree)) {
            status.setText("Browse shared storage or grant access to a single folder.");
            storage();
            return;
        }
        final long token=revision;
        final CancellationSignal signal=new CancellationSignal();
        cancellation=signal;
        final Uri myTree=tree,dir=folders.get(folders.size()-1);
        final String q=term;
        final FilesCatalog.Kind filter=kind;
        final FilesCatalog.Order sorting=order;
        final boolean asc=ascending;
        final FilesCatalog.Result reuse=dir.equals(cacheDir)&&q.equals(cacheTerm)?cached:null;
        final boolean validateSavedFolder=checkingSavedFolder;
        status.setText(q.isEmpty()?"Opening folder…":"Searching this folder and subfolders…");
        work=worker.submit(()->{
            try {
                if(validateSavedFolder && !SharedFiles.own(myTree) && !isDocumentFolder(dir,signal))
                    throw new IllegalStateException("Saved folder no longer available");
                FilesCatalog.Progress progress=entries->{
                    List<FilesCatalog.Entry> page=filterRows(entries,filter,sorting,asc,signal);
                    post(()->{
                        if(closed||token!=revision)return;
                        updateFileRows(page);
                        status.setText(page.size()+" items · Loading…");
                    });
                };
                FilesCatalog.Result value=reuse!=null?reuse:SharedFiles.own(myTree)
                        ?SharedFiles.query(ctx,myTree,dir,q,signal,progress)
                        :FilesCatalog.query(ctx,myTree,dir,q,FilesCatalog.Kind.ALL,FilesCatalog.Order.NAME,true,signal,progress);
                List<FilesCatalog.Entry> shown=filterRows(value.entries,filter,sorting,asc,signal);
                post(()->{
                    if(closed||token!=revision)return;
                    checkingSavedFolder=false;
                    cached=value;cacheDir=dir;cacheTerm=q;
                    FilesViewMemory.save(ctx,tree,folders,names,kind,order,ascending);
                    listReady=true;updateFileRows(shown);refreshSelection();
                    status.setText(shown.isEmpty()?"No matching files or folders"
                            :shown.size()+" "+(shown.size()==1?"item":"items"));
                    if(value.limited) status.append(" · Partial results");
                });
            } catch (Exception unavailable) {
                post(()->{
                    if(closed||token!=revision)return;
                    if(validateSavedFolder){storageHome();return;}
                    status.setText("Couldn’t read this folder. Check Storage or tap Refresh.");
                });
            }
        });
    }

    private static List<FilesCatalog.Entry> filterRows(List<FilesCatalog.Entry> input,FilesCatalog.Kind filter,
                        FilesCatalog.Order sorting,boolean ascending,CancellationSignal signal){
        List<FilesCatalog.Entry> shown=new ArrayList<>(input.size());
        for(FilesCatalog.Entry row:input){
            signal.throwIfCanceled();if(filter==FilesCatalog.Kind.ALL||row.kind==filter)shown.add(row);
        }
        shown.sort(FilesCatalog.comparator(sorting,ascending));
        return shown;
    }
    private static String counts(int folders,int files){return folders+(folders==1?" folder":" folders")+" · "+files+(files==1?" file":" files");}
    private void updateFileRows(List<FilesCatalog.Entry> values){
        int dirs=0;for(FilesCatalog.Entry item:values)if(item.directory)dirs++;
        countCaption.setText(counts(dirs,values.size()-dirs));
        if(!(list.getAdapter() instanceof FileRows)){list.setAdapter(new FileRows(values));refreshSelection();return;}
        FileRows adapter=(FileRows)list.getAdapter();
        int first=list.getFirstVisiblePosition();
        View topView=list.getChildAt(0);
        int offset=topView==null?0:topView.getTop();
        Uri anchor=first>0&&first<adapter.getCount()?adapter.getItem(first).uri:null;
        adapter.replace(values);
        if(selection.explicit()){
            java.util.HashSet<Uri> remaining=new java.util.HashSet<>();
            for(FilesCatalog.Entry entry:values)if(selection.contains(entry.uri))remaining.add(entry.uri);
            selection.retain(remaining);
        }
        refreshSelection();
        if(anchor!=null)for(int i=0;i<values.size();i++)if(anchor.equals(values.get(i).uri)){
            list.setSelectionFromTop(i,offset);break;
        }
    }
    private boolean isDocumentFolder(Uri uri,CancellationSignal signal) {
        String col=android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE;
        try(android.database.Cursor c=ctx.getContentResolver().query(uri,new String[]{col},null,signal)) {
            return c!=null&&c.moveToFirst()
                    && android.provider.DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(0));
        }
    }

    private void showDetail(int next,String caption) {
        cancel();hideIme();
        storageMenu=false;view=next;
        chooserEditor=null;
        chooserRemember=null;
        favoriteUndo.setAvailable(false);
        controls.setVisibility(GONE);
        list.setVisibility(GONE);
        detailContent.removeAllViews();
        detail.setVisibility(VISIBLE);
        detail.scrollTo(0,0);
        status.setText(caption);
    }
    private void types(){
        showDetail(MENU,"Filter by type");
        for(FilesCatalog.Kind k:FilesCatalog.Kind.values()) option(kindLabel(k),()->{kind=k;browse();});
        option(backLabel(),this::browse);
    }
    private void sorts(){
        showDetail(MENU,"Sort files by");
        for(FilesCatalog.Order o:FilesCatalog.Order.values()) option(orderLabel(o),()->{order=o;browse();});
        option(backLabel(),this::browse);
    }
    private String storageTitle(Uri selected){
        return SharedFiles.own(selected)?SharedFiles.title(ctx,selected):FilesFolders.title(selected);
    }
    private void storage() {
        showDetail(MENU,"Storage");
        storageMenu=true;
        storageOptions();
    }

    private void storageOptions() {
        info("Finding device storage…");
        final long token=revision;
        work=worker.submit(()->{
            List<SharedFiles.Location> devices=SharedFiles.locations(ctx);
            post(()->{
                if(closed||token!=revision||!storageMenu)return;
                detailContent.removeAllViews();
                if(tree!=null&&FilesFolders.allowed(ctx,tree))option("Storage home",this::storageHome);
                for(SharedFiles.Location device:devices){
                    if(device.removable&&device.id!=null)info("Removable storage · "+device.id);
                    if(device.direct!=null){
                        option(device.title,()->{
                            switchStorage(device.direct.tree(),device.title);browse();
                        });
                        if(device.readOnly())info(device.title+" · Mounted read-only");
                    }else if(device.mounted()){
                        info(device.title+" · Connected, direct access unavailable");
                        option("Choose folder on "+device.title,()->host.pickFolder(device.id));
                    }else{
                        info(device.title+" · Not mounted ("+device.state+")");
                    }
                }
                if(android.os.Build.VERSION.SDK_INT>=30&&!SharedFiles.permitted()) {
                    info("Android’s All files access opens shared storage. EdgeSwitch reads shared folders and changes only files you explicitly select. Private app folders remain inaccessible.");
                    option("Allow storage access",host::storagePermission);
                }
                Uri selected=FilesFolders.current(ctx);
                if(selected!=null&&!SharedFiles.own(selected))option("Selected folder: "+FilesFolders.title(selected),()->{
                    switchStorage(selected,FilesFolders.title(selected));browse();
                });
                info("Choose a folder using Android’s picker. If Android restricts selecting a memory card root, choose a folder on that card. Write actions work only when granted; external apps receive read-only file access.");
                option("Choose folder",host::pickFolder);
                option("Refresh storage",this::storage);
                if(tree!=null&&FilesFolders.allowed(ctx,tree))option(backLabel(),this::browse);
                else {
                    option("Recents",()->{recents=true;openedHistory=false;favorites=false;browse();});
                    if(!FileFavorites.list(ctx).isEmpty())option("Favorites",()->{favorites=true;recents=false;browse();});
                }
            });
        });
    }

    private void switchStorage(Uri newTree,String title) {
        tree=newTree;folders.clear();names.clear();cached=null;favorites=false;recents=false;openedHistory=false;
        if(newTree!=null){folders.add(rootOf(newTree));names.add(title);}
        checkingSavedFolder=false;
        term="";searchExpanded=false;field.setText("");
    }

    private void defaults() {
        showDetail(MENU,"Saved openers");
        TextView info=Ui.label(ctx,"Clear remembered viewers for both Files and Android’s Open with EdgeSwitch.",14,colors.sub);
        detailContent.addView(info,new LayoutParams(-1,-2));
        option("Clear all defaults",()->{
            boolean changed=FilesOpener.clearDefaults(ctx);
            Toast.makeText(ctx,changed?"File defaults cleared":"No file defaults saved",Toast.LENGTH_SHORT).show();
            browse();
        });
        if(FilesFolders.current(ctx)!=null)option("Forget chosen folder",()->{
            FilesFolders.forget(ctx);
            if(!SharedFiles.own(tree)) {
                Uri root=SharedFiles.main(ctx);
                boolean showingFavorites=favorites;
                switchStorage(root,FilesFolders.title(root));
                favorites=showingFavorites;
            }
            browse();
        });
        option(backLabel(),this::browse);
    }
    private void favoriteActions(FileFavorites.Favorite favorite,FilesCatalog.Entry entry) {
        showDetail(MENU,favorite.name);
        if(FileFavorites.contains(ctx,favorite))option("Remove favorite",()->removeFavorite(favorite));
        else if(entry!=null)option("Add to favorites",()->addFavorite(favorite));
        if(favorite.directory)option("Open folder",()->{
            if(entry!=null)openEntry(entry,false); else openFavorite(favorite,false);
        });
        else option("Open with",()->{
            if(entry!=null)openEntry(entry,true); else openFavorite(favorite,true);
        });
        option(favorites?"Back to favorites":"Back to files",this::browse);
    }

    private void removeFavorite(FileFavorites.Favorite favorite) {
        RemovalUndo<FileFavorites.Favorite> removed=FileFavorites.remove(ctx,favorite);
        browse();
        if(removed!=null)favoriteUndo.offer("Removed favorite",()->{
            if(FileFavorites.restore(ctx,removed))browse();
            else Toast.makeText(ctx,"Favorites is full (100 items)",Toast.LENGTH_SHORT).show();
        });
    }

    private void addFavorite(FileFavorites.Favorite favorite) {
        showDetail(MENU,"Adding favorite…");
        final long token=revision;
        final Uri selected=tree;
        final CancellationSignal signal=new CancellationSignal();
        cancellation=signal;
        work=worker.submit(()->{
            try {
                FileFavorites.Save saved=FileFavorites.add(ctx,selected,favorite,signal);
                post(()->{
                    if(closed||token!=revision)return;
                    browse();
                    Toast.makeText(ctx,saved==FileFavorites.Save.ADDED?"Added to favorites"
                            :saved==FileFavorites.Save.FULL?"Favorites is full (100 items)"
                            :"This file or folder is no longer available",Toast.LENGTH_SHORT).show();
                });
            } catch(android.os.OperationCanceledException canceled) { /* Closed or changed page. */ }
        });
    }

    private void browseRecents() {
        final boolean history=openedHistory;
        status.setText(history?"Checking opened history…":"Finding latest files and folders…");
        long token=revision;
        CancellationSignal signal=new CancellationSignal();cancellation=signal;
        work=worker.submit(()->{
            try {
                FileRecents.Latest latest=history?null:FileRecents.latest(ctx,signal);
                List<FileRecents.Recent> recent=history?FileRecents.visible(ctx,signal):latest.rows;
                post(()->{
                    if(closed||token!=revision)return;
                    list.setAdapter(new RecentRows(recent));listReady=true;refreshSelection();
                    int dirs=0;for(FileRecents.Recent item:recent)if(item.document.directory)dirs++;
                    countCaption.setText(counts(dirs,recent.size()-dirs));
                    if(history)status.setText(recent.isEmpty()?"No opened files. Opened accessible files appear here."
                            :recent.size()+(recent.size()==1?" opened file":" opened files"));
                    else{
                        status.setText(!latest.hasAccess?"Allow storage access or choose a folder to see recent files."
                                :recent.isEmpty()?"No dated files or folders found."
                                :recent.size()+(recent.size()==1?" recent item":" recent items"));
                        if(latest.limited)status.append(" · Partial results");
                    }
                });
            }catch(android.os.OperationCanceledException canceled){/* No longer displaying Recents. */}
            catch(RuntimeException unavailable){post(()->{
                if(!closed&&token==revision)status.setText("Couldn’t read recent files. Check Storage or tap Refresh.");
            });}
        });
    }
    /** Selection is scoped to the current loaded list, never retained across navigation. */
    private FileFavorites.Favorite selectionItem(Object row){
        if(row instanceof FileRecents.Recent)return ((FileRecents.Recent)row).document;
        if(row instanceof FileFavorites.Favorite)return (FileFavorites.Favorite)row;
        if(row instanceof FilesCatalog.Entry&&tree!=null)return FileFavorites.from(tree,(FilesCatalog.Entry)row);
        return null;
    }
    private void tintSelectionCheck(CheckBox checkbox){
        checkbox.setButtonTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{colors.accent,colors.sub}));
    }
    private int listingCount(){android.widget.ListAdapter adapter=list.getAdapter();return adapter==null?0:adapter.getCount();}
    private int selectionCount(){return selection.count(listingCount());}
    private void toggleSelection(FileFavorites.Favorite item){
        if(closed||view!=BROWSER||item==null)return;
        selection.toggle(item.uri,item,listingCount());refreshSelection();
    }
    private void clearSelection(){selection.clear();refreshSelection();}
    private void toggleAll(){
        if(!listReady||listingCount()==0)return;
        selection.toggleAll(listingCount());refreshSelection();
    }
    private void refreshSelection(){
        int total=listingCount(),n=selectionCount();
        selectionRow.setVisibility(total>0?VISIBLE:GONE);
        selectAll.setEnabled(listReady&&total>0);
        selectAll.setChecked(total>0&&n==total);
        selectAll.setContentDescription(n==total&&total>0?"Clear all selected files":"Select all files in this list");
        selectionActions.setText(n+" selected"+(n>0?"  ▾":""));
        selectionActions.setContentDescription("Selected file actions, "+n+" selected");
        selectionActions.setEnabled(n>0);selectionActions.setAlpha(n>0?1f:.6f);
        for(int i=0;i<list.getChildCount();i++)if(list.getChildAt(i) instanceof FileRow)((FileRow)list.getChildAt(i)).updateCheck();
        updatePendingTransfer();
    }
    private void updatePendingTransfer(){
        transferRow.setVisibility(pendingTransfer.isEmpty()?GONE:VISIBLE);
        pasteButton.setText("Paste "+pendingTransfer.size()+(pendingMove?" (move)":" (copy)"));
        pasteButton.setEnabled(!pendingTransfer.isEmpty()&&view==BROWSER&&!favorites&&!recents&&listReady&&SharedFiles.own(tree));
        pasteButton.setAlpha(pasteButton.isEnabled()?1f:.6f);
    }
    private List<FileFavorites.Favorite> selectedFiles(){
        // Explicit selections were pruned on progress updates; select-all is a lazy
        // representation and only materializes after the user requests bounded actions.
        if(!selection.all())return selection.explicitValues();
        List<FileFavorites.Favorite> result=new ArrayList<>();android.widget.ListAdapter adapter=list.getAdapter();
        if(adapter!=null)for(int i=0;i<adapter.getCount();i++){
            FileFavorites.Favorite item=selectionItem(adapter.getItem(i));if(item!=null&&selection.contains(item.uri))result.add(item);
        }
        return result;
    }
    private void selectionMenu(){
        int selected=selectionCount();if(selected==0)return;
        if(selected>FileBatchOps.MAX_WORK){
            showDetail(MENU,selected+" selected");info("To protect performance, operations are limited to "+FileBatchOps.MAX_WORK+" selected items at a time. Narrow the search or select fewer items.");option("Clear selection and return",this::browse);return;
        }
        List<FileFavorites.Favorite> items=selectedFiles();if(items.isEmpty())return;
        showDetail(MENU,items.size()+" selected · Actions");
        info(summary(items));
        boolean onlyFiles=items.stream().noneMatch(item->item.directory),allShared=items.stream().allMatch(item->SharedFiles.own(item.tree));
        if(onlyFiles&&items.size()<=FileBatchOps.MAX_SHARE){
            option("Share",()->shareSelected(items,false));
            option(items.size()==1?"Open with":"Open with · multiple files",()->{
                if(items.size()==1){if(recents)openRecent(new FileRecents.Recent(items.get(0),0,openedHistory,"",null),true);else openFavorite(items.get(0),true);}else shareSelected(items,true);
            });
            if(items.size()>1)info("Multiple files use Android's multi-file attachment handlers, not single-document viewers.");
        }else info("Share/Open with: select up to 32 files. To share folders or larger selections, create a ZIP first.");
        option("Details",()->selectedDetails(items));
        option("Add to favorites",()->batch(items,"Adding favorites",false,(item,signal)->{
            FileFavorites.Save saved=FileFavorites.add(ctx,item.tree,item,signal);
            if(saved!=FileFavorites.Save.ADDED)throw new java.io.IOException(saved==FileFavorites.Save.FULL?"Favorites is full (100 items)":"File or folder unavailable");
        }));
        if(favorites)option("Remove from favorites",()->batch(items,"Removing favorites",false,(item,signal)->FileFavorites.remove(ctx,item)));
        if(recents&&openedHistory)option("Remove from opened history",()->batch(items,"Removing opened history",false,(item,signal)->FileRecents.remove(ctx,new FileRecents.Recent(item,0))));
        if(currentDirectory()!=null)option("Create ZIP archive…",()->archiveSelected(items));
        else info("Choose a storage folder before creating an archive.");
        if(allShared){
            option("Copy to another folder",()->stageTransfer(items,false));
            option("Move to another folder",()->stageTransfer(items,true));
        }else info("Copy and move are available for shared-storage selections; picked-folder providers may be read-only. Write authorization and supported operations are checked before changing any document.");
        if(items.size()==1)option("Rename…",()->renameSelected(items.get(0)));
        option("Copy names / locations",()->copySelectedNames(items));
        option("Delete…",()->confirmDelete(items));
        option("Clear selection and return",this::browse);
    }
    private String summary(List<FileFavorites.Favorite> items){
        StringBuilder text=new StringBuilder();int folders=0;
        for(FileFavorites.Favorite item:items)if(item.directory)folders++;
        text.append(counts(folders,items.size()-folders));
        for(int i=0;i<Math.min(6,items.size());i++)text.append("\n• ").append(items.get(i).name);
        if(items.size()>6)text.append("\n…and ").append(items.size()-6).append(" more");
        return text.toString();
    }
    private void info(CharSequence value){
        TextView text=Ui.label(ctx,value,13,colors.text);text.setPadding(dp(5),dp(6),dp(5),dp(6));
        detailContent.addView(text,new LayoutParams(-1,-2));
    }
    private Uri currentDirectory(){return tree==null||folders.isEmpty()?null:folders.get(folders.size()-1);}
    private String destinationLabel(){return names.isEmpty()?"Storage":String.join(" / ",names);}
    private void shareSelected(List<FileFavorites.Favorite> items,boolean open){
        showDetail(MENU,open?"Finding apps for selected files…":"Preparing selected files…");
        final long token=revision;CancellationSignal signal=new CancellationSignal();cancellation=signal;
        option("Cancel",this::browse);
        work=worker.submit(()->{
            try{
                Intent request=FileBatchOps.share(ctx,items,signal);
                post(()->{
                    if(closed||token!=revision)return;
                    try{
                        // Native EdgeSwitch share picker retains exact read-only URIs,
                        // compatible/frozen targets and normal/floating/split actions.
                        ctx.startActivity(request.setClass(ctx,FileBatchShareActivity.class).putExtra(FileBatchShareActivity.OPEN_MULTIPLE,open).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        host.externalOpened();
                    }catch(RuntimeException unavailable){status.setText("Couldn’t open the file share chooser");}
                });
            }catch(android.os.OperationCanceledException canceled){}
            catch(Exception failure){post(()->{if(!closed&&token==revision)status.setText(error(failure));});}
        });
    }
    private void selectedDetails(List<FileFavorites.Favorite> items){
        if(items.size()>FileBatchOps.MAX_WORK){status.setText("Select fewer than "+(FileBatchOps.MAX_WORK+1)+" items for detailed metadata.");return;}
        showDetail(MENU,"Details · "+items.size()+" selected");
        final long token=revision;CancellationSignal signal=new CancellationSignal();cancellation=signal;
        option("Back to files",this::browse);
        work=worker.submit(()->{
            int files=0,dirs=0,missing=0,unknown=0;long bytes=0;StringBuilder lines=new StringBuilder();
            try {
                for(int i=0;i<items.size();i++){
                    signal.throwIfCanceled();FileFavorites.Favorite item=items.get(i);
                    if(item.directory)dirs++;else files++;
                    try{
                        FilesCatalog.Entry live=FileBatchOps.live(ctx,item,signal).entry;
                        if(!live.directory){if(live.size<0)unknown++;else bytes=Long.MAX_VALUE-bytes<live.size?Long.MAX_VALUE:bytes+live.size;}
                        if(i<50){lines.append("\n\n").append(live.name).append("\n").append(FilesFolders.title(item.tree));
                            if(SharedFiles.own(item.tree))lines.append(" / ").append(android.provider.DocumentsContract.getDocumentId(item.uri));
                            lines.append("\n").append(live.directory?"Folder":live.mime+(live.size<0?"":" · "+android.text.format.Formatter.formatFileSize(ctx,live.size)));
                            if(live.modified>0)lines.append("\nModified: ").append(DateFormat.getDateTimeInstance().format(new Date(live.modified)));}
                    }catch(android.os.OperationCanceledException canceled){throw canceled;}
                    catch(Exception unavailable){missing++;if(i<50)lines.append("\n\n").append(item.name).append(" · Unavailable");}
                }
                final String report=counts(dirs,files)+"\nKnown selected file sizes: "+android.text.format.Formatter.formatFileSize(ctx,bytes)
                        +(dirs>0?" (excludes folder contents)":"")+(unknown>0?"\nUnknown file sizes: "+unknown:"")+(missing>0?"\nUnavailable: "+missing:"")
                        +lines+(items.size()>50?"\n\nShowing the first 50 item details.":"");
                post(()->{if(!closed&&token==revision){detailContent.removeAllViews();info(report);option(backLabel(),this::browse);}});
            }catch(android.os.OperationCanceledException canceled){}
        });
    }
    private void copySelectedNames(List<FileFavorites.Favorite> items){
        StringBuilder text=new StringBuilder();for(FileFavorites.Favorite item:items){
            String line=SharedFiles.own(item.tree)?FilesFolders.title(item.tree)+" / "+android.provider.DocumentsContract.getDocumentId(item.uri):FilesFolders.title(item.tree)+" / "+item.name;
            if(text.length()+line.length()>64000){status.setText("Selection too large to copy to clipboard; select fewer items.");return;}
            if(text.length()>0)text.append('\n');text.append(line);
        }
        android.content.ClipboardManager clipboard=ctx.getSystemService(android.content.ClipboardManager.class);
        if(clipboard!=null){clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Selected file locations",text));status.setText("Copied "+items.size()+" locations");}
    }
    private void confirmDelete(List<FileFavorites.Favorite> items){
        showDetail(MENU,"Permanently delete "+items.size()+" selected items?");info(summary(items));
        info("Files are permanently deleted. Selected folders include their contents. This cannot be undone. Storage permissions and protected paths are checked again before deletion.");
        option("Delete permanently",()->{
            // Children first for explicitly selected descendants. Never reach outside a chosen root.
            List<FileFavorites.Favorite> ordered=new ArrayList<>(items);
            ordered.sort((a,b)->Integer.compare(b.uri.toString().length(),a.uri.toString().length()));
            batch(ordered,"Deleting",true,(item,signal)->{
                FileBatchOps.delete(ctx,item,signal);
                FileFavorites.remove(ctx,item);FileRecents.remove(ctx,new FileRecents.Recent(item,0));
            });
        });option("Cancel",this::browse);
    }
    private EditText nameEditor(String initial){
        EditText name=new EditText(ctx);name.setSingleLine(true);name.setTextSize(15);name.setTextColor(colors.text);name.setText(initial);name.setContentDescription("File name");name.setSelectAllOnFocus(true);
        detailContent.addView(name,new LayoutParams(-1,dp(48)));return name;
    }
    private void renameSelected(FileFavorites.Favorite item){
        showDetail(MENU,"Rename · "+item.name);EditText name=nameEditor(item.name);
        option("Rename",()->{
            String value=name.getText().toString();if(!FileBatchOps.validName(value)){status.setText("Enter a valid non-empty file name");return;}
            batch(java.util.Collections.singletonList(item),"Renaming",true,(doc,signal)->{
                Uri renamed=FileBatchOps.rename(ctx,doc,value,signal);
                FileFavorites.relocate(ctx,doc,new FileFavorites.Favorite(doc.tree,renamed,value,doc.directory));
                FileRecents.relocate(ctx,doc,new FileFavorites.Favorite(doc.tree,renamed,value,doc.directory));
            });
        });option("Cancel",this::browse);
    }
    private void archiveSelected(List<FileFavorites.Favorite> items){
        if(items.size()>FileBatchOps.MAX_WORK){status.setText("Select at most "+FileBatchOps.MAX_WORK+" items per archive.");return;}
        Uri destTree=tree,dir=currentDirectory();String path=destinationLabel();
        if(dir==null)return;
        showDetail(MENU,"Create ZIP of "+items.size()+" selected items");info(summary(items));info("Destination: "+path+". Existing files are never overwritten.");
        EditText name=nameEditor("Archive-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",java.util.Locale.ROOT).format(new Date())+".zip");
        option("Create ZIP",()->{
            String value=name.getText().toString().trim();if(!value.toLowerCase(java.util.Locale.ROOT).endsWith(".zip"))value+=".zip";
            if(!FileBatchOps.validName(value)){status.setText("Enter a valid ZIP name");return;}
            final String zipName=value;cached=null;rowDetails.discard();
            showDetail(MENU,"Creating ZIP…");CancellationSignal signal=new CancellationSignal();cancellation=signal;final long token=revision;
            option("Cancel operation",()->{signal.cancel();status.setText("Canceling ZIP…");});
            work=worker.submit(()->{
                String result;try{result="ZIP created: "+FileBatchOps.archive(ctx,items,destTree,dir,zipName,signal,(documents,bytes)->post(()->{
                    if(!closed&&token==revision&&!signal.isCanceled())status.setText("Creating ZIP · "+documents+" items · "+android.text.format.Formatter.formatShortFileSize(ctx,bytes));
                }));}
                catch(android.os.OperationCanceledException canceled){result="ZIP canceled; incomplete archive discarded.";}
                catch(Exception failure){result="ZIP not created: "+error(failure);}
                final String message=result;post(()->{if(!closed&&token==revision){detailContent.removeAllViews();status.setText(message);option(backLabel(),this::browse);}});
            });
        });option("Cancel",this::browse);
    }
    private void stageTransfer(List<FileFavorites.Favorite> items,boolean move){
        if(items.size()>FileBatchOps.MAX_WORK){status.setText("Select at most "+FileBatchOps.MAX_WORK+" items per transfer.");return;}
        pendingTransfer=new ArrayList<>(items);pendingMove=move;favorites=false;recents=false;openedHistory=false;browse();
        Toast.makeText(ctx,"Navigate to a shared-storage destination folder, then tap Paste",Toast.LENGTH_LONG).show();
    }
    private void pasteTransfer(){
        if(pendingTransfer.isEmpty()||!SharedFiles.own(tree)||favorites||recents||currentDirectory()==null)return;
        List<FileFavorites.Favorite> items=new ArrayList<>(pendingTransfer);boolean move=pendingMove;Uri destTree=tree,dir=currentDirectory();
        showDetail(MENU,(move?"Move":"Copy")+" "+items.size()+" selected items?");info(summary(items));info("Destination: "+destinationLabel()+". Existing items are never overwritten."+(move?" Move is supported within the same storage volume.":""));
        option(move?"Move here":"Copy here",()->{
            pendingTransfer=java.util.Collections.emptyList();
            batch(items,move?"Moving":"Copying",true,(item,signal)->{
                Uri result=FileBatchOps.transfer(ctx,item,destTree,dir,move,signal);
                if(move){FileFavorites.Favorite relocated=new FileFavorites.Favorite(destTree,result,item.name,item.directory);FileFavorites.relocate(ctx,item,relocated);FileRecents.relocate(ctx,item,relocated);}
            });
        });option("Cancel",this::browse);
    }
    private static String error(Exception failure){
        String msg=failure.getMessage();return msg==null||msg.trim().isEmpty()?"Storage or provider denied the operation":msg.length()>250?msg.substring(0,250):msg;
    }
    private interface Operation {void apply(FileFavorites.Favorite item,CancellationSignal signal)throws Exception;}
    private void batch(List<FileFavorites.Favorite> items,String title,boolean changesFiles,Operation operation){
        if(items.size()>FileBatchOps.MAX_WORK){status.setText("Select at most "+FileBatchOps.MAX_WORK+" items per operation.");return;}
        if(changesFiles){cached=null;rowDetails.discard();}
        showDetail(MENU,title+" 0 / "+items.size());final long token=revision;CancellationSignal signal=new CancellationSignal();cancellation=signal;
        option("Cancel operation",()->{signal.cancel();status.setText("Canceling…");});
        work=worker.submit(()->{
            int done=0,failed=0,processed=0;boolean canceled=false;StringBuilder failures=new StringBuilder();
            for(FileFavorites.Favorite item:items){
                try{signal.throwIfCanceled();operation.apply(item,signal);done++;}
                catch(android.os.OperationCanceledException stop){canceled=true;break;}
                catch(Exception e){failed++;if(failed<=8)failures.append("\n• ").append(item.name).append(": ").append(error(e));}
                processed++;if(processed%20==0||processed==items.size()){
                    final int n=processed;post(()->{if(!closed&&token==revision&&!signal.isCanceled())status.setText(title+" "+n+" / "+items.size());});
                }
            }
            final String report=title+" finished: "+done+" succeeded, "+failed+" failed"+(canceled?", canceled after "+processed+" items":"")
                    +(canceled||failed>0&&changesFiles?". A failed or interrupted folder operation may be partial; refresh to check files.":".")+failures;
            post(()->{if(!closed&&token==revision){detailContent.removeAllViews();status.setText(title+" results");info(report);option(backLabel(),this::browse);}});
        });
    }
    private void recentActions(FileRecents.Recent item){
        showDetail(MENU,item.document.name);
        option(item.document.directory?"Open folder":"Open with",()->openRecent(item,!item.document.directory));
        if(item.history)option("Remove from opened history",()->{FileRecents.remove(ctx,item);browse();});
        option("Back to recents",this::browse);
    }
    private void openRecent(FileRecents.Recent item,boolean forceChooser) {
        showDetail(MENU,"Opening recent item…");
        final long token=revision;
        final CancellationSignal signal=new CancellationSignal();cancellation=signal;
        work=worker.submit(()->{
            try {
                FilesCatalog.Entry entry=FileRecents.resolve(ctx,item,signal);
                post(()->{
                    if(closed||token!=revision)return;
                    if(entry==null){
                        status.setText("This recent item is no longer available.");
                        if(item.history)option("Remove from opened history",()->{FileRecents.remove(ctx,item);browse();});
                        option("Back to recents",this::browse);return;
                    }
                    if(!item.document.tree.equals(tree))switchStorage(item.document.tree,FilesFolders.title(item.document.tree));
                    if(entry.directory){
                        // Navigate into the exact folder; unlike a file preview, leave Recents.
                        while(folders.size()>1){folders.remove(folders.size()-1);names.remove(names.size()-1);}
                        recents=false;openedHistory=false;
                    }else {recents=true;openedHistory=item.history;}
                    favorites=false;
                    openEntry(entry,forceChooser);
                });
            }catch(android.os.OperationCanceledException canceled){/* Closed or changed page. */}
        });
    }

    private void openFavorite(FileFavorites.Favorite favorite,boolean forceChooser) {
        showDetail(MENU,"Opening favorite…");
        if(!FilesFolders.allowed(ctx,favorite.tree)) {
            status.setText(SharedFiles.own(favorite.tree)?"This storage is disconnected or not authorized."
                    :"Choose the original folder to open this favorite: "+FilesFolders.title(favorite.tree));
            if(SharedFiles.own(favorite.tree))option("Storage",this::storage);
            else option("Choose folder",host::pickFolder);
            option("Back to favorites",this::browse);
            return;
        }
        final long token=revision;
        final Uri selected=favorite.tree;
        final CancellationSignal signal=new CancellationSignal();
        cancellation=signal;
        work=worker.submit(()->{
            try {
                FilesCatalog.Entry entry=FileFavorites.resolve(ctx,selected,favorite,signal);
                post(()->{
                    if(closed||token!=revision)return;
                    if(entry==null) {
                        status.setText("This favorite is no longer available.");
                        option("Remove favorite",()->removeFavorite(favorite));
                        option("Back to favorites",this::browse);
                        return;
                    }
                    if(entry.directory) {
                        if(!selected.equals(tree)) switchStorage(selected,FilesFolders.title(selected));
                        favorites=false;
                        while(folders.size()>1){folders.remove(folders.size()-1);names.remove(names.size()-1);}
                    } else if(!selected.equals(tree)) {
                        switchStorage(selected,FilesFolders.title(selected));
                        favorites=true;
                    }
                    openEntry(entry,forceChooser);
                });
            } catch(android.os.OperationCanceledException canceled) { /* Closed or changed page. */ }
        });
    }

    private void openEntry(FilesCatalog.Entry entry,boolean forceChooser) {
        if(entry.directory) {
            if(folders.size()>=100) {status.setText("Choose this folder directly to browse deeper.");return;}
            if(folders.contains(entry.uri)) {
                int index=folders.indexOf(entry.uri);
                while(folders.size()>index+1) {folders.remove(folders.size()-1);names.remove(names.size()-1);}
            } else {
                folders.add(entry.uri);names.add(entry.name);
            }
            term="";field.setText("");browse();return;
        }
        showDetail(CHOOSER,entry.name);
        final long token=revision;
        work=worker.submit(()->{
            FilesOpener.File file=FilesOpener.inspect(ctx,entry.uri,entry.name,entry.mime);
            List<FilesOpener.Choice> candidates=file==null?java.util.Collections.emptyList():FilesOpener.choices(ctx,file);
            post(()->{
                if(closed||token!=revision)return;
                if(file==null){status.setText("This file isn’t available.");option(backLabel(),this::browse);return;}
                if(forceChooser){choices(file,candidates);return;}
                FilesOpener.Choice saved=FilesOpener.remembered(ctx,file,candidates);
                if(saved!=null) {
                    if(saved.isPreview()) { preview(file);return; }
                    if(saved.disabled){choices(file,candidates);return;}
                    if(FilesOpener.launch(ctx,file,saved)) {host.externalOpened();return;}
                    FilesOpener.forget(ctx,file);
                }
                if(file.preview) preview(file);
                else choices(file,candidates);
            });
        });
    }
    private void choose(FilesOpener.File file){choose(file,false);}
    private void choose(FilesOpener.File file,boolean remember){
        showDetail(CHOOSER,"Finding apps for "+file.title);
        final long token=revision;
        work=worker.submit(()->{
            List<FilesOpener.Choice> candidates=FilesOpener.choices(ctx,file);
            post(()->{if(!closed&&token==revision)choices(file,candidates,remember);});
        });
    }
    private void choices(FilesOpener.File file,List<FilesOpener.Choice> candidates){choices(file,candidates,false);}
    private void choices(FilesOpener.File file,List<FilesOpener.Choice> candidates,boolean remember) {
        choices(file,candidates,remember,false,"");
    }
    private void choices(FilesOpener.File file,List<FilesOpener.Choice> candidates,boolean remember,boolean showBroad,String query) {
        if(fileWindows==null)fileWindows=new ChooserWindows(ctx);else fileWindows.clearRows();
        showDetail(CHOOSER,"Open with · "+file.title);
        openFile=file;
        Ui.place(ctx,detailContent,fileWindows.status(colors),4);
        CheckBox keep=new CheckBox(ctx);
        chooserRemember=keep;
        keep.setChecked(remember);
        keep.setTextColor(colors.text);
        keep.setText("Remember for this type");
        if(!candidates.isEmpty()&&file.key!=null) detailContent.addView(keep,new LayoutParams(-1,-2));
        FilesOpener.Choice saved=FilesOpener.remembered(ctx,file,candidates);
        if(saved!=null)Ui.place(ctx,detailContent,Ui.label(ctx,"Default: "+saved.label,13,colors.sub),5);
        TextView clear=action("Clear default for this type",()->{
            FilesOpener.forget(ctx,file); choices(file,candidates,keep.isChecked(),showBroad,chooserEditor.getText().toString());
        });
        clear.setEnabled(saved!=null);
        if(!clear.isEnabled())clear.setAlpha(.62f);
        Ui.place(ctx,detailContent,clear,5);
        if(candidates.stream().anyMatch(choice->choice.match<2))
            option(showBroad?"Hide unverified matches":"Show unverified matches",
                    ()->choices(file,candidates,keep.isChecked(),!showBroad,chooserEditor.getText().toString()));
        PickerAppSearch appSearch=new PickerAppSearch(detailContent,colors,query,q->{},
                "No installed app specifically declares support for this file.");
        chooserEditor=appSearch.editor();
        for(FilesOpener.Choice choice:candidates) {
            if(choice.match<2&&!showBroad)continue;
            View row=PickerViews.appRow(ctx,colors,choice.component,choice.label,
                    choice.explanation(),choice.disabled,()->{
                        boolean save=keep.isChecked()&&choice.match>=2;
                        if(choice.isPreview()) preview(file,save?choice:null);
                        else if(choice.disabled) enableAndOpen(file,choice,save);
                        else if(FilesOpener.launch(ctx,file,choice)) {
                            if(save) FilesOpener.remember(ctx,file,choice);
                            host.externalOpened();
                        } else status.setText("That app isn’t available for this file.");
                    });
            if(!choice.isPreview())row=fileWindows.row(row,colors,choice.component,choice.label,true,mode->{
                boolean save=keep.isChecked()&&choice.match>=2;
                if(choice.disabled)enableAndOpen(file,choice,save,mode);
                else if(!finishOpen(file,choice,save,mode))status.setText("That app or window is unavailable for this file.");
            });
            Ui.place(ctx,detailContent,row,5);
            appSearch.add(row,choice.label,choice.component,choice.explanation(),null);
        }
        appSearch.finish();
        option(backLabel(),this::browse);
    }
    private void enableAndOpen(FilesOpener.File file,FilesOpener.Choice choice,boolean remember){enableAndOpen(file,choice,remember,ChooserWindows.NORMAL);}
    private void enableAndOpen(FilesOpener.File file,FilesOpener.Choice choice,boolean remember,int mode) {
        showDetail(CHOOSER,"Enabling "+choice.label+"…");
        final long token=revision;
        final String pkg=choice.component.getPackageName();
        option("Cancel",this::browse);
        if(ShizukuEnable.automaticAllowed(ctx)) {
            fileEnable=new ShizukuEnable(ctx,pkg,ok->{
                fileEnable=null;
                if(closed||token!=revision)return;
                if(finishOpen(file,choice,remember,mode))return;
                tryRoot(file,choice,remember,token,mode);
            });
            fileEnable.start();
        } else tryRoot(file,choice,remember,token,mode);
    }
    private void tryRoot(FilesOpener.File file,FilesOpener.Choice choice,boolean remember,long token,int mode) {
        if(!Ui.prefs(ctx).getBoolean(AppLaunch.ROOT_OPT_IN,false)) {
            enableOptions(file,choice,remember,mode);
            return;
        }
        status.setText("Waiting for the root manager…");
        work=worker.submit(()->{
            Process process=null;
            try {
                String[] command=EnableCommand.forPackage(choice.component.getPackageName(),android.os.Process.myUid());
                process=new ProcessBuilder(command).redirectErrorStream(true).start();
                process.waitFor(30,java.util.concurrent.TimeUnit.SECONDS);
            } catch(InterruptedException cancelled) {Thread.currentThread().interrupt();return;}
            catch(java.io.IOException|RuntimeException ignored){}
            finally {if(process!=null)process.destroyForcibly();}
            AccessibilityKeepAlive.packageChanged(ctx,choice.component.getPackageName());
            post(()->{
                if(closed||token!=revision)return;
                if(!finishOpen(file,choice,remember,mode)) enableOptions(file,choice,remember,mode);
            });
        });
    }
    private boolean finishOpen(FilesOpener.File file,FilesOpener.Choice choice,boolean remember,int mode) {
        if(mode!=ChooserWindows.NORMAL&&SearchAction.frozen(ctx,choice.component.getPackageName()))return false;
        if(mode!=ChooserWindows.NORMAL)return fileWindows!=null&&fileWindows.open(mode,choice.component,options->FilesOpener.launchWindow(ctx,file,choice,options),()->{if(remember)FilesOpener.remember(ctx,file,choice);host.externalOpened();});
        if(!FilesOpener.launch(ctx,file,choice))return false;
        if(remember)FilesOpener.remember(ctx,file,choice);
        host.externalOpened();
        return true;
    }
    private void enableOptions(FilesOpener.File file,FilesOpener.Choice choice,boolean remember,int mode){
        if(mode!=ChooserWindows.NORMAL){
            showDetail(CHOOSER,"Enable "+choice.label+" before opening a window");
            option("Enable app in Android Settings",()->{try{ctx.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+choice.component.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));host.externalOpened();}catch(RuntimeException unavailable){status.setText("Android settings unavailable.");}});
            option(backLabel(),this::browse);return;
        }
        showDetail(CHOOSER,choice.label+" needs permission to be enabled");
        option("Enable and open file",()->{
            try {
                ctx.startActivity(EnableActivity.forFile(ctx,file,choice,remember));
                host.externalOpened();
            } catch(RuntimeException blocked){status.setText("Couldn’t open Android’s enable options.");}
        });
        option(backLabel(),this::browse);
    }
    private void preview(FilesOpener.File file){preview(file,null);}
    private void preview(FilesOpener.File file,FilesOpener.Choice remember) {
        showDetail(PREVIEW,"Read only · "+file.title);
        openFile=file;
        LinearLayout buttons=row();
        add(buttons,backLabel(),this::browse);
        add(buttons,"Open with",()->choose(file));
        detailContent.addView(buttons);
        TextView text=Ui.label(ctx,"Opening preview…",14,colors.text);
        text.setTextIsSelectable(true);
        if(!file.markdown)text.setTypeface(Typeface.MONOSPACE);
        text.setPadding(dp(6),dp(8),dp(6),dp(12));
        detailContent.addView(text,new LayoutParams(-1,-2));
        final long token=revision;
        final CancellationSignal signal=new CancellationSignal();
        cancellation=signal;
        work=worker.submit(()->{
            try {
                if(FileOpenPolicy.image(file.mime)) {
                    Bitmap bitmap=FilesOpener.readImage(ctx,file,signal);
                    post(()->{
                        if(closed||token!=revision||openFile!=file){bitmap.recycle();return;}
                        detailContent.removeView(text);
                        ImageView image=new ImageView(ctx);
                        image.setAdjustViewBounds(true);
                        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        image.setMaxHeight(dp(640));
                        image.setContentDescription("Image preview");
                        image.setImageBitmap(bitmap);
                        detailContent.addView(image,new LayoutParams(-1,-2));
                        FileRecents.record(ctx,file);
                        if(remember!=null)FilesOpener.remember(ctx,file,remember);
                    });
                } else {
                    FileOpenPolicy.Preview result=FilesOpener.read(ctx,file,signal);
                    CharSequence value=file.markdown?styledMarkdown(result.text):result.text;
                    post(()->{
                        if(closed||token!=revision||openFile!=file)return;
                        text.setText(value);
                        FileRecents.record(ctx,file);
                        if(remember!=null)FilesOpener.remember(ctx,file,remember);
                        if(result.truncated)status.append(" · Preview shortened");
                    });
                }
            } catch(Exception unavailable) {
                post(()->{if(!closed&&token==revision)text.setText("Couldn’t preview this file. Try Open with.");});
            }
        });
    }

    private CharSequence styledMarkdown(String source) {
        MarkdownPreview.Document document=MarkdownPreview.render(source);
        SpannableString display=new SpannableString(document.text);
        for(MarkdownPreview.Range range:document.ranges) {
            if(range.style==MarkdownPreview.CODE)
                display.setSpan(new TypefaceSpan("monospace"),range.start,range.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            else if(range.style==MarkdownPreview.LIST)
                display.setSpan(new LeadingMarginSpan.Standard(dp(6),dp(20)),range.start,range.end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            else {
                float scale=Math.max(1.08f,1.85f-0.16f*(range.style-1));
                display.setSpan(new StyleSpan(Typeface.BOLD),range.start,range.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                display.setSpan(new RelativeSizeSpan(scale),range.start,range.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return display;
    }
    private static String kindLabel(FilesCatalog.Kind k) {
        switch(k){
            case ALL:return "All";case FOLDERS:return "Folders";case IMAGES:return "Images";
            case VIDEOS:return "Videos";case AUDIO:return "Audio";case DOCUMENTS:return "Documents";
            default:return "Other";
        }
    }
    private static String orderLabel(FilesCatalog.Order o) {
        return o==FilesCatalog.Order.NAME?"Name":o==FilesCatalog.Order.SIZE?"Size":"Modified";
    }
    private final class FileRows extends BaseAdapter {
        private List<FilesCatalog.Entry> items;
        private final DateFormat dates=DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.MEDIUM);
        FileRows(List<FilesCatalog.Entry> values){items=values;}
        void replace(List<FilesCatalog.Entry> values){items=values;notifyDataSetChanged();}
        @Override public int getCount(){return items.size();}
        @Override public FilesCatalog.Entry getItem(int i){return items.get(i);}
        @Override public boolean hasStableIds(){return true;}
        @Override public long getItemId(int i){
            String uri=getItem(i).uri.toString();long hash=0xcbf29ce484222325L;
            for(int k=0;k<uri.length();k++){hash^=uri.charAt(k);hash*=0x100000001b3L;}
            return hash==Long.MIN_VALUE?Long.MIN_VALUE+1:hash;
        }
        @Override public View getView(int i,View recycled,ViewGroup parent) {
            FileRow row=recycled instanceof FileRow?(FileRow)recycled:new FileRow();
            FilesCatalog.Entry e=getItem(i);
            StringBuilder line=new StringBuilder();
            if(e.directory)line.append("Folder");
            else if(e.size>=0) line.append(android.text.format.Formatter.formatShortFileSize(ctx,e.size));
            if(e.modified>0) {if(line.length()>0)line.append(" · ");line.append(dates.format(new Date(e.modified)));}
            if(!term.isEmpty()&&!e.path.isEmpty()){if(line.length()>0)line.append(" · ");line.append(e.path);}
            row.bind(tree,e,FileFavorites.from(tree,e),(e.directory?"▸  ":"")+e.name,line.toString(),null);
            return row;
        }
    }
    private final class RecentRows extends BaseAdapter {
        private final List<FileRecents.Recent> saved;
        private final DateFormat dates=DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.MEDIUM);
        RecentRows(List<FileRecents.Recent> saved){this.saved=saved;}
        @Override public int getCount(){return saved.size();}
        @Override public FileRecents.Recent getItem(int i){return saved.get(i);}
        @Override public long getItemId(int i){return i;}
        @Override public View getView(int i,View recycled,ViewGroup parent){
            FileRow row=recycled instanceof FileRow?(FileRow)recycled:new FileRow();
            FileRecents.Recent item=getItem(i);
            String section=recentSection(item.opened);
            if(i>0&&section.equals(recentSection(saved.get(i-1).opened)))section=null;
            FilesCatalog.Entry entry=item.entry;
            if(entry==null)entry=new FilesCatalog.Entry(item.document.uri,item.document.name,item.document.directory?android.provider.DocumentsContract.Document.MIME_TYPE_DIR:FilesCatalog.concreteMime(item.document.name,null),item.path,-1,item.opened,item.document.directory);
            String secondary=dates.format(new Date(item.opened))+" · "+FilesFolders.title(item.document.tree)
                    +(item.path.isEmpty()?"":" / "+item.path)+(item.document.directory?" · Folder":"");
            if(!item.document.directory&&entry.size>=0)secondary=android.text.format.Formatter.formatShortFileSize(ctx,entry.size)+" · "+secondary;
            row.bind(item.document.tree,entry,item.document,(item.document.directory?"▸  ":"")+item.document.name,secondary,section);
            return row;
        }
    }
    private String recentSection(long time){
        java.util.Calendar day=java.util.Calendar.getInstance();
        day.set(java.util.Calendar.HOUR_OF_DAY,0);day.set(java.util.Calendar.MINUTE,0);
        day.set(java.util.Calendar.SECOND,0);day.set(java.util.Calendar.MILLISECOND,0);
        if(time>=day.getTimeInMillis())return "Today";
        java.util.Calendar week=(java.util.Calendar)day.clone();
        int daysFromWeekStart=(week.get(java.util.Calendar.DAY_OF_WEEK)-week.getFirstDayOfWeek()+7)%7;
        week.add(java.util.Calendar.DAY_OF_YEAR,-daysFromWeekStart);
        if(time>=week.getTimeInMillis())return "This week";
        day.set(java.util.Calendar.DAY_OF_MONTH,1);
        if(time>=day.getTimeInMillis())return "This month";
        return new java.text.SimpleDateFormat("MMMM yyyy",java.util.Locale.getDefault()).format(new Date(time));
    }
    private final class FavoriteRows extends BaseAdapter {
        private final List<FileFavorites.Favorite> saved;
        FavoriteRows(List<FileFavorites.Favorite> saved) {this.saved=saved;}
        @Override public int getCount(){return saved.size();}
        @Override public FileFavorites.Favorite getItem(int i){return saved.get(i);}
        @Override public long getItemId(int i){return i;}
        @Override public View getView(int i,View recycled,ViewGroup parent) {
            FileRow row=recycled instanceof FileRow?(FileRow)recycled:new FileRow();
            FileFavorites.Favorite item=getItem(i);
            boolean selected=FilesFolders.allowed(ctx,item.tree);
            FilesCatalog.Entry entry=new FilesCatalog.Entry(item.uri,item.name,item.directory?android.provider.DocumentsContract.Document.MIME_TYPE_DIR:FilesCatalog.concreteMime(item.name,null),"",-1,-1,item.directory);
            row.bind(selected?item.tree:null,entry,item,(item.directory?"▸  ":"")+item.name,
                    (item.directory?"Folder":"File")+" · "+FilesFolders.title(item.tree)+(selected?"":" · Storage unavailable"),null);
            return row;
        }
    }
    private final class FileRow extends LinearLayout {
        final TextView name,meta,group;
        final ImageView icon;
        final CheckBox checkbox;
        private FileFavorites.Favorite item;
        private CancellationSignal signal;
        private Future<?> job;
        private String key,base;
        FileRow(){
            super(ctx);setOrientation(VERTICAL);setPadding(dp(5),dp(3),dp(5),dp(3));
            group=Ui.label(ctx,"",13,colors.accent);group.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            group.setPadding(dp(5),dp(9),0,dp(3));group.setVisibility(GONE);addView(group,new LayoutParams(-1,-2));
            LinearLayout line=new LinearLayout(ctx);line.setGravity(Gravity.CENTER_VERTICAL);
            line.setMinimumHeight(dp(56));line.setPadding(dp(7),dp(5),dp(7),dp(5));
            checkbox=new CheckBox(ctx);checkbox.setFocusable(false);checkbox.setFocusableInTouchMode(false);checkbox.setPadding(0,0,0,0);
            checkbox.setOnClickListener(v->toggleSelection(item));tintSelectionCheck(checkbox);line.addView(checkbox,new LayoutParams(dp(44),dp(48)));
            icon=new ImageView(ctx);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LayoutParams image=new LayoutParams(dp(44),dp(44));image.setMarginEnd(dp(11));line.addView(icon,image);
            LinearLayout labels=new LinearLayout(ctx);labels.setOrientation(VERTICAL);labels.setGravity(Gravity.CENTER_VERTICAL);
            name=Ui.label(ctx,"",15,colors.text);name.setSingleLine(false);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            meta=Ui.label(ctx,"",12,colors.sub);meta.setSingleLine(false);meta.setMaxLines(2);meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(name,new LayoutParams(-1,-2));labels.addView(meta,new LayoutParams(-1,-2));
            line.addView(labels,new LayoutParams(0,-2,1));addView(line,new LayoutParams(-1,-2));
        }
        void bind(Uri rowTree,FilesCatalog.Entry entry,FileFavorites.Favorite item,String title,String secondary,String section){
            cancelDecoration();this.item=item;updateCheck();
            key=FileRowDetails.key(entry);base=secondary;
            group.setText(section);group.setVisibility(section==null?GONE:VISIBLE);
            name.setText(title);meta.setText(secondary);meta.setVisibility(secondary.isEmpty()?GONE:VISIBLE);
            icon.setContentDescription(null);
            icon.setImageDrawable(FileRowDetails.glyph(ctx,entry.directory,entry.name,entry.mime));
            if(rowTree==null||!FileRowDetails.wants(entry)||closed)return;
            FileRowDetails.Result already=rowDetails.cached(key);
            if(already!=null){apply(already);return;}
            CancellationSignal task=new CancellationSignal();signal=task;rowSignals.add(task);
            String expected=key;
            try{
                job=rowWorker.submit(()->{
                    FileRowDetails.Result result=null;
                    try{result=rowDetails.load(rowTree,entry,task);}catch(android.os.OperationCanceledException ignored){}
                    catch(RuntimeException unavailable){}
                    final FileRowDetails.Result ready=result;
                    post(()->{
                        rowSignals.remove(task);
                        if(!closed&&signal==task&&!task.isCanceled()&&expected.equals(key)&&ready!=null)apply(ready);
                    });
                });
            }catch(java.util.concurrent.RejectedExecutionException busy){rowSignals.remove(task);task.cancel();signal=null;}
        }
        void updateCheck(){
            boolean checked=item!=null&&selection.contains(item.uri);checkbox.setChecked(checked);
            checkbox.setContentDescription((checked?"Deselect ":"Select ")+(item==null?"file":item.name));
        }
        private void apply(FileRowDetails.Result result){
            if(result.icon!=null){icon.setImageBitmap(result.icon);icon.setContentDescription(name.getText()+" thumbnail");}
            if(result.count!=null){
                String line=base;
                if(line.equals("Folder"))line="";
                else if(line.startsWith("Folder · "))line=line.substring(9);
                else if(line.endsWith(" · Folder"))line=line.substring(0,line.length()-9);
                meta.setText(result.count+(line.isEmpty()?"":" · "+line));meta.setVisibility(VISIBLE);
            }
        }
        private void cancelDecoration(){
            if(signal!=null){signal.cancel();rowSignals.remove(signal);signal=null;}
            if(job!=null){job.cancel(true);if(job instanceof Runnable)rowWorker.remove((Runnable)job);job=null;}
        }
        @Override protected void onDetachedFromWindow(){cancelDecoration();super.onDetachedFromWindow();}
    }
}

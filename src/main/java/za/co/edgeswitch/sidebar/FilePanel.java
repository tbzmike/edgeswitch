package za.co.edgeswitch.sidebar;

import android.content.Context;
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
    private final ArrayList<Uri> folders=new ArrayList<>();
    private final ArrayList<String> names=new ArrayList<>();
    private Future<?> work;
    private ShizukuEnable fileEnable;
    private CancellationSignal cancellation;
    private long revision;
    private boolean closed;
    private Uri tree;
    private String term="";
    private FilesCatalog.Kind kind=FilesCatalog.Kind.ALL;
    private FilesCatalog.Order order=FilesCatalog.Order.NAME;
    private boolean ascending=true,favorites,recents,openedHistory,checkingSavedFolder;
    private final LinearLayout controls;
    private final ListView list;
    private final UndoBanner favoriteUndo;
    private final ScrollView detail;
    private final LinearLayout detailContent;
    private final EditText field;
    private EditText chooserEditor;
    private final TextView location,status,type,sort,direction,favoritesButton,recentsButton,historyMode,clearRecents;
    private int view=BROWSER;
    private FilesOpener.File openFile;
    private CheckBox chooserRemember;
    private Uri cacheDir;
    private String cacheTerm;
    private FilesCatalog.Result cached;

    FilePanel(Context c,Ui.Palette colors,Host host,boolean full,Bundle state) {
        super(c);ctx=c;this.colors=colors;this.host=host;
        setOrientation(VERTICAL);
        Bundle saved=FilesViewMemory.load(c);
        Uri wanted=Uri.parse((state==null?saved:state).getString("tree",""));
        Uri selected=FilesFolders.current(c);
        tree=wanted!=null&&(wanted.equals(selected)||SharedFiles.own(wanted))&&FilesFolders.allowed(c,wanted)
                ?wanted:SharedFiles.main(c);
        if(tree==null)tree=selected;
        if(tree!=null) {
            folders.add(rootOf(tree)); names.add(FilesFolders.title(tree));
        }
        restoreOptions(saved);
        restore(state==null?saved:state);
        checkingSavedFolder=state==null&&folders.size()>1;
        LinearLayout top=row();
        TextView folder=action("Storage",this::storage);
        top.addView(folder,new LayoutParams(0,buttonPixels(38),1));
        add(top,"Defaults",this::defaults);
        addView(top,new LayoutParams(-1,-2));
        if(!full) {
            LinearLayout windows=row();
            windows.addView(action("Full screen",()->host.fullscreen(state())),new LayoutParams(0,buttonPixels(38),1));
            LayoutParams floatParams=new LayoutParams(0,buttonPixels(38),1);floatParams.setMarginStart(dp(4));
            windows.addView(action("Floating window",()->host.floating(state())),floatParams);
            addView(windows,new LayoutParams(-1,-2));
        }
        controls=new LinearLayout(c);
        controls.setOrientation(VERTICAL);
        addView(controls,new LayoutParams(-1,-2));
        LinearLayout query=row();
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
        LinearLayout filtering=row();
        type=action("",this::types);
        sort=action("",this::sorts);
        direction=action("",()->{ascending=!ascending; browse();});
        filtering.addView(type,new LayoutParams(0,buttonPixels(38),1));
        filtering.addView(sort,new LayoutParams(0,buttonPixels(38),1));
        filtering.addView(direction,new LayoutParams(buttonPixels(49),buttonPixels(38)));
        controls.addView(filtering);
        LinearLayout path=row();
        TextView home=action("⌂",this::storageHome);
        home.setTextSize(20);
        home.setContentDescription("Storage home");
        home.setTooltipText("Storage home");
        path.addView(home,new LayoutParams(buttonPixels(38),buttonPixels(38)));
        add(path,"Up",this::navigateUp);
        favoritesButton=action("Favorites",()->{
            hideIme(); favorites=!favorites;recents=false;openedHistory=false;browse();
        });
        // Keep the breadcrumb free of wide controls on narrow or resized windows.
        recentsButton=action("Recents",()->{hideIme(); recents=!recents; favorites=false;openedHistory=false;browse();});
        historyMode=action("Opened history",()->{hideIme();openedHistory=!openedHistory;browse();});
        clearRecents=action("Clear history",()->{
            showDetail(MENU,"Clear opened-file history? Files are not deleted.");
            option("Clear recent history",()->{FileRecents.clear(ctx);browse();});
            option("Cancel",this::browse);
        });
        LinearLayout history=row();
        history.addView(favoritesButton,new LayoutParams(0,buttonPixels(38),1));
        LayoutParams recentParams=new LayoutParams(0,buttonPixels(38),1);recentParams.setMarginStart(dp(4));
        history.addView(recentsButton,recentParams);
        controls.addView(history,new LayoutParams(-1,-2));
        LinearLayout recentOptions=row();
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
            if(row instanceof FileRecents.Recent)openRecent((FileRecents.Recent)row,false);
            else if(row instanceof FileFavorites.Favorite)openFavorite((FileFavorites.Favorite)row,false);
            else if(row instanceof FilesCatalog.Entry)openEntry((FilesCatalog.Entry)row,false);
        });
        list.setOnItemLongClickListener((parent,v,pos,id)->{
            Object row=parent.getItemAtPosition(pos);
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
    EditText editor(){ return view==CHOOSER?chooserEditor:view==BROWSER&&!favorites&&!recents?field:null; }
    void refresh(){cached=null;browse();}
    boolean back() {
        if(view==PREVIEW || view==CHOOSER || view==MENU) { browse(); return true; }
        if(favorites||recents){favorites=false;recents=false;openedHistory=false;browse();return true;}
        if(!term.isEmpty()){ term="";field.setText("");browse();return true; }
        if(folders.size()>1){navigateUp();return true;}
        return false;
    }
    void close() {
        closed=true;
        cached=null;
        cancel();
        worker.shutdownNow();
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
        term=field.getText().toString().trim();
        hideIme(); browse();
    }
    private void storageHome(){
        hideIme();
        switchStorage(tree,FilesFolders.title(tree));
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
    private void cancel(){
        ++revision;
        if(cancellation!=null) { cancellation.cancel();cancellation=null; }
        if(work!=null) {work.cancel(true);work=null;}
        if(fileEnable!=null){fileEnable.close();fileEnable=null;}
    }
    private void browse() {
        if(closed)return;
        cancel();
        if(chooserEditor!=null)hideIme();
        view=BROWSER;openFile=null;chooserRemember=null;chooserEditor=null;
        favoriteUndo.setAvailable(true);
        controls.setVisibility(VISIBLE);
        detail.setVisibility(GONE);
        detailContent.removeAllViews();
        list.setVisibility(VISIBLE);
        list.setAdapter(null);
        type.setText("Type: "+kindLabel(kind));
        sort.setText("Sort: "+orderLabel(order));
        direction.setText(ascending?"↑":"↓");
        direction.setContentDescription(ascending?"Ascending; switch to descending":"Descending; switch to ascending");
        favoritesButton.setText(favorites?"Back to files":"Favorites");
        recentsButton.setText(recents?"Back to files":"Recents");
        controls.getChildAt(3).setVisibility(recents?VISIBLE:GONE);
        historyMode.setText(openedHistory?"Latest files & folders":"Opened history");
        clearRecents.setVisibility(recents&&openedHistory?VISIBLE:GONE);
        location.setText(recents?(openedHistory?"Opened history":"Latest files & folders"):favorites?"Favorites":String.join(" / ",names));
        controls.getChildAt(0).setVisibility(favorites||recents?GONE:VISIBLE);
        controls.getChildAt(1).setVisibility(favorites||recents?GONE:VISIBLE);
        if(recents){ browseRecents();return; }
        if(favorites){
            List<FileFavorites.Favorite> saved=FileFavorites.list(ctx);
            list.setAdapter(new FavoriteRows(saved));
            status.setText(saved.isEmpty()?"No favorites. Hold a file or folder to add one."
                    :saved.size()+(saved.size()==1?" favorite":" favorites"));
            return;
        }
        if(tree==null || folders.isEmpty() || !FilesFolders.allowed(ctx,tree)) {
            status.setText("Browse shared storage or grant access to a single folder.");
            showDetail(MENU,"Files");
            view=BROWSER;
            storageOptions();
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
                FilesCatalog.Result value=reuse!=null?reuse:SharedFiles.own(myTree)
                        ?SharedFiles.query(ctx,myTree,dir,q,signal)
                        :FilesCatalog.query(ctx,myTree,dir,q,FilesCatalog.Kind.ALL,FilesCatalog.Order.NAME,true,signal);
                List<FilesCatalog.Entry> shown=new ArrayList<>();
                for(FilesCatalog.Entry e:value.entries) {
                    signal.throwIfCanceled();
                    if(filter==FilesCatalog.Kind.ALL||e.kind==filter)shown.add(e);
                }
                shown.sort(FilesCatalog.comparator(sorting,asc));
                post(()->{
                    if(closed||token!=revision)return;
                    checkingSavedFolder=false;
                    cached=value;cacheDir=dir;cacheTerm=q;
                    FilesViewMemory.save(ctx,tree,folders,names,kind,order,ascending);
                    list.setAdapter(new FileRows(shown));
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

    private boolean isDocumentFolder(Uri uri,CancellationSignal signal) {
        String col=android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE;
        try(android.database.Cursor c=ctx.getContentResolver().query(uri,new String[]{col},null,signal)) {
            return c!=null&&c.moveToFirst()
                    && android.provider.DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(0));
        }
    }

    private void showDetail(int next,String caption) {
        cancel();hideIme();
        view=next;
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
    private void storage() {
        showDetail(MENU,"Storage");
        storageOptions();
    }

    private void storageOptions() {
        if(tree!=null)option("Storage home",this::storageHome);
        for(SharedFiles.Volume volume:SharedFiles.volumes(ctx).values())
            option(volume.title,()->{switchStorage(volume.tree(),volume.title);browse();});
        if(android.os.Build.VERSION.SDK_INT>=30&&!SharedFiles.permitted()) {
            TextView info=Ui.label(ctx,"Android’s All files access opens shared storage. EdgeSwitch only reads files and never browses private app folders.",14,colors.sub);
            detailContent.addView(info,new LayoutParams(-1,-2));
            option("Allow storage access",host::storagePermission);
        }
        Uri selected=FilesFolders.current(ctx);
        if(selected!=null)option("Selected folder: "+FilesFolders.title(selected),()->{
            switchStorage(selected,FilesFolders.title(selected));browse();
        });
        option("Choose folder",host::pickFolder);
        if(tree!=null)option(backLabel(),this::browse);
        else {
            option("Recents",()->{recents=true;openedHistory=false;favorites=false;browse();});
            if(!FileFavorites.list(ctx).isEmpty())option("Favorites",()->{favorites=true;recents=false;browse();});
        }
    }

    private void switchStorage(Uri newTree,String title) {
        tree=newTree;folders.clear();names.clear();cached=null;favorites=false;recents=false;openedHistory=false;
        if(newTree!=null){folders.add(rootOf(newTree));names.add(title);}
        checkingSavedFolder=false;
        term="";field.setText("");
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
                    list.setAdapter(new RecentRows(recent));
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
        showDetail(CHOOSER,"Open with · "+file.title);
        openFile=file;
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
            Ui.place(ctx,detailContent,row,5);
            appSearch.add(row,choice.label,choice.component,choice.explanation(),null);
        }
        appSearch.finish();
        option(backLabel(),this::browse);
    }
    private void enableAndOpen(FilesOpener.File file,FilesOpener.Choice choice,boolean remember) {
        showDetail(CHOOSER,"Enabling "+choice.label+"…");
        final long token=revision;
        final String pkg=choice.component.getPackageName();
        option("Cancel",this::browse);
        if(ShizukuEnable.automaticAllowed(ctx)) {
            fileEnable=new ShizukuEnable(ctx,pkg,ok->{
                fileEnable=null;
                if(closed||token!=revision)return;
                if(finishOpen(file,choice,remember))return;
                tryRoot(file,choice,remember,token);
            });
            fileEnable.start();
        } else tryRoot(file,choice,remember,token);
    }
    private void tryRoot(FilesOpener.File file,FilesOpener.Choice choice,boolean remember,long token) {
        if(!Ui.prefs(ctx).getBoolean(AppLaunch.ROOT_OPT_IN,false)) {
            enableOptions(file,choice,remember);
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
            post(()->{
                if(closed||token!=revision)return;
                if(!finishOpen(file,choice,remember)) enableOptions(file,choice,remember);
            });
        });
    }
    private boolean finishOpen(FilesOpener.File file,FilesOpener.Choice choice,boolean remember) {
        if(!FilesOpener.launch(ctx,file,choice))return false;
        if(remember)FilesOpener.remember(ctx,file,choice);
        host.externalOpened();
        return true;
    }
    private void enableOptions(FilesOpener.File file,FilesOpener.Choice choice,boolean remember){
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
        private final List<FilesCatalog.Entry> items;
        private final DateFormat dates=DateFormat.getDateInstance(DateFormat.SHORT);
        FileRows(List<FilesCatalog.Entry> values){items=values;}
        @Override public int getCount(){return items.size();}
        @Override public FilesCatalog.Entry getItem(int i){return items.get(i);}
        @Override public long getItemId(int i){return i;}
        @Override public View getView(int i,View recycled,ViewGroup parent) {
            FileRow row=recycled instanceof FileRow?(FileRow)recycled:new FileRow();
            FilesCatalog.Entry e=getItem(i);
            row.name.setText((e.directory?"▸  ":"")+e.name);
            StringBuilder line=new StringBuilder();
            if(e.directory)line.append("Folder");
            else if(e.size>=0) line.append(android.text.format.Formatter.formatShortFileSize(ctx,e.size));
            if(e.modified>0) {if(line.length()>0)line.append(" · ");line.append(dates.format(new Date(e.modified)));}
            if(!term.isEmpty()&&!e.path.isEmpty()){if(line.length()>0)line.append(" · ");line.append(e.path);}
            row.meta.setText(line);row.meta.setVisibility(line.length()==0?GONE:VISIBLE);
            return row;
        }
    }
    private final class RecentRows extends BaseAdapter {
        private final List<FileRecents.Recent> saved;
        private final DateFormat dates=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT);
        RecentRows(List<FileRecents.Recent> saved){this.saved=saved;}
        @Override public int getCount(){return saved.size();}
        @Override public FileRecents.Recent getItem(int i){return saved.get(i);}
        @Override public long getItemId(int i){return i;}
        @Override public View getView(int i,View recycled,ViewGroup parent){
            FileRow row=recycled instanceof FileRow?(FileRow)recycled:new FileRow();
            FileRecents.Recent item=getItem(i);
            row.name.setText((item.document.directory?"▸  ":"")+item.document.name);
            row.meta.setText((item.history?"Opened ":"Latest ")+dates.format(new Date(item.opened))+" · "+FilesFolders.title(item.document.tree)
                    +(item.path.isEmpty()?"":" / "+item.path)+(item.document.directory?" · Folder":""));
            row.meta.setVisibility(VISIBLE);
            return row;
        }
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
            row.name.setText((item.directory?"▸  ":"")+item.name);
            boolean selected=FilesFolders.allowed(ctx,item.tree);
            row.meta.setText((item.directory?"Folder":"File")+" · "+FilesFolders.title(item.tree)
                    +(selected?"":" · Storage unavailable"));
            row.meta.setVisibility(VISIBLE);
            return row;
        }
    }
    private final class FileRow extends LinearLayout {
        final TextView name,meta;
        FileRow(){
            super(ctx);setOrientation(VERTICAL);setPadding(dp(9),dp(6),dp(9),dp(6));setMinimumHeight(dp(44));
            name=Ui.label(ctx,"",14,colors.text);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            meta=Ui.label(ctx,"",11,colors.sub);meta.setSingleLine(true);meta.setEllipsize(android.text.TextUtils.TruncateAt.START);
            addView(name);addView(meta);
        }
    }
}

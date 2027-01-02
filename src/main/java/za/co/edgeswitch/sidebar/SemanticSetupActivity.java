package za.co.edgeswitch.sidebar;

import android.app.*;
import android.os.Bundle;
import android.content.Context;
import android.content.pm.PackageManager;
import android.widget.*;
import java.util.*;
import java.io.*;

public final class SemanticSetupActivity extends Activity {
    private TextView status,build,buildPhone,mode,clear,backgroundRefresh;private Switch enabled,phoneEnabled,tagsEnabled,masterEnabled;private Thread worker;private SemanticModels files;
    private boolean destroyed=false,rendering;
    private static boolean setupIndexing;
    static boolean indexing(){return setupIndexing;}
    private final Runnable refreshState=()->{if(!destroyed&&status!=null)render();};
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);files=new SemanticModels(this);Ui.Palette colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);body.setPadding(pad,pad,pad,pad);body.setBackgroundColor(colors.bg);
        scroll.setFitsSystemWindows(true);scroll.addView(body);setContentView(scroll);
        Ui.place(this,body,Ui.label(this,"Smart semantic search",24,colors.text),8);
        Ui.place(this,body,Ui.label(this,"Find apps by meaning using saved descriptions, including frozen apps. Optional phone settings, features and tag meaning matches are also available. Existing exact search remains first. Your query and app descriptions stay on this phone.",15,colors.text),8);
        Ui.place(this,body,Ui.label(this,"Optional one-time 23 MB English MiniLM model download. Reuse the same model for all search types. Build the app index after downloading descriptions; phone features and tags need no app descriptions. No automatic indexing, root or Shizuku needed. Tap AI in any panel to toggle meaning search; hold AI for a background refresh.",14,colors.sub),8);
        masterEnabled=new Switch(this);masterEnabled.setText("AI master search");masterEnabled.setTextColor(colors.text);
        masterEnabled.setChecked(SemanticModels.panelEnabled(this));
        masterEnabled.setOnCheckedChangeListener((v,on)->{
            if(!rendering&&on!=SemanticModels.panelEnabled(this)){SemanticModels.togglePanel(this);render();}
        });
        Ui.place(this,body,masterEnabled,8);
        enabled=new Switch(this);enabled.setText("Enable semantic app search");enabled.setTextColor(colors.text);
        enabled.setChecked(Ui.prefs(this).getBoolean(SemanticModels.ENABLE,false));enabled.setEnabled(files.ready()&&files.indexed());
        enabled.setOnCheckedChangeListener((v,on)->setOption(SemanticModels.ENABLE,on));
        Ui.place(this,body,enabled,8);
        phoneEnabled=option(body,colors,"Include phone features, settings and ADB presets",SemanticModels.FEATURES);
        tagsEnabled=option(body,colors,"Include saved tags by meaning",SemanticModels.TAGS);
        mode=Ui.action(this,"",false,colors);mode.setOnClickListener(v->chooseMode());Ui.place(this,body,mode,8);
        status=Ui.label(this,"",15,colors.sub);status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);Ui.place(this,body,status,8);
        build=Ui.action(this,"Download model / build index",true,colors);build.setOnClickListener(v->start(false));Ui.place(this,body,build,8);
        buildPhone=Ui.action(this,"Build phone features / tags index",false,colors);
        buildPhone.setOnClickListener(v->start(true));Ui.place(this,body,buildPhone,8);
        backgroundRefresh=Ui.action(this,"Refresh all indexes in background",false,colors);
        backgroundRefresh.setOnClickListener(v->startBackground());
        
        Ui.place(this,body,backgroundRefresh,8);
        Ui.place(this,body,Ui.label(this,"Refresh the phone search catalog before building phone features. Rebuild this index after adding or editing tags. Settings routes remain subject to device support. Contact tags keep normal literal search.",13,colors.sub),8);
        clear=Ui.action(this,"Delete semantic model and index",false,colors);
        clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Delete semantic search files?").setMessage("Normal app search and saved descriptions will remain.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
            if(SemanticRefreshService.busy()||indexing())return;
            Ui.prefs(this).edit().putBoolean(SemanticModels.ENABLE,false).putBoolean(SemanticModels.FEATURES,false).putBoolean(SemanticModels.TAGS,false).putLong(SemanticModels.CHANGED,System.currentTimeMillis()).apply();
            files.index().delete();files.features().delete();files.tags().delete();files.model().delete();files.vocabulary().delete();render();
        }).show());Ui.place(this,body,clear,8);
        render();
    }
    private Switch option(LinearLayout body,Ui.Palette colors,String text,String pref){
        Switch toggle=new Switch(this);toggle.setText(text);toggle.setTextColor(colors.text);
        toggle.setChecked(Ui.prefs(this).getBoolean(pref,false));
        toggle.setOnCheckedChangeListener((v,on)->setOption(pref,on));
        Ui.place(this,body,toggle,8);return toggle;
    }
    private void startBackground(){
        if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=
                android.content.pm.PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},82);return;
        }
        if(SemanticRefreshService.begin(this))status.setText("Refresh requested. Pause, resume or stop in notifications.");
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==82&&results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)startBackground();
    }
    private void setOption(String key,boolean on){
        if(rendering)return;
        android.content.SharedPreferences.Editor edit=Ui.prefs(this).edit().putBoolean(key,on);
        if(on)edit.putBoolean(SemanticModels.PANEL,true);
        edit.apply();
        rendering=true;masterEnabled.setChecked(SemanticModels.panelEnabled(this));rendering=false;
    }
    @Override protected void onStart(){super.onStart();SemanticRefreshService.observe(refreshState);render();}
    private void render(){
        rendering=true;
        boolean busy=worker!=null||SemanticRefreshService.busy(),ready=files.ready()&&files.indexed();enabled.setEnabled(!busy&&ready);
        masterEnabled.setChecked(SemanticModels.panelEnabled(this));
        enabled.setChecked(ready&&Ui.prefs(this).getBoolean(SemanticModels.ENABLE,false));
        build.setEnabled(!SemanticRefreshService.busy());
        buildPhone.setEnabled(!SemanticRefreshService.busy());
        backgroundRefresh.setEnabled(!busy);
        build.setText(worker!=null?"Cancel indexing":files.ready()?"Build / update search index":"Download model / build index");
        boolean phoneReady=files.ready()&&files.features().isFile(),tagReady=files.ready()&&files.tags().isFile();
        phoneEnabled.setEnabled(!busy&&phoneReady);tagsEnabled.setEnabled(!busy&&tagReady);
        phoneEnabled.setChecked(phoneReady&&Ui.prefs(this).getBoolean(SemanticModels.FEATURES,false));
        tagsEnabled.setChecked(tagReady&&Ui.prefs(this).getBoolean(SemanticModels.TAGS,false));
        buildPhone.setText(worker!=null?"Cancel indexing":"Build phone features / tags index");
        clear.setEnabled(!busy);mode.setEnabled(!busy);
        mode.setText("Vector search: "+Ui.prefs(this).getString(SemanticModels.MODE,"Auto"));
        if(SemanticRefreshService.busy())status.setText("AI refresh running in background. See notifications for progress and controls.");
        else if(!busy)status.setText(files.ready()?"App descriptions: "+(files.indexed()?"ready":"not indexed")+" · Phone features: "+(phoneReady?"ready":"not indexed")+" · Tags: "+(tagReady?"ready":"not indexed"):"Semantic model not downloaded.");
        rendering=false;
    }
    private void chooseMode(){
        String[] modes={"Auto","Exact","HNSW"};
        String current=Ui.prefs(this).getString(SemanticModels.MODE,"Auto");
        new AlertDialog.Builder(this).setTitle("Vector search method").setSingleChoiceItems(modes,Arrays.asList(modes).indexOf(current),(d,w)->{
            Ui.prefs(this).edit().putString(SemanticModels.MODE,modes[w]).apply();d.dismiss();render();
        }).setNegativeButton("Cancel",null).show();
    }
    private void start(boolean phone){
        if(worker!=null){worker.interrupt();status.setText("Cancelling after the current operation…");return;}
        if(SemanticRefreshService.busy()||indexing()){status.setText("Another semantic indexing operation is running.");return;}
        setupIndexing=true;
        worker=new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            String result;
            try{
                if(phone){
                    progress("Checking local semantic model…");files.install();files.verify();
                    int featureCount,tagCount;
                    try(SemanticEncoder encoder=new SemanticEncoder(files.model(),files.vocabulary())){
                        progress("Reading supported phone features and saved tags…");
                        featureCount=buildCorpus(files.features(),SemanticPhoneCorpus.features(this),encoder,"phone features");
                        tagCount=buildCorpus(files.tags(),SemanticPhoneCorpus.tags(this),encoder,"tags");
                    }
                    result="Ready: "+featureCount+" phone features and "+tagCount+" tags indexed. Enable the options above.";
                }else{
                Map<String,String> descriptions=AppDescriptions.get(this).rawDescriptions();
                if(descriptions.isEmpty())throw new IOException("Download app descriptions first.");
                progress("Checking local semantic model…");files.install();files.verify();
                Map<String,SemanticCache.Row> old;
                try{old=SemanticCache.read(files.index());}catch(Exception damaged){old=Collections.emptyMap();}
                Map<String,SemanticCache.Row> next=new LinkedHashMap<>();int i=0,reused=0;
                try(SemanticEncoder encoder=new SemanticEncoder(files.model(),files.vocabulary())){
                    for(Map.Entry<String,String> app:descriptions.entrySet()){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                        String pkg=app.getKey(),text=app.getValue().split("\\n\\nWhat’s new\\n",2)[0];
                        String label=pkg;try{label=getPackageManager().getApplicationInfo(pkg,PackageManager.MATCH_DISABLED_COMPONENTS).loadLabel(getPackageManager()).toString();}
                        catch(PackageManager.NameNotFoundException absent){continue;}
                        String input=label+". "+text;byte[] digest=SemanticModels.digest(input);SemanticCache.Row prior=old.get(pkg);
                        if(prior!=null&&Arrays.equals(prior.digest,digest)){next.put(pkg,prior);reused++;}
                        else next.put(pkg,new SemanticCache.Row(pkg,digest,SemanticCache.encodeDescription(encoder,input)));
                        progress("Indexed "+(++i)+" / "+descriptions.size()+" · "+label);
                    }
                }
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                if(next.isEmpty())throw new IOException("No installed apps with saved descriptions.");
                progress("Building fast HNSW vector index…");
                SemanticCache.save(files.index(),next);
                Ui.prefs(this).edit().putLong(SemanticModels.CHANGED,System.currentTimeMillis()).apply();
                result="Ready: "+next.size()+" apps indexed ("+reused+" reused). Enable semantic app search above.";
                }
            }catch(InterruptedException cancelled){result="Cancelled. Previous index and downloaded model retained.";}
            catch(Exception|LinkageError failure){result="Could not build index: "+(failure.getMessage()==null?failure.getClass().getSimpleName():failure.getMessage());}
            final String message=result;
            runOnUiThread(()->{worker=null;setupIndexing=false;if(!destroyed){render();status.setText(message);}});
        },"EdgeSwitch semantic setup");worker.start();render();
    }
    private int buildCorpus(File file,Map<String,String> corpus,SemanticEncoder encoder,String label)throws Exception{
        Map<String,SemanticCache.Row> old;
        try{old=SemanticCache.read(file);}catch(Exception invalid){old=Collections.emptyMap();}
        Map<String,SemanticCache.Row> next=new LinkedHashMap<>();
        for(Map.Entry<String,String> entry:corpus.entrySet()){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            byte[] digest=SemanticModels.digest(entry.getValue());SemanticCache.Row prior=old.get(entry.getKey());
            next.put(entry.getKey(),prior!=null&&Arrays.equals(prior.digest,digest)?prior:
                    new SemanticCache.Row(entry.getKey(),digest,SemanticCache.encodeDescription(encoder,entry.getValue())));
            progress("Indexed "+next.size()+" / "+corpus.size()+" "+label);
        }
        SemanticCache.save(file,next);
        Ui.prefs(this).edit().putLong(SemanticModels.CHANGED,System.currentTimeMillis()).apply();
        return next.size();
    }
    private void progress(String text){runOnUiThread(()->{if(!destroyed)status.setText(text);});}
    @Override protected void onStop(){SemanticRefreshService.unobserve(refreshState);super.onStop();if(worker!=null)worker.interrupt();}
    @Override protected void onDestroy(){destroyed=true;if(worker!=null)worker.interrupt();super.onDestroy();}
}

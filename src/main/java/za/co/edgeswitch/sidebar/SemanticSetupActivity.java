package za.co.edgeswitch.sidebar;

import android.app.*;
import android.os.Bundle;
import android.content.Context;
import android.content.pm.PackageManager;
import android.widget.*;
import java.util.*;
import java.io.*;

public final class SemanticSetupActivity extends Activity {
    private TextView status,build,mode,clear;private Switch enabled;private Thread worker;private SemanticModels files;
    private boolean destroyed=false;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);files=new SemanticModels(this);Ui.Palette colors=new Ui.Palette(this);
        ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(this,20);body.setPadding(pad,pad,pad,pad);body.setBackgroundColor(colors.bg);
        scroll.setFitsSystemWindows(true);scroll.addView(body);setContentView(scroll);
        Ui.place(this,body,Ui.label(this,"Smart semantic search",24,colors.text),8);
        Ui.place(this,body,Ui.label(this,"Find apps by meaning using saved descriptions, including frozen apps. Existing name, shortcut and tag search remains first. Your query and app descriptions stay on this phone.",15,colors.text),8);
        Ui.place(this,body,Ui.label(this,"Optional one-time 23 MB English MiniLM model download. Build or update the index here after downloading app descriptions. No automatic indexing, root or Shizuku needed.",14,colors.sub),8);
        enabled=new Switch(this);enabled.setText("Enable semantic app search");enabled.setTextColor(colors.text);
        enabled.setChecked(Ui.prefs(this).getBoolean(SemanticModels.ENABLE,false));enabled.setEnabled(files.ready()&&files.indexed());
        enabled.setOnCheckedChangeListener((v,on)->Ui.prefs(this).edit().putBoolean(SemanticModels.ENABLE,on).apply());
        Ui.place(this,body,enabled,8);
        mode=Ui.action(this,"",false,colors);mode.setOnClickListener(v->chooseMode());Ui.place(this,body,mode,8);
        status=Ui.label(this,"",15,colors.sub);status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);Ui.place(this,body,status,8);
        build=Ui.action(this,"Download model / build index",true,colors);build.setOnClickListener(v->start());Ui.place(this,body,build,8);
        clear=Ui.action(this,"Delete semantic model and index",false,colors);
        clear.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Delete semantic search files?").setMessage("Normal app search and saved descriptions will remain.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
            Ui.prefs(this).edit().putBoolean(SemanticModels.ENABLE,false).putLong(SemanticModels.CHANGED,System.currentTimeMillis()).apply();
            files.index().delete();files.model().delete();files.vocabulary().delete();render();
        }).show());Ui.place(this,body,clear,8);
        render();
    }
    private void render(){
        boolean busy=worker!=null,ready=files.ready()&&files.indexed();enabled.setEnabled(!busy&&ready);
        enabled.setChecked(ready&&Ui.prefs(this).getBoolean(SemanticModels.ENABLE,false));
        build.setText(busy?"Cancel indexing":files.ready()?"Build / update search index":"Download model / build index");
        clear.setEnabled(!busy);mode.setEnabled(!busy);
        mode.setText("Vector search: "+Ui.prefs(this).getString(SemanticModels.MODE,"Auto"));
        if(!busy)status.setText(files.indexed()?"Index saved locally. Rebuild after refreshing descriptions.":files.ready()?"Model installed. Build an index to begin.":"Semantic model not downloaded.");
    }
    private void chooseMode(){
        String[] modes={"Auto","Exact","HNSW"};
        String current=Ui.prefs(this).getString(SemanticModels.MODE,"Auto");
        new AlertDialog.Builder(this).setTitle("Vector search method").setSingleChoiceItems(modes,Arrays.asList(modes).indexOf(current),(d,w)->{
            Ui.prefs(this).edit().putString(SemanticModels.MODE,modes[w]).apply();d.dismiss();render();
        }).setNegativeButton("Cancel",null).show();
    }
    private void start(){
        if(worker!=null){worker.interrupt();status.setText("Cancelling after the current operation…");return;}
        worker=new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            String result;
            try{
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
            }catch(InterruptedException cancelled){result="Cancelled. Previous index and downloaded model retained.";}
            catch(Exception|LinkageError failure){result="Could not build index: "+(failure.getMessage()==null?failure.getClass().getSimpleName():failure.getMessage());}
            final String message=result;
            runOnUiThread(()->{worker=null;if(!destroyed){render();status.setText(message);}});
        },"EdgeSwitch semantic setup");worker.start();render();
    }
    private void progress(String text){runOnUiThread(()->{if(!destroyed)status.setText(text);});}
    @Override protected void onStop(){super.onStop();if(worker!=null)worker.interrupt();}
    @Override protected void onDestroy(){destroyed=true;if(worker!=null)worker.interrupt();super.onDestroy();}
}

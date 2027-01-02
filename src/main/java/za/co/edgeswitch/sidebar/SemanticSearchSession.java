package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Handler;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** A distinct worker: semantic inference never blocks the lexical search or catalog refresh.
 * Stale queries are discarded, the model closes on idle or panel dismissal. */
final class SemanticSearchSession implements AutoCloseable {
    private final Context context;private final Handler main;private final SemanticModels files;
    private final ScheduledThreadPoolExecutor worker;
    private ScheduledFuture<?> queryTask,idleTask;
    private volatile int generation; private volatile boolean closed;
    private SemanticEncoder encoder;private SemanticVectorIndex index,features,tags,presets;
    private String requested="";
    SemanticSearchSession(Context context,Handler main){
        this.context=context.getApplicationContext();this.main=main;files=new SemanticModels(context);
        worker=new ScheduledThreadPoolExecutor(1,r->new Thread(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);r.run();
        },"EdgeSwitch semantic search"));
        worker.setRemoveOnCancelPolicy(true);worker.setKeepAliveTime(20,TimeUnit.SECONDS);
        worker.allowCoreThreadTimeOut(true);
    }
    boolean matchesQuery(String key){return key.equals(requested);}
    void request(String key,Consumer<List<String>> callback){request(key,null,callback);}
    void request(String key,Set<String> allowed,Consumer<List<String>> callback){
        requestInternal(key,key,allowed,true,false,false,false,callback);
    }
    void requestPanel(String requestId,String query,boolean apps,boolean phone,boolean tagScope,Consumer<List<String>> callback){
        requestInternal(requestId,query,null,apps,phone,tagScope,true,callback);
    }
    private void requestInternal(String requestId,String query,Set<String> allowed,boolean apps,boolean phone,boolean tagScope,boolean typed,Consumer<List<String>> callback){
        final Set<String> candidates=allowed==null?null:new HashSet<>(allowed);
        if(closed||requestId.equals(requested))return;requested=requestId;final int epoch=++generation;
        if(queryTask!=null)queryTask.cancel(true);
        if(idleTask!=null)idleTask.cancel(false);
        queryTask=worker.schedule(()->{
            List<String> matches=new ArrayList<>();
            try{
                if(closed||epoch!=generation)return;
                boolean useApps=apps&&files.usable(context),usePhone=phone&&files.featuresUsable(context),useTags=tagScope&&files.tagsUsable(context),usePresets=typed&&phone&&files.presetsUsable(context);
                if(!useApps&&!usePhone&&!useTags&&!usePresets){release();return;}
                if(encoder==null)encoder=new SemanticEncoder(files.model(),files.vocabulary());
                float[] q=encoder.encode(query);
                if(closed||epoch!=generation||Thread.currentThread().isInterrupted())return;
                String mode=Ui.prefs(context).getString(SemanticModels.MODE,"Auto");
                if(useApps){
                    try{if(index==null)index=SemanticCache.load(files.index(),candidates==null?mode:"Exact").index;
                        addHits(index,q,mode,candidates,typed?SemanticPhoneCorpus.APP:"",matches);}
                    catch(Exception failure){android.util.Log.w("EdgeSwitch","App semantic index unavailable",failure);}
                }
                if(usePhone&&epoch==generation&&!Thread.currentThread().isInterrupted()){
                    try{if(features==null)features=SemanticCache.load(files.features(),mode).index;
                        addHits(features,q,mode,null,SemanticPhoneCorpus.FEATURE,matches);}
                    catch(Exception failure){android.util.Log.w("EdgeSwitch","Phone feature semantic index unavailable",failure);}
                }
                if(usePresets&&epoch==generation&&!Thread.currentThread().isInterrupted()){
                    try{
                        if(presets==null){
                            SemanticCache.Loaded loaded=SemanticCache.load(context.getAssets().open("edgeswitch-shell-presets-v1.bin"),mode);
                            if(!loaded.rows.keySet().equals(LocalShellPresets.corpus().keySet()))throw new java.io.IOException("Preset index does not match catalogue");
                            for(java.util.Map.Entry<String,String> entry:LocalShellPresets.corpus().entrySet())
                                if(!java.util.Arrays.equals(loaded.rows.get(entry.getKey()).digest,SemanticModels.digest(entry.getValue())))throw new java.io.IOException("Stale preset index");
                            presets=loaded.index;
                        }
                        addHits(presets,q,mode,null,SemanticPhoneCorpus.FEATURE,matches);
                    }catch(Exception failure){android.util.Log.w("EdgeSwitch","ADB preset semantic index unavailable",failure);}
                }
                if(useTags&&epoch==generation&&!Thread.currentThread().isInterrupted()){
                    try{if(tags==null)tags=SemanticCache.load(files.tags(),mode).index;
                        addHits(tags,q,mode,null,SemanticPhoneCorpus.TAG,matches);}
                    catch(Exception failure){android.util.Log.w("EdgeSwitch","Tag semantic index unavailable",failure);}
                }
            }catch(Exception|LinkageError failure){android.util.Log.w("EdgeSwitch","Semantic matching unavailable",failure);}
            finally{
                if(!closed&&epoch==generation){
                    final List<String> result=matches;
                    main.post(()->{if(!closed&&epoch==generation)callback.accept(result);});
                    try{if(encoder!=null||index!=null||features!=null||tags!=null||presets!=null)
                        idleTask=worker.schedule(()->{if(epoch==generation){release();}},15,TimeUnit.SECONDS);}
                    catch(RejectedExecutionException ignored){}
                }
            }
        },275,TimeUnit.MILLISECONDS);
    }
    private static void addHits(SemanticVectorIndex index,float[] q,String mode,Set<String> candidates,String prefix,List<String> out) throws InterruptedException{
        if(index.vectors.length==0)return;
        boolean graph="HNSW".equals(mode)||("Auto".equals(mode)&&index.vectors.length>=SemanticVectorIndex.AUTO_GRAPH_AT);
        List<SemanticVectorIndex.Hit> hits=candidates==null?index.query(q,12,graph):index.exactAllowed(q,12,candidates);
        for(SemanticVectorIndex.Hit hit:hits)if(hit.score>=0.25f&&hit.score>=hits.get(0).score-0.14f)out.add(prefix+index.packages[hit.row]);
    }
    private void release(){if(encoder!=null){encoder.close();encoder=null;}index=null;features=null;tags=null;presets=null;}
    @Override public void close(){
        closed=true;++generation;requested="";
        if(queryTask!=null)queryTask.cancel(true);
        if(idleTask!=null)idleTask.cancel(false);
        // Native inference may take a few more milliseconds; release on its own worker.
        try{worker.execute(this::release);}catch(RejectedExecutionException ignored){}
        worker.shutdown();
    }
}

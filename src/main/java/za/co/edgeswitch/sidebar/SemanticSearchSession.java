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
    private SemanticEncoder encoder;private SemanticVectorIndex index;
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
        final Set<String> candidates=allowed==null?null:new HashSet<>(allowed);
        if(closed||key.equals(requested))return;requested=key;final int epoch=++generation;
        if(queryTask!=null)queryTask.cancel(true);
        if(idleTask!=null)idleTask.cancel(false);
        queryTask=worker.schedule(()->{
            List<String> matches=new ArrayList<>();
            try{
                if(closed||epoch!=generation)return;
                if(index==null)index=SemanticCache.load(files.index()).index;
                if(index.vectors.length==0)return;
                if(encoder==null)encoder=new SemanticEncoder(files.model(),files.vocabulary());
                float[] q=encoder.encode(key);
                if(closed||epoch!=generation||Thread.currentThread().isInterrupted())return;
                String mode=Ui.prefs(context).getString(SemanticModels.MODE,"Auto");
                boolean graph="HNSW".equals(mode)||("Auto".equals(mode)&&index.vectors.length>=SemanticVectorIndex.AUTO_GRAPH_AT);
                List<SemanticVectorIndex.Hit> hits=candidates==null?index.query(q,12,graph)
                        :index.exactAllowed(q,12,candidates);
                // Suppress weak associations; cannot establish compatibility or launchability.
                for(SemanticVectorIndex.Hit hit:hits)if(hit.score>=0.25f&&(hits.isEmpty()||hit.score>=hits.get(0).score-0.14f))matches.add(index.packages[hit.row]);
            }catch(Exception|LinkageError failure){android.util.Log.w("EdgeSwitch","Semantic matching unavailable",failure);}
            finally{
                if(!closed&&epoch==generation){
                    final List<String> result=matches;
                    main.post(()->{if(!closed&&epoch==generation)callback.accept(result);});
                    try{idleTask=worker.schedule(()->{if(epoch==generation){release();}},15,TimeUnit.SECONDS);}
                    catch(RejectedExecutionException ignored){}
                }
            }
        },275,TimeUnit.MILLISECONDS);
    }
    private void release(){if(encoder!=null){encoder.close();encoder=null;}index=null;}
    @Override public void close(){
        closed=true;++generation;requested="";
        if(queryTask!=null)queryTask.cancel(true);
        if(idleTask!=null)idleTask.cancel(false);
        // Native inference may take a few more milliseconds; release on its own worker.
        try{worker.execute(this::release);}catch(RejectedExecutionException ignored){}
        worker.shutdown();
    }
}

package za.co.edgeswitch.sidebar;

import android.app.*;
import android.content.*;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.*;
import android.widget.Toast;

import java.io.*;
import java.util.*;

/** Explicitly user-started work; never starts itself, and owns no worker while idle. */
public final class SemanticRefreshService extends Service {
    static final String CHANNEL="semantic_refresh";
    static final int NOTIFICATION_ID=83, RESULT_ID=84;
    private static final String START="start",PAUSE="pause",RESUME="resume",STOP="stop",TOKEN="token";
    private static volatile Session active;
    private static long nextToken;
    private Session owner;
    private final Handler main=new Handler(Looper.getMainLooper());
    private NotificationManager notifications;
    private PowerManager.WakeLock wakeLock;
    private long lastNotice;
    private boolean destroyed;
    private String step="Preparing refresh";
    private int percent;
    private static final Set<Runnable> observers=new LinkedHashSet<>();

    static boolean busy(){return active!=null;}
    static void observe(Runnable observer){observers.add(observer);}
    static void unobserve(Runnable observer){observers.remove(observer);}
    private static void changed(){for(Runnable r:new ArrayList<>(observers))r.run();}

    static boolean begin(Context context){
        if(busy()||SemanticSetupActivity.indexing()||AppDescriptionDownloadService.busy()||AppDescriptionsActivity.clearingDescriptions()){
            Toast.makeText(context,"An indexing or description download is already running.",Toast.LENGTH_SHORT).show();
            return false;
        }
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        if(manager!=null)manager.createNotificationChannel(new NotificationChannel(CHANNEL,"AI index refresh",NotificationManager.IMPORTANCE_LOW));
        NotificationChannel channel=manager==null?null:manager.getNotificationChannel(CHANNEL);
        if(manager==null||!manager.areNotificationsEnabled()||channel==null||channel.getImportance()==NotificationManager.IMPORTANCE_NONE){
            Toast.makeText(context,"Allow EdgeSwitch notifications to see indexing progress and controls.",Toast.LENGTH_LONG).show();
            return false;
        }
        try{
            context.startForegroundService(new Intent(context,SemanticRefreshService.class).setAction(START));
            return true;
        }catch(RuntimeException denied){
            Toast.makeText(context,"Android could not start background indexing. Keep the panel visible and try again.",Toast.LENGTH_LONG).show();
            return false;
        }
    }
    static final class Session {
        final long token;
        final CancellationSignal signal=new CancellationSignal();
        Thread worker;
        volatile boolean paused,stopped,committing;
        Session(long token){this.token=token;}
        synchronized void pause(){if(!committing&&!stopped)paused=true;}
        synchronized void resume(){paused=false;notifyAll();}
        synchronized void stop(){
            if(committing)return;
            stopped=true;paused=false;signal.cancel();
            if(worker!=null)worker.interrupt();notifyAll();
        }
        synchronized void checkpoint()throws InterruptedException{
            while(paused&&!stopped)wait();
            if(stopped||Thread.currentThread().isInterrupted())throw new InterruptedException();
        }
        synchronized void beginCommit()throws InterruptedException{
            checkpoint();committing=true;
        }
    }

    @Override public void onCreate(){super.onCreate();notifications=getSystemService(NotificationManager.class);}
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stopSelf(startId);return START_NOT_STICKY;}
        String action=intent.getAction();
        if(START.equals(action)){
            if(owner==null&&active==null&&!SemanticSetupActivity.indexing()&&!AppDescriptionDownloadService.busy()&&!AppDescriptionsActivity.clearingDescriptions())start();
            else if(owner==null)stopSelf(startId);
            return START_NOT_STICKY;
        }
        if(owner==null){stopSelf(startId);return START_NOT_STICKY;}
        if(owner.token!=intent.getLongExtra(TOKEN,-1)||owner.stopped||owner.committing)return START_NOT_STICKY;
        if(PAUSE.equals(action)){owner.pause();releasePower();}
        else if(RESUME.equals(action)){holdPower();owner.resume();}
        else if(STOP.equals(action)){owner.stop();releasePower();}
        notifyNow();
        return START_NOT_STICKY;
    }
    private void start(){
        owner=active=new Session(++nextToken);
        try{
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTIFICATION_ID,notification(owner),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(NOTIFICATION_ID,notification(owner));
        }catch(RuntimeException unavailable){
            owner=active=null;Toast.makeText(this,"Android could not start AI refresh. Try again from Settings.",Toast.LENGTH_LONG).show();stopSelf();return;
        }
        notifications.cancel(RESULT_ID);
        holdPower();changed();
        Session job=owner;
        job.worker=new Thread(()->refresh(job),"EdgeSwitch AI refresh");
        job.worker.start();
    }
    private void holdPower(){
        if(wakeLock!=null)return;
        PowerManager power=getSystemService(PowerManager.class);
        if(power!=null){
            wakeLock=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"EdgeSwitch:AIRefresh");
            wakeLock.setReferenceCounted(false);wakeLock.acquire(6*60*60*1000L);
        }
    }
    private void releasePower(){
        if(wakeLock!=null){if(wakeLock.isHeld())wakeLock.release();wakeLock=null;}
    }
    private PendingIntent command(Session job,String action,int id){
        Intent intent=new Intent(this,SemanticRefreshService.class).setAction(action)
                .setData(android.net.Uri.parse("edgeswitch:ai-refresh/"+job.token)).putExtra(TOKEN,job.token);
        return PendingIntent.getService(this,id,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private Notification notification(Session job){
        String title=job.stopped?"AI index refresh stopping":job.paused?"AI index refresh paused":job.committing?"AI index refresh finalizing":"AI index refresh";
        String message=percent+"% · "+(job.paused?"Paused at next checkpoint · ":"")+step;
        Notification.Builder builder=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_status)
                .setContentTitle(title).setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message))
                .setProgress(100,percent,false).setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE);
        if(!job.stopped&&!job.committing){
            builder.addAction(new Notification.Action.Builder(job.paused?android.R.drawable.ic_media_play:android.R.drawable.ic_media_pause,
                    job.paused?"Resume":"Pause",command(job,job.paused?RESUME:PAUSE,job.paused?2:1)).build());
            builder.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop",command(job,STOP,3)).build());
        }
        return builder.build();
    }
    private void notifyNow(){
        if(destroyed||owner==null||notifications==null)return;
        lastNotice=SystemClock.uptimeMillis();
        notifications.notify(NOTIFICATION_ID,notification(owner));
    }
    private void progress(Session job,int value,String message){
        // Posting every byte of a model or node of a graph can flood the UI queue.
        // Coalesce to changes in percentage or named phase; actual notification updates are limited to 2/s.
        long now=SystemClock.uptimeMillis();
        if(value==lastQueuedPercent&&now-lastQueuedAt<400)return;
        lastQueuedPercent=value;lastQueuedAt=now;
        main.post(()->{
            if(destroyed||owner!=job)return;
            percent=Math.max(percent,Math.min(99,value));step=message;
            if(SystemClock.uptimeMillis()-lastNotice>=450||job.committing)notifyNow();
            else {main.removeCallbacks(deliverNotice);main.postDelayed(deliverNotice,450);}
        });
    }
    private final Runnable deliverNotice=this::notifyNow;
    private int lastQueuedPercent=-1;private long lastQueuedAt;
    private static int fraction(int done,int total,int width){return total==0?width:(int)((long)done*width/total);}
    private SemanticWork range(Session job,int offset,int width,String label){
        return (done,total)->{job.checkpoint();progress(job,offset+fraction(done,total,width),label+" "+done+"/"+total);};
    }
    private static boolean online(Context context){
        ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities caps=cm==null?null:cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
    private String refreshDescriptions(Session job,Map<String,String> apps)throws InterruptedException{
        AppDescriptions cache=AppDescriptions.get(this);
        if(!online(this)){progress(job,40,"Offline: using saved/local app descriptions");return "Offline; saved/local descriptions used. ";}
        EnumSet<DescriptionStores> blocked=EnumSet.noneOf(DescriptionStores.class);
        int done=0,updated=0;
        for(Map.Entry<String,String> app:apps.entrySet()){
            job.checkpoint();
            if(blocked.size()==DescriptionStores.values().length||!online(this)){
                progress(job,40,"Store access unavailable; using saved/local descriptions");break;
            }
            String pkg=app.getKey(),label=app.getValue();
            PickerStoreInfo.Result best=null;DescriptionStores winner=null;
            for(DescriptionStores store:DescriptionStores.values()){
                if(blocked.contains(store))continue;
                job.checkpoint();
                PickerStoreInfo.Result result=DescriptionDownloadTransport.download(pkg,label,store);
                job.checkpoint();
                if(result.throttled)blocked.add(store);
                if(result.listing!=null&&(best==null||best.listing.summaryOnly&&!result.listing.summaryOnly
                        ||best.listing.summaryOnly==result.listing.summaryOnly&&best.listing.limited&&!result.listing.limited)){
                    best=result;winner=store;
                }
                if(best!=null&&!best.listing.summaryOnly&&!best.listing.limited)break;
                Thread.sleep(250);
            }
            if(best!=null){
                // Do not replace previously saved full text with a newly limited summary.
                String old=cache.find(pkg);
                if(old.isEmpty()||(!best.listing.summaryOnly&&!best.listing.limited)||best.text.length()>=old.length()){
                    cache.save(pkg,best.text,winner.title);updated++;
                }
            }
            progress(job,8+fraction(++done,apps.size(),32),"Descriptions "+done+"/"+apps.size()+" · "+updated+" refreshed");
        }
        progress(job,40,"Description refresh finished");
        return updated+" store descriptions refreshed; "+(apps.size()-updated)+" used saved/local text. ";
    }
    private Map<String,String> appCorpus(SidebarService.Catalog catalog){
        Map<String,String> apps=new LinkedHashMap<>();
        for(SidebarService.Entry row:catalog.items)if(row.name!=null&&apps.size()<5000)
            apps.putIfAbsent(row.name.getPackageName(),row.label);
        return apps;
    }
    private Map<String,String> enrich(Map<String,String> apps,SidebarService.Catalog catalog,Session job)throws Exception{
        Map<String,String> saved=AppDescriptions.get(this).rawDescriptions();
        Map<String,List<String>> features=new HashMap<>();
        for(SidebarService.Entry entry:catalog.items)if(entry.action!=null&&!entry.action.contact&&entry.action.bulkAction()==null){
            List<String> rows=features.computeIfAbsent(entry.action.packageName,k->new ArrayList<>());
            if(rows.size()<16)rows.add(entry.label);
        }
        PackageManager pm=getPackageManager();
        Map<String,String> result=new LinkedHashMap<>();
        for(Map.Entry<String,String> app:apps.entrySet()){
            job.checkpoint();
            String pkg=app.getKey(),label=app.getValue(),description=saved.get(pkg);
            if(description!=null)description=description.split("\\n\\nWhat’s new\\n",2)[0];
            if(description==null||description.trim().isEmpty())try{
                ApplicationInfo info=pm.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
                CharSequence local=info.loadDescription(pm);description=local==null?"":local.toString();
            }catch(Exception unavailable){description="";}
            StringBuilder input=new StringBuilder(label);
            if(description!=null&&!description.isEmpty())input.append(". ").append(description);
            List<String> actions=features.get(pkg);
            if(actions!=null)for(String action:actions)input.append(". ").append(action);
            result.put(pkg,input.toString());
        }
        return result;
    }
    private Map<String,SemanticCache.Row> encode(Session job,File oldFile,Map<String,String> corpus,
            SemanticEncoder encoder,SemanticWork progress)throws Exception{
        Map<String,SemanticCache.Row> old;
        try{old=SemanticCache.read(oldFile);}catch(IOException damaged){old=Collections.emptyMap();}
        Map<String,SemanticCache.Row> result=new LinkedHashMap<>();
        int done=0;
        for(Map.Entry<String,String> input:corpus.entrySet()){
            progress.step(done,corpus.size());
            byte[] digest=SemanticModels.digest(input.getValue());
            SemanticCache.Row prior=old.get(input.getKey());
            result.put(input.getKey(),prior!=null&&Arrays.equals(prior.digest,digest)?prior:
                    new SemanticCache.Row(input.getKey(),digest,SemanticCache.encodeDescription(encoder,input.getValue(),
                            (n,total)->job.checkpoint())));
            progress.step(++done,corpus.size());
        }
        progress.step(done,corpus.size());
        return result;
    }
    private void refresh(Session job){
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        SemanticModels files=new SemanticModels(this);
        File staging=null;
        ManualData.Snapshot snapshot=null;
        String message;
        boolean success=false;
        try{
            job.checkpoint();progress(job,1,"Discovering installed apps, settings and published shortcuts");
            snapshot=ManualData.collect(this,true,job.signal);
            job.checkpoint();progress(job,8,"Search catalog collected · "+SidebarService.shortcutCount(snapshot.catalog)+" app shortcuts refreshed");
            Map<String,String> apps=appCorpus(snapshot.catalog);
            String descriptionReport=refreshDescriptions(job,apps);
            job.checkpoint();progress(job,40,"Preparing the local semantic model");
            if(!files.ready()&&!online(this))throw new IOException("The model is not downloaded; connect to the internet and try again");
            files.install((done,total)->{
                job.checkpoint();progress(job,40+fraction(done,total,10),"Checking/downloading semantic model");
            });
            files.verify();job.checkpoint();progress(job,50,"Model verified");
            Map<String,String> appText=enrich(apps,snapshot.catalog,job);
            Map<String,String> featureText=SemanticPhoneCorpus.features(snapshot.catalog),tagText=SemanticPhoneCorpus.tags(this);
            int total=appText.size()+featureText.size()+tagText.size();
            Map<String,SemanticCache.Row> appRows,featureRows,tagRows;
            try(SemanticEncoder encoder=new SemanticEncoder(files.model(),files.vocabulary())){
                appRows=encode(job,files.index(),appText,encoder,(done,n)->{
                    job.checkpoint();progress(job,50+fraction(done,total,34),"Embedding apps "+done+"/"+n);
                });
                featureRows=encode(job,files.features(),featureText,encoder,(done,n)->{
                    job.checkpoint();progress(job,50+fraction(appText.size()+done,total,34),"Embedding settings and shortcuts "+done+"/"+n);
                });
                tagRows=encode(job,files.tags(),tagText,encoder,(done,n)->{
                    job.checkpoint();progress(job,50+fraction(appText.size()+featureText.size()+done,total,34),"Embedding tags "+done+"/"+n);
                });
            }
            job.checkpoint();progress(job,84,"Building HNSW graph and saving staged indexes");
            staging=java.nio.file.Files.createTempDirectory(files.index().getParentFile().toPath(),"refresh-").toFile();
            File[] staged={new File(staging,"apps.bin"),new File(staging,"features.bin"),new File(staging,"tags.bin")};
            File[] live={files.index(),files.features(),files.tags()};
            List<Map<String,SemanticCache.Row>> rows=Arrays.asList(appRows,featureRows,tagRows);
            // Work units are actual graph nodes and serialized vectors.
            int base=0;
            for(int i=0;i<rows.size();i++){
                final int start=base,count=rows.get(i).size();
                String label=i==0?"apps":i==1?"settings / shortcuts":"tags";
                SemanticCache.save(staged[i],rows.get(i),(done,n)->{
                    job.checkpoint();progress(job,84+fraction(start+done,Math.max(1,total*2),15),"HNSW "+label+" "+done+"/"+n);
                },(done,n)->{
                    job.checkpoint();progress(job,84+fraction(start+count+done,Math.max(1,total*2),15),"Saving "+label+" "+done+"/"+n);
                });
                base+=count*2;
            }
            job.beginCommit();progress(job,99,"Finalizing all three indexes");
            SemanticBatchCommit.replace(staged,live);
            success=true;
            message="100% · "+appRows.size()+" apps, "+featureRows.size()+" settings/shortcuts, "+tagRows.size()+" tags indexed. "+descriptionReport;
        }catch(InterruptedException|OperationCanceledException cancelled){
            message="Refresh stopped. Previous semantic indexes retained.";
        }catch(Exception|LinkageError failure){
            message=job.stopped?"Refresh stopped. Previous semantic indexes retained.":
                    "Refresh incomplete: "+(failure.getMessage()==null?failure.getClass().getSimpleName():failure.getMessage())+". Previous semantic indexes retained.";
            android.util.Log.w("EdgeSwitch","AI index refresh incomplete",failure);
        }finally{
            if(staging!=null){File[] contents=staging.listFiles();if(contents!=null)for(File file:contents)file.delete();staging.delete();}
        }
        final boolean complete=success;final String report=message;final ManualData.Snapshot collected=snapshot;
        main.post(()->finish(job,complete,report,collected));
    }
    private void finish(Session job,boolean complete,String report,ManualData.Snapshot collected){
        if(active!=job)return;
        active=null;owner=null;main.removeCallbacks(deliverNotice);releasePower();
        if(complete&&collected!=null){
            ManualData.commit(this,ManualData.reserve(),collected,true);
            Ui.prefs(this).edit().putLong(SemanticModels.CHANGED,System.currentTimeMillis()).apply();
        }
        changed();
        if(!destroyed){
            stopForeground(STOP_FOREGROUND_REMOVE);
            if(notifications!=null)notifications.notify(RESULT_ID,new Notification.Builder(this,CHANNEL)
                    .setSmallIcon(R.drawable.ic_status).setContentTitle(complete?"AI index refresh complete":"AI index refresh ended")
                    .setContentText(report).setStyle(new Notification.BigTextStyle().bigText(report))
                    .setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).build());
            stopSelf();
        }
    }
    @Override public void onTimeout(int startId,int fgsType){
        if(owner!=null)owner.stop();releasePower();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onDestroy(){
        destroyed=true;main.removeCallbacks(deliverNotice);if(owner!=null)owner.stop();releasePower();super.onDestroy();
    }
}

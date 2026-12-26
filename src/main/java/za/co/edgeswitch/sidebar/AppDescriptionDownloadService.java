package za.co.edgeswitch.sidebar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;

/** A user-started transfer with one owner, independent of the settings activity. */
public final class AppDescriptionDownloadService extends Service {
    static final String CHANNEL="description_downloads";
    static final int NOTIFICATION_ID=81;
    private static final String START="start", PAUSE="pause", RESUME="resume", STOP="stop";
    private static final String SCOPE="scope", TOKEN="token";
    private static final String REPORT="last_download";
    private static final String STOPPED="Download stopped. Earlier results are kept.";
    private static final LinkedHashSet<Runnable> observers=new LinkedHashSet<>();
    // Service state and observers are read and changed on the main thread.
    private static Snapshot snapshot;
    private static Session active;
    private static long sequence;
    private final Handler main=new Handler(Looper.getMainLooper());
    private NotificationManager notifications;
    private PowerManager.WakeLock wakeLock;
    private Session owner;
    private boolean destroyed;
    private long lastNotice;
    private final Runnable refreshNotice=()->{
        if(!destroyed&&owner!=null&&snapshot.phase==Phase.RUNNING)notifyProgress(snapshot);
    };

    enum Phase { RUNNING, PAUSED, STOPPING, FINISHED }
    static final class Snapshot {
        final DescriptionScope scope;
        final Phase phase;
        final int done,total;
        final String step,counts;
        Snapshot(DescriptionScope scope,Phase phase,int done,int total,String step,String counts){
            this.scope=scope;this.phase=phase;this.done=done;this.total=total;this.step=step;this.counts=counts;
        }
        Snapshot with(Phase state,String message){
            return new Snapshot(scope,state,done,total,message,counts);
        }
        String progress(){
            if(total<0)return "Finding installed apps…";
            int percent=total==0?100:(int)(done*100L/total);
            return done+" / "+total+" packages processed ("+percent+"%)";
        }
    }
    private static final class Session {
        final long token;
        final DescriptionScope scope;
        Thread worker;
        private boolean paused;
        volatile String stopMessage;
        Session(long token,DescriptionScope scope){this.token=token;this.scope=scope;}
        synchronized void pause(){paused=true;}
        synchronized void resume(){paused=false;notifyAll();}
        synchronized void cancel(String message){
            if(stopMessage==null)stopMessage=message;
            if(worker!=null)worker.interrupt();
            notifyAll();
        }
        synchronized void checkpoint() throws InterruptedException {
            while(paused&&stopMessage==null)wait();
            if(stopMessage!=null||Thread.currentThread().isInterrupted())throw new InterruptedException();
        }
    }

    static SharedPreferences preferences(Context context){
        return context.getSharedPreferences("description_download",Context.MODE_PRIVATE);
    }
    static String reportText(Context context){return preferences(context).getString(REPORT,"");}
    static Snapshot snapshot(){return snapshot;}
    static boolean busy(){return active!=null;}
    static void observe(Runnable observer){observers.add(observer);}
    static void unobserve(Runnable observer){observers.remove(observer);}
    static void resetSummary(){if(active==null)setSnapshot(null);}
    private static void setSnapshot(Snapshot value){
        snapshot=value;
        for(Runnable observer:new ArrayList<>(observers))observer.run();
    }

    static void createChannel(Context context){
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        if(manager!=null)manager.createNotificationChannel(new NotificationChannel(
                CHANNEL,"App description downloads",NotificationManager.IMPORTANCE_LOW));
    }
    static boolean notificationsAllowed(Context context){
        createChannel(context);
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        NotificationChannel channel=manager==null?null:manager.getNotificationChannel(CHANNEL);
        return manager!=null&&manager.areNotificationsEnabled()&&channel!=null
                &&channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static void begin(Context context,DescriptionScope scope){
        if(SemanticRefreshService.busy()||AppDescriptionsActivity.clearingDescriptions()){
            android.widget.Toast.makeText(context,"AI index refresh or description clearing is running.",android.widget.Toast.LENGTH_SHORT).show();return;
        }
        context.startForegroundService(new Intent(context,AppDescriptionDownloadService.class)
                .setAction(START).putExtra(SCOPE,scope.ordinal()));
    }
    static void toggle(Context context){
        if(active!=null)send(context,snapshot.phase==Phase.PAUSED?RESUME:PAUSE,active.token);
    }
    static void stop(Context context){
        if(active!=null)send(context,STOP,active.token);
    }
    private static void send(Context context,String action,long token){
        context.startService(control(context,action,token));
    }
    private static Intent control(Context context,String action,long token){
        return new Intent(context,AppDescriptionDownloadService.class).setAction(action)
                .setData(android.net.Uri.parse("edgeswitch:description-download/"+token)).putExtra(TOKEN,token);
    }

    @Override public void onCreate(){
        super.onCreate();
        notifications=getSystemService(NotificationManager.class);
        createChannel(this);
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stopSelf(startId);return START_NOT_STICKY;}
        String action=intent.getAction();
        if(START.equals(action)){
            if(owner==null&&(active!=null||SemanticRefreshService.busy()||AppDescriptionsActivity.clearingDescriptions())){
                // A cancelled request from the old service is still closing its socket.
                stopSelf(startId);
            }else if(owner==null)startDownload(DescriptionScope.selected(intent.getIntExtra(SCOPE,-1)));
        }else if(owner==null)stopSelf(startId);
        else if(owner.token==intent.getLongExtra(TOKEN,-1)&&snapshot.phase!=Phase.STOPPING){
            if(PAUSE.equals(action)&&snapshot.phase==Phase.RUNNING){
                owner.pause();
                releasePower();
                publish(snapshot.with(Phase.PAUSED,"Paused."));
            }else if(RESUME.equals(action)&&snapshot.phase==Phase.PAUSED){
                holdPower();
                owner.resume();
                publish(snapshot.with(Phase.RUNNING,"Resuming download…"));
            }else if(STOP.equals(action)){
                owner.cancel(STOPPED);
                releasePower();
                publish(snapshot.with(Phase.STOPPING,"Stopping… Earlier results are kept."));
            }
        }
        return START_NOT_STICKY;
    }
    private void startDownload(DescriptionScope scope){
        Session session=new Session(++sequence,scope);
        Snapshot initial=new Snapshot(scope,Phase.RUNNING,0,-1,"Starting download…","");
        try{
            if(Build.VERSION.SDK_INT>=29)
                startForeground(NOTIFICATION_ID,notification(session,initial),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(NOTIFICATION_ID,notification(session,initial));
        }catch(RuntimeException unavailable){
            setSnapshot(initial.with(Phase.FINISHED,"Android couldn’t start the download. Try again from Settings."));
            stopSelf();
            return;
        }
        owner=active=session;
        holdPower();
        setSnapshot(initial);
        session.worker=new Thread(()->sync(session),"EdgeSwitch description download");
        session.worker.start();
    }
    private void holdPower(){
        if(wakeLock!=null)return;
        PowerManager power=getSystemService(PowerManager.class);
        if(power!=null){
            wakeLock=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"EdgeSwitch:DescriptionDownload");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(6*60*60*1000L);
        }
    }
    private void releasePower(){
        if(wakeLock!=null){
            if(wakeLock.isHeld())wakeLock.release();
            wakeLock=null;
        }
    }
    private Notification notification(Session session,Snapshot state){
        Intent open=new Intent(this,AppDescriptionsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Notification.Builder builder=new Notification.Builder(this,CHANNEL)
                .setSmallIcon(R.drawable.ic_status)
                .setContentTitle(state.phase==Phase.PAUSED?"App descriptions paused":"Downloading app descriptions")
                .setContentText(state.progress())
                .setSubText(state.scope.label)
                .setContentIntent(PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE))
                .setProgress(Math.max(0,state.total),state.done,state.total<0)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE);
        if(state.phase!=Phase.STOPPING){
            boolean paused=state.phase==Phase.PAUSED;
            builder.addAction(new Notification.Action.Builder(paused?android.R.drawable.ic_media_play:
                    android.R.drawable.ic_media_pause,paused?"Resume":"Pause",
                    command(session,paused?RESUME:PAUSE,paused?2:1)).build());
            builder.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,
                    "Stop",command(session,STOP,3)).build());
        }
        return builder.build();
    }
    private PendingIntent command(Session session,String action,int request){
        return PendingIntent.getService(this,request,control(this,action,session.token),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private void notifyProgress(Snapshot update){
        main.removeCallbacks(refreshNotice);
        lastNotice=SystemClock.uptimeMillis();
        if(notifications!=null)notifications.notify(NOTIFICATION_ID,notification(owner,update));
    }
    private void publish(Snapshot update){
        setSnapshot(update);
        notifyProgress(update);
    }
    private void progress(Session session,DescriptionDownloadReport report,String step){
        Snapshot next=new Snapshot(session.scope,Phase.RUNNING,report.done(),report.total,step,summary(report));
        main.post(()->{
            if(!destroyed&&owner==session&&snapshot.phase==Phase.RUNNING){
                boolean changed=snapshot.done!=next.done||snapshot.total!=next.total;
                setSnapshot(next);
                if(changed){
                    long delay=500-(SystemClock.uptimeMillis()-lastNotice);
                    if(delay<=0)notifyProgress(next);
                    else {
                        main.removeCallbacks(refreshNotice);
                        main.postDelayed(refreshNotice,delay);
                    }
                }
            }
        });
    }
    static String summary(DescriptionDownloadReport r){
        return r.counts[0]+" full  ·  "+r.counts[1]+" partial  ·  "+r.notes+" with What’s New"
                +"\n"+r.counts[2]+" no listing  ·  "+r.counts[3]+" couldn’t check  ·  "+r.counts[4]+" skipped";
    }
    @Override public void onTimeout(int startId,int fgsType){
        if(owner!=null)owner.cancel("Android ended the background download. Earlier results are kept.");
        releasePower();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
    @Override public void onDestroy(){
        destroyed=true;
        main.removeCallbacks(refreshNotice);
        if(owner!=null)owner.cancel("Android interrupted the download. Earlier results are kept.");
        releasePower();
        super.onDestroy();
    }

    private static String label(PackageManager pm,ApplicationInfo app){
        try{return app.loadLabel(pm).toString();}catch(RuntimeException ignored){return app.packageName;}
    }

    private void sync(Session session){
        AppDescriptions cache=AppDescriptions.get(this);
        PackageManager pm=getPackageManager();
        DescriptionDownloadReport r=new DescriptionDownloadReport();
        EnumMap<DescriptionStores,PickerStoreInfo.Failure> blocked=
                new EnumMap<>(DescriptionStores.class);
        try{
            List<ApplicationInfo> apps=new ArrayList<>(DescriptionDownloadTransport.installed(this));
            apps.removeIf(app->!session.scope.includes(app.flags));
            apps.sort(Comparator.comparingInt((ApplicationInfo app)->DescriptionScope.orderGroup(app.flags))
                    .thenComparing(app->app.packageName));
            r.total=apps.size();
            progress(session,r,"Checking "+session.scope.label.toLowerCase(java.util.Locale.ROOT)+"…");
            for(ApplicationInfo app:apps){
                session.checkpoint();
                String pkg=app.packageName, label=label(pm,app);
                int group=DescriptionScope.orderGroup(app.flags);
                if(group==2){
                    r.add(label,pkg,DescriptionDownloadReport.SKIPPED,"System package without app code",
                            "Resource-only system packages are not looked up in app stores.");
                    progress(session,r,"Skipped "+label);
                    continue;
                }
                if(blocked.size()==DescriptionStores.values().length){
                    r.message="Stopped early: no remaining store could be queried after access denials or rate limits.";
                    break;
                }
                String appStage=group==0?"User-installed apps":"System apps";
                PickerStoreInfo.Result best=null;
                DescriptionStores winner=null;
                StringBuilder reasons=new StringBuilder();
                int missing=0,attempted=0;
                for(DescriptionStores store:DescriptionStores.values()){
                    session.checkpoint();
                    PickerStoreInfo.Failure skip=blocked.get(store);
                    if(skip!=null){
                        reason(reasons,store,"Skipped ("+skip.label.toLowerCase(java.util.Locale.ROOT)+" earlier)");
                        continue;
                    }
                    progress(session,r,appStage+"\n"+label+" · "+store.title);
                    PickerStoreInfo.Result result=DescriptionDownloadTransport.download(pkg,label,store);
                    if(result.throttled)blocked.put(store,result.failure);
                    session.checkpoint();
                    attempted++;
                    if(result.failure==PickerStoreInfo.Failure.NOT_LISTED)missing++;
                    if(result.listing!=null){
                        if(best==null||(!result.listing.summaryOnly&&best.listing.summaryOnly)
                                ||(result.listing.summaryOnly==best.listing.summaryOnly&&best.listing.limited&&!result.listing.limited)){
                            best=result;
                            winner=store;
                        }
                        if(!result.listing.summaryOnly&&!result.listing.limited){
                            reason(reasons,store,"Full description found");
                            break;
                        }
                        reason(reasons,store,result.listing.limited?"Text exceeded the size limit":"Only a short summary was readable");
                    }else reason(reasons,store,result.failure.label);
                    Thread.sleep(250);
                }
                session.checkpoint();
                if(best==null){
                    boolean unlisted=DescriptionDownloadReport.onlyMissing(missing,attempted);
                    r.add(label,pkg,unlisted?DescriptionDownloadReport.UNLISTED:DescriptionDownloadReport.FAILED,
                            unlisted?"No match at any store lookup address":"Full lookup could not be completed",reasons.toString());
                }else{
                    try{cache.save(pkg,best.text,winner.title);}
                    catch(RuntimeException storage){
                        r.add(label,pkg,DescriptionDownloadReport.FAILED,"Couldn’t save on this phone",reasons.toString());
                        r.message="Stopped because local storage could not save a result. Earlier results are kept.";
                        break;
                    }
                    boolean partial=best.listing.summaryOnly||best.listing.limited;
                    boolean notes=!best.listing.notes.isEmpty();
                    if(notes)r.notes++;
                    r.add(label,pkg,partial?DescriptionDownloadReport.PARTIAL:DescriptionDownloadReport.FULL,
                            winner.title+(notes?" · What’s New saved":" · No What’s New saved"),reasons.toString());
                }
                progress(session,r,appStage+"\nFinished checking "+label);
            }
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
        catch(RuntimeException failure){r.message="Couldn’t continue the lookup. Earlier results are kept.";}
        if(session.stopMessage!=null)r.message=session.stopMessage;
        try{r.saved=cache.count();}
        catch(RuntimeException ignored){}
        preferences(this).edit().putString(REPORT,r.encode()).apply();
        String message=r.message.isEmpty()?"Download complete.":r.message;
        Snapshot result=new Snapshot(session.scope,Phase.FINISHED,r.done(),r.total,message,summary(r));
        main.post(()->{
            if(active!=session)return;
            active=null;
            owner=null;
            main.removeCallbacks(refreshNotice);
            releasePower();
            setSnapshot(result);
            if(!destroyed){
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        });
    }

    private static void reason(StringBuilder builder,DescriptionStores store,String message){
        if(builder.length()!=0)builder.append('\n');
        builder.append(store.title).append(": ").append(message);
    }

}

package za.co.edgeswitch.sidebar;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import javax.net.ssl.HttpsURLConnection;

/** One explicitly requested private download. A paused transfer has no active socket or worker. */
public final class UpdateDownloadService extends Service {
    static final String CHANNEL="edgeswitch_updates";
    static final int NOTICE=87;
    static final String START="update.start", PAUSE="update.pause", RESUME="update.resume", STOP="update.stop";
    static final String DOWNLOADING="Downloading", PAUSED="Paused", READY="Verified and ready",
            VERIFYING="Verifying", FAILED="Download failed", STOPPING="Stopping", INSTALLING="Installing";
    private static final LinkedHashSet<Runnable> observers=new LinkedHashSet<>();
    private static UpdateDownloadService live;
    private static final Object TRANSFER_LOCK=new Object();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile HttpsURLConnection connection;
    private volatile boolean cancelled, paused, destroyed;
    private boolean resumeRequested;
    private Thread worker;
    private String token;
    private long lastNotice;
    private int latestStartId;
    private Runnable pendingShutdown,pausedNotice;
    private static final long IDLE_STOP_DELAY_MS=750L;
    private NotificationManager notifications;

    static SharedPreferences prefs(Context c){return c.getSharedPreferences("verified_update",MODE_PRIVATE);}
    static File folder(Context c){File f=new File(c.getFilesDir(),"verified-update");f.mkdirs();return f;}
    static File partial(Context c){return new File(folder(c),"download.part.apk");}
    static File verified(Context c){return new File(folder(c),"verified.apk");}
    static boolean active(){return live!=null;}
    static void observe(Runnable r){observers.add(r);}
    static void unobserve(Runnable r){observers.remove(r);}
    static void changed(){for(Runnable r:new ArrayList<>(observers))r.run();}
    static void channel(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        if(m!=null)m.createNotificationChannel(new NotificationChannel(CHANNEL,"EdgeSwitch updates",NotificationManager.IMPORTANCE_LOW));
    }
    static void cleanupInstalled(Context c){
        SharedPreferences p=prefs(c);
        String tag=p.getString("tag","");
        try{
            String current=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
            if(!tag.isEmpty()&&ReleasePolicy.compare(tag,current)<=0&&!active()){
                partial(c).delete();verified(c).delete();p.edit().clear().apply();
                c.getSystemService(NotificationManager.class).cancel(NOTICE);
            }
        }catch(Exception ignored){}
    }
    static void begin(Context c,ReleaseUpdater.Result r){
        if(active()||!r.downloadable())return;
        String tag=r.tag;
        UpdateAlerts.clear(c);
        SharedPreferences p=prefs(c);
        if(!tag.equals(p.getString("tag",""))||r.size!=p.getLong("size",0)||
                !r.digest.isEmpty()&&!r.digest.equals(p.getString("sha",""))){
            partial(c).delete();verified(c).delete();
        }
        p.edit().clear().putString("tag",tag).putString("name",r.name).putLong("size",r.size)
                .putString("sha",r.digest).putBoolean("sums",r.checksumFile)
                .putString("token",java.util.UUID.randomUUID().toString()).putString("phase",PAUSED)
                .putString("message","Ready to download.").commit();
        command(c,START);
    }
    static void command(Context c,String action){
        String id=prefs(c).getString("token","");
        if(id.isEmpty())return;
        Intent i=intent(c,action,id);
        if(active())c.startService(i);
        else c.startForegroundService(i);
    }
    private static Intent intent(Context c,String action,String id){
        return new Intent(c,UpdateDownloadService.class).setAction(action).setData(android.net.Uri.parse("edgeswitch-update:"+id)).putExtra("token",id);
    }
    static void state(Context c,String phase,String message){
        prefs(c).edit().putString("phase",phase).putString("message",message).commit();changed();
    }
    @Override public void onCreate(){
        super.onCreate();channel(this);notifications=getSystemService(NotificationManager.class);live=this;
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        SharedPreferences p=prefs(this);
        String expected=p.getString("token","");
        if(i==null||expected.isEmpty()||!expected.equals(i.getStringExtra("token"))){if(worker==null)stopSelf(id);return START_NOT_STICKY;}
        // A queued Resume must never be destroyed by a previous Pause's stopSelf().
        // START/RESUME may arrive while the old foreground lifetime is ending.
        latestStartId=id;
        if(pausedNotice!=null){main.removeCallbacks(pausedNotice);pausedNotice=null;}
        if(pendingShutdown!=null){main.removeCallbacks(pendingShutdown);pendingShutdown=null;}
        token=expected;
        String action=i.getAction(),phase=p.getString("phase",PAUSED);
        // Resume and Stop may originate from a notification after the process died.
        try{
            Notification n=notice(phase);
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTICE,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(NOTICE,n);
        }catch(RuntimeException e){state(this,FAILED,"Android could not start the update transfer.");stopSelf();return START_NOT_STICKY;}
        if(INSTALLING.equals(phase)){stopForeground(STOP_FOREGROUND_DETACH);stopSelfResult(id);return START_NOT_STICKY;}
        if(STOP.equals(action)){
            cancelled=true;paused=false;resumeRequested=false;disconnect();state(this,STOPPING,"Stopping and deleting the partial download.");
            if(worker==null)finishStopped();
        }else if(PAUSE.equals(action)&&worker!=null){
            if(VERIFYING.equals(phase))return START_NOT_STICKY;
            paused=true;resumeRequested=false;disconnect();state(this,PAUSED,"Paused. Downloaded bytes are kept.");notifyLatest();ensurePausedNotice();
        }else if(START.equals(action)||RESUME.equals(action)){
            if(worker!=null&&paused&&!cancelled)resumeRequested=true;
            else if(worker==null&&!READY.equals(phase)&&!INSTALLING.equals(phase))startWorker();
            else if(worker==null){finishTransfer(true);}
        }else if(worker==null){
            finishTransfer(true);
        }
        return START_NOT_STICKY;
    }
    private void startWorker(){
        paused=false;cancelled=false;resumeRequested=false;
        state(this,DOWNLOADING,"Connecting to GitHub…");notifyLatest();
        worker=new Thread(()->{synchronized(TRANSFER_LOCK){transfer();}},"EdgeSwitch update transfer");worker.start();
    }
    private void disconnect(){HttpsURLConnection c=connection;if(c!=null)c.disconnect();}
    private void check()throws InterruptedIOException{
        if(paused||cancelled||destroyed)throw new InterruptedIOException("Transfer interrupted");
    }
    private HttpsURLConnection open(String address,long offset)throws Exception{
        URL url=new URL(address);
        for(int i=0;i<8;i++){
            check();
            if(!"https".equals(url.getProtocol())||!UpdateTransferPolicy.trustedHost(url.getHost())||url.getUserInfo()!=null
                    ||(url.getPort()!=-1&&url.getPort()!=443))throw new IOException("Untrusted release redirect");
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
            connection=c;c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent","EdgeSwitch-Android");c.setRequestProperty("Accept-Encoding","identity");
            if(offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
            int code=c.getResponseCode();
            if(code==301||code==302||code==303||code==307||code==308){
                String target=c.getHeaderField("Location");c.disconnect();connection=null;
                if(target==null)throw new IOException("Release redirect missing");
                url=new URL(url,target);continue;
            }
            return c;
        }
        throw new IOException("Too many release redirects");
    }
    private String resolveSha(String tag,String filename,String digest,boolean sums)throws Exception{
        if(!digest.isEmpty())return digest;
        if(!sums)throw new IOException("Release has no SHA-256 checksum");
        HttpsURLConnection c=open("https://github.com/tbzmike/edgeswitch/releases/download/"+tag+"/SHA256SUMS.txt",0);
        try{
            if(c.getResponseCode()!=200)throw new IOException("Checksum file unavailable");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];for(int n;(n=in.read(b))!=-1;){check();if(out.size()+n>65536)throw new IOException("Checksum too large");out.write(b,0,n);}
                return UpdateTransferPolicy.checksumFrom(new String(out.toByteArray(),StandardCharsets.UTF_8),filename);
            }
        }finally{c.disconnect();connection=null;}
    }
    private void transfer(){
        String result=FAILED,message="Download stopped unexpectedly.";
        try{
            SharedPreferences p=prefs(this);
            String tag=p.getString("tag",""),name=p.getString("name",""),sha=UpdateTransferPolicy.sha(p.getString("sha",""));
            long size=p.getLong("size",0);
            if(!UpdateTransferPolicy.exactAsset(tag,name)||!UpdateTransferPolicy.validSize(size))throw new IOException("Invalid release");
            sha=resolveSha(tag,name,sha,p.getBoolean("sums",false));
            p.edit().putString("sha",sha).commit();
            File file=partial(this);
            long offset=file.length();
            if(offset>size){file.delete();offset=0;}
            if(offset<size){
                HttpsURLConnection c=open(ReleasePolicy.downloadPage(tag,name),offset);
                try{
                    int code=c.getResponseCode();long length=c.getContentLengthLong();
                    if(code==200){
                        // Servers may ignore Range. Restart instead of appending a full response.
                        offset=0;
                        if(length>=0&&length!=size)throw new IOException("Unexpected download size");
                    }else if(code==206){
                        if(!UpdateTransferPolicy.validRange(c.getHeaderField("Content-Range"),offset,size,length))throw new IOException("Invalid resume range");
                    }else throw new IOException("GitHub download returned HTTP "+code);
                    try(InputStream in=new BufferedInputStream(c.getInputStream());FileOutputStream out=new FileOutputStream(file,offset>0)){
                        byte[] buffer=new byte[65536];long got=offset;
                        while(got<size){
                            check();int n=in.read(buffer);if(n<0)throw new EOFException("Download incomplete");
                            if(n==0)continue;
                            if(got+n>size)throw new IOException("Download exceeded release size");
                            out.write(buffer,0,n);got+=n;progress();
                        }
                        check();
                        if(in.read()!=-1)throw new IOException("Download exceeded release size");
                        out.getFD().sync();
                    }
                }finally{c.disconnect();connection=null;}
            }
            check();
            main.post(()->{if(!destroyed&&!paused&&!cancelled){state(this,VERIFYING,"Checking SHA-256 and APK signing certificate…");notifyLatest();}});
            if(file.length()!=size||!sha.equals(UpdateTransferPolicy.digest(file))){
                file.delete();throw new IOException("SHA-256 mismatch. The damaged download was deleted.");
            }
            check();
            try{UpdateInstaller.verify(this,file,tag);}catch(Exception invalid){file.delete();throw invalid;}
            check();
            File ready=verified(this);ready.delete();
            if(!file.renameTo(ready))throw new IOException("Could not save verified APK");
            result=READY;message="Download verified. Tap Install update to continue.";
        }catch(Exception e){
            message=e.getMessage()==null?"Download interrupted.":e.getMessage();
        }finally{
            final String phase=result,detail=message;
            main.post(()->{
                worker=null;
                if(destroyed)return;
                if(cancelled){finishStopped();return;}
                if(paused&&resumeRequested){startWorker();return;}
                if(paused){state(this,PAUSED,"Paused. Downloaded bytes are kept.");finishTransfer(true);}
                else{state(this,phase,detail);finishTransfer(true);}
            });
        }
    }
    private void progress(){
        long now=SystemClock.uptimeMillis();
        if(now-lastNotice<500)return;
        lastNotice=now;main.post(()->{if(!destroyed&&!paused&&!cancelled){changed();notifyLatest();}});
    }
    private void finishStopped(){
        partial(this).delete();verified(this).delete();prefs(this).edit().clear().commit();changed();
        finishTransfer(false);
    }
    private void finishTransfer(boolean retain){
        if(pendingShutdown!=null){main.removeCallbacks(pendingShutdown);pendingShutdown=null;}
        final int finishedStartId=latestStartId;
        stopForeground(retain?STOP_FOREGROUND_DETACH:STOP_FOREGROUND_REMOVE);
        if(retain){
            // Post an ordinary paused/ready notification after detaching.
            // Android may defer a foreground notification that was just started.
            notifyLatest();
            ensurePausedNotice();
            // Debounce service destruction: an immediate Resume can be queued
            // between the worker's completion and Android's onDestroy.
            pendingShutdown=()->{
                pendingShutdown=null;
                if(!destroyed&&worker==null&&latestStartId==finishedStartId)
                    stopSelfResult(finishedStartId);
            };
            main.postDelayed(pendingShutdown,IDLE_STOP_DELAY_MS);
        }else{
            if(notifications!=null)notifications.cancel(NOTICE);
            stopSelfResult(finishedStartId);
        }
    }
    private Notification notice(String phase){
        SharedPreferences p=prefs(this);
        long total=p.getLong("size",0),given=READY.equals(phase)?total:partial(this).length();
        int progress=total>0?(int)Math.min(100,given*100/total):0;
        Intent open=new Intent(this,UpdateActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent view=PendingIntent.getActivity(this,87,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_status)
                .setContentTitle("EdgeSwitch update · "+phase).setContentText(p.getString("message",phase))
                .setSubText(progress+"%").setContentIntent(view).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setProgress(100,progress,VERIFYING.equals(phase)).setOngoing(DOWNLOADING.equals(phase)||VERIFYING.equals(phase)||STOPPING.equals(phase));
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if(DOWNLOADING.equals(phase))b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,"Pause",control(PAUSE,1)).build());
        else if(PAUSED.equals(phase)||FAILED.equals(phase))b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_play,"Resume",control(RESUME,2)).build());
        if(!STOPPING.equals(phase)&&!INSTALLING.equals(phase))b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop",control(STOP,3)).build());
        if(READY.equals(phase))b.addAction(new Notification.Action.Builder(android.R.drawable.ic_input_add,"Install update",view).build());
        return b.build();
    }
    private PendingIntent control(String action,int code){
        return PendingIntent.getForegroundService(this,code,intent(this,action,token==null?prefs(this).getString("token",""):token),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private void notifyLatest(){if(notifications!=null)notifications.notify(NOTICE,notice(prefs(this).getString("phase",PAUSED)));}
    /** Android may suppress rapid updates to the foreground notification. Repost
     * a paused notification once after its rate-limit window, even if the old
     * service detached. Never overwrite a newer download or stopped state. */
    private void ensurePausedNotice(){
        if(pausedNotice!=null){main.removeCallbacks(pausedNotice);pausedNotice=null;}
        SharedPreferences p=prefs(this);
        if(!PAUSED.equals(p.getString("phase","")))return;
        final String expected=p.getString("token","");
        if(expected.isEmpty())return;
        pausedNotice=()->{
            pausedNotice=null;
            SharedPreferences current=prefs(this);
            if((live==null||live==this)&&expected.equals(current.getString("token",""))
                    &&PAUSED.equals(current.getString("phase","")))notifyLatest();
        };
        main.postDelayed(pausedNotice,1500L);
    }
    @Override public void onTimeout(int startId,int type){
        paused=true;resumeRequested=false;disconnect();
        state(this,PAUSED,"Android paused this long-running download. Tap Resume.");
        if(pendingShutdown!=null){main.removeCallbacks(pendingShutdown);pendingShutdown=null;}
        stopForeground(STOP_FOREGROUND_DETACH);notifyLatest();ensurePausedNotice();stopSelfResult(startId);
    }
    @Override public void onDestroy(){
        destroyed=true;paused=true;disconnect();
        if(pendingShutdown!=null){main.removeCallbacks(pendingShutdown);pendingShutdown=null;}
        if(live==this){
            live=null;
            if(DOWNLOADING.equals(prefs(this).getString("phase",""))||VERIFYING.equals(prefs(this).getString("phase",""))){
                state(this,PAUSED,"Interrupted. Tap Resume to continue.");notifyLatest();ensurePausedNotice();
            }
        }
        super.onDestroy();
    }
}

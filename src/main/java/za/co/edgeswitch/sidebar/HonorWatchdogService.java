package za.co.edgeswitch.sidebar;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Shizuku UserService, in the shell process. Only an explicitly supplied own-app token
 * may be delivered, once, after the owning process dies unexpectedly. */
public final class HonorWatchdogService extends Binder {
    private static final String DESCRIPTOR="za.co.edgeswitch.sidebar.HonorWatchdogService";
    private static final int ARM=IBinder.FIRST_CALL_TRANSACTION, DESTROY=16777115;
    private final Context context;
    private final String pkg;
    private final int clientUid;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private IBinder life, server;
    private IBinder.DeathRecipient death, serverDeath;
    private int generation;

    public HonorWatchdogService(Context context){
        this.context=context;pkg=context.getPackageName();clientUid=context.getApplicationInfo().uid;
        attachInterface(null,DESCRIPTOR);
    }
    static boolean arm(IBinder remote,IBinder lifetime,IBinder server,PendingIntent restart,int pid,long start)
            throws RemoteException {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(DESCRIPTOR);in.writeStrongBinder(lifetime);in.writeStrongBinder(server);
            restart.writeToParcel(in,0);in.writeInt(pid);in.writeLong(start);
            if(!remote.transact(ARM,in,out,0))return false;
            out.readException();return out.readInt()!=0;
        }finally{in.recycle();out.recycle();}
    }
    @Override protected synchronized boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
        int caller=Binder.getCallingUid();
        if(code==DESTROY){
            if(caller!=clientUid&&caller!=android.os.Process.myUid())throw new SecurityException("Unexpected owner");
            clear();if(out!=null)out.writeNoException();System.exit(0);return true;
        }
        if(code!=ARM)return super.onTransact(code,in,out,flags);
        if(caller!=clientUid||android.os.Process.myUid()!=2000)throw new SecurityException("Unexpected client or backend");
        in.enforceInterface(DESCRIPTOR);
        IBinder l=in.readStrongBinder(),s=in.readStrongBinder();
        PendingIntent token=PendingIntent.CREATOR.createFromParcel(in);
        int pid=in.readInt();long start=in.readLong();
        if(in.dataAvail()!=0||l==null||s==null||token==null||pid!=Binder.getCallingPid()
                ||token.getCreatorUid()!=clientUid||!pkg.equals(token.getCreatorPackage())
                ||!validTokenType(token))throw new SecurityException("Invalid recovery token");
        clear();
        final int g=generation;
        life=l;server=s;
        death=()->worker.schedule(()->recover(g,token,pid,start),12,TimeUnit.SECONDS);
        serverDeath=()->worker.execute(()->finish(g));
        try{
            server.linkToDeath(serverDeath,0);life.linkToDeath(death,0);
            out.writeNoException();out.writeInt(1);
        }catch(RemoteException gone){clear();out.writeNoException();out.writeInt(0);}
        return true;
    }
    private static boolean validTokenType(PendingIntent token){
        // R lacks immutable/type inspection. The token is created by our own
        // verified app UID, sent without a fill-in Intent, and never exposed.
        if(Build.VERSION.SDK_INT==30)return true;
        return token.isImmutable() && (Build.VERSION.SDK_INT<35
                ? token.isBroadcast() : token.isForegroundService());
    }
    private synchronized void clear(){
        generation++;
        if(life!=null&&death!=null)try{life.unlinkToDeath(death,0);}catch(RuntimeException ignored){}
        if(server!=null&&serverDeath!=null)try{server.unlinkToDeath(serverDeath,0);}catch(RuntimeException ignored){}
        life=null;server=null;death=null;serverDeath=null;
    }
    private synchronized void recover(int g,PendingIntent token,int pid,long start){
        if(g!=generation)return;
        boolean delivered=false;
        try{
            if(server==null||!server.isBinderAlive())return;
            ApplicationInfo app=context.getPackageManager().getApplicationInfo(pkg,0);
            if((app.flags&ApplicationInfo.FLAG_STOPPED)!=0||!app.enabled)return;
            ActivityManager am=context.getSystemService(ActivityManager.class);
            List<ApplicationExitInfo> exits=am.getHistoricalProcessExitReasons(pkg,0,8);
            for(ApplicationExitInfo info:exits){
                if(!pkg.equals(info.getProcessName()))continue;
                if(info.getPid()!=pid||info.getTimestamp()<start)return;
                if(!WatchdogExitPolicy.recover(info.getReason(),info.getStatus()))return;
                // Re-read stopped/disabled state immediately before dispatch.
                // On R–34 the package-scoped broadcast additionally excludes
                // stopped packages at delivery, including a force-stop race.
                // Android 35+ invalidates the service token on force-stop.
                ApplicationInfo latest=context.getPackageManager().getApplicationInfo(pkg,0);
                if((latest.flags&ApplicationInfo.FLAG_STOPPED)!=0||!latest.enabled)return;
                token.send();
                delivered=true;
                Log.i("EdgeHonorWatchdog","Recovery token delivered");
                return;
            }
        }catch(Exception unavailable){Log.w("EdgeHonorWatchdog","Recovery unavailable",unavailable);}
        finally{
            // Let a recovered client re-arm this daemon before retiring the old session.
            if(delivered)worker.schedule(()->finish(g),20,TimeUnit.SECONDS);
            else finish(g);
        }
    }
    private synchronized void finish(int g){
        if(g!=generation)return;
        clear();System.exit(0);
    }
}

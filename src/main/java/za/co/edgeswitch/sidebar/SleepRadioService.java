package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/** Fixed Shizuku operations only. The app cannot pass arbitrary shell text. */
public final class SleepRadioService extends Binder {
    private static final String DESCRIPTOR="za.co.edgeswitch.sidebar.SleepRadioService";
    private static final int SET=IBinder.FIRST_CALL_TRANSACTION, DESTROY=16777115;
    private final Context app;
    private final int client;
    public SleepRadioService(Context app){
        this.app=app;
        client=app.getApplicationInfo().uid;
        attachInterface(null,DESCRIPTOR);
    }
    @Override protected boolean onTransact(int code,Parcel in,Parcel out,int flags) throws RemoteException{
        if(code!=SET&&code!=DESTROY)return super.onTransact(code,in,out,flags);
        int caller=Binder.getCallingUid();
        if(code==DESTROY){
            if(caller!=client&&caller!=android.os.Process.myUid())throw new SecurityException("Unexpected service owner");
            if(out!=null)out.writeNoException();
            System.exit(0);
            return true;
        }
        if(caller!=client||caller/100000!=0)throw new SecurityException("Unexpected radio client");
        in.enforceInterface(DESCRIPTOR);
        int radio=in.readInt();
        boolean enabled=in.readInt()!=0;
        int sub=in.readInt();
        if(in.dataAvail()!=0)throw new IllegalArgumentException("Unexpected request data");
        final String target=radio==SleepRadios.DATA?"data":radio==SleepRadios.WIFI?"wifi":radio==SleepRadios.BT?"bluetooth":null;
        boolean changed=false;
        // The app checks the default data SIM immediately before calling this.
        // The headless Shizuku process cannot reliably resolve it itself.
        if(target!=null&&(enabled||!ManualData.interactive(app))&&(radio!=SleepRadios.DATA||sub>=0)){
            Process proc=null;
            try{
                String verb=enabled?"enable":"disable";
                String[] command=radio==SleepRadios.BT
                        ?new String[]{"/system/bin/cmd","bluetooth_manager",verb}
                        :radio==SleepRadios.DATA&&android.os.Build.VERSION.SDK_INT>=31
                        ?new String[]{"/system/bin/cmd","phone","data",verb}
                        :new String[]{"/system/bin/svc",target,verb};
                proc=new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(new File("/dev/null")).start();
                changed=proc.waitFor(6,TimeUnit.SECONDS)&&proc.exitValue()==0;
            }catch(IOException ignored){}
            catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
            finally{if(proc!=null)proc.destroyForcibly();}
        }
        android.util.Log.i("EdgeSwitchRadios","Shizuku "+target+" "+(enabled?"on":"off")+" accepted="+changed);
        out.writeNoException();
        out.writeInt(changed?1:0);
        return true;
    }
    static boolean set(IBinder binder,int radio,boolean enable,int sub) throws RemoteException{
        Parcel in=Parcel.obtain(), out=Parcel.obtain();
        try{
            in.writeInterfaceToken(DESCRIPTOR);
            in.writeInt(radio);in.writeInt(enable?1:0);in.writeInt(sub);
            if(!binder.transact(SET,in,out,0))return false;
            out.readException();
            return out.readInt()!=0;
        }finally{in.recycle();out.recycle();}
    }
}

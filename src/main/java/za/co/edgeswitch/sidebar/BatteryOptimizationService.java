package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.Collections;

/** This private Shizuku bridge only accepts finite battery optimization batches from EdgeSwitch. */
public final class BatteryOptimizationService extends Binder {
    private static final String DESCRIPTOR="za.co.edgeswitch.sidebar.BatteryOptimizationService";
    private static final int SET=IBinder.FIRST_CALL_TRANSACTION, DESTROY=16777115;
    private final Context context;
    private final int client;
    public BatteryOptimizationService(Context context){
        this.context=context;
        client=context.getApplicationInfo().uid;
        attachInterface(null,DESCRIPTOR);
    }
    @Override protected boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
        if(code!=SET&&code!=DESTROY)return super.onTransact(code,in,out,flags);
        int caller=Binder.getCallingUid();
        if(code==DESTROY){
            if(caller!=client&&caller!=android.os.Process.myUid())throw new SecurityException("Unexpected service owner");
            if(out!=null)out.writeNoException();
            System.exit(0);
            return true;
        }
        if(caller!=client||caller/100000!=0)throw new SecurityException("Unexpected optimization caller");
        in.enforceInterface(DESCRIPTOR);
        boolean exempt=in.readInt()!=0;
        int count=in.readInt();
        if(count<1||count>BatteryOptimizationPolicy.CHUNK)throw new IllegalArgumentException("Expected finite batch");
        List<String> validate=new ArrayList<>();
        for(int i=0;i<count;i++){
            String pkg=in.readString();
            if(!BatteryOptimizationPolicy.validName(pkg))throw new IllegalArgumentException("Invalid package");
            validate.add(pkg);
        }
        if(in.dataAvail()!=0)throw new IllegalArgumentException("Unexpected request data");
        long identity=Binder.clearCallingIdentity();
        Set<String> receipts=Collections.emptySet();
        try{
            validate.removeIf(pkg->!BatteryOptimization.onlyUserApk(context,pkg,caller));
            if(!validate.isEmpty())receipts=BatteryOptimization.execute(validate,exempt,false);
        }finally{Binder.restoreCallingIdentity(identity);}
        out.writeNoException();
        out.writeStringList(new ArrayList<>(receipts));
        return true;
    }
    static Set<String> update(IBinder service,List<String> names,boolean exempt)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(DESCRIPTOR);
            in.writeInt(exempt?1:0);
            in.writeInt(names.size());
            for(String name:names)in.writeString(name);
            if(!service.transact(SET,in,out,0))throw new RemoteException("Optimization operation unavailable");
            out.readException();
            ArrayList<String> accepted=out.createStringArrayList();
            return accepted==null?Collections.emptySet():new HashSet<>(accepted);
        }finally{in.recycle();out.recycle();}
    }
}

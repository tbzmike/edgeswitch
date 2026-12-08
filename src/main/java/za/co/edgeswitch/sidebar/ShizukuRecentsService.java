package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.util.HashMap;
import java.util.Map;

/** Private, read-only UserService. No task dump or task identifiers leave it. */
public final class ShizukuRecentsService extends Binder {
    private static final String DESCRIPTOR = "za.co.edgeswitch.sidebar.ShizukuRecentsService";
    private static final int SNAPSHOT = IBinder.FIRST_CALL_TRANSACTION;
    private static final int DESTROY = 16777115;
    private static final int MAX_PACKAGES = 2048;
    private final int clientUid;

    public ShizukuRecentsService(Context context) {
        clientUid = context.getApplicationInfo().uid;
        attachInterface(null, DESCRIPTOR);
    }

    @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags)
            throws RemoteException {
        if (code != SNAPSHOT && code != DESTROY) return super.onTransact(code, in, out, flags);
        int caller = Binder.getCallingUid();
        if (code == DESTROY) {
            if (caller != clientUid && caller != android.os.Process.myUid())
                throw new SecurityException("Unexpected service owner");
            if (out != null) out.writeNoException();
            System.exit(0);
            return true;
        }
        if (caller != clientUid) throw new SecurityException("Unexpected client");
        in.enforceInterface(DESCRIPTOR);
        if (in.dataAvail() != 0 || out == null) throw new IllegalArgumentException("Invalid snapshot request");
        Map<String,Integer> result=RecentTaskSnapshot.readLocalShell(clientUid/100000);
        out.writeNoException();
        if(result==null||result.size()>MAX_PACKAGES) out.writeInt(-1);
        else {
            out.writeInt(result.size());
            for(Map.Entry<String,Integer> row:result.entrySet()){
                out.writeString(row.getKey());
                out.writeInt(row.getValue());
            }
        }
        return true;
    }

    static Map<String,Integer> read(IBinder remote) throws RemoteException {
        Parcel in=Parcel.obtain(), out=Parcel.obtain();
        try {
            in.writeInterfaceToken(DESCRIPTOR);
            if(!remote.transact(SNAPSHOT,in,out,0))return null;
            out.readException();
            int size=out.readInt();
            if(size<0||size>MAX_PACKAGES)return null;
            Map<String,Integer> result=new HashMap<>();
            for(int i=0;i<size;i++){
                String pkg=out.readString();
                int state=out.readInt();
                if(pkg==null||pkg.length()>255||!pkg.matches("[A-Za-z0-9_.]+")
                        ||(state!=RecentTaskState.IN_MEMORY&&state!=RecentTaskState.FOREGROUND))return null;
                result.put(pkg,state);
            }
            return out.dataAvail()==0&&result.size()==size?result:null;
        } finally { in.recycle(); out.recycle(); }
    }
}

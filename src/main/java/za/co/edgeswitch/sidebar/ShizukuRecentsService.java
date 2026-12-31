package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import java.util.HashMap;
import java.util.Map;

/** Private UserService with fixed task, package-state and notification-key operations. */
public final class ShizukuRecentsService extends Binder {
    private static final String DESCRIPTOR = "za.co.edgeswitch.sidebar.ShizukuRecentsService";
    private static final int SNAPSHOT = IBinder.FIRST_CALL_TRANSACTION;
    private static final int SET_FROZEN = SNAPSHOT+1, SET_FROZEN_DETAILED=SNAPSHOT+17;
    private static final int NOTIFICATION_PACKAGES = SNAPSHOT+2;
    private static final int CLOSE_BACKGROUND = SNAPSHOT+3;
    private static final int OPEN_SPLIT = SNAPSHOT+4;
    private static final int PROBE_SPLIT = SNAPSHOT+5;
    private static final int OPEN_POPUP = SNAPSHOT+6;
    private static final int LIST_SHORTCUTS=SNAPSHOT+8;
    private static final int CAPTURE_ORIGIN=SNAPSHOT+9, VALIDATE_ORIGIN=SNAPSHOT+10, COMPLETE_EXACT=SNAPSHOT+11;
    private static final int RESTORE_ACCESSIBILITY=SNAPSHOT+12, VERIFY_SPLIT_PAIR=SNAPSHOT+13, RESTORE_ACCESSIBILITY_DETAIL=SNAPSHOT+14, RESTART_ACCESSIBILITY_REMOVE=SNAPSHOT+15, DEMAND_ACCESSIBILITY=SNAPSHOT+16;
    private final Context context;
    private static final int DESTROY = 16777115;
    private static final int MAX_PACKAGES = 2048;
    private final int clientUid;

    public ShizukuRecentsService(Context context) {
        this.context=context;
        clientUid = context.getApplicationInfo().uid;
        attachInterface(null, DESCRIPTOR);
    }

    @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags)
            throws RemoteException {
        if (code != SNAPSHOT && code != DESTROY && code != SET_FROZEN && code != SET_FROZEN_DETAILED && code != NOTIFICATION_PACKAGES && code != CLOSE_BACKGROUND && code != OPEN_SPLIT && code != PROBE_SPLIT && code != OPEN_POPUP && code != LIST_SHORTCUTS && code != CAPTURE_ORIGIN && code != VALIDATE_ORIGIN && code != COMPLETE_EXACT && code != RESTORE_ACCESSIBILITY && code != VERIFY_SPLIT_PAIR && code != RESTORE_ACCESSIBILITY_DETAIL && code != RESTART_ACCESSIBILITY_REMOVE && code != DEMAND_ACCESSIBILITY) return super.onTransact(code, in, out, flags);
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
        if(out==null) throw new IllegalArgumentException("Missing reply");
        if(code==SET_FROZEN||code==SET_FROZEN_DETAILED){
            String pkg=in.readString();
            boolean freeze=in.readInt()!=0;
            if(in.dataAvail()!=0||"za.co.edgeswitch.sidebar".equals(pkg)||"android".equals(pkg))
                throw new IllegalArgumentException("Invalid freezer request");
            PackageChangePolicy.Dispatch ack;
            try{ack=PackageMutation.run(freeze?EnableCommand.freezeForShell(pkg,clientUid)
                    :EnableCommand.forShell(pkg,clientUid),2000);}
            catch(InterruptedException interrupted){Thread.currentThread().interrupt();ack=PackageChangePolicy.Dispatch.UNCERTAIN;}
            out.writeNoException();out.writeInt(code==SET_FROZEN_DETAILED?ack.ordinal():
                    ack==PackageChangePolicy.Dispatch.ACCEPTED?1:0);
            return true;
        }
        if(code==LIST_SHORTCUTS){
            String pkg=in.readString();
            if(in.dataAvail()!=0||clientUid/100000!=0||pkg!=null&&!RecentDismissPolicy.validPackage(pkg))
                throw new IllegalArgumentException("Invalid publisher shortcut request");
            long identity=Binder.clearCallingIdentity();
            try{
                String[] rows=PlatformPublisherShortcuts.list(context,pkg,0);
                out.writeNoException();out.writeStringArray(rows);
            }finally{Binder.restoreCallingIdentity(identity);}
            return true;
        }
        if(code==CAPTURE_ORIGIN){
            int task=in.readInt();boolean external=in.readInt()!=0;
            if(in.dataAvail()!=0||task< -1)throw new IllegalArgumentException("Invalid chooser origin");
            long identity=Binder.clearCallingIdentity();
            try{out.writeNoException();out.writeStringArray(PlatformSplitPair.captureOrigin(context,clientUid/100000,task,external));}
            finally{Binder.restoreCallingIdentity(identity);}
            return true;
        }
        if(code==VALIDATE_ORIGIN){
            String[] source=in.createStringArray();
            if(in.dataAvail()!=0||source==null||source.length!=4)throw new IllegalArgumentException("Invalid chooser source");
            long identity=Binder.clearCallingIdentity();
            try{out.writeNoException();out.writeInt(PlatformSplitPair.validateOrigin(context,clientUid/100000,source)?1:0);}
            finally{Binder.restoreCallingIdentity(identity);}
            return true;
        }
        if(code==COMPLETE_EXACT){
            String[] source=in.createStringArray();android.content.ComponentName selected=android.content.ComponentName.readFromParcel(in);
            boolean split=in.readInt()!=0;
            if(in.dataAvail()!=0||split&&source==null||source!=null&&source.length!=4)throw new IllegalArgumentException("Invalid exact window");
            long identity=Binder.clearCallingIdentity();
            try{out.writeNoException();out.writeInt(PlatformSplitPair.completeExact(context,clientUid/100000,source,selected,split));}
            finally{Binder.restoreCallingIdentity(identity);}
            return true;
        }
        if(code==DEMAND_ACCESSIBILITY){
            String pkg=in.readString(),expected=in.readString(),signer=in.readString();
            String[] selected=in.createStringArray();int mode=in.readInt();boolean global=in.readInt()!=0;
            if(in.dataAvail()!=0||selected==null||selected.length>AccessibilityKeepAlivePolicy.MAX_SERVICES)
                throw new IllegalArgumentException("Invalid exact accessibility action");
            long identity=Binder.clearCallingIdentity();
            try{int result=AccessibilityRestoreBridge.demandResult(pkg,expected,signer,selected,clientUid/100000,mode,global);
                out.writeNoException();out.writeInt(result);}
            finally{Binder.restoreCallingIdentity(identity);}
            return true;
        }
        if(code==RESTORE_ACCESSIBILITY||code==RESTORE_ACCESSIBILITY_DETAIL||code==RESTART_ACCESSIBILITY_REMOVE){
            String pkg=in.readString(),expected=in.readString(),signer=in.readString();
            String[] selected=in.createStringArray();
            if(in.dataAvail()!=0||selected==null||selected.length>AccessibilityKeepAlivePolicy.MAX_SERVICES)
                throw new IllegalArgumentException("Invalid accessibility restore");
            long identity=Binder.clearCallingIdentity();
            try{int result=code==RESTART_ACCESSIBILITY_REMOVE?AccessibilityRestoreBridge.restartRemoveResult(pkg,expected,signer,selected,clientUid/100000):AccessibilityRestoreBridge.restoreResult(pkg,expected,signer,selected,clientUid/100000);
                out.writeNoException();out.writeInt(code!=RESTORE_ACCESSIBILITY?result:result==AccessibilityRestoreBridge.RESTORED?1:0);}
            finally{Binder.restoreCallingIdentity(identity);}
            return true;
        }
        if(code==OPEN_POPUP){
            android.content.ComponentName selected=android.content.ComponentName.readFromParcel(in);
            if(in.dataAvail()!=0)throw new IllegalArgumentException("Invalid pop-up request");
            long identity=Binder.clearCallingIdentity();
            int result;
            try{result=PlatformSplitPair.openPopup(context,selected,clientUid/100000);}
            finally{Binder.restoreCallingIdentity(identity);}
            out.writeNoException();out.writeInt(result);return true;
        }
        if(code==PROBE_SPLIT){
            if(in.dataAvail()!=0)throw new IllegalArgumentException("Invalid split capability check");
            long identity=Binder.clearCallingIdentity();
            int result=-1;
            try{result=PlatformSplitPair.probe(clientUid/100000);}
            catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            finally{Binder.restoreCallingIdentity(identity);}
            out.writeNoException();out.writeInt(result);return true;
        }
        if(code==OPEN_SPLIT||code==VERIFY_SPLIT_PAIR){
            android.content.ComponentName first=android.content.ComponentName.readFromParcel(in);
            android.content.ComponentName second=android.content.ComponentName.readFromParcel(in);
            if(in.dataAvail()!=0)throw new IllegalArgumentException("Invalid split request");
            long identity=Binder.clearCallingIdentity();
            PlatformSplitPair.PairResult result;
            try{result=code==OPEN_SPLIT?PlatformSplitPair.openDetailed(context,first,second,clientUid/100000)
                    :PlatformSplitPair.verifyVisiblePair(context,first,second,clientUid/100000);}
            finally{Binder.restoreCallingIdentity(identity);}
            out.writeNoException();out.writeInt(result.result);out.writeString(result.detail);
            return true;
        }
        if(code==CLOSE_BACKGROUND){
            String pkg=in.readString();
            if(in.dataAvail()!=0||!RecentDismissPolicy.validPackage(pkg))
                throw new IllegalArgumentException("Invalid background task");
            long identity=Binder.clearCallingIdentity();
            int count;
            try{count=BackgroundTaskDismiss.close(pkg,clientUid/100000);}
            finally{Binder.restoreCallingIdentity(identity);}
            out.writeNoException();out.writeInt(count);
            return true;
        }
        if (in.dataAvail()!=0) throw new IllegalArgumentException("Invalid snapshot request");
        if(code==NOTIFICATION_PACKAGES){
            java.util.Set<String> packages=AutoFreeze.activeNotifications(
                    new String[]{"/system/bin/cmd","notification","list"},clientUid/100000);
            out.writeNoException();
            out.writeStringArray(packages==null||packages.size()>MAX_PACKAGES?null:packages.toArray(new String[0]));
            return true;
        }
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

    static String[] captureOrigin(IBinder remote,int task,boolean external)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{in.writeInterfaceToken(DESCRIPTOR);in.writeInt(task);in.writeInt(external?1:0);
            if(!remote.transact(CAPTURE_ORIGIN,in,out,0))return null;out.readException();return out.createStringArray();
        }finally{in.recycle();out.recycle();}
    }
    static boolean validateOrigin(IBinder remote,String[] source)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{in.writeInterfaceToken(DESCRIPTOR);in.writeStringArray(source);
            if(!remote.transact(VALIDATE_ORIGIN,in,out,0))return false;out.readException();return out.readInt()!=0;
        }finally{in.recycle();out.recycle();}
    }
    static int completeExact(IBinder remote,String[] source,android.content.ComponentName target,boolean split)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{in.writeInterfaceToken(DESCRIPTOR);in.writeStringArray(source);
            android.content.ComponentName.writeToParcel(target,in);in.writeInt(split?1:0);
            if(!remote.transact(COMPLETE_EXACT,in,out,0))return PlatformSplitPair.UNAVAILABLE;out.readException();return out.readInt();
        }finally{in.recycle();out.recycle();}
    }
    static boolean restoreAccessibility(IBinder remote,String pkg,String expected,String signer,String[] selected)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{in.writeInterfaceToken(DESCRIPTOR);in.writeString(pkg);in.writeString(expected);in.writeString(signer);in.writeStringArray(selected);
            if(!remote.transact(RESTORE_ACCESSIBILITY,in,out,0))return false;out.readException();return out.readInt()!=0;
        }finally{in.recycle();out.recycle();}
    }
    static int restoreAccessibilityDetailed(IBinder remote,String pkg,String expected,String signer,String[] selected)throws RemoteException{
        return accessibilityChangeDetailed(remote,pkg,expected,signer,selected,false);
    }
    static int accessibilityChangeDetailed(IBinder remote,String pkg,String expected,String signer,String[] selected,boolean remove)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{in.writeInterfaceToken(DESCRIPTOR);in.writeString(pkg);in.writeString(expected);in.writeString(signer);in.writeStringArray(selected);
            if(!remote.transact(remove?RESTART_ACCESSIBILITY_REMOVE:RESTORE_ACCESSIBILITY_DETAIL,in,out,0))return AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE;
            out.readException();int result=out.readInt();
            return result>=AccessibilityRestoreBridge.RESTORED&&result<=AccessibilityRestoreBridge.OUTCOME_UNVERIFIED
                    ?result:AccessibilityRestoreBridge.OUTCOME_UNVERIFIED;
        }finally{in.recycle();out.recycle();}
    }
    static int demandAccessibility(IBinder remote,String pkg,String expected,String signer,String[] selected,int mode,boolean global)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{in.writeInterfaceToken(DESCRIPTOR);in.writeString(pkg);in.writeString(expected);in.writeString(signer);in.writeStringArray(selected);in.writeInt(mode);in.writeInt(global?1:0);
            if(!remote.transact(DEMAND_ACCESSIBILITY,in,out,0))return AccessibilityRestoreBridge.PROVIDER_UNAVAILABLE;
            out.readException();int result=out.readInt();
            return result>=AccessibilityRestoreBridge.RESTORED&&result<=AccessibilityRestoreBridge.OUTCOME_UNVERIFIED?result:AccessibilityRestoreBridge.OUTCOME_UNVERIFIED;
        }finally{in.recycle();out.recycle();}
    }
    static String[] listPublisherShortcuts(IBinder remote,String pkg)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(DESCRIPTOR);in.writeString(pkg);
            if(!remote.transact(LIST_SHORTCUTS,in,out,0))return null;
            out.readException();return out.createStringArray();
        }finally{in.recycle();out.recycle();}
    }
    static int openPopup(IBinder remote,android.content.ComponentName selected)throws RemoteException {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(DESCRIPTOR);
            android.content.ComponentName.writeToParcel(selected,in);
            if(!remote.transact(OPEN_POPUP,in,out,0))return PlatformSplitPair.UNAVAILABLE;
            out.readException();return out.readInt();
        }finally{in.recycle();out.recycle();}
    }
    static int probeSplit(IBinder remote)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(DESCRIPTOR);
            if(!remote.transact(PROBE_SPLIT,in,out,0))return -1;
            out.readException();return out.readInt();
        }finally{in.recycle();out.recycle();}
    }

    static int openSplit(IBinder remote,android.content.ComponentName first,
                         android.content.ComponentName second)throws RemoteException {
        return splitResult(remote,first,second,false).result;
    }
    static PlatformSplitPair.PairResult splitResult(IBinder remote,android.content.ComponentName first,
                         android.content.ComponentName second,boolean verifyOnly)throws RemoteException {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(DESCRIPTOR);
            android.content.ComponentName.writeToParcel(first,in);
            android.content.ComponentName.writeToParcel(second,in);
            if(!remote.transact(verifyOnly?VERIFY_SPLIT_PAIR:OPEN_SPLIT,in,out,0))
                return new PlatformSplitPair.PairResult(PlatformSplitPair.UNAVAILABLE,"Authorized split service unavailable");
            out.readException();int code=out.readInt();
            return new PlatformSplitPair.PairResult(code,out.dataAvail()>0?out.readString():"Legacy split service response");
        }finally{in.recycle();out.recycle();}
    }

    static PackageChangePolicy.Dispatch setFrozenDetailed(IBinder remote,String pkg,boolean freeze) throws RemoteException {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try {
            in.writeInterfaceToken(DESCRIPTOR);
            in.writeString(pkg);in.writeInt(freeze?1:0);
            if(!remote.transact(SET_FROZEN_DETAILED,in,out,0))return PackageChangePolicy.Dispatch.NOT_DISPATCHED;
            out.readException();return PackageChangePolicy.Dispatch.fromWire(out.readInt());
        } finally {in.recycle();out.recycle();}
    }

    static boolean setFrozen(IBinder remote,String pkg,boolean freeze) throws RemoteException {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try {
            in.writeInterfaceToken(DESCRIPTOR);
            in.writeString(pkg);in.writeInt(freeze?1:0);
            if(!remote.transact(SET_FROZEN,in,out,0))return false;
            out.readException();
            return out.readInt()!=0;
        } finally {in.recycle();out.recycle();}
    }

    static int closeBackground(IBinder remote,String pkg) throws RemoteException {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(DESCRIPTOR);in.writeString(pkg);
            if(!remote.transact(CLOSE_BACKGROUND,in,out,0))return -1;
            out.readException();return out.readInt();
        }finally{in.recycle();out.recycle();}
    }

    static java.util.Set<String> notificationPackages(IBinder remote) throws RemoteException {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try {
            in.writeInterfaceToken(DESCRIPTOR);
            if(!remote.transact(NOTIFICATION_PACKAGES,in,out,0))return null;
            out.readException();
            String[] packages=out.createStringArray();
            return packages==null||packages.length>MAX_PACKAGES?null:new java.util.HashSet<>(java.util.Arrays.asList(packages));
        } finally {in.recycle();out.recycle();}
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

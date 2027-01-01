package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.*;
import android.telephony.TelephonyManager;
import android.telephony.ServiceState;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.io.InputStream;

/** Fixed subscription-scoped built-in Shizuku operation; never writes roaming/default SIM. */
public final class KeepDataBridge extends Binder {
    private static final String DESCRIPTOR="za.co.edgeswitch.sidebar.KeepDataBridge";
    private static final int ENABLE=IBinder.FIRST_CALL_TRANSACTION, DESTROY=16777115;
    static final int FAILED=0, ON=1, SET=2, AIRPLANE=3, RESTRICTED=4, UNSAFE_SIM=5, ROAMING=6, NETWORK_UNREADY=7, LEGACY_UNVERIFIABLE=8;
    private final Context app;
    private final int client;
    public KeepDataBridge(Context context){
        app=context;client=context.getApplicationInfo().uid;attachInterface(null,DESCRIPTOR);
    }
    @Override protected boolean onTransact(int code,Parcel in,Parcel reply,int flags)throws RemoteException{
        if(code!=ENABLE&&code!=DESTROY)return super.onTransact(code,in,reply,flags);
        int caller=Binder.getCallingUid();
        if(code==DESTROY){
            if(caller!=client&&caller!=android.os.Process.myUid())throw new SecurityException("Unexpected service owner");
            if(reply!=null)reply.writeNoException();System.exit(0);return true;
        }
        if(caller!=client||caller/100000!=0||reply==null)throw new SecurityException("Unexpected data control client");
        in.enforceInterface(DESCRIPTOR);int sub=in.readInt();
        if(sub<0||in.dataAvail()!=0)throw new IllegalArgumentException("Exact subscription required");
        int result=FAILED;
        long token=Binder.clearCallingIdentity();
        try{result=enable(sub);}
        finally{Binder.restoreCallingIdentity(token);}
        reply.writeNoException();reply.writeInt(result);return true;
    }
    private int enable(int sub){
        // Pre-33 has no reliable per-subscription, current registration API
        // with explicit location-data renunciation. Operator/network-type
        // properties can still look registered after the radio is unregistered.
        // Do not acquire telephony endpoints or attempt a write on those releases.
        if(Build.VERSION.SDK_INT<33)return LEGACY_UNVERIFIABLE;
        String stage="administrator";
        try{
            // Porter runs the authorized helper as shell (or its already-authorized
            // built-in root mode). The headless app context still attributes calls
            // to EdgeSwitch and has no TelephonyFrameworkInitializer, so the public
            // manager wrappers cannot be used here. Resolve only these two fixed
            // Android service interfaces; Android itself enforces Binder permission.
            UserManager users=app.getSystemService(UserManager.class);
            if(restricted(users))return RESTRICTED;
            stage="airplane";
            if(airplane())return AIRPLANE;
            stage="subscription";
            Endpoint subscriptions=new Endpoint("isub","com.android.internal.telephony.ISub");
            Endpoint phone=new Endpoint("phone","com.android.internal.telephony.ITelephony");
            int slot=confirmedSlot(subscriptions,sub);
            if(slot<0)return UNSAFE_SIM;
            int phoneId=subscriptions.number("getPhoneId",new Class<?>[]{int.class},sub);
            if(phoneId<0)return UNSAFE_SIM;
            stage="SIM state";
            if(!simReady(subscriptions,phone,slot))return UNSAFE_SIM;
            if(phone.flag("isDataEnabled",new Class<?>[]{int.class},sub))return ON;
            stage="network state";
            int network=networkStatus(phone,sub,slot,phoneId);
            if(network!=ON)return network;
            // Recheck all scopes before the single, exact-subscription USER write.
            stage="final airplane";
            if(airplane())return AIRPLANE;
            if(restricted(users))return RESTRICTED;
            stage="final subscription";
            if(confirmedSlot(subscriptions,sub)!=slot
                    ||subscriptions.number("getPhoneId",new Class<?>[]{int.class},sub)!=phoneId
                    ||!simReady(subscriptions,phone,slot))return UNSAFE_SIM;
            stage="final network";
            network=networkStatus(phone,sub,slot,phoneId);
            if(network!=ON)return network;
            // The subscription is explicit; never run the unscoped "cmd phone
            // data enable" command, which can target a changing default SIM.
            stage="exact user data enable";
            if(Build.VERSION.SDK_INT>=31){
                try{
                    phone.call("setDataEnabledForReason",new Class<?>[]{int.class,int.class,boolean.class,String.class},
                            sub,TelephonyManager.DATA_ENABLED_REASON_USER,true,"com.android.shell");
                }catch(NoSuchMethodException earlierAndroid){
                    // Android 12 exposed exactly this three-argument method.
                    // Never try another path after any permission/operation failure.
                    phone.call("setDataEnabledForReason",new Class<?>[]{int.class,int.class,boolean.class},
                            sub,TelephonyManager.DATA_ENABLED_REASON_USER,true);
                }
            }else phone.call("setUserDataEnabled",new Class<?>[]{int.class,boolean.class},sub,true);
            stage="verification";
            return phone.flag("isDataEnabled",new Class<?>[]{int.class},sub)?ON:SET;
        }catch(Exception denied){
            Throwable cause=denied instanceof java.lang.reflect.InvocationTargetException&&denied.getCause()!=null?denied.getCause():denied;
            android.util.Log.w("EdgeKeepData","Exact data operation refused at "+stage+" ("+cause.getClass().getSimpleName()+")");
            return FAILED;
        }
    }
    private static final Class<?>[] NONE=new Class<?>[0];
    /** Fixed interface reflection in the already-authorized headless user service. */
    private static final class Endpoint {
        final Class<?> type;final Object proxy;
        Endpoint(String service,String name)throws Exception{
            IBinder remote=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,service);
            if(remote==null||!remote.isBinderAlive())throw new IllegalStateException("Missing Android telephony service");
            type=Class.forName(name);
            proxy=Class.forName(name+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,remote);
            if(proxy==null)throw new IllegalStateException("Missing Android telephony interface");
        }
        Object call(String name,Class<?>[] types,Object... args)throws Exception{
            Method method=type.getMethod(name,types);return method.invoke(proxy,args);
        }
        int number(String n,Class<?>[] types,Object... args)throws Exception{return (Integer)call(n,types,args);}
        boolean flag(String n,Class<?>[] types,Object... args)throws Exception{return (Boolean)call(n,types,args);}
    }
    private static boolean restricted(UserManager users){
        return users==null||users.isManagedProfile()||users.hasUserRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS);
    }
    private int confirmedSlot(Endpoint subscriptions,int sub)throws Exception{
        if(sub<0)return -1;
        int def=subscriptions.number("getDefaultDataSubId",NONE);
        int active=subscriptions.number("getActiveDataSubscriptionId",NONE);
        int[] activeIds=(int[])subscriptions.call("getActiveSubIdList",new Class<?>[]{boolean.class},false);
        if(activeIds==null)return -1;
        boolean present=false;for(int id:activeIds)if(id==sub){present=true;break;}
        int modems=0;
        if(active<0){
            // Allow missing active-data identity only for a confirmed one-modem,
            // one-subscription configuration. The property-backed public call
            // can be unavailable in a headless process; never guess then.
            try{TelephonyManager t=app.getSystemService(TelephonyManager.class);if(t!=null)modems=t.getActiveModemCount();}
            catch(RuntimeException unavailable){return -1;}
        }
        if(!KeepDataPolicy.exact(sub,def,active,present,activeIds.length,modems))return -1;
        return subscriptions.number("getSlotIndex",new Class<?>[]{int.class},sub);
    }
    private static boolean simReady(Endpoint subscriptions,Endpoint phone,int slot)throws Exception{
        int state;
        try{state=phone.number("getSimStateForSlotIndex",new Class<?>[]{int.class},slot);}
        catch(NoSuchMethodException earlierAndroid){state=subscriptions.number("getSimStateForSlotIndex",new Class<?>[]{int.class},slot);}
        // Android public getSimState normalizes platform LOADED (10) to READY.
        return state==TelephonyManager.SIM_STATE_READY||state==10;
    }
    private static boolean airplane()throws Exception{
        // Fixed read-only Android shell command; global Settings provider rejects
        // the headless app's inherited attribution. No setting modification here.
        String value=read(new String[]{"/system/bin/settings","get","global","airplane_mode_on"});
        if(!"0".equals(value)&&!"1".equals(value))throw new IllegalStateException("Airplane state unavailable");
        return "1".equals(value);
    }
    private static int networkStatus(Endpoint phone,int sub,int slot,int phoneId)throws Exception{
        // Android TelephonyManager's network operator and roaming reads are
        // backed by these per-phone properties. Use the exact confirmed phone ID;
        // don't request subscriber IDs, GPS fixes or network scans.
        String[] operators=read(new String[]{"/system/bin/getprop","gsm.operator.numeric"}).split(",",-1);
        String[] roaming=read(new String[]{"/system/bin/getprop","gsm.operator.isroaming"}).split(",",-1);
        if(phoneId<0||phoneId>=operators.length||phoneId>=roaming.length)return NETWORK_UNREADY;
        if("true".equalsIgnoreCase(roaming[phoneId]))return ROAMING;
        if(!operators[phoneId].matches("[0-9]{5,6}")||!"false".equalsIgnoreCase(roaming[phoneId]))return NETWORK_UNREADY;
        if(Build.VERSION.SDK_INT<33)return LEGACY_UNVERIFIABLE;
        // On newer Android verify current registered service as well; explicitly
        // renounce coarse AND fine location in the native method. Only inspect
        // network registration and roaming booleans, no location data or history.
        Class<?>[] signature={int.class,boolean.class,boolean.class,String.class,String.class};
        ServiceState state;
        try{state=(ServiceState)phone.call("getServiceStateForSubscriber",signature,sub,true,true,"com.android.shell",null);}
        catch(NoSuchMethodException newerAndroid){state=(ServiceState)phone.call("getServiceStateForSlot",signature,slot,true,true,"com.android.shell",null);}
        if(state!=null&&state.getRoaming())return ROAMING;
        return state!=null&&state.getState()==ServiceState.STATE_IN_SERVICE?ON:NETWORK_UNREADY;
    }
    private static String read(String[] command)throws Exception{
        java.lang.Process process=null;
        try{
            process=new ProcessBuilder(command).redirectErrorStream(true).start();
            if(!process.waitFor(1500,TimeUnit.MILLISECONDS)||process.exitValue()!=0)
                throw new IllegalStateException("Android state unavailable");
            try(InputStream stream=process.getInputStream()){
                byte[] output=new byte[256];
                int n=0;
                while(n<output.length){int count=stream.read(output,n,output.length-n);if(count<0)break;if(count==0)continue;n+=count;}
                if(n==0||n==output.length&&stream.read()!=-1)throw new IllegalStateException("Android state incomplete");
                return new String(output,0,n,java.nio.charset.StandardCharsets.UTF_8).trim();
            }
        }finally{if(process!=null)process.destroyForcibly();}
    }
    static int restore(IBinder binder,int sub)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{in.writeInterfaceToken(DESCRIPTOR);in.writeInt(sub);
            if(!binder.transact(ENABLE,in,out,0))return FAILED;
            out.readException();return out.readInt();}
        finally{in.recycle();out.recycle();}
    }
}

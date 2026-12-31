package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.os.*;
import android.provider.Settings;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

/** Fixed subscription-scoped built-in Shizuku operation; never writes roaming/default SIM. */
public final class KeepDataBridge extends Binder {
    private static final String DESCRIPTOR="za.co.edgeswitch.sidebar.KeepDataBridge";
    private static final int ENABLE=IBinder.FIRST_CALL_TRANSACTION, DESTROY=16777115;
    static final int FAILED=0, ON=1, SET=2, AIRPLANE=3, RESTRICTED=4, UNSAFE_SIM=5, ROAMING=6;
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
        try{
            // Permission and package identity are the already authorized
            // built-in server process. No runtime permission is granted to EdgeSwitch.
            Context privileged=app.createPackageContext("com.android.shell",0);
            UserManager users=privileged.getSystemService(UserManager.class);
            if(users==null||users.isManagedProfile()||users.hasUserRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS))return RESTRICTED;
            if(airplane(privileged))return AIRPLANE;
            SubscriptionManager subscriptions=privileged.getSystemService(SubscriptionManager.class);
            TelephonyManager base=privileged.getSystemService(TelephonyManager.class);
            if(subscriptions==null||base==null||!exact(subscriptions,base,sub))return UNSAFE_SIM;
            int slot=SubscriptionManager.getSlotIndex(sub);
            if(slot<0||base.getSimState(slot)!=TelephonyManager.SIM_STATE_READY)return UNSAFE_SIM;
            TelephonyManager phone=base.createForSubscriptionId(sub);
            if(phone.isDataEnabled())return ON;
            // Empty operator means network/roaming state cannot be established.
            // Do not collect/store the operator value or any subscriber identifiers.
            if(phone.isNetworkRoaming()||phone.getNetworkOperator().isEmpty())return ROAMING;
            if(airplane(privileged))return AIRPLANE;
            if(users.hasUserRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS))return RESTRICTED;
            if(!KeepDataPolicy.canRestore(true,airplane(privileged),users.hasUserRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS),phone.isNetworkRoaming(),!phone.getNetworkOperator().isEmpty(),exact(subscriptions,base,sub)))return UNSAFE_SIM;
            // Explicit user-data reason for this exact subscription. Carrier,
            // thermal and policy reasons, APN, roaming, Wi-Fi and airplane state
            // remain entirely under Android's own management.
            if(Build.VERSION.SDK_INT>=31)phone.setDataEnabledForReason(TelephonyManager.DATA_ENABLED_REASON_USER,true);
            else phone.setDataEnabled(true);
            return phone.isDataEnabled()?ON:SET;
        }catch(Exception denied){return FAILED;}
    }
    private static boolean airplane(Context c){return Settings.Global.getInt(c.getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0)!=0;}
    private static boolean exact(SubscriptionManager subscriptions,TelephonyManager base,int sub){
        if(!SubscriptionManager.isValidSubscriptionId(sub))return false;
        int active=SubscriptionManager.getActiveDataSubscriptionId();
        // A disconnected confirmed single-modem/single-SIM device may have
        // no active data subscription while its switch is off. Never guess
        // when the modem count or active subscription identity is ambiguous.
        return KeepDataPolicy.exact(sub,SubscriptionManager.getDefaultDataSubscriptionId(),active,
                subscriptions.isActiveSubscriptionId(sub),
                active>=0?0:subscriptions.getActiveSubscriptionInfoCount(),
                active>=0?0:base.getActiveModemCount());
    }
    static int restore(IBinder binder,int sub)throws RemoteException{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{in.writeInterfaceToken(DESCRIPTOR);in.writeInt(sub);
            if(!binder.transact(ENABLE,in,out,0))return FAILED;
            out.readException();return out.readInt();}
        finally{in.recycle();out.recycle();}
    }
}

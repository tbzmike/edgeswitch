import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Looper;
import android.os.UserHandle;
import android.os.UserManager;
import android.os.IBinder;
import android.provider.Settings;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import java.lang.reflect.*;

public class ShellDataProbe {
    interface Operation { Object run() throws Throwable; }
    static Object step(String label, Operation op) {
        try { Object value=op.run(); System.out.println("PROBE PASS "+label+" = "+value); return value; }
        catch(Throwable e) { if(e instanceof InvocationTargetException) e=((InvocationTargetException)e).getCause(); System.out.println("PROBE FAIL "+label+" = "+e); e.printStackTrace(System.out); return null; }
    }
    static Object reflect(Object o,String name,Class<?>[] types,Object...args)throws Throwable {return o.getClass().getMethod(name,types).invoke(o,args);}
    static Object svc(String descriptor,String name)throws Throwable {
        Class<?> sm=Class.forName("android.os.ServiceManager");
        IBinder b=(IBinder)sm.getMethod("getService",String.class).invoke(null,name);
        return Class.forName(descriptor+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,b);
    }
    static void inspect(String tag, Context ctx,int sub) {
        if(ctx==null)return;
        step(tag+".uid",()->ctx.getApplicationInfo().uid);
        step(tag+".pkg",()->ctx.getPackageName());
        step(tag+".opPkg",()->ctx.getOpPackageName());
        step(tag+".attribution",()->ctx.getAttributionSource());
        UserManager um=(UserManager)step(tag+".UserManager",()->ctx.getSystemService(UserManager.class));
        if(um!=null) {
            step(tag+".managed",()->um.isManagedProfile());
            step(tag+".restricted",()->um.hasUserRestriction(UserManager.DISALLOW_CONFIG_MOBILE_NETWORKS));
        }
        step(tag+".airplaneMode",()->Settings.Global.getInt(ctx.getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0));
        SubscriptionManager sm=(SubscriptionManager)step(tag+".Subscriptions",()->ctx.getSystemService(SubscriptionManager.class));
        TelephonyManager tm=(TelephonyManager)step(tag+".Telephony",()->ctx.getSystemService(TelephonyManager.class));
        if(sm!=null) {
            step(tag+".activeSub",()->sm.isActiveSubscriptionId(sub));
            step(tag+".activeCount",()->sm.getActiveSubscriptionInfoCount());
        }
        if(tm!=null) {
            step(tag+".modemCount",()->tm.getActiveModemCount());
            step(tag+".simState",()->tm.getSimState(SubscriptionManager.getSlotIndex(sub)));
            TelephonyManager phone=tm.createForSubscriptionId(sub);
            step(tag+".networkRoaming",()->phone.isNetworkRoaming());
            step(tag+".networkRegistered",()->!phone.getNetworkOperator().isEmpty());
            step(tag+".switch",()->phone.isDataEnabled());
        }
    }
    public static void main(String[] args)throws Throwable {
        System.out.println("PROBE UID "+android.os.Process.myUid());
        if(android.os.Process.myUid()!=2000)throw new SecurityException("Expected disposable shell UID");
        if(Looper.getMainLooper()==null)Looper.prepareMainLooper();
        Class<?> at=Class.forName("android.app.ActivityThread");
        Object thread=at.getMethod("systemMain").invoke(null);
        Context sys=(Context)at.getMethod("getSystemContext").invoke(thread);
        UserHandle user=(UserHandle)UserHandle.class.getMethod("of",int.class).invoke(null,0);
        Method create=Context.class.getMethod("createPackageContextAsUser",String.class,int.class,UserHandle.class);
        Context app=(Context)create.invoke(sys,"za.co.edgeswitch.sidebar",Context.CONTEXT_INCLUDE_CODE|Context.CONTEXT_IGNORE_SECURITY,user);
        Context originalApp=app;
        Context madeApp=(Context)step("makeApplication",()->{
            Field info=originalApp.getClass().getDeclaredField("mPackageInfo");info.setAccessible(true);
            Object loaded=info.get(originalApp);
            Method make=loaded.getClass().getDeclaredMethod("makeApplication",boolean.class,Instrumentation.class);make.setAccessible(true);
            Application instance=(Application)make.invoke(loaded,true,null);
            Field initial=at.getDeclaredField("mInitialApplication");initial.setAccessible(true);initial.set(thread,instance);
            return instance;
        });
        if(madeApp!=null)app=madeApp;
        final Context actual=app;
        Object subv=step("defaultData",()->SubscriptionManager.getDefaultDataSubscriptionId());
        int sub=subv instanceof Integer?(Integer)subv:-1;
        step("activeData",()->SubscriptionManager.getActiveDataSubscriptionId());
        step("slot",()->SubscriptionManager.getSlotIndex(sub));
        Context shell=(Context)step("app.createShell",()->actual.createPackageContext("com.android.shell",0));
        Context direct=(Context)step("sys.createShell",()->create.invoke(sys,"com.android.shell",0,user));
        inspect("app",actual,sub);
        inspect("shell",shell,sub);
        inspect("direct",direct,sub);
        Object subBinder=step("ISub",()->svc("com.android.internal.telephony.ISub","isub"));
        Object telBinder=step("ITelephony",()->svc("com.android.internal.telephony.ITelephony","phone"));
        if(subBinder!=null) {
            step("ISub.methods",()->java.util.Arrays.toString(java.util.Arrays.stream(subBinder.getClass().getMethods()).filter(m->m.getName().matches("getDefaultDataSubId|getActiveDataSubscriptionId|isActiveSubId|getActiveSubInfoCount|getActiveSubIdList|getSlotIndex")).map(Method::toGenericString).toArray()));
            step("ISub.default",()->reflect(subBinder,"getDefaultDataSubId",new Class<?>[]{}));
            step("ISub.active",()->reflect(subBinder,"getActiveDataSubscriptionId",new Class<?>[]{}));
            step("ISub.activeSub",()->reflect(subBinder,"isActiveSubId",new Class<?>[]{int.class,String.class,String.class},sub,"com.android.shell",null));
        }
        if(telBinder!=null)step("ITelephony.methods",()->java.util.Arrays.toString(java.util.Arrays.stream(telBinder.getClass().getMethods()).filter(m->m.getName().matches("setDataEnabledForReason|isDataEnabled|getDataEnabled|getSimStateForSlotIndex|getNetworkRoaming|getDataEnabledForReason")).map(Method::toGenericString).toArray()));
        // DISPOSABLE synthetic emulator only: restore its confirmed default SIM
        // after the test shell switched it off. No real handset/subscriber data.
        if(sub>=0&&SubscriptionManager.getDefaultDataSubscriptionId()==sub&&SubscriptionManager.getActiveDataSubscriptionId()==sub) {
            if(shell!=null)step("shell.setDataEnabledForReason",()->{
                TelephonyManager phone=shell.getSystemService(TelephonyManager.class).createForSubscriptionId(sub);
                if(phone.getNetworkOperator().isEmpty()||phone.isNetworkRoaming())throw new IllegalStateException("Unexpected emulator state");
                phone.setDataEnabledForReason(TelephonyManager.DATA_ENABLED_REASON_USER,true);return phone.isDataEnabled();
            });
            if(telBinder!=null)step("ITelephony.setDataEnabledForReason",()->reflect(telBinder,"setDataEnabledForReason",new Class<?>[]{int.class,int.class,boolean.class,String.class},sub,TelephonyManager.DATA_ENABLED_REASON_USER,true,"com.android.shell"));
        }
        System.exit(0);
    }
}
import android.os.IBinder;
import android.telephony.TelephonyManager;
import android.telephony.ServiceState;
import java.lang.reflect.*;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.io.*;

public class ShellDataProbe {
    static Object call(Object o,String name,Class<?>[] args,Object...vals)throws Throwable {
        Method m=o.getClass().getMethod(name,args);
        try{return m.invoke(o,vals);}
        catch(InvocationTargetException e){throw e.getCause();}
    }
    static Object svc(String descriptor,String name)throws Throwable {
        Class<?> sm=Class.forName("android.os.ServiceManager");
        IBinder b=(IBinder)sm.getMethod("getService",String.class).invoke(null,name);
        if(b==null||!b.pingBinder())throw new IllegalStateException("Unavailable service "+name);
        return Class.forName(descriptor+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,b);
    }
    static String read(String...argv)throws Exception{
        java.lang.Process p=new ProcessBuilder(argv).redirectErrorStream(true).start();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try {
            if(!p.waitFor(3,TimeUnit.SECONDS)||p.exitValue()!=0)throw new IOException("Read unavailable");
            byte[] b=new byte[256];int n;while((n=p.getInputStream().read(b))!=-1){out.write(b,0,n);if(out.size()>1024)throw new IOException("Read too long");}
            return new String(out.toByteArray(),"UTF-8").trim();
        }finally{p.destroy();}
    }
    static boolean ready(int state){return state==5||state==10;}
    static void require(boolean x,String label){if(!x)throw new AssertionError(label);}
    static Class<?>[] EMPTY=new Class<?>[]{};
    static Class<?>[] INT=new Class<?>[]{int.class};
    static Class<?>[] BOOL=new Class<?>[]{boolean.class};
    static Class<?>[] SERVICE_STATE=new Class<?>[]{int.class,boolean.class,boolean.class,String.class,String.class};
    static Class<?>[] SET=new Class<?>[]{int.class,int.class,boolean.class,String.class};
    static String field(String prop,int phone)throws Exception{
        String[] list=read("/system/bin/getprop",prop).split(",",-1);
        if(phone<0||phone>=list.length)return "";
        return list[phone].trim();
    }
    public static void main(String[] args)throws Throwable {
        require(android.os.Process.myUid()==2000,"Synthetic shell UID");
        require("1".equals(read("/system/bin/getprop","ro.kernel.qemu")),"Disposable emulator only");
        Object isub=svc("com.android.internal.telephony.ISub","isub");
        Object phone=svc("com.android.internal.telephony.ITelephony","phone");
        int discovered=-1;
        for(int i=0;i<90;i++){
            int current=(Integer)call(isub,"getDefaultDataSubId",EMPTY);
            int currentActive=(Integer)call(isub,"getActiveDataSubscriptionId",EMPTY);
            if(current>=0&&current==currentActive){
                int s=(Integer)call(isub,"getSlotIndex",INT,current);
                int p=(Integer)call(isub,"getPhoneId",INT,current);
                if(s>=0&&p>=0&&ready((Integer)call(phone,"getSimStateForSlotIndex",INT,s))
                    &&field("gsm.operator.numeric",p).matches("[0-9]{5,6}")&&"false".equals(field("gsm.operator.isroaming",p))){discovered=current;break;}
            }
            Thread.sleep(1000);
        }
        final int sub=discovered;require(sub>=0,"Waited for actual active/default registered SIM");
        int active=(Integer)call(isub,"getActiveDataSubscriptionId",EMPTY);
        int phoneId=(Integer)call(isub,"getPhoneId",INT,sub);
        int slot=(Integer)call(isub,"getSlotIndex",INT,sub);
        int[] ids=(int[])call(isub,"getActiveSubIdList",BOOL,false);
        boolean enabled=(Boolean)call(phone,"isDataEnabled",INT,sub);
        int sim=(Integer)call(phone,"getSimStateForSlotIndex",INT,slot);
        String airplane=read("/system/bin/settings","get","global","airplane_mode_on");
        String operator=field("gsm.operator.numeric",phoneId);
        String roam=field("gsm.operator.isroaming",phoneId);
        System.out.println("PROBE identity default="+sub+" active="+active+" phoneId="+phoneId+" slot="+slot+" activeIDs="+Arrays.toString(ids)+" simRaw="+sim+" simReady="+ready(sim)+" dataEnabled="+enabled+" airplane="+airplane+" operatorRegistered="+operator.matches("[0-9]{5,6}")+" roaming="+roam);
        boolean ssOk=false; boolean ssAvailable=false; boolean ssRegistered=false; boolean ssRoaming=true;
        String[] methods=Arrays.stream(phone.getClass().getMethods()).filter(m->m.getName().toLowerCase().contains("servicestate")).map(Method::toGenericString).toArray(String[]::new);
        System.out.println("PROBE ServiceState methods="+Arrays.toString(methods));
        try {
            ServiceState state=android.os.Build.VERSION.SDK_INT>=36
                ?(ServiceState)call(phone,"getServiceStateForSlot",SERVICE_STATE,slot,true,true,"com.android.shell",null)
                :(ServiceState)call(phone,"getServiceStateForSubscriber",SERVICE_STATE,sub,true,true,"com.android.shell",null);
            ssAvailable=state!=null;
            if(state!=null){ssRegistered=state.getState()==ServiceState.STATE_IN_SERVICE;ssRoaming=state.getRoaming();ssOk=ssRegistered&&!ssRoaming;}
            System.out.println("PROBE ServiceState available="+ssAvailable+" registered="+ssRegistered+" roaming="+ssRoaming+" valid="+ssOk);
        }catch(Throwable e){System.out.println("PROBE ServiceState unavailable: "+e);}
        require(sub>=0&&active==sub&&phoneId>=0&&slot>=0&&Arrays.stream(ids).anyMatch(n->n==sub),"Exact active/default data subscription");
        require(ready(sim),"Confirmed ready or loaded SIM");
        require("0".equals(airplane),"Airplane mode disabled");
        
        require(operator.matches("[0-9]{5,6}")&&"false".equals(roam),"Per-phone property registration/nonroaming proof");
        if(ssAvailable)require(ssOk,"ServiceState confirms registered and not roaming");
        if(enabled){
            call(phone,"setDataEnabledForReason",SET,sub,TelephonyManager.DATA_ENABLED_REASON_USER,false,"com.android.shell");
            for(int i=0;i<25&&(Boolean)call(phone,"isDataEnabled",INT,sub);i++)Thread.sleep(200);
        }
        require(!(Boolean)call(phone,"isDataEnabled",INT,sub),"Data switch confirmed OFF before restore");
        require((Integer)call(isub,"getDefaultDataSubId",EMPTY)==sub&&(Integer)call(isub,"getActiveDataSubscriptionId",EMPTY)==sub&&(Integer)call(isub,"getPhoneId",INT,sub)==phoneId,"Exact target still current");
        call(phone,"setDataEnabledForReason",SET,sub,TelephonyManager.DATA_ENABLED_REASON_USER,true,"com.android.shell");
        boolean restored=false;
        for(int i=0;i<25;i++){
            if((Boolean)call(phone,"isDataEnabled",INT,sub)){restored=true;break;}
            Thread.sleep(200);
        }
        require(restored,"Actual exact Binder switch restoration");
        require((Integer)call(isub,"getDefaultDataSubId",EMPTY)==sub,"Default subscription unchanged");
        System.out.println("EXACT DATA RESTORE VERIFIED: exact Binder/user reason, per-phone registered/nonroaming, switch OFF->ON.");
        System.exit(0);
    }
}
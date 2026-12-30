package za.co.edgeswitch.sidebar;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import android.os.IBinder;
import android.os.Process;
import java.util.Arrays;

/** Disposable synthetic emulator test only. No production entry point; fixed fixture package. */
public final class GracefulExperiment {
    private static final String PKG="za.co.edgeswitch.a11yfixture";
    public static void main(String[] args)throws Exception{
        if(Process.myUid()!=2000||args.length==0)throw new SecurityException("Disposable shell fixture only");
        Class<?> vmType=Class.forName("dalvik.system.VMRuntime");
        Object vm=vmType.getDeclaredMethod("getRuntime").invoke(null);
        vmType.getDeclaredMethod("setHiddenApiExemptions",String[].class).invoke(vm,(Object)new String[]{
            "Landroid/os/ServiceManager;","Landroid/content/pm/IPackageManager"});
        IBinder binder=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"package");
        Class<?> api=Class.forName("android.content.pm.IPackageManager");
        Object pm=Class.forName("android.content.pm.IPackageManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,binder);
        if("disable".equals(args[0])&&args.length==1){
            api.getMethod("setApplicationEnabledSetting",String.class,int.class,int.class,int.class,String.class)
                .invoke(pm,PKG,PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,PackageManager.DONT_KILL_APP,0,"shell:2000");
            int enabled=(int)api.getMethod("getApplicationEnabledSetting",String.class,int.class).invoke(pm,PKG,0);
            if(enabled!=PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER)throw new IllegalStateException("Did not disable synthetic package");
            System.out.println("CONFIRMED_DISABLED_USER_NO_KILL_FLAG");
            return;
        }
        if("signer".equals(args[0])&&args.length==1){
            PackageInfo info;
            try{info=(PackageInfo)api.getMethod("getPackageInfo",String.class,long.class,int.class)
                    .invoke(pm,PKG,(long)PackageManager.GET_SIGNING_CERTIFICATES,0);}
            catch(NoSuchMethodException e){info=(PackageInfo)api.getMethod("getPackageInfo",String.class,int.class,int.class)
                    .invoke(pm,PKG,PackageManager.GET_SIGNING_CERTIFICATES,0);}
            String signer=AccessibilityIdentity.signer(info);
            if(signer==null)throw new IllegalStateException("Synthetic fixture unavailable");
            System.out.println(signer);
            return;
        }
        if("restore".equals(args[0])&&args.length>=4&&args.length<=5){
            String[] chosen=Arrays.copyOfRange(args,3,args.length);
            for(String name:chosen)if(!name.equals(PKG+"/"+PKG+".First")&&!name.equals(PKG+"/"+PKG+".Second"))throw new SecurityException("Unselected synthetic component");
            if(!AccessibilityRestoreBridge.restore(PKG,args[1],args[2],chosen,0))throw new IllegalStateException("Narrow authorized bridge declined");
            System.out.println("CONFIRMED_RESTORE_OF_OBSERVED_NATURAL_LOSS");
            return;
        }
        throw new IllegalArgumentException("Unsupported fixture operation");
    }
}

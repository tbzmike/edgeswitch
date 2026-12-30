package za.co.edgeswitch.verify;

import android.os.IBinder;
import android.os.Process;
import android.os.Build;
import android.content.pm.PackageInfo;
import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;

/** Read-only, disposable-emulator-only probe of genuine Android native policy.
 * It neither changes an AppOp nor invokes any permission mutation. */
public final class NativePolicyProbe {
    private static final String PKG="za.co.edgeswitch.a11yfixture";
    private interface Probe {Object read()throws Exception;}
    private static void show(String title,Probe p){
        try{System.out.println(title+" = "+String.valueOf(p.read()));}
        catch(Throwable e){while(e instanceof InvocationTargetException&&e.getCause()!=null)e=e.getCause();
            System.out.println(title+" = ERROR "+e.getClass().getName()+": "+String.valueOf(e.getMessage()));}
    }
    private static Object binder(String service,String api)throws Exception{
        IBinder b=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,service);
        if(b==null)throw new IllegalStateException("Binder unavailable "+service);
        return Class.forName(api+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,b);
    }
    private static int uid()throws Exception{
        Class<?> pm=Class.forName("android.content.pm.IPackageManager");
        Object p=binder("package","android.content.pm.IPackageManager");
        PackageInfo info;
        try{info=(PackageInfo)pm.getMethod("getPackageInfo",String.class,long.class,int.class).invoke(p,PKG,0L,0);}
        catch(NoSuchMethodException old){info=(PackageInfo)pm.getMethod("getPackageInfo",String.class,int.class,int.class).invoke(p,PKG,0,0);}
        if(info==null||info.applicationInfo==null)throw new IllegalStateException("Synthetic package missing");
        return info.applicationInfo.uid;
    }
    public static void main(String[] ignored)throws Exception{
        if(Process.myUid()!=0&&Process.myUid()!=2000)throw new IllegalStateException("Emulator shell/root only");
        Class<?> runtime=Class.forName("dalvik.system.VMRuntime");
        Object vm=runtime.getDeclaredMethod("getRuntime").invoke(null);
        runtime.getDeclaredMethod("setHiddenApiExemptions",String[].class).invoke(vm,(Object)new String[]{
          "Landroid/os/ServiceManager;","Landroid/app/AppOpsManager;","Landroid/content/pm/IPackageManager",
          "Lcom/android/internal/app/IAppOpsService;","Landroid/view/accessibility/IAccessibilityManager",
          "Landroid/permission/flags/Flags;","Lcom/android/permission/flags/Flags;","Landroid/security/Flags;","Landroid/app/ecm/IEnhancedConfirmationManager"});
        System.out.println("Read-only actual Android policy / API "+Build.VERSION.SDK_INT+" / uid "+Process.myUid());
        show("Official permission flag",()->Class.forName("android.permission.flags.Flags").getMethod("enhancedConfirmationModeApisEnabled").invoke(null));
        show("Module permission flag",()->Class.forName("com.android.permission.flags.Flags").getMethod("enhancedConfirmationModeApisEnabled").invoke(null));
        show("Security extend ECM flag",()->Class.forName("android.security.Flags").getMethod("extendEcmToAllSettings").invoke(null));
        show("Native accessibility resource field",()->Class.forName("android.app.AppOpsManager").getField("OPSTR_BIND_ACCESSIBILITY_SERVICE").get(null));
        show("Native restricted AppOps",()->{
            Class<?> api=Class.forName("com.android.internal.app.IAppOpsService");
            int op=Class.forName("android.app.AppOpsManager").getField("OP_ACCESS_RESTRICTED_SETTINGS").getInt(null);
            return api.getMethod("checkOperation",int.class,int.class,String.class).invoke(binder("appops",api.getName()),op,uid(),PKG);
        });
        show("Native DPM allow",()->{
            Class<?> a=Class.forName("android.view.accessibility.IAccessibilityManager");
            return a.getMethod("isAccessibilityTargetAllowed",String.class,int.class,int.class).invoke(binder("accessibility",a.getName()),PKG,uid(),0);
        });
        show("Native ECM isRestricted",()->{
            Class<?> a=Class.forName("android.app.ecm.IEnhancedConfirmationManager");
            String resource=(String)Class.forName("android.app.AppOpsManager").getField("OPSTR_BIND_ACCESSIBILITY_SERVICE").get(null);
            return a.getMethod("isRestricted",String.class,String.class,int.class).invoke(binder("ecm_enhanced_confirmation",a.getName()),PKG,resource,0);
        });
    }
}

package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.accessibilityservice.AccessibilityService;
import android.content.pm.*;
import android.os.Build;
import android.os.IBinder;
import android.os.Process;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Fixed privileged operation. No permission grant, global switch, app enable or arbitrary command.
 * An OEM/Android policy check that cannot be proved means no restoration. */
public final class AccessibilityRestoreBridge {
    private static final String KEY="enabled_accessibility_services";
    private static final String GLOBAL="accessibility_enabled";
    private static final String SUCCESS="EDGE_ACCESSIBILITY_RESTORE_OK";
    private AccessibilityRestoreBridge(){}
    private static Object service(String name,String api)throws Exception{
        Class<?> sm=Class.forName("android.os.ServiceManager");
        IBinder binder=(IBinder)sm.getMethod("getService",String.class).invoke(null,name);
        if(binder==null)throw new IllegalStateException();
        return Class.forName(api+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,binder);
    }
    private static Object invokeFlags(Class<?> api,Object object,String method,Class<?> kind,Object id,long flags,int user)throws Exception{
        try{return api.getMethod(method,kind,long.class,int.class).invoke(object,id,flags,user);}
        catch(NoSuchMethodException legacy){return api.getMethod(method,kind,int.class,int.class).invoke(object,id,(int)flags,user);}
    }
    private static boolean targetAllowed(String pkg,int uid)throws Exception{
        Class<?> a11y=Class.forName("android.view.accessibility.IAccessibilityManager");
        Object a=service("accessibility","android.view.accessibility.IAccessibilityManager");
        // This is Android's own admin permission guard. Older/OEM signatures
        // unavailable or rejected -> fail closed, not an inferred allow.
        if(!Boolean.TRUE.equals(a11y.getMethod("isAccessibilityTargetAllowed",String.class,int.class,int.class).invoke(a,pkg,uid,0)))return false;
        if(Build.VERSION.SDK_INT>=33){
            // On Android 15+ MODE_DEFAULT may be subject to ECM heuristics.
            // Only the explicitly allowed mode shows the restriction has been cleared.
            int op=AppOpsManager.class.getField("OP_ACCESS_RESTRICTED_SETTINGS").getInt(null);
            Class<?> ops=Class.forName("com.android.internal.app.IAppOpsService");
            Object o=service("appops","com.android.internal.app.IAppOpsService");
            int mode=(int)ops.getMethod("checkOperation",int.class,int.class,String.class).invoke(o,op,uid,pkg);
            if(mode!=AppOpsManager.MODE_ALLOWED)return false;
        }
        return true;
    }
    private static boolean verifiedTarget(String pkg,String signer,Set<String> additions)throws Exception{
        Class<?> pmApi=Class.forName("android.content.pm.IPackageManager");
        Object pm=service("package","android.content.pm.IPackageManager");
        long flags=PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.GET_SIGNING_CERTIFICATES;
        PackageInfo info=(PackageInfo)invokeFlags(pmApi,pm,"getPackageInfo",String.class,pkg,flags,0);
        if(info==null||info.applicationInfo==null||!info.applicationInfo.enabled
                ||!Objects.equals(signer,AccessibilityIdentity.signer(info)))return false;
        int appState=(int)pmApi.getMethod("getApplicationEnabledSetting",String.class,int.class).invoke(pm,pkg,0);
        if(appState!=PackageManager.COMPONENT_ENABLED_STATE_DEFAULT&&appState!=PackageManager.COMPONENT_ENABLED_STATE_ENABLED)return false;
        // The system can bind non-exported accessibility services. Require its
        // declared accessibility action and binding permission instead of an
        // exported bit; an arbitrary raw Settings component is not evidence.
        Intent discovery=new Intent(AccessibilityService.SERVICE_INTERFACE).setPackage(pkg);
        Object slice;
        try{slice=pmApi.getMethod("queryIntentServices",Intent.class,String.class,long.class,int.class)
                .invoke(pm,discovery,null,(long)PackageManager.MATCH_DISABLED_COMPONENTS,0);}
        catch(NoSuchMethodException legacy){slice=pmApi.getMethod("queryIntentServices",Intent.class,String.class,int.class,int.class)
                .invoke(pm,discovery,null,PackageManager.MATCH_DISABLED_COMPONENTS,0);}
        if(slice==null)return false;
        List<?> services=(List<?>)slice.getClass().getMethod("getList").invoke(slice);
        Set<String> declared=new HashSet<>();
        for(Object item:services)if(item instanceof ResolveInfo){
            ServiceInfo si=((ResolveInfo)item).serviceInfo;
            if(si!=null&&si.applicationInfo!=null&&si.applicationInfo.uid==info.applicationInfo.uid
                    &&pkg.equals(si.packageName)&&Manifest.permission.BIND_ACCESSIBILITY_SERVICE.equals(si.permission)){
                String key=AccessibilityKeepAlivePolicy.component(new ComponentName(si.packageName,si.name).flattenToString());
                if(key!=null)declared.add(key);
            }
        }
        if(!declared.containsAll(additions)){
            // Some ROMs filter a non-exported service from the caller's
            // PackageManager query even though Android's system accessibility
            // manager recognizes it. Use that exact current-user system list,
            // then still require the exact enabled ServiceInfo below.
            Class<?> aApi=Class.forName("android.view.accessibility.IAccessibilityManager");
            Object a=service("accessibility","android.view.accessibility.IAccessibilityManager");
            Object installed=aApi.getMethod("getInstalledAccessibilityServiceList",int.class).invoke(a,0);
            List<?> recognized=installed instanceof List?(List<?>)installed:installed==null?Collections.emptyList():
                    (List<?>)installed.getClass().getMethod("getList").invoke(installed);
            for(Object item:recognized)if(item instanceof android.accessibilityservice.AccessibilityServiceInfo){
                ResolveInfo ri=((android.accessibilityservice.AccessibilityServiceInfo)item).getResolveInfo();
                ServiceInfo si=ri==null?null:ri.serviceInfo;
                if(si!=null&&si.applicationInfo!=null&&si.applicationInfo.uid==info.applicationInfo.uid
                        &&pkg.equals(si.packageName)&&Manifest.permission.BIND_ACCESSIBILITY_SERVICE.equals(si.permission)){
                    String key=AccessibilityKeepAlivePolicy.component(new ComponentName(si.packageName,si.name).flattenToString());
                    if(key!=null)declared.add(key);
                }
            }
        }
        for(String id:additions){
            if(!declared.contains(id))return false;
            ComponentName component=ComponentName.unflattenFromString(id);
            ServiceInfo si=(ServiceInfo)invokeFlags(pmApi,pm,"getServiceInfo",ComponentName.class,component,PackageManager.MATCH_DISABLED_COMPONENTS,0);
            if(si==null||!si.enabled||!Manifest.permission.BIND_ACCESSIBILITY_SERVICE.equals(si.permission))return false;
            int state=(int)pmApi.getMethod("getComponentEnabledSetting",ComponentName.class,int.class).invoke(pm,component,0);
            if(state!=PackageManager.COMPONENT_ENABLED_STATE_DEFAULT&&state!=PackageManager.COMPONENT_ENABLED_STATE_ENABLED)return false;
        }
        return targetAllowed(pkg,info.applicationInfo.uid);
    }
    private static byte[] readBounded(InputStream in,int cap)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[512];
        while(out.size()<cap){int n=in.read(buf,0,Math.min(buf.length,cap-out.size()));if(n<0)break;out.write(buf,0,n);}
        return out.toByteArray();
    }
    private static String shell(String... argv)throws Exception{
        java.lang.Process p=null;
        try{
            p=new ProcessBuilder(argv).redirectErrorStream(true).start();
            if(!p.waitFor(2500,TimeUnit.MILLISECONDS)||p.exitValue()!=0)return null;
            byte[] bytes=readBounded(p.getInputStream(),AccessibilityKeepAlivePolicy.MAX_RAW+128);
            if(bytes.length>=AccessibilityKeepAlivePolicy.MAX_RAW+128)return null;
            return new String(bytes,StandardCharsets.UTF_8).replaceFirst("[\\r\\n]+$","");
        }finally{if(p!=null)p.destroyForcibly();}
    }
    private static String read(String key)throws Exception{
        String result=shell("/system/bin/settings","--user","0","get","secure",key);
        return "null".equals(result)?"":result;
    }
    /** The prior authorization list must match exactly. No full-list replacement of
     * any other service, command interpolation, retries, or rollback on a race. */
    static boolean restore(String pkg,String expected,String signer,String[] rawAdditions,int user){
        if(user!=0||(Process.myUid()!=0&&Process.myUid()!=2000)||Build.VERSION.SDK_INT<30||Build.VERSION.SDK_INT>36
                ||pkg==null||"android".equals(pkg)||"za.co.edgeswitch.sidebar".equals(pkg)||EnableCommand.providerProtected(pkg)
                ||signer==null||!signer.matches("[0-9a-f]{64}")||rawAdditions==null||rawAdditions.length==0
                ||rawAdditions.length>AccessibilityKeepAlivePolicy.MAX_SERVICES)return false;
        try{
            Class<?> runtime=Class.forName("dalvik.system.VMRuntime");
            Object vm=runtime.getDeclaredMethod("getRuntime").invoke(null);
            runtime.getDeclaredMethod("setHiddenApiExemptions",String[].class).invoke(vm,(Object)new String[]{
                "Landroid/os/ServiceManager;","Landroid/app/ActivityManager;","Landroid/app/AppOpsManager;",
                "Landroid/content/pm/IPackageManager","Landroid/content/pm/ParceledListSlice;","Landroid/content/pm/BaseParceledListSlice;","Landroid/view/accessibility/IAccessibilityManager",
                "Lcom/android/internal/app/IAppOpsService"});
            if((int)ActivityManager.class.getMethod("getCurrentUser").invoke(null)!=0)return false;
            Set<String> additions=new LinkedHashSet<>();
            for(String item:rawAdditions){
                String id=AccessibilityKeepAlivePolicy.component(item);
                if(id==null||!pkg.equals(AccessibilityKeepAlivePolicy.pkg(id))||!additions.add(id))return false;
            }
            String revised=AccessibilityKeepAlivePolicy.append(expected,pkg,additions);
            if(revised==null||!"1".equals(read(GLOBAL))||!expected.equals(read(KEY)))return false;
            if(!verifiedTarget(pkg,signer,additions))return false;
            // Re-read immediately after policy checks. The Settings provider
            // has no public compare-and-swap operation on these Android releases.
            // Any observed concurrent difference aborts; never retry or roll back
            // another actor's setting. Never change ACCESSIBILITY_ENABLED.
            if(!"1".equals(read(GLOBAL))||!expected.equals(read(KEY)))return false;
            if(shell("/system/bin/settings","--user","0","put","secure",KEY,revised)==null)return false;
            return "1".equals(read(GLOBAL))&&revised.equals(read(KEY));
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return false;}
        catch(Exception|LinkageError denied){return false;}
    }
    // Standalone root backend uses the same fixed validator and stdin only.
    public static void main(String[] args){
        if(args.length!=0||Process.myUid()!=0)System.exit(2);
        try(DataInputStream in=new DataInputStream(System.in)){
            String pkg=in.readUTF(),expected=in.readUTF(),signer=in.readUTF();
            int n=in.readUnsignedShort();if(n==0||n>AccessibilityKeepAlivePolicy.MAX_SERVICES)System.exit(2);
            String[] chosen=new String[n];for(int i=0;i<n;i++)chosen[i]=in.readUTF();
            if(restore(pkg,expected,signer,chosen,0)){System.out.println(SUCCESS);System.exit(0);}
        }catch(Exception ignored){}
        System.exit(1);
    }
    private static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}
    static boolean root(Context c,String pkg,String expected,String signer,String[] additions)throws InterruptedException{
        if(Process.myUid()/100000!=0||expected==null||expected.length()>AccessibilityKeepAlivePolicy.MAX_RAW)return false;
        java.lang.Process p=null;
        try{
            String command="exec /system/bin/env "+quote("CLASSPATH="+c.getApplicationInfo().sourceDir)
                    +" /system/bin/app_process /system/bin "+AccessibilityRestoreBridge.class.getName();
            p=new ProcessBuilder("su","-c",command).redirectErrorStream(true).start();
            try(DataOutputStream data=new DataOutputStream(p.getOutputStream())){
                data.writeUTF(pkg);data.writeUTF(expected);data.writeUTF(signer);data.writeShort(additions.length);
                for(String item:additions)data.writeUTF(item);
            }
            if(!p.waitFor(8,TimeUnit.SECONDS)||p.exitValue()!=0)return false;
            String result=new String(readBounded(p.getInputStream(),1024),StandardCharsets.UTF_8);
            return result.contains(SUCCESS);
        }catch(InterruptedException stopped){throw stopped;}
        catch(Exception denied){return false;}
        finally{if(p!=null)p.destroyForcibly();}
    }
}

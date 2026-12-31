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
    static final int DEMAND_ENABLE=1,DEMAND_DISABLE=2,FROZEN_DISABLE=3;
    private static final String RESULT="EDGE_ACCESSIBILITY_RESTORE_RESULT ";
    static final int RESTORED=AccessibilityRecoveryOutcome.RESTORED,INVALID=AccessibilityRecoveryOutcome.INVALID,
            STATE_CHANGED=AccessibilityRecoveryOutcome.STATE_CHANGED,TARGET_UNAVAILABLE=AccessibilityRecoveryOutcome.TARGET_UNAVAILABLE,
            POLICY_RESTRICTED=AccessibilityRecoveryOutcome.POLICY_RESTRICTED,POLICY_UNAVAILABLE=AccessibilityRecoveryOutcome.POLICY_UNAVAILABLE,
            PROVIDER_UNAVAILABLE=AccessibilityRecoveryOutcome.PROVIDER_UNAVAILABLE,OUTCOME_UNVERIFIED=AccessibilityRecoveryOutcome.OUTCOME_UNVERIFIED,
            LOCAL_RECHECK_REQUIRED=AccessibilityRecoveryOutcome.LOCAL_RECHECK_REQUIRED;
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
    private static Boolean flag(String owner,String name){
        try{Object result=Class.forName(owner).getMethod(name).invoke(null);return result instanceof Boolean?(Boolean)result:null;}
        catch(Exception|LinkageError unavailable){return null;}
    }
    private static Boolean enhancedPolicy(){
        Boolean enabled=flag("android.permission.flags.Flags","enhancedConfirmationModeApisEnabled");
        Boolean extended=flag("android.security.Flags","extendEcmToAllSettings");
        if(Boolean.FALSE.equals(enabled)||Boolean.FALSE.equals(extended))return false;
        return Boolean.TRUE.equals(enabled)&&Boolean.TRUE.equals(extended)?Boolean.TRUE:null;
    }
    private static int targetAllowed(String pkg,int uid){
        try{
            Class<?> a11y=Class.forName("android.view.accessibility.IAccessibilityManager");
            Object a=service("accessibility","android.view.accessibility.IAccessibilityManager");
            // Android's own exact current-user device-admin restriction.
            if(!Boolean.TRUE.equals(a11y.getMethod("isAccessibilityTargetAllowed",String.class,int.class,int.class).invoke(a,pkg,uid,0)))
                return POLICY_RESTRICTED;
            if(Build.VERSION.SDK_INT<33)return RESTORED; // permission checks succeeded, not a write
            int op=AppOpsManager.class.getField("OP_ACCESS_RESTRICTED_SETTINGS").getInt(null);
            Class<?> ops=Class.forName("com.android.internal.app.IAppOpsService");
            Object o=service("appops","com.android.internal.app.IAppOpsService");
            int mode=(int)ops.getMethod("checkOperation",int.class,int.class,String.class).invoke(o,op,uid,pkg);
            if(mode!=AppOpsManager.MODE_ALLOWED&&mode!=AppOpsManager.MODE_DEFAULT)return POLICY_RESTRICTED;
            Boolean enhanced=enhancedPolicy(),restricted=null;
            if(Boolean.TRUE.equals(enhanced)||(Build.VERSION.SDK_INT>=35&&enhanced==null)){
                // Android 15/16 Settings uses this same current-user ECM
                // decision. If Settings' flag classes are not on app_process's
                // classpath, require both possible policy branches to allow.
                // Query only: never clear restrictions or alter AppOps.
                Class<?> ecmApi=Class.forName("android.app.ecm.IEnhancedConfirmationManager");
                Object ecm=service("ecm_enhanced_confirmation","android.app.ecm.IEnhancedConfirmationManager");
                String resource=(String)AppOpsManager.class.getField("OPSTR_BIND_ACCESSIBILITY_SERVICE").get(null);
                Object answer=ecmApi.getMethod("isRestricted",String.class,String.class,int.class).invoke(ecm,pkg,resource,0);
                if(answer instanceof Boolean)restricted=(Boolean)answer;
            }
            int decision=AccessibilityRestrictionPolicy.decide(Build.VERSION.SDK_INT,mode,enhanced,restricted);
            return decision==AccessibilityRestrictionPolicy.ALLOWED?RESTORED:
                    decision==AccessibilityRestrictionPolicy.DENIED?POLICY_RESTRICTED:POLICY_UNAVAILABLE;
        }catch(Exception|LinkageError denied){return POLICY_UNAVAILABLE;}
    }
    private static int verifiedTarget(String pkg,String signer,Set<String> additions,boolean frozen)throws Exception{
        Class<?> pmApi=Class.forName("android.content.pm.IPackageManager");
        Object pm=service("package","android.content.pm.IPackageManager");
        long flags=PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.GET_SIGNING_CERTIFICATES;
        PackageInfo info=(PackageInfo)invokeFlags(pmApi,pm,"getPackageInfo",String.class,pkg,flags,0);
        if(info==null||info.applicationInfo==null
                ||!Objects.equals(signer,AccessibilityIdentity.signer(info)))return -1;
        int appState=(int)pmApi.getMethod("getApplicationEnabledSetting",String.class,int.class).invoke(pm,pkg,0);
        boolean active=info.applicationInfo.enabled&&(appState==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT||appState==PackageManager.COMPONENT_ENABLED_STATE_ENABLED);
        if(frozen?active||appState==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT||appState==PackageManager.COMPONENT_ENABLED_STATE_ENABLED:!active)return -1;
        // The system can bind non-exported accessibility services. Require its
        // declared accessibility action and binding permission instead of an
        // exported bit; an arbitrary raw Settings component is not evidence.
        Intent discovery=new Intent(AccessibilityService.SERVICE_INTERFACE).setPackage(pkg);
        int serviceFlags=PackageManager.MATCH_DISABLED_COMPONENTS|PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS
                |PackageManager.MATCH_DIRECT_BOOT_AWARE|PackageManager.MATCH_DIRECT_BOOT_UNAWARE;
        Object slice;
        try{slice=pmApi.getMethod("queryIntentServices",Intent.class,String.class,long.class,int.class)
                .invoke(pm,discovery,null,(long)serviceFlags,0);}
        catch(NoSuchMethodException legacy){slice=pmApi.getMethod("queryIntentServices",Intent.class,String.class,int.class,int.class)
                .invoke(pm,discovery,null,serviceFlags,0);}
        if(slice==null)return -1;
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
            if(!declared.contains(id))return -1;
            ComponentName component=ComponentName.unflattenFromString(id);
            ServiceInfo si=(ServiceInfo)invokeFlags(pmApi,pm,"getServiceInfo",ComponentName.class,component,serviceFlags,0);
            if(si==null||!si.enabled||!Manifest.permission.BIND_ACCESSIBILITY_SERVICE.equals(si.permission))return -1;
            int state=(int)pmApi.getMethod("getComponentEnabledSetting",ComponentName.class,int.class).invoke(pm,component,0);
            if(state!=PackageManager.COMPONENT_ENABLED_STATE_DEFAULT&&state!=PackageManager.COMPONENT_ENABLED_STATE_ENABLED)return -1;
        }
        return info.applicationInfo.uid;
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
        return restoreResult(pkg,expected,signer,rawAdditions,user)==RESTORED;
    }
    static int restoreResult(String pkg,String expected,String signer,String[] rawAdditions,int user){
        return changeResult(pkg,expected,signer,rawAdditions,user,0,true);
    }
    static int restartRemoveResult(String pkg,String expected,String signer,String[] target,int user){
        return changeResult(pkg,expected,signer,target,user,-1,true);
    }
    private static Set<String> connected()throws Exception{
        Class<?> api=Class.forName("android.view.accessibility.IAccessibilityManager");
        Object a=service("accessibility","android.view.accessibility.IAccessibilityManager");
        Object result=api.getMethod("getEnabledAccessibilityServiceList",int.class,int.class).invoke(a,android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK,0);
        if(!(result instanceof List))return null;
        Set<String> out=new HashSet<>();
        for(Object item:(List<?>)result)if(item instanceof android.accessibilityservice.AccessibilityServiceInfo){
            String id=AccessibilityKeepAlivePolicy.component(((android.accessibilityservice.AccessibilityServiceInfo)item).getId());
            if(id!=null)out.add(id);
        }
        return out;
    }
    static int demandResult(String pkg,String expected,String signer,String[] target,int user,int mode,boolean global){
        if(mode<DEMAND_ENABLE||mode>FROZEN_DISABLE||mode!=DEMAND_ENABLE&&!global
                ||!global&&(expected==null||!expected.isEmpty()))return INVALID;
        return changeResult(pkg,expected,signer,target,user,mode,global);
    }
    private static int changeResult(String pkg,String expected,String signer,String[] rawAdditions,int user,int mode,boolean global){
        if(user!=0||(Process.myUid()!=0&&Process.myUid()!=2000)||Build.VERSION.SDK_INT<30||Build.VERSION.SDK_INT>36
                ||pkg==null||"android".equals(pkg)||"za.co.edgeswitch.sidebar".equals(pkg)||EnableCommand.providerProtected(pkg)
                ||signer==null||!signer.matches("[0-9a-f]{64}")||rawAdditions==null||rawAdditions.length==0
                ||rawAdditions.length>AccessibilityKeepAlivePolicy.MAX_SERVICES)return INVALID;
        boolean writing=false;
        try{
            Class<?> runtime=Class.forName("dalvik.system.VMRuntime");
            Object vm=runtime.getDeclaredMethod("getRuntime").invoke(null);
            runtime.getDeclaredMethod("setHiddenApiExemptions",String[].class).invoke(vm,(Object)new String[]{
                "Landroid/os/ServiceManager;","Landroid/app/ActivityManager;","Landroid/app/AppOpsManager;",
                "Landroid/content/pm/IPackageManager","Landroid/content/pm/ParceledListSlice;","Landroid/content/pm/BaseParceledListSlice;","Landroid/view/accessibility/IAccessibilityManager",
                "Lcom/android/internal/app/IAppOpsService;","Landroid/permission/flags/Flags;","Landroid/security/Flags;","Landroid/app/ecm/IEnhancedConfirmationManager"});
            if((int)ActivityManager.class.getMethod("getCurrentUser").invoke(null)!=0)return INVALID;
            Set<String> additions=new LinkedHashSet<>();
            for(String item:rawAdditions){
                String id=AccessibilityKeepAlivePolicy.component(item);
                if(id==null||!pkg.equals(AccessibilityKeepAlivePolicy.pkg(id))||!additions.add(id))return INVALID;
            }
            boolean remove=mode==DEMAND_DISABLE||mode==FROZEN_DISABLE;
            if((mode==DEMAND_ENABLE||mode==DEMAND_DISABLE)&&additions.size()!=1)return INVALID;
            String revised=mode==-1?(additions.size()==1?AccessibilityKeepAlivePolicy.restartRemoval(expected,additions.iterator().next(),connected()):null):
                    remove?AccessibilityKeepAlivePolicy.removeExact(expected,pkg,additions):AccessibilityKeepAlivePolicy.append(expected,pkg,additions);
            String globalRaw=global?"1":"0";
            if(revised==null||!globalRaw.equals(read(GLOBAL))||!expected.equals(read(KEY)))return STATE_CHANGED;
            int uid=verifiedTarget(pkg,signer,additions,mode==FROZEN_DISABLE);
            if(uid<0)return TARGET_UNAVAILABLE;
            int policy=targetAllowed(pkg,uid);
            if(policy!=RESTORED&&mode!=DEMAND_DISABLE&&mode!=FROZEN_DISABLE)return policy;
            // Re-read immediately after policy checks. Never modify the global
            // switch, retry an uncertain write, or overwrite another actor.
            if(!globalRaw.equals(read(GLOBAL))||!expected.equals(read(KEY)))return STATE_CHANGED;
            if(mode==-1&&!revised.equals(AccessibilityKeepAlivePolicy.restartRemoval(expected,additions.iterator().next(),connected())))return STATE_CHANGED;
            if(mode>0&&verifiedTarget(pkg,signer,additions,mode==FROZEN_DISABLE)<0)return TARGET_UNAVAILABLE;
            writing=true;
            if(shell("/system/bin/settings","--user","0","put","secure",KEY,revised)==null)return OUTCOME_UNVERIFIED;
            // AOSP derives the master indication from the bound/authorized list.
            // Never force it ON or OFF: an empty target-only list can naturally
            // turn it off, and adding the sole prior authorization can rebind.
            return revised.equals(read(KEY))&&(mode>0||"1".equals(read(GLOBAL)))?RESTORED:OUTCOME_UNVERIFIED;
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return writing?OUTCOME_UNVERIFIED:POLICY_UNAVAILABLE;}
        catch(Exception|LinkageError denied){return writing?OUTCOME_UNVERIFIED:POLICY_UNAVAILABLE;}
    }
    // Standalone root backend uses the same fixed validator and stdin only.
    public static void main(String[] args){
        if(Process.myUid()!=0||args.length>1)System.exit(2);
        int mode=0;boolean global=true;
        if(args.length==1)switch(args[0]){
            case "restart-remove":mode=-1;break;
            case "demand-enable":mode=DEMAND_ENABLE;break;
            case "demand-enable-sole":mode=DEMAND_ENABLE;global=false;break;
            case "demand-disable":mode=DEMAND_DISABLE;break;
            case "frozen-disable":mode=FROZEN_DISABLE;break;
            default:System.exit(2);
        }
        try(DataInputStream in=new DataInputStream(System.in)){
            String pkg=in.readUTF(),expected=in.readUTF(),signer=in.readUTF();
            int n=in.readUnsignedShort();if(n==0||n>AccessibilityKeepAlivePolicy.MAX_SERVICES)System.exit(2);
            String[] chosen=new String[n];for(int i=0;i<n;i++)chosen[i]=in.readUTF();
            int result=mode>0?demandResult(pkg,expected,signer,chosen,0,mode,global):changeResult(pkg,expected,signer,chosen,0,mode,true);
            System.out.println(RESULT+result);System.exit(result==RESTORED?0:1);
        }catch(Exception ignored){}
        System.exit(1);
    }
    private static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}
    static boolean root(Context c,String pkg,String expected,String signer,String[] additions)throws InterruptedException{
        return rootResult(c,pkg,expected,signer,additions)==RESTORED;
    }
    static int rootResult(Context c,String pkg,String expected,String signer,String[] additions)throws InterruptedException{
        return rootChangeResult(c,pkg,expected,signer,additions,false);
    }
    static int rootChangeResult(Context c,String pkg,String expected,String signer,String[] additions,boolean remove)throws InterruptedException{
        return rootCommand(c,pkg,expected,signer,additions,remove?" restart-remove":"");
    }
    static int rootDemandResult(Context c,String pkg,String expected,String signer,String[] additions,int mode,boolean global)throws InterruptedException{
        String op=mode==DEMAND_ENABLE?(global?" demand-enable":" demand-enable-sole"):mode==DEMAND_DISABLE?" demand-disable":mode==FROZEN_DISABLE?" frozen-disable":null;
        if(op==null)return INVALID;
        return rootCommand(c,pkg,expected,signer,additions,op);
    }
    private static int rootCommand(Context c,String pkg,String expected,String signer,String[] additions,String op)throws InterruptedException{
        if(Process.myUid()/100000!=0||expected==null||expected.length()>AccessibilityKeepAlivePolicy.MAX_RAW)return INVALID;
        java.lang.Process p=null;
        try{
            String command="exec /system/bin/env "+quote("CLASSPATH="+c.getApplicationInfo().sourceDir)
                    +" /system/bin/app_process /system/bin "+AccessibilityRestoreBridge.class.getName()+op;
            p=new ProcessBuilder("su","-c",command).redirectErrorStream(true).start();
            try(DataOutputStream data=new DataOutputStream(p.getOutputStream())){
                data.writeUTF(pkg);data.writeUTF(expected);data.writeUTF(signer);data.writeShort(additions.length);
                for(String item:additions)data.writeUTF(item);
            }
            if(!p.waitFor(8,TimeUnit.SECONDS))return OUTCOME_UNVERIFIED;
            String result=new String(readBounded(p.getInputStream(),1024),StandardCharsets.UTF_8);
            java.util.regex.Matcher match=java.util.regex.Pattern.compile("(?m)^"+RESULT+"([1-8])$").matcher(result);
            if(!match.find())return OUTCOME_UNVERIFIED;
            int code=Integer.parseInt(match.group(1));
            return code==RESTORED&&p.exitValue()!=0?OUTCOME_UNVERIFIED:code;
        }catch(InterruptedException stopped){throw stopped;}
        catch(Exception denied){return OUTCOME_UNVERIFIED;}
        finally{if(p!=null)p.destroyForcibly();}
    }
}

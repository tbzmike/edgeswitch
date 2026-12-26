package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.view.accessibility.AccessibilityManager;
import android.os.Bundle;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Reflection on the actual candidate APK, no compile-time production stubs. */
public final class ScreenAiProbe extends Instrumentation {
    private Bundle args;private ClassLoader loader;
    @Override public void onCreate(Bundle in){super.onCreate(in);args=in;start();}
    private Class<?> cls(String name)throws Exception{return loader.loadClass("za.co.edgeswitch.sidebar."+name);}
    private Object call(String cls,String name,Class<?>[] types,Object... args)throws Exception{
        Method method=cls(cls).getDeclaredMethod(name,types);method.setAccessible(true);return method.invoke(null,args);
    }
    private Object instance(Object receiver,String name,Class<?>[] types,Object... args)throws Exception{
        Method method=receiver.getClass().getDeclaredMethod(name,types);method.setAccessible(true);return method.invoke(receiver,args);
    }
    private Object field(Object receiver,String name)throws Exception{
        Field field=receiver.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(receiver);
    }
    private boolean enabled(Context c)throws Exception{return (boolean)call("ScreenAiPrefs","enabled",new Class[]{Context.class},c);}
    private boolean capture(Context c)throws Exception{return (boolean)call("ScreenAiPrefs","captureAllowed",new Class[]{Context.class},c);}
    private boolean dormant()throws Exception{return (boolean)call("ScreenAiController","dormant",new Class[]{});}
    private boolean semantic(Context c)throws Exception{return (boolean)call("SemanticModels","panelEnabled",new Class[]{Context.class},c);}
    @Override public void onStart(){
        Bundle result=new Bundle();Context c=getTargetContext().getApplicationContext();loader=c.getClassLoader();
        try{
            String mode=args.getString("mode","defaults");
            boolean semantic=semantic(c);
            int actualApi=Integer.parseInt(args.getString("api",Integer.toString(Build.VERSION.SDK_INT)));
            ComponentName service=new ComponentName(c.getPackageName(),c.getPackageName()+".ScreenAiAccessService");
            ComponentName alias=new ComponentName(c.getPackageName(),c.getPackageName()+".ScreenAiShare");
            if("defaults".equals(mode)){
                require(enabled(c)&&!capture(c),"manual tools available by default, capture off");
                require(!(boolean)call("ScreenAiPrefs","allSupported",new Class[]{Context.class},c),"broad scope is off by default");
                require(!c.getPackageManager().getServiceInfo(service,PackageManager.MATCH_DISABLED_COMPONENTS).enabled,"service disabled in manifest");
                require(call("ScreenAiAccessService","current",new Class[]{})==null&&dormant(),"no work or bound service");
                require(c.getPackageManager().getActivityInfo(alias,PackageManager.MATCH_DISABLED_COMPONENTS).enabled,"explicit share entry available by default");
            }else if("setup".equals(mode)){
                call("ScreenAiPrefs","enable",new Class[]{Context.class,boolean.class},c,true);
                call("ScreenAiPrefs","capture",new Class[]{Context.class,boolean.class},c,true);
                call("ScreenAiPrefs","allSupported",new Class[]{Context.class,boolean.class},c,false);
                call("ScreenAiPrefs","apps",new Class[]{Context.class,Set.class},c,Collections.singleton("za.co.edgeswitch.screenfixture"));
                c.getSharedPreferences("sidebar",Context.MODE_PRIVATE).edit().putBoolean("keyboard_on_launch",false).commit();
                require(enabled(c),"tools opted in");
                require(capture(c)==(actualApi>=34),"secure API available only 34+; actual="+actualApi+" permitted="+capture(c));
                require(c.getPackageManager().getComponentEnabledSetting(alias)==PackageManager.COMPONENT_ENABLED_STATE_ENABLED,"share enabled explicitly");
                require(call("ScreenAiAccessService","current",new Class[]{})==null&&dormant(),"no automatic capture or service start");
            }else if("persisted".equals(mode)){
                require(enabled(c),"tools opt-in persisted across independent process start");
                require(capture(c)==(actualApi>=34),"capture consent persisted");
                Set<?> allowed=(Set<?>)call("ScreenAiPrefs","allowed",new Class[]{Context.class},c);
                require(allowed.contains("za.co.edgeswitch.screenfixture"),"allowlist persisted");
                require(c.getPackageManager().getComponentEnabledSetting(alias)==PackageManager.COMPONENT_ENABLED_STATE_ENABLED,"share entry still authorized");
                require(dormant(),"no automatic capture");
                require(c.getPackageManager().getComponentEnabledSetting(service)==(actualApi>=34?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED),"service consent persisted in PackageManager");
            }else if("installed".equals(mode)){
                AccessibilityManager manager=c.getSystemService(AccessibilityManager.class);
                boolean registered=false;
                for(int retry=0;retry<40&&!registered;retry++){
                    for(AccessibilityServiceInfo info:manager.getInstalledAccessibilityServiceList()){
                        android.content.pm.ServiceInfo si=info.getResolveInfo().serviceInfo;
                        if(service.equals(new ComponentName(si.packageName,si.name)))registered=true;
                    }
                    if(!registered)SystemClock.sleep(500);
                }
                require(registered,"Screen AI actually registered in Android AccessibilityManager");
            }else if("library".equals(mode)){
                Constructor<?> constructor=cls("ScreenAiLibrary").getDeclaredConstructor(Context.class);constructor.setAccessible(true);
                Object library=constructor.newInstance(c);
                instance(library,"clear",new Class[]{});
                Class<?>[] save={String.class,String.class,boolean.class,boolean.class};
                require((boolean)instance(library,"save",save,"Synthetic reading note","Fixture label",false,true),"save readable local text");
                require(!(boolean)instance(library,"save",save,"Your OTP is 123456","Fixture label",true,false),"OTP cannot persist");
                List<?> rows=(List<?>)instance(library,"list",new Class[]{});
                require(rows.size()==1,"one explicit item");
                Object item=rows.get(0);String id=(String)field(item,"id");
                require(field(item,"source")==null&&((Long)field(item,"when"))==0&&(boolean)field(item,"unread"),"metadata optional and unread");
                require((boolean)instance(library,"mark",new Class[]{String.class,boolean.class},id,false),"mark read");
                require(!(boolean)field(((List<?>)instance(library,"list",new Class[]{})).get(0),"unread"),"marked read");
                require((boolean)instance(library,"delete",new Class[]{String.class},id)&&((List<?>)instance(library,"list",new Class[]{})).isEmpty(),"delete only item");
                require((boolean)instance(library,"save",save,"Second synthetic note","Fixture label",true,false),"optional metadata");
                item=((List<?>)instance(library,"list",new Class[]{})).get(0);
                require((Long)field(item,"when")>0&&"Fixture label".equals(field(item,"source")),"detailed metadata");
                instance(library,"clear",new Class[]{});
                require(((List<?>)instance(library,"list",new Class[]{})).isEmpty(),"clear library");
            }else if("off".equals(mode)){
                call("ScreenAiPrefs","enable",new Class[]{Context.class,boolean.class},c,false);
                require(!enabled(c)&&!capture(c),"opt out");
                require(!(boolean)call("ScreenAiPrefs","allSupported",new Class[]{Context.class},c),"wide scope disabled");
                require(c.getPackageManager().getComponentEnabledSetting(service)==PackageManager.COMPONENT_ENABLED_STATE_DISABLED,"service explicitly disabled");
                require(dormant(),"no pending content");
            }else throw new AssertionError("Unknown mode");
            require(semantic==semantic(c),"existing AI semantic toggle unchanged");
            result.putString("stream","\nPASS: Screen AI synthetic probe "+mode+"\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable failed){result.putString("stream","\n"+android.util.Log.getStackTraceString(failed)+"\n");finish(Activity.RESULT_CANCELED,result);}
    }
    private static void require(boolean ok,String label){if(!ok)throw new AssertionError(label);}
}

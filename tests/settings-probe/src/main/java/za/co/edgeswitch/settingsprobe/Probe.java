package za.co.edgeswitch.settingsprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.graphics.drawable.Drawable;
import java.util.List;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

public final class Probe extends Instrumentation {
    @Override public void onCreate(Bundle input) {
        super.onCreate(input);
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context target = getTargetContext();
            Class<?> router = target.getClassLoader().loadClass("za.co.edgeswitch.sidebar.SystemPages");
            Class<?> page = target.getClassLoader().loadClass("za.co.edgeswitch.sidebar.SystemPages$Page");
            Field all = router.getDeclaredField("ALL");
            Field id = page.getDeclaredField("id");
            Method resolve = router.getDeclaredMethod("resolve",Context.class,page);
            Method details = router.getDeclaredMethod("appInfo",Context.class,String.class);
            all.setAccessible(true); id.setAccessible(true); resolve.setAccessible(true); details.setAccessible(true);
            Map<String,Intent> routes = new HashMap<>();
            for (Object p : (Object[])all.get(null)) {
                Intent i=(Intent)resolve.invoke(null,target,p);
                if(i!=null) routes.put((String)id.get(p),i);
            }
            Intent appInfo=(Intent)details.invoke(null,target,target.getPackageName());
            if(appInfo==null||appInfo.getData()==null||!target.getPackageName().equals(appInfo.getData().getSchemeSpecificPart()))
                throw new AssertionError("Wrong App info target");
            routes.put("app-info",appInfo);
            for (String required : new String[]{"settings","apps","app-info","wifi","bluetooth"})
                if(!routes.containsKey(required)) throw new AssertionError("Unresolved required route: "+required);
            if (target.getPackageManager().hasSystemFeature(PackageManager.FEATURE_NFC) && !routes.containsKey("nfc"))
                throw new AssertionError("Unresolved NFC on NFC emulator");
            for(Map.Entry<String,Intent> entry : routes.entrySet()) {
                Intent intent=entry.getValue();
                if(intent.getComponent()==null || (intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK)==0)
                    throw new AssertionError("Invalid launch intent: "+entry.getKey());
                result.putString("route_"+entry.getKey(),intent.getAction()+"|"+intent.getComponent().flattenToShortString());
            }
            // Same full catalog entry point as panel Refresh and the AI long-press index.
            Class<?> sidebar=target.getClassLoader().loadClass("za.co.edgeswitch.sidebar.SidebarService");
            Method build=sidebar.getDeclaredMethod("buildCatalog",Context.class,boolean.class,CancellationSignal.class);
            Method commit=router.getDeclaredMethod("commit",Context.class,List.class);
            Method cached=router.getDeclaredMethod("cached",Context.class);
            Class<?> index=target.getClassLoader().loadClass("za.co.edgeswitch.sidebar.SystemSettingsIndex");
            Method nativeIcon=index.getDeclaredMethod("nativeIcon",Context.class,page);
            build.setAccessible(true);commit.setAccessible(true);cached.setAccessible(true);nativeIcon.setAccessible(true);
            Object catalog=build.invoke(null,target,true,new CancellationSignal());
            Field deep=catalog.getClass().getDeclaredField("deepSettings");
            deep.setAccessible(true);
            List<?> fresh=(List<?>)deep.get(catalog);
            if(fresh.isEmpty())throw new AssertionError("Full refresh returned no native Settings routes");
            Field iconResource=page.getDeclaredField("iconResource");
            Field preferenceKey=page.getDeclaredField("preferenceKey");
            Field indexRoute=page.getDeclaredField("indexRoute");
            Field title=page.getDeclaredField("title");
            iconResource.setAccessible(true);preferenceKey.setAccessible(true);indexRoute.setAccessible(true);title.setAccessible(true);
            Object selected=null;int icons=0,deepRows=0;
            for(Object row:fresh){
                Intent exact=(Intent)resolve.invoke(null,target,row);
                if(exact==null)continue;
                if(exact.getComponent()==null)throw new AssertionError("Non-explicit Settings route");
                String route=(String)indexRoute.get(row);
                if(route!=null&&!route.startsWith("published/")&&!route.startsWith("accessibility/")){
                    if(preferenceKey.get(row)!=null){
                        deepRows++;
                        String key=(String)preferenceKey.get(row);
                        if(selected==null&&exact.hasExtra(":settings:fragment_args_key"))selected=row;
                        if(key.equals("private_dns_settings")||key.equals("pref_images")||key.equals("screen_timeout"))
                            selected=row;
                    }
                }
                if(iconResource.getInt(row)!=0&&(Drawable)nativeIcon.invoke(null,target,row)!=null)icons++;
            }
            if(deepRows==0||icons==0)throw new AssertionError("Deep settings rows/native icons missing: "+deepRows+"/"+icons);
            commit.invoke(null,target,fresh);
            List<?> restored=(List<?>)cached.invoke(null,target);
            if(restored.isEmpty())throw new AssertionError("Fresh native Settings cache was not committed");
            if(selected==null)throw new AssertionError("No verified deep target to open");
            {
                String selectedId=(String)id.get(selected);
                Object exactCached=null;
                for(Object row:restored)if(selectedId.equals(id.get(row))){exactCached=row;break;}
                if(exactCached==null||!preferenceKey.get(selected).equals(preferenceKey.get(exactCached)))
                    throw new AssertionError("Exact deep preference lost on cache round trip");
                Intent exact=(Intent)resolve.invoke(null,target,exactCached);
                if(exact==null||!exact.hasExtra(":settings:fragment_args_key")&&
                        !((String)indexRoute.get(exactCached)).contains("/"))
                    throw new AssertionError("No verified deep destination/highlight");
                // Start from target context, not privileged adb shell.
                target.startActivity(exact);
                result.putString("deep_target",title.get(exactCached)+"|"+exact.getComponent().flattenToString());
            }
            result.putString("deep_counts","fresh="+fresh.size()+", preferences="+deepRows+", native_icons="+icons+", restored="+restored.size());
            result.putString("stream","\nEdgeSwitch SystemPages probe passed: "+routes.size()+" system routes; NFC="+routes.containsKey("nfc")+"\n");
            finish(Activity.RESULT_OK,result);
        } catch (Throwable failure) {
            result.putString("stream","\nSettings probe failed: "+failure+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}

package za.co.edgeswitch.settingsprobe;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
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
            result.putString("stream","\nEdgeSwitch SystemPages probe passed: "+routes.size()+" system routes; NFC="+routes.containsKey("nfc")+"\n");
            finish(Activity.RESULT_OK,result);
        } catch (Throwable failure) {
            result.putString("stream","\nSettings probe failed: "+failure+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}

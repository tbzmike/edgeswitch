package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.os.CancellationSignal;
import org.xmlpull.v1.XmlPullParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Only parameter-free Settings wrapper routes declared in the installed manifest. */
final class SettingsManifestRoutes {
    private static final String ANDROID="http://schemas.android.com/apk/res/android";
    private SettingsManifestRoutes(){}
    static final class Declaration {
        final boolean filtered;
        final List<String> actions;
        Declaration(boolean filtered,List<String> actions){this.filtered=filtered;this.actions=actions;}
    }

    static Map<String,Declaration> read(Resources resources,CancellationSignal cancel){
        Map<String,Declaration> map=new HashMap<>();
        try(XmlResourceParser parser=resources.getAssets().openXmlResourceParser("AndroidManifest.xml")){
            String activity=null;
            int activityDepth=-1,filterDepth=-1;
            boolean filtered=false,hasData=false;
            List<String> allActions=new ArrayList<>(),filterActions=new ArrayList<>();
            for(int type=parser.getEventType();type!=XmlPullParser.END_DOCUMENT;type=parser.next()){
                if(cancel!=null)cancel.throwIfCanceled();
                int depth=parser.getDepth();
                if(type==XmlPullParser.START_TAG){
                    String name=parser.getName();
                    if("manifest".equals(name)&&!SystemSettingsRoutes.PKG.equals(parser.getAttributeValue(null,"package")))return new HashMap<>();
                    if("activity".equals(name)&&activityDepth<0){
                        activity=parser.getAttributeValue(ANDROID,"name");
                        if(activity!=null&&activity.startsWith("."))activity=SystemSettingsRoutes.PKG+activity;
                        activityDepth=depth;filtered=false;allActions=new ArrayList<>();
                    }else if(activityDepth>=0&&"intent-filter".equals(name)){
                        filterDepth=depth;filtered=true;hasData=false;filterActions=new ArrayList<>();
                    }else if(filterDepth>=0&&"data".equals(name))hasData=true;
                    else if(filterDepth>=0&&"action".equals(name)){
                        String action=parser.getAttributeValue(ANDROID,"name");
                        if(allowed(action))filterActions.add(action);
                    }
                }else if(type==XmlPullParser.END_TAG){
                    if(depth==filterDepth){
                        if(!hasData)allActions.addAll(filterActions);
                        filterDepth=-1;
                    }
                    if(depth==activityDepth){
                        if(activity!=null)map.put(activity,new Declaration(filtered,allActions));
                        activity=null;activityDepth=-1;
                    }
                }
            }
        }catch(java.io.IOException|org.xmlpull.v1.XmlPullParserException|RuntimeException unavailable){
            if(cancel!=null)cancel.throwIfCanceled();
            return new HashMap<>();
        }
        return map;
    }
    private static boolean allowed(String action){
        return action!=null&&(Intent.ACTION_MAIN.equals(action)||action.startsWith("android.settings.")
                ||action.startsWith("com.android.settings.")||action.endsWith("_SETTINGS"))
                &&!action.contains("REQUEST")&&!action.contains("CONFIRM");
    }
    static String verifiedAction(Context c,ComponentName component,Declaration declaration){
        if(declaration!=null){
            // Prefer actual public Settings action, then MAIN. Other advertised ROM
            // Settings actions are retained only if the package manager confirms them.
            for(String action:declaration.actions)if(!Intent.ACTION_MAIN.equals(action)&&matches(c,component,action))return action;
        }
        return matches(c,component,Intent.ACTION_MAIN)?Intent.ACTION_MAIN:null;
    }
    static boolean matches(Context c,ComponentName component,String action){
        if(component==null||!allowed(action))return false;
        try{
            for(ResolveInfo result:c.getPackageManager().queryIntentActivities(new Intent(action)
                    .setPackage(component.getPackageName()),PackageManager.MATCH_SYSTEM_ONLY)){
                if(result.activityInfo!=null&&component.equals(new ComponentName(result.activityInfo.packageName,
                        result.activityInfo.name)))return true;
            }
        }catch(RuntimeException unavailable){}
        return false;
    }
}

package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.graphics.drawable.Drawable;
import java.util.LinkedHashMap;
import java.util.Arrays;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.os.Bundle;
import android.os.CancellationSignal;
import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** A manual snapshot of public Settings screens and their on-device preference XML. */
final class SystemSettingsIndex {
    private static final String ANDROID="http://schemas.android.com/apk/res/android";
    private static final String EXTRA="http://schemas.android.com/apk/res-auto";
    private static final String CACHE="deep_system_settings_v1";
    private static final int TOTAL_LIMIT=3600, PAGE_LIMIT=200, CACHE_LIMIT=2_000_000;

    private SystemSettingsIndex(){}

    static List<SystemPages.Page> discover(Context context,CancellationSignal cancel) {
        PackageManager pm=context.getPackageManager();
        Resources resources;
        try{resources=pm.getResourcesForApplication(SystemSettingsRoutes.PKG);}
        catch(PackageManager.NameNotFoundException | RuntimeException unavailable){return PublishedSystemSettings.discover(context,cancel);}
        List<SystemPages.Page> rows=new ArrayList<>();
        Set<String> ids=new HashSet<>();
        Map<String,SystemSettingsRoutes.Route> confirmedFragments=new HashMap<>();
        Map<String,ActivityInfo> activities=new HashMap<>();
        Map<String,SystemSettingsRoutes.Route> routes=discoveryRoutes(context,resources,cancel);
        for(SystemSettingsRoutes.Route route:routes.values()){
            check(cancel);
            ActivityInfo info=activity(context,route);
            if(info!=null){activities.put(route.name,info);confirmedFragments.put(route.fragment,route);}
        }
        for(SystemSettingsRoutes.Route route:routes.values()){
            check(cancel);
            if(rows.size()>=TOTAL_LIMIT)break;
            ActivityInfo info=activities.get(route.name);
            if(info==null)continue;
            try{
                int xml=route.xml==null?0:resources.getIdentifier(route.xml,"xml",SystemSettingsRoutes.PKG);
                if(xml!=0)try(XmlResourceParser parser=resources.getXml(xml)){
                    indexXml(context,resources,parser,route,info,confirmedFragments,rows,ids,cancel);
                }
            }catch(java.io.IOException | org.xmlpull.v1.XmlPullParserException unavailable){}
            catch(RuntimeException unavailable){check(cancel);}
        }
        for(SystemPages.Page page:PublishedSystemSettings.discover(context,cancel)){
            if(rows.size()>=TOTAL_LIMIT)break;
            add(rows,ids,page);
        }
        return rows;
    }

    /** More ROM screens than the cross-version known list: verified from this installed APK. */
    private static Map<String,SystemSettingsRoutes.Route> discoveryRoutes(Context c,Resources resources,CancellationSignal cancel){
        Map<String,SystemSettingsRoutes.Route> result=new LinkedHashMap<>(SystemSettingsRoutes.MAP);
        try{
            PackageManager pm=c.getPackageManager();
            PackageInfo info=pm.getPackageInfo(SystemSettingsRoutes.PKG,PackageManager.GET_ACTIVITIES|PackageManager.GET_META_DATA);
            if(info.activities==null||info.applicationInfo==null)return result;
            Map<String,SystemSettingsRoutes.Route> candidates=new LinkedHashMap<>();
            Set<String> fragments=new HashSet<>();
            for(ActivityInfo a:info.activities){
                check(cancel);
                String prefix=SystemSettingsRoutes.PKG+".Settings$";
                if(a.name==null||!a.name.startsWith(prefix))continue;
                String name=a.name.substring(prefix.length());
                SystemSettingsRoutes.Route route=dynamicRoute(c,name);
                if(route==null)continue;
                candidates.put(name,route);
                fragments.add(route.fragment);
                if(candidates.size()>=400)break;
            }
            if(candidates.isEmpty())return result;
            List<String> apks=new ArrayList<>();
            if(info.applicationInfo.sourceDir!=null)apks.add(info.applicationInfo.sourceDir);
            if(info.applicationInfo.splitSourceDirs!=null)
                apks.addAll(Arrays.asList(info.applicationInfo.splitSourceDirs));
            Map<String,Integer> xmlByFragment=SettingsDexXml.find(apks,fragments,()->check(cancel));
            Map<String,SettingsManifestRoutes.Declaration> declarations=SettingsManifestRoutes.read(resources,cancel);
            for(SystemSettingsRoutes.Route candidate:candidates.values()){
                check(cancel);
                int resource=xmlByFragment.getOrDefault(candidate.fragment,0);
                if(resource==0)continue;
                try{
                    if(!"xml".equals(resources.getResourceTypeName(resource))
                            ||!SystemSettingsRoutes.PKG.equals(resources.getResourcePackageName(resource)))continue;
                    String xml=resources.getResourceEntryName(resource);
                    SystemSettingsRoutes.Route original=SystemSettingsRoutes.MAP.get(candidate.name);
                    ComponentName component=new ComponentName(SystemSettingsRoutes.PKG,candidate.component());
                    SettingsManifestRoutes.Declaration declaration=declarations.get(candidate.component());
                    String action=SettingsManifestRoutes.verifiedAction(c,component,declaration);
                    if(action==null&&(declaration==null||declaration.filtered)){
                        // Cannot show an ambiguous parameter-requiring export as a deep page.
                        if(original==null||!original.fragment.equals(candidate.fragment))continue;
                        action=original.action;
                    }
                    result.put(candidate.name,new SystemSettingsRoutes.Route(candidate.name,candidate.fragment,xml,action,candidate.label));
                }catch(Resources.NotFoundException badResource){}
            }
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){check(cancel);}
        return result;
    }

    private static SystemSettingsRoutes.Route dynamicRoute(Context c,String name){
        if(name==null||!name.matches("[A-Za-z0-9_$]{1,100}"))return null;
        // These wrappers are not stand-alone Settings pages; they require a specific app,
        // credential or provisioning session and must not be launched from bare metadata.
        String lower=name.toLowerCase(Locale.ROOT);
        if(lower.matches(".*(confirm|password|choose|setup|enroll|appdetail|appinfo|appnotification|provision|credential|slice).*"))return null;
        try{
            PackageManager pm=c.getPackageManager();
            ActivityInfo a=pm.getActivityInfo(new ComponentName(SystemSettingsRoutes.PKG,
                    SystemSettingsRoutes.PKG+".Settings$"+name),PackageManager.GET_META_DATA);
            if(a.metaData==null||(a.labelRes==0&&a.nonLocalizedLabel==null))return null;
            String fragment=a.metaData.getString(SystemSettingsRoutes.FRAGMENT_META);
            String title=safeLabel(a.loadLabel(pm).toString(),110);
            if(fragment==null||!fragment.matches("[A-Za-z0-9_.$]{1,200}")||title==null)return null;
            SystemSettingsRoutes.Route route=new SystemSettingsRoutes.Route(name,fragment,null,null,title);
            return activity(c,route)==null?null:route;
        }catch(PackageManager.NameNotFoundException|RuntimeException inaccessible){return null;}
    }

    private static SystemSettingsRoutes.Route route(Context c,String name){
        SystemSettingsRoutes.Route known=SystemSettingsRoutes.MAP.get(name);
        return known!=null&&activity(c,known)!=null?known:dynamicRoute(c,name);
    }

    private static void indexXml(Context context,Resources resources,XmlResourceParser parser,
                                 SystemSettingsRoutes.Route route,ActivityInfo info,
                                 Map<String,SystemSettingsRoutes.Route> fragments,List<SystemPages.Page> rows,
                                 Set<String> ids,CancellationSignal cancel)
            throws java.io.IOException,org.xmlpull.v1.XmlPullParserException {
        int root=-1, categoryDepth=-1, nested=-1, omitted=-1, count=0;
        String section=null,category=null;
        for(int type=parser.getEventType();type!=XmlPullParser.END_DOCUMENT;type=parser.next()){
            check(cancel);
            if(type==XmlPullParser.END_TAG){
                int d=parser.getDepth();
                if(d==nested)nested=-1;
                if(d==omitted)omitted=-1;
                if(d==categoryDepth){categoryDepth=-1;category=null;}
                continue;
            }
            if(type!=XmlPullParser.START_TAG||nested>=0||omitted>=0)continue;
            int depth=parser.getDepth();
            String name=parser.getName();
            String leaf=name.substring(name.lastIndexOf('.')+1);
            String title=attribute(resources,parser,"title");
            if(root<0){
                if(!"PreferenceScreen".equals(leaf))return;
                root=depth;
                section=title;
                if(section==null && info.labelRes!=0)
                    section=safeLabel(info.loadLabel(context.getPackageManager()).toString(),110);
                if(section==null)section=route.label;
                if(section==null)return;
                // Section itself is a verified, exported target, not the generic top-level Settings screen.
                add(rows,ids,make(route,null,section,null,route.xml).withIcon(info.packageName,icon(parser,info.getIconResource())));
                continue;
            }
            if(depth<=root||"intent".equals(leaf)||"extra".equals(leaf))continue;
            if(!parser.getAttributeBooleanValue(ANDROID,"enabled",true)
                    ||!parser.getAttributeBooleanValue(EXTRA,"searchable",true)
                    ||!parser.getAttributeBooleanValue(EXTRA,"isPreferenceVisible",true)){
                omitted=depth;continue;
            }
            if(leaf.endsWith("Category")){
                categoryDepth=depth;category=title;continue;
            }
            if(!parser.getAttributeBooleanValue(ANDROID,"selectable",true))continue;
            // A nested PreferenceScreen is a different screen; its children cannot be focused here.
            if("PreferenceScreen".equals(leaf))nested=depth;
            if(leaf.contains("Footer")||leaf.contains("Header")||leaf.contains("Illustration")
                    ||leaf.contains("Layout")||leaf.contains("Video")||leaf.contains("Slice"))continue;
            String key=attribute(resources,parser,"key");
            if(!validKey(key)||title==null||!hardware(context,key))continue;
            String target=parser.getAttributeValue(ANDROID,"fragment");
            SystemSettingsRoutes.Route direct=fragments.get(target);
            String breadcrumb=category==null?section:section+" › "+category;
            SystemPages.Page result=make(route,key,title,breadcrumb,section)
                    .withIcon(info.packageName,icon(parser,0));
            List<String> terms=new ArrayList<>(Arrays.asList(result.aliases));
            String summary=attribute(resources,parser,"summary");
            String keywords=attribute(resources,parser,"keywords");
            if(summary!=null)terms.add(summary);
            if(keywords!=null)terms.add(keywords);
            result=result.withAliases(terms.toArray(new String[0]));
            if(direct!=null && !route.name.equals(direct.name))result=direct(result,direct.name,route.name,direct.action);
            add(rows,ids,result);
            if(++count>=PAGE_LIMIT||rows.size()>=TOTAL_LIMIT)return;
        }
    }

    private static SystemPages.Page direct(SystemPages.Page p,String destination,String fallback,String action){
        // A verified child wrapper takes priority over highlighting the parent row; on
        // resolve it must still be exported and match its usual Settings fragment.
        return new SystemPages.Page(p.id,p.title,p.feature,p.parent,p.developer,action==null?new String[0]:new String[]{action},p.aliases,
                fallback+"/"+destination,p.preferenceKey,"Opens "+p.title,p.iconPackage,p.iconResource);
    }

    private static boolean hardware(Context c,String value){
        String key=value.toLowerCase(Locale.ROOT);
        PackageManager pm=c.getPackageManager();
        if(key.startsWith("nfc_")&&!pm.hasSystemFeature(PackageManager.FEATURE_NFC))return false;
        if((key.startsWith("bluetooth_")||key.equals("add_bt_devices"))&&
                !pm.hasSystemFeature("android.hardware.bluetooth"))return false;
        if((key.equals("mobile_network_list")||key.equals("mobile_data"))&&
                !pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY))return false;
        if(key.contains("fold_lock")&&!pm.hasSystemFeature("android.hardware.sensor.hinge_angle"))return false;
        if(key.equals("uwb_settings")&&!pm.hasSystemFeature("android.hardware.uwb"))return false;
        return !key.equals("developer_options")||DeveloperState.enabled(c);
    }

    private static int icon(XmlResourceParser parser,int fallback){
        int id=parser.getAttributeResourceValue(ANDROID,"icon",0);
        if(id==0)id=parser.getAttributeResourceValue(EXTRA,"icon",0);
        return id==0?fallback:id;
    }

    private static String attribute(Resources resources,XmlResourceParser parser,String attr){
        try{
            int resource=parser.getAttributeResourceValue(ANDROID,attr,0);
            if(resource==0)resource=parser.getAttributeResourceValue(EXTRA,attr,0);
            String value=resource==0?parser.getAttributeValue(ANDROID,attr):resources.getString(resource);
            if(value==null)value=parser.getAttributeValue(EXTRA,attr);
            return safeLabel(value,attr.equals("key")?120:110);
        }catch(Resources.NotFoundException unavailable){return null;}
    }

    private static String safeLabel(String value,int max){
        if(value==null)return null;
        String cleaned=value.trim().replaceAll("\\s+"," ");
        return cleaned.isEmpty()||cleaned.length()>max||cleaned.startsWith("@")
                ||cleaned.contains("%s")||cleaned.matches(".*%[0-9]+\\$[sd].*")?null:cleaned;
    }

    private static boolean validKey(String key){return key!=null&&key.matches("[A-Za-z0-9_.:-]{1,110}");}

    private static ActivityInfo activity(Context context,SystemSettingsRoutes.Route route){
        if(route==null || (developer(route)&&!DeveloperState.enabled(context)))return null;
        try{
            PackageManager pm=context.getPackageManager();
            ActivityInfo info=pm.getActivityInfo(
                    new ComponentName(SystemSettingsRoutes.PKG,route.component()),PackageManager.GET_META_DATA);
            if(info==null||!info.exported||info.applicationInfo==null
                    ||!SystemSettingsRoutes.PKG.equals(info.packageName)||!route.component().equals(info.name)
                    ||(info.applicationInfo.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0
                    ||AppLaunch.isDisabled(pm,info.applicationInfo)||!AppLaunch.isLauncherComponentEnabled(pm,info)
                    ||(info.permission!=null&&context.checkSelfPermission(info.permission)!=PackageManager.PERMISSION_GRANTED)
                    ||info.metaData==null||!route.fragment.equals(info.metaData.getString(SystemSettingsRoutes.FRAGMENT_META)))
                return null;
            return info;
        }catch(PackageManager.NameNotFoundException | RuntimeException unavailable){return null;}
    }

    static Intent resolve(Context c,SystemPages.Page page){
        if(PublishedSystemSettings.owns(page.indexRoute))return PublishedSystemSettings.resolve(c,page);
        String[] parts=page.indexRoute.split("/",2);
        SystemSettingsRoutes.Route source=route(c,parts[0]);
        if(source==null||activity(c,source)==null)return null;
        SystemSettingsRoutes.Route route=parts.length==1?source:route(c,parts[1]);
        boolean direct=parts.length==2;
        if(direct&&activity(c,route)==null)return null;
        Intent target=new Intent();
        ComponentName component=new ComponentName(SystemSettingsRoutes.PKG,route.component());
        String action=page.actions.length==1?page.actions[0]:route.action;
        if(action!=null&&!action.equals(route.action)&&!SettingsManifestRoutes.matches(c,component,action))return null;
        if(action!=null)target.setAction(action);
        target.setComponent(component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(page.preferenceKey!=null&&!direct){
            if(!validKey(page.preferenceKey)||!hardware(c,page.preferenceKey))return null;
            Bundle highlight=new Bundle();
            highlight.putString(SystemSettingsRoutes.HIGHLIGHT_KEY,page.preferenceKey);
            target.putExtra(SystemSettingsRoutes.FRAGMENT_ARGUMENTS,highlight);
            target.putExtra(SystemSettingsRoutes.HIGHLIGHT_KEY,page.preferenceKey);
        }
        return target;
    }

    static Drawable nativeIcon(Context c,SystemPages.Page page){
        PackageManager pm=c.getPackageManager();
        try{
            if(PublishedSystemSettings.accessibilityRoute(page.indexRoute)){
                Drawable d=PublishedSystemSettings.serviceIcon(c,page);
                if(d!=null)return d;
            }
            if(page.iconPackage!=null&&page.iconResource!=0){
                Drawable d=pm.getDrawable(page.iconPackage,page.iconResource,null);
                if(d!=null)return d;
            }
        }catch(RuntimeException unavailable){}
        try{
            Intent intent=SystemPages.resolve(c,page);
            if(intent!=null&&intent.getComponent()!=null){
                ActivityInfo info=pm.getActivityInfo(intent.getComponent(),0);
                return info.loadIcon(pm);
            }
        }catch(PackageManager.NameNotFoundException|RuntimeException unavailable){}
        return null;
    }

    private static boolean developer(SystemSettingsRoutes.Route route){
        return route.name.equals("DevelopmentSettingsActivity")||route.fragment.contains(".development.");
    }

    private static SystemPages.Page make(SystemSettingsRoutes.Route route,String key,String title,
                                        String parent,String section){
        String id="deep/"+route.name+(key==null?"":"/"+key);
        String keywords=(key==null?(route.xml==null?route.name:route.xml):key).replace('_',' ');
        return new SystemPages.Page(id,title,null,parent,developer(route),route.action==null?new String[0]:new String[]{route.action},
                new String[]{keywords},route.name,key,key==null?"Opens "+title:"Find in "+section);
    }

    private static void add(List<SystemPages.Page> rows,Set<String> ids,SystemPages.Page row){
        if(ids.add(row.id))rows.add(row);
    }

    private static void check(CancellationSignal cancel){if(cancel!=null)cancel.throwIfCanceled();}

    private static String stamp(Context c){
        try{
            PackageInfo pkg=c.getPackageManager().getPackageInfo(SystemSettingsRoutes.PKG,0);
            return "2|"+android.os.Build.FINGERPRINT+"|"+pkg.getLongVersionCode()+"|"+pkg.lastUpdateTime+"|"
                    +c.getResources().getConfiguration().getLocales().toLanguageTags()+"|"+DeveloperState.enabled(c);
        }catch(PackageManager.NameNotFoundException | RuntimeException unavailable){
            return "2|"+android.os.Build.FINGERPRINT+"|"+c.getResources().getConfiguration().getLocales().toLanguageTags()+"|"+DeveloperState.enabled(c);
        }
    }

    static void commit(Context c,List<SystemPages.Page> pages){
        String stamp=stamp(c);
        if(stamp==null||pages==null||pages.size()>TOTAL_LIMIT)return;
        try{
            JSONArray out=new JSONArray();
            for(SystemPages.Page row:pages){
                if(row.indexRoute==null)continue;
                JSONObject value=new JSONObject();
                value.put("route",row.indexRoute);value.put("key",row.preferenceKey);
                value.put("title",row.title);value.put("parent",row.parent);
                value.put("detail",row.routeDetail);
                value.put("id",row.id);
                value.put("iconPackage",row.iconPackage);
                value.put("iconResource",row.iconResource);
                value.put("aliases",new JSONArray(Arrays.asList(row.aliases)));
                value.put("actions",new JSONArray(Arrays.asList(row.actions)));
                out.put(value);
            }
            String json=out.toString();
            if(json.length()<=CACHE_LIMIT)c.getSharedPreferences(CACHE,Context.MODE_PRIVATE)
                    .edit().putString("stamp",stamp).putString("rows",json).apply();
        }catch(org.json.JSONException ignored){}
    }

    static List<SystemPages.Page> cached(Context c){
        String stamp=stamp(c);
        android.content.SharedPreferences p=c.getSharedPreferences(CACHE,Context.MODE_PRIVATE);
        String json=p.getString("rows","");
        if(stamp==null||!stamp.equals(p.getString("stamp",null))||json.isEmpty()||json.length()>CACHE_LIMIT)
            return PublishedSystemSettings.accessibility(c);
        try{
            JSONArray in=new JSONArray(json);
            if(in.length()>TOTAL_LIMIT)return Collections.emptyList();
            List<SystemPages.Page> result=new ArrayList<>();
            Set<String> ids=new HashSet<>();
            Map<String,SystemSettingsRoutes.Route> valid=new HashMap<>();
            for(int i=0;i<in.length();i++){
                JSONObject value=in.getJSONObject(i);
                String savedRoute=value.getString("route");
                if(PublishedSystemSettings.owns(savedRoute)){
                    SystemPages.Page row=PublishedSystemSettings.cached(c,value);
                    if(row!=null)add(result,ids,row);
                    continue;
                }
                String[] pair=savedRoute.split("/",2);
                SystemSettingsRoutes.Route route=valid.computeIfAbsent(pair[0],name->route(c,name));
                if(route==null)continue;
                String key=value.optString("key",null);
                if(key!=null&&(!validKey(key)||!hardware(c,key)))continue;
                String title=safeLabel(value.optString("title",null),110);
                String parent=safeLabel(value.optString("parent",null),220);
                String detail=safeLabel(value.optString("detail",null),140);
                if(title==null)continue;
                SystemPages.Page row=make(route,key,title,parent,parent==null?title:parent);
                JSONArray actions=value.optJSONArray("actions");
                String savedAction=actions!=null&&actions.length()==1?actions.optString(0,null):null;
                if(pair.length==2 && valid.computeIfAbsent(pair[1],name->route(c,name))!=null)
                    row=direct(row,pair[1],route.name,savedAction);
                else if(detail!=null)row=new SystemPages.Page(row.id,row.title,row.feature,row.parent,
                        row.developer,savedAction==null?new String[0]:new String[]{savedAction},
                        row.aliases,row.indexRoute,row.preferenceKey,detail);
                row=row.withIcon(value.optString("iconPackage",null),value.optInt("iconResource",0));
                JSONArray aliases=value.optJSONArray("aliases");
                if(aliases!=null&&aliases.length()<=5){
                    List<String> terms=new ArrayList<>();
                    for(int n=0;n<aliases.length();n++){
                        String term=safeLabel(aliases.optString(n,null),200);
                        if(term!=null)terms.add(term);
                    }
                    row=row.withAliases(terms.toArray(new String[0]));
                }
                add(result,ids,row);
            }
            // Installed accessibility services can change independently of the ROM stamp.
            for(SystemPages.Page row:PublishedSystemSettings.accessibility(c))add(result,ids,row);
            return result;
        }catch(org.json.JSONException | RuntimeException ignored){return PublishedSystemSettings.accessibility(c);}
    }
}

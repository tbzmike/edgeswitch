package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import org.json.JSONArray;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import javax.net.ssl.HttpsURLConnection;

final class WebSearch {
    static final String ENABLED="web_search_enabled",ENGINE="web_search_engine",
        SUGGEST_ENABLED="web_search_suggestions",ACCOUNT_SESSION="web_search_account_session";
    private static final String SERVICE="android.support.customtabs.action.CustomTabsService",
        CATEGORY="androidx.browser.customtabs.category.EphemeralBrowsing",
        SESSION="android.support.customtabs.extra.SESSION",
        EPHEMERAL="androidx.browser.customtabs.extra.ENABLE_EPHEMERAL_BROWSING";
    private static final int MAX_BYTES=48*1024,MAX_SUGGESTIONS=5;
    enum LaunchResult {OPENED,CHOOSER_SHOWN,ENABLING_BROWSER,PRIVATE_BROWSER_UNAVAILABLE,NO_BROWSER,INVALID_QUERY}
    static WebSearchPolicy.Engine engine(SharedPreferences p){
        return WebSearchPolicy.Engine.from(p.getString(ENGINE,"google"));
    }
    static LaunchResult launch(Context context,WebSearchPolicy.Engine engine,String raw,boolean useAccountSession){
        return launch(context,engine,raw,useAccountSession,false);
    }

    static LaunchResult launch(Context context,WebSearchPolicy.Engine engine,String raw,boolean useAccountSession,
                               boolean scannerAuto){
        String url=WebSearchPolicy.resultUrl(engine,raw);
        if(url==null)return LaunchResult.INVALID_QUERY;
        LinkedHashSet<String> preferred=new LinkedHashSet<>();
        preferred.add(browserDefault(context));
        if(scannerAuto){
            ComponentName links=RoutePrefs.get(context,RoutePrefs.FALLBACK);
            if(links!=null)preferred.add(links.getPackageName());
            preferred.add(RoutePrefs.lastBrowser(context));
            preferred.add(RoutePrefs.previousBrowser(context));
        }
        for(String pkg:preferred){
            LaunchResult result=dispatch(context,engine,raw,pkg,useAccountSession,false);
            if(result==LaunchResult.OPENED||result==LaunchResult.ENABLING_BROWSER)return result;
        }
        try {
            context.startActivity(new Intent(context,WebBrowserPickerActivity.class)
                    .putExtra(WebBrowserPickerActivity.QUERY,WebSearchPolicy.query(raw))
                    .putExtra(WebBrowserPickerActivity.ENGINE,engine.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return LaunchResult.CHOOSER_SHOWN;
        }catch(RuntimeException unavailable){return LaunchResult.NO_BROWSER;}
    }

    static LaunchResult dispatch(Context c,WebSearchPolicy.Engine engine,String query,String pkg,
                                 boolean accounts,boolean remember){
        String url=WebSearchPolicy.resultUrl(engine,query);
        if(url==null)return LaunchResult.INVALID_QUERY;
        Browser choice=browser(c,pkg);
        if(choice==null)return LaunchResult.NO_BROWSER;
        if(!accounts&&!choice.privateTabs)return LaunchResult.PRIVATE_BROWSER_UNAVAILABLE;
        if(!choice.frozen)return openBrowser(c,url,pkg,accounts)?LaunchResult.OPENED:LaunchResult.NO_BROWSER;
        try{
            c.startActivity(new Intent(c,EnableActivity.class)
                    .putExtra(EnableActivity.TARGET,choice.component.flattenToString())
                    .putExtra(WebBrowserPickerActivity.QUERY,WebSearchPolicy.query(query))
                    .putExtra(WebBrowserPickerActivity.ENGINE,engine.id)
                    .putExtra(WebBrowserPickerActivity.REMEMBER,remember)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return LaunchResult.ENABLING_BROWSER;
        }catch(RuntimeException unavailable){return LaunchResult.NO_BROWSER;}
    }

    private static final String BROWSER_DEFAULT="web_search_browser_default";
    private static final int BROWSER_FLAGS=PackageManager.MATCH_DEFAULT_ONLY|PackageManager.GET_RESOLVED_FILTER
            |PackageManager.MATCH_ALL;
    private static final int DISABLED_FLAGS=PackageManager.MATCH_DISABLED_COMPONENTS
            |PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;

    static String browserDefault(Context c){return Ui.prefs(c).getString(BROWSER_DEFAULT,null);}
    static void setBrowserDefault(Context c,String pkg){
        if(pkg==null){
            if(RoutePrefs.lastBrowser(c)==null)RoutePrefs.noteBrowserDefault(c,browserDefault(c));
            Ui.prefs(c).edit().remove(BROWSER_DEFAULT).apply();
        }else if(!c.getPackageName().equals(pkg)){
            Ui.prefs(c).edit().putString(BROWSER_DEFAULT,pkg).apply();
            RoutePrefs.noteBrowserDefault(c,pkg);
        }
    }

    static final class Browser {
        final ComponentName component;
        final String pkg,label;
        final boolean privateTabs,frozen;
        Browser(ComponentName component,String label,boolean privateTabs,boolean frozen){
            this.component=component;this.pkg=component.getPackageName();this.label=label;
            this.privateTabs=privateTabs;this.frozen=frozen;
        }
    }
    private static Intent browserProbe(String pkg){
        return new Intent(Intent.ACTION_VIEW,Uri.parse("https://example.com/"))
                .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(pkg);
    }
    private static boolean isBrowser(Context c,ResolveInfo r) {
        return r.activityInfo!=null&&r.activityInfo.exported
                &&r.activityInfo.applicationInfo!=null
                &&!c.getPackageName().equals(r.activityInfo.packageName)
                &&(r.activityInfo.permission==null||c.checkSelfPermission(r.activityInfo.permission)==PackageManager.PERMISSION_GRANTED)
                &&r.filter!=null&&r.filter.hasDataScheme("https")
                &&r.filter.countDataAuthorities()==0&&r.filter.countDataPaths()==0&&r.filter.countDataSchemeSpecificParts()==0;
    }
    private static boolean privateTabs(PackageManager pm,String pkg,boolean includeFrozen){
        int flags=PackageManager.GET_RESOLVED_FILTER|(includeFrozen?DISABLED_FLAGS:0);
        for(ResolveInfo r:pm.queryIntentServices(new Intent(SERVICE).setPackage(pkg),flags)){
            if(r.serviceInfo!=null&&pkg.equals(r.serviceInfo.packageName)&&r.serviceInfo.exported
                    &&r.filter!=null&&r.filter.hasCategory(CATEGORY)
                    &&FileOpenPolicy.enabled(r.serviceInfo.enabled,pm.getComponentEnabledSetting(
                    new ComponentName(pkg,r.serviceInfo.name))))return true;
        }
        return false;
    }

    static List<Browser> browsers(Context c) {
        PackageManager pm=c.getPackageManager();
        java.util.LinkedHashMap<String,Browser> matches=new java.util.LinkedHashMap<>();
        collect(c,null,matches);
        try{
            // Resolve each installed package: some ROMs narrow the global result to the browser role.
            for(android.content.pm.ApplicationInfo app:pm.getInstalledApplications(DISABLED_FLAGS)){
                if(Thread.currentThread().isInterrupted())break;
                if(c.getPackageName().equals(app.packageName)||matches.containsKey(app.packageName)
                        ||(app.flags&android.content.pm.ApplicationInfo.FLAG_INSTALLED)==0)continue;
                collect(c,app.packageName,matches);
            }
        }catch(RuntimeException ignored){/* Keep already discovered browsers. */}
        List<Browser> browsers=new ArrayList<>(matches.values());
        browsers.sort(java.util.Comparator.comparing(x->x.label,String.CASE_INSENSITIVE_ORDER));
        return browsers;
    }

    static Browser browser(Context c,String pkg){
        if(pkg==null||pkg.equals(c.getPackageName()))return null;
        java.util.LinkedHashMap<String,Browser> matches=new java.util.LinkedHashMap<>();
        collect(c,pkg,matches);
        return matches.get(pkg);
    }

    private static void collect(Context c,String pkg,java.util.Map<String,Browser> matches){
        PackageManager pm=c.getPackageManager();
        try{
            for(ResolveInfo r:pm.queryIntentActivities(browserProbe(pkg),BROWSER_FLAGS|DISABLED_FLAGS)){
                if(!isBrowser(c,r))continue;
                android.content.pm.ActivityInfo info=r.activityInfo;
                if(matches.containsKey(info.packageName))continue;
                try{
                    ComponentName component=new ComponentName(info.packageName,info.name);
                    if(!FileOpenPolicy.enabled(info.enabled,pm.getComponentEnabledSetting(component)))continue;
                    boolean frozen=AppLaunch.isDisabled(pm,info.applicationInfo)
                            ||DhizukuFreezer.owns(c,info.packageName);
                    CharSequence label=info.applicationInfo.loadLabel(pm);
                    matches.put(info.packageName,new Browser(component,label==null?info.packageName:label.toString(),
                            privateTabs(pm,info.packageName,frozen),frozen));
                }catch(RuntimeException gone){/* Ignore packages removed during lookup. */}
            }
        }catch(RuntimeException unavailable){/* Keep other matches. */}
    }

    static boolean openBrowser(Context c,String url,String pkg,boolean useAccountSession){
        return openBrowser(c,url,pkg,useAccountSession,false);
    }
    static boolean openBrowser(Context c,String url,String pkg,boolean useAccountSession,boolean window){
        return openBrowser(c,url,pkg,useAccountSession,window,null);
    }
    static boolean openBrowser(Context c,String url,String pkg,boolean useAccountSession,boolean window,Bundle options){
        if(url==null||pkg==null||pkg.equals(c.getPackageName()))return false;
        try{
            Browser browser=browser(c,pkg);
            if(browser==null||browser.frozen||!useAccountSession&&!browser.privateTabs)return false;
            Intent view=new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
                    .setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if(window)view.addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT|Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
            if(!useAccountSession){
                Bundle extras=new Bundle();extras.putBinder(SESSION,null);extras.putBoolean(EPHEMERAL,true);
                view.putExtras(extras);
            }
            c.startActivity(view,options);
            return true;
        }catch(RuntimeException unavailable){return false;}
    }

    static List<String> suggestions(WebSearchPolicy.Engine engine,String raw){
        final String q=WebSearchPolicy.query(raw);
        final String url=WebSearchPolicy.suggestionsUrl(engine,q);
        // Do not issue a suggestion request if another app feature installs a shared cookie handler.
        if(url==null||Thread.currentThread().isInterrupted()||java.net.CookieHandler.getDefault()!=null)
            return Collections.emptyList();
        HttpsURLConnection c=null;
        try {
            c=(HttpsURLConnection)new URL(url).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(2200); c.setReadTimeout(2200); c.setUseCaches(false);
            c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("Cache-Control","no-store");
            if(c.getResponseCode()!=200||c.getContentLength()>MAX_BYTES)return Collections.emptyList();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] bytes=new byte[2048]; int n;
                while((n=in.read(bytes))!=-1){
                    if(out.size()+n>MAX_BYTES||Thread.currentThread().isInterrupted())return Collections.emptyList();
                    out.write(bytes,0,n);
                }
                JSONArray values=new JSONArray(new String(out.toByteArray(),StandardCharsets.UTF_8)).optJSONArray(1);
                if(values==null)return Collections.emptyList();
                ArrayList<String> valid=new ArrayList<>(); LinkedHashSet<String> seen=new LinkedHashSet<>();
                seen.add(q.toLowerCase(java.util.Locale.ROOT));
                for(int i=0;i<values.length()&&valid.size()<MAX_SUGGESTIONS;i++){
                    Object value=values.opt(i);
                    if(value instanceof String){
                        String item=WebSearchPolicy.query((String)value);
                        if(!item.isEmpty()&&seen.add(item.toLowerCase(java.util.Locale.ROOT)))valid.add(item);
                    }
                }
                return valid;
            }
        } catch(Exception unavailable){return Collections.emptyList();}
        finally {if(c!=null)c.disconnect();}
    }
}

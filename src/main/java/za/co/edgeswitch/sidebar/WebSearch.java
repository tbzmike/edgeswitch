package za.co.edgeswitch.sidebar;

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
    enum LaunchResult {OPENED,CHOOSER_SHOWN,PRIVATE_BROWSER_UNAVAILABLE,NO_BROWSER,INVALID_QUERY}
    static WebSearchPolicy.Engine engine(SharedPreferences p){
        return WebSearchPolicy.Engine.from(p.getString(ENGINE,"google"));
    }
    static LaunchResult launch(Context context,WebSearchPolicy.Engine engine,String raw,boolean useAccountSession){
        String url=WebSearchPolicy.resultUrl(engine,raw);
        if(url==null)return LaunchResult.INVALID_QUERY;
        String remembered=browserDefault(context);
        if(openBrowser(context,url,remembered,useAccountSession))return LaunchResult.OPENED;
        try {
            context.startActivity(new Intent(context,WebBrowserPickerActivity.class)
                    .putExtra(WebBrowserPickerActivity.QUERY,WebSearchPolicy.query(raw))
                    .putExtra(WebBrowserPickerActivity.ENGINE,engine.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return LaunchResult.CHOOSER_SHOWN;
        }catch(RuntimeException unavailable){return LaunchResult.NO_BROWSER;}
    }

    private static final String BROWSER_DEFAULT="web_search_browser_default";
    private static final int BROWSER_FLAGS=PackageManager.MATCH_DEFAULT_ONLY|PackageManager.GET_RESOLVED_FILTER
            |PackageManager.MATCH_ALL;

    static String browserDefault(Context c){return Ui.prefs(c).getString(BROWSER_DEFAULT,null);}
    static void setBrowserDefault(Context c,String pkg){
        if(pkg==null)Ui.prefs(c).edit().remove(BROWSER_DEFAULT).apply();
        else if(!c.getPackageName().equals(pkg))Ui.prefs(c).edit().putString(BROWSER_DEFAULT,pkg).apply();
    }

    static final class Browser {
        final String pkg,label;
        final boolean privateTabs;
        Browser(String pkg,String label,boolean privateTabs){
            this.pkg=pkg;this.label=label;this.privateTabs=privateTabs;
        }
    }
    private static Intent browserProbe(String pkg){
        return new Intent(Intent.ACTION_VIEW,Uri.parse("https://example.com/"))
                .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(pkg);
    }
    private static boolean isBrowser(Context c,ResolveInfo r) {
        return r.activityInfo!=null&&r.activityInfo.exported&&r.activityInfo.enabled
                &&r.activityInfo.applicationInfo!=null&&r.activityInfo.applicationInfo.enabled
                &&!c.getPackageName().equals(r.activityInfo.packageName)
                &&(r.activityInfo.permission==null||c.checkSelfPermission(r.activityInfo.permission)==PackageManager.PERMISSION_GRANTED)
                &&r.filter!=null&&r.filter.hasDataScheme("https")
                &&r.filter.countDataAuthorities()==0&&r.filter.countDataPaths()==0&&r.filter.countDataSchemeSpecificParts()==0;
    }
    private static boolean privateTabs(PackageManager pm,String pkg){
        for(ResolveInfo r:pm.queryIntentServices(new Intent(SERVICE).setPackage(pkg),PackageManager.GET_RESOLVED_FILTER)){
            if(r.serviceInfo!=null&&pkg.equals(r.serviceInfo.packageName)&&r.serviceInfo.exported
                    &&r.filter!=null&&r.filter.hasCategory(CATEGORY))return true;
        }
        return false;
    }

    static List<Browser> browsers(Context c) {
        PackageManager pm=c.getPackageManager();
        java.util.LinkedHashMap<String,ResolveInfo> matches=new java.util.LinkedHashMap<>();
        try{
            // MATCH_ALL prevents Android narrowing this list to the browser role holder.
            for(ResolveInfo r:pm.queryIntentActivities(browserProbe(null),BROWSER_FLAGS))
                addBrowser(c,r,matches);
            // Some ROM resolvers still filter the global list. Recover explicitly, only on demand.
            if(matches.size()<2)for(android.content.pm.ApplicationInfo app:pm.getInstalledApplications(0)){
                if(Thread.currentThread().isInterrupted())break;
                if(!app.enabled||c.getPackageName().equals(app.packageName)||matches.containsKey(app.packageName))continue;
                for(ResolveInfo r:pm.queryIntentActivities(browserProbe(app.packageName),BROWSER_FLAGS))
                    addBrowser(c,r,matches);
            }
        }catch(RuntimeException ignored){/* Keep already discovered browsers. */}
        List<Browser> browsers=new ArrayList<>();
        for(java.util.Map.Entry<String,ResolveInfo> e:matches.entrySet()){
            if(Thread.currentThread().isInterrupted())break;
            try{
                CharSequence label=e.getValue().activityInfo.applicationInfo.loadLabel(pm);
                boolean ephemeral=false;
                try{ephemeral=privateTabs(pm,e.getKey());}catch(RuntimeException ignored){}
                browsers.add(new Browser(e.getKey(),label==null?e.getKey():label.toString(),ephemeral));
            }catch(RuntimeException gone){/* Ignore uninstalled packages. */}
        }
        browsers.sort(java.util.Comparator.comparing(x->x.label,String.CASE_INSENSITIVE_ORDER));
        return browsers;
    }
    private static void addBrowser(Context c,ResolveInfo r,java.util.Map<String,ResolveInfo> matches){
        if(isBrowser(c,r))matches.putIfAbsent(r.activityInfo.packageName,r);
    }

    static boolean openBrowser(Context c,String url,String pkg,boolean useAccountSession){
        if(url==null||pkg==null||pkg.equals(c.getPackageName()))return false;
        PackageManager pm=c.getPackageManager();
        try{
            boolean browser=false;
            for(ResolveInfo r:pm.queryIntentActivities(browserProbe(pkg),BROWSER_FLAGS))
                if(isBrowser(c,r)&&pkg.equals(r.activityInfo.packageName)){browser=true;break;}
            if(!browser||!useAccountSession&&!privateTabs(pm,pkg))return false;
            Intent view=new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
                    .setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if(!useAccountSession){
                Bundle extras=new Bundle();extras.putBinder(SESSION,null);extras.putBoolean(EPHEMERAL,true);
                view.putExtras(extras);
            }
            c.startActivity(view);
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

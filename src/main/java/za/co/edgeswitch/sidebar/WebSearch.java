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
        PackageManager pm=context.getPackageManager();
        Intent probe=new Intent(Intent.ACTION_VIEW,Uri.parse("https://example.com/")).addCategory(Intent.CATEGORY_BROWSABLE);
        Intent view=new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            List<ResolveInfo> browsers=pm.queryIntentActivities(probe,PackageManager.MATCH_DEFAULT_ONLY|PackageManager.GET_RESOLVED_FILTER);
            LinkedHashSet<String> packages=new LinkedHashSet<>();
            ResolveInfo preferred=pm.resolveActivity(probe,PackageManager.MATCH_DEFAULT_ONLY);
            String preferredPkg=preferred==null||preferred.activityInfo==null?null:preferred.activityInfo.packageName;
            for(ResolveInfo b:browsers)if(isBrowser(b)&&!context.getPackageName().equals(b.activityInfo.packageName)&&b.activityInfo.packageName.equals(preferredPkg))packages.add(preferredPkg);
            for(ResolveInfo b:browsers)if(isBrowser(b)&&!context.getPackageName().equals(b.activityInfo.packageName))packages.add(b.activityInfo.packageName);
            if(packages.isEmpty())return useAccountSession?LaunchResult.NO_BROWSER:LaunchResult.PRIVATE_BROWSER_UNAVAILABLE;
            if(useAccountSession){
                if(packages.size()==1||packages.contains(preferredPkg)){
                    context.startActivity(view.setPackage(packages.iterator().next()));
                } else {
                    ArrayList<Intent> choices=new ArrayList<>();
                    for(String pkg:packages)choices.add(new Intent(view).setPackage(pkg));
                    Intent chooser=Intent.createChooser(choices.remove(0),"Open web search in browser")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS,choices.toArray(new Intent[0]));
                    context.startActivity(chooser);
                    return LaunchResult.CHOOSER_SHOWN;
                }
                return LaunchResult.OPENED;
            }
            List<ResolveInfo> services=pm.queryIntentServices(new Intent(SERVICE),PackageManager.GET_RESOLVED_FILTER);
            for(String pkg:packages)for(ResolveInfo service:services){
                if(service.serviceInfo==null||!pkg.equals(service.serviceInfo.packageName)
                        ||service.filter==null||!service.filter.hasCategory(CATEGORY))continue;
                Bundle extras=new Bundle(); extras.putBinder(SESSION,null); extras.putBoolean(EPHEMERAL,true);
                try{context.startActivity(new Intent(view).setPackage(pkg).putExtras(extras));return LaunchResult.OPENED;}
                catch(RuntimeException unavailable){/* try another ephemeral browser */}
            }
        }catch(RuntimeException unavailable){/* never downgrade privacy */}
        return useAccountSession?LaunchResult.NO_BROWSER:LaunchResult.PRIVATE_BROWSER_UNAVAILABLE;
    }

    private static boolean isBrowser(ResolveInfo b) {
        return b.activityInfo!=null&&b.filter!=null&&b.filter.hasDataScheme("https")
                &&b.filter.countDataAuthorities()==0&&b.filter.countDataPaths()==0&&b.filter.countDataSchemeSpecificParts()==0;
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

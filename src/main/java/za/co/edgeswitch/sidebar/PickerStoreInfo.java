package za.co.edgeswitch.sidebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.text.Html;
import android.util.LruCache;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Optional, user-initiated lookup only. Never takes a file, URI, link, or installed-app list. */
final class PickerStoreInfo {
    private static final int LIMIT=384*1024;
    private static final LruCache<String,String> CACHE=new LruCache<>(24);
    private static final Pattern PACKAGE=Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    private static final Pattern META=Pattern.compile("<meta\\b[^>]{0,3500}>",Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTR=Pattern.compile("([A-Za-z_:][A-Za-z0-9_:-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')",Pattern.CASE_INSENSITIVE);

    private PickerStoreInfo(){}

    static void show(Activity activity,ComponentName component,String label,String support) {
        String pkg=component.getPackageName();
        String local=installed(activity,pkg);
        String details=support+"\n"+pkg
                +(local.isEmpty()?"":"\n\nInstalled app description: "+local)
                +"\n\nStore lookup sends only this app’s package name to the store you choose."
                +" It never sends what you’re sharing. Store descriptions don’t decide compatibility.";
        new AlertDialog.Builder(activity).setTitle(label).setMessage(details)
                .setPositiveButton("Google Play",(d,w)->lookup(activity,pkg,label,"Google Play"))
                .setNeutralButton("F-Droid",(d,w)->lookup(activity,pkg,label,"F-Droid"))
                .setNegativeButton("Close",null).show();
    }

    private static void lookup(Activity activity,String pkg,String label,String store) {
        if(pkg.length()>230||!PACKAGE.matcher(pkg).matches())return;
        String key=store+"|"+pkg;
        String cached=CACHE.get(key);
        if(cached!=null){display(activity,label,store,cached);return;}
        Toast.makeText(activity,"Looking up "+label+"…",Toast.LENGTH_SHORT).show();
        new Thread(()->{
            String found=download(pkg,store).text;
            if(found!=null){
                CACHE.put(key,found);
                try{AppDescriptions.get(activity).save(pkg,found,store);}
                catch(RuntimeException unavailable){}
            }
            activity.runOnUiThread(()->display(activity,label,store,found));
        },"EdgeSwitch app description").start();
    }

    private static void display(Activity activity,String label,String store,String description) {
        if(activity.isFinishing()||activity.isDestroyed())return;
        new AlertDialog.Builder(activity).setTitle(label+" · "+store)
                .setMessage(description==null?"No public description was available for this app.":description)
                .setPositiveButton("Close",null).show();
    }

    static String installed(android.content.Context context,String pkg){
        try {
            PackageManager manager=context.getPackageManager();
            ApplicationInfo app=manager.getApplicationInfo(pkg,AppLaunch.MATCH_INACTIVE);
            CharSequence loaded=app.loadDescription(manager);
            return loaded==null?"":plain(loaded.toString());
        }catch(PackageManager.NameNotFoundException|RuntimeException ignored){return "";}
    }

    static final class Result {
        final String text;
        final boolean throttled;
        Result(String text,boolean throttled){this.text=text;this.throttled=throttled;}
    }
    private static final Result MISSING=new Result(null,false), LIMITED=new Result(null,true);

    static Result download(String pkg,String store) {
        if(pkg==null||pkg.length()>230||!PACKAGE.matcher(pkg).matches()
                ||(!store.equals("Google Play")&&!store.equals("F-Droid")))return MISSING;
        HttpsURLConnection connection=null;
        try {
            URL url=new URL(store.equals("F-Droid")?"https://f-droid.org/en/packages/"+pkg+"/"
                    :"https://play.google.com/store/apps/details?id="+pkg+"&hl=en");
            connection=(HttpsURLConnection)url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(3500);
            connection.setReadTimeout(3000);
            connection.setRequestProperty("Accept","text/html");
            int code=connection.getResponseCode();
            if(code==403||code==429||code==503)return LIMITED;
            if(code!=200)return MISSING;
            String type=connection.getContentType();
            if(type==null||!type.toLowerCase(java.util.Locale.ROOT).startsWith("text/html"))return MISSING;
            try(InputStream in=connection.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] chunk=new byte[8192]; int n;
                long deadline=android.os.SystemClock.elapsedRealtime()+5000;
                while(!Thread.currentThread().isInterrupted() && out.size()<LIMIT && android.os.SystemClock.elapsedRealtime()<deadline
                        && (n=in.read(chunk,0,Math.min(chunk.length,LIMIT-out.size())))>0)out.write(chunk,0,n);
                return new Result(extract(new String(out.toByteArray(),StandardCharsets.UTF_8)),false);
            }
        }catch(java.io.IOException|RuntimeException unavailable){return MISSING;}
        finally{if(connection!=null)connection.disconnect();}
    }

    static String extract(String page) {
        Matcher tags=META.matcher(page);
        while(tags.find()){
            Matcher attrs=ATTR.matcher(tags.group());
            String content=null; boolean description=false;
            while(attrs.find()){
                String key=attrs.group(1).toLowerCase(java.util.Locale.ROOT);
                String value=attrs.group(2)==null?attrs.group(3):attrs.group(2);
                if(key.equals("content"))content=value;
                if(key.equals("name")||key.equals("property")||key.equals("itemprop"))
                    description|=value.equalsIgnoreCase("description")||value.equalsIgnoreCase("og:description");
            }
            if(description&&content!=null){
                String value=plain(Html.fromHtml(content,Html.FROM_HTML_MODE_LEGACY).toString());
                String lower=value.toLowerCase(java.util.Locale.ROOT);
                if(!value.isEmpty()&&!lower.startsWith("f-droid is an installable")
                        &&!lower.startsWith("enjoy millions of the latest"))return value;
            }
        }
        return null;
    }

    private static String plain(String text) {
        String out=text.replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").replaceAll(" +"," ").trim();
        return out.length()<=1200?out:out.substring(0,1199)+"…";
    }
}

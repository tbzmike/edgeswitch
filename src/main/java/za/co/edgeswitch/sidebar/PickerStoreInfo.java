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
import java.net.URI;
import org.json.JSONObject;
import org.json.JSONException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Optional, user-initiated lookup only. Never takes a file, URI, link, or installed-app list. */
final class PickerStoreInfo {
    private static final int LIMIT=384*1024;
    private static final LruCache<String,String> CACHE=new LruCache<>(24);
    private static final Pattern META=Pattern.compile("<meta\\b[^>]{0,3500}>",Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTR=Pattern.compile("([A-Za-z_:][A-Za-z0-9_:-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')",Pattern.CASE_INSENSITIVE);

    private PickerStoreInfo(){}

    static void show(Activity activity,ComponentName component,String label,String support) {
        String pkg=component.getPackageName();
        String local=installed(activity,pkg);
        String details=support+"\n"+pkg
                +(local.isEmpty()?"":"\n\nInstalled app description: "+local)
                +"\n\nStore lookup sends this app’s package name, or its name for Uptodown, to the store you choose."
                +" It never sends what you’re sharing. Store descriptions don’t decide compatibility.";
        new AlertDialog.Builder(activity).setTitle(label).setMessage(details)
                .setPositiveButton("Look up in store",(d,w)->{
                    DescriptionStores[] stores=DescriptionStores.values();
                    String[] labels=new String[stores.length];
                    for(int i=0;i<stores.length;i++)labels[i]=stores[i].title;
                    new AlertDialog.Builder(activity).setTitle("Choose a store").setItems(labels,
                            (dialog,which)->lookup(activity,pkg,label,stores[which]))
                            .setNegativeButton("Cancel",null).show();
                }).setNegativeButton("Close",null).show();
    }

    private static void lookup(Activity activity,String pkg,String label,DescriptionStores store) {
        if(!DescriptionStores.validPackage(pkg))return;
        String key=store.title+"|"+pkg;
        String cached=CACHE.get(key);
        if(cached!=null){display(activity,label,store.title,cached);return;}
        Toast.makeText(activity,"Looking up "+label+"…",Toast.LENGTH_SHORT).show();
        new Thread(()->{
            String found=download(pkg,label,store).text;
            if(found!=null){
                CACHE.put(key,found);
                try{AppDescriptions.get(activity).save(pkg,found,store.title);}
                catch(RuntimeException unavailable){}
            }
            activity.runOnUiThread(()->display(activity,label,store.title,found));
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

    static Result download(String pkg,String label,DescriptionStores store) {
        URI endpoint=store.endpoint(pkg,label);
        if(endpoint==null)return MISSING;
        HttpsURLConnection connection=null;
        try {
            URI target=endpoint;
            for(int attempt=0;attempt<2;attempt++){
                if(Thread.currentThread().isInterrupted())return MISSING;
                connection=(HttpsURLConnection)target.toURL().openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(3500);
                connection.setReadTimeout(3000);
                boolean json=store==DescriptionStores.APTOIDE;
                connection.setRequestProperty("Accept",json?"application/json":"text/html");
                int code=connection.getResponseCode();
                if(code==403||code==429||code==503)return LIMITED;
                if(code>=300&&code<400&&attempt==0&&store==DescriptionStores.APKPURE){
                    String location=connection.getHeaderField("Location");
                    if(location==null)return MISSING;
                    URI listing=target.resolve(location);
                    if(!store.safeApkPureListing(listing,pkg))return MISSING;
                    connection.disconnect();connection=null;target=listing;
                    continue;
                }
                if(code!=200)return MISSING;
                String type=connection.getContentType();
                if(type==null||!type.toLowerCase(java.util.Locale.ROOT)
                        .startsWith(json?"application/json":"text/html"))return MISSING;
                try(InputStream in=connection.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                    byte[] chunk=new byte[8192]; int n,inspectAt=16*1024;
                    long deadline=android.os.SystemClock.elapsedRealtime()+5000;
                    while(!Thread.currentThread().isInterrupted() && out.size()<LIMIT
                            && android.os.SystemClock.elapsedRealtime()<deadline
                            && (n=in.read(chunk,0,Math.min(chunk.length,LIMIT-out.size())))>0){
                        out.write(chunk,0,n);
                        if(!json&&out.size()>=inspectAt){
                            String text=descriptionForPage(out.toString("UTF-8"),pkg,store);
                            if(text!=null)return new Result(text,false);
                            inspectAt*=2;
                        }
                    }
                    String page=new String(out.toByteArray(),StandardCharsets.UTF_8);
                    return new Result(json?aptoideDescription(page,pkg):descriptionForPage(page,pkg,store),false);
                }
            }
            return MISSING;
        }catch(java.io.IOException|RuntimeException unavailable){return MISSING;}
        finally{if(connection!=null)connection.disconnect();}
    }

    static String descriptionForPage(String page,String pkg,DescriptionStores store){
        if(store==DescriptionStores.UPTODOWN&&!DescriptionStores.uptodownPackage(page,pkg))return null;
        return extract(page);
    }

    static String aptoideDescription(String json,String pkg){
        try{
            JSONObject data=new JSONObject(json).getJSONObject("nodes").getJSONObject("meta").getJSONObject("data");
            if(!pkg.equals(data.optString("package")))return null;
            String value=plain(Html.fromHtml(data.getJSONObject("media").optString("description",""),
                    Html.FROM_HTML_MODE_LEGACY).toString());
            return value.isEmpty()?null:value;
        }catch(JSONException unavailable){return null;}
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

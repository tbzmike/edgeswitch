package za.co.edgeswitch.sidebar;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Small app-private snapshot of declarations. Not an authority for launching any link. */
final class LinkSupportIndex {
    private static final int SCHEMA=1, MAX_BYTES=4*1024*1024;
    private static final int FLAGS=PackageManager.MATCH_DISABLED_COMPONENTS
            |PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS;
    private static final Object LOCK=new Object();
    private static volatile Snapshot memory;
    private LinkSupportIndex(){}
    static final class Row {
        final String pkg,label,path;
        final long update;
        final ApkLinkManifest.Links links;
        final boolean frozen;
        Row(String pkg,String label,String path,long update,ApkLinkManifest.Links links,boolean frozen){
            this.pkg=pkg;this.label=label;this.path=path;this.update=update;this.links=links;this.frozen=frozen;
        }
    }
    static final class Snapshot {
        final Map<String,Row> rows;
        final long when;
        final int rescanned,unknown;
        Snapshot(Map<String,Row> rows,long when,int rescanned){
            this.rows=Collections.unmodifiableMap(rows);this.when=when;this.rescanned=rescanned;
            int n=0;for(Row row:rows.values())if(!row.links.complete)n++;
            unknown=n;
        }
        List<Row> alphabetic(){
            List<Row> sorted=new ArrayList<>(rows.values());
            sorted.sort(Comparator.comparing((Row row)->row.label,String.CASE_INSENSITIVE_ORDER).thenComparing(row->row.pkg));
            return sorted;
        }
    }

    private static AtomicFile file(Context c){return new AtomicFile(new File(c.getFilesDir(),"link-support-v1.json"));}
    static Snapshot read(Context c){
        Snapshot fresh=memory;
        if(fresh!=null)return fresh;
        synchronized(LOCK){if(memory==null)memory=decode(c);return memory;}
    }
    private static Snapshot decode(Context c){
        Map<String,Row> rows=new LinkedHashMap<>();
        try{
            AtomicFile f=file(c);
            if(f.getBaseFile().length()>MAX_BYTES)throw new IllegalStateException();
            byte[] raw=f.readFully();
            if(raw.length>MAX_BYTES)throw new IllegalStateException();
            JSONObject body=new JSONObject(new String(raw,StandardCharsets.UTF_8));
            if(body.getInt("schema")!=SCHEMA||!Build.FINGERPRINT.equals(body.optString("build")))return new Snapshot(rows,0,0);
            JSONArray list=body.getJSONArray("rows");
            for(int i=0;i<list.length();i++){
                JSONObject record=list.getJSONObject(i);
                ApkLinkManifest.Links links=new ApkLinkManifest.Links();
                JSONArray domains=record.getJSONArray("domains");
                for(int j=0;j<domains.length();j++)links.domains.add(domains.getString(j));
                links.complete=record.optBoolean("complete",false);
                links.generic=record.optBoolean("browser");
                links.mail=record.optBoolean("mail");
                String pkg=record.getString("pkg");
                rows.put(pkg,new Row(pkg,record.getString("label"),record.getString("path"),
                        record.getLong("update"),links,record.optBoolean("frozen")));
            }
            return new Snapshot(rows,body.optLong("when"),body.optInt("rescanned"));
        }catch(Exception noCache){return new Snapshot(new LinkedHashMap<>(),0,0);}
    }
    private static String paths(ApplicationInfo app){
        StringBuilder path=new StringBuilder(app.sourceDir==null?"":app.sourceDir);
        if(app.splitSourceDirs!=null)for(String split:app.splitSourceDirs)path.append('\n').append(split);
        return path.toString();
    }

    static Snapshot refresh(Context c,CancellationSignal cancel){
        synchronized(LOCK){
            cancel.throwIfCanceled();
            Snapshot prior=read(c);
            PackageManager pm=c.getPackageManager();
            Map<String,Row> next=new LinkedHashMap<>();
            int scanned=0;
            for(PackageInfo pack:pm.getInstalledPackages(FLAGS)){
                cancel.throwIfCanceled();
                ApplicationInfo app=pack.applicationInfo;
                if(app==null||app.packageName==null||app.packageName.equals(c.getPackageName())
                        ||(app.flags&ApplicationInfo.FLAG_INSTALLED)==0)continue;
                String pkg=app.packageName,path=paths(app);
                Row old=prior.rows.get(pkg);
                ApkLinkManifest.Links links;
                if(old!=null&&old.links.complete&&old.update==pack.lastUpdateTime&&old.path.equals(path))links=old.links;
                else {
                    scanned++;
                    links=new ApkLinkManifest.Links();
                    try{
                        ApkLinkManifest.read(app.sourceDir,links);
                        if(app.splitSourceDirs!=null)for(String split:app.splitSourceDirs){
                            cancel.throwIfCanceled();
                            ApkLinkManifest.read(split,links);
                        }
                    }catch(android.os.OperationCanceledException stop){throw stop;}
                    catch(Exception unreadable){links.complete=false;}
                }
                CharSequence display;
                try{display=app.loadLabel(pm);}catch(RuntimeException missing){display=null;}
                String label=display==null?pkg:display.toString().replaceAll("[\\p{Cntrl}\u202a-\u202e\u2066-\u2069]"," ").trim();
                if(label.isEmpty())label=pkg;
                if(label.length()>140)label=label.substring(0,140);
                boolean frozen=!app.enabled;
                try{frozen=AppLaunch.isDisabled(pm,app);}catch(RuntimeException ignored){}
                next.put(pkg,new Row(pkg,label,path,pack.lastUpdateTime,links,frozen));
            }
            cancel.throwIfCanceled();
            Snapshot snapshot=new Snapshot(next,System.currentTimeMillis(),scanned);
            if(!encode(c,snapshot))throw new IllegalStateException("Could not save app link index");
            memory=snapshot;
            return snapshot;
        }
    }
    private static boolean encode(Context c,Snapshot value){
        AtomicFile f=file(c);FileOutputStream out=null;
        try{
            JSONArray list=new JSONArray();
            for(Row row:value.rows.values())
                list.put(new JSONObject().put("pkg",row.pkg).put("label",row.label).put("path",row.path)
                    .put("update",row.update).put("domains",new JSONArray(row.links.domains))
                    .put("complete",row.links.complete).put("browser",row.links.generic)
                    .put("mail",row.links.mail).put("frozen",row.frozen));
            byte[] bytes=new JSONObject().put("schema",SCHEMA).put("build",Build.FINGERPRINT).put("when",value.when)
                .put("rescanned",value.rescanned).put("rows",list).toString().getBytes(StandardCharsets.UTF_8);
            if(bytes.length>MAX_BYTES)return false;
            out=f.startWrite();out.write(bytes);f.finishWrite(out);return true;
        }catch(Exception noWrite){if(out!=null)f.failWrite(out);return false;}
    }

    static boolean mayDeclareSite(Snapshot index,PackageInfo info,String scheme,String host){
        ApplicationInfo app=info.applicationInfo;
        Row cached=index.rows.get(app.packageName);
        return cached==null||!cached.links.complete||cached.update!=info.lastUpdateTime
                ||!cached.path.equals(paths(app))||cached.links.generic||cached.links.supports(scheme,host);
    }

    static boolean needsExactLookup(Snapshot index,ApplicationInfo app,String scheme,String host){
        Row cached=index.rows.get(app.packageName);
        // A new/changed/unreadable app is always checked live. Even positive cache
        // matches must pass the exact Android activity filter before being offered.
        return cached==null||!cached.links.complete||!cached.path.equals(paths(app))||cached.links.supports(scheme,host);
    }
}

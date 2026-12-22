package za.co.edgeswitch.sidebar;

import android.content.ComponentName;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.PatternMatcher;
import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Local fallback for frozen packages whose exact filters are omitted by the ROM resolver.
 * Only exact, exported, enabled component declarations are candidates; the live resolver
 * must confirm the activity again after thaw. No guessing from package names or web hosts. */
final class FrozenWebDeclarations {
    private static final int CAP=160;
    private static final Map<String,Entry> cache=new LinkedHashMap<String,Entry>(32,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,Entry> oldest){return size()>CAP;}
    };
    private FrozenWebDeclarations(){}
    private static final class Entry{
        final String paths;
        final long version;
        final List<ApkLinkManifest.Declaration> routes;
        Entry(String paths,long version,List<ApkLinkManifest.Declaration> routes){
            this.paths=paths;this.version=version;this.routes=routes;
        }
    }
    static List<ApkLinkManifest.Declaration> declarations(PackageInfo info){
        ApplicationInfo app=info.applicationInfo;
        if(app==null||app.sourceDir==null)return Collections.emptyList();
        String paths=app.sourceDir+java.util.Arrays.toString(app.splitSourceDirs);
        synchronized(cache){
            Entry old=cache.get(app.packageName);
            if(old!=null&&old.version==info.lastUpdateTime&&old.paths.equals(paths))return old.routes;
        }
        ApkLinkManifest.Links links=new ApkLinkManifest.Links(true);
        try{
            ApkLinkManifest.read(app.sourceDir,links);
            if(app.splitSourceDirs!=null)for(String split:app.splitSourceDirs){
                if(Thread.currentThread().isInterrupted())return Collections.emptyList();
                ApkLinkManifest.read(split,links);
            }
        }catch(Exception unavailable){return Collections.emptyList();}
        List<ApkLinkManifest.Declaration> routes=Collections.unmodifiableList(links.declarations);
        synchronized(cache){cache.put(app.packageName,new Entry(paths,info.lastUpdateTime,routes));}
        return routes;
    }
    static ComponentName component(String pkg,String name){
        if(name.startsWith("."))name=pkg+name;
        else if(name.indexOf('.')<0)name=pkg+"."+name;
        return new ComponentName(pkg,name);
    }
    static boolean matches(ApkLinkManifest.Declaration declaration,URI link){
        try{
            IntentFilter filter=new IntentFilter();
            for(Map<String,String> data:declaration.data){
                // These constrain URI matching beyond what the static data-spec API
                // can express. The ordinary platform resolver still handles them.
                for(String key:data.keySet())if(key.startsWith("query")||key.startsWith("fragment")
                        ||key.equals("mimeGroup"))return false;
                String scheme=data.get("scheme"),host=data.get("host"),port=data.get("port"),mime=data.get("mimeType");
                if(scheme!=null)filter.addDataScheme(scheme);
                if(host!=null)filter.addDataAuthority(host,port);
                // ACTION_VIEW carries no MIME type. Do not claim typed links.
                if(mime!=null)return false;
                paths(filter,data,false,"path");
                paths(filter,data,true,"ssp");
            }
            Uri uri=Uri.parse(link.toASCIIString());
            return WebLinkRouting.specificAuthority(filter,link)
                    &&filter.matchData(null,link.getScheme(),uri)>=0;
        }catch(RuntimeException malformed){return false;}
    }
    private static void paths(IntentFilter filter,Map<String,String> data,boolean ssp,String base){
        String[] endings={"","Prefix","Pattern","AdvancedPattern","Suffix"};
        int[] types={PatternMatcher.PATTERN_LITERAL,PatternMatcher.PATTERN_PREFIX,PatternMatcher.PATTERN_SIMPLE_GLOB,
                PatternMatcher.PATTERN_ADVANCED_GLOB,PatternMatcher.PATTERN_SUFFIX};
        for(int i=0;i<endings.length;i++){
            String value=data.get(base+endings[i]);
            if(value==null)continue;
            if(ssp)filter.addDataSchemeSpecificPart(value,types[i]);
            else filter.addDataPath(value,types[i]);
        }
    }
}

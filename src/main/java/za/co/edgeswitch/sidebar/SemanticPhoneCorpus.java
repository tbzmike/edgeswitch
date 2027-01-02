package za.co.edgeswitch.sidebar;

import android.content.Context;
import java.util.*;

/** Meaning search uses exactly the existing searchable, launchable catalog rows. */
final class SemanticPhoneCorpus {
    static final String APP="app:", FEATURE="feature:", TAG="tag:";
    private static final int MAX=5000;
    private SemanticPhoneCorpus(){}
    static Map<String,String> features(Context context) {
        return features(SidebarService.buildCatalog(context,true));
    }
    static Map<String,String> features(SidebarService.Catalog catalog){
        Map<String,String> items=new LinkedHashMap<>();
        // Device settings first; the catalog only includes routes available on this phone.
        for(SidebarService.Entry e:catalog.items) if(e.page!=null) {
            SystemPages.Page p=e.page;
            StringBuilder text=new StringBuilder(p.title);
            if(p.parent!=null)text.append(". ").append(p.parent);
            for(String alias:p.aliases)text.append(". ").append(alias);
            items.put(e.key,text.toString());
            if(items.size()>=MAX)return items;
        }
        // Public, existing app features and shortcuts, not guessed internal activities.
        for(SidebarService.Entry e:catalog.items) if(e.action!=null&&!e.action.contact&&!e.action.shellPreset()&&e.action.bulkAction()==null){
            items.putIfAbsent(e.key,e.label+". "+e.action.detail);
            if(items.size()>=MAX)break;
        }
        for(SidebarService.Entry e:catalog.items) if(e.appPage!=null&&items.size()<MAX){
            items.putIfAbsent(e.key,e.label+". "+e.appPage.title+". "+String.join(". ",e.appPage.triggers));
        }
        return items;
    }
    static Map<String,String> tags(Context context){
        Map<String,String> out=new TreeMap<>();
        for(Map.Entry<String,List<String>> e:new Tags(context).snapshot().entrySet()){
            // Contacts are not in the shared phone catalog; their existing literal tag search stays intact.
            if(e.getKey().startsWith("ct:")||e.getKey().startsWith("web-")||e.getKey().startsWith("phone-history:"))continue;
            for(String tag:e.getValue()){
                String key=SearchRank.key(tag);
                if(!key.isEmpty()&&out.size()<MAX)out.putIfAbsent(key,tag);
            }
        }
        return out;
    }
    static boolean hasTag(List<String> tags,String normalized){
        if(tags==null)return false;
        for(String t:tags)if(normalized.equals(SearchRank.key(t)))return true;
        return false;
    }
}
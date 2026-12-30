package za.co.edgeswitch.sidebar;

import java.util.Map;

final class ContactSearchPolicy {
    private static final String MIME="vnd.android.cursor.item/vnd.";
    private ContactSearchPolicy() {}

    static final class Query {
        final String key, scope;
        Query(String key,String scope) { this.key=key; this.scope=scope; }
    }

    static Query parse(String key,Map<String,String> scopes) {
        int longest=0;
        String person=key, scope="";
        for(Map.Entry<String,String> entry:scopes.entrySet()) {
            String app=entry.getKey();
            if(app.length()<=longest || app.length()>=key.length()) continue;
            String remainder=key.startsWith(app+" ")?key.substring(app.length()+1):
                    key.endsWith(" "+app)?key.substring(0,key.length()-app.length()-1):"";
            if(remainder.length()<2) continue;
            person=remainder; scope=entry.getValue(); longest=app.length();
        }
        return new Query(person,scope);
    }

    static int shortcutRank(String query,String label,String owner) {
        return shortcutRank(SearchRank.query(query),label,owner);
    }

    static int shortcutRank(SearchRank.Query query,String label,String owner) {
        int direct=query.score(label,"");
        if(direct==0||owner.isEmpty()||query.key.equals(owner)) return direct;
        // The app name alone must not flood the app's own result with its features.
        if(query.score(owner,"")!=SearchRank.NO_MATCH) return direct;
        return Math.min(direct,query.score(label+" "+owner,""));
    }

    static String conversationOwner(String mime,Iterable<String> installed) {
        if(mime==null||!mime.startsWith(MIME)) return null;
        for(String pkg:installed) {
            String prefix=MIME+pkg+".";
            if(!mime.startsWith(prefix)) continue;
            String action=mime.substring(prefix.length());
            // Do not expose MIME entries for voice/video calling, payments or other
            // side-effecting actions just because a contact sync adapter stores them.
            if(action.equals("profile")||action.equals("chat")||action.equals("message")
                    ||action.equals("conversation")||action.equals("contact")) return pkg;
        }
        return null;
    }

    static boolean phoneQuery(String key) {
        return key.replace(" ","").matches("[0-9]{3,}");
    }
}

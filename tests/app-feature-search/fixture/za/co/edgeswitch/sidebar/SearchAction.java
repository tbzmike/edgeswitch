package za.co.edgeswitch.sidebar;
final class SearchAction {
    final String key,packageName,label,owner;
    final android.content.Intent route;
    final boolean appFeature=true;
    private SearchAction(String k,String l,String o,String p,android.content.Intent i){
        key=k;label=l;owner=o;packageName=p;route=i;
    }
    static SearchAction feature(String k,String l,String o,String p,android.content.Intent i){
        return new SearchAction(k,l,o,p,i);
    }
}

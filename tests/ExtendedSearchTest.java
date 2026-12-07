package za.co.edgeswitch.sidebar;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ExtendedSearchTest {
    private static void require(boolean b,String name) {if(!b)throw new AssertionError(name);}
    public static void main(String[] args) {
        Map<String,String> scopes=new LinkedHashMap<>();
        scopes.put("whatsapp","com.whatsapp");
        scopes.put("whatsapp business","com.whatsapp.w4b");
        ContactSearchPolicy.Query q=ContactSearchPolicy.parse("whatsapp business tebogo",scopes);
        require(q.key.equals("tebogo")&&q.scope.equals("com.whatsapp.w4b"),"longest installed app prefix");
        q=ContactSearchPolicy.parse("tebogo whatsapp",scopes);
        require(q.key.equals("tebogo")&&q.scope.equals("com.whatsapp"),"app suffix");
        require(ContactSearchPolicy.parse("whatsapp",scopes).scope.isEmpty(),"app name alone is not a contact query");
        require(ContactSearchPolicy.phoneQuery("072 555 0123"),"number filter");
        require(!ContactSearchPolicy.phoneQuery("072 mike"),"not mixed number and name");
        require(ContactSearchPolicy.shortcutRank("camera","take selfie","camera")==SearchRank.NO_MATCH,"app-only query does not flood");
        require(ContactSearchPolicy.shortcutRank("camera selfie","take selfie","camera")<=2,"mixed app/action query");
        require(ContactSearchPolicy.shortcutRank("take selfie","take selfie","camera")==0,"exact shortcut");
        List<String> packages=Arrays.asList("com.whatsapp","com.whatsapp.w4b","org.telegram.messenger");
        require("com.whatsapp".equals(ContactSearchPolicy.conversationOwner("vnd.android.cursor.item/vnd.com.whatsapp.profile",packages)),"contact integration");
        require("org.telegram.messenger".equals(ContactSearchPolicy.conversationOwner("vnd.android.cursor.item/vnd.org.telegram.messenger.chat",packages)),"generic app contact integration");
        require(ContactSearchPolicy.conversationOwner("vnd.android.cursor.item/vnd.com.whatsapp.voip",packages)==null,"no implicit voice calls");
        require(ContactSearchPolicy.conversationOwner("vnd.android.cursor.item/vnd.com.fake.chat",packages)==null,"no uninstalled app");
        require(ContactSearchPolicy.conversationOwner("vnd.android.cursor.item/phone_v2",packages)==null,"not app contacts");
        List<String> tags=TagRules.merge(Collections.emptyList(),Arrays.asList("  Wórk  ","work","Home\nGroups"," "));
        require(tags.equals(Arrays.asList("Wórk","Home Groups")),"case, accent and whitespace deduplication");
        require(TagRules.rank("tag work",tags)==0,"explicit tag scope");
        require(TagRules.rank("work",tags)==1,"plain tag search below exact item names");
        require(TagRules.rank("tags only",tags)==SearchRank.NO_MATCH,"unmatched");
        List<String> many=new java.util.ArrayList<>();
        for(int i=0;i<30;i++) many.add("tag-"+i);
        require(TagRules.merge(Collections.emptyList(),many).size()==16,"tag size limit");
        require(ContactSearchPolicy.shortcutRank("chst","open chat","camera")==SearchRank.FUZZY_WORD,"shortcut typo");
        require(ContactSearchPolicy.shortcutRank("camrea","open chat","camera")==SearchRank.NO_MATCH,"typo in app name does not flood");
        require(TagRules.rank("homr",tags)>SearchRank.LAST_LITERAL,"tag typo remains behind literal matches");
        require(TagRules.rank("tag homr",tags)==SearchRank.FUZZY_WORD,"tag-only typo");
        System.out.println("Extended search checks passed (shortcut rank, chat scope, contact type, and tags).");
    }
}

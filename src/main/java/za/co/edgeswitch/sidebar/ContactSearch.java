package za.co.edgeswitch.sidebar;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.Contacts;
import android.provider.ContactsContract.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;

final class ContactSearch {
    static final String OPT_IN="search_contacts";
    private static final String CONTACT="contacts", CALL="phone", SMS="sms";
    private static final int MAX_PEOPLE=16, MAX_ACTIONS=32, MAX_DATA_ROWS=160;
    private ContactSearch() {}

    static boolean permitted(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;
    }

    static boolean allowed(Context c) { return permitted(c)&&Ui.prefs(c).getBoolean(OPT_IN,false); }

    static final class Result {
        final SearchAction action;
        final int rank;
        Result(SearchAction action,int rank) { this.action=action; this.rank=rank; }
    }

    private static final class Person {
        final long id;
        final String lookup, name;
        final int rank;
        String number;
        boolean primary;
        Person(long id,String lookup,String name,int rank) { this.id=id; this.lookup=lookup; this.name=name; this.rank=rank; }
    }

    static List<Result> recent(Context c,Map<String,String> apps,List<String> order,CancellationSignal signal) {
        Map<String,Integer> wanted=AppOrder.contactActions(order);
        if(wanted.isEmpty()||!allowed(c)) return new ArrayList<>();
        // Resolve only the stored opaque action keys; never rescan names or store phone numbers.
        return find(c,"tag recent",apps,wanted,signal);
    }

    static List<Result> find(Context c,String key,Map<String,String> apps,Map<String,Integer> tagged,CancellationSignal signal) {
        List<Result> results=new ArrayList<>();
        if(key.length()<2||!allowed(c)) return results;
        Map<String,String> scopes=new LinkedHashMap<>();
        // A label is an optional filter, never proof that a chat or its address is available.
        for (Map.Entry<String,String> app:apps.entrySet()) scopes.putIfAbsent(SearchRank.key(app.getValue()),app.getKey());
        scopes.remove("");
        scopes.put("contacts",CONTACT);
        scopes.put("phone",CALL);
        scopes.put("sms",SMS);
        scopes.put("messages",SMS);
        ContactSearchPolicy.Query query=ContactSearchPolicy.parse(key,scopes);
        boolean tagsOnly=key.startsWith("tag ");
        Map<Long,Person> people=tagsOnly?new LinkedHashMap<>():ContactSearchPolicy.phoneQuery(query.key)
                ? byPhone(c,query.key,signal) : byName(c,query.key,signal);
        addTagged(c,people,tagged.keySet(),signal);
        if(people.isEmpty()) return results;
        Map<String,SearchAction> conversations=new LinkedHashMap<>();
        String scope=tagged.isEmpty()?query.scope:"";
        readActions(c,people,scope,apps,signal,conversations);
        for(Person p:people.values()) {
            signal.throwIfCanceled();
            if(!allowed(c)||results.size()>=MAX_ACTIONS) break;
            if(scoped(scope,CONTACT)) add(c,results,p,"contact","","Open contact",null,tagged,query.scope,CONTACT,
                    new Intent(Intent.ACTION_VIEW,Contacts.getLookupUri(p.id,p.lookup)));
            if(p.number!=null && scoped(scope,CALL)) add(c,results,p,"dial","Phone","Open dialer",null,tagged,query.scope,CALL,
                    new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",p.number,null)));
            if(p.number!=null && scoped(scope,SMS)) add(c,results,p,"text","Messages","Open text composer",null,tagged,query.scope,SMS,
                    new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",p.number,null)));
            for(Map.Entry<String,SearchAction> row:conversations.entrySet()) {
                if(results.size()>=MAX_ACTIONS) break;
                if(!row.getKey().startsWith(p.id+":")) continue;
                SearchAction a=row.getValue();
                int rank=rank(p,a.key,tagged,query.scope,a.packageName);
                if(rank!=SearchRank.NO_MATCH) results.add(new Result(a,rank));
            }
        }
        return results;
    }

    private static boolean scoped(String scope,String value) { return scope.isEmpty()||scope.equals(value); }

    private static Map<Long,Person> byName(Context c,String term,CancellationSignal signal) {
        Map<Long,Person> people=new LinkedHashMap<>();
        Uri filter=Uri.withAppendedPath(Contacts.CONTENT_FILTER_URI,Uri.encode(term))
                .buildUpon().appendQueryParameter("limit",String.valueOf(MAX_PEOPLE*2)).build();
        try(Cursor cursor=c.getContentResolver().query(filter,new String[]{
                Contacts._ID,Contacts.LOOKUP_KEY,Contacts.DISPLAY_NAME_PRIMARY},null,null,null,signal)) {
            while(cursor!=null && people.size()<MAX_PEOPLE && cursor.moveToNext()) {
                String name=cursor.getString(2), lookup=cursor.getString(1);
                if(name==null||lookup==null||name.isEmpty()) continue;
                int rank=SearchRank.score(term,SearchRank.key(name),"");
                people.put(cursor.getLong(0),new Person(cursor.getLong(0),lookup,name,
                        rank==SearchRank.NO_MATCH?4:rank));
            }
        }
        return people;
    }

    private static Map<Long,Person> byPhone(Context c,String term,CancellationSignal signal) {
        Map<Long,Person> people=new LinkedHashMap<>();
        Uri filter=Uri.withAppendedPath(Phone.CONTENT_FILTER_URI,Uri.encode(term.replace(" ","")))
                .buildUpon().appendQueryParameter("limit",String.valueOf(MAX_PEOPLE*2)).build();
        try(Cursor cursor=c.getContentResolver().query(filter,new String[]{
                Phone.CONTACT_ID,Phone.LOOKUP_KEY,Phone.DISPLAY_NAME_PRIMARY,Phone.NUMBER},null,null,null,signal)) {
            while(cursor!=null && people.size()<MAX_PEOPLE && cursor.moveToNext()) {
                String name=cursor.getString(2),lookup=cursor.getString(1);
                if(name==null||lookup==null||name.isEmpty()) continue;
                long id=cursor.getLong(0);
                Person p=new Person(id,lookup,name,2);
                p.number=cursor.getString(3); p.primary=true;
                people.putIfAbsent(id,p);
            }
        }
        return people;
    }

    private static void addTagged(Context c,Map<Long,Person> people,Set<String> keys,CancellationSignal signal) {
        Set<String> lookedUp=new LinkedHashSet<>();
        for(String code:keys) {
            String lookup=Uri.decode(code.substring(code.lastIndexOf(':')+1));
            if(lookup.isEmpty()||!lookedUp.add(lookup)) continue;
            Uri uri=Uri.withAppendedPath(Contacts.CONTENT_LOOKUP_URI,Uri.encode(lookup));
            try(Cursor cursor=c.getContentResolver().query(uri,new String[]{
                    Contacts._ID,Contacts.DISPLAY_NAME_PRIMARY},null,null,null,signal)) {
                if(cursor==null||!cursor.moveToFirst()) continue;
                long id=cursor.getLong(0);
                String name=cursor.getString(1);
                if(name!=null&&!name.isEmpty()) people.putIfAbsent(id,new Person(id,lookup,name,SearchRank.NO_MATCH));
            }
        }
    }

    private static String contactKey(Person p,String kind) { return "ct:"+kind+":"+Uri.encode(p.lookup); }

    private static int rank(Person p,String key,Map<String,Integer> tagged,String queryScope,String routeScope) {
        return Math.min(scoped(queryScope,routeScope)?p.rank:SearchRank.NO_MATCH,
                tagged.getOrDefault(key,SearchRank.NO_MATCH));
    }

    private static void readActions(Context c,Map<Long,Person> people,String scope,Map<String,String> apps,
                                    CancellationSignal signal,Map<String,SearchAction> conversations) {
        String[] args=new String[people.size()];
        StringBuilder selection=new StringBuilder(Data.CONTACT_ID+" IN (");
        int i=0;
        for(Long id:people.keySet()) {
            if(i>0) selection.append(',');
            selection.append('?'); args[i++]=String.valueOf(id);
        }
        selection.append(')');
        try(Cursor cursor=c.getContentResolver().query(Data.CONTENT_URI,new String[]{
                Data._ID,Data.CONTACT_ID,Data.MIMETYPE,Data.IS_PRIMARY,Data.IS_SUPER_PRIMARY,Data.DATA1},
                selection.toString(),args,Data.IS_SUPER_PRIMARY+" DESC, "+Data.IS_PRIMARY+" DESC",signal)) {
            int read=0;
            while(cursor!=null && read++<MAX_DATA_ROWS && cursor.moveToNext()) {
                signal.throwIfCanceled();
                Person p=people.get(cursor.getLong(1));
                if(p==null) continue;
                String mime=cursor.getString(2);
                if(Phone.CONTENT_ITEM_TYPE.equals(mime)) {
                    boolean primary=cursor.getInt(3)!=0||cursor.getInt(4)!=0;
                    final String number=cursor.getString(5);
                    if(number!=null&&!number.trim().isEmpty()&&(p.number==null||!p.primary&&primary)) {
                        p.number=number; p.primary=primary;
                    }
                    continue;
                }
                String owner=ContactSearchPolicy.conversationOwner(mime,apps.keySet());
                if(owner==null||!scoped(scope,owner)) continue;
                String id=p.id+":"+owner;
                if(conversations.containsKey(id)) continue;
                Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(
                        ContentUris.withAppendedId(Data.CONTENT_URI,cursor.getLong(0)),mime).setPackage(owner);
                if(SearchAction.resolve(c,view,mime)!=null) conversations.put(id,
                        SearchAction.contact(contactKey(p,"chat:"+owner),p.name,"Open in "+apps.get(owner),apps.get(owner),owner,view,mime));
            }
        }
    }

    private static void add(Context c,List<Result> results,Person p,String key,String owner,String detail,
                            String pkg,Map<String,Integer> tagged,String queryScope,String routeScope,Intent intent) {
        String stable=contactKey(p,key);
        int rank=rank(p,stable,tagged,queryScope,routeScope);
        if(rank!=SearchRank.NO_MATCH&&results.size()<MAX_ACTIONS&&SearchAction.resolve(c,intent,null)!=null)
            results.add(new Result(SearchAction.contact(stable,p.name,detail,owner,pkg,intent,null),rank));
    }
}

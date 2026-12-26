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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;

final class ContactSearch {
    static final String OPT_IN="search_contacts";
    private static final String CONTACT="contacts", CALL="phone", SMS="sms";
    private static final int MAX_ACTIONS=32;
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

    // One deliberate refresh reads a bounded snapshot. Provider cursors never survive a refresh.
    private static final int INDEX_PEOPLE=12000, INDEX_DATA=90000, INDEX_NUMBERS=24;
    private static final String CHAT_MIME_PREFIX="vnd.android.cursor.item/vnd.";
    private static final class KnownRoute {
        final SearchAction action;
        final String scope;
        KnownRoute(SearchAction action,String scope) { this.action=action;this.scope=scope; }
    }
    private static final class IndexPerson {
        final long id;
        final String lookup,name,normalized;
        final String[] words;
        final List<String> numbers=new ArrayList<>();
        final List<KnownRoute> routes=new ArrayList<>();
        String preferredNumber;
        int priority=-1;
        IndexPerson(long id,String lookup,String name) {
            this.id=id;this.lookup=lookup;this.name=name;
            normalized=SearchRank.key(name);
            words=normalized.split(" ");
        }
        String key(String action) {return "ct:"+action+":"+Uri.encode(lookup);}
        void phone(String phone,int priority) {
            if(phone==null||phone.isEmpty()||phone.length()>200) return;
            String digits=ContactIndexMatch.digits(phone);
            if(!digits.isEmpty()&&numbers.size()<INDEX_NUMBERS&&!numbers.contains(digits)) numbers.add(digits);
            if(this.priority<priority) {
                this.priority=priority;
                preferredNumber=phone;
                if(!digits.isEmpty()&&!numbers.contains(digits)) {
                    if(numbers.size()>=INDEX_NUMBERS) numbers.remove(numbers.size()-1);
                    numbers.add(digits);
                }
            }
        }
    }

    static final class Index {
        static final Index EMPTY=new Index(Collections.emptyList(),Collections.emptyMap());
        private final List<IndexPerson> people;
        private final Map<String,String> scopes;
        private final Map<String,SearchAction> actions;
        private Index(List<IndexPerson> people,Map<String,String> scopes) {
            this.people=people;this.scopes=scopes;
            Map<String,SearchAction> byKey=new HashMap<>();
            for(IndexPerson person:people) for(KnownRoute route:person.routes)
                byKey.putIfAbsent(route.action.key,route.action);
            actions=Collections.unmodifiableMap(byKey);
        }

        List<Result> find(String normalized,Map<String,Integer> tagged) {
            if(normalized.length()<2||people.isEmpty()) return Collections.emptyList();
            if(normalized.startsWith("tag ")) {
                List<Result> direct=new ArrayList<>();
                for(Map.Entry<String,Integer> tag:tagged.entrySet()) {
                    SearchAction action=actions.get(tag.getKey());
                    int rank=tag.getValue();
                    if(action!=null&&rank>=0&&rank<7) direct.add(new Result(action,rank));
                }
                direct.sort((a,b)->Integer.compare(a.rank,b.rank));
                if(direct.size()>MAX_ACTIONS) return new ArrayList<>(direct.subList(0,MAX_ACTIONS));
                return direct;
            }
            ContactSearchPolicy.Query scope=ContactSearchPolicy.parse(normalized,scopes);
            ContactIndexMatch.Query query=new ContactIndexMatch.Query(scope.key);
            List<List<Result>> ranked=new ArrayList<>(SearchRank.RANK_COUNT);
            for(int i=0;i<SearchRank.RANK_COUNT;i++) ranked.add(new ArrayList<>());
            for(IndexPerson person:people) {
                int ordinary=query.rank(person.normalized,person.words,person.numbers);
                if(ordinary==SearchRank.NO_MATCH&&tagged.isEmpty()) continue;
                for(KnownRoute route:person.routes) {
                    int rank=ContactIndexMatch.scoped(ordinary,scope.scope,route.scope,
                            tagged.getOrDefault(route.action.key,SearchRank.NO_MATCH));
                    if(rank<0||rank>=ranked.size()) continue;
                    List<Result> bucket=ranked.get(rank);
                    if(bucket.size()<MAX_ACTIONS) bucket.add(new Result(route.action,rank));
                }
            }
            List<Result> result=new ArrayList<>(MAX_ACTIONS);
            for(List<Result> bucket:ranked) for(Result item:bucket) {
                result.add(item);
                if(result.size()>=MAX_ACTIONS) return result;
            }
            return result;
        }

        List<Result> recent(List<String> order) {
            if(actions.isEmpty()) return Collections.emptyList();
            List<Result> result=new ArrayList<>();
            for(String key:order) {
                SearchAction row=actions.get(key);
                if(row!=null) result.add(new Result(row,0));
                if(result.size()>=RecentLimit.MAX) break;
            }
            return result;
        }
    }

    static Index index(Context c,Map<String,String> apps,CancellationSignal signal) {
        if(!allowed(c)) return Index.EMPTY;
        signal.throwIfCanceled();
        Map<Long,IndexPerson> people=new LinkedHashMap<>();
        try(Cursor cursor=c.getContentResolver().query(Contacts.CONTENT_URI,new String[]{
                Contacts._ID,Contacts.LOOKUP_KEY,Contacts.DISPLAY_NAME_PRIMARY},null,null,
                Contacts.DISPLAY_NAME_PRIMARY+" COLLATE LOCALIZED ASC",signal)) {
            while(cursor!=null && people.size()<INDEX_PEOPLE && cursor.moveToNext()) {
                signal.throwIfCanceled();
                long id=cursor.getLong(0);
                String lookup=cursor.getString(1), name=cursor.getString(2);
                if(lookup==null||lookup.isEmpty()||name==null||name.isEmpty()) continue;
                people.put(id,new IndexPerson(id,lookup,name));
            }
        }
        if(people.isEmpty()) return Index.EMPTY;
        Map<String,String> scopes=contactScopes(apps);
        Map<String,Boolean> mimeHandlers=new HashMap<>();
        Map<String,String> mimeOwners=new HashMap<>();
        Set<String> absentMimes=new HashSet<>();
        try(Cursor cursor=c.getContentResolver().query(Data.CONTENT_URI,new String[]{
                Data._ID,Data.CONTACT_ID,Data.MIMETYPE,Data.IS_PRIMARY,Data.IS_SUPER_PRIMARY,Data.DATA1},
                Data.MIMETYPE+"=? OR "+Data.MIMETYPE+" LIKE ?",
                new String[]{Phone.CONTENT_ITEM_TYPE,CHAT_MIME_PREFIX+"%"},null,signal)) {
            int read=0;
            while(cursor!=null && read++<INDEX_DATA && cursor.moveToNext()) {
                signal.throwIfCanceled();
                IndexPerson p=people.get(cursor.getLong(1));
                if(p==null) continue;
                String mime=cursor.getString(2);
                if(Phone.CONTENT_ITEM_TYPE.equals(mime)) {
                    p.phone(cursor.getString(5),cursor.getInt(4)!=0?2:cursor.getInt(3)!=0?1:0);
                    continue;
                }
                String owner=mimeOwners.get(mime);
                if(owner==null) {
                    if(absentMimes.contains(mime)) continue;
                    owner=ContactSearchPolicy.conversationOwner(mime,apps.keySet());
                    if(owner==null) {absentMimes.add(mime);continue;}
                    mimeOwners.put(mime,owner);
                }
                boolean present=false;
                for(KnownRoute route:p.routes) if(owner.equals(route.scope)) {present=true;break;}
                if(present) continue;
                Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(
                        ContentUris.withAppendedId(Data.CONTENT_URI,cursor.getLong(0)),mime).setPackage(owner);
                // All rows for this Android MIME use the same data URI path/type family.
                // A previous positive route is still revalidated on the actual target at launch.
                Boolean allowed=mimeHandlers.get(mime);
                if(allowed==null) {
                    allowed=SearchAction.resolve(c,view,mime)!=null;
                    mimeHandlers.put(mime,allowed);
                }
                if(allowed) addIndexed(p,"chat:"+owner,"Open in "+apps.get(owner),apps.get(owner),owner,owner,view,mime);
            }
        }
        Boolean supportsContact=null,supportsDial=null,supportsSms=null;
        for(IndexPerson p:people.values()) {
            signal.throwIfCanceled();
            Intent pick=new Intent(Intent.ACTION_VIEW,Contacts.getLookupUri(p.id,p.lookup));
            if(supportsContact==null) supportsContact=SearchAction.resolve(c,pick,null)!=null;
            if(supportsContact) addIndexed(p,"contact","Open contact","",null,CONTACT,pick,null);
            if(p.preferredNumber==null) continue;
            Intent dial=new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",p.preferredNumber,null));
            if(supportsDial==null) supportsDial=SearchAction.resolve(c,dial,null)!=null;
            if(supportsDial) addIndexed(p,"dial","Open dialer","Phone",null,CALL,dial,null);
            Intent sms=new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",p.preferredNumber,null));
            if(supportsSms==null) supportsSms=SearchAction.resolve(c,sms,null)!=null;
            if(supportsSms) addIndexed(p,"text","Open text composer","Messages",null,SMS,sms,null);
        }
        signal.throwIfCanceled();
        if(!allowed(c)) return Index.EMPTY;
        return new Index(new ArrayList<>(people.values()),scopes);
    }

    private static void addIndexed(IndexPerson p,String kind,String detail,String appLabel,
                                   String pkg,String scope,Intent intent,String mime) {
        p.routes.add(new KnownRoute(SearchAction.contact(p.key(kind),p.name,detail,appLabel,pkg,intent,mime)
                .withContactPhoto(Contacts.getLookupUri(p.id,p.lookup)),scope));
    }

    private static Map<String,String> contactScopes(Map<String,String> apps) {
        Map<String,String> scopes=new LinkedHashMap<>();
        for (Map.Entry<String,String> app:apps.entrySet()) scopes.putIfAbsent(SearchRank.key(app.getValue()),app.getKey());
        scopes.remove("");
        scopes.put("contacts",CONTACT);
        scopes.put("phone",CALL);
        scopes.put("sms",SMS);
        scopes.put("messages",SMS);
        return scopes;
    }

}

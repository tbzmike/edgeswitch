package za.co.edgeswitch.sidebar;

import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Parcelable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ShareRouting {
    static final String PRIVATE_REQUEST = "edgeswitch_share_request";
    static final String INTERNAL_BATCH = "edgeswitch_internal_file_batch";
    private static final int MAX_URIS=32, MAX_TEXT=65536, MAX_SUBJECT=1024;
    private ShareRouting(){}

    static final class Payload {
        final String action,type,text,subject;
        final List<java.net.URI> links;
        private final ArrayList<Uri> streams;
        final boolean ownedSelection;
        Payload(String action,String type,String text,String subject,ArrayList<Uri> streams){
            this(action,type,text,subject,streams,false);
        }
        Payload(String action,String type,String text,String subject,ArrayList<Uri> streams,boolean ownedSelection){
            this.action=action; this.type=type; this.text=text; this.subject=subject; this.streams=streams;this.ownedSelection=ownedSelection;
            links=streams.isEmpty()?SharedWebLinks.extract(text):java.util.Collections.emptyList();
        }
        String description(){
            if(streams.isEmpty())return isLink()?(links.size()==1?"Shared link":links.size()+" shared links"):"Shared text";
            return streams.size()==1?"1 attachment":streams.size()+" attachments";
        }
        boolean isLink(){return !links.isEmpty();}
        String key(){return action+"|"+(isLink()?"link|":"")+type;}
        Intent intent(){
            Intent next=new Intent(action).setType(type);
            if(text!=null)next.putExtra(Intent.EXTRA_TEXT,text);
            if(subject!=null)next.putExtra(Intent.EXTRA_SUBJECT,subject);
            if(!streams.isEmpty()){
                if(Intent.ACTION_SEND_MULTIPLE.equals(action))
                    next.putParcelableArrayListExtra(Intent.EXTRA_STREAM,new ArrayList<>(streams));
                else next.putExtra(Intent.EXTRA_STREAM,streams.get(0));
                ClipData clip=ClipData.newRawUri("Shared attachment",streams.get(0));
                for(int i=1;i<streams.size();i++)clip.addItem(new ClipData.Item(streams.get(i)));
                next.setClipData(clip);
                next.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
            return next;
        }
        boolean canRead(Context c){
            for(Uri uri:streams){
                if(ownedSelection&&SharedFiles.own(uri)){
                    java.io.File file=SharedFiles.document(c,uri);
                    if(file==null||!file.isFile()||!file.canRead())return false;
                }else if(c.checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION)!=PackageManager.PERMISSION_GRANTED)return false;
            }
            return true;
        }
    }

    static Payload inspect(Context c,Intent in){return inspect(c,in,true);}

    static Payload inspect(Context c,Intent in,boolean resolveType){return inspect(c,in,resolveType,false);}
    // Only unexported FileBatchShareActivity / EnableActivity may allow the app's own storage URI.
    static Payload inspect(Context c,Intent in,boolean resolveType,boolean ownedSelection){
        try {
            String action=in.getAction();
            boolean multiple=Intent.ACTION_SEND_MULTIPLE.equals(action);
            if(!multiple&&!Intent.ACTION_SEND.equals(action))return null;
            String type=shareType(in.getType());
            if(type==null)return null;
            String message=plain(in.getCharSequenceExtra(Intent.EXTRA_TEXT),MAX_TEXT);
            String subject=plain(in.getCharSequenceExtra(Intent.EXTRA_SUBJECT),MAX_SUBJECT);
            ArrayList<Uri> extras=new ArrayList<>(), clips=new ArrayList<>();
            if(in.hasExtra(Intent.EXTRA_STREAM)){
                if(multiple){
                    ArrayList<?> raw=in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                    if(raw==null||raw.isEmpty()||raw.size()>MAX_URIS)return null;
                    for(Object o:raw)if(!add(extras,o))return null;
                } else {
                    Parcelable raw=in.getParcelableExtra(Intent.EXTRA_STREAM);
                    if(!add(extras,raw))return null;
                }
            }
            ClipData clip=in.getClipData();
            if(clip!=null){
                if(clip.getItemCount()>MAX_URIS)return null;
                for(int i=0;i<clip.getItemCount();i++){
                    ClipData.Item item=clip.getItemAt(i);
                    if(item.getIntent()!=null)return null;
                    if(item.getUri()!=null&&!add(clips,item.getUri()))return null;
                    if(message==null&&item.getText()!=null)message=plain(item.getText(),MAX_TEXT);
                }
            }
            if(!extras.isEmpty()&&!clips.isEmpty()&&!extras.equals(clips))return null;
            ArrayList<Uri> streams=extras.isEmpty()?clips:extras;
            if(multiple&&streams.isEmpty()||!multiple&&streams.size()>1)return null;
            if(streams.isEmpty()&&(message==null||message.isEmpty()))return null;
            if(streams.isEmpty())type="text/plain";
            if(!streams.isEmpty()&&((in.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0
                    ||(in.getFlags()&Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)!=0))return null;
            Payload payload=new Payload(action,type,message,subject,streams,ownedSelection);
            if(!payload.canRead(c))return null;
            if(resolveType&&!streams.isEmpty()){
                List<String> types=attachmentTypes(c,streams);
                if(types!=null){
                    String resolved=commonType(types);
                    // Prefer concrete provider evidence over the launching app's broad
                    // or incorrect label. An unknown/mixed batch is never advertised exact.
                    payload=new Payload(action,resolved,message,subject,streams,ownedSelection);
                }
            }
            return payload;
        } catch(RuntimeException invalid){return null;}
    }

    private static String shareType(String raw){
        String type=FileOpenPolicy.cleanMime(raw);
        if(type!=null)return FileOpenPolicy.fileMime(type)?type:null;
        if(raw==null||raw.length()>120)return null;
        String value=raw.trim().toLowerCase(java.util.Locale.ROOT);
        return value.equals("*/*")||value.matches("[a-z0-9][a-z0-9.+_-]*/[*]")?value:null;
    }

    private static String plain(CharSequence value,int max){
        if(value==null)return null;
        if(value.length()>max)throw new IllegalArgumentException("Shared text too long");
        return value.toString();
    }

    private static boolean add(ArrayList<Uri> uris,Object raw){
        if(!(raw instanceof Uri)||uris.size()>=MAX_URIS)return false;
        Uri uri=(Uri)raw;
        if(!"content".equals(uri.getScheme())||uri.getAuthority()==null||uri.getAuthority().isEmpty()
                ||uri.toString().length()>8192)return false;
        uris.add(uri);
        return true;
    }

    private static List<String> attachmentTypes(Context c,List<Uri> streams){
        java.util.LinkedHashSet<String> types=new java.util.LinkedHashSet<>();
        for(Uri uri:streams)try{
            String type=FileOpenPolicy.cleanMime(c.getContentResolver().getType(uri));
            if(type==null||!FileOpenPolicy.fileMime(type)||type.equals("application/octet-stream"))return null;
            types.add(type);
        }catch(RuntimeException unavailable){return null;}
        return new ArrayList<>(types);
    }

    private static String commonType(List<String> types) {
        String first=types.get(0);
        if(types.size()==1)return first;
        String family=first.substring(0,first.indexOf('/')+1);
        for(String type:types)if(!type.startsWith(family))return "*/*";
        return family+"*";
    }

    static final class Choice {
        final ComponentName component;
        final String label;
        final boolean disabled;
        final int match;
        Choice(ComponentName component,String label,boolean disabled,int match){
            this.component=component;this.label=label;this.disabled=disabled;this.match=match;
        }
    }

    static List<Choice> choices(Context c,Payload p){
        Map<ComponentName,Choice> found=new LinkedHashMap<>();
        try{
            PackageManager pm=c.getPackageManager();
            for(ResolveInfo result:pm.queryIntentActivities(new Intent(p.action).setType(p.type),
                    PackageManager.GET_RESOLVED_FILTER|PackageManager.MATCH_DEFAULT_ONLY|PackageManager.MATCH_DISABLED_COMPONENTS
                            |PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS)){
                ActivityInfo ai=result.activityInfo;
                if(ai==null||!ai.exported||ai.name==null||ai.packageName==null||ai.applicationInfo==null
                        ||c.getPackageName().equals(ai.packageName)
                        ||(ai.permission!=null&&c.checkSelfPermission(ai.permission)!=PackageManager.PERMISSION_GRANTED))continue;
                ComponentName n=new ComponentName(ai.packageName,ai.name);
                if(found.containsKey(n))continue;
                try{
                    if(!FileOpenPolicy.enabled(ai.enabled,pm.getComponentEnabledSetting(n)))continue;
                    boolean enabled=FileOpenPolicy.enabled(ai.applicationInfo.enabled,pm.getApplicationEnabledSetting(ai.packageName));
                    CharSequence loaded=ai.loadLabel(pm);
                    String label=loaded==null?ai.packageName:loaded.toString();
                    label=label.replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
                    if(label.isEmpty())label=ai.packageName;
                    if(label.length()>120)label=label.substring(0,120);
                    int match=PickerCapabilities.specificity(result.filter,java.util.Collections.singletonList(p.type));
                    if(match>0)found.put(n,new Choice(n,label,!enabled,match));
                }catch(RuntimeException unavailable){/* Skip apps removed during query. */}
            }
        }catch(RuntimeException unavailable){/* Package manager unavailable. */}
        ArrayList<Choice> list=new ArrayList<>(found.values());
        list.sort(Comparator.comparingInt((Choice r)->-r.match).thenComparing(r->r.label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(r->r.component.flattenToString()));
        Map<String,Integer> counts=new LinkedHashMap<>();
        for(Choice item:list)counts.merge(item.label,1,Integer::sum);
        for(int i=0;i<list.size();i++){
            Choice item=list.get(i);
            if(counts.get(item.label)>1)
                list.set(i,new Choice(item.component,item.label+" · "+item.component.getPackageName(),item.disabled,item.match));
        }
        return list;
    }

    static Choice find(Context c,Payload p,ComponentName chosen){
        if(!p.canRead(c))return null;
        for(Choice live:choices(c,p))if(live.component.equals(chosen))return live;
        return null;
    }

    static boolean launch(Context c,Payload p,ComponentName chosen){
        Choice current=find(c,p,chosen);
        if(current==null||current.disabled)return false;
        try{
            c.startActivity(p.intent().setComponent(current.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }catch(RuntimeException unavailable){return false;}
    }

    static boolean launchWindow(Context c,Payload p,ComponentName chosen,android.os.Bundle options){
        Choice current=find(c,p,chosen);
        if(current==null||current.disabled)return false;
        try{
            c.startActivity(p.intent().setComponent(current.component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    |Intent.FLAG_ACTIVITY_NEW_DOCUMENT|Intent.FLAG_ACTIVITY_MULTIPLE_TASK),options);
            return true;
        }catch(RuntimeException unavailable){return false;}
    }

    static ComponentName remembered(Context c,Payload p){
        return ComponentName.unflattenFromString(prefs(c).getString(p.key(),""));
    }
    static void remember(Context c,Payload p,ComponentName choice){
        prefs(c).edit().putString(p.key(),choice.flattenToString()).apply();
    }
    static void clear(Context c,Payload p){prefs(c).edit().remove(p.key()).apply();}
    static boolean clearDefaults(Context c){
        SharedPreferences store=prefs(c);
        if(store.getAll().isEmpty())return false;
        store.edit().clear().apply();
        return true;
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("share_openers",Context.MODE_PRIVATE);}
}

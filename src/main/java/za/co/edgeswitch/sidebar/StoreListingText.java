package za.co.edgeswitch.sidebar;

import android.text.Html;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class StoreListingText {
    private static final int MAX_TEXT=64*1024;
    private static final Pattern CLEAN=Pattern.compile("[\\p{Cntrl}&&[^\\r\\n\\t]]|[\\u202a-\\u202e\\u2066-\\u2069]");
    private static final Pattern BLOCK=Pattern.compile("(?is)<(/?)(div|section|article|p)\\b[^>]{0,2048}>");
    private static final Pattern LD=Pattern.compile(
            "(?is)<script\\b[^>]{0,2048}type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]{0,2048}>(.*?)</script\\s*>");
    private static final Pattern WHATS_HEADING=Pattern.compile(
            "(?is)<h[1-6]\\b[^>]{0,1024}>\\s*(?:<[^>]{1,1024}>\\s*){0,4}(?:What(?:[’']|&#39;|&apos;|&#8217;)s new|Release notes|Changelog)\\s*(?:</[^>]{1,1024}>\\s*){0,4}</h[1-6]\\s*>");
    final String description,notes;
    final boolean summaryOnly,limited;
    StoreListingText(String description,String notes,boolean summaryOnly){
        limited=description.length()>MAX_TEXT||notes.length()>MAX_TEXT;
        this.description=bound(description);this.notes=bound(notes);this.summaryOnly=summaryOnly;
    }
    private static String bound(String text){
        if(text.length()<=MAX_TEXT)return text;
        int end=MAX_TEXT-1;
        if(Character.isHighSurrogate(text.charAt(end-1)))end--;
        return text.substring(0,end)+"…";
    }
    String searchable(){
        return description+(notes.isEmpty()?"":"\n\nWhat’s new\n"+notes);
    }
    static StoreListingText fromPage(String page,String summary){
        String body=section(page,"package-description","description","app-description","text-description","description-content","app-description-content");
        boolean fullBody=!body.isEmpty();
        String notes=section(page,"package-whats-new","whats-new","whats_new","whatsnew","release-notes","releaseNotes","update-content");
        if(notes.isEmpty()){
            Matcher h=WHATS_HEADING.matcher(page);
            if(h.find()){
                Matcher after=BLOCK.matcher(page);
                after.region(h.end(),Math.min(page.length(),h.end()+2400));
                while(after.find()){
                    if(!after.group(1).isEmpty())continue;
                    String slice=block(page,after.end(),after.group(2));
                    if(slice.length()<=MAX_TEXT*3)notes=plain(slice);
                    if(!notes.isEmpty())break;
                }
            }
        }
        if(body.isEmpty()||notes.isEmpty()){
            Matcher l=LD.matcher(page);
            for(int count=0;count<12&&l.find();count++){
                String raw=l.group(1).trim();
                JSONObject json=null;
                try{
                    if(raw.startsWith("{"))json=software(new JSONObject(raw),0);
                    else if(raw.startsWith("["))json=software(new JSONArray(raw),0);
                }catch(JSONException invalid){}
                if(json==null)continue;
                if(body.isEmpty())body=plain(json.optString("description",""));
                if(notes.isEmpty())notes=plain(json.optString("releaseNotes",""));
                if(!body.isEmpty()&&!notes.isEmpty())break;
            }
        }
        if(body.isEmpty())body=summary==null?"":summary;
        return new StoreListingText(body,notes,!fullBody);
    }

    private static JSONObject software(Object object,int depth){
        if(depth>4)return null;
        if(object instanceof JSONArray){
            JSONArray array=(JSONArray)object;
            for(int i=0;i<Math.min(32,array.length());i++){
                JSONObject match=software(array.opt(i),depth+1);
                if(match!=null)return match;
            }
        }else if(object instanceof JSONObject){
            JSONObject map=(JSONObject)object;
            String type=map.optString("@type");
            if(type.contains("SoftwareApplication")||type.contains("MobileApplication"))return map;
            return software(map.opt("@graph"),depth+1);
        }
        return null;
    }

    private static String section(String page,String... markers){
        for(String marker:markers){
            String m=Pattern.quote(marker);
            Pattern pattern=Pattern.compile("(?is)<(div|section|article|p)\\b[^>]{0,1500}(?:\\b(?:id|data-g-id|itemprop)\\s*=\\s*[\"']"+m
                    +"[\"']|\\bclass\\s*=\\s*[\"'](?:[^\"']{0,400}\\s)?"+m+"(?:\\s[^\"']{0,400})?[\"'])[^>]{0,1500}>");
            Matcher start=pattern.matcher(page);
            for(int count=0;count<5&&start.find();count++){
                String found=plain(block(page,start.end(),start.group(1)));
                if(!found.isEmpty())return found;
            }
        }
        return "";
    }

    private static String block(String page,int start,String name){
        int depth=1;
        Matcher tags=BLOCK.matcher(page);
        tags.region(start,Math.min(page.length(),start+MAX_TEXT*3));
        while(tags.find()){
            if(!tags.group(2).equalsIgnoreCase(name))continue;
            if(tags.group(1).isEmpty())depth++;
            else if(--depth==0)return page.substring(start,tags.start());
        }
        return "";
    }

    static String plain(String html){
        if(html==null||html.isEmpty())return "";
        String text=Html.fromHtml(html.replace("\n","<br>"),Html.FROM_HTML_MODE_COMPACT).toString();
        return CLEAN.matcher(text).replaceAll(" ").replaceAll("[ \\t]+"," ")
                .replaceAll("\\n[ \\t]+","\n").replaceAll("\\n{3,}","\n\n").trim();
    }
}
